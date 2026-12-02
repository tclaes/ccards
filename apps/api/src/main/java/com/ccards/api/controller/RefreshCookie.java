package com.ccards.api.controller;

import java.time.Duration;

import org.springframework.http.ResponseCookie;

/**
 * The refresh-token cookie. {@code HttpOnly} keeps it away from scripts, {@code SameSite=Strict} keeps
 * browsers from sending it on cross-site requests (no CSRF), and the path keeps it off every endpoint
 * except login, refresh and logout.
 */
public final class RefreshCookie {

	/** Must match the cookie parameter in {@code libs/api-contract/openapi.yaml}. */
	public static final String NAME = "ccards_refresh";

	private static final String PATH = "/api/auth";

	private RefreshCookie() {
	}

	static ResponseCookie issue(String token, Duration maxAge, boolean secure) {
		return ResponseCookie.from(NAME, token)
			.httpOnly(true)
			.secure(secure)
			.sameSite("Strict")
			.path(PATH)
			.maxAge(maxAge)
			.build();
	}

	/** Expires the cookie. Without {@code Secure}, so it can also clear one set over plain HTTP. */
	public static ResponseCookie clear() {
		return ResponseCookie.from(NAME, "").httpOnly(true).sameSite("Strict").path(PATH).maxAge(0).build();
	}

}
