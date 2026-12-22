/**
 * Limits how often something may happen for one key, such as a client address or an e-mail address.
 * <p>
 * The limits per client address are applied here, before a request reaches its controller. Services apply the
 * limits per e-mail address through {@link com.ccards.api.ratelimit.RateLimiter}.
 */
package com.ccards.api.ratelimit;
