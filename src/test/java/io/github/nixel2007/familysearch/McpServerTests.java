package io.github.nixel2007.familysearch;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.nixel2007.familysearch.agent.TestAgent;
import io.github.nixel2007.familysearch.client.EditView;
import io.github.nixel2007.familysearch.client.EditView.Fact;
import io.github.nixel2007.familysearch.client.EditView.NewPerson;
import io.github.nixel2007.familysearch.client.EditView.Result;
import io.github.nixel2007.familysearch.client.FamilySearchClient;
import io.github.nixel2007.familysearch.client.FamilySearchEditor;
import io.github.nixel2007.familysearch.client.FamilySearchException;
import io.github.nixel2007.familysearch.client.FamilySearchMemories;
import io.github.nixel2007.familysearch.client.FamilySearchMemories.Memory;
import io.github.nixel2007.familysearch.client.PersonView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.client.metadata.ClientIdMetadataDocumentResolver;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.util.HtmlUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = { "app.public-url=http://localhost", "app.allowed-emails=owner@gmail.com",
		"GOOGLE_CLIENT_ID=test-google-client", "GOOGLE_CLIENT_SECRET=test-google-secret", "app.client-secret=test-client-secret-1234567890",
		"app.data-dir=${java.io.tmpdir}/familysearch-mcp-test-${random.uuid}" })
@AutoConfigureMockMvc
class McpServerTests {

	private static final String TOKEN = "p0-AbCdEfGhIjKlMnOp";

	private static final Pattern CYRILLIC = Pattern.compile(".*\\p{IsCyrillic}.*", Pattern.DOTALL);

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private FamilySearchClient familySearch;

	@MockitoBean
	private FamilySearchMemories memories;

	@MockitoBean
	private FamilySearchEditor editor;

	@MockitoBean
	private ClientIdMetadataDocumentResolver documents;

	@Test
	void healthIsPublic() throws Exception {
		this.mvc.perform(get("/actuator/health")).andExpect(status().isOk());
	}

	@ParameterizedTest
	@CsvSource({ "/favicon.ico, image/", "/icon.svg, image/svg+xml", "/icon-192.png, image/png" })
	void iconIsPublic(String path, String type) throws Exception {
		this.mvc.perform(get(path))
			.andExpect(status().isOk())
			.andExpect(header().string(HttpHeaders.CONTENT_TYPE, startsWith(type)));
	}

	@Test
	void otherActuatorEndpointsAreClosed()throws Exception {
		this.mvc.perform(get("/actuator/env").accept(MediaType.TEXT_HTML)).andExpect(status().is3xxRedirection());
	}

	@Test
	void mcpWithoutTokenPointsToAuthorizationServer() throws Exception {
		this.mvc.perform(rpc("tools/list", "{}"))
			.andExpect(status().isUnauthorized())
			.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE,
					containsString("/.well-known/oauth-protected-resource/mcp")));
		this.mvc.perform(get("/.well-known/oauth-protected-resource/mcp"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.authorization_servers[0]").value("http://localhost"))
			.andExpect(jsonPath("$.resource_name").value("FamilySearch"));
		this.mvc.perform(get("/.well-known/oauth-authorization-server"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.code_challenge_methods_supported", hasItem("S256")))
			.andExpect(jsonPath("$.registration_endpoint").doesNotExist());
	}

	@Test
	void ownerAuthorizesClaudeAndReadsPerson() throws Exception {
		given(this.familySearch.currentUser(TOKEN)).willReturn("nixel2007");
		given(this.familySearch.person(TOKEN, "KWCB-XXX")).willReturn(
				new PersonView("KWCB-XXX", "Иван Петров", "Male", false, "1865-1920", List.of(), List.of(), "url"));
		uploadToken();
		String accessToken = accessToken();

		this.mvc
			.perform(rpc("initialize", "{\"protocolVersion\": \"2025-11-25\", \"capabilities\": {}, "
					+ "\"clientInfo\": {\"name\": \"test\", \"version\": \"1\"}}")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.result.serverInfo.name").value("familysearch-mcp"))
			.andExpect(jsonPath("$.result.serverInfo.title").value("FamilySearch"))
			.andExpect(jsonPath("$.result.serverInfo.description", containsString("tree")))
			.andExpect(jsonPath("$.result.serverInfo.icons[*].src",
					containsInAnyOrder("http://localhost/icon.svg", "http://localhost/icon-192.png")))
			.andExpect(jsonPath("$.result.instructions", containsString("search_tree")))
			.andExpect(content().string(not(matchesPattern(CYRILLIC))));
		this.mvc.perform(rpc("tools/list", "{}").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.result.tools[*].name",
					containsInAnyOrder("get_people", "get_person","get_relatives", "get_sources", "get_notes", "get_memories",
							"find_duplicates", "find_record_hints", "search_tree", "search_places", "search_records", "get_record", "create_person",
							"delete_person", "save_fact", "save_name", "set_sex", "delete_fact_or_name",
							"link_parents", "link_spouses", "save_couple_fact", "delete_relationship", "add_source",
							"save_source", "tag_source", "detach_source", "delete_source", "save_note", "delete_note",
							"compare_people", "merge_people", "undo_merge", "mark_not_a_match",
							"unmark_not_a_match", "get_not_a_match", "get_changes", "restore_change", "restore_person","add_story", "create_upload_link", "delete_memory")))
			.andExpect(jsonPath("$.result.tools[?(@.name == 'restore_change')].description",
					hasItem(containsString("save_fact"))))
			.andExpect(content().string(not(matchesPattern(CYRILLIC))));
		this.mvc
			.perform(rpc("tools/call", "{\"name\": \"get_person\", \"arguments\": {\"personId\": \"KWCB-XXX\"}}")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("Иван Петров")));

		given(this.familySearch.person(TOKEN, "KWCB-YYY"))
			.willThrow(new FamilySearchException(FamilySearchException.Reason.DELETED, "Deleted from the tree"));
		this.mvc
			.perform(rpc("tools/call", "{\"name\": \"get_person\", \"arguments\": {\"personId\": \"KWCB-YYY\"}}")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.result.isError").value(true))
			.andExpect(jsonPath("$.result.content[0].text").value("Deleted from the tree"));
	}

	@Test
	void everyToolThatWritesPlacesTakesTheirIds() throws Exception {
		given(this.familySearch.currentUser(TOKEN)).willReturn("nixel2007");
		uploadToken();
		String accessToken = accessToken();
		Fact inTula = new Fact(null, null, null, "Тула", "77", null);
		Fact inRyazan = new Fact(null, null, null, "Рязань", "88", null);

		call(accessToken, "save_fact", """
				{"personId": "KWCB-XXX", "place": "Тула", "placeId": "77", "reason": "r"}""");
		call(accessToken, "save_couple_fact", """
				{"relationshipId": "CPL1-AAA", "place": "Тула", "placeId": "77", "reason": "r"}""");
		call(accessToken, "link_spouses", """
				{"person1Id": "KWCB-XXX", "person2Id": "KWCB-YYY", "marriagePlace": "Тула",
				 "marriagePlaceId": "77", "reason": "r"}""");
		call(accessToken, "create_person", """
				{"nameLanguage": "ru", "given": "Иван", "sex": "Male", "living": false, "birthPlace": "Тула", "birthPlaceId": "77",
				 "deathPlace": "Рязань", "deathPlaceId": "88", "reason": "r"}""");

		then(this.editor).should().saveFact(TOKEN, "KWCB-XXX", null, inTula, "r");
		then(this.editor).should().saveCoupleFact(TOKEN, "CPL1-AAA", null, inTula, "r");
		then(this.editor).should().linkSpouses(TOKEN, "KWCB-XXX", "KWCB-YYY", inTula, "r");
		then(this.editor).should()
			.createPerson(TOKEN, new NewPerson("ru", "Иван", null, "Male", false, inTula, inRyazan), false, "r");
	}

	@Test
	void sourceIsTaggedWhenAddedAndLater() throws Exception {
		given(this.familySearch.currentUser(TOKEN)).willReturn("nixel2007");
		uploadToken();
		String accessToken = accessToken();

		call(accessToken, "add_source", """
				{"personId": "KWCB-XXX", "title": "t", "tags": ["Name", "Birth"], "reason": "r"}""");
		call(accessToken, "tag_source", """
				{"personId": "KWCB-XXX", "referenceId": "ref-1", "tags": ["Death"], "reason": "r"}""");

		then(this.editor).should()
			.addSource(TOKEN, "KWCB-XXX", new EditView.Source("t", null, null, null), List.of("Name", "Birth"), "r");
		then(this.editor).should().tagSource(TOKEN, "KWCB-XXX", "ref-1", List.of("Death"), "r");
	}

	@Test
	void everyToolDescribesItsAnswerAndRefusesUnknownArguments() throws Exception {
		given(this.familySearch.currentUser(TOKEN)).willReturn("nixel2007");
		uploadToken();

		this.mvc.perform(rpc("tools/list", "{}").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.result.tools[?(!@.outputSchema)].name").isEmpty())
			.andExpect(jsonPath("$.result.tools[?(!(@.inputSchema.additionalProperties == false))].name").isEmpty());
	}

	@Test
	void misspelledArgumentIsRefusedInsteadOfLost() throws Exception {
		given(this.familySearch.currentUser(TOKEN)).willReturn("nixel2007");
		uploadToken();

		this.mvc
			.perform(rpc("tools/call", """
					{"name": "save_fact", "arguments":
					 {"personId": "KWCB-XXX", "factID": "f-1", "type": "Birth", "reason": "r"}}""")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.result.isError").value(true))
			.andExpect(jsonPath("$.result.content[0].text").value(containsString("factID")));

		then(this.editor).shouldHaveNoInteractions();
	}

	@Test
	void answerIsStructuredAndStillReadableAsText() throws Exception {
		given(this.familySearch.currentUser(TOKEN)).willReturn("nixel2007");
		given(this.editor.deletePerson(TOKEN, "KWCB-XXX", "r")).willReturn(new Result("Deleted", "KWCB-XXX", null));
		uploadToken();

		this.mvc
			.perform(rpc("tools/call", """
					{"name": "delete_person", "arguments": {"personId": "KWCB-XXX", "reason": "r"}}""")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.result.isError").value(not(true)))
			.andExpect(jsonPath("$.result.structuredContent.done").value("Deleted"))
			.andExpect(jsonPath("$.result.content[0].text").value(containsString("Deleted")));
	}

	/**
	 * FamilySearch would take a name without a language for an English one.
	 */
	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
			create_person | {"given": "Иван", "sex": "Male", "living": true, "reason": "r"} | nameLanguage
			create_person | {"nameLanguage": " ", "given": "Иван", "sex": "Male", "living": true, "reason": "r"} | nameLanguage
			save_name | {"personId": "KWCB-XXX", "nameId": "n-1", "given": "Иван", "reason": "r"} | language
			save_name | {"personId": "KWCB-XXX", "language": "", "given": "Иван", "reason": "r"} | language
			""")
	void nameIsRefusedWithoutItsLanguage(String tool, String arguments, String missing) throws Exception {
		given(this.familySearch.currentUser(TOKEN)).willReturn("nixel2007");
		uploadToken();

		this.mvc
			.perform(rpc("tools/call", "{\"name\": \"%s\", \"arguments\": %s}".formatted(tool, arguments))
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.result.isError").value(true))
			.andExpect(jsonPath("$.result.content[0].text").value(containsString(missing)));

		then(this.editor).shouldHaveNoInteractions();
	}

	private void call(String accessToken, String tool, String arguments) throws Exception {
		this.mvc
			.perform(rpc("tools/call", "{\"name\": \"%s\", \"arguments\": %s}".formatted(tool, arguments))
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
			.andExpect(status().isOk());
	}

	@Test
	void fileGoesThroughSingleUseLink() throws Exception {
		given(this.familySearch.currentUser(TOKEN)).willReturn("nixel2007");
		uploadToken();
		String accessToken = accessToken();
		Memory memory = new Memory("KWCB-XXX", "Скан", null, "Document");
		byte[] scan = { 1, 2, 3 };
		given(this.memories.upload(any(), any(), any(), any()))
			.willReturn(new EditView.Result("Memory uploaded and attached", "12345", null));

		String answer = this.mvc
			.perform(rpc("tools/call",
					"{\"name\": \"create_upload_link\", \"arguments\": {\"personId\": \"KWCB-XXX\", "
							+ "\"title\": \"Скан\", \"type\": \"Document\"}}")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);
		Matcher link = Pattern.compile("http://localhost(/api/memories/[A-Za-z0-9_-]{40,})").matcher(answer);
		assertThat(link.find()).as("upload link in " + answer).isTrue();

		this.mvc.perform(post(link.group(1)).contentType(MediaType.IMAGE_JPEG).content(scan))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value("12345"));
		this.mvc.perform(post(link.group(1)).contentType(MediaType.IMAGE_JPEG).content(scan))
			.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail", containsString("create_upload_link")));
		then(this.memories).should(times(1)).upload(any(), any(), any(), any());
		// MockMvc adds a charset to the content type
		then(this.memories).should()
			.upload(eq(TOKEN), eq(memory), argThat(MediaType.IMAGE_JPEG::equalsTypeAndSubtype), aryEq(scan));
	}

	@Test
	void sessionPageRequiresOwnerAndOffersUserscript()throws Exception {
		this.mvc.perform(get("/session").accept(MediaType.TEXT_HTML))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl("/oauth2/authorization/google"));
		this.mvc.perform(get("/session").with(user("owner@gmail.com")))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("==UserScript==")))
			.andExpect(content().string(not(matchesPattern(CYRILLIC))))
			.andExpect(content().string(not(containsString("test-client-secret"))))
			.andExpect(content().string(not(containsString("test-google-secret"))))
			.andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")));
	}

	@Test
	void sessionFormAcceptsTokenOnlyWithCsrf() throws Exception {
		given(this.familySearch.currentUser(TOKEN)).willReturn("nixel2007");
		this.mvc.perform(post("/session").with(user("owner@gmail.com")).param("token", TOKEN)).andExpect(status().isForbidden());
		this.mvc.perform(post("/session").with(user("owner@gmail.com")).with(csrf()).param("token", TOKEN))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("nixel2007")))
			.andExpect(content().string(not(containsString(TOKEN))));
	}

	@Test
	void uploadRequiresKey() throws Exception {
		this.mvc.perform(post("/api/session").contentType(MediaType.APPLICATION_JSON).content(tokenJson()))
			.andExpect(status().isUnauthorized());
		this.mvc
			.perform(post("/api/session").header("X-Upload-Key", "wrong")
				.contentType(MediaType.APPLICATION_JSON)
				.content(tokenJson()))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void uploadExplainsWhyTokenWasRefused() throws Exception {
		given(this.familySearch.currentUser(TOKEN))
			.willThrow(new FamilySearchException(FamilySearchException.Reason.SESSION_EXPIRED, "It has expired"));
		String key = uploadKey();

		this.mvc
			.perform(post("/api/session").header("X-Upload-Key", key)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"token\": \"bad token\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail", containsString("fssessionid")));
		this.mvc
			.perform(post("/api/session").header("X-Upload-Key", key)
				.contentType(MediaType.APPLICATION_JSON)
				.content(tokenJson()))
			.andExpect(status().is(422))
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.detail").value("It has expired"));
	}

	@Test
	void failureOfFamilySearchIsNotTakenForExpiredSession() throws Exception {
		given(this.familySearch.currentUser(TOKEN))
			.willThrow(new FamilySearchException(FamilySearchException.Reason.UPSTREAM, "It is down"));

		this.mvc
			.perform(post("/api/session").header("X-Upload-Key", uploadKey())
				.contentType(MediaType.APPLICATION_JSON)
				.content(tokenJson()))
			.andExpect(status().isBadGateway())
			.andExpect(jsonPath("$.detail").value("It is down"));
	}

	@Test
	void userscriptIsReadyToInstall() throws Exception {
		assertThat(sessionPage()).containsPattern("// @description +\\S+")
			.contains("// @connect      localhost","url: 'http://localhost/api/session'")
			.doesNotContain("${");
	}

	private String sessionPage() throws Exception {
		return HtmlUtils.htmlUnescape(this.mvc.perform(get("/session").with(user("owner@gmail.com")))
			.andExpect(header().string("Referrer-Policy", "no-referrer"))
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8));
	}

	private String uploadKey() throws Exception {
		Matcher key = Pattern.compile("KEY = '([A-Za-z0-9_-]{40,})'").matcher(sessionPage());
		assertThat(key.find()).as("upload key in the userscript").isTrue();
		return key.group(1);
	}

	private void uploadToken() throws Exception {
		this.mvc
			.perform(post("/api/session").header("X-Upload-Key", uploadKey())
				.contentType(MediaType.APPLICATION_JSON)
				.content(tokenJson()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.user").value("nixel2007"));
	}

	private String accessToken() throws Exception {
		given(this.documents.resolve(any())).willReturn(TestAgent.claudeDocument());
		return TestAgent.claude(this.mvc).connect(user("owner@gmail.com"));
	}

	private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder rpc(String method,
			String params) {
		return post("/mcp").contentType(MediaType.APPLICATION_JSON)
			.accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
			.content("{\"jsonrpc\": \"2.0\", \"id\": 1, \"method\": \"%s\", \"params\": %s}".formatted(method,
					params));
	}

	private static String tokenJson() {
		return "{\"token\": \"%s\"}".formatted(TOKEN);
	}

}
