package io.github.nixel2007.familysearch.agent;

import java.net.URI;
import java.time.Duration;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springaicommunity.mcp.security.common.url.DefaultUrlValidator;
import org.springaicommunity.mcp.security.common.url.InvalidUrlException;

import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.client.metadata.ClientIdMetadataDocumentResolver;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.client.metadata.ClientIdUrlValidator;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.client.metadata.DefaultClientMetadataValidator;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.client.metadata.InvalidClientMetadataException;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.server.authorization.OAuth2ClientRegistration;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationException;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClientException;

/**
 * Agents are not registered here. The client ID is the address of a document in which the
 * agent describes itself, so the server keeps no list of them and any agent can be found
 * again after a restart.
 */
public class Agents implements RegisteredClientRepository {

	/**
	 * Everything an agent can get. There is always exactly one scope: a request without any
	 * would not be shown to the person.
	 */
	public static final String SCOPE = "familysearch";

	/**
	 * The size of the column in the database.
	 */
	private static final int MAX_ID_LENGTH = 500;

	private static final int MAX_NAME_LENGTH = 60;

	private static final Logger log = LoggerFactory.getLogger(Agents.class);

	private final ClientIdUrlValidator addressValidator = new ClientIdUrlValidator();

	private final DefaultClientMetadataValidator descriptionValidator = new DefaultClientMetadataValidator(
			new DefaultUrlValidator(true));

	/**
	 * Limited, because strangers decide what gets here.
	 */
	private final Cache<String, RegisteredClient> known = Caffeine.newBuilder()
		.maximumSize(100)
		.expireAfterWrite(Duration.ofHours(1))
		.build();

	private final ClientIdMetadataDocumentResolver documents;

	public Agents(ClientIdMetadataDocumentResolver documents) {
		this.documents = documents;
	}

	@Override
	public void save(RegisteredClient agent) {
		throw new UnsupportedOperationException("Agents describe themselves and are not saved");
	}

	@Override
	public RegisteredClient findById(String id) {
		return findByClientId(id);
	}

	@Override
	public RegisteredClient findByClientId(String clientId) {
		return this.known.get(clientId, this::load);
	}

	private RegisteredClient load(String clientId) {
		try {
			if (clientId.length() > MAX_ID_LENGTH) {
				throw new InvalidClientMetadataException("The address is too long", clientId, "client_id");
			}
			this.addressValidator.validateUrl(clientId);
			URI address = URI.create(clientId);
			OAuth2ClientRegistration description = this.documents.resolve(address).clientRegistration();
			validate(clientId, description);
			return agent(address, description);
		}
		catch (InvalidUrlException | InvalidClientMetadataException ex) {
			log.info("Agent refused: {}", ex.getMessage());
			return null;
		}
		catch (RestClientException ex) {
			log.warn("Agent's document is not available: {}", ex.getMessage());
			// This type is the only one that the authorization endpoint can answer with
			throw new OAuth2AuthorizationCodeRequestAuthenticationException(
					new OAuth2Error(OAuth2ErrorCodes.TEMPORARILY_UNAVAILABLE,
							"The document of this client is not available", null),
					ex, null);
		}
	}

	private void validate(String clientId, OAuth2ClientRegistration description) throws InvalidClientMetadataException {
		this.descriptionValidator.validate(clientId, description);
		String method = description.getTokenEndpointAuthenticationMethod();
		if (StringUtils.hasText(method) && !ClientAuthenticationMethod.NONE.getValue().equals(method)) {
			throw new InvalidClientMetadataException("Only clients without a secret are supported, not " + method,
					clientId, "token_endpoint_auth_method");
		}
	}

	private static RegisteredClient agent(URI address, OAuth2ClientRegistration description) {
		String name = StringUtils.hasText(description.getClientName()) ? description.getClientName()
				: address.getHost();
		return RegisteredClient.withId(address.toString())
			.clientId(address.toString())
			.clientName(StringUtils.truncate(name, MAX_NAME_LENGTH))
			.clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
			.authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
			.authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
			.redirectUris((uris) -> uris.addAll(description.getRedirectUris()))
			.scope(SCOPE)
			.clientSettings(ClientSettings.builder().requireProofKey(true).requireAuthorizationConsent(true).build())
			.tokenSettings(TokenSettings.builder()
				.accessTokenTimeToLive(Duration.ofHours(1))
				.refreshTokenTimeToLive(Duration.ofDays(30))
				.reuseRefreshTokens(false)
				.build())
			.build();
	}

}
