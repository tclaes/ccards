package com.ccards.api.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;

/**
 * Signs access tokens with the application's own RSA key (RS256) and verifies them with its public half.
 * Without configured keys a pair is generated at startup, so no private key has to live in the repository;
 * tokens then stop working when the application restarts.
 */
@Configuration
class JwtKeyConfig {

	private static final Logger log = LoggerFactory.getLogger(JwtKeyConfig.class);

	@Bean
	RsaKeys rsaKeys(@Value("${ccards.jwt.public-key:}") String publicKey,
			@Value("${ccards.jwt.private-key:}") String privateKey, ResourceLoader resources) {
		if (publicKey.isBlank() && privateKey.isBlank()) {
			log.warn("No JWT keys configured (ccards.jwt.public-key / ccards.jwt.private-key): using a generated key "
					+ "pair, so every access token becomes invalid when the application restarts");
		}
		return RsaKeys.load(publicKey, privateKey, resources);
	}

	@Bean
	JwtDecoder jwtDecoder(RsaKeys keys, @Value("${ccards.jwt.issuer}") String issuer) {
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(keys.publicKey()).build();
		// Checks the signature, the expiry (with Nimbus' default clock skew) and that we issued the token.
		decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));
		return decoder;
	}

	@Bean
	JwtEncoder jwtEncoder(RsaKeys keys) {
		RSAKey key = new RSAKey.Builder(keys.publicKey()).privateKey(keys.privateKey()).build();
		return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
	}

}
