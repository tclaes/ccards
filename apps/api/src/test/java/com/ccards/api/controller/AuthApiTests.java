package com.ccards.api.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.web.servlet.client.RestTestClient.ResponseSpec;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Registration over HTTP against the real migrations on a throwaway PostgreSQL.
 * Skipped (not failed) when Docker is unavailable. Every test registers its own e-mail,
 * so the tests do not depend on each other's rows.
 */
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local") // the default profile has no datasource; @ServiceConnection swaps in the container URL
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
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

}
