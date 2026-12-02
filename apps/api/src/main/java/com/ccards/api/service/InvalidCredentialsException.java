package com.ccards.api.service;

/** The login failed: unknown e-mail, wrong password or an account that is not active. Callers are not told which. */
public class InvalidCredentialsException extends RuntimeException {

	public InvalidCredentialsException() {
		super("Invalid credentials");
	}

}
