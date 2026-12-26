package io.github.nixel2007.familysearch.client;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonInclude.Include;
import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriUtils;

/**
 * Sends requests to FamilySearch and turns refusals into clear errors. The token never
 * ends up in an error message.
 */
class FamilySearchHttp {

	static final String FS_JSON = "application/x-fs-v1+json";

	private static final String REASON = "X-Reason";

	private static final Duration DEFAULT_RETRY_AFTER = Duration.ofSeconds(5);

	private static final Pattern ID = Pattern.compile("[A-Z0-9]{4}-[A-Z0-9]{3,4}");

	/**
	 * Dots only join parts, as in {@code person.KWCB-XXX.<change>}, so an id never leads
	 * to another address.
	 */
	private static final Pattern INNER_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]*(\\.[A-Za-z0-9_-]+)*");

	private static final Pattern PERSON_IN_URL = Pattern.compile("/persons/([A-Z0-9]{4}-[A-Z0-9]{3,4})(?![A-Z0-9])");

	private final RestClient restClient;

	private final JsonMapper jsonMapper = JsonMapper.builder()
		.changeDefaultPropertyInclusion((inclusion) -> inclusion.withValueInclusion(Include.NON_EMPTY))
		.build();

	FamilySearchHttp(RestClient restClient) {
		this.restClient = restClient;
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

	JsonNode get(String token, String path, String subject) {
		return get(token, path, Map.of(), FS_JSON, subject);
	}

	JsonNode get(String token, String path, Map<String, Object> parameters, String accept, String subject) {
		try {
			return this.restClient.get()
				.uri(withQuery(path, parameters), parameters)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
				.header(HttpHeaders.ACCEPT, accept)
				.exchange((request, response) -> {
					check(response.getStatusCode(), response.getHeaders(), subject, false);
					return this.jsonMapper.readTree(response.getBody().readAllBytes());
				});
		}
		catch (ResourceAccessException ex) {
			throw new FamilySearchException(Reason.UPSTREAM, "FamilySearch is not responding. Try again later.");
		}
		catch (JacksonException ex) {
			throw new FamilySearchException(Reason.UPSTREAM, "FamilySearch did not return JSON: " + subject + ".");
		}
	}

	Written post(String token, String path, GedcomxDocument body, String subject) {
		return send(this.restClient.post()
			.uri(path)
			.header(HttpHeaders.CONTENT_TYPE, FS_JSON)
			.body(this.jsonMapper.writeValueAsBytes(body)), token, subject);
	}

	/**
	 * For documents that have no place for a reason, such as a merge.
	 */
	Written post(String token, String path, GedcomxDocument body, String reason, String subject) {
		return send(this.restClient.post()
			.uri(path)
			.header(HttpHeaders.CONTENT_TYPE, FS_JSON)
			.header(REASON, encoded(reason))
			.body(this.jsonMapper.writeValueAsBytes(body)), token, subject);
	}

	/**
	 * For actions that need nothing but an address, such as restoring.
	 */
	void post(String token, String path, String reason, String subject) {
		send(this.restClient.post()
			.uri(path)
			.header(HttpHeaders.CONTENT_TYPE, FS_JSON)
			.header(REASON, encoded(reason)), token, subject);
	}

	/**
	 * For the website's own services, which take plain JSON.
	 */
	void put(String token, String url, Record body, String subject) {
		send(this.restClient.put()
			.uri(url)
			.contentType(MediaType.APPLICATION_JSON)
			.body(this.jsonMapper.writeValueAsBytes(body)), token, MediaType.APPLICATION_JSON_VALUE, subject);
	}

	Written upload(String token, String path, Map<String, Object> parameters, MediaType mediaType, byte[] content,
			String subject) {
		String filename = "memory." + mediaType.getSubtype();
		return send(this.restClient.post()
			.uri(withQuery(path, parameters), parameters)
			.contentType(mediaType)
			.header(HttpHeaders.CONTENT_DISPOSITION,
					ContentDisposition.attachment().filename(filename).build().toString())
			.body(content), token, subject);
	}

	/**
	 * Whether FamilySearch takes a POST at this address, and its explanation if it does
	 * not.
	 */
	Permission permission(String token, String path, String subject) {
		try {
			return this.restClient.options()
				.uri(path)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
				.header(HttpHeaders.ACCEPT, FS_JSON)
				.exchange((request, response) -> {
					HttpHeaders headers = response.getHeaders();
					check(response.getStatusCode(), headers, subject, false);
					return new Permission(headers.getAllow().contains(HttpMethod.POST),
							String.join("; ", headers.getOrEmpty(HttpHeaders.WARNING)));
				});
		}
		catch (ResourceAccessException ex) {
			throw new FamilySearchException(Reason.UPSTREAM, "FamilySearch is not responding. Try again later.");
		}
	}

	record Permission(boolean granted, String warning) {
	}

	/**
	 * A deletion has no body, so the reason goes in a header.
	 */
	void delete(String token, String path, String reason, String subject) {
		send(this.restClient.method(HttpMethod.DELETE)
			.uri(path)
			.contentType(MediaType.parseMediaType(FS_JSON))
			.header(REASON, encoded(reason)), token, subject);
	}

	/**
	 * Headers carry only ASCII. FamilySearch decodes a percent-encoded reason and refuses
	 * raw UTF-8.
	 */
	private static String encoded(String reason) {
		return UriUtils.encode(reason, StandardCharsets.UTF_8);
	}

	/**
	 * Values are substituted as template variables, so they are fully encoded.
	 */
	private static String withQuery(String path, Map<String, Object> parameters) {
		if (parameters.isEmpty()) {
			return path;
		}
		return parameters.keySet()
			.stream()
			.map((name) -> name + "={" + name + "}")
			.collect(Collectors.joining("&", path + "?", ""));
	}

	private Written send(RestClient.RequestHeadersSpec<?> request, String token, String subject) {
		return send(request, token, FS_JSON, subject);
	}

	private Written send(RestClient.RequestHeadersSpec<?> request, String token, String accept, String subject) {
		try {
			return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
				.header(HttpHeaders.ACCEPT, accept)
				.exchange((sent, response) -> {
					check(response.getStatusCode(), response.getHeaders(), subject, true);
					return new Written(response.getHeaders().getFirst("X-Entity-Id"),
							response.getHeaders().getLocation());
				});
		}
		catch (ResourceAccessException ex) {
			throw new FamilySearchException(Reason.UPSTREAM, "FamilySearch did not respond: " + subject
					+ ". The edit may have gone through, so read the profile again before retrying.");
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

	private static void check(HttpStatusCode status, HttpHeaders headers, String subject, boolean writing) {
		String details = warnings(headers);
		switch (status.value()) {
			case 200, 201, 204 -> {
				// 204 is an empty answer: nothing attached, nothing found, or edit accepted
			}
			case 301 -> throw new MergedException(survivor(headers.getLocation()));
			case 401 -> throw new FamilySearchException(Reason.SESSION_EXPIRED,
					"The FamilySearch session has expired. Open FamilySearch in a browser or submit a new token "
							+ "on this server's /session page.");
			case 403 -> throw new FamilySearchException(Reason.FORBIDDEN,
					"FamilySearch denied access (403): " + subject + "." + details);
			case 404 -> throw notFound(subject);
			case 410 -> throw new FamilySearchException(Reason.DELETED, "Deleted from the tree: " + subject + ".");
			case 429 -> throw new ThrottledException(retryAfter(headers));
			default -> {
				if (writing && status.is4xxClientError()) {
					throw new FamilySearchException(Reason.REJECTED,
							"FamilySearch rejected the edit (" + status.value() + "): " + subject + "." + details);
				}
				if (status.value() == 400) {
					throw notFound(subject);
				}
				throw new FamilySearchException(Reason.UPSTREAM,
						"FamilySearch returned HTTP " + status.value() + ": " + subject + "." + details);
			}
		}
	}

	private static String warnings(HttpHeaders headers) {
		List<String> warnings = headers.getOrEmpty("Warning");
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
