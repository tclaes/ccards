package com.ccards.api.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import com.ccards.api.ratelimit.RateLimitProperties.Limit;

import io.github.bucket4j.TimeMeter;

class RateLimiterTests {

	private static final Limit TEN_PER_15_MINUTES = new Limit(10, Duration.ofMinutes(15));

	/** Starts above zero, like a real clock that has been running. */
	private long now = Duration.ofDays(1).toNanos();

	private final RateLimiter limiter = new RateLimiter(
			new RateLimitProperties(TEN_PER_15_MINUTES, TEN_PER_15_MINUTES, TEN_PER_15_MINUTES, TEN_PER_15_MINUTES),
			new TimeMeter() {

				@Override
				public long currentTimeNanos() {
					return now;
				}

				@Override
				public boolean isWallClockBased() {
					return false;
				}
			});

	private void login(String key) {
		limiter.consume(RateLimit.LOGIN_PER_EMAIL, key);
	}

	private void useUp(String key) {
		for (int i = 0; i < 10; i++) {
			login(key);
		}
	}

	private RateLimitExceededException rejectedLogin(String key) {
		return catchThrowableOfType(RateLimitExceededException.class, () -> login(key));
	}

	private void wait(Duration duration) {
		now += duration.toNanos();
	}

	@Test
	void theRequestAfterTheLastOneIsRejectedWithTheTimeToWait() {
		useUp("tom");

		assertThat(rejectedLogin("tom").getRetryAfter()).isEqualTo(Duration.ofSeconds(90));
	}

	@Test
	void otherKeysAndOtherLimitsAreNotAffected() {
		useUp("tom");

		assertThatNoException().isThrownBy(() -> login("ann"));
		assertThatNoException().isThrownBy(() -> limiter.consume(RateLimit.MAIL_PER_EMAIL, "tom"));
	}

	@Test
	void capacityComesBackGraduallyAndRejectedRequestsUseNone() {
		useUp("tom");
		wait(Duration.ofSeconds(89));
		assertThat(rejectedLogin("tom")).isNotNull();
		wait(Duration.ofSeconds(1));

		assertThatNoException().isThrownBy(() -> login("tom"));
		assertThat(rejectedLogin("tom")).isNotNull();
	}

	@Test
	void anIdlePeriodRestoresTheWholeLimitAndNoMore() {
		useUp("tom");
		wait(Duration.ofHours(1));

		useUp("tom");
		assertThat(rejectedLogin("tom")).isNotNull();
	}

	@ParameterizedTest
	@ValueSource(strings = { "capacity=0", "period=0s", "capacity=" })
	void theApplicationDoesNotStartWithAnUnusableLimit(String setting) {
		context().withPropertyValues("ccards.rate-limits.login-per-email." + setting)
			.run(context -> assertThat(context).hasFailed());
	}

	@Test
	void theApplicationDoesNotStartWithAMissingLimit() {
		new ApplicationContextRunner().withUserConfiguration(ClientRateLimitConfig.class)
			.run(context -> assertThat(context).hasFailed());
	}

	@Test
	void validLimitsStart() {
		context().run(context -> assertThat(context).hasSingleBean(RateLimiter.class));
	}

	private static ApplicationContextRunner context() {
		ApplicationContextRunner runner = new ApplicationContextRunner()
			.withUserConfiguration(ClientRateLimitConfig.class);
		for (String limit : new String[] { "auth-per-ip", "session-per-ip", "login-per-email", "mail-per-email" }) {
			runner = runner.withPropertyValues("ccards.rate-limits." + limit + ".capacity=1",
					"ccards.rate-limits." + limit + ".period=1m");
		}
		return runner;
	}

}
