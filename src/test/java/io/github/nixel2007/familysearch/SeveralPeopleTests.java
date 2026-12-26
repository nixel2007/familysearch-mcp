package io.github.nixel2007.familysearch;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.jayway.jsonpath.JsonPath;
import io.github.nixel2007.familysearch.client.EditView;
import io.github.nixel2007.familysearch.client.FamilySearchClient;
import io.github.nixel2007.familysearch.client.FamilySearchMemories;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.oauth2.client.endpoint.OAuth2AccessTokenResponseClient;
import org.springframework.security.oauth2.client.endpoint.OAuth2AuthorizationCodeGrantRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoderFactory;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriComponentsBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * One server, several people: each signs in with Google and works in their own
 * FamilySearch account.
 */
@SpringBootTest(properties = { "app.public-url=http://localhost", "app.client-secret=test-client-secret-1234567890",
		"app.allowed-emails=anna@gmail.com, Boris@Gmail.com,vera@gmail.com",
		"GOOGLE_CLIENT_ID=test-google-client", "GOOGLE_CLIENT_SECRET=test-google-secret",
		"app.data-dir=${java.io.tmpdir}/familysearch-mcp-test-${random.uuid}" })
@AutoConfigureMockMvc
class SeveralPeopleTests {

	private static final String ANNA = "anna@gmail.com";

	private static final String BORIS = "boris@gmail.com";

	private static final String VERA = "vera@gmail.com";

	private static final String STRANGER ="stranger@gmail.com";

	private static final String ANNA_TOKEN = "p0-AnnaAnnaAnna";

	private static final String BORIS_TOKEN = "p0-BorisBorisBoris";

	private static final String CALLBACK = "https://claude.ai/api/mcp/auth_callback";

	private static final String VERIFIER = "verifier-verifier-verifier-verifier-verifier-1";

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private FamilySearchClient familySearch;

	@MockitoBean
	private FamilySearchMemories memories;

	/**
	 * Stands in for the request that exchanges Google's code for tokens.
	 */
	@MockitoBean
	private OAuth2AccessTokenResponseClient<OAuth2AuthorizationCodeGrantRequest> googleTokens;

	/**
	 * Stands in for the check of Google's signature.
	 */
	@MockitoBean
	private JwtDecoderFactory<ClientRegistration> googleSignature;

	private void googleConfirms(String email, boolean verified, String nonce) {
		Instant now = Instant.now();
		given(this.googleTokens.getTokenResponse(any())).willReturn(OAuth2AccessTokenResponse.withToken("google-access")
			.tokenType(OAuth2AccessToken.TokenType.BEARER)
			.expiresIn(3600)
			.scopes(Set.of("openid", "email"))
			.additionalParameters(Map.of("id_token", "google-id-token"))
			.build());
		given(this.googleSignature.createDecoder(any())).willReturn((token) -> Jwt.withTokenValue(token)
			.header("alg", "RS256")
			.subject("google-" + email)
			.claim("email", email)
			.claim("email_verified", verified)
			.claim("nonce", nonce)
			.issuedAt(now)
			.expiresAt(now.plusSeconds(600))
			.build());
	}

	@Test
	void signInGoesToGoogleAndOffersAccountChoice() throws Exception {
		assertThat(startSignIn("/session", new MockHttpSession())).startsWith("https://accounts.google.com/")
			.contains("prompt=select_account")
			.contains("scope=openid%20email&");
	}

	@Test
	void eachPersonWorksInTheirOwnAccount() throws Exception {
		uploadToken(ANNA, ANNA_TOKEN);
		uploadToken(BORIS, BORIS_TOKEN);

		callGetPerson(connectClaude(ANNA), "ANNA-111").andExpect(status().isOk());
		callGetPerson(connectClaude("Boris@gmail.com"), "BRIS-111").andExpect(status().isOk());

		then(this.familySearch).should().person(ANNA_TOKEN, "ANNA-111");
		then(this.familySearch).should().person(BORIS_TOKEN, "BRIS-111");
	}

	@Test
	void personWithoutSessionDoesNotGetSomeoneElses() throws Exception {
		uploadToken(ANNA, ANNA_TOKEN);

		callGetPerson(accessTokenOf(VERA), "ANNA-222").andExpect(status().isOk())
			.andExpect(jsonPath("$.result.isError").value(true))
			.andExpect(jsonPath("$.result.content[0].text", containsString("no FamilySearch session")));

		then(this.familySearch).should(never()).person(any(), any());
	}

	@Test
	void fileGoesToTheAccountOfWhoeverAskedForTheLink() throws Exception {
		uploadToken(ANNA, ANNA_TOKEN);
		uploadToken(BORIS, BORIS_TOKEN);
		given(this.memories.upload(any(), any(), any(), any())).willReturn(new EditView.Result("Uploaded", "1", null));

		String answer = rpc(connectClaude(ANNA), "create_upload_link",
				"{\"personId\": \"ANNA-111\", \"title\": \"Scan\", \"type\": \"Document\"}")
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);
		Matcher link = Pattern.compile("/api/memories/[A-Za-z0-9_-]{40,}").matcher(answer);
		assertThat(link.find()).as("upload link in " + answer).isTrue();
		this.mvc.perform(post(link.group()).contentType(MediaType.IMAGE_JPEG).content(new byte[] { 1 }))
			.andExpect(status().isOk());

		then(this.memories).should().upload(eq(ANNA_TOKEN), any(), any(), any());
	}

	@Test
	void uploadKeysDifferAndStayTheSame() throws Exception {
		assertThat(uploadKey(ANNA)).isEqualTo(uploadKey(ANNA)).isNotEqualTo(uploadKey(BORIS));
	}

	@ParameterizedTest
	@CsvSource({ "stranger@gmail.com, true", "anna@gmail.com, false" })
	void strangerAndUnverifiedAddressAreTurnedAway(String email, boolean verified) throws Exception {
		MockHttpSession session = new MockHttpSession();

		String afterSignIn = signIn("/session", session, email, verified);

		assertThat(afterSignIn).isEqualTo("/sign-in-refused");
		this.mvc.perform(get("/sign-in-refused").session(session))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("not allowed")));
		this.mvc.perform(get("/session").session(session).accept(MediaType.TEXT_HTML))
			.andExpect(status().is3xxRedirection());
	}

	@Test
	void removedPersonLosesAccessAtOnce() throws Exception {
		callGetPerson(accessTokenOf(STRANGER), "ANNA-111").andExpect(status().isUnauthorized());
		this.mvc.perform(get("/session").with(user(STRANGER))).andExpect(status().isForbidden());

		then(this.familySearch).shouldHaveNoInteractions();
	}

	private String startSignIn(String page, MockHttpSession session) throws Exception {
		String login = this.mvc.perform(get(page).session(session).accept(MediaType.TEXT_HTML))
			.andExpect(status().is3xxRedirection())
			.andReturn()
			.getResponse()
			.getRedirectedUrl();
		return this.mvc.perform(get(login).session(session)).andReturn().getResponse().getRedirectedUrl();
	}

	private String signIn(String page, MockHttpSession session, String email, boolean verified) throws Exception {
		MultiValueMap<String, String> request = UriComponentsBuilder.fromUriString(startSignIn(page, session))
			.build(true)
			.getQueryParams();
		googleConfirms(email, verified, request.getFirst("nonce"));
		return this.mvc
			.perform(get("/login/oauth2/code/google").session(session)
				.param("code", "google-code")
				.param("state",
						java.net.URLDecoder.decode(request.getFirst("state"), StandardCharsets.UTF_8)))
			.andExpect(status().is3xxRedirection())
			.andReturn()
			.getResponse()
			.getRedirectedUrl();
	}

	/**
	 * The whole way: Google, the code, the token, and one refresh, which reads the stored
	 * authorization back.
	 */
	private String connectClaude(String email) throws Exception {
		MockHttpSession session = new MockHttpSession();
		String back = signIn(authorizeUri(), session, email, true);
		return tokens(this.mvc.perform(get(java.net.URI.create(back)).session(session))
			.andExpect(status().is3xxRedirection())
			.andReturn()
			.getResponse()
			.getRedirectedUrl());
	}

	private String accessTokenOf(String email) throws Exception {
		return tokens(this.mvc.perform(get(authorizeUri()).with(user(email)))
			.andExpect(status().is3xxRedirection())
			.andReturn()
			.getResponse()
			.getRedirectedUrl());
	}

	private String tokens(String callback) throws Exception {
		assertThat(callback).startsWith(CALLBACK);
		String code = UriComponentsBuilder.fromUriString(callback).build().getQueryParams().getFirst("code");
		String first = this.mvc
			.perform(post("/oauth2/token").with(httpBasic("claude", "test-client-secret-1234567890"))
				.param("grant_type", "authorization_code")
				.param("code", code)
				.param("redirect_uri", CALLBACK)
				.param("code_verifier", VERIFIER)
				.param("resource", "http://localhost/mcp"))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		String second = this.mvc
			.perform(post("/oauth2/token").with(httpBasic("claude", "test-client-secret-1234567890"))
				.param("grant_type", "refresh_token")
				.param("refresh_token", JsonPath.<String>read(first, "$.refresh_token"))
				.param("resource", "http://localhost/mcp"))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return JsonPath.read(second, "$.access_token");
	}

	private void uploadToken(String email, String token) throws Exception {
		given(this.familySearch.currentUser(token)).willReturn(email);
		this.mvc
			.perform(post("/api/session").header("X-Upload-Key", uploadKey(email))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"token\": \"%s\"}".formatted(token)))
			.andExpect(status().isOk());
	}

	private String uploadKey(String email) throws Exception {
		String page = HtmlUtils.htmlUnescape(this.mvc.perform(get("/session").with(user(email)))
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8));
		Matcher key = Pattern.compile("KEY = '([A-Za-z0-9_-]{40,})'").matcher(page);
		assertThat(key.find()).as("upload key in the userscript").isTrue();
		return key.group(1);
	}

	private ResultActions callGetPerson(String accessToken, String personId) throws Exception {
		return rpc(accessToken, "get_person", "{\"personId\": \"%s\"}".formatted(personId));
	}

	private ResultActions rpc(String accessToken, String tool, String arguments) throws Exception {
		return this.mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON)
			.accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
			.content("{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"tools/call\", "
					+ "\"params\": {\"name\": \"%s\", \"arguments\": %s}}".formatted(tool, arguments)));
	}

	private static String authorizeUri() throws Exception {
		byte[] digest = MessageDigest.getInstance("SHA-256").digest(VERIFIER.getBytes(StandardCharsets.US_ASCII));
		return UriComponentsBuilder.fromPath("/oauth2/authorize")
			.queryParam("response_type", "code")
			.queryParam("client_id", "claude")
			.queryParam("state", "state-1")
			.queryParam("redirect_uri", CALLBACK)
			.queryParam("code_challenge", Base64.getUrlEncoder().withoutPadding().encodeToString(digest))
			.queryParam("code_challenge_method", "S256")
			.queryParam("resource", "http://localhost/mcp")
			.toUriString();
	}

}
