package io.github.nixel2007.familysearch.client;

/**
 * A failed call to FamilySearch. The MCP client shows the message to its user.
 */
public class FamilySearchException extends RuntimeException {

	public enum Reason {

		NO_SESSION, SESSION_EXPIRED, NOT_FOUND, MERGED, DELETED, FORBIDDEN, THROTTLED, REJECTED, UPSTREAM

	}

	/**
	 * What the person has to do when there is no working session. The site may well be open
	 * already: an expired session does not close it.
	 */
	public static final String SIGN_IN_AGAIN = "To continue, sign in to familysearch.org again, even if the site is "
			+ "already open: the script in the browser then sends the new session within a minute. Without the "
			+ "script, submit a token on this server's /session page.";

	private final Reason reason;

	public FamilySearchException(Reason reason, String message) {
		super(message);
		this.reason = reason;
	}

	public Reason reason() {
		return this.reason;
	}

}
