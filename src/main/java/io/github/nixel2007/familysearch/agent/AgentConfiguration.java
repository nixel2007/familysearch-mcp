package io.github.nixel2007.familysearch.agent;

import io.github.nixel2007.familysearch.config.AppProperties;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.client.metadata.ClientIdMetadataDocumentResolver;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;

@Configuration(proxyBeanMethods = false)
class AgentConfiguration {

	@Bean
	ClientIdMetadataDocumentResolver agentDocuments() {
		return new AgentDocuments();
	}

	@Bean
	RegisteredClientRepository agents(ClientIdMetadataDocumentResolver documents) {
		return new Agents(documents);
	}

	@Bean
	OAuth2AuthorizationConsentService noRememberedConsents() {
		return new NoRememberedConsents();
	}

	/**
	 * Whoever is no longer on the list cannot refresh a token either, so the agent asks to
	 * sign in again instead of failing on every call.
	 */
	@Bean
	OAuth2TokenCustomizer<JwtEncodingContext> tokensOnlyForAllowed(AppProperties properties) {
		return (context) -> {
			if (!properties.isAllowed(context.getPrincipal().getName())) {
				throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT);
			}
		};
	}

}
