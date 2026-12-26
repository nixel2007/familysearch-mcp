package io.github.nixel2007.familysearch.client;

/**
 * Ошибка обращения к FamilySearch. Текст сообщения видит пользователь MCP-клиента.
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
