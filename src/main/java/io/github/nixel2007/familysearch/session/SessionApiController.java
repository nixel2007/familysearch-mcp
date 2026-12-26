package io.github.nixel2007.familysearch.session;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Accepts the token from the userscript. The upload key is checked by Spring Security.
 */
@RestController
class SessionApiController {

	private final FamilySearchSession session;

	SessionApiController(FamilySearchSession session) {
		this.session = session;
	}

	record TokenUpload(String token) {
	}

	record SessionOwner(String user) {
	}

	@PostMapping("/api/session")
	SessionOwner upload(@RequestBody TokenUpload upload) {
		return new SessionOwner(this.session.replace(upload.token()));
	}

}
