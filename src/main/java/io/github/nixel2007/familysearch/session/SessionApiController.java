package io.github.nixel2007.familysearch.session;

import java.security.Principal;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Accepts the token from the userscript. Spring Security finds the person by the upload
 * key.
 */
@RestController
class SessionApiController {

	private final FamilySearchSessions sessions;

	SessionApiController(FamilySearchSessions sessions) {
		this.sessions = sessions;
	}

	record TokenUpload(String token) {
	}

	record SessionOwner(String user) {
	}

	@PostMapping("/api/session")
	SessionOwner upload(@RequestBody TokenUpload upload, Principal person) {
		return new SessionOwner(this.sessions.replace(person.getName(), upload.token()));
	}

}
