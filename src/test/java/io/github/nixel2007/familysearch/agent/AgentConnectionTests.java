package io.github.nixel2007.familysearch.agent;

import java.net.URI;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.client.metadata.ClientIdMetadataDocumentResolver;
import org.springframework.security.oauth2.server.authorization.OAuth2ClientRegistration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.client.ResourceAccessException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Any agent may ask to connect, so these tests are mostly about what must not happen.
 */
@SpringBootTest(properties = { "app.public-url=http://localhost", "app.client-secret=test-client-secret-1234567890",
		"app.allowed-emails=anna@gmail.com,boris@gmail.com", "GOOGLE_CLIENT_ID=test-google-client",
		"GOOGLE_CLIENT_SECRET=test-google-secret",
		"app.data-dir=${java.io.tmpdir}/familysearch-mcp-test-${random.uuid}" })
@AutoConfigureMockMvc
class AgentConnectionTests {

	private static final RequestPostProcessor ANNA = user("anna@gmail.com");

	private static final RequestPostProcessor BORIS = user("boris@gmail.com");

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcOperations jdbc;

	/**
	 * Stands in for the web where agents publish their documents.
	 */
	@MockitoBean
	private ClientIdMetadataDocumentResolver documents;

	private TestAgent claude;

	@BeforeEach
	void claudePublishesItsDocument() throws Exception {
		given(this.documents.resolve(URI.create(TestAgent.CLAUDE))).willReturn(TestAgent.claudeDocument());
		this.claude = TestAgent.claude(this.mvc);
	}

	@Test
	void serverSaysThatAgentsNeedNoRegistration() throws Exception {
		this.mvc.perform(get("/.well-known/oauth-authorization-server"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.client_id_metadata_document_supported").value(true))
			.andExpect(jsonPath("$.token_endpoint_auth_methods_supported", contains("none")))
			.andExpect(jsonPath("$.grant_types_supported", contains("authorization_code", "refresh_token")))
			.andExpect(jsonPath("$.scopes_supported", contains("familysearch")))
			.andExpect(jsonPath("$.registration_endpoint").doesNotExist());
		this.mvc.perform(get("/.well-known/oauth-protected-resource/mcp"))
			.andExpect(jsonPath("$.scopes_supported", contains("familysearch")));
	}

	@Test
	void unknownAgentConnectsAndRefreshesItsToken() throws Exception {
		String tokens = this.claude.connectAndGetTokens(ANNA);

		listTools(tokens).andExpect(status().isOk());
		listTools(this.claude.refreshed(tokens)).andExpect(status().isOk());
	}

	@Test
	void pageShowsWhoAsksAndCannotBeFramed() throws Exception {
		this.mvc.perform(get(URI.create(this.claude.askedToConfirm(ANNA))).with(ANNA))
			.andExpect(status().isOk())
			.andExpect(header().string("X-Frame-Options", "DENY"))
			.andExpect(content().string(allOf(containsString("Claude"), containsString("claude.ai"),
					containsString("anna@gmail.com"), not(containsString("on this computer")))));
	}

	@Test
	void nameFromTheDocumentIsOnlyText() throws Exception {
		TestAgent agent = publish("https://agent.example/one", (it) -> it.clientName("<script>alert(1)</script>"));

		this.mvc.perform(get(URI.create(agent.askedToConfirm(ANNA))).with(ANNA))
			.andExpect(content().string(allOf(containsString("agent.example"), not(containsString("<script>")))));
	}

	/**
	 * Otherwise someone could start a connection in their own Claude, send the link to a
	 * person who already uses Claude here, and get in without a single question.
	 */
	@Test
	void earlierConsentDoesNotReplaceTheQuestion() throws Exception {
		this.claude.connect(ANNA);

		assertThat(this.claude.askedToConfirm(ANNA)).contains("/connect?");
	}

	@Test
	void cancelIsCancelEvenAfterAnEarlierConsent() throws Exception {
		this.claude.connect(ANNA);

		String callback = TestAgent.redirect(this.claude.answer(this.claude.askedToConfirm(ANNA), ANNA));

		assertThat(callback).startsWith(TestAgent.CALLBACK).contains("error=access_denied").doesNotContain("code=");
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "openid", "offline_access", "something else" })
	void noScopeAvoidsTheQuestion(String scope) throws Exception {
		String page = TestAgent.confirmationPage(this.mvc
			.perform(get(this.claude.authorizeUri().queryParam("scope", scope).build().encode().toUri()).with(ANNA)));

		String tokens = this.claude.exchange(this.claude.allow(page, ANNA));

		assertThat(JsonPath.<String>read(tokens, "$.scope")).isEqualTo("familysearch");
	}

	@Test
	void onePersonCannotAnswerForAnother() throws Exception {
		String annasPage = this.claude.askedToConfirm(ANNA);

		this.mvc.perform(get(URI.create(annasPage)).with(BORIS)).andExpect(status().isBadRequest());
		this.claude.answer(annasPage, BORIS, "familysearch").andExpect(status().isBadRequest());
	}

	@Test
	void personOutsideTheListGetsNoToken() throws Exception {
		RequestPostProcessor stranger = user("stranger@gmail.com");
		String callback = this.claude.allow(this.claude.askedToConfirm(stranger), stranger);

		this.mvc
			.perform(post("/oauth2/token").param("client_id", TestAgent.CLAUDE)
				.param("grant_type", "authorization_code")
				.param("code", callback.replaceAll(".*code=([^&]+).*", "$1"))
				.param("redirect_uri", TestAgent.CALLBACK)
				.param("code_verifier", "verifier-verifier-verifier-verifier-verifier-1"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("invalid_grant"));
	}

	@Test
	void codeGoesOnlyToAnAddressFromTheDocument() throws Exception {
		new TestAgent(this.mvc, TestAgent.CLAUDE, "https://evil.example/callback").request(ANNA)
			.andExpect(status().isBadRequest());
		new TestAgent(this.mvc, TestAgent.CLAUDE, TestAgent.CALLBACK + "/../other").request(ANNA)
			.andExpect(status().isBadRequest());
	}

	@Test
	void requestWithoutProofKeyIsRefused() throws Exception {
		String callback = TestAgent.redirect(this.mvc
			.perform(get(this.claude.authorizeUri().replaceQueryParam("code_challenge").build().toUri()).with(ANNA)));

		assertThat(callback).startsWith(TestAgent.CALLBACK).contains("error=invalid_request");
	}

	static Stream<Arguments> badDocuments() {
		return Stream.of(arguments("https://bad.example/other-id", change((it) -> it.clientId("https://claude.ai/x"))),
				arguments("https://bad.example/secret", change((it) -> it.clientSecret("secret"))),
				arguments("https://bad.example/key", change((it) -> it.tokenEndpointAuthenticationMethod("private_key_jwt"))),
				arguments("https://bad.example/plain", change((it) -> it.redirectUri("http://bad.example/callback"))),
				arguments("https://bad.example/script", change((it) -> it.redirectUri("javascript:alert(1)"))));
	}

	private static UnaryOperator<OAuth2ClientRegistration.Builder> change(
			UnaryOperator<OAuth2ClientRegistration.Builder> change) {
		return change;
	}

	@ParameterizedTest
	@MethodSource("badDocuments")
	void agentWithABadDocumentIsRefused(String id, UnaryOperator<OAuth2ClientRegistration.Builder> change)
			throws Exception {
		publish(id, change).request(ANNA).andExpect(status().isBadRequest());
	}

	@ParameterizedTest
	@ValueSource(strings = { "claude", "http://claude.ai/oauth/client", "https://claude.ai", "https://user@claude.ai/x",
			"https://claude.ai/a/../b", "file:///etc/passwd" })
	void addressThatCannotBeADocumentIsNotRequested(String id) throws Exception {
		new TestAgent(this.mvc, id, TestAgent.CALLBACK).request(ANNA).andExpect(status().isBadRequest());

		then(this.documents).should(never()).resolve(any());
	}

	@Test
	void longAddressFitsAndTooLongIsRefused() throws Exception {
		String tokens = publish("https://agent.example/" + "a".repeat(300), (it) -> it).connectAndGetTokens(ANNA);
		listTools(tokens).andExpect(status().isOk());

		publish("https://agent.example/" + "a".repeat(600), (it) -> it).request(ANNA)
			.andExpect(status().isBadRequest());
	}

	@Test
	void unreachableDocumentIsATemporaryError() throws Exception {
		String id = "https://down.example/agent";
		given(this.documents.resolve(URI.create(id))).willThrow(new ResourceAccessException("timeout"));
		TestAgent agent = new TestAgent(this.mvc, id, TestAgent.CALLBACK);

		agent.request(ANNA).andExpect(status().isBadRequest());
		agent.refresh("{\"refresh_token\": \"any\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("temporarily_unavailable"));
	}

	@Test
	void agentOnTheComputerMayUseAnyPortAndThePageWarnsAboutIt() throws Exception {
		String id = "https://claude.ai/oauth/test-local-client";
		publish(id, (it) -> it.redirectUris((uris) -> {
			uris.clear();
			uris.add("http://localhost/callback");
		}));
		TestAgent local = new TestAgent(this.mvc, id, "http://localhost:3118/callback");

		this.mvc.perform(get(URI.create(local.askedToConfirm(ANNA))).with(ANNA))
			.andExpect(content().string(allOf(containsString("localhost:3118"), containsString("on this computer"))));
		listTools(local.connectAndGetTokens(ANNA)).andExpect(status().isOk());

		new TestAgent(this.mvc, id, "http://localhost:3118/other").request(ANNA).andExpect(status().isBadRequest());
	}

	@Test
	void refreshTokenWorksOnceAndARetryDoesNotBreakTheConnection() throws Exception {
		String first = this.claude.connectAndGetTokens(ANNA);
		String second = this.claude.refreshed(first);

		this.claude.refresh(first)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("invalid_grant"));

		this.claude.refreshed(second);
	}

	@Test
	void usedRefreshTokenThatComesBackLaterEndsTheConnection() throws Exception {
		String stolen = this.claude.connectAndGetTokens(ANNA);
		String current = this.claude.refreshed(stolen);
		this.jdbc.update("UPDATE oauth2_authorization SET "
				+ "refresh_token_issued_at = DATEADD('MINUTE', -5, refresh_token_issued_at)");

		this.claude.refresh(stolen).andExpect(status().isBadRequest());

		this.claude.refresh(current)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.error").value("invalid_grant"));
	}

	@Test
	void refreshTokenIsUselessToAnotherAgent() throws Exception {
		String tokens = this.claude.connectAndGetTokens(ANNA);
		TestAgent other = publish("https://other.example/agent", (it) -> it);

		other.refresh(tokens).andExpect(status().isBadRequest());

		this.claude.refreshed(tokens);
	}

	@Test
	void refreshTokenDoesNotOpenOtherEndpoints() throws Exception {
		String tokens = this.claude.connectAndGetTokens(ANNA);
		for (String endpoint : new String[] { "/oauth2/introspect", "/oauth2/par" }) {
			ResultActions answer = this.mvc
				.perform(post(endpoint).param("client_id", TestAgent.CLAUDE)
					.param("grant_type", "refresh_token")
					.param("refresh_token", JsonPath.<String>read(tokens, "$.refresh_token"))
					.param("token", JsonPath.<String>read(tokens, "$.access_token")));

			// Not recognized as an agent, so it is sent to sign in like anyone else
			assertThat(TestAgent.redirect(answer)).endsWith("/oauth2/authorization/google");
		}
	}

	private TestAgent publish(String id, UnaryOperator<OAuth2ClientRegistration.Builder> change) throws Exception {
		given(this.documents.resolve(URI.create(id)))
			.willReturn(TestAgent.document(change.apply(TestAgent.description(id)).build()));
		return new TestAgent(this.mvc, id, TestAgent.CALLBACK);
	}

	private ResultActions listTools(String tokens) throws Exception {
		return this.mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON)
			.accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + JsonPath.<String>read(tokens, "$.access_token"))
			.content("{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"tools/list\", \"params\": {}}"));
	}

}
