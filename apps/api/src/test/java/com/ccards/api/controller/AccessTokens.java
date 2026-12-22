package com.ccards.api.controller;

import java.util.Set;
import java.util.UUID;

import org.springframework.test.util.ReflectionTestUtils;

import com.ccards.api.repository.User;
import com.ccards.api.repository.UserRole;
import com.ccards.api.repository.UserStatus;
import com.ccards.api.service.AccessTokenIssuer;

/** Real access tokens for tests that need a logged-in user but are not about logging in. */
public final class AccessTokens {

	private AccessTokens() {
	}

	/** An {@code Authorization} header value for an active user with this id, issued like a login would. */
	public static String bearer(AccessTokenIssuer issuer, UUID userId) {
		User user = new User(userId + "@example.com", "unused", UserStatus.ACTIVE, Set.of(UserRole.USER));
		ReflectionTestUtils.setField(user, "id", userId);
		return "Bearer " + issuer.issue(user);
	}

}
