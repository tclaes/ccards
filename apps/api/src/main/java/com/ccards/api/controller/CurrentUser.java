package com.ccards.api.controller;

import java.util.UUID;

import org.springframework.security.core.context.SecurityContextHolder;

/**
 * The id of the logged-in user. {@code @AuthenticationPrincipal} needs a handler parameter, which the generated
 * API interfaces do not have, so controllers read Spring Security's context here instead. Only call it from
 * endpoints the security chain lets through with a valid access token, whose subject is the user id.
 */
final class CurrentUser {

	private CurrentUser() {
	}

	static UUID id() {
		return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());
	}

}
