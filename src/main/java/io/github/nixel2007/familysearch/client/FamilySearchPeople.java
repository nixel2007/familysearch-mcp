package io.github.nixel2007.familysearch.client;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import io.github.nixel2007.familysearch.client.PeopleView.Card;
import io.github.nixel2007.familysearch.client.PeopleView.Child;
import io.github.nixel2007.familysearch.client.PeopleView.Failure;
import io.github.nixel2007.familysearch.client.PeopleView.Parents;
import io.github.nixel2007.familysearch.client.PeopleView.Spouse;
import io.github.nixel2007.familysearch.client.RelativesView.ParentsView;
import io.github.nixel2007.familysearch.client.RelativesView.RelativeView;
import tools.jackson.databind.JsonNode;

import org.springframework.web.client.RestClient;

/**
 * Reads many people in one go. The people themselves come in one request, but
 * FamilySearch gives relatives only one person at a time.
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
		List<String> ids = (personIds != null) ? personIds.stream().distinct().toList() : List.of();
		if (ids.isEmpty() || ids.size() > MAX_PEOPLE) {
			throw new IllegalArgumentException("Give from 1 to " + MAX_PEOPLE + " person ids.");
		}
		return new Reading(token, includeRelatives).read(ids);
	}

	/**
	 * One call. Once the session has expired or the wait is too long, nothing more is sent.
	 */
	private final class Reading {

		private final FamilySearchApi api = FamilySearchPeople.this.http.api();

		private final String bearer;

		private final boolean includeRelatives;

		private final Instant deadline = Instant.now().plus(PATIENCE);

		private final AtomicReference<FamilySearchException> stopped = new AtomicReference<>();

		private Reading(String token, boolean includeRelatives) {
			this.bearer = FamilySearchHttp.bearer(token);
			this.includeRelatives = includeRelatives;
		}

		private PeopleView read(List<String> ids) {
			Map<String, JsonNode> listed = readList(ids.stream().filter(FamilySearchHttp::isId).toList());
			List<Callable<Card>> tasks = ids.stream()
				.<Callable<Card>>map((id) -> () -> card(id, listed.get(id)))
				.toList();
			List<Card> people = new ArrayList<>();
			List<Failure> failed = new ArrayList<>();
			try (ExecutorService executor = Executors.newFixedThreadPool(FamilySearchPeople.this.parallelism)) {
				List<Future<Card>> results = executor.invokeAll(tasks);
				for (int i = 0; i < results.size(); i++) {
					try {
						people.add(results.get(i).get());
					}
					catch (ExecutionException ex) {
						failed.add(new Failure(ids.get(i), reason(ex)));
					}
				}
			}
			catch (InterruptedException ex) {
				throw interrupted();
			}
			return new PeopleView(people, failed);
		}

		/**
		 * Whoever is missing here is read alone later, which also tells why.
		 */
		private Map<String, JsonNode> readList(List<String> ids) {
			Map<String, JsonNode> people = new HashMap<>();
			if (ids.isEmpty()) {
				return people;
			}
			try {
				read("list of people", () -> this.api.persons(this.bearer, String.join(",", ids))).path("persons")
					.valueStream()
					.forEach((person) -> people.put(Gedcomx.text(person.path("id")), person));
			}
			catch (FamilySearchException ex) {
				rethrowIfSessionExpired(ex);
			}
			return people;
		}

		private Card card(String requestedId, JsonNode listed) {
			String id = requestedId;
			JsonNode person = listed;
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
			PersonView view = Gedcomx.person(id, person);
			if (!this.includeRelatives) {
				return new Card(id, requestedId, view.gender(), view.living(), view.names(), view.facts(), null, null,
						null);
			}
			RelativesView family = readFamily(id);
			return new Card(id, requestedId, view.gender(), view.living(), view.names(), view.facts(), parents(family),
					spouses(family), children(family));
		}

		private JsonNode readAlone(String id) {
			FamilySearchHttp.requireId(id);
			String subject = "person " + id;
			JsonNode person = read(subject, () -> this.api.person(this.bearer, id)).path("persons").path(0);
			if (person.isMissingNode()) {
				throw FamilySearchHttp.notFound(subject);
			}
			return person;
		}

		private RelativesView readFamily(String id) {
			return Gedcomx.relatives(id, read("family of " + id, () -> this.api.families(this.bearer, id)));
		}

		private JsonNode read(String subject, Supplier<JsonNode> request) {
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
