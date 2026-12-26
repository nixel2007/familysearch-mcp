package io.github.nixel2007.familysearch.client;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import io.github.nixel2007.familysearch.client.GedcomxDocument.Person;
import io.github.nixel2007.familysearch.client.PeopleSourcesView.Description;
import io.github.nixel2007.familysearch.client.PeopleSourcesView.PersonSources;
import io.github.nixel2007.familysearch.client.PeopleView.Card;
import io.github.nixel2007.familysearch.client.PeopleView.Child;
import io.github.nixel2007.familysearch.client.PeopleView.Failure;
import io.github.nixel2007.familysearch.client.PeopleView.Parents;
import io.github.nixel2007.familysearch.client.PeopleView.Spouse;
import io.github.nixel2007.familysearch.client.RelativesView.ParentsView;
import io.github.nixel2007.familysearch.client.RelativesView.RelativeView;

import org.springframework.web.client.RestClient;

/**
 * Reads many people in one go. The people themselves come in one request, but
 * FamilySearch gives relatives and sources only one person at a time.
 */
public class FamilySearchPeople {

	public static final int MAX_PEOPLE = 100;

	private static final int PARALLELISM = 4;

	private static final int MAX_MERGES = 5;

	/**
	 * How long one call may wait in all when FamilySearch asks to slow down.
	 */
	private static final Duration PATIENCE = Duration.ofSeconds(30);

	private final FamilySearchHttp http;

	private final int parallelism;

	private final Consumer<Duration> sleeper;

	public FamilySearchPeople(RestClient restClient) {
		this(restClient, PARALLELISM, FamilySearchPeople::sleep);
	}

	FamilySearchPeople(RestClient restClient, int parallelism, Consumer<Duration> sleeper) {
		this.http = new FamilySearchHttp(restClient);
		this.parallelism = parallelism;
		this.sleeper = sleeper;
	}

	public PeopleView read(String token, List<String> personIds, boolean includeRelatives) {
		Reading reading = new Reading(token);
		Outcome<Card> outcome = reading.read(personIds, (found) -> reading.card(found, includeRelatives));
		return new PeopleView(outcome.done(), outcome.failed());
	}

	/**
	 * @param includeCitations whether to repeat the citations that FamilySearch makes for
	 * its own records out of the title, link and date
	 */
	public PeopleSourcesView sources(String token, List<String> personIds, boolean includeCitations) {
		Reading reading = new Reading(token);
		Outcome<FoundSources> outcome = reading.read(personIds, reading::sources);
		Map<String, Description> descriptions = new LinkedHashMap<>();
		outcome.done()
			.stream()
			.flatMap((found) -> Gedcomx.attachedSources(found.document())
				.stream()
				.flatMap((attached) -> found.document().source(attached.descriptionId()).stream()))
			.forEach((source) -> descriptions.computeIfAbsent(source.id(),
					(id) -> Gedcomx.description(source, includeCitations)));
		List<PersonSources> people = outcome.done()
			.stream()
			.map((found) -> new PersonSources(found.person().id(), found.person().requestedId(),
					Gedcomx.attachedSources(found.document())))
			.toList();
		return new PeopleSourcesView(people, List.copyOf(descriptions.values()), outcome.failed());
	}

	/**
	 * {@code id} differs from {@code requestedId} if the person was merged.
	 */
	private record Found(String requestedId, String id, Person person) {
	}

	private record FoundSources(Found person, GedcomxDocument document) {
	}

	private record Outcome<T>(List<T> done, List<Failure> failed) {
	}

	/**
	 * One call. Once the session has expired or the wait is too long, nothing more is sent.
	 */
	private final class Reading {

		private final FamilySearchApi api = FamilySearchPeople.this.http.api();

		private final String bearer;

		private final Instant deadline = Instant.now().plus(PATIENCE);

		private final AtomicReference<FamilySearchException> stopped = new AtomicReference<>();

		private Reading(String token) {
			this.bearer = FamilySearchHttp.bearer(token);
		}

		private <T> Outcome<T> read(List<String> personIds, Function<Found, T> details) {
			List<String> ids = (personIds != null) ? personIds.stream().distinct().toList() : List.of();
			if (ids.isEmpty() || ids.size() > MAX_PEOPLE) {
				throw new IllegalArgumentException("Give from 1 to " + MAX_PEOPLE + " person ids.");
			}
			Map<String, Person> listed = readList(ids.stream().filter(FamilySearchHttp::isId).toList());
			List<Callable<T>> tasks = ids.stream()
				.<Callable<T>>map((id) -> () -> details.apply(find(id, listed.get(id))))
				.toList();
			List<T> done = new ArrayList<>();
			List<Failure> failed = new ArrayList<>();
			try (ExecutorService executor = Executors.newFixedThreadPool(FamilySearchPeople.this.parallelism)) {
				List<Future<T>> results = executor.invokeAll(tasks);
				for (int i = 0; i < results.size(); i++) {
					try {
						done.add(results.get(i).get());
					}
					catch (ExecutionException ex) {
						failed.add(new Failure(ids.get(i), reason(ex)));
					}
				}
			}
			catch (InterruptedException ex) {
				throw interrupted();
			}
			return new Outcome<>(done, failed);
		}

		/**
		 * Whoever is missing here is read alone later, which also tells why.
		 */
		private Map<String, Person> readList(List<String> ids) {
			Map<String, Person> people = new HashMap<>();
			if (ids.isEmpty()) {
				return people;
			}
			try {
				read("list of people", () -> this.api.persons(this.bearer, String.join(",", ids))).persons()
					.forEach((person) -> people.put(person.id(), person));
			}
			catch (FamilySearchException ex) {
				rethrowIfSessionExpired(ex);
			}
			return people;
		}

		private Found find(String requestedId, Person listed) {
			String id = requestedId;
			Person person = listed;
			for (int merges = 0; person == null; merges++) {
				try {
					person = readAlone(id);
				}
				catch (MergedException ex) {
					if (merges == MAX_MERGES) {
						throw ex;
					}
					id = ex.survivorId().orElseThrow(() -> ex);
				}
			}
			return new Found(requestedId, id, person);
		}

		private Card card(Found found, boolean includeRelatives) {
			PersonView view = Gedcomx.person(found.id(), found.person());
			if (!includeRelatives) {
				return new Card(found.id(), found.requestedId(), view.gender(), view.living(), view.names(),
						view.facts(), null, null, null);
			}
			RelativesView family = readFamily(found.id());
			return new Card(found.id(), found.requestedId(), view.gender(), view.living(), view.names(), view.facts(),
					parents(family), spouses(family), children(family));
		}

		private FoundSources sources(Found found) {
			return new FoundSources(found,
					read("sources of " + found.id(), () -> this.api.sources(this.bearer, found.id())));
		}

		private Person readAlone(String id) {
			FamilySearchHttp.requireId(id);
			String subject = "person " + id;
			return read(subject, () -> this.api.person(this.bearer, id)).person()
				.orElseThrow(() -> FamilySearchHttp.notFound(subject));
		}

		private RelativesView readFamily(String id) {
			return Gedcomx.relatives(id, read("family of " + id, () -> this.api.families(this.bearer, id)));
		}

		private GedcomxDocument read(String subject, Supplier<GedcomxDocument> request) {
			return patiently(() -> FamilySearchPeople.this.http.read(subject, request));
		}

		private <T> T patiently(Supplier<T> request) {
			while (true) {
				FamilySearchException reason = this.stopped.get();
				if (reason != null) {
					throw reason;
				}
				try {
					return request.get();
				}
				catch (ThrottledException ex) {
					if (Instant.now().plus(ex.retryAfter()).isAfter(this.deadline)) {
						this.stopped.set(ex);
						throw ex;
					}
					FamilySearchPeople.this.sleeper.accept(ex.retryAfter());
				}
				catch (FamilySearchException ex) {
					if (ex.reason() == Reason.SESSION_EXPIRED) {
						this.stopped.set(ex);
					}
					throw ex;
				}
			}
		}

	}

	private static Reason reason(ExecutionException failure) {
		if (failure.getCause() instanceof FamilySearchException ex) {
			rethrowIfSessionExpired(ex);
			return ex.reason();
		}
		throw new IllegalStateException(failure.getCause());
	}

	private static void rethrowIfSessionExpired(FamilySearchException ex) {
		if (ex.reason() == Reason.SESSION_EXPIRED) {
			throw ex;
		}
	}

	private static List<Parents> parents(RelativesView family) {
		return family.parents()
			.stream()
			.map((link) -> new Parents(link.relationshipId(), id(link.parent1()), link.parent1Type(),
					id(link.parent2()), link.parent2Type()))
			.toList();
	}

	private static List<Spouse> spouses(RelativesView family) {
		return family.spouses()
			.stream()
			.map((couple) -> new Spouse(couple.relationshipId(), id(couple.spouse()), couple.facts()))
			.toList();
	}

	private static List<Child> children(RelativesView family) {
		return family.children()
			.stream()
			.map((link) -> new Child(link.relationshipId(), id(link.child()), otherParent(link, family.personId())))
			.toList();
	}

	private static String otherParent(ParentsView link, String personId) {
		String parent1 = id(link.parent1());
		return personId.equals(parent1) ? id(link.parent2()) : parent1;
	}

	private static String id(RelativeView relative) {
		return (relative != null) ? relative.id() : null;
	}

	private static void sleep(Duration pause) {
		try {
			Thread.sleep(pause);
		}
		catch (InterruptedException ex) {
			throw interrupted();
		}
	}

	private static FamilySearchException interrupted() {
		Thread.currentThread().interrupt();
		return new FamilySearchException(Reason.UPSTREAM, "Reading was interrupted. Try again.");
	}

}
