package com.ccards.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.client.EntityExchangeResult;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.RestTestClient.ResponseSpec;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

/**
 * Password reset over HTTP against the real migrations on a throwaway PostgreSQL. Skipped without Docker.
 * The reset mail is sent on another thread, so the tests wait for it. Every test registers its own user.
 */
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class PasswordResetApiTests {

	private static final String PASSWORD = "correct horse 42";

	private static final String NEW_PASSWORD = "new password 42";

	private static final long MAIL_WAIT_MS = 5000;

	@Container
	@ServiceConnection
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@MockitoBean
	private JavaMailSender mailSender;

	@BeforeEach
	void mailSenderBuildsRealMessages() {
		given(mailSender.createMimeMessage()).willAnswer(call -> new MimeMessage((Session) null));
	}

	/** A registered user, active unless told otherwise; verification is covered by AuthApiTests. */
	private String newUser(boolean active) {
		String email = "user-" + UUID.randomUUID() + "@example.com";
		post("/api/auth/register", Map.of("email", email, "password", PASSWORD)).expectStatus().isCreated();
		if (active) {
			jdbc.update("update users set status = 'ACTIVE' where email = ?", email);
		}
		return email;
	}

	private ResponseSpec post(String uri, Map<String, String> body) {
		return client.post().uri(uri).contentType(MediaType.APPLICATION_JSON).body(body).exchange();
	}

	private ResponseSpec forgotPassword(String email) {
		return post("/api/auth/forgot-password", Map.of("email", email));
	}

	private ResponseSpec resetPassword(String token, String password) {
		return post("/api/auth/reset-password", Map.of("token", token, "password", password));
	}

	/** Asks for a reset, waits for the mail to this address and returns the token from its link. */
	private String requestResetToken(String email) throws Exception {
		clearInvocations(mailSender);
		forgotPassword(email).expectStatus().isAccepted();
		ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
		verify(mailSender, timeout(MAIL_WAIT_MS)).send(sent.capture());
		MimeMessage message = sent.getValue();
		assertThat(message.getAllRecipients()[0].toString()).isEqualTo(email.toLowerCase());
		Matcher link = Pattern.compile("reset-password\\?token=([A-Za-z0-9_-]+)")
			.matcher((String) message.getContent());
		assertThat(link.find()).isTrue();
		return link.group(1);
	}

	private EntityExchangeResult<Map> login(String email, String password) {
		return post("/api/auth/login", Map.of("email", email, "password", password)).expectBody(Map.class)
			.returnResult();
	}

	private static String refreshTokenOf(EntityExchangeResult<?> result) {
		String cookie = result.getResponseHeaders().getFirst(HttpHeaders.SET_COOKIE);
		return cookie.substring((RefreshCookie.NAME + "=").length(), cookie.indexOf(';'));
	}

	private int refresh(String refreshToken) {
		return client.post().uri("/api/auth/refresh").cookie(RefreshCookie.NAME, refreshToken).exchange()
			.returnResult().getStatus().value();
	}

	@Test
	void resetSetsTheNewPasswordAndEndsEveryLogin() throws Exception {
		String email = newUser(true);
		String laptop = refreshTokenOf(login(email, PASSWORD));
		String phone = refreshTokenOf(login(email, PASSWORD));

		String token = requestResetToken(email.toUpperCase());
		resetPassword(token, NEW_PASSWORD).expectStatus().isNoContent();

		assertThat(refresh(laptop)).isEqualTo(401);
		assertThat(refresh(phone)).isEqualTo(401);
		assertThat(login(email, PASSWORD).getStatus().value()).isEqualTo(401);
		assertThat(login(email, NEW_PASSWORD).getStatus().value()).isEqualTo(200);
		resetPassword(token, "another password 7").expectStatus().isBadRequest()
			.expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON);
	}

	/**
	 * The outcome of a refresh (or login) that raced the reset: its new token was inserted under the old
	 * password version after the reset's bulk delete ran. Writing that row directly makes the interleaving
	 * deterministic; the version check must still refuse it.
	 */
	@Test
	void aTokenThatSlippedPastTheResetIsRefused() throws Exception {
		String email = newUser(true);
		resetPassword(requestResetToken(email), NEW_PASSWORD).expectStatus().isNoContent();
		String raced = "raced-" + UUID.randomUUID();
		jdbc.update("""
				insert into refresh_token (id, user_id, family_id, token_hash, expires_at, created_at, password_version)
				select gen_random_uuid(), id, gen_random_uuid(), ?, now() + interval '1 day', now(), password_version - 1
				from users where email = ?""", sha256(raced), email);

		assertThat(refresh(raced)).isEqualTo(401);
		assertThat(refreshTokenOf(login(email, NEW_PASSWORD))).isNotBlank();
	}

	private static String sha256(String token) throws Exception {
		byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
		return HexFormat.of().formatHex(digest);
	}

	@Test
	void otherUsersStayLoggedIn() throws Exception {
		String tom = newUser(true);
		String ann = newUser(true);
		String annsLogin = refreshTokenOf(login(ann, PASSWORD));

		resetPassword(requestResetToken(tom), NEW_PASSWORD).expectStatus().isNoContent();

		assertThat(refresh(annsLogin)).isEqualTo(200);
	}

	@Test
	void onlyTheHashOfTheTokenIsStored() throws Exception {
		String email = newUser(true);
		String token = requestResetToken(email);

		String stored = jdbc.queryForObject("""
				select t.token_hash from password_reset_token t join users u on u.id = t.user_id
				where u.email = ?""", String.class, email);

		assertThat(stored).hasSize(64).isNotEqualTo(token);
	}

	@Test
	void unknownAndUnverifiedAddressesGetTheSame202AndNoMail() {
		String pending = newUser(false);
		clearInvocations(mailSender); // forget the verification mail

		forgotPassword("nobody-" + UUID.randomUUID() + "@example.com").expectStatus().isAccepted()
			.expectBody().isEmpty();
		forgotPassword(pending).expectStatus().isAccepted().expectBody().isEmpty();

		verify(mailSender, after(1000).never()).send(any(MimeMessage.class));
	}

	@Test
	void weakPasswordIs400AndKeepsTheToken() throws Exception {
		String email = newUser(true);
		String token = requestResetToken(email);

		resetPassword(token, "short1").expectStatus().isBadRequest()
			.expectBody().jsonPath("$.errors[0].field").isEqualTo("password");

		resetPassword(token, NEW_PASSWORD).expectStatus().isNoContent();
	}

	@Test
	void malformedAddressIs400() {
		forgotPassword("not-an-email").expectStatus().isBadRequest()
			.expectBody().jsonPath("$.errors[0].field").isEqualTo("email");
	}

}
