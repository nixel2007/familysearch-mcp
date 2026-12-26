package io.github.nixel2007.familysearch.agent;

import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.web.authentication.OAuth2AuthorizationCodeRequestAuthenticationConverter;
import org.springframework.security.web.authentication.AuthenticationConverter;

/**
 * Whatever scopes an agent asks for, the request is about the only one there is.
 */
public class AgentRequestConverter implements AuthenticationConverter {

	private final AuthenticationConverter requests = new OAuth2AuthorizationCodeRequestAuthenticationConverter();

	@Override
	public Authentication convert(HttpServletRequest request) {
		if (!(this.requests.convert(request) instanceof OAuth2AuthorizationCodeRequestAuthenticationToken asked)) {
			return null;
		}
		return new OAuth2AuthorizationCodeRequestAuthenticationToken(asked.getAuthorizationUri(), asked.getClientId(),
				(Authentication) asked.getPrincipal(), asked.getRedirectUri(), asked.getState(), Set.of(Agents.SCOPE),
				asked.getAdditionalParameters());
	}

}
