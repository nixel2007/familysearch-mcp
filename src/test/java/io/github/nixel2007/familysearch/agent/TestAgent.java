package io.github.nixel2007.familysearch.agent;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

import com.jayway.jsonpath.JsonPath;

import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.client.metadata.ClientIdMetadataDocumentResolver;
import org.springframework.security.oauth2.server.authorization.OAuth2ClientRegistration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.util.UriComponentsBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * An agent the server has never heard of: all it has is the address of its metadata
 * document.
 */
public record TestAgent(MockMvc mvc, String id, String callback) {

	public static final String CLAUDE = "https://claude.ai/oauth/test-client-metadata";

	public static final String CALLBACK = "https://claude.ai/api/mcp/auth_callback";

	private static final String VERIFIER = "verifier-verifier-verifier-verifier-verifier-1";

	public static TestAgent claude(MockMvc mvc) {
		return new TestAgent(mvc, CLAUDE, CALLBACK);
	}

	public static ClientIdMetadataDocumentResolver.Result claudeDocument() {
		return document(description(CLAUDE).build());
	}

	public static OAuth2ClientRegistration.Builder description(String id) {
		return OAuth2ClientRegistration.builder()
			.clientId(id)
			.clientName("Claude")
			.redirectUri(CALLBACK)
			.tokenEndpointAuthenticationMethod("none")
			.grantType("authorization_code")
			.grantType("refresh_token");
	}

	public static ClientIdMetadataDocumentResolver.Result document(OAuth2ClientRegistration description) {
		return new ClientIdMetadataDocumentResolver.Result(description,
				new ClientIdMetadataDocumentResolver.ResponseAttributes(300));
	}

	/**
	 * The whole way: the request, the confirmation and the exchange of the code.
	 */
	public String connect(RequestPostProcessor person) throws Exception {
		return JsonPath.read(connectAndGetTokens(person), "$.access_token");
	}

	public String connectAndGetTokens(RequestPostProcessor person) throws Exception {
		return exchange(allow(askedToConfirm(person), person));
	}

	public String askedToConfirm(RequestPostProcessor person) throws Exception {
		return confirmationPage(request(person));
	}

	public ResultActions request(RequestPostProcessor person) throws Exception {
		return this.mvc.perform(get(authorizeUri().build().toUri()).with(person).accept(MediaType.TEXT_HTML));
	}

	public static String confirmationPage(ResultActions answer) throws Exception {
		String page = redirect(answer);
		assertThat(page).contains("/connect?");
		return page;
	}

	public String allow(String confirmationPage, RequestPostProcessor person) throws Exception {
		String callback = redirect(answer(confirmationPage, person, Agents.SCOPE));
		assertThat(callback).startsWith(this.callback).contains("code=");
		return callback;
	}

	public ResultActions answer(String confirmationPage, RequestPostProcessor person, String... scopes)
			throws Exception {
		return this.mvc.perform(post("/oauth2/authorize").with(person)
			.param("client_id", this.id)
			.param("state", parameter(confirmationPage, "state"))
			.param("scope", scopes));
	}

	public String exchange(String callback) throws Exception {
		return this.mvc
			.perform(post("/oauth2/token").param("client_id", this.id)
				.param("grant_type", "authorization_code")
				.param("code", parameter(callback, "code"))
				.param("redirect_uri", this.callback)
				.param("code_verifier", VERIFIER)
				.param("resource", "http://localhost/mcp"))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
	}

	public ResultActions refresh(String tokens) throws Exception {
		return this.mvc.perform(post("/oauth2/token").param("client_id", this.id)
			.param("grant_type", "refresh_token")
			.param("refresh_token", JsonPath.<String>read(tokens, "$.refresh_token"))
			.param("resource", "http://localhost/mcp"));
	}

	public String refreshed(String tokens) throws Exception {
		return refresh(tokens).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	public UriComponentsBuilder authorizeUri() {
		return UriComponentsBuilder.fromPath("/oauth2/authorize")
			.queryParam("response_type", "code")
			.queryParam("client_id", this.id)
			.queryParam("state", "state-1")
			.queryParam("redirect_uri", this.callback)
			.queryParam("code_challenge", challenge())
			.queryParam("code_challenge_method", "S256")
			.queryParam("resource", "http://localhost/mcp");
	}

	public static String redirect(ResultActions answer) throws Exception {
		return answer.andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
	}

	private static String parameter(String uri, String name) {
		String value = UriComponentsBuilder.fromUri(URI.create(uri)).build().getQueryParams().getFirst(name);
		assertThat(value).as(name + " in " + uri).isNotBlank();
		return java.net.URLDecoder.decode(value, StandardCharsets.UTF_8);
	}

	private static String challenge() {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(VERIFIER.getBytes(StandardCharsets.US_ASCII));
			return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
