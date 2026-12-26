package io.github.nixel2007.familysearch.client;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.nixel2007.familysearch.client.AttachmentsView.MemoryView;
import io.github.nixel2007.familysearch.client.EditView.Result;
import io.github.nixel2007.familysearch.client.FamilySearchHttp.Written;

import org.springframework.http.ContentDisposition;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/**
 * Attaches photos, documents and stories to people in the FamilySearch tree.
 */
public class FamilySearchMemories {

	/**
	 * FamilySearch accepts no larger files.
	 */
	public static final int MAX_BYTES = 15 * 1024 * 1024;

	private static final Set<String> TYPES = Set.of("Photo", "Document", "Story", "Audio");

	private static final List<MediaType> MEDIA_TYPES = List.of(MediaType.IMAGE_JPEG, MediaType.IMAGE_PNG,
			new MediaType("image", "tiff"), new MediaType("image", "bmp"), MediaType.APPLICATION_PDF,
			new MediaType("audio"), MediaType.TEXT_PLAIN);

	private final FamilySearchHttp http;

	public FamilySearchMemories(RestClient restClient) {
		this.http = new FamilySearchHttp(restClient);
	}

	/**
	 * What to call an uploaded file and whom to attach it to.
	 */
	public record Memory(String personId, String title, String description, String type) {
	}

	/**
	 * Checks everything that can be checked before the file arrives.
	 */
	public void validate(Memory memory) {
		FamilySearchHttp.requireId(memory.personId());
		if (!StringUtils.hasText(memory.title())) {
			throw new IllegalArgumentException("Give the title.");
		}
		if (StringUtils.hasText(memory.type()) && !TYPES.contains(memory.type())) {
			throw new IllegalArgumentException("Type must be Photo, Document, Story or Audio.");
		}
	}

	public Result upload(String token, Memory memory, MediaType mediaType, byte[] content) {
		validate(memory);
		if (mediaType == null || MEDIA_TYPES.stream().noneMatch((accepted) -> accepted.includes(mediaType))) {
			throw new IllegalArgumentException("Set Content-Type to that of the file: FamilySearch takes JPEG, PNG, "
					+ "TIFF, BMP, PDF, audio and plain text.");
		}
		if (content.length == 0 || content.length > MAX_BYTES) {
			throw new IllegalArgumentException("The file must not be empty or larger than 15 MB.");
		}
		Map<String, Object> parameters = new LinkedHashMap<>();
		parameters.put("title", memory.title());
		if (StringUtils.hasText(memory.description())) {
			parameters.put("description", memory.description());
		}
		if (StringUtils.hasText(memory.type())) {
			parameters.put("type", memory.type());
		}
		String disposition = ContentDisposition.attachment()
			.filename("memory." + mediaType.getSubtype())
			.build()
			.toString();
		Written written = this.http.write("uploading a memory for " + memory.personId(),
				() -> this.http.api()
					.uploadMemory(FamilySearchHttp.bearer(token), memory.personId(), mediaType.toString(), disposition,
							parameters, content));
		return new Result("Memory uploaded and attached", written.id(), null);
	}

	public Result addStory(String token, String personId, String title, String text) {
		return upload(token, new Memory(personId, title, null, "Story"),
				new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8),
				((text != null) ? text : "").getBytes(StandardCharsets.UTF_8));
	}

	public Result delete(String token, String memoryId, String reason) {
		FamilySearchHttp.requireReason(reason);
		FamilySearchHttp.requireInnerId(memoryId);
		String bearer = FamilySearchHttp.bearer(token);
		String subject = "memory " + memoryId;
		String before = Gedcomx.memories(this.http.read(subject, () -> this.http.api().memory(bearer, memoryId)))
			.stream()
			.findFirst()
			.map(MemoryView::toString)
			.orElse(null);
		this.http.write(subject,
				() -> this.http.api().deleteMemory(bearer, FamilySearchHttp.encoded(reason), memoryId));
		return new Result("Memory deleted", memoryId, before);
	}

}
