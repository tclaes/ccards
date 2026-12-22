package com.ccards.api.ratelimit;

import java.time.Duration;

import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** The size of every {@link RateLimit}. Validated at startup, so no limit can be missing by accident. */
@Validated
@ConfigurationProperties("ccards.rate-limits")
record RateLimitProperties(@NotNull @Valid Limit authPerIp, @NotNull @Valid Limit sessionPerIp,
		@NotNull @Valid Limit loginPerEmail, @NotNull @Valid Limit mailPerEmail) {

	/** At most {@code capacity} at once; used capacity comes back evenly over {@code period}. */
	record Limit(@Positive long capacity, @NotNull @DurationMin(seconds = 1) Duration period) {
	}

}
