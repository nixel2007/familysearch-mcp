package io.github.nixel2007.familysearch.session;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import io.github.nixel2007.familysearch.client.FamilySearchClient;
import io.github.nixel2007.familysearch.client.FamilySearchException;
import io.github.nixel2007.familysearch.client.FamilySearchException.Reason;
import io.github.nixel2007.familysearch.config.AppProperties;
import io.github.nixel2007.familysearch.store.SecretStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * FamilySearch tokens of everyone who uses this server, by email. Kept in the encrypted
 * store, so they survive a restart.
 */
@Component
public class FamilySearchSessions {

	private static final Logger log = LoggerFactory.getLogger(FamilySearchSessions.class);

	private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9._~+/=-]{10,2000}");

	private static final String STORED_TOKEN = "familysearch-token:";

	private final Map<String, String> tokens = new ConcurrentHashMap<>();

	private final FamilySearchClient client;

	private final SecretStore store;

	public FamilySearchSessions(FamilySearchClient client, SecretStore store, AppProperties properties) {
		this.client = client;
		this.store = store;
		for (String email : properties.allowedEmails()) {
			store.find(STORED_TOKEN + email).ifPresent((token) -> this.tokens.put(email, token));
		}
	}

	/**
	 * Checks the token with FamilySearch and only then replaces the person's previous one.
	 * @return name of the FamilySearch user the token belongs to
	 */
	public String replace(String email, String newToken) {
		String candidate = (newToken != null) ? newToken.strip() : "";
		if (!TOKEN.matcher(candidate).matches()) {
			throw new IllegalArgumentException("This does not look like an fssessionid cookie value.");
		}
		String user = this.client.currentUser(candidate);
		String owner = AppProperties.normalize(email);
		this.tokens.put(owner, candidate);
		this.store.save(STORED_TOKEN + owner, candidate);
		return user;
	}

	public String token(String email) {
		String current = this.tokens.get(AppProperties.normalize(email));
		if (current == null) {
			throw new FamilySearchException(Reason.NO_SESSION,
					"There is no FamilySearch session. Open FamilySearch in a browser or submit a token "
							+ "on this server's /session page.");
		}
		return current;
	}

	@Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT25M")
	public void keepAlive() {
		this.tokens.forEach(this::keepAlive);
	}

	private void keepAlive(String email, String token) {
		try {
			this.client.currentUser(token);
		}
		catch (FamilySearchException ex) {
			if (ex.reason() == Reason.SESSION_EXPIRED && this.tokens.remove(email, token)) {
				this.store.delete(STORED_TOKEN + email);
			}
			log.warn("Could not extend a FamilySearch session: {}", ex.reason());
		}
	}

}
