package com.ccards.api.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.ccards.api.repository.User;
import com.ccards.api.repository.UserRole;
import com.ccards.api.repository.UserStatus;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;

class AccessTokenIssuerTests {

	@Test
	void tokenNamesTheUserAndRolesAndExpiresAfter15Minutes() throws Exception {
		RSAKey key = new RSAKeyGenerator(2048).generate();
		Instant now = Instant.now();
		AccessTokenIssuer issuer = new AccessTokenIssuer(new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key))),
				Clock.fixed(now, ZoneOffset.UTC), "ccards");
		User user = new User("tom@example.com", "h", UserStatus.ACTIVE, Set.of(UserRole.USER, UserRole.ADMIN));
		UUID id = UUID.randomUUID();
		ReflectionTestUtils.setField(user, "id", id);

		Jwt jwt = NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).build().decode(issuer.issue(user));

		assertThat(jwt.getHeaders()).containsEntry("alg", "RS256");
		assertThat(jwt.getSubject()).isEqualTo(id.toString());
		assertThat(jwt.getClaimAsString("iss")).isEqualTo("ccards");
		assertThat(jwt.getClaimAsStringList(AccessTokenIssuer.ROLES_CLAIM)).containsExactly("ADMIN", "USER");
		assertThat(jwt.getIssuedAt()).isEqualTo(now.truncatedTo(ChronoUnit.SECONDS));
		assertThat(jwt.getExpiresAt()).isEqualTo(jwt.getIssuedAt().plusSeconds(15 * 60));
		assertThat(jwt.getClaims()).doesNotContainKey("email");
	}

}
