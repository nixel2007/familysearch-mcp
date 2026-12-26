package io.github.nixel2007.familysearch.store;

import java.nio.file.Path;
import java.text.ParseException;
import java.util.UUID;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.zaxxer.hikari.HikariDataSource;
import io.github.nixel2007.familysearch.config.AppProperties;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;

/**
 * State that must survive a restart: the FamilySearch token, the signing key and the
 * authorizations issued to Claude.
 */
@Configuration(proxyBeanMethods = false)
class StoreConfiguration {

	private static final String SIGNING_KEY = "jwt-signing-key";

	/**
	 * The database file is encrypted with a key derived from the client secret, which also
	 * determines the file name. A new secret therefore starts with an empty database and
	 * revokes everything issued before.
	 */
	@Bean
	HikariDataSource dataSource(AppProperties properties) {
		String fileId = properties.deriveKey("store-name").replaceAll("[^A-Za-z0-9]", "").substring(0, 12);
		Path file = Path.of(properties.dataDir()).toAbsolutePath().resolve("store-" + fileId);
		HikariDataSource dataSource = new HikariDataSource();
		dataSource.setJdbcUrl("jdbc:h2:file:" + file + ";CIPHER=AES");
		dataSource.setUsername("app");
		// H2 expects two passwords separated by a space: for the file and for the user
		dataSource.setPassword(properties.deriveKey("store-file") + " " + properties.deriveKey("store-user"));
		dataSource.setMaximumPoolSize(4);
		return dataSource;
	}

	@Bean
	SecretStore secretStore(JdbcOperations jdbc) {
		return new JdbcSecretStore(jdbc);
	}

	@Bean
	OAuth2AuthorizationService authorizationService(JdbcOperations jdbc, RegisteredClientRepository clients) {
		return new JdbcOAuth2AuthorizationService(jdbc, clients);
	}

	@Bean
	JWKSource<SecurityContext> jwkSource(SecretStore store) throws ParseException {
		String key = store.find(SIGNING_KEY).orElseGet(() -> {
			String generated = generateKey();
			store.save(SIGNING_KEY, generated);
			return generated;
		});
		return new ImmutableJWKSet<>(new JWKSet(RSAKey.parse(key)));
	}

	private static String generateKey() {
		try {
			return new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate().toJSONString();
		}
		catch (JOSEException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
