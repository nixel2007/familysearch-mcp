package io.github.nixel2007.familysearch.client;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonInclude.Include;
import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;
import org.springframework.web.util.UriUtils;

/**
 * Gives access to the FamilySearch services and turns their refusals into clear errors.
 * The token never ends up in an error message.
 */
class FamilySearchHttp {

	private static final Logger log = LoggerFactory.getLogger(FamilySearchHttp.class);

	private static final Duration DEFAULT_RETRY_AFTER = Duration.ofSeconds(5);

	private static final Pattern ID = Pattern.compile("[A-Z0-9]{4}-[A-Z0-9]{3,4}");

	/**
	 * Dots only join parts, as in {@code person.KWCB-XXX.<change>}, so an id never leads
	 * to another address.
	 */
	private static final Pattern INNER_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]*(\\.[A-Za-z0-9_-]+)*");

	private static final Pattern PERSON_IN_URL = Pattern.compile("/persons/([A-Z0-9]{4}-[A-Z0-9]{3,4})(?![A-Z0-9])");

	/**
	 * Empty fields are left out, so a document only mentions what it changes.
	 */
	private static final JsonMapper JSON = JsonMapper.builder()
		.changeDefaultPropertyInclusion((inclusion) -> inclusion.withValueInclusion(Include.NON_EMPTY))
		.build();

	private final FamilySearchApi api;

	private final FamilySearchSite site;

	FamilySearchHttp(RestClient restClient) {
		RestClient configured = restClient.mutate()
			.configureMessageConverters((converters) -> converters.registerDefaults()
				.withJsonConverter(new JacksonJsonHttpMessageConverter(JSON)))
			// Errors are thrown by default, but a redirect is not an error for RestClient
			.defaultStatusHandler(HttpStatusCode::is3xxRedirection, (request, response) -> {
				throw new RestClientResponseException("Redirect", response.getStatusCode(), response.getStatusText(),
						response.getHeaders(), null, null);
			})
			.build();
		HttpServiceProxyFactory proxies = HttpServiceProxyFactory.builderFor(RestClientAdapter.create(configured))
			.build();
		this.api = proxies.createClient(FamilySearchApi.class);
		this.site = proxies.createClient(FamilySearchSite.class);
	}

	FamilySearchApi api() {
		return this.api;
	}

	FamilySearchSite site() {
		return this.site;
	}

	static String bearer(String token) {
		return "Bearer " + token;
	}

	/**
	 * Headers carry only ASCII. FamilySearch decodes a percent-encoded reason and refuses
	 * raw UTF-8.
	 */
	static String encoded(String reason) {
		return UriUtils.encode(reason, StandardCharsets.UTF_8);
	}

	GedcomxDocument read(String subject, Supplier<GedcomxDocument> request) {
		return read(subject, GedcomxDocument.EMPTY, request);
	}

	/**
	 * @param nothing what to return for an answer without a body: it means that nothing is
	 * attached or found
	 */
	<T> T read(String subject, T nothing, Supplier<T> request) {
		return Optional.ofNullable(call(subject, request)).orElse(nothing);
	}

	/**
	 * Whether FamilySearch takes a POST at this address, and its explanation if it does
	 * not.
	 */
	Permission permission(String subject, Supplier<ResponseEntity<Void>> request) {
		HttpHeaders headers = call(subject, request).getHeaders();
		return new Permission(headers.getAllow().contains(HttpMethod.POST),
				String.join("; ", headers.getOrEmpty(HttpHeaders.WARNING)));
	}

	record Permission(boolean granted, String warning) {
	}

	private static <T> T call(String subject, Supplier<T> request) {
		try {
			return request.get();
		}
		catch (RestClientResponseException ex) {
			throw refusal(ex, subject, false);
		}
		catch (ResourceAccessException ex) {
			throw new FamilySearchException(Reason.UPSTREAM, "FamilySearch is not responding. Try again later.");
		}
		catch (RestClientException ex) {
			log.warn("Unexpected answer from FamilySearch: {}", whatIsWrong(ex));
			throw new FamilySearchException(Reason.UPSTREAM,
					"FamilySearch gave an answer that this server cannot read: " + subject + ".");
		}
	}

	/**
	 * Names only the field that did not fit: the message itself may quote personal data.
	 */
	private static String whatIsWrong(RestClientException failure) {
		Throwable cause = failure.getMostSpecificCause();
		return (cause instanceof JacksonException json) ? json.getPathReference() : cause.getClass().getSimpleName();
	}

	Written write(String subject, Supplier<ResponseEntity<Void>> request) {
		try {
			HttpHeaders headers = request.get().getHeaders();
			return new Written(headers.getFirst("X-Entity-Id"), headers.getLocation());
		}
		catch (RestClientResponseException ex) {
			throw refusal(ex, subject, true);
		}
		catch (ResourceAccessException ex) {
			throw new FamilySearchException(Reason.UPSTREAM, "FamilySearch did not respond: " + subject
					+ ". The edit may have gone through, so read the profile again before retrying.");
		}
	}

	/**
	 * What FamilySearch says it created: the id comes in a header or ends the address.
	 */
	record Written(String entityId, URI location) {

		String id() {
			if (this.entityId != null) {
				return this.entityId;
			}
			if (this.location == null) {
				return null;
			}
			String path = this.location.getPath();
			return path.substring(path.lastIndexOf('/') + 1);
		}
	}

	static void requireReason(String reason) {
		if (!StringUtils.hasText(reason)) {
			throw new IllegalArgumentException("Give a reason: it goes into the FamilySearch change history.");
		}
	}

	static boolean isId(String id) {
		return id != null && ID.matcher(id).matches();
	}

	static String requireId(String id) {
		if (!isId(id)) {
			throw new FamilySearchException(Reason.NOT_FOUND,
					"An id must look like KWCB-XXX, as in the address of the page.");
		}
		return id;
	}

	/**
	 * Id of a fact, name, note, source reference, memory or change.
	 */
	static String requireInnerId(String id) {
		if (id == null || !INNER_ID.matcher(id).matches()) {
			throw new FamilySearchException(Reason.NOT_FOUND, "Not a valid id: " + id + ".");
		}
		return id;
	}

	static FamilySearchException notFound(String subject) {
		return new FamilySearchException(Reason.NOT_FOUND, "FamilySearch did not find: " + subject + ".");
	}

	private static FamilySearchException refusal(RestClientResponseException response, String subject,
			boolean writing) {
		HttpHeaders headers = Optional.ofNullable(response.getResponseHeaders()).orElseGet(HttpHeaders::new);
		HttpStatusCode status = response.getStatusCode();
		String details = warnings(headers);
		return switch (status.value()) {
			case 301 -> new MergedException(survivor(headers.getLocation()));
			case 401 -> new FamilySearchException(Reason.SESSION_EXPIRED,
					"The FamilySearch session has expired. Open FamilySearch in a browser or submit a new token "
							+ "on this server's /session page.");
			case 403 -> new FamilySearchException(Reason.FORBIDDEN,
					"FamilySearch denied access (403): " + subject + "." + details);
			case 404 -> notFound(subject);
			case 410 -> new FamilySearchException(Reason.DELETED, "Deleted from the tree: " + subject + ".");
			case 429 -> new ThrottledException(retryAfter(headers));
			default -> {
				if (writing && status.is4xxClientError()) {
					yield new FamilySearchException(Reason.REJECTED,
							"FamilySearch rejected the edit (" + status.value() + "): " + subject + "." + details);
				}
				if (status.value() == 400) {
					yield notFound(subject);
				}
				yield new FamilySearchException(Reason.UPSTREAM,
						"FamilySearch returned HTTP " + status.value() + ": " + subject + "." + details);
			}
		};
	}

	private static String warnings(HttpHeaders headers) {
		List<String> warnings = headers.getOrEmpty(HttpHeaders.WARNING);
		return warnings.isEmpty() ? "" : " Reason: " + String.join("; ", warnings);
	}

	private static String survivor(URI location) {
		Matcher matcher = PERSON_IN_URL.matcher(String.valueOf(location));
		return matcher.find() ? matcher.group(1) : null;
	}

	private static Duration retryAfter(HttpHeaders headers) {
		String seconds = headers.getFirst(HttpHeaders.RETRY_AFTER);
		return (seconds != null && seconds.matches("\\d{1,6}")) ? Duration.ofSeconds(Math.max(1, Long.parseLong(seconds)))
				: DEFAULT_RETRY_AFTER;
	}

}
