package io.github.nixel2007.familysearch.agent;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * MockMvc does not go to the error page, so a real server is needed to see what the
 * person sees.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = { "app.public-url=http://localhost", "app.client-secret=test-client-secret-1234567890",
				"app.allowed-emails=anna@gmail.com", "GOOGLE_CLIENT_ID=test-google-client",
				"GOOGLE_CLIENT_SECRET=test-google-secret",
				"app.data-dir=${java.io.tmpdir}/familysearch-mcp-test-${random.uuid}" })
class RefusalTests {

	@LocalServerPort
	private int port;

	@ParameterizedTest
	@CsvSource({
			"/oauth2/authorize?response_type=code&client_id=claude, 400, add it again with only the address of this server",
			"/oauth2/authorize?response_type=code&client_id=https://localhost:1/agent, 400, This agent cannot be connected",
			"/api/memories/unknown, 405, Something went wrong", "/session, 302, ''", "/error, 302, ''" })
	void refusalIsExplainedAndIsNotASignIn(String path, int status, String text) throws Exception {
		try (HttpClient browser = HttpClient.newHttpClient()) {
			HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + this.port + path))
				.header("Accept", "text/html")
				.build();

			HttpResponse<String> answer = browser.send(request, HttpResponse.BodyHandlers.ofString());

			assertThat(answer.statusCode()).isEqualTo(status);
			assertThat(answer.body()).contains(text).doesNotContain("Exception", "Whitelabel");
		}
	}

}
