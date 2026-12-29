package io.github.nixel2007.familysearch.config;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

/**
 * Server settings. Secrets come from environment variables; if they are missing or too
 * short, the server does not start.
 * <p>
 * People sign in either with Google or, if there is only one person, with a password.
 *
 * @param password signs in {@link #OWNER}; null when people sign in with Google
 * @param allowedEmails Google accounts that may sign in, or only {@link #OWNER} when
 * there is a password; nobody else can
 */
@ConfigurationProperties("app")
public record AppProperties(String publicUrl, String password, Google google, Set<String> allowedEmails,
		String clientSecret, String dataDir) {

	/**
	 * The name of the only person on a server with a password. It is not an email address,
	 * so nobody gets the same name from Google.
	 */
	public static final String OWNER = "owner";

	private static final int MAX_EMAIL_LENGTH = 80;

	private static final int MIN_PASSWORD_LENGTH = 24;

	/**
	 * BCrypt takes no more than this number of bytes.
	 */
	private static final int MAX_PASSWORD_LENGTH = 72;

	public AppProperties {
		Assert.hasText(dataDir, "APP_DATA_DIR is not set");
		Assert.hasText(publicUrl, "APP_PUBLIC_URL is not set");
		google = (google != null) ? google : new Google(null, null);
		allowedEmails = (allowedEmails != null) ? allowedEmails : Set.of();
		if (StringUtils.hasText(password)) {
			Assert.isTrue(google.isEmpty() && allowedEmails.isEmpty(),
					"APP_PASSWORD replaces GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET and APP_ALLOWED_EMAILS: "
							+ "remove either it or them");
			Assert.isTrue(
					password.length() >= MIN_PASSWORD_LENGTH
							&& password.getBytes(StandardCharsets.UTF_8).length <= MAX_PASSWORD_LENGTH,
					"APP_PASSWORD must be at least 24 characters and at most 72 bytes in UTF-8");
			allowedEmails = Set.of(OWNER);
		}
		else {
			password = null;
			Assert.isTrue(google.isComplete() && !allowedEmails.isEmpty(),
					"Set either APP_PASSWORD or all of GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET and APP_ALLOWED_EMAILS");
			allowedEmails = allowedEmails.stream()
				.map(AppProperties::normalize)
				.collect(Collectors.toUnmodifiableSet());
			Assert.isTrue(allowedEmails.stream().allMatch(AppProperties::isEmail),
					"APP_ALLOWED_EMAILS must be a comma-separated list of email addresses");
		}
		Assert.isTrue(clientSecret != null && clientSecret.length() >= 24,
				"APP_CLIENT_SECRET must be at least 24 characters long");
	}

	/**
	 * This server as Google knows it.
	 */
	public record Google(String clientId, String clientSecret) {

		private boolean isEmpty() {
			return !StringUtils.hasText(this.clientId) && !StringUtils.hasText(this.clientSecret);
		}

		private boolean isComplete() {
			return StringUtils.hasText(this.clientId) && StringUtils.hasText(this.clientSecret);
		}

		@Override
		public String toString() {
			return "Google[clientId=" + this.clientId + "]";
		}

	}

	public boolean hasPassword() {
		return this.password != null;
	}

	public static String normalize(String email) {
		return email.strip().toLowerCase(Locale.ROOT);
	}

	private static boolean isEmail(String value) {
		return value.length() <= MAX_EMAIL_LENGTH && value.matches("[^@\\s]+@[^@\\s]+");
	}

	public boolean isAllowed(String email) {
		return email != null && this.allowedEmails.contains(normalize(email));
	}

	/**
	 * A separate key for each purpose, derived from the client secret.
	 */
	public String deriveKey(String purpose) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(this.clientSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			byte[] key = mac.doFinal(purpose.getBytes(StandardCharsets.UTF_8));
			return Base64.getUrlEncoder().withoutPadding().encodeToString(key);
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException(ex);
		}
	}

	@Override
	public String toString() {
		return "AppProperties[publicUrl=" + this.publicUrl + "]";
	}

}
