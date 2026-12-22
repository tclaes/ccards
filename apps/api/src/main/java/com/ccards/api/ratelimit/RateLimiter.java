package com.ccards.api.ratelimit;

import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.ccards.api.ratelimit.RateLimitProperties.Limit;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.TimeMeter;

/**
 * Counts requests per limit and key in token buckets. They live in memory: a restart forgets them, and a
 * second instance of the API would count on its own.
 */
@Component
public class RateLimiter {

	/** Per limit; keeps a flood of different keys from filling the memory. */
	private static final int MAX_BUCKETS = 100_000;

	private final Map<RateLimit, LoadingCache<String, Bucket>> buckets = new EnumMap<>(RateLimit.class);

	@Autowired
	RateLimiter(RateLimitProperties properties) {
		this(properties, TimeMeter.SYSTEM_NANOTIME);
	}

	/** For tests, which set the time. */
	RateLimiter(RateLimitProperties properties, TimeMeter time) {
		for (RateLimit limit : RateLimit.values()) {
			buckets.put(limit, bucketsFor(limit.in(properties), time));
		}
	}

	/**
	 * Counts one request.
	 * @throws RateLimitExceededException when the limit is used up; the request is then not counted
	 */
	public void consume(RateLimit limit, String key) {
		ConsumptionProbe probe = buckets.get(limit).get(key).tryConsumeAndReturnRemaining(1);
		if (!probe.isConsumed()) {
			throw new RateLimitExceededException(Duration.ofNanos(probe.getNanosToWaitForRefill()));
		}
	}

	private static LoadingCache<String, Bucket> bucketsFor(Limit limit, TimeMeter time) {
		return Caffeine.newBuilder()
			.maximumSize(MAX_BUCKETS)
			// After an idle period the bucket is full again, so a new one is the same.
			.expireAfterAccess(limit.period())
			.ticker(time::currentTimeNanos)
			.build(key -> Bucket.builder()
				.withCustomTimePrecision(time)
				.addLimit(bandwidth -> bandwidth.capacity(limit.capacity())
					.refillGreedy(limit.capacity(), limit.period()))
				.build());
	}

}
