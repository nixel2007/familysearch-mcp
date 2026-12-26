package io.github.nixel2007.familysearch.session;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;

import io.github.nixel2007.familysearch.config.AppProperties;
import io.github.nixel2007.familysearch.store.SecretStore;

import org.springframework.stereotype.Component;

/**
 * Userscript keys, one for each person. A key only allows replacing that person's
 * FamilySearch token. Keys are random: everyone who connects Claude knows the client
 * secret, so nothing may be derived from it.
 */
@Component
public class UploadKeys {

	private static final String STORED_KEY = "upload-key:";

	private final SecureRandom random = new SecureRandom();

	private final SecretStore store;

	private final AppProperties properties;

	public UploadKeys(SecretStore store, AppProperties properties) {
		this.store = store;
		this.properties = properties;
	}

	/**
	 * The key is created when first asked for and then stays the same.
	 */
	synchronized String of(String email) {
		String name = STORED_KEY + AppProperties.normalize(email);
		return this.store.find(name).orElseGet(() -> {
			byte[] bytes = new byte[32];
			this.random.nextBytes(bytes);
			String key = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
			this.store.save(name, key);
			return key;
		});
	}

	/**
	 * Only people who are still on the list are looked up, so the key of a removed person
	 * stops working. Compares in constant time.
	 */
	public Optional<String> owner(String key) {
		byte[] candidate = key.getBytes(StandardCharsets.UTF_8);
		return this.properties.allowedEmails()
			.stream()
			.filter((email) -> this.store.find(STORED_KEY + email)
				.filter((stored) -> MessageDigest.isEqual(candidate, stored.getBytes(StandardCharsets.UTF_8)))
				.isPresent())
			.findFirst();
	}

}
