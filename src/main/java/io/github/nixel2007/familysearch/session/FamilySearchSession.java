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
 * Токен сессии владельца. Хранится в зашифрованной базе и переживает перезапуск.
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
	 * Проверяет токен в FamilySearch и только потом заменяет им прежний.
	 * @return имя пользователя, которому принадлежит токен
	 */
	public String replace(String newToken) {
		String candidate = (newToken != null) ? newToken.strip() : "";
		if (!TOKEN.matcher(candidate).matches()) {
			throw new IllegalArgumentException("Это не похоже на значение cookie fssessionid.");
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
					"Нет сессии FamilySearch. Откройте FamilySearch в браузере или передайте токен "
							+ "на странице /session этого сервера.");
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
			log.warn("Не удалось продлить сессию FamilySearch: {}", ex.reason());
		}
	}

}
