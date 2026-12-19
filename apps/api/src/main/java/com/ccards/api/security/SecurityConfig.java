package com.ccards.api.security;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.ccards.api.service.AccessTokenIssuer;

/**
 * A stateless API: every request that needs a user carries a signed access token
 * ({@code Authorization: Bearer ...}), validated by Spring Security's OAuth2 resource server.
 * {@code /api/auth/me} and the card API need one; the other auth endpoints, Swagger UI and health stay open.
 * The JWT keys are imported with the chain, so every test slice that imports it can validate tokens.
 */
@Configuration
@Import(JwtKeyConfig.class)
public class SecurityConfig {

	// Only a web application has an HttpSecurity to build on; the other beans are needed everywhere.
	@Bean
	@ConditionalOnWebApplication
	SecurityFilterChain securityFilterChain(HttpSecurity http,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
		ProblemAuthenticationEntryPoint entryPoint = new ProblemAuthenticationEntryPoint(exceptionResolver);
		return http
			.authorizeHttpRequests(requests -> requests
				.requestMatchers("/api/auth/me", "/api/cards", "/api/cards/**").authenticated()
				.anyRequest().permitAll())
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
