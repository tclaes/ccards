package com.ccards.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.Mockito.verify;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.RestTestClient.ResponseSpec;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import jakarta.mail.internet.MimeMessage;

/**
 * Registration and e-mail verification over HTTP against the real migrations on a throwaway PostgreSQL.
 * Mail is captured by a mocked {@link JavaMailSender} instead of an SMTP server.
 * Skipped (not failed) when Docker is unavailable. Every test registers its own e-mail,
 * so the tests do not depend on each other's rows.
 */
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local") // the default profile has no datasource; @ServiceConnection swaps in the container URL
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
		properties = "ccards.rate-limits.auth-per-ip.capacity=1000") // every test calls from the same address
@AutoConfigureRestTestClient
class AuthApiTests {

	private static final String PASSWORD = "correct horse 42";

	@Container
	@ServiceConnection
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

	@Autowired
	private RestTestClient client;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private PasswordEncoder encoder;

	@Autowired
	private UserDetailsService userDetails;

	@MockitoBean
	private JavaMailSender mailSender;

	private MailInbox inbox;

	@BeforeEach
	void collectMails() {
		inbox = new MailInbox(mailSender);
	}

	/** The token from the next verification mail to this address. */
	private String mailedToken(String email) throws Exception {
		return inbox.awaitToken(email, MailInbox.VERIFY);
	}

	private ResponseSpec post(String uri, Map<String, String> body) {
		return client.post().uri(uri).contentType(MediaType.APPLICATION_JSON).body(body).exchange();
	}

	private String status(String email) {
		return jdbc.queryForObject("select status from users where email = ?", String.class, email);
	}

	private static String newEmail() {
		return "user-" + UUID.randomUUID() + "@example.com";
	}

	private ResponseSpec register(String email, String password) {
		return client.post()
			.uri("/api/auth/register")
			.contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("email", email, "password", password))
			.exchange();
	}

	private int users(String email) {
		return jdbc.queryForObject("select count(*) from users where email = lower(?)", Integer.class, email);
	}

	@Test
	void registeredUserIsStoredWithABcryptHashAndTheUserRole() {
		String email = newEmail();

		@SuppressWarnings("unchecked")
		Map<String, Object> body = register(email, PASSWORD).expectStatus().isCreated().expectBody(Map.class)
			.returnResult().getResponseBody();

		assertThat(body).containsOnlyKeys("id", "email").containsEntry("email", email);
		Map<String, Object> row = jdbc.queryForMap("select id, password_hash, status from users where email = ?", email);
		assertThat(row.get("id").toString()).isEqualTo(body.get("id"));
		assertThat((String) row.get("password_hash")).startsWith("$2").isNotEqualTo(PASSWORD);
		assertThat(encoder.matches(PASSWORD, (String) row.get("password_hash"))).isTrue();
		assertThat(row.get("status")).isEqualTo("PENDING_VERIFICATION");
		assertThat(jdbc.queryForList("select role from user_role where user_id = ?", String.class, row.get("id")))
			.containsExactly("USER");
	}

	@Test
	void emailIsStoredTrimmedAndInLowerCase() {
		String email = newEmail();

		register("  " + email.toUpperCase() + " ", PASSWORD).expectStatus().isCreated()
			.expectBody().jsonPath("$.email").isEqualTo(email);

		assertThat(users(email)).isEqualTo(1);
	}

	@Test
	void sameEmailInAnotherLetterCaseIs409AndLeavesOneUser() {
		String email = newEmail();
		register(email, PASSWORD).expectStatus().isCreated();

		register(email.toUpperCase(), PASSWORD).expectStatus().isEqualTo(409)
			.expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON);

		assertThat(users(email)).isEqualTo(1);
	}

	@Test
	void malformedEmailIs400() {
		register("not-an-email", PASSWORD).expectStatus().isBadRequest()
			.expectBody().jsonPath("$.errors[0].field").isEqualTo("email");
	}

	@Test
	void badEmailAndShortPasswordAreReportedTogether() {
		register("not-an-email", "short1").expectStatus().isBadRequest()
			.expectBody()
			.jsonPath("$.errors.length()").isEqualTo(2)
			.jsonPath("$.errors[?(@.field=='email')]").exists()
			.jsonPath("$.errors[?(@.field=='password')]").exists();
	}

	@Test
	void weakPasswordIs400AndNothingIsStored() {
		String email = newEmail();

		register(email, "onlyletterspassword").expectStatus().isBadRequest()
			.expectBody().jsonPath("$.errors[0].field").isEqualTo("password");

		assertThat(users(email)).isZero();
	}

	@Test
	void boundaryPasswordLengthsAreAccepted() {
		register(newEmail(), "abcdefghij12").expectStatus().isCreated();
		register(newEmail(), "a1" + "x".repeat(70)).expectStatus().isCreated();
	}

	@Test
	void passwordLongerThan72BytesIsRejected() {
		register(newEmail(), "a1" + "x".repeat(71)).expectStatus().isBadRequest()
			.expectBody().jsonPath("$.errors[0].field").isEqualTo("password");
	}

	@Test
	void parallelRegistrationsOfOneEmailEndAsOneCreatedAndTheRestConflict() throws Exception {
		String email = newEmail();
		int requests = 6;

		try (ExecutorService pool = Executors.newFixedThreadPool(requests)) {
			CountDownLatch start = new CountDownLatch(1);
			List<Future<Integer>> calls = new ArrayList<>();
			for (int i = 0; i < requests; i++) {
				calls.add(pool.submit(() -> {
					start.await();
					return register(email, PASSWORD).returnResult().getStatus().value();
				}));
			}
			start.countDown();
			List<Integer> statuses = new ArrayList<>();
			for (Future<Integer> call : calls) {
				statuses.add(call.get());
			}

			assertThat(statuses).filteredOn(status -> status == 201).hasSize(1);
			assertThat(statuses).filteredOn(status -> status == 409).hasSize(requests - 1);
		}
		assertThat(users(email)).isEqualTo(1);
	}

	@Test
	void mailedTokenActivatesTheAccountOnce() throws Exception {
		String email = newEmail();
		register(email, PASSWORD).expectStatus().isCreated();
		String token = mailedToken(email);
		assertThat(userDetails.loadUserByUsername(email).isEnabled()).isFalse();

		post("/api/auth/verify-email", Map.of("token", token)).expectStatus().isNoContent();

		assertThat(status(email)).isEqualTo("ACTIVE");
		assertThat(userDetails.loadUserByUsername(email).isEnabled()).isTrue();
		post("/api/auth/verify-email", Map.of("token", token)).expectStatus().isBadRequest()
			.expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON);
	}

	@Test
	void onlyTheHashOfTheTokenIsStored() throws Exception {
		String email = newEmail();
		register(email, PASSWORD).expectStatus().isCreated();
		String token = mailedToken(email);

		String stored = jdbc.queryForObject("""
				select t.token_hash from email_verification_token t join users u on u.id = t.user_id
				where u.email = ?""", String.class, email);

		assertThat(stored).hasSize(64).isNotEqualTo(token);
	}

	@Test
	void rejectedRegistrationSendsNoMail() throws Exception {
		String email = newEmail();
		register(email, PASSWORD).expectStatus().isCreated();
		mailedToken(email);
		String weak = newEmail();

		register(email, PASSWORD).expectStatus().isEqualTo(409);
		register(weak, "short1").expectStatus().isBadRequest();

		inbox.assertNoMail(email, MailInbox.VERIFY);
		inbox.assertNoMail(weak, MailInbox.VERIFY);
	}

	@Test
	void resendSendsANewLinkAndTheOldOneStopsWorking() throws Exception {
		String email = newEmail();
		register(email, PASSWORD).expectStatus().isCreated();
		String first = mailedToken(email);

		post("/api/auth/resend-verification", Map.of("email", email.toUpperCase())).expectStatus().isAccepted();
		String second = mailedToken(email);

		assertThat(second).isNotEqualTo(first);
		post("/api/auth/verify-email", Map.of("token", first)).expectStatus().isBadRequest();
		post("/api/auth/verify-email", Map.of("token", second)).expectStatus().isNoContent();
	}

	@Test
	void resendForAnUnknownAddressIs202AndSendsNothing() throws Exception {
		String email = newEmail();
		post("/api/auth/resend-verification", Map.of("email", email)).expectStatus().isAccepted();

		inbox.assertNoMail(email, MailInbox.VERIFY);
	}

	@Test
	void theAnswerDoesNotWaitForTheMailServer() throws Exception {
		String email = newEmail();
		register(email, PASSWORD).expectStatus().isCreated();
		mailedToken(email);
		CountDownLatch answered = new CountDownLatch(1);
		CompletableFuture<Boolean> sentAfterTheAnswer = new CompletableFuture<>();
		willAnswer(call -> sentAfterTheAnswer.complete(answered.await(5, TimeUnit.SECONDS))).given(mailSender)
			.send(any(MimeMessage.class));

		post("/api/auth/resend-verification", Map.of("email", email)).expectStatus().isAccepted();
		answered.countDown();

		assertThat(sentAfterTheAnswer.get(10, TimeUnit.SECONDS)).isTrue();
	}

	@Test
	void resendForAMalformedAddressIs400() {
		post("/api/auth/resend-verification", Map.of("email", "not-an-email")).expectStatus().isBadRequest()
			.expectBody().jsonPath("$.errors[0].field").isEqualTo("email");
	}

}
