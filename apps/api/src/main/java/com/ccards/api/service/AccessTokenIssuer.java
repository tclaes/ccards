package com.ccards.api.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import com.ccards.api.repository.User;

/** Signs short-lived access tokens: a JWT whose subject is the user id and which carries the roles. */
@Component
public class AccessTokenIssuer {

	static final Duration LIFETIME = Duration.ofMinutes(15);

	/** The claim that holds the user's roles, read back by the security chain to grant {@code ROLE_*}. */
	public static final String ROLES_CLAIM = "roles";

	private final JwtEncoder encoder;

	private final Clock clock;

	private final String issuer;

	AccessTokenIssuer(JwtEncoder encoder, Clock clock, @Value("${ccards.jwt.issuer}") String issuer) {
		this.encoder = encoder;
		this.clock = clock;
		this.issuer = issuer;
	}

	public String issue(User user) {
		Instant now = clock.instant();
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(issuer)
			.subject(user.getId().toString())
			.issuedAt(now)
			.expiresAt(now.plus(LIFETIME))
			.claim(ROLES_CLAIM, user.getRoles().stream().map(Enum::name).sorted().toList())
			.build();
		JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
		return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
	}

}
