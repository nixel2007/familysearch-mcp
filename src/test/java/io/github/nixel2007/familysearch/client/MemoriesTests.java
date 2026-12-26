package io.github.nixel2007.familysearch.client;

import java.nio.charset.StandardCharsets;

import io.github.nixel2007.familysearch.client.EditView.Result;
import io.github.nixel2007.familysearch.client.FamilySearchMemories.Memory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class MemoriesTests {

	private static final String API = "https://api.familysearch.org/platform";

	private static final String UPLOAD = API + "/tree/persons/TEST-AAA/memories?";

	private static final byte[] SCAN = { 1, 2, 3 };

	private MockRestServiceServer familySearch;

	private FamilySearchMemories memories;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl("https://api.familysearch.org");
		this.familySearch = MockRestServiceServer.bindTo(builder).build();
		this.memories = new FamilySearchMemories(builder.build());
	}

	@AfterEach
	void everyExpectedCallIsMade() {
		this.familySearch.verify();
	}

	@Test
	void uploadsScanAsDocument() {
		this.familySearch.expect(requestTo(startsWith(UPLOAD)))
			.andExpect(method(HttpMethod.POST))
			.andExpect(queryParam("title", "Scan%20%26%201907"))
			.andExpect(queryParam("description", "Page%2012"))
			.andExpect(queryParam("type", "Document"))
			.andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-1"))
			.andExpect(header(HttpHeaders.CONTENT_TYPE, "image/jpeg"))
			.andExpect(header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"memory.jpeg\""))
			.andExpect(content().bytes(SCAN))
			.andRespond(withStatus(HttpStatus.CREATED).header("X-Entity-Id", "12345"));

		Result result = this.memories.upload("token-1", new Memory("TEST-AAA", "Scan & 1907", "Page 12", "Document"),
				MediaType.IMAGE_JPEG, SCAN);

		assertThat(result.id()).isEqualTo("12345");
	}

	@Test
	void addsStory() {
		this.familySearch.expect(requestTo(startsWith(UPLOAD)))
			.andExpect(method(HttpMethod.POST))
			.andExpect(queryParam("type", "Story"))
			.andExpect(header(HttpHeaders.CONTENT_TYPE, "text/plain;charset=UTF-8"))
			.andExpect(content().bytes("Родился в Туле.".getBytes(StandardCharsets.UTF_8)))
			.andRespond(withStatus(HttpStatus.CREATED).header("X-Entity-Id", "12346"));

		assertThat(this.memories.addStory("token-1", "TEST-AAA", "Биография", "Родился в Туле.").id())
			.isEqualTo("12346");
	}

	@Test
	void refusesWhatFamilySearchDoesNotTake() {
		Memory memory = new Memory("TEST-AAA", "Скан", null, null);

		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.memories.upload("token-1", memory, MediaType.APPLICATION_FORM_URLENCODED, SCAN))
			.withMessageContaining("Content-Type");
		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.memories.upload("token-1", memory, MediaType.IMAGE_PNG, new byte[0]));
		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.memories.upload("token-1", memory, MediaType.IMAGE_PNG,
					new byte[FamilySearchMemories.MAX_BYTES + 1]))
			.withMessageContaining("15 MB");
		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.memories.validate(new Memory("TEST-AAA", " ", null, null)));
		assertThatIllegalArgumentException()
			.isThrownBy(() -> this.memories.validate(new Memory("TEST-AAA", "Скан", null, "Film")));
		assertThatExceptionOfType(FamilySearchException.class)
			.isThrownBy(() -> this.memories.validate(new Memory("../x", "Скан", null, null)));
	}

	@Test
	void deletesMemoryAndRemembersItsTitle() {
		this.familySearch.expect(requestTo(API + "/memories/memories/12345"))
			.andExpect(method(HttpMethod.GET))
			.andRespond(withSuccess("""
					{"sourceDescriptions": [{"id": "12345", "titles": [{"value": "Скан 1907"}]}]}
					""", MediaType.APPLICATION_JSON));
		this.familySearch.expect(requestTo(API + "/memories/memories/12345"))
			.andExpect(method(HttpMethod.DELETE))
			.andRespond(withNoContent());

		assertThat(Answer.of(this.memories.delete("token-1", "12345", "Ошибка")).<String>read("$.before.memory.title"))
			.isEqualTo("Скан 1907");
	}

}
