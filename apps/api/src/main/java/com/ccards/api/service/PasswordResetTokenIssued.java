package com.ccards.api.service;

/** Published when a password reset token was issued; the e-mail is sent once the transaction commits. */
public record PasswordResetTokenIssued(String email, String token) {

	/** A record prints every field; the token must never end up in a log line. */
	@Override
	public String toString() {
		return "PasswordResetTokenIssued[email=" + email + ", token=*]";
	}

}
