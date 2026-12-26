package io.github.nixel2007.familysearch.client;

import java.time.Duration;

/**
 * FamilySearch asks to slow down and says for how long.
 */
class ThrottledException extends FamilySearchException {

	private final Duration retryAfter;

	ThrottledException(Duration retryAfter) {
		super(Reason.THROTTLED, "FamilySearch asks to slow down (429). Wait a few minutes.");
		this.retryAfter = retryAfter;
	}

	Duration retryAfter() {
		return this.retryAfter;
	}

}
