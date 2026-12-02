package com.ccards.api.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class VerificationTokensTests {

	@Test
	void tokenIs43UrlSafeCharacters() {
		assertThat(VerificationTokens.newToken()).hasSize(43).matches("[A-Za-z0-9_-]+");
	}

	@Test
	void tokensDiffer() {
		assertThat(VerificationTokens.newToken()).isNotEqualTo(VerificationTokens.newToken());
	}

	@Test
	void hashIs64HexCharactersAndNotTheToken() {
		String token = VerificationTokens.newToken();

		String hash = VerificationTokens.hash(token);

		assertThat(hash).hasSize(64).matches("[0-9a-f]+").isNotEqualTo(token);
		assertThat(VerificationTokens.hash(token)).isEqualTo(hash);
	}

	@Test
	void hashMatchesTheSha256OfAKnownValue() {
		assertThat(VerificationTokens.hash("abc"))
			.isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
	}

}
