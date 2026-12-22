package com.ccards.api.error;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.HttpHeaders;
import java.util.UUID;
import com.ccards.api.controller.AccessTokens;
import com.ccards.api.service.AccessTokenIssuer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/** Unmapped paths under the Actuator base path ({@code /api}) also answer with problem+json. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class ActuatorPathErrorTests {

	@Autowired
	private RestTestClient client;

	/** Every path needs a token unless it is public; these tests are about what comes after that check. */
	@BeforeEach
	void logIn(@Autowired AccessTokenIssuer issuer) {
		client = client.mutate()
			.defaultHeader(HttpHeaders.AUTHORIZATION, AccessTokens.bearer(issuer, UUID.randomUUID()))
			.build();
	}

	@Test
	void unmappedApiPathWithoutATokenIsProblem401(@Autowired RestTestClient anonymous) {
		anonymous.get().uri("/api/unknown").exchange()
			.expectStatus().isUnauthorized()
			.expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
			.expectBody().jsonPath("$.status").isEqualTo(401);
	}

	@Test
	void unmappedApiPathIsProblem404() {
		client.get().uri("/api/unknown").exchange()
			.expectStatus().isNotFound()
			.expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
			.expectBody().jsonPath("$.status").isEqualTo(404);
	}

}
