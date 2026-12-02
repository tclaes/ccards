package com.ccards.api.service;

import java.util.Locale;

/** E-mail addresses are compared and stored trimmed and in lower case, so one address is one account. */
final class EmailAddresses {

	private EmailAddresses() {
	}

	static String normalise(String email) {
		return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
	}

}
