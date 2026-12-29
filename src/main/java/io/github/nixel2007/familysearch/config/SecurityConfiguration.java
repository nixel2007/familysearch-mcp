package io.github.nixel2007.familysearch.config;

import java.util.function.Consumer;

import io.github.nixel2007.familysearch.agent.AgentRefreshTokens;
import io.github.nixel2007.familysearch.agent.AgentRequestConverter;
import io.github.nixel2007.familysearch.agent.Agents;
import io.github.nixel2007.familysearch.session.UploadKeys;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import org.springaicommunity.mcp.security.authorizationserver.config.LocalhostWildcardPortValidator;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.core.oidc.StandardClaimNames;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationServerMetadata;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationContext;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.token.DelegatingOAuth2TokenGenerator;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenGenerator;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;

import static org.springaicommunity.mcp.security.authorizationserver.config.McpAuthorizationServerConfigurer.mcpAuthorizationServer;
import static org.springaicommunity.mcp.security.server.config.McpServerOAuth2Configurer.mcpServerOAuth2;
import static org.springframework.security.oauth2.server.authorization.authentication.OAuth2AuthorizationCodeRequestAuthenticationValidator.DEFAULT_SCOPE_VALIDATOR;

/**
 * The authorization server and the MCP server it protects live in one application. People
 * sign in with Google, and only those on the list get in, or there is one owner with a
 * password. Any agent may ask to connect, and the signed-in person decides.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {

	private static final String CONNECT = "/connect";

	private static final String SIGN_IN = "/oauth2/authorization";

	private static final String GOOGLE_SIGN_IN = SIGN_IN + "/google";

	@Bean
	@Order(1)
	SecurityFilterChain authorizationServer(HttpSecurity http, RegisteredClientRepository agents,
			OAuth2AuthorizationService authorizations, AppProperties properties) {
		// Not a bean, or Spring would use it for all tokens and all sign-ins
		AgentRefreshTokens refreshTokens = new AgentRefreshTokens(agents, authorizations);
		// An agent on the computer listens on a different port every time
		Consumer<OAuth2AuthorizationCodeRequestAuthenticationContext> requestValidator = new LocalhostWildcardPortValidator()
			.andThen(DEFAULT_SCOPE_VALIDATOR);
		return http.authorizeHttpRequests((requests) -> requests.anyRequest().authenticated())
			.with(mcpAuthorizationServer(), (mcp) -> {
				mcp.dynamicClientRegistration(false);
				mcp.authorizationCodeRequestValidator(requestValidator);
				mcp.authorizationServer((server) -> {
					http.securityMatcher(server.getEndpointsMatcher());
					// The library issues refresh tokens only to clients with a secret
					server.tokenGenerator(new DelegatingOAuth2TokenGenerator(
							http.getSharedObject(OAuth2TokenGenerator.class), refreshTokens));
					server.clientAuthentication((clients) -> clients.authenticationConverter(refreshTokens)
						.authenticationProvider(refreshTokens));
					server.authorizationEndpoint((endpoint) -> endpoint.consentPage(CONNECT)
						.authorizationRequestConverter(new AgentRequestConverter())
						// Spring checks a request twice, and the library sets only the second check
						.authorizationCodeRequestAuthenticationValidator(requestValidator));
					server.authorizationServerMetadataEndpoint((endpoint) -> endpoint
						.authorizationServerMetadataCustomizer(SecurityConfiguration::describeForAgents));
				});
			})
			.exceptionHandling((exceptions) -> exceptions.defaultAuthenticationEntryPointFor(
					new LoginUrlAuthenticationEntryPoint(
							properties.hasPassword() ? SignInPagesConfiguration.LOGIN : GOOGLE_SIGN_IN),
					new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
			.build();
	}

	/**
	 * Agents choose how to introduce themselves by these fields. Spring lists methods that
	 * no client can use here and leaves out the only one that works.
	 */
	private static void describeForAgents(OAuth2AuthorizationServerMetadata.Builder metadata) {
		metadata.claim("client_id_metadata_document_supported", true)
			.scope(Agents.SCOPE)
			.tokenEndpointAuthenticationMethods((methods) -> {
				methods.clear();
				methods.add(ClientAuthenticationMethod.NONE.getValue());
			})
			.grantTypes((types) -> {
				types.clear();
				types.add(AuthorizationGrantType.AUTHORIZATION_CODE.getValue());
				types.add(AuthorizationGrantType.REFRESH_TOKEN.getValue());
			});
	}

	@Bean
	@Order(2)
	SecurityFilterChain mcpServer(HttpSecurity http, JwtDecoder jwtDecoder, AppProperties properties) {
		return http.securityMatcher("/mcp", "/mcp/**", "/.well-known/oauth-protected-resource/**")
			.authorizeHttpRequests((requests) -> requests.anyRequest().authenticated())
			.with(mcpServerOAuth2(), (mcp) -> {
				mcp.authorizationServer(properties.publicUrl());
				mcp.protectedResourceMetadataCustomizer(
						(metadata) -> metadata.authorizationServer(properties.publicUrl())
							.resourceName("FamilySearch")
							.scope(Agents.SCOPE));
				mcp.jwtDecoder(onlyAllowed(jwtDecoder, properties));
				mcp.validateAudienceClaim(true);
			})
			.csrf(AbstractHttpConfigurer::disable)
			.sessionManagement((session) -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.build();
	}

	/**
	 * Tokens live longer than the list may stay the same, so the list is checked on every
	 * request and not only at sign-in.
	 */
	private static JwtDecoder onlyAllowed(JwtDecoder decoder, AppProperties properties) {
		return (token) -> {
			Jwt jwt = decoder.decode(token);
			if (!properties.isAllowed(jwt.getSubject())) {
				throw new BadJwtException("This account is not allowed on this server");
			}
			return jwt;
		};
	}

	/**
	 * The userscript has no login, only a key that allows nothing but this request and
	 * tells whose session it is.
	 */
	@Bean
	@Order(3)
	SecurityFilterChain sessionUpload(HttpSecurity http, UploadKeys keys) {
		AuthenticationManager byKey = (request) -> keys.owner(request.getName())
			.map((email) -> new PreAuthenticatedAuthenticationToken(email, null, AuthorityUtils.NO_AUTHORITIES))
			.orElseThrow(() -> new BadCredentialsException("Unknown upload key"));
		AuthenticationFilter filter = new AuthenticationFilter(byKey, SecurityConfiguration::uploadKey);
		filter.setSuccessHandler((request, response, authentication) -> {
			// The request goes on to the controller
		});
		return http.securityMatcher("/api/session")
			.authorizeHttpRequests((requests) -> requests.anyRequest().authenticated())
			.addFilterBefore(filter, UsernamePasswordAuthenticationFilter.class)
			.exceptionHandling((exceptions) -> exceptions
				.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
			.csrf(AbstractHttpConfigurer::disable)
			.sessionManagement((session) -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.build();
	}

	private static Authentication uploadKey(HttpServletRequest request) {
		String key = request.getHeader("X-Upload-Key");
		return (key != null) ? new PreAuthenticatedAuthenticationToken(key, null) : null;
	}

	/**
	 * The link itself is the permission: it is random, short-lived and works once.
	 */
	@Bean
	@Order(4)
	SecurityFilterChain memoryUpload(HttpSecurity http) {
		return http.securityMatcher("/api/memories/*")
			.authorizeHttpRequests((requests) -> requests.anyRequest().permitAll())
			.csrf(AbstractHttpConfigurer::disable)
			.sessionManagement((session) -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.build();
	}

	@Bean
	@Order(5)
	SecurityFilterChain pages(HttpSecurity http, AppProperties properties) {
		if (properties.hasPassword()) {
			http.formLogin((login) -> login.loginPage(SignInPagesConfiguration.LOGIN)
				// Only for those who came straight to the sign-in page
				.defaultSuccessUrl("/session")
				.permitAll())
				.authenticationManager(owner(properties.password()));
		}
		else {
			ClientRegistrationRepository clients = new InMemoryClientRegistrationRepository(
					google(properties.google()));
			http.oauth2Login((login) -> login
				// Google is the only way in, so there is no page to choose from
				.loginPage(GOOGLE_SIGN_IN)
				.failureUrl(SignInPagesConfiguration.REFUSED)
				.clientRegistrationRepository(clients)
				.authorizationEndpoint((endpoint) -> endpoint.authorizationRequestResolver(accountChoice(clients)))
				.userInfoEndpoint((endpoint) -> endpoint.oidcUserService(allowedGoogleUsers(properties))));
		}
		return http.authorizeHttpRequests((requests) -> requests
			// Otherwise a refusal turns into a sign-in
			.dispatcherTypeMatchers(DispatcherType.ERROR)
			.permitAll()
			.requestMatchers("/actuator/health", "/favicon.ico", "/icon.svg", "/icon-192.png",
					SignInPagesConfiguration.REFUSED)
			.permitAll()
			.anyRequest()
			.access((authentication, context) -> new AuthorizationDecision(
					properties.isAllowed(authentication.get().getName()))))
			.headers((headers) -> headers.referrerPolicy((referrer) -> referrer.policy(ReferrerPolicy.NO_REFERRER)))
			.build();
	}

	/**
	 * Not a bean, or Spring would let the password in at other addresses too.
	 */
	private static AuthenticationManager owner(String password) {
		PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
		DaoAuthenticationProvider provider = new DaoAuthenticationProvider(new InMemoryUserDetailsManager(
				User.withUsername(AppProperties.OWNER).password(encoder.encode(password)).build()));
		provider.setPasswordEncoder(encoder);
		return new ProviderManager(provider);
	}

	private static ClientRegistration google(AppProperties.Google google) {
		return CommonOAuth2Provider.GOOGLE.getBuilder("google")
			.clientId(google.clientId())
			.clientSecret(google.clientSecret())
			.scope(OidcScopes.OPENID, OidcScopes.EMAIL)
			.build();
	}

	/**
	 * Without the choice Google silently picks the current account, and whoever was turned
	 * away with the wrong one could not switch.
	 */
	private static OAuth2AuthorizationRequestResolver accountChoice(ClientRegistrationRepository clients) {
		DefaultOAuth2AuthorizationRequestResolver resolver = new DefaultOAuth2AuthorizationRequestResolver(clients,
				SIGN_IN);
		resolver.setAuthorizationRequestCustomizer((request) -> request
			.additionalParameters((parameters) -> parameters.put("prompt", "select_account")));
		return resolver;
	}

	/**
	 * The ID token already has the address, so there is no need to ask Google for more.
	 */
	private static OAuth2UserService<OidcUserRequest, OidcUser> allowedGoogleUsers(AppProperties properties) {
		return (request) -> {
			OidcIdToken token = request.getIdToken();
			if (!Boolean.TRUE.equals(token.getEmailVerified()) || !properties.isAllowed(token.getEmail())) {
				throw new OAuth2AuthenticationException(new OAuth2Error(OAuth2ErrorCodes.ACCESS_DENIED),
						"This Google account is not allowed on this server.");
			}
			return new DefaultOidcUser(AuthorityUtils.NO_AUTHORITIES, token, StandardClaimNames.EMAIL);
		};
	}

}
