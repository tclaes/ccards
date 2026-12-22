package com.ccards.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

/**
 * Login, refresh, logout and the token check over HTTP against the real migrations on a throwaway
 * PostgreSQL. Skipped without Docker. Every test registers its own user.
 */
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
		properties = "ccards.rate-limits.auth-per-ip.capacity=1000") // every test calls from the same address
@AutoConfigureRestTestClient
class LoginApiTests {

	private static final String PASSWORD = "correct horse 42";

	@Container
	@ServiceConnection
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private JwtEncoder jwtEncoder;

	/** Registration sends a verification mail; no SMTP server here. */
	@MockitoBean
	private JavaMailSender mailSender;

	@BeforeEach
	void mailSenderBuildsRealMessages() {
		given(mailSender.createMimeMessage()).willAnswer(call -> new MimeMessage((Session) null));
	}

	/** A registered user; active unless told otherwise. Verification itself is covered by AuthApiTests. */
	private String newUser(boolean active) {
		String email = "user-" + UUID.randomUUID() + "@example.com";
		client.post().uri("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("email", email, "password", PASSWORD)).exchange().expectStatus().isCreated();
		if (active) {
			jdbc.update("update users set status = 'ACTIVE' where email = ?", email);
		}
		return email;
	}

	private EntityExchangeResult<Map> login(String email, String password) {
		return client.post().uri("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("email", email, "password", password)).exchange().expectBody(Map.class).returnResult();
	}

	private EntityExchangeResult<Map> refresh(String refreshToken) {
		return client.post().uri("/api/auth/refresh").cookie(RefreshCookie.NAME, refreshToken).exchange()
			.expectBody(Map.class).returnResult();
	}

	private static String setCookie(EntityExchangeResult<?> result) {
		return result.getResponseHeaders().getFirst(HttpHeaders.SET_COOKIE);
	}

	/** The refresh token from a {@code Set-Cookie: ccards_refresh=<token>; ...} header. */
	private static String refreshTokenOf(EntityExchangeResult<?> result) {
		String cookie = setCookie(result);
		return cookie.substring((RefreshCookie.NAME + "=").length(), cookie.indexOf(';'));
	}

	private static String accessTokenOf(EntityExchangeResult<Map> result) {
		return (String) result.getResponseBody().get("accessToken");
	}

	private EntityExchangeResult<Map> me(String accessToken) {
		return client.get().uri("/api/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken).exchange()
			.expectBody(Map.class).returnResult();
	}

	@Test
	void loggedInUserReadsTheirOwnAccount() {
		String email = newUser(true);
		EntityExchangeResult<Map> login = login(" " + email.toUpperCase() + " ", PASSWORD);

		assertThat(login.getStatus().value()).isEqualTo(200);
		assertThat(login.getResponseBody()).containsEntry("tokenType", "Bearer").containsEntry("expiresIn", 900);
		assertThat(setCookie(login)).contains("HttpOnly", "SameSite=Strict", "Path=/api/auth");
		assertThat(login.getResponseBody().toString()).doesNotContain(refreshTokenOf(login));

		EntityExchangeResult<Map> me = me(accessTokenOf(login));
		assertThat(me.getStatus().value()).isEqualTo(200);
		assertThat(me.getResponseBody()).containsOnlyKeys("id", "email").containsEntry("email", email);
	}

	@Test
	void onlyTheHashOfTheRefreshTokenIsStored() {
		String email = newUser(true);
		String refreshToken = refreshTokenOf(login(email, PASSWORD));

		List<String> stored = jdbc.queryForList("""
				select t.token_hash from refresh_token t join users u on u.id = t.user_id where u.email = ?""",
				String.class, email);

		assertThat(stored).hasSize(1).doesNotContain(refreshToken);
	}

	@Test
	void wrongPasswordUnknownEmailAndPendingAccountGetTheSame401() {
		String active = newUser(true);
		String pending = newUser(false);

		for (EntityExchangeResult<Map> result : List.of(login(active, "wrong password 1"),
				login("nobody-" + UUID.randomUUID() + "@example.com", PASSWORD), login(pending, PASSWORD))) {
			assertThat(result.getStatus().value()).isEqualTo(401);
			assertThat(result.getResponseBody()).containsEntry("detail", "Invalid e-mail or password.");
			assertThat(setCookie(result)).isNull();
		}
	}

	@Test
	void refreshRotatesAndAReplayEndsTheLoginButNotOthers() {
		String email = newUser(true);
		String laptop = refreshTokenOf(login(email, PASSWORD));
		String phone = refreshTokenOf(login(email, PASSWORD));

		EntityExchangeResult<Map> rotated = refresh(laptop);
		assertThat(rotated.getStatus().value()).isEqualTo(200);
		assertThat(me(accessTokenOf(rotated)).getStatus().value()).isEqualTo(200);
		String newest = refreshTokenOf(rotated);
		assertThat(newest).isNotEqualTo(laptop);

		EntityExchangeResult<Map> replay = refresh(laptop);
		assertThat(replay.getStatus().value()).isEqualTo(401);
		assertThat(setCookie(replay)).contains("Max-Age=0");
		assertThat(refresh(newest).getStatus().value()).isEqualTo(401);
		assertThat(refresh(phone).getStatus().value()).isEqualTo(200);
	}

	@Test
	void logoutEndsTheLogin() {
		String refreshToken = refreshTokenOf(login(newUser(true), PASSWORD));

		EntityExchangeResult<Void> logout = client.post().uri("/api/auth/logout")
			.cookie(RefreshCookie.NAME, refreshToken).exchange().expectBody(Void.class).returnResult();

		assertThat(logout.getStatus().value()).isEqualTo(204);
		assertThat(setCookie(logout)).contains("Max-Age=0");
		assertThat(refresh(refreshToken).getStatus().value()).isEqualTo(401);
	}

	@Test
	void logoutWithoutACookieIs204() {
		client.post().uri("/api/auth/logout").exchange().expectStatus().isNoContent();
	}

	@Test
	void meWithoutTokenIs401WithABearerChallenge() {
		client.get().uri("/api/auth/me").exchange()
			.expectStatus().isUnauthorized()
			.expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
			.expectHeader().value(HttpHeaders.WWW_AUTHENTICATE, value -> assertThat(value).startsWith("Bearer"));
	}

	@Test
	void tamperedTokenIs401() {
		String token = accessTokenOf(login(newUser(true), PASSWORD));
		String[] parts = token.split("\\.");
		String tampered = parts[0] + "." + parts[1] + "." + new StringBuilder(parts[2]).reverse();

		assertThat(me(tampered).getStatus().value()).isEqualTo(401);
	}

	@Test
	void expiredTokenIs401() {
		Instant issued = Instant.now().minusSeconds(3600);
		JwtClaimsSet claims = JwtClaimsSet.builder().issuer("ccards").subject(UUID.randomUUID().toString())
			.issuedAt(issued).expiresAt(issued.plusSeconds(900)).build();
		String expired = jwtEncoder
			.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
			.getTokenValue();

		assertThat(me(expired).getStatus().value()).isEqualTo(401);
	}

	@Test
	void noSessionCookieIsEverSet() {
		String email = newUser(true);
		EntityExchangeResult<Map> login = login(email, PASSWORD);

		EntityExchangeResult<String> cards = client.get().uri("/api/cards")
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessTokenOf(login)).exchange().expectBody(String.class)
			.returnResult();
		EntityExchangeResult<Map> me = me(accessTokenOf(login));

		assertThat(cards.getStatus().value()).isEqualTo(200);
		for (EntityExchangeResult<?> result : List.of(login, cards, me)) {
			assertThat(result.getResponseHeaders().getOrEmpty(HttpHeaders.SET_COOKIE))
				.noneMatch(cookie -> cookie.startsWith("JSESSIONID"));
		}
	}

}
