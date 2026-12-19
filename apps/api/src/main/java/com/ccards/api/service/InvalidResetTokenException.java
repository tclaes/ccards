package com.ccards.api.service;

/** The reset token is unknown, expired, already used or replaced; callers are not told which. */
public class InvalidResetTokenException extends RuntimeException {

	public InvalidResetTokenException() {
		super("Invalid password reset token");
	}

}
