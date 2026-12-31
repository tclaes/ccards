package com.ccards.api.service;

import java.util.Locale;

/** E-mail addresses are compared and stored trimmed and in lower case, so one address is one account. */
final class EmailAddresses {

	private EmailAddresses() {
	}

	static String normalise(String email) {
		return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
	}

	/**
	 * The key to count requests for an address by. Accounts are looked up with SQL {@code upper()}, which maps
	 * for example a dotless i to I; without the same folding every such spelling would get a limit of its own.
	 * Hashed, so a key is short whatever a client sends and no addresses are kept.
	 */
	static String rateLimitKey(String email) {
		return SecureTokens.hash(normalise(normalise(email).toUpperCase(Locale.ROOT)));
	}

}
