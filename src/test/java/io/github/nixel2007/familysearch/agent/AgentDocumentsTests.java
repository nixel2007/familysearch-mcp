package io.github.nixel2007.familysearch.agent;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.boot.http.client.InetAddressFilter;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.client.metadata.InvalidClientMetadataException;
import org.springframework.security.oauth2.server.authorization.OAuth2ClientRegistration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * The address of a document comes from a stranger, so the request must not reach the
 * network the server lives in.
 */
class AgentDocumentsTests {

	private static final String DOCUMENT = """
			{"client_id": "https://agent.example/a", "client_name": "Agent",
			 "redirect_uris": ["https://agent.example/callback"], "token_endpoint_auth_method": "none",
			 "unknown_field": {"a": 1}%s}""";

	private final List<String> requested = new CopyOnWriteArrayList<>();

	private HttpServer server;

	@BeforeEach
	void start() throws IOException {
		this.server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		answer("/document", 200, DOCUMENT.formatted(""));
		answer("/large", 200, DOCUMENT.formatted(", \"padding\": \"" + "a".repeat(100_000) + "\""));
		answer("/missing", 404, "{}");
		answer("/page", 200, "<html>");
		this.server.createContext("/moved", (exchange) -> {
			this.requested.add(exchange.getRequestURI().getPath());
			exchange.getResponseHeaders().add("Location", "/document");
			exchange.sendResponseHeaders(302, -1);
			exchange.close();
		});
		this.server.start();
	}

	@AfterEach
	void stop() {
		this.server.stop(0);
	}

	@ParameterizedTest
	@ValueSource(strings = { "127.0.0.1", "localhost" })
	void addressInsideTheNetworkIsNotRequested(String host) {
		AgentDocuments documents = new AgentDocuments();

		assertThatExceptionOfType(InvalidClientMetadataException.class)
			.isThrownBy(() -> documents.resolve(address(host, "/document")));

		assertThat(this.requested).isEmpty();
	}

	@Test
	void addressWithoutAHostIsRefused() {
		assertThatExceptionOfType(InvalidClientMetadataException.class)
			.isThrownBy(() -> new AgentDocuments().resolve(URI.create("https:/document")));
	}

	@Test
	void documentIsRead() throws InvalidClientMetadataException {
		OAuth2ClientRegistration agent = reader().resolve(address("127.0.0.1", "/document")).clientRegistration();

		assertThat(agent.getClientId()).isEqualTo("https://agent.example/a");
		assertThat(agent.getClientName()).isEqualTo("Agent");
		assertThat(agent.getRedirectUris()).containsExactly("https://agent.example/callback");
	}

	@ParameterizedTest
	@ValueSource(strings = { "/moved", "/large", "/missing", "/page" })
	void anythingButASmallDocumentIsRefused(String path) {
		assertThatExceptionOfType(InvalidClientMetadataException.class)
			.isThrownBy(() -> reader().resolve(address("127.0.0.1", path)));

		assertThat(this.requested).containsExactly(path);
	}

	private static AgentDocuments reader() {
		return new AgentDocuments(InetAddressFilter.all());
	}

	private URI address(String host, String path) {
		return URI.create("http://" + host + ":" + this.server.getAddress().getPort() + path);
	}

	private void answer(String path, int status, String body) {
		this.server.createContext(path, (exchange) -> {
			this.requested.add(exchange.getRequestURI().getPath());
			byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json");
			exchange.sendResponseHeaders(status, bytes.length);
			exchange.getResponseBody().write(bytes);
			exchange.close();
		});
	}

}
