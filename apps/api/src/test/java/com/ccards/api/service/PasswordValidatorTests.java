package com.ccards.api.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordValidatorTests {

	private final PasswordValidator validator = new PasswordValidator();

	private boolean valid(String password) {
		return validator.isValid(password, null);
	}

	@Test
	void acceptsTwelveCharacters() {
		assertThat(valid("abcdefghij12")).isTrue();
	}

	@Test
	void rejectsElevenCharacters() {
		assertThat(valid("abcdefghi12")).isFalse();
	}

	@Test
	void acceptsExactly72Bytes() {
		assertThat(valid("a1" + "x".repeat(70))).isTrue();
	}

	@Test
	void rejects73Bytes() {
		assertThat(valid("a1" + "x".repeat(71))).isFalse();
	}

	@Test
	void countsBytesNotCharacters() {
		// 2 + 35 two-byte characters = 72 bytes is fine; one more character makes 74.
		assertThat(valid("a1" + "é".repeat(35))).isTrue();
		assertThat(valid("a1" + "é".repeat(36))).isFalse();
	}

	@ParameterizedTest
	@ValueSource(strings = { "abcdefghijkl", "123456789012", "            " })
	void rejectsPasswordsWithoutBothALetterAndADigit(String password) {
		assertThat(valid(password)).isFalse();
	}

	@Test
	void leavesAMissingValueToNotNull() {
		assertThat(valid(null)).isTrue();
	}

}
