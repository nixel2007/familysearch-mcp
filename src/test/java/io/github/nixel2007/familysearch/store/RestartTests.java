package io.github.nixel2007.familysearch.store;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import io.github.nixel2007.familysearch.FamilysearchMcpApplication;
import io.github.nixel2007.familysearch.agent.TestAgent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.client.metadata.ClientIdMetadataDocumentResolver;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;

import static org.assertj.core.api.Assertions.assertThat;

class RestartTests {

	private static final String SECRET = "test-client-secret-1234567890";

	private static final String TOKEN = "p0-SecretFamilySearchToken";

	@TempDir
	private Path dataDir;

	@Test
	void familySearchTokenSurvivesRestartAndIsNotReadableOnDisk() throws IOException {
		try (ConfigurableApplicationContext first = start(SECRET)) {
			first.getBean(SecretStore.class).save("familysearch-token:owner@gmail.com", TOKEN);
		}
		assertThat(filesOnDisk()).isNotEmpty().noneMatch((content) -> content.contains(TOKEN));
		try (ConfigurableApplicationContext second = start(SECRET)) {
			SecretStore store = second.getBean(SecretStore.class);
			assertThat(store.find("familysearch-token:owner@gmail.com")).contains(TOKEN);
			store.save("familysearch-token:owner@gmail.com", TOKEN + "2");
			assertThat(store.find("familysearch-token:owner@gmail.com")).contains(TOKEN + "2");
			store.delete("familysearch-token:owner@gmail.com");
			assertThat(store.find("familysearch-token:owner@gmail.com")).isEmpty();
		}
	}

	@Test
	void accessTokenIssuedBeforeRestartIsStillAccepted() {
		String accessToken;
		try (ConfigurableApplicationContext first = start(SECRET)) {
			accessToken = new NimbusJwtEncoder(jwkSource(first)).encode(JwtEncoderParameters.from(JwtClaimsSet.builder()
				.subject("owner")
				.expiresAt(Instant.now().plusSeconds(600))
				.build())).getTokenValue();
		}
		try (ConfigurableApplicationContext second = start(SECRET)) {
			Jwt jwt = second.getBean(JwtDecoder.class).decode(accessToken);
			assertThat(jwt.getSubject()).isEqualTo("owner");
		}
	}

	@Test
	void refreshTokenSurvivesRestart() {
		try (ConfigurableApplicationContext first = start(SECRET)) {
			Instant now = Instant.now();
			first.getBean(OAuth2AuthorizationService.class)
				.save(OAuth2Authorization
					.withRegisteredClient(first.getBean(RegisteredClientRepository.class).findByClientId(TestAgent.CLAUDE))
					.principalName("owner")
					.authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
					.refreshToken(new OAuth2RefreshToken("refresh-1", now, now.plusSeconds(600)))
					.build());
		}
		try (ConfigurableApplicationContext second = start(SECRET)) {
			OAuth2Authorization found = second.getBean(OAuth2AuthorizationService.class)
				.findByToken("refresh-1", OAuth2TokenType.REFRESH_TOKEN);
			assertThat(found).isNotNull();
			assertThat(found.getPrincipalName()).isEqualTo("owner");
		}
	}

	@Test
	void newClientSecretStartsWithEmptyStore() {
		try (ConfigurableApplicationContext first = start(SECRET)) {
			first.getBean(SecretStore.class).save("familysearch-token:owner@gmail.com", TOKEN);
		}
		try (ConfigurableApplicationContext second = start(SECRET + "-rotated")) {
			assertThat(second.getBean(SecretStore.class).find("familysearch-token:owner@gmail.com")).isEmpty();
		}
	}

	@SuppressWarnings("unchecked")
	private static JWKSource<SecurityContext> jwkSource(ConfigurableApplicationContext context) {
		return context.getBean(JWKSource.class);
	}

	private ConfigurableApplicationContext start(String clientSecret) {
		return new SpringApplicationBuilder(FamilysearchMcpApplication.class, Web.class).run("--server.port=0",
				"--app.public-url=http://localhost", "--app.allowed-emails=owner@gmail.com",
				"--GOOGLE_CLIENT_ID=test-google-client", "--GOOGLE_CLIENT_SECRET=test-google-secret",
				"--app.client-secret=" + clientSecret, "--app.data-dir=" + this.dataDir);
	}

	/**
	 * Stands in for the web where agents publish their documents.
	 */
	@TestConfiguration(proxyBeanMethods = false)
	static class Web {

		@Bean
		@Primary
		ClientIdMetadataDocumentResolver documents() {
			return (address) -> TestAgent.claudeDocument();
		}

	}

	private List<String> filesOnDisk() throws IOException {
		try (Stream<Path> files = Files.walk(this.dataDir)) {
			return files.filter(Files::isRegularFile).map(RestartTests::read).toList();
		}
	}

	private static String read(Path file) {
		try {
			return Files.readString(file, StandardCharsets.ISO_8859_1);
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
