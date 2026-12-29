package io.github.nixel2007.familysearch.config;

import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * A server on a public address must not start with sign-in half set up.
 */
class AppPropertiesTests {

	private static final String PASSWORD = "correct-horse-battery-staple";

	private static final Map<String, String> GOOGLE = Map.of("app.allowed-emails", "anna@gmail.com",
			"app.google.client-id", "id", "app.google.client-secret", "secret");

	@Test
	void passwordAloneIsEnoughAndLetsInOnlyTheOwner() {
		AppProperties properties = bind(Map.of("app.password", PASSWORD));

		assertThat(properties.allowedEmails()).containsExactly("owner");
		assertThat(properties.isAllowed("owner")).isTrue();
		assertThat(properties.isAllowed("anna@gmail.com")).isFalse();
	}

	@Test
	void googleWorksWithoutPassword() {
		assertThat(bind(GOOGLE).allowedEmails()).containsExactly("anna@gmail.com");
	}

	@Test
	void emptyVariablesAreNotSet() {
		assertThat(bind(Map.of("app.password", PASSWORD, "app.allowed-emails", "", "app.google.client-id", "",
				"app.google.client-secret", ""))
			.allowedEmails()).containsExactly("owner");
	}

	@ParameterizedTest
	@ValueSource(strings = { "app.allowed-emails", "app.google.client-id", "app.google.client-secret" })
	void passwordAndGoogleDoNotMix(String name) {
		assertRefused(Map.of("app.password", PASSWORD, name, GOOGLE.get(name)), "APP_PASSWORD");
	}

	@Test
	void serverWithoutAnySignInDoesNotStart() {
		assertRefused(Map.of(), "APP_PASSWORD");
	}

	@ParameterizedTest
	@ValueSource(strings = { "app.allowed-emails", "app.google.client-id", "app.google.client-secret" })
	void googleNeedsAllItsSettings(String missing) {
		Map<String, String> settings = new TreeMap<>(GOOGLE);
		settings.remove(missing);

		assertRefused(settings, "GOOGLE_CLIENT_ID");
	}

	/**
	 * Nothing slows down guessing, so only the length protects the password. The upper
	 * limit is that of BCrypt.
	 */
	@Test
	void passwordOfWrongLengthIsRefused() {
		assertRefused(Map.of("app.password", "x".repeat(23)), "APP_PASSWORD must be");
		assertRefused(Map.of("app.password", "x".repeat(73)), "APP_PASSWORD must be");
		assertRefused(Map.of("app.password", "ы".repeat(37)), "72 bytes");
	}

	private static void assertRefused(Map<String, String> settings, String message) {
		assertThatExceptionOfType(BindException.class).isThrownBy(() -> bind(settings))
			.havingRootCause()
			.withMessageContaining(message)
			.withMessageNotContaining(settings.getOrDefault("app.password", PASSWORD));
	}

	private static AppProperties bind(Map<String, String> settings) {
		Map<String, String> all = new TreeMap<>(settings);
		all.put("app.public-url", "http://localhost");
		all.put("app.client-secret", "test-client-secret-1234567890");
		all.put("app.data-dir", "data");
		return new Binder(new MapConfigurationPropertySource(all)).bind("app", AppProperties.class).get();
	}

}
