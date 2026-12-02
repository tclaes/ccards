package com.ccards.api.security;

import java.io.IOException;

import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.web.servlet.HandlerExceptionResolver;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Answers an unauthenticated request with a 401 problem response. Security runs in filters, before MVC, so
 * the failure is handed to MVC's exception resolver: {@code GlobalExceptionHandler} then writes the same
 * problem format as for every other error. The bearer entry point runs first for its
 * {@code WWW-Authenticate} header.
 */
class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

	private final BearerTokenAuthenticationEntryPoint bearer = new BearerTokenAuthenticationEntryPoint();

	private final HandlerExceptionResolver exceptionResolver;

	ProblemAuthenticationEntryPoint(HandlerExceptionResolver exceptionResolver) {
		this.exceptionResolver = exceptionResolver;
	}

	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response,
			AuthenticationException authException) throws IOException {
		bearer.commence(request, response, authException);
		exceptionResolver.resolveException(request, response, null, authException);
	}

}
