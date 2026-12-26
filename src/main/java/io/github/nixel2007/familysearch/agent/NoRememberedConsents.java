package io.github.nixel2007.familysearch.agent;

import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsent;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;

/**
 * The question is asked for every connection. An answer from the past would let someone
 * else's connection through, and Spring would also add it to a refusal.
 */
public class NoRememberedConsents implements OAuth2AuthorizationConsentService {

	@Override
	public void save(OAuth2AuthorizationConsent consent) {
		// Not kept on purpose
	}

	@Override
	public void remove(OAuth2AuthorizationConsent consent) {
		// There is nothing to remove
	}

	@Override
	public OAuth2AuthorizationConsent findById(String registeredClientId, String principalName) {
		return null;
	}

}
