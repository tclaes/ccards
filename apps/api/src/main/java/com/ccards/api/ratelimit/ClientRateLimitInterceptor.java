package com.ccards.api.ratelimit;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.HexFormat;

import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Counts every request for one limit, per client address, before it reaches the controller. */
class ClientRateLimitInterceptor implements HandlerInterceptor {

	private static final int IPV6_NETWORK_BYTES = 8;

	private final RateLimiter limiter;

	private final RateLimit limit;

	ClientRateLimitInterceptor(RateLimiter limiter, RateLimit limit) {
		this.limiter = limiter;
		this.limit = limit;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		limiter.consume(limit, clientKey(request.getRemoteAddr()));
		return true;
	}

	/** One IPv6 customer has at least a /64 network of addresses to choose from, so that counts as one client. */
	static String clientKey(String address) {
		if (!address.contains(":")) {
			return address;
		}
		try {
			// With a colon this only parses; it never looks up a host name.
			byte[] bytes = InetAddress.getByName(address).getAddress();
			if (bytes.length <= IPV6_NETWORK_BYTES) {
				return InetAddress.getByAddress(bytes).getHostAddress(); // IPv4 written as IPv6
			}
			return HexFormat.of().formatHex(Arrays.copyOf(bytes, IPV6_NETWORK_BYTES));
		}
		catch (UnknownHostException e) {
			return address; // not an address we can take apart, but still a key to count by
		}
	}

}
