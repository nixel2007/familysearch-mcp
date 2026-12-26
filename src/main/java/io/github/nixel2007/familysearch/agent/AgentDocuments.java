package io.github.nixel2007.familysearch.agent;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;

import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.FilteredHostException;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.http.client.HttpRedirects;
import org.springframework.boot.http.client.InetAddressFilter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.client.metadata.ClientIdMetadataDocumentResolver;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.client.metadata.InvalidClientMetadataException;
import org.springframework.security.oauth2.server.authorization.OAuth2ClientRegistration;
import org.springframework.security.oauth2.server.authorization.http.converter.OAuth2ClientRegistrationHttpMessageConverter;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Downloads the documents in which agents describe themselves. The address comes from a
 * stranger, so only public addresses are requested, redirects are not followed, and both
 * the time and the size are limited.
 */
public class AgentDocuments implements ClientIdMetadataDocumentResolver {

	private static final int MAX_SIZE = 64 * 1024;

	private static final Duration TIMEOUT = Duration.ofSeconds(4);

	/**
	 * {@link Agents} has its own cache.
	 */
	private static final ResponseAttributes NOT_CACHED = new ResponseAttributes(-1);

	private final OAuth2ClientRegistrationHttpMessageConverter converter = new OAuth2ClientRegistrationHttpMessageConverter();

	private final RestClient web;

	public AgentDocuments() {
		this(InetAddressFilter.externalAddresses());
	}

	AgentDocuments(InetAddressFilter addresses) {
		HttpClientSettings settings = HttpClientSettings.defaults()
			.withInetAddressFilter(addresses)
			.withRedirects(HttpRedirects.DONT_FOLLOW)
			.withTimeouts(TIMEOUT, TIMEOUT);
		this.web = RestClient.builder()
			.requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(settings))
			.build();
	}

	/**
	 * @throws ResourceAccessException if the document cannot be downloaded right now
	 */
	@Override
	public Result resolve(URI address) throws InvalidClientMetadataException {
		try {
			OAuth2ClientRegistration description = this.web.get()
				.uri(address)
				.accept(MediaType.APPLICATION_JSON)
				.exchange((request, response) -> read(response));
			return new Result(description, NOT_CACHED);
		}
		catch (HttpMessageNotReadableException | FilteredHostException | IllegalArgumentException ex) {
			throw new InvalidClientMetadataException("The agent's address does not lead to its description",
					address.toString(), ex);
		}
	}

	private OAuth2ClientRegistration read(ClientHttpResponse response) throws IOException {
		if (response.getStatusCode().is5xxServerError()) {
			throw new ResourceAccessException("The agent's site answered " + response.getStatusCode());
		}
		Document document = new Document(response.getHeaders(), response.getBody().readNBytes(MAX_SIZE + 1));
		if (!response.getStatusCode().is2xxSuccessful() || document.content().length > MAX_SIZE) {
			throw new HttpMessageNotReadableException("Status " + response.getStatusCode() + " or too large", document);
		}
		return this.converter.read(OAuth2ClientRegistration.class, document);
	}

	private record Document(HttpHeaders headers, byte[] content) implements HttpInputMessage {

		@Override
		public HttpHeaders getHeaders() {
			return this.headers;
		}

		@Override
		public InputStream getBody() {
			return new ByteArrayInputStream(this.content);
		}

	}

}
