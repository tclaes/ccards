package com.ccards.api.service;

import java.time.Duration;

/** What a login or refresh hands out: the access token for the body, the refresh token for the cookie. */
public record IssuedTokens(String accessToken, Duration accessTokenLifetime, String refreshToken,
		Duration refreshTokenLifetime) {

	/** A record prints every field; neither token may end up in a log line. */
	@Override
	public String toString() {
		return "IssuedTokens[accessToken=*, refreshToken=*]";
	}

}
