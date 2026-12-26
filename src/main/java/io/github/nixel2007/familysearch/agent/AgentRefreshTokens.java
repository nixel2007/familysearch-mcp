package io.github.nixel2007.familysearch.agent;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.keygen.Base64StringKeyGenerator;
import org.springframework.security.crypto.keygen.StringKeyGenerator;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenGenerator;
import org.springframework.security.web.authentication.AuthenticationConverter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Refresh tokens for agents without a secret, which Spring does not issue. OAuth 2.1
 * allows them if every token works once. A used token that comes back means that two
 * parties have it, so the connection ends for both.
 * <p>
 * The token starts with the ID of its authorization: a used token is no longer stored, and
 * this is how its connection is found.
 */
public class AgentRefreshTokens
		implements OAuth2TokenGenerator<OAuth2RefreshToken>, AuthenticationConverter, AuthenticationProvider {

	/**
	 * An agent may send the same request twice, for example after a timeout. That is refused
	 * but does not end the connection.
	 */
	private static final Duration RETRY = Duration.ofMinutes(1);

	private static final Logger log = LoggerFactory.getLogger(AgentRefreshTokens.class);

	private final StringKeyGenerator random = new Base64StringKeyGenerator(Base64.getUrlEncoder().withoutPadding(),
			64);

	private final RequestMatcher tokenEndpoint = PathPatternRequestMatcher.withDefaults()
		.matcher(HttpMethod.POST, "/oauth2/token");

	private final RegisteredClientRepository agents;

	private final OAuth2AuthorizationService authorizations;

	public AgentRefreshTokens(RegisteredClientRepository agents, OAuth2AuthorizationService authorizations) {
		this.agents = agents;
		this.authorizations = authorizations;
	}

	@Override
	public OAuth2RefreshToken generate(OAuth2TokenContext context) {
		OAuth2Authorization authorization = context.getAuthorization();
		if (!OAuth2TokenType.REFRESH_TOKEN.equals(context.getTokenType()) || authorization == null) {
			return null;
		}
		Instant now = Instant.now();
		return new OAuth2RefreshToken(authorization.getId() + "." + this.random.generateKey(), now,
				now.plus(context.getRegisteredClient().getTokenSettings().getRefreshTokenTimeToLive()));
	}

	/**
	 * Without a secret, the refresh token itself is what the agent proves itself with.
	 */
	@Override
	public Authentication convert(HttpServletRequest request) {
		String clientId = request.getParameter(OAuth2ParameterNames.CLIENT_ID);
		String token = request.getParameter(OAuth2ParameterNames.REFRESH_TOKEN);
		if (clientId == null || token == null || !this.tokenEndpoint.matches(request)
				|| !AuthorizationGrantType.REFRESH_TOKEN.getValue()
					.equals(request.getParameter(OAuth2ParameterNames.GRANT_TYPE))
				|| request.getHeader(HttpHeaders.AUTHORIZATION) != null
				|| request.getParameter(OAuth2ParameterNames.CLIENT_SECRET) != null
				|| request.getParameter(OAuth2ParameterNames.CLIENT_ASSERTION) != null) {
			return null;
		}
		return new OAuth2ClientAuthenticationToken(clientId, ClientAuthenticationMethod.NONE, null,
				Map.of(OAuth2ParameterNames.REFRESH_TOKEN, token));
	}

	@Override
	public Authentication authenticate(Authentication authentication) {
		OAuth2ClientAuthenticationToken request = (OAuth2ClientAuthenticationToken) authentication;
		if (!ClientAuthenticationMethod.NONE.equals(request.getClientAuthenticationMethod())
				|| !(request.getAdditionalParameters()
					.get(OAuth2ParameterNames.REFRESH_TOKEN) instanceof String token)) {
			return null;
		}
		RegisteredClient agent = this.agents.findByClientId(request.getName());
		if (agent == null) {
			throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_CLIENT);
		}
		endConnectionIfUsed(agent, token);
		return new OAuth2ClientAuthenticationToken(agent, ClientAuthenticationMethod.NONE, null);
	}

	private void endConnectionIfUsed(RegisteredClient agent, String token) {
		if (this.authorizations.findByToken(token, OAuth2TokenType.REFRESH_TOKEN) != null) {
			return;
		}
		OAuth2Authorization authorization = this.authorizations.findById(token.split("\\.", 2)[0]);
		if (authorization == null || !authorization.getRegisteredClientId().equals(agent.getId())
				|| authorization.getRefreshToken() == null) {
			return;
		}
		Instant replaced = authorization.getRefreshToken().getToken().getIssuedAt();
		if (replaced != null && replaced.isBefore(Instant.now().minus(RETRY))) {
			log.warn("A used refresh token came back, the connection of {} is closed", agent.getId());
			this.authorizations.remove(authorization);
		}
	}

	@Override
	public boolean supports(Class<?> authentication) {
		return OAuth2ClientAuthenticationToken.class.isAssignableFrom(authentication);
	}

}
