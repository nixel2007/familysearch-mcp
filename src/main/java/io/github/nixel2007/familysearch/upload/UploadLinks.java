package io.github.nixel2007.familysearch.upload;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import io.github.nixel2007.familysearch.client.FamilySearchMemories.Memory;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Keys that let one file through without signing in. They live in memory only, so a
 * restart cancels them.
 */
@Component
public class UploadLinks {

	public static final Duration LIFETIME = Duration.ofMinutes(15);

	private final Map<String, Pending> pending = new ConcurrentHashMap<>();

	private final SecureRandom random = new SecureRandom();

	private final InstantSource clock;

	@Autowired
	UploadLinks() {
		this(InstantSource.system());
	}

	UploadLinks(InstantSource clock) {
		this.clock = clock;
	}

	private record Pending(Memory memory, Instant expiresAt) {
	}

	private void dropExpired() {
		Instant now = this.clock.instant();
		this.pending.values().removeIf((link) -> now.isAfter(link.expiresAt()));
	}

	public String create(Memory memory) {
		dropExpired();
		byte[] key = new byte[32];
		this.random.nextBytes(key);
		String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(key);
		this.pending.put(encoded, new Pending(memory, this.clock.instant().plus(LIFETIME)));
		return encoded;
	}

	/**
	 * The key is spent only if the upload succeeds, and never serves two uploads at once.
	 */
	<T> T use(String key, Function<Memory, T> upload) {
		dropExpired();
		Pending found = this.pending.remove(key);
		if (found == null) {
			throw new UnknownUploadLinkException();
		}
		try {
			return upload.apply(found.memory());
		}
		catch (RuntimeException ex) {
			this.pending.put(key, found);
			throw ex;
		}
	}

}
