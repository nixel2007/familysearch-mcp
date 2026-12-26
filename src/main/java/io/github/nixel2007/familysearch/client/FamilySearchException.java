package io.github.nixel2007.familysearch.client;

/**
 * A failed call to FamilySearch. The MCP client shows the message to its user.
 */
public class FamilySearchException extends RuntimeException {

	public enum Reason {

		NO_SESSION, SESSION_EXPIRED, NOT_FOUND, MERGED, DELETED, FORBIDDEN, THROTTLED, REJECTED, UPSTREAM

	}

	private final Reason reason;

	public FamilySearchException(Reason reason, String message) {
		super(message);
		this.reason = reason;
	}

	public Reason reason() {
		return this.reason;
	}

}
