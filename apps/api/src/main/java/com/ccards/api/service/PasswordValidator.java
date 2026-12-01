package com.ccards.api.service;

import java.nio.charset.StandardCharsets;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * The 72-byte cap is BCrypt's: it ignores anything beyond that, so a longer password would
 * silently be shortened. A missing value is left to {@code @NotNull}.
 */
public class PasswordValidator implements ConstraintValidator<ValidPassword, String> {

	private static final int MIN_LENGTH = 12;

	private static final int MAX_BYTES = 72;

	@Override
	public boolean isValid(String password, ConstraintValidatorContext context) {
		if (password == null) {
			return true;
		}
		return password.codePointCount(0, password.length()) >= MIN_LENGTH
				&& password.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES
				&& password.codePoints().anyMatch(Character::isLetter)
				&& password.codePoints().anyMatch(Character::isDigit);
	}

}
