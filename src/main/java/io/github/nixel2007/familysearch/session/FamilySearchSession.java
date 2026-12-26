package io.github.nixel2007.familysearch.session;

import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import io.github.nixel2007.familysearch.client.FamilySearchClient;
import io.github.nixel2007.familysearch.client.FamilySearchException;
import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import io.github.nixel2007.familysearch.store.SecretStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The owner's session token. Kept in the encrypted store, so it survives a restart.
 */
@Component
public class FamilySearchSession {

	private static final Logger log = LoggerFactory.getLogger(FamilySearchSession.class);

	private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9._~+/=-]{10,2000}");

	private static final String STORED_TOKEN = "familysearch-token";

	private final AtomicReference<String> token = new AtomicReference<>();

	private final FamilySearchClient client;

	private final SecretStore store;

	public FamilySearchSession(FamilySearchClient client, SecretStore store) {
		this.client = client;
		this.store = store;
		store.find(STORED_TOKEN).ifPresent(this.token::set);
	}

	/**
	 * Checks the token with FamilySearch and only then replaces the previous one.
	 * @return name of the user the token belongs to
	 */
	public String replace(String newToken) {
		String candidate = (newToken != null) ? newToken.strip() : "";
		if (!TOKEN.matcher(candidate).matches()) {
			throw new IllegalArgumentException("This does not look like an fssessionid cookie value.");
		}
		String user = this.client.currentUser(candidate);
		this.token.set(candidate);
		this.store.save(STORED_TOKEN, candidate);
		return user;
	}

	public String token() {
		String current = this.token.get();
		if (current == null) {
			throw new FamilySearchException(Reason.NO_SESSION,
					"There is no FamilySearch session. Open FamilySearch in a browser or submit a token "
							+ "on this server's /session page.");
		}
		return current;
	}

	@Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT25M")
	public void keepAlive() {
		String current = this.token.get();
		if (current == null) {
			return;
		}
		try {
			this.client.currentUser(current);
		}
		catch (FamilySearchException ex) {
			if (ex.reason() == Reason.SESSION_EXPIRED && this.token.compareAndSet(current, null)) {
				this.store.delete(STORED_TOKEN);
			}
			log.warn("Could not extend the FamilySearch session: {}", ex.reason());
		}
	}

}
