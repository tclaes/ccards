package com.ccards.api.service;

/** The token is unknown, expired, already used or replaced; callers are not told which. */
public class InvalidVerificationTokenException extends RuntimeException {

	public InvalidVerificationTokenException() {
		super("Invalid verification token");
	}

}
