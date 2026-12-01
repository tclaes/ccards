package com.ccards.api.service;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** What a person supplies to register. */
public record RegistrationData(
		@NotBlank @Email @Size(max = 254) String email,
		@NotNull @ValidPassword String password) {

	/** A record prints every field; the password must never end up in a log line. */
	@Override
	public String toString() {
		return "RegistrationData[email=" + email + ", password=*]";
	}

}
