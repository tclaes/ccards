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

import com.ccards.api.ratelimit.RateLimit;
import com.ccards.api.ratelimit.RateLimitExceededException;
import com.ccards.api.ratelimit.RateLimiter;
import com.ccards.api.repository.EmailVerificationToken;
import com.ccards.api.repository.EmailVerificationTokenRepository;
import com.ccards.api.repository.User;
import com.ccards.api.repository.UserRepository;
import com.ccards.api.repository.UserRole;
import com.ccards.api.repository.UserStatus;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;

/** The token table is an in-memory map, so issuing, replacing and using tokens behave like the real one. */
class EmailVerificationServiceTests {

	private static final Instant ISSUED_AT = Instant.parse("2026-12-02T10:00:00Z");

	private final Map<String, EmailVerificationToken> stored = new HashMap<>();

	private final EmailVerificationTokenRepository tokens = mock(EmailVerificationTokenRepository.class);

	private final UserRepository users = mock(UserRepository.class);

	private final RateLimiter rateLimiter = mock(RateLimiter.class);

	private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);

	private final User tom = new User("tom@example.com", "h", UserStatus.PENDING_VERIFICATION, Set.of(UserRole.USER));

	@BeforeEach
	void tokenTableInMemory() {
		when(tokens.save(any())).thenAnswer(call -> {
			EmailVerificationToken token = call.getArgument(0);
			stored.put(token.getTokenHash(), token);
			return token;
		});
		when(tokens.findByTokenHash(any())).thenAnswer(call -> Optional.ofNullable(stored.get(call.getArgument(0))));
		when(tokens.deleteByUser(any())).thenAnswer(call -> {
			User user = call.getArgument(0);
			stored.values().removeIf(token -> token.getUser() == user);
			return 0;
		});
	}

	private EmailVerificationService serviceAt(Instant now) {
		return new EmailVerificationService(tokens, users, events, rateLimiter, Clock.fixed(now, ZoneOffset.UTC),
				Validation.buildDefaultValidatorFactory().getValidator());
	}

	/** Issues a token for Tom at {@link #ISSUED_AT} and returns it. */
	private String issueForTom() {
		serviceAt(ISSUED_AT).issueToken(tom);
		return lastMailedToken();
	}

	/** The token of the most recent event, which is what the last e-mail would carry. */
	private String lastMailedToken() {
		ArgumentCaptor<VerificationTokenIssued> event = ArgumentCaptor.forClass(VerificationTokenIssued.class);
		verify(events, atLeastOnce()).publishEvent(event.capture());
		return event.getValue().token();
	}

	@Test
	void issuingStoresOnlyTheHashWithA24HourExpiry() {
		String token = issueForTom();

		assertThat(stored).hasSize(1);
		EmailVerificationToken saved = stored.values().iterator().next();
		assertThat(saved.getTokenHash()).isEqualTo(SecureTokens.hash(token)).isNotEqualTo(token);
		assertThat(saved.getExpiresAt()).isEqualTo(ISSUED_AT.plus(Duration.ofHours(24)));
		assertThat(saved.getUser()).isSameAs(tom);
	}

	@Test
	void issuingPublishesTheAddressAndToken() {
		String token = issueForTom();

		verify(events).publishEvent(new VerificationTokenIssued("tom@example.com", token));
	}

	@Test
	void validTokenActivatesTheUserAndIsUsedUp() {
		String token = issueForTom();

		serviceAt(ISSUED_AT.plusSeconds(60)).verify(token);

		assertThat(tom.getStatus()).isEqualTo(UserStatus.ACTIVE);
		assertThat(stored).isEmpty();
	}

	@Test
	void tokenStillWorksJustBeforeItExpires() {
		String token = issueForTom();

		serviceAt(ISSUED_AT.plus(Duration.ofHours(23).plusMinutes(59))).verify(token);

		assertThat(tom.getStatus()).isEqualTo(UserStatus.ACTIVE);
	}

	@Test
	void expiredTokenIsRejected() {
		String token = issueForTom();

		assertThatThrownBy(() -> serviceAt(ISSUED_AT.plus(Duration.ofHours(24)).plusSeconds(1)).verify(token))
			.isInstanceOf(InvalidVerificationTokenException.class);
		assertThat(tom.getStatus()).isEqualTo(UserStatus.PENDING_VERIFICATION);
	}

	@Test
	void tokenCanBeUsedOnlyOnce() {
		String token = issueForTom();
		serviceAt(ISSUED_AT).verify(token);

		assertThatThrownBy(() -> serviceAt(ISSUED_AT).verify(token))
			.isInstanceOf(InvalidVerificationTokenException.class);
	}

	@Test
	void unknownTokenIsRejected() {
		assertThatThrownBy(() -> serviceAt(ISSUED_AT).verify("never-issued"))
			.isInstanceOf(InvalidVerificationTokenException.class);
	}

	@Test
	void blankTokenIsAValidationError() {
		assertThatThrownBy(() -> serviceAt(ISSUED_AT).verify(" "))
			.isInstanceOfSatisfying(ConstraintViolationException.class, e -> assertThat(e.getConstraintViolations())
				.extracting(v -> v.getPropertyPath().toString()).containsExactly("token"));
	}

	@Test
	void resendReplacesTheTokenForAPendingUser() {
		String first = issueForTom();
		when(users.findByEmailIgnoreCase("tom@example.com")).thenReturn(Optional.of(tom));

		serviceAt(ISSUED_AT).resend(" TOM@Example.com ");

		String second = lastMailedToken();
		assertThat(second).isNotEqualTo(first);
		assertThatThrownBy(() -> serviceAt(ISSUED_AT).verify(first))
			.isInstanceOf(InvalidVerificationTokenException.class);
		serviceAt(ISSUED_AT).verify(second);
		assertThat(tom.getStatus()).isEqualTo(UserStatus.ACTIVE);
	}

	@Test
	void resendForAnUnknownAddressDoesNothing() {
		serviceAt(ISSUED_AT).resend("nobody@example.com");

		verify(events, never()).publishEvent(any(Object.class));
		assertThat(stored).isEmpty();
	}

	@Test
	void resendForAnActiveUserDoesNothing() {
		User active = new User("ann@example.com", "h", UserStatus.ACTIVE, Set.of(UserRole.USER));
		when(users.findByEmailIgnoreCase("ann@example.com")).thenReturn(Optional.of(active));

		serviceAt(ISSUED_AT).resend("ann@example.com");

		verify(events, never()).publishEvent(any(Object.class));
	}

	@Test
	void resendRejectsAMalformedAddress() {
		assertThatThrownBy(() -> serviceAt(ISSUED_AT).resend("not-an-email"))
			.isInstanceOfSatisfying(ConstraintViolationException.class, e -> assertThat(e.getConstraintViolations())
				.extracting(v -> v.getPropertyPath().toString()).containsExactly("email"));
	}

	@Test
	void overTheLimitTheAddressIsNotLookedUpAndNothingIsMailed() {
		doThrow(new RateLimitExceededException(Duration.ofMinutes(12))).when(rateLimiter)
			.consume(RateLimit.MAIL_PER_EMAIL, EmailAddresses.rateLimitKey("tom@example.com"));

		assertThatThrownBy(() -> serviceAt(ISSUED_AT).resend("tom@example.com"))
			.isInstanceOf(RateLimitExceededException.class);

		verifyNoInteractions(users, events);
	}

}
