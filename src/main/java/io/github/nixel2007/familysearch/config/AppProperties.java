package io.github.nixel2007.familysearch.config;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;

/**
 * Server settings. Secrets come from environment variables; if they are missing or too
 * short, the server does not start.
 */
@ConfigurationProperties("app")
public record AppProperties(String publicUrl, String ownerName, String ownerPassword, String clientSecret,
		String dataDir) {

	public AppProperties {
		Assert.hasText(dataDir, "APP_DATA_DIR is not set");
		Assert.hasText(publicUrl, "APP_PUBLIC_URL is not set");
		Assert.hasText(ownerName, "APP_OWNER_NAME is not set");
		Assert.isTrue(ownerPassword != null && ownerPassword.length() >= 16,
				"APP_OWNER_PASSWORD must be at least 16 characters long");
		Assert.isTrue(clientSecret != null && clientSecret.length() >= 24,
				"APP_CLIENT_SECRET must be at least 24 characters long");
	}

	/**
	 * The userscript key: it only allows replacing the FamilySearch token and does not
	 * reveal the secret it is derived from.
	 */
	public String uploadKey() {
		return deriveKey("session-upload");
	}

	/**
	 * Compares in constant time, so that response times give no hint about the key.
	 */
	public boolean isUploadKey(String candidate) {
		return candidate != null && MessageDigest.isEqual(candidate.getBytes(StandardCharsets.UTF_8),
				uploadKey().getBytes(StandardCharsets.UTF_8));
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
