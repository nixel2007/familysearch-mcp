package io.github.nixel2007.familysearch.upload;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.concurrent.atomic.AtomicReference;

import io.github.nixel2007.familysearch.client.FamilySearchMemories.Memory;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class UploadLinksTests {

	private static final String EMAIL = "anna@gmail.com";

	private static final Memory MEMORY = new Memory("TEST-AAA", "Скан", null, null);

	private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-26T12:00:00Z"));

	private final UploadLinks links = new UploadLinks((InstantSource) this.now::get);

	private String use(String key) {
		return this.links.use(key, (email, memory) -> email + " " + memory.title());
	}

	@Test
	void linkWorksOnceForWhoeverAskedForIt() {
		String key = this.links.create(EMAIL, MEMORY);

		assertThat(use(key)).isEqualTo("anna@gmail.com Скан");
		assertThatExceptionOfType(UnknownUploadLinkException.class).isThrownBy(() -> use(key));
	}

	@Test
	void failedUploadKeepsLink() {
		String key = this.links.create(EMAIL, MEMORY);

		assertThatIllegalStateException().isThrownBy(() -> this.links.use(key, (email, memory) -> {
			throw new IllegalStateException();
		}));
		assertThat(use(key)).isEqualTo("anna@gmail.com Скан");
	}

	@Test
	void linkExpires() {
		String key = this.links.create(EMAIL, MEMORY);
		this.now.updateAndGet((instant) -> instant.plus(UploadLinks.LIFETIME).plus(Duration.ofSeconds(1)));

		assertThatExceptionOfType(UnknownUploadLinkException.class).isThrownBy(() -> use(key));
	}

}
