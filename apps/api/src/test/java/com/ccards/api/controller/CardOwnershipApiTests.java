package com.ccards.api.controller;

import static org.assertj.core.api.Assertions.assertThat;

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
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Two users against the real migrations: each sees and changes only their own cards, and another user's card
 * answers 404 like an unknown id. Skipped (not failed) when Docker is unavailable.
 */
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class CardOwnershipApiTests {

	private static final MediaType MERGE_PATCH = MediaType.valueOf("application/merge-patch+json");

	@Container
	@ServiceConnection
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

	@Autowired
	private RestTestClient anonymous;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private JwtEncoder jwtEncoder;

	private RestTestClient alice;

	private RestTestClient bob;

	@BeforeEach
	void logInTwoUsers() {
		alice = as(UUID.randomUUID());
		bob = as(UUID.randomUUID());
	}

	private RestTestClient as(UUID userId) {
		return anonymous.mutate().defaultHeader(HttpHeaders.AUTHORIZATION, AccessTokens.bearer(jwtEncoder, userId)).build();
	}

	private static String create(RestTestClient user, String name) {
		Map<?, ?> body = user.post()
			.uri("/api/cards")
			.contentType(MediaType.APPLICATION_JSON)
			.body("""
					{"name":"%s","store":"Delhaize","cardNumber":"4006381333931","barcodeType":"EAN_13"}"""
				.formatted(name))
			.exchange()
			.expectStatus()
			.isCreated()
			.expectBody(Map.class)
			.returnResult()
			.getResponseBody();
		return (String) body.get("id");
	}

	private static List<String> names(RestTestClient user) {
		Map<?, ?> page = user.get().uri("/api/cards").exchange().expectStatus().isOk().expectBody(Map.class)
			.returnResult().getResponseBody();
		assertThat(page.get("totalElements")).isEqualTo(((List<?>) page.get("content")).size());
		return ((List<?>) page.get("content")).stream().map(card -> (String) ((Map<?, ?>) card).get("name")).toList();
	}

	@Test
	void eachUserListsOnlyTheirOwnCards() {
		create(alice, "Alice 1");
		create(alice, "Alice 2");
		create(bob, "Bob 1");

		assertThat(names(alice)).containsExactly("Alice 1", "Alice 2");
		assertThat(names(bob)).containsExactly("Bob 1");
	}

	@Test
	void anotherUsersCardIsNotFoundForEveryOperationAndStaysUnchanged() {
		String id = create(alice, "Alice's card");
		Map<?, ?> before = alice.get().uri("/api/cards/{id}", id).exchange().expectBody(Map.class).returnResult()
			.getResponseBody();

		bob.get().uri("/api/cards/{id}", id).exchange().expectStatus().isNotFound();
		bob.get().uri("/api/cards/{id}/barcode", id).exchange().expectStatus().isNotFound();
		bob.patch().uri("/api/cards/{id}", id).contentType(MERGE_PATCH).body("{\"version\":0,\"name\":\"Bob's now\"}")
			.exchange().expectStatus().isNotFound();
		bob.post().uri("/api/cards/{id}/usage", id).exchange().expectStatus().isNotFound();
		bob.put().uri("/api/cards/{id}/favorite", id).exchange().expectStatus().isNotFound();
		bob.delete().uri("/api/cards/{id}/favorite", id).exchange().expectStatus().isNotFound();
		bob.delete().uri("/api/cards/{id}", id).exchange().expectStatus().isNotFound();

		Map<?, ?> after = alice.get().uri("/api/cards/{id}", id).exchange().expectStatus().isOk().expectBody(Map.class)
			.returnResult().getResponseBody();
		assertThat(after).isEqualTo(before);
		assertThat(jdbc.queryForObject("select usage_count from loyalty_card where id = ?", Long.class,
				UUID.fromString(id)))
			.isZero();
	}

	@Test
	void anotherUsersCardLooksLikeAnUnknownId() {
		String id = create(alice, "Alice's card");

		Map<?, ?> foreign = bob.get().uri("/api/cards/{id}", id).exchange().expectStatus().isNotFound()
			.expectBody(Map.class).returnResult().getResponseBody();
		Map<?, ?> unknown = bob.get().uri("/api/cards/{id}", UUID.randomUUID()).exchange().expectStatus().isNotFound()
			.expectBody(Map.class).returnResult().getResponseBody();

		assertThat(foreign.keySet()).isEqualTo(unknown.keySet());
		assertThat(foreign.get("title")).isEqualTo(unknown.get("title"));
	}

	@Test
	void anOwnerInTheBodyIsIgnored() {
		UUID bobsId = UUID.randomUUID();
		RestTestClient carol = as(UUID.randomUUID());
		String id = carol.post()
			.uri("/api/cards")
			.contentType(MediaType.APPLICATION_JSON)
			.body("""
					{"name":"Mine","store":"Delhaize","cardNumber":"4006381333931","barcodeType":"EAN_13",
					 "ownerId":"%s"}""".formatted(bobsId))
			.exchange()
			.expectStatus()
			.isCreated()
			.expectBody(Map.class)
			.returnResult()
			.getResponseBody()
			.get("id")
			.toString();

		carol.get().uri("/api/cards/{id}", id).exchange().expectStatus().isOk();
		as(bobsId).get().uri("/api/cards/{id}", id).exchange().expectStatus().isNotFound();
	}

	@Test
	void withoutATokenEveryCardEndpointIs401() {
		String id = create(alice, "Alice's card");

		anonymous.get().uri("/api/cards").exchange().expectStatus().isUnauthorized()
			.expectHeader().value(HttpHeaders.WWW_AUTHENTICATE, value -> assertThat(value).startsWith("Bearer"));
		anonymous.post().uri("/api/cards").contentType(MediaType.APPLICATION_JSON).body("{}").exchange()
			.expectStatus().isUnauthorized();
		anonymous.get().uri("/api/cards/{id}", id).exchange().expectStatus().isUnauthorized();
		anonymous.get().uri("/api/cards/{id}/barcode", id).exchange().expectStatus().isUnauthorized();
		anonymous.delete().uri("/api/cards/{id}", id).exchange().expectStatus().isUnauthorized();

		alice.get().uri("/api/cards/{id}", id).exchange().expectStatus().isOk();
	}

}
