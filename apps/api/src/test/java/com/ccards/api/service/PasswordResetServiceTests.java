package com.ccards.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ccards.api.ratelimit.RateLimit;
import com.ccards.api.ratelimit.RateLimitExceededException;
import com.ccards.api.ratelimit.RateLimiter;
import com.ccards.api.repository.PasswordResetToken;
import com.ccards.api.repository.PasswordResetTokenRepository;
import com.ccards.api.repository.RefreshTokenRepository;
import com.ccards.api.repository.User;
import com.ccards.api.repository.UserRepository;
import com.ccards.api.repository.UserRole;
import com.ccards.api.repository.UserStatus;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;

/** The token table is an in-memory map, so issuing, replacing and using tokens behave like the real one. */
class PasswordResetServiceTests {

	private static final Instant ISSUED_AT = Instant.parse("2026-12-19T10:00:00Z");

	private static final String NEW_PASSWORD = "new password 42";

	private final Map<String, PasswordResetToken> stored = new HashMap<>();

	private final PasswordResetTokenRepository tokens = mock(PasswordResetTokenRepository.class);

	private final UserRepository users = mock(UserRepository.class);

	private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);

	private final RateLimiter rateLimiter = mock(RateLimiter.class);

	private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

	private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);

	private final User tom = new User("tom@example.com", "old-hash", UserStatus.ACTIVE, Set.of(UserRole.USER));

	@BeforeEach
	void tokenTableInMemory() {
		when(tokens.save(any())).thenAnswer(call -> {
			PasswordResetToken token = call.getArgument(0);
			stored.put(token.getTokenHash(), token);
			return token;
		});
		when(tokens.findByTokenHash(any())).thenAnswer(call -> Optional.ofNullable(stored.get(call.getArgument(0))));
		when(tokens.deleteByUser(any())).thenAnswer(call -> {
			User user = call.getArgument(0);
			stored.values().removeIf(token -> token.getUser() == user);
			return 0;
		});
		when(users.findByEmailIgnoreCase("tom@example.com")).thenReturn(Optional.of(tom));
	}

	private PasswordResetService serviceAt(Instant now) {
		return new PasswordResetService(tokens, users, refreshTokens, encoder, events, rateLimiter,
				Clock.fixed(now, ZoneOffset.UTC), Validation.buildDefaultValidatorFactory().getValidator());
	}

	/** Requests a reset for Tom at {@link #ISSUED_AT} and returns the mailed token. */
	private String requestForTom() {
		serviceAt(ISSUED_AT).request("tom@example.com");
		return lastMailedToken();
	}

	private String lastMailedToken() {
		ArgumentCaptor<PasswordResetTokenIssued> event = ArgumentCaptor.forClass(PasswordResetTokenIssued.class);
		verify(events, atLeastOnce()).publishEvent(event.capture());
		return event.getValue().token();
	}

	private static String[] violatedFields(ConstraintViolationException e) {
		return e.getConstraintViolations().stream().map(v -> v.getPropertyPath().toString()).toArray(String[]::new);
	}

	@Test
	void requestStoresOnlyTheHashWithAOneHourExpiryAndMailsTheToken() {
		String token = requestForTom();

		verify(events).publishEvent(new PasswordResetTokenIssued("tom@example.com", token));
		assertThat(stored).hasSize(1);
		PasswordResetToken saved = stored.values().iterator().next();
		assertThat(saved.getTokenHash()).isEqualTo(SecureTokens.hash(token)).isNotEqualTo(token);
		assertThat(saved.getExpiresAt()).isEqualTo(ISSUED_AT.plus(Duration.ofHours(1)));
		assertThat(saved.getUser()).isSameAs(tom);
	}

	@Test
	void requestNormalisesTheAddress() {
		serviceAt(ISSUED_AT).request(" TOM@Example.com ");

		assertThat(lastMailedToken()).isNotBlank();
	}

	@Test
	void requestForAnUnknownAddressDoesNothing() {
		serviceAt(ISSUED_AT).request("nobody@example.com");

		verify(events, never()).publishEvent(any(Object.class));
		assertThat(stored).isEmpty();
	}

	@Test
	void requestForAnUnverifiedAccountDoesNothing() {
		User pending = new User("ann@example.com", "h", UserStatus.PENDING_VERIFICATION, Set.of(UserRole.USER));
		when(users.findByEmailIgnoreCase("ann@example.com")).thenReturn(Optional.of(pending));

		serviceAt(ISSUED_AT).request("ann@example.com");

		verify(events, never()).publishEvent(any(Object.class));
		assertThat(stored).isEmpty();
	}

	@Test
	void requestRejectsAMalformedAddress() {
		assertThatThrownBy(() -> serviceAt(ISSUED_AT).request("not-an-email"))
			.isInstanceOfSatisfying(ConstraintViolationException.class,
					e -> assertThat(violatedFields(e)).containsExactly("email"));
	}

	@Test
	void validTokenSetsThePasswordUsesUpTheTokenAndEndsEveryLogin() {
		String token = requestForTom();

		serviceAt(ISSUED_AT.plusSeconds(60)).reset(token, NEW_PASSWORD);

		assertThat(encoder.matches(NEW_PASSWORD, tom.getPasswordHash())).isTrue();
		assertThat(tom.getPasswordVersion()).isEqualTo(1);
		assertThat(stored).isEmpty();
		verify(refreshTokens).deleteByUser(tom);
	}

	@Test
	void tokenStillWorksJustBeforeItExpires() {
		String token = requestForTom();

		serviceAt(ISSUED_AT.plus(Duration.ofMinutes(59))).reset(token, NEW_PASSWORD);

		assertThat(encoder.matches(NEW_PASSWORD, tom.getPasswordHash())).isTrue();
	}

	@Test
	void expiredTokenIsRejected() {
		String token = requestForTom();

		assertThatThrownBy(() -> serviceAt(ISSUED_AT.plus(Duration.ofHours(1)).plusSeconds(1)).reset(token, NEW_PASSWORD))
			.isInstanceOf(InvalidResetTokenException.class);
		assertThat(tom.getPasswordHash()).isEqualTo("old-hash");
		verify(refreshTokens, never()).deleteByUser(any());
	}

	@Test
	void tokenCanBeUsedOnlyOnce() {
		String token = requestForTom();
		serviceAt(ISSUED_AT).reset(token, NEW_PASSWORD);

		assertThatThrownBy(() -> serviceAt(ISSUED_AT).reset(token, "another password 7"))
			.isInstanceOf(InvalidResetTokenException.class);
		assertThat(encoder.matches(NEW_PASSWORD, tom.getPasswordHash())).isTrue();
	}

	@Test
	void aNewRequestReplacesTheEarlierToken() {
		String first = requestForTom();
		serviceAt(ISSUED_AT).request("tom@example.com");
		String second = lastMailedToken();

		assertThatThrownBy(() -> serviceAt(ISSUED_AT).reset(first, NEW_PASSWORD))
			.isInstanceOf(InvalidResetTokenException.class);
		serviceAt(ISSUED_AT).reset(second, NEW_PASSWORD);
		assertThat(encoder.matches(NEW_PASSWORD, tom.getPasswordHash())).isTrue();
	}

	@Test
	void unknownTokenIsRejected() {
		assertThatThrownBy(() -> serviceAt(ISSUED_AT).reset("never-issued", NEW_PASSWORD))
			.isInstanceOf(InvalidResetTokenException.class);
	}

	@Test
	void weakPasswordIsAValidationErrorAndLeavesTheTokenUsable() {
		String token = requestForTom();

		assertThatThrownBy(() -> serviceAt(ISSUED_AT).reset(token, "short1"))
			.isInstanceOfSatisfying(ConstraintViolationException.class,
					e -> assertThat(violatedFields(e)).containsExactly("password"));
		assertThat(tom.getPasswordHash()).isEqualTo("old-hash");
		serviceAt(ISSUED_AT).reset(token, NEW_PASSWORD);
	}

	@Test
	void missingTokenIsAValidationError() {
		assertThatThrownBy(() -> serviceAt(ISSUED_AT).reset(" ", NEW_PASSWORD))
			.isInstanceOfSatisfying(ConstraintViolationException.class,
					e -> assertThat(violatedFields(e)).containsExactly("token"));
	}

	@Test
	void overTheLimitTheAddressIsNotLookedUpAndNothingIsMailed() {
		doThrow(new RateLimitExceededException(Duration.ofMinutes(12))).when(rateLimiter)
			.consume(RateLimit.MAIL_PER_EMAIL, EmailAddresses.rateLimitKey("tom@example.com"));

		assertThatThrownBy(() -> serviceAt(ISSUED_AT).request("tom@example.com"))
			.isInstanceOf(RateLimitExceededException.class);

		verifyNoInteractions(users, events);
	}

}
