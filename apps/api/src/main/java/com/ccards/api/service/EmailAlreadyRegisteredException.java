package com.ccards.api.service;

/** Thrown when an e-mail already belongs to a user. Mapped to a 409 problem in {@code GlobalExceptionHandler}. */
public class EmailAlreadyRegisteredException extends RuntimeException {

	public EmailAlreadyRegisteredException() {
		super("E-mail address is already registered");
	}

}
