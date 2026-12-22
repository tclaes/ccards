package com.ccards.api.ratelimit;

import java.util.function.Function;

import com.ccards.api.ratelimit.RateLimitProperties.Limit;

/** What is limited; the numbers are in {@code ccards.rate-limits}. */
public enum RateLimit {

	/** Public auth calls of one client address, except those of {@link #SESSION_PER_IP}. */
	AUTH_PER_IP(RateLimitProperties::authPerIp),

	/** Refreshes and logouts of one client address. Every page load refreshes, so this limit is wide. */
	SESSION_PER_IP(RateLimitProperties::sessionPerIp),

	/** Login attempts for one e-mail address, from anywhere. */
	LOGIN_PER_EMAIL(RateLimitProperties::loginPerEmail),

	/** Verification and reset mails requested for one e-mail address. */
	MAIL_PER_EMAIL(RateLimitProperties::mailPerEmail);

	private final Function<RateLimitProperties, Limit> setting;

	RateLimit(Function<RateLimitProperties, Limit> setting) {
		this.setting = setting;
	}

	Limit in(RateLimitProperties properties) {
		return setting.apply(properties);
	}

}
