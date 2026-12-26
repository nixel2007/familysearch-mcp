package io.github.nixel2007.familysearch.config;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;

/**
 * Настройки сервера. Секреты приходят из переменных окружения; без них или со слишком
 * короткими значениями сервер не запускается.
 */
@ConfigurationProperties("app")
public record AppProperties(String publicUrl, String ownerName, String ownerPassword, String clientSecret,
		String dataDir) {

	public AppProperties {
		Assert.hasText(dataDir, "Не задан APP_DATA_DIR");
		Assert.hasText(publicUrl, "Не задан APP_PUBLIC_URL");
		Assert.hasText(ownerName, "Не задан APP_OWNER_NAME");
		Assert.isTrue(ownerPassword != null && ownerPassword.length() >= 16,
				"APP_OWNER_PASSWORD должен быть не короче 16 символов");
		Assert.isTrue(clientSecret != null && clientSecret.length() >= 24,
				"APP_CLIENT_SECRET должен быть не короче 24 символов");
	}

	/**
	 * Ключ userscript: даёт право только заменить токен FamilySearch и не раскрывает
	 * секрет, из которого получен.
	 */
	public String uploadKey() {
		return deriveKey("session-upload");
	}

	/**
	 * Отдельный ключ под каждую задачу, полученный из секрета клиента.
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
