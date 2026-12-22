package com.ccards.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.ccards.api.error.GlobalExceptionHandler;
import com.ccards.api.security.SecurityConfig;
import com.ccards.api.service.AuthenticationService;
import com.ccards.api.service.EmailVerificationService;
import com.ccards.api.service.IssuedTokens;
import com.ccards.api.service.PasswordResetService;
import com.ccards.api.service.UserService;

/** The limits per client address. Every test uses addresses of its own, because the limiter is shared. */
@WebMvcTest(controllers = AuthController.class,
		properties = { "spring.datasource.url=jdbc:unused", "ccards.rate-limits.auth-per-ip.capacity=3",
				"ccards.rate-limits.session-per-ip.capacity=5", "ccards.rate-limits.session-per-ip.period=1h" })
@Import({ GlobalExceptionHandler.class, UserMapperImpl.class, SecurityConfig.class })
class AuthRateLimitTests {

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private UserService service;

	@MockitoBean
	private EmailVerificationService verification;

	@MockitoBean
	private AuthenticationService authentication;

	@MockitoBean
	private PasswordResetService passwordReset;

	private MvcTestResult post(String operation, String address) {
		return mvc.post().uri("/api/auth/" + operation).contentType(MediaType.APPLICATION_JSON).content("{}")
			.with(request -> {
				request.setRemoteAddr(address);
				return request;
			}).exchange();
	}

	private void useUpTheLimitOf(String address) {
		for (String operation : List.of("login", "forgot-password", "register")) {
			assertThat(post(operation, address)).hasStatus(400);
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "register", "verify-email", "resend-verification", "forgot-password", "reset-password",
			"login" })
	void theseOperationsShareOneLimit(String operation) {
		String address = "10.1.0." + operation.length() + operation.charAt(0) % 10;
		useUpTheLimitOf(address);

		MvcTestResult result = post(operation, address);

		assertThat(result).hasStatus(429).hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
			.bodyJson().extractingPath("$.instance").isEqualTo("/api/auth/" + operation);
		// 3 per 15 minutes: the next one is free within 5 minutes.
		assertThat(Integer.parseInt(result.getResponse().getHeader(HttpHeaders.RETRY_AFTER))).isBetween(290, 300);
		verifyNoInteractions(service, verification, authentication, passwordReset);
	}

	@Test
	void anotherAddressIsNotAffected() {
		useUpTheLimitOf("10.2.0.1");

		assertThat(post("login", "10.2.0.1")).hasStatus(429);
		assertThat(post("login", "10.2.0.2")).hasStatus(400);
	}

	@Test
	void refreshAndLogoutHaveTheirOwnLimit() {
		given(authentication.refresh(any())).willReturn(new IssuedTokens(UUID.randomUUID(), "access",
				Duration.ofMinutes(15), "refresh", Duration.ofDays(7)));
		String address = "10.3.0.1";
		useUpTheLimitOf(address);

		for (int i = 0; i < 4; i++) {
			assertThat(post("refresh", address)).hasStatus(200);
		}
		assertThat(post("logout", address)).hasStatus(204);
		assertThat(post("refresh", address)).hasStatus(429);
	}

	@Test
	void readingTheOwnAccountIsNotLimited() {
		String address = "10.4.0.1";
		useUpTheLimitOf(address);

		assertThat(mvc.get().uri("/api/auth/me").with(request -> {
			request.setRemoteAddr(address);
			return request;
		})).hasStatus(401);
	}

}
