package io.github.nixel2007.familysearch.upload;

import java.io.IOException;
import java.io.InputStream;

import io.github.nixel2007.familysearch.client.EditView.Result;
import io.github.nixel2007.familysearch.client.FamilySearchMemories;
import io.github.nixel2007.familysearch.session.FamilySearchSessions;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Takes a file by a single-use link: a model cannot pass a scan as a tool argument.
 */
@RestController
class MemoryUploadController {

	private final UploadLinks links;

	private final FamilySearchMemories memories;

	private final FamilySearchSessions sessions;

	MemoryUploadController(UploadLinks links, FamilySearchMemories memories, FamilySearchSessions sessions) {
		this.links = links;
		this.memories = memories;
		this.sessions = sessions;
	}

	@PostMapping("/api/memories/{key}")
	Result upload(@PathVariable String key,
			@RequestHeader(name = HttpHeaders.CONTENT_TYPE, required = false) MediaType mediaType, InputStream body) {
		return this.links.use(key,
				(email, memory) -> this.memories.upload(this.sessions.token(email), memory, mediaType, read(body)));
	}

	/**
	 * Reads one byte over the limit at most, enough to see that the file is too large.
	 */
	private static byte[] read(InputStream body) {
		try {
			return body.readNBytes(FamilySearchMemories.MAX_BYTES + 1);
		}
		catch (IOException ex) {
			throw new IllegalArgumentException("The file did not arrive in full. Send it again.", ex);
		}
	}

}
