package com.ccards.api.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** The limits per e-mail address over HTTP, with real accounts. Skipped without Docker. */
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
		properties = { "ccards.rate-limits.auth-per-ip.capacity=1000", "ccards.rate-limits.login-per-email.capacity=3",
				"ccards.rate-limits.mail-per-email.capacity=2", "ccards.rate-limits.session-per-ip.capacity=3",
				"ccards.rate-limits.session-per-ip.period=1h" })
@AutoConfigureRestTestClient
class RateLimitApiTests {

	private static final String PASSWORD = "correct horse 42";

	@Container
	@ServiceConnection
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@MockitoBean
	private JavaMailSender mailSender;

	private MailInbox inbox;

	@BeforeEach
	void collectMails() {
		inbox = new MailInbox(mailSender);
	}

	private static String newEmail() {
		return "iris-" + UUID.randomUUID() + "@example.com";
	}

	private String newActiveUser() {
		String email = newEmail();
		assertThat(post("register", Map.of("email", email, "password", PASSWORD))).isEqualTo(201);
		jdbc.update("update users set status = 'ACTIVE' where email = ?", email);
		return email;
	}

	private int post(String operation, Map<String, String> body) {
		return client.post().uri("/api/auth/" + operation).contentType(MediaType.APPLICATION_JSON).body(body)
			.exchange().returnResult().getStatus().value();
	}

	private int login(String email, String password) {
		return post("login", Map.of("email", email, "password", password));
	}

	@Test
	void afterTooManyGuessesEvenTheRightPasswordIsRefused() {
		String email = newActiveUser();
		for (int i = 0; i < 3; i++) {
			assertThat(login(email, "wrong password " + i)).isEqualTo(401);
		}

		assertThat(login(email, PASSWORD)).isEqualTo(429);
		assertThat(login(newActiveUser(), PASSWORD)).isEqualTo(200);
	}

	@Test
	void otherSpellingsOfTheAddressShareTheLimit() {
		String email = newActiveUser();
		login(email, "wrong password 1");
		login(" " + email.toUpperCase() + " ", "wrong password 2");
		// PostgreSQL's upper() turns a dotless i and a long s into I and S, so this can find the same account.
		login(email.replace('i', '\u0131').replace('s', '\u017f'), "wrong password 3");

		assertThat(login(email, PASSWORD)).isEqualTo(429);
	}

	@Test
	void unknownAddressesAreLimitedLikeRegisteredOnes() {
		String email = newEmail();
		for (int i = 0; i < 3; i++) {
			assertThat(login(email, PASSWORD)).isEqualTo(401);
		}

		assertThat(login(email, PASSWORD)).isEqualTo(429);
	}

	@Test
	void requestedMailsShareOneLimit() throws Exception {
		String email = newActiveUser();
		assertThat(post("forgot-password", Map.of("email", email))).isEqualTo(202);
		inbox.awaitToken(email, MailInbox.RESET);
		assertThat(post("resend-verification", Map.of("email", email))).isEqualTo(202);

		assertThat(post("forgot-password", Map.of("email", email))).isEqualTo(429);
		assertThat(post("resend-verification", Map.of("email", email))).isEqualTo(429);
		inbox.assertNoMail(email, MailInbox.RESET);
	}

	@Test
	void aForgedForwardedHeaderDoesNotGiveAFreshLimit() {
		for (int i = 0; i < 3; i++) {
			assertThat(refreshFrom("203.0.113." + i)).isEqualTo(401);
		}

		assertThat(refreshFrom("203.0.113.99")).isEqualTo(429);
	}

	private int refreshFrom(String forwardedFor) {
		return client.post().uri("/api/auth/refresh").header("X-Forwarded-For", forwardedFor).exchange()
			.returnResult().getStatus().value();
	}

}
