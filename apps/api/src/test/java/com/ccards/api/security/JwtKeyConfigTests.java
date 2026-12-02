package com.ccards.api.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;

class JwtKeyConfigTests {

	private final JwtKeyConfig config = new JwtKeyConfig();

	private final DefaultResourceLoader resources = new DefaultResourceLoader();

	private static String sign(JwtEncoder encoder, String issuer) {
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(issuer)
			.subject("someone")
			.issuedAt(Instant.now())
			.expiresAt(Instant.now().plusSeconds(60))
			.build();
		return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
			.getTokenValue();
	}

	private static void writePem(Path file, String type, byte[] der) throws Exception {
		String base64 = Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(der);
		Files.writeString(file, "-----BEGIN " + type + "-----\n" + base64 + "\n-----END " + type + "-----\n");
	}

	@Test
	void generatedKeysSignTokensTheDecoderAccepts() {
		RsaKeys keys = config.rsaKeys("", "", resources);

		Jwt jwt = config.jwtDecoder(keys, "ccards").decode(sign(config.jwtEncoder(keys), "ccards"));

		assertThat(jwt.getSubject()).isEqualTo("someone");
		assertThat(jwt.getHeaders()).containsEntry("alg", "RS256");
	}

	@Test
	void keysAreLoadedFromPemFiles(@TempDir Path dir) throws Exception {
		RsaKeys original = RsaKeys.generate();
		writePem(dir.resolve("jwt.pub"), "PUBLIC KEY", original.publicKey().getEncoded());
		writePem(dir.resolve("jwt.key"), "PRIVATE KEY", original.privateKey().getEncoded());

		RsaKeys loaded = config.rsaKeys("file:" + dir.resolve("jwt.pub"), "file:" + dir.resolve("jwt.key"), resources);

		assertThat(loaded.publicKey()).isEqualTo(original.publicKey());
		assertThat(loaded.privateKey()).isEqualTo(original.privateKey());
	}

	@Test
	void onlyOneConfiguredKeyIsAStartupError() {
		assertThatThrownBy(() -> config.rsaKeys("file:/tmp/jwt.pub", "", resources))
			.isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("ccards.jwt.private-key");
	}

	@Test
	void tokenFromAnotherKeyIsRejected() {
		JwtDecoder decoder = config.jwtDecoder(RsaKeys.generate(), "ccards");
		String foreign = sign(config.jwtEncoder(RsaKeys.generate()), "ccards");

		assertThatThrownBy(() -> decoder.decode(foreign)).isInstanceOf(JwtException.class);
	}

	@Test
	void tokenFromAnotherIssuerIsRejected() {
		RsaKeys keys = RsaKeys.generate();

		assertThatThrownBy(() -> config.jwtDecoder(keys, "ccards").decode(sign(config.jwtEncoder(keys), "elsewhere")))
			.isInstanceOf(JwtException.class);
	}

	@Test
	void privateKeyIsNotPrinted() {
		RsaKeys keys = RsaKeys.generate();

		assertThat(keys.toString()).endsWith("privateKey=*]");
	}

}
