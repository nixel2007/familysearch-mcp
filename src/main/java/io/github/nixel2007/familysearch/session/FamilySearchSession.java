package io.github.nixel2007.familysearch.session;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

/**
 * The FamilySearch session of whoever is making the current request. Tools take the token
 * only from here, so they cannot end up in someone else's account.
 */
@Component
public class FamilySearchSession {

	private final FamilySearchSessions sessions;

	FamilySearchSession(FamilySearchSessions sessions) {
		this.sessions = sessions;
	}

	public String email() {
		Authentication current = SecurityContextHolder.getContext().getAuthentication();
		Assert.state(current != null, "There is no signed-in person in this request");
		return current.getName();
	}

	public String token() {
		return this.sessions.token(email());
	}

}
