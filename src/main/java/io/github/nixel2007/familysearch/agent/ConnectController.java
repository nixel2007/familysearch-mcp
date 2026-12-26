package io.github.nixel2007.familysearch.agent;

import java.net.URI;
import java.security.Principal;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/**
 * Asks the signed-in person whether an agent may connect. Spring sends them here from the
 * authorization endpoint and gets the answer there.
 */
@Controller
class ConnectController {

	static final String PAGE = "/connect";

	private static final OAuth2TokenType STATE = new OAuth2TokenType(OAuth2ParameterNames.STATE);

	private static final Set<String> LOOPBACK = Set.of("localhost", "127.0.0.1", "[::1]");

	private final OAuth2AuthorizationService authorizations;

	private final RegisteredClientRepository agents;

	ConnectController(OAuth2AuthorizationService authorizations, RegisteredClientRepository agents) {
		this.authorizations = authorizations;
		this.agents = agents;
	}

	@GetMapping(PAGE)
	String ask(@RequestParam String state, Principal principal, Model model) {
		OAuth2Authorization authorization = this.authorizations.findByToken(state, STATE);
		if (authorization == null || !authorization.getPrincipalName().equals(principal.getName())) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "There is no such request");
		}
		RegisteredClient agent = this.agents.findById(authorization.getRegisteredClientId());
		if (agent == null) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The agent is no longer available");
		}
		model.addAttribute("email", principal.getName());
		model.addAttribute("question", Question.of(agent, authorization, state));
		return "connect";
	}

	record Question(String name, String publisher, String destination, boolean onThisComputer, String clientId,
			String state, String scope) {

		private static Question of(RegisteredClient agent, OAuth2Authorization authorization, String state) {
			OAuth2AuthorizationRequest request = authorization.getAttribute(OAuth2AuthorizationRequest.class.getName());
			String redirectUri = (request != null && StringUtils.hasText(request.getRedirectUri()))
					? request.getRedirectUri() : agent.getRedirectUris().iterator().next();
			URI destination = URI.create(redirectUri);
			return new Question(agent.getClientName(), URI.create(agent.getClientId()).getAuthority(),
					destination.getAuthority(), LOOPBACK.contains(destination.getHost()), agent.getClientId(), state,
					Agents.SCOPE);
		}

	}

}
