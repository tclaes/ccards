package com.ccards.api.ratelimit;

import java.time.Duration;

/** The limit for this key is used up. The next request is accepted after {@link #getRetryAfter()}. */
public class RateLimitExceededException extends RuntimeException {

	private final Duration retryAfter;

	public RateLimitExceededException(Duration retryAfter) {
		super("Rate limit exceeded");
		this.retryAfter = retryAfter;
	}

	public Duration getRetryAfter() {
		return retryAfter;
	}

}
