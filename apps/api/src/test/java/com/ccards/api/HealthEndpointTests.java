package com.ccards.api;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.http.HttpHeaders;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.client.RestTestClient;

import com.ccards.api.controller.AccessTokens;
import com.ccards.api.service.AccessTokenIssuer;

/**
 * Starts the whole application on a random port (so it does not clash with a
 * running {@code nx serve api}) and calls it over real HTTP.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
class HealthEndpointTests {

	@Autowired
	private RestTestClient client;

	@Test
	void healthReportsUpWithoutDetails() {
		client.get().uri("/api/health")
			.exchange()
			.expectStatus().isOk()
			.expectBody().json("""
				{"status":"UP"}
				""", JsonCompareMode.STRICT);
	}

	@Test
	void otherManagementEndpointsAreNotExposed(@Autowired AccessTokenIssuer issuer) {
		String token = AccessTokens.bearer(issuer, UUID.randomUUID());
		for (String path : List.of("/api", "/api/env", "/actuator/env")) {
			client.get().uri(path).exchange().expectStatus().isUnauthorized();
			client.get().uri(path).header(HttpHeaders.AUTHORIZATION, token).exchange().expectStatus().isNotFound();
		}
	}

}
