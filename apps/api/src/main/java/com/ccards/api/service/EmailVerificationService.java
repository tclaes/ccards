package com.ccards.api.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccards.api.ratelimit.RateLimit;
import com.ccards.api.ratelimit.RateLimiter;
import com.ccards.api.repository.EmailVerificationToken;
import com.ccards.api.repository.EmailVerificationTokenRepository;
import com.ccards.api.repository.User;
import com.ccards.api.repository.UserRepository;
import com.ccards.api.repository.UserStatus;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Proves that a user owns their e-mail address. A user has at most one usable token: issuing a new one
 * or confirming one removes the others, so "used", "replaced" and "unknown" are all simply "no row".
 */
@ConditionalOnProperty("spring.datasource.url") // no database in the default profile, so no users
@Service
public class EmailVerificationService {

	static final Duration TOKEN_LIFETIME = Duration.ofHours(24);

	private final EmailVerificationTokenRepository tokens;

	private final UserRepository users;

	private final ApplicationEventPublisher events;

	private final RateLimiter rateLimiter;

	private final Clock clock;

	private final Validator validator;

	EmailVerificationService(EmailVerificationTokenRepository tokens, UserRepository users,
			ApplicationEventPublisher events, RateLimiter rateLimiter, Clock clock, Validator validator) {
		this.tokens = tokens;
		this.users = users;
		this.events = events;
		this.rateLimiter = rateLimiter;
		this.clock = clock;
		this.validator = validator;
	}

	/** Replaces the user's tokens with a new one; the e-mail goes out after the caller's transaction commits. */
	@Transactional
	public void issueToken(User user) {
		tokens.deleteByUser(user);
		String token = SecureTokens.newToken();
		tokens.save(new EmailVerificationToken(user, SecureTokens.hash(token),
				clock.instant().plus(TOKEN_LIFETIME)));
		events.publishEvent(new VerificationTokenIssued(user.getEmail(), token));
	}

	/** Activates the token's user and uses the token up. */
	@Transactional
	public void verify(String token) {
		validate(new TokenInput(token));
		EmailVerificationToken stored = tokens.findByTokenHash(SecureTokens.hash(token))
			.orElseThrow(InvalidVerificationTokenException::new);
		if (!clock.instant().isBefore(stored.getExpiresAt())) {
			throw new InvalidVerificationTokenException();
		}
		User user = stored.getUser();
		user.setStatus(UserStatus.ACTIVE);
		tokens.deleteByUser(user);
	}

	/** Sends a new link only to a pending account; unknown and active addresses get nothing, silently. */
	@Transactional
	public void resend(String email) {
		EmailInput input = new EmailInput(EmailAddresses.normalise(email));
		validate(input);
		rateLimiter.consume(RateLimit.MAIL_PER_EMAIL, EmailAddresses.rateLimitKey(email));
		users.findByEmailIgnoreCase(input.email())
			.filter(user -> user.getStatus() == UserStatus.PENDING_VERIFICATION)
			.ifPresent(this::issueToken);
	}

	private <T> void validate(T input) {
		Set<ConstraintViolation<T>> violations = validator.validate(input);
		if (!violations.isEmpty()) {
			throw new ConstraintViolationException(violations);
		}
	}

	private record TokenInput(@NotBlank String token) {

		@Override
		public String toString() {
			return "TokenInput[token=*]";
		}

	}

	private record EmailInput(@NotBlank @Email @Size(max = 254) String email) {
	}

}
