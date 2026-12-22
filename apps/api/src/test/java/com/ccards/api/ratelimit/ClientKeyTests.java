package com.ccards.api.ratelimit;

import static com.ccards.api.ratelimit.ClientRateLimitInterceptor.clientKey;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ClientKeyTests {

	@Test
	void everyIpv4AddressIsAClient() {
		assertThat(clientKey("203.0.113.7")).isEqualTo("203.0.113.7").isNotEqualTo(clientKey("203.0.113.8"));
	}

	@Test
	void anIpv6NetworkIsOneClient() {
		assertThat(clientKey("2001:db8:1:2::1")).isEqualTo(clientKey("2001:db8:1:2:ffff:ffff:ffff:ffff"))
			.isNotEqualTo(clientKey("2001:db8:1:3::1"));
	}

	@Test
	void ipv4WrittenAsIpv6IsTheIpv4Client() {
		assertThat(clientKey("::ffff:203.0.113.7")).isEqualTo("203.0.113.7");
	}

	@Test
	void anythingElseIsItsOwnKey() {
		assertThat(clientKey("not:an:address")).isEqualTo("not:an:address");
	}

}
