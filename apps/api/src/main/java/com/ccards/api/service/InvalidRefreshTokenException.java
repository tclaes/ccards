package com.ccards.api.service;

/** The refresh token is missing, unknown, expired, revoked or reused, or its user is no longer active. */
public class InvalidRefreshTokenException extends RuntimeException {

	public InvalidRefreshTokenException() {
		super("Invalid refresh token");
	}

}
