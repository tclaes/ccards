package com.ccards.api.security;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.ccards.api.service.AccessTokenIssuer;

import jakarta.servlet.DispatcherType;

/**
 * A stateless API: every request that needs a user carries a signed access token
 * ({@code Authorization: Bearer ...}), validated by Spring Security's OAuth2 resource server.
 * Every path needs one unless it is listed here as public, so a forgotten rule closes an endpoint instead of
 * opening it. The public operations must match the ones with {@code security: []} in the contract.
 * The JWT keys are imported with the chain, so every test slice that imports it can validate tokens.
 */
@Configuration
@Import(JwtKeyConfig.class)
public class SecurityConfig {

	/** Exact paths, not {@code /api/auth/**}: a new auth endpoint is not public by itself. */
	private static final String[] PUBLIC_AUTH_OPERATIONS = { "/api/auth/register", "/api/auth/verify-email",
			"/api/auth/resend-verification", "/api/auth/forgot-password", "/api/auth/reset-password",
			"/api/auth/login", "/api/auth/refresh", "/api/auth/logout" };

	private static final String[] PUBLIC_PAGES = { "/api/health", "/api-docs/openapi.yaml", "/swagger-ui",
			"/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**" };

	/** Only our own resources, never in a frame. The inline styles and data: images are for Swagger UI. */
	private static final String CONTENT_SECURITY_POLICY = "default-src 'self'; style-src 'self' 'unsafe-inline'; "
			+ "img-src 'self' data:; object-src 'none'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'";

	// Only a web application has an HttpSecurity to build on; the other beans are needed everywhere.
	@Bean
	@ConditionalOnWebApplication
	SecurityFilterChain securityFilterChain(HttpSecurity http,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
		ProblemAuthenticationEntryPoint entryPoint = new ProblemAuthenticationEntryPoint(exceptionResolver);
		return http
			.authorizeHttpRequests(requests -> requests
				// An error that is being reported must not turn into a 401.
				.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
				.requestMatchers(HttpMethod.POST, PUBLIC_AUTH_OPERATIONS).permitAll()
				.requestMatchers(PUBLIC_PAGES).permitAll()
				.anyRequest().authenticated())
			// Added to Spring Security's defaults (nosniff, no framing, no caching, HSTS over HTTPS).
			.headers(headers -> headers
				.contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY))
				.referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER)))
			// No CORS configuration on purpose: the web app is served from the same origin, nobody else gets access.
			.oauth2ResourceServer(resourceServer -> resourceServer
				.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
				.authenticationEntryPoint(entryPoint))
			.exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(entryPoint))
			// No session cookie, so nothing for CSRF to ride on. The refresh-token cookie is the one exception:
			// it is SameSite=Strict (never sent on a cross-site request) and limited to /api/auth.
			.csrf(AbstractHttpConfigurer::disable)
			.sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.httpBasic(AbstractHttpConfigurer::disable)
			.formLogin(AbstractHttpConfigurer::disable)
			.build();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	/** Grants {@code ROLE_<role>} for every entry in the token's roles claim, so later rules can use hasRole. */
	private static JwtAuthenticationConverter jwtAuthenticationConverter() {
		JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
		roles.setAuthoritiesClaimName(AccessTokenIssuer.ROLES_CLAIM);
		roles.setAuthorityPrefix("ROLE_");
		JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
		converter.setJwtGrantedAuthoritiesConverter(roles);
		return converter;
	}

}
