package io.github.nixel2007.familysearch.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;

import static org.springaicommunity.mcp.security.authorizationserver.config.McpAuthorizationServerConfigurer.mcpAuthorizationServer;
import static org.springaicommunity.mcp.security.server.config.McpServerOAuth2Configurer.mcpServerOAuth2;
import static org.springframework.security.config.Customizer.withDefaults;

/**
 * The authorization server and the MCP server it protects live in one application. The
 * OAuth client is predefined and dynamic registration is off: the server has one user.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfiguration {

	@Bean
	@Order(1)
	SecurityFilterChain authorizationServer(HttpSecurity http) {
		return http.authorizeHttpRequests((requests) -> requests.anyRequest().authenticated())
			.with(mcpAuthorizationServer(), (mcp) -> {
				mcp.dynamicClientRegistration(false);
				mcp.authorizationServer((server) -> http.securityMatcher(server.getEndpointsMatcher()));
			})
			.exceptionHandling((exceptions) -> exceptions.defaultAuthenticationEntryPointFor(
					new LoginUrlAuthenticationEntryPoint("/login"),
					new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
			.build();
	}

	@Bean
	@Order(2)
	SecurityFilterChain mcpServer(HttpSecurity http, JwtDecoder jwtDecoder, AppProperties properties) {
		return http.securityMatcher("/mcp", "/mcp/**", "/.well-known/oauth-protected-resource/**")
			.authorizeHttpRequests((requests) -> requests.anyRequest().authenticated())
			.with(mcpServerOAuth2(), (mcp) -> {
				mcp.authorizationServer(properties.publicUrl());
				mcp.resourceName("FamilySearch");
				mcp.jwtDecoder(jwtDecoder);
				mcp.validateAudienceClaim(true);
			})
			.csrf(AbstractHttpConfigurer::disable)
			.sessionManagement((session) -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.build();
	}

	/**
	 * The userscript has no login, only a key that allows nothing but this request.
	 */
	@Bean
	@Order(3)
	SecurityFilterChain sessionUpload(HttpSecurity http, AppProperties properties) {
		return http.securityMatcher("/api/session")
			.authorizeHttpRequests((requests) -> requests.anyRequest()
				.access((authentication, context) -> new AuthorizationDecision(
						properties.isUploadKey(context.getRequest().getHeader("X-Upload-Key")))))
			.exceptionHandling((exceptions) -> exceptions
				.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
			.csrf(AbstractHttpConfigurer::disable)
			.sessionManagement((session) -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.build();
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
	SecurityFilterChain ownerPages(HttpSecurity http) {
		return http.authorizeHttpRequests((requests) -> requests
			.requestMatchers("/actuator/health", "/favicon.ico", "/icon.svg", "/icon-192.png")
			.permitAll()
			.anyRequest()
			.authenticated())
			.formLogin(withDefaults())
			.headers((headers) -> headers.referrerPolicy((referrer) -> referrer.policy(ReferrerPolicy.NO_REFERRER)))
			.build();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}

	@Bean
	UserDetailsService owner(AppProperties properties, PasswordEncoder passwordEncoder) {
		return new InMemoryUserDetailsManager(User.withUsername(properties.ownerName())
			.password(passwordEncoder.encode(properties.ownerPassword()))
			.roles("OWNER")
			.build());
	}

}
