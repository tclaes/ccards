package com.ccards.api.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SecureTokensTests {

	@Test
	void tokenIs43UrlSafeCharacters() {
		assertThat(SecureTokens.newToken()).hasSize(43).matches("[A-Za-z0-9_-]+");
	}

	@Test
	void tokensDiffer() {
		assertThat(SecureTokens.newToken()).isNotEqualTo(SecureTokens.newToken());
	}

	@Test
	void hashIs64HexCharactersAndNotTheToken() {
		String token = SecureTokens.newToken();

		String hash = SecureTokens.hash(token);

		assertThat(hash).hasSize(64).matches("[0-9a-f]+").isNotEqualTo(token);
		assertThat(SecureTokens.hash(token)).isEqualTo(hash);
	}

	@Test
	void hashMatchesTheSha256OfAKnownValue() {
		assertThat(SecureTokens.hash("abc"))
			.isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
	}

}
