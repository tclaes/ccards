package com.ccards.api.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Creates one-time secrets (verification and refresh tokens) and the hash that is stored for them. A token
 * carries 256 random bits, so a fast unsalted SHA-256 is enough: there is nothing to brute-force, and the
 * hash must be searchable, which a salted password hash like BCrypt is not.
 */
final class SecureTokens {

	private static final SecureRandom RANDOM = new SecureRandom();

	private SecureTokens() {
	}

	/** 32 random bytes as Base64url without padding: 43 characters, safe in a URL. */
	static String newToken() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	/** SHA-256 of the token as 64 lower-case hex characters. */
	static String hash(String token) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException e) {
			// Every Java platform must support SHA-256, so this cannot happen.
			throw new IllegalStateException(e);
		}
	}

}
