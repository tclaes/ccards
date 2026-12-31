package com.ccards.api.ratelimit;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Limits the public auth endpoints per client address. New endpoints under {@code /api/auth} are limited
 * unless they are excluded here. Imports the limiter, because MVC test slices do not scan for components.
 */
@Configuration
@Import(RateLimiter.class)
@EnableConfigurationProperties(RateLimitProperties.class)
class ClientRateLimitConfig implements WebMvcConfigurer {

	private static final String[] SESSION_PATHS = { "/api/auth/refresh", "/api/auth/logout" };

	private final RateLimiter limiter;

	ClientRateLimitConfig(RateLimiter limiter) {
		this.limiter = limiter;
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(new ClientRateLimitInterceptor(limiter, RateLimit.AUTH_PER_IP))
			.addPathPatterns("/api/auth/**")
			.excludePathPatterns(SESSION_PATHS)
			.excludePathPatterns("/api/auth/me"); // needs an access token
		registry.addInterceptor(new ClientRateLimitInterceptor(limiter, RateLimit.SESSION_PER_IP))
			.addPathPatterns(SESSION_PATHS);
	}

}
