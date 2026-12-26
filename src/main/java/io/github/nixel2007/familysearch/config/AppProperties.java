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
import org.springframework.util.CollectionUtils;

/**
 * Server settings. Secrets come from environment variables; if they are missing or too
 * short, the server does not start.
 *
 * @param allowedEmails Google accounts that may sign in; nobody else can
 */
@ConfigurationProperties("app")
public record AppProperties(String publicUrl, Set<String> allowedEmails, String clientSecret, String dataDir) {

	private static final int MAX_EMAIL_LENGTH = 80;

	public AppProperties {
		Assert.hasText(dataDir, "APP_DATA_DIR is not set");
		Assert.hasText(publicUrl, "APP_PUBLIC_URL is not set");
		Assert.isTrue(!CollectionUtils.isEmpty(allowedEmails), "APP_ALLOWED_EMAILS is not set");
		allowedEmails = allowedEmails.stream().map(AppProperties::normalize).collect(Collectors.toUnmodifiableSet());
		Assert.isTrue(allowedEmails.stream().allMatch(AppProperties::isEmail),
				"APP_ALLOWED_EMAILS must be a comma-separated list of email addresses");
		Assert.isTrue(clientSecret != null && clientSecret.length() >= 24,
				"APP_CLIENT_SECRET must be at least 24 characters long");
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
