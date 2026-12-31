package com.ccards.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.ccards.api.error.GlobalExceptionHandler;
import com.ccards.api.repository.User;
import com.ccards.api.repository.UserRole;
import com.ccards.api.repository.UserStatus;
import com.ccards.api.security.SecurityConfig;
import com.ccards.api.service.AuthenticationService;
import com.ccards.api.service.InvalidCredentialsException;
import com.ccards.api.service.InvalidRefreshTokenException;
import com.ccards.api.service.IssuedTokens;
import com.ccards.api.service.EmailAlreadyRegisteredException;
import com.ccards.api.service.EmailVerificationService;
import com.ccards.api.service.InvalidVerificationTokenException;
import com.ccards.api.service.InvalidResetTokenException;
import com.ccards.api.service.PasswordResetService;
import com.ccards.api.service.UserService;

import jakarta.servlet.http.Cookie;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.constraints.Size;

@WebMvcTest(controllers = AuthController.class,
		properties = { "spring.datasource.url=jdbc:unused", "ccards.auth.cookie-secure=true",
				"ccards.rate-limits.auth-per-ip.capacity=1000" })
@Import({ GlobalExceptionHandler.class, UserMapperImpl.class, SecurityConfig.class })
class AuthControllerTests {

	private static final UUID ID = UUID.randomUUID();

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

	private static final IssuedTokens TOKENS = new IssuedTokens(ID, "the-access-token", Duration.ofMinutes(15),
			"the-refresh-token", Duration.ofDays(7));

	private MockMvcRequestBuilder register(String body) {
		return post("/api/auth/register", body);
	}

	private MockMvcRequestBuilder post(String uri, String body) {
		return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(body);
	}

	@Test
	void registrationReturns201WithOnlyIdAndEmail() {
		User user = new User("tom@example.com", "$2a$secret-hash", UserStatus.PENDING_VERIFICATION,
				Set.of(UserRole.USER));
		ReflectionTestUtils.setField(user, "id", ID);
		given(service.register(any())).willReturn(user);

		var response = assertThat(register("""
				{"email":"tom@example.com","password":"correct horse 42"}"""));

		response.hasStatus(201).bodyJson().convertTo(Map.class)
			.satisfies(body -> assertThat(body).containsOnlyKeys("id", "email")
				.containsEntry("id", ID.toString())
				.containsEntry("email", "tom@example.com"));
	}

	@Test
	void emptyBodyListsBothFields() {
		assertThat(register("{}"))
			.hasStatus(400)
			.hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
			.bodyJson()
			.extractingPath("$.errors[*].field").asArray().contains("email", "password");
	}

	@Test
	void duplicateEmailIs409Problem() {
		given(service.register(any())).willThrow(new EmailAlreadyRegisteredException());

		assertThat(register("""
				{"email":"tom@example.com","password":"correct horse 42"}"""))
			.hasStatus(409)
			.hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
			.bodyJson()
			.extractingPath("$.status").isEqualTo(409);
	}

	@Test
	void validTokenIs204() {
		assertThat(post("/api/auth/verify-email", """
				{"token":"abc"}""")).hasStatus(204);

		verify(verification).verify("abc");
	}

	@Test
	void invalidTokenIs400ProblemWithoutDetailsOfTheReason() {
		willThrow(new InvalidVerificationTokenException()).given(verification).verify("abc");

		assertThat(post("/api/auth/verify-email", """
				{"token":"abc"}"""))
			.hasStatus(400)
			.hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
			.bodyJson()
			.extractingPath("$.detail").isEqualTo("This verification link is invalid or has expired.");
	}

	@Test
	void missingTokenNamesTheField() {
		assertThat(post("/api/auth/verify-email", "{}"))
			.hasStatus(400)
			.bodyJson()
			.extractingPath("$.errors[*].field").asArray().containsExactly("token");
	}

	@Test
	void resendIs202() {
		assertThat(post("/api/auth/resend-verification", """
				{"email":"tom@example.com"}""")).hasStatus(202);

		verify(verification).resend("tom@example.com");
	}

	@Test
	void resendWithoutEmailNamesTheField() {
		assertThat(post("/api/auth/resend-verification", "{}"))
			.hasStatus(400)
			.bodyJson()
			.extractingPath("$.errors[*].field").asArray().containsExactly("email");
	}

	@Test
	void forgotPasswordIs202() {
		assertThat(post("/api/auth/forgot-password", """
				{"email":"tom@example.com"}""")).hasStatus(202);

		verify(passwordReset).request("tom@example.com");
	}

	@Test
	void forgotPasswordWithoutEmailNamesTheField() {
		assertThat(post("/api/auth/forgot-password", "{}"))
			.hasStatus(400)
			.bodyJson()
			.extractingPath("$.errors[*].field").asArray().containsExactly("email");
	}

	private static final String RESET = """
			{"token":"abc","password":"new password 42"}""";

	@Test
	void resetPasswordIs204() {
		assertThat(post("/api/auth/reset-password", RESET)).hasStatus(204);

		verify(passwordReset).reset("abc", "new password 42");
	}

	@Test
	void invalidResetTokenIs400ProblemWithoutDetailsOfTheReason() {
		willThrow(new InvalidResetTokenException()).given(passwordReset).reset("abc", "new password 42");

		assertThat(post("/api/auth/reset-password", RESET))
			.hasStatus(400)
			.hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
			.bodyJson()
			.extractingPath("$.detail").isEqualTo("This password reset link is invalid or has expired.");
	}

	@Test
	void resetWithoutFieldsNamesBoth() {
		assertThat(post("/api/auth/reset-password", "{}"))
			.hasStatus(400)
			.bodyJson()
			.extractingPath("$.errors[*].field").asArray().contains("token", "password");
	}

	/** Stands in for the service's own validation, which reports the record component by name. */
	private record WeakPassword(@Size(min = 12) String password) {
	}

	@Test
	void rejectedPasswordNamesTheField() {
		var violations = Validation.buildDefaultValidatorFactory().getValidator().validate(new WeakPassword("short1"));
		willThrow(new ConstraintViolationException(violations)).given(passwordReset).reset("abc", "short1");

		assertThat(post("/api/auth/reset-password", """
				{"token":"abc","password":"short1"}"""))
			.hasStatus(400)
			.bodyJson()
			.extractingPath("$.errors[*].field").asArray().containsExactly("password");
	}

	private static final String LOGIN = """
			{"email":"tom@example.com","password":"correct horse 42"}""";

	private static String cookieOf(MvcTestResult result) {
		return result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
	}

	@Test
	void loginReturnsTheAccessTokenAndSetsTheRefreshCookie() {
		given(authentication.login("tom@example.com", "correct horse 42")).willReturn(TOKENS);

		MvcTestResult result = post("/api/auth/login", LOGIN).exchange();

		assertThat(result).hasStatus(200).bodyJson().convertTo(Map.class).satisfies(body -> assertThat(body)
			.containsOnlyKeys("accessToken", "tokenType", "expiresIn", "userId")
			.containsEntry("userId", ID.toString())
			.containsEntry("accessToken", "the-access-token")
			.containsEntry("tokenType", "Bearer")
			.containsEntry("expiresIn", 900));
		assertThat(cookieOf(result)).startsWith("ccards_refresh=the-refresh-token;")
			.contains("Path=/api/auth", "Max-Age=604800", "Secure", "HttpOnly", "SameSite=Strict");
	}

	@Test
	void failedLoginIs401WithoutACookie() {
		given(authentication.login(any(), any())).willThrow(new InvalidCredentialsException());

		MvcTestResult result = post("/api/auth/login", LOGIN).exchange();

		assertThat(result).hasStatus(401).hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
			.bodyJson().extractingPath("$.detail").isEqualTo("Invalid e-mail or password.");
		assertThat(cookieOf(result)).isNull();
	}

	@Test
	void loginWithoutFieldsNamesBoth() {
		assertThat(post("/api/auth/login", "{}"))
			.hasStatus(400)
			.bodyJson()
			.extractingPath("$.errors[*].field").asArray().contains("email", "password");
	}

	@Test
	void refreshExchangesTheCookie() {
		given(authentication.refresh("old-refresh-token")).willReturn(TOKENS);

		MvcTestResult result = mvc.post().uri("/api/auth/refresh")
			.cookie(new Cookie(RefreshCookie.NAME, "old-refresh-token")).exchange();

		assertThat(result).hasStatus(200);
		assertThat(cookieOf(result)).startsWith("ccards_refresh=the-refresh-token;");
	}

	@Test
	void invalidRefreshIs401AndClearsTheCookie() {
		given(authentication.refresh(any())).willThrow(new InvalidRefreshTokenException());

		MvcTestResult result = mvc.post().uri("/api/auth/refresh").exchange();

		assertThat(result).hasStatus(401).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
		assertThat(cookieOf(result)).startsWith("ccards_refresh=;").contains("Max-Age=0", "Path=/api/auth");
	}

	@Test
	void logoutIs204AndClearsTheCookie() {
		MvcTestResult result = mvc.post().uri("/api/auth/logout").cookie(new Cookie(RefreshCookie.NAME, "rt")).exchange();

		assertThat(result).hasStatus(204);
		assertThat(cookieOf(result)).contains("Max-Age=0");
		verify(authentication).logout("rt");
	}

	@Test
	void meReturnsTheTokensUser() {
		User user = new User("tom@example.com", "h", UserStatus.ACTIVE, Set.of(UserRole.USER));
		ReflectionTestUtils.setField(user, "id", ID);
		given(authentication.currentUser(ID)).willReturn(user);

		assertThat(mvc.get().uri("/api/auth/me").with(jwt().jwt(token -> token.subject(ID.toString()))))
			.hasStatus(200)
			.bodyJson().convertTo(Map.class)
			.satisfies(body -> assertThat(body).containsOnlyKeys("id", "email").containsEntry("email", "tom@example.com"));
	}

	@Test
	void meWithoutTokenIs401ProblemWithBearerChallenge() {
		MvcTestResult result = mvc.get().uri("/api/auth/me").exchange();

		assertThat(result).hasStatus(401).hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
			.bodyJson().extractingPath("$.instance").isEqualTo("/api/auth/me");
		assertThat(result.getResponse().getHeader(HttpHeaders.WWW_AUTHENTICATE)).startsWith("Bearer");
	}

	@Test
	void meWithAGarbageTokenIs401() {
		assertThat(mvc.get().uri("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
			.hasStatus(401)
			.hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
	}

}
