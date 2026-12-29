package io.github.nixel2007.familysearch.agent;

import java.net.URI;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.client.metadata.ClientIdMetadataDocumentResolver;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A server for one person: a password instead of Google.
 */
@SpringBootTest(properties = { "app.public-url=http://localhost", "app.client-secret=test-client-secret-1234567890",
		"app.password=" + PasswordSignInTests.PASSWORD,
		"app.data-dir=${java.io.tmpdir}/familysearch-mcp-test-${random.uuid}" })
@AutoConfigureMockMvc
class PasswordSignInTests {

	static final String PASSWORD = "correct-horse-battery-staple";

	@Autowired
	private MockMvc mvc;

	/**
	 * Stands in for the web where agents publish their documents.
	 */
	@MockitoBean
	private ClientIdMetadataDocumentResolver documents;

	private final MockHttpSession browser = new MockHttpSession();

	private final RequestPostProcessor person = (request) -> {
		request.setSession(this.browser);
		return request;
	};

	@BeforeEach
	void claudePublishesItsDocument() throws Exception {
		given(this.documents.resolve(URI.create(TestAgent.CLAUDE))).willReturn(TestAgent.claudeDocument());
	}

	@Test
	void closedPageAsksForPasswordAndThenOpens() throws Exception {
		open("/session").andExpect(redirectedUrl("/login"));
		open("/login").andExpect(status().isOk())
			.andExpect(header().string("X-Frame-Options", "DENY"))
			.andExpect(content().string(allOf(containsString("type=\"password\""), containsString("name=\"_csrf\""),
					not(containsString("Google")), not(containsString("Wrong password")))));

		assertThat(TestAgent.redirect(signIn(PASSWORD))).contains("/session");

		open("/session").andExpect(status().isOk()).andExpect(content().string(containsString("owner")));
	}

	@Test
	void signInWithoutRequestedPageLeadsToSession() throws Exception {
		signIn(PASSWORD).andExpect(redirectedUrl("/session"));
	}

	@Test
	void wrongPasswordOpensNothing() throws Exception {
		signIn(PASSWORD + "r").andExpect(redirectedUrl("/login?error"));

		open("/login?error").andExpect(content().string(containsString("Wrong password")));
		open("/session").andExpect(redirectedUrl("/login"));
	}

	@Test
	void formOfAnotherSiteCannotSignIn() throws Exception {
		this.mvc.perform(post("/login").with(this.person).param("username", "owner").param("password", PASSWORD))
			.andExpect(status().isForbidden());
	}

	@Test
	void agentIsConnectedAfterPasswordAndConfirmation() throws Exception {
		TestAgent claude = TestAgent.claude(this.mvc);
		String request = claude.authorizeUri().build().encode().toUriString();
		assertThat(TestAgent.redirect(open(request))).endsWith("/login");
		assertThat(TestAgent.redirect(signIn(PASSWORD))).contains("/oauth2/authorize?");

		String tokens = claude.connectAndGetTokens(this.person);

		listTools(tokens).andExpect(status().isOk());
		listTools(claude.refreshed(tokens)).andExpect(status().isOk());
	}

	@Test
	void googleIsNotThere() throws Exception {
		open("/oauth2/authorization/google").andExpect(redirectedUrl("/login"));
	}

	private ResultActions open(String address) throws Exception {
		return this.mvc.perform(get(URI.create(address)).accept(MediaType.TEXT_HTML).with(this.person));
	}

	private ResultActions signIn(String password) throws Exception {
		return this.mvc.perform(post("/login").with(this.person)
			.with(csrf())
			.param("username", "owner")
			.param("password", password));
	}

	private ResultActions listTools(String tokens) throws Exception {
		return this.mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON)
			.accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + JsonPath.<String>read(tokens, "$.access_token"))
			.content("{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"tools/list\", \"params\": {}}"));
	}

}
