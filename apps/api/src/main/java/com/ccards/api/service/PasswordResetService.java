package com.ccards.api.service;

import java.time.Clock;
import java.time.Duration;
import java.util.Set;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccards.api.ratelimit.RateLimit;
import com.ccards.api.ratelimit.RateLimiter;
import com.ccards.api.repository.PasswordResetToken;
import com.ccards.api.repository.PasswordResetTokenRepository;
import com.ccards.api.repository.RefreshTokenRepository;
import com.ccards.api.repository.User;
import com.ccards.api.repository.UserRepository;
import com.ccards.api.repository.UserStatus;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Lets a user who forgot their password set a new one through a one-time link. Like verification, a user
 * has at most one usable token, so "used", "replaced" and "unknown" are all simply "no row". A reset ends
 * every login of the user.
 */
@ConditionalOnProperty("spring.datasource.url") // no database in the default profile, so no users
@Service
public class PasswordResetService {

	static final Duration TOKEN_LIFETIME = Duration.ofHours(1);

	private final PasswordResetTokenRepository tokens;

	private final UserRepository users;

	private final RefreshTokenRepository refreshTokens;

	private final PasswordEncoder passwordEncoder;

	private final ApplicationEventPublisher events;

	private final RateLimiter rateLimiter;

	private final Clock clock;

	private final Validator validator;

	PasswordResetService(PasswordResetTokenRepository tokens, UserRepository users,
			RefreshTokenRepository refreshTokens, PasswordEncoder passwordEncoder, ApplicationEventPublisher events,
			RateLimiter rateLimiter, Clock clock, Validator validator) {
		this.tokens = tokens;
		this.users = users;
		this.refreshTokens = refreshTokens;
		this.passwordEncoder = passwordEncoder;
		this.events = events;
		this.rateLimiter = rateLimiter;
		this.clock = clock;
		this.validator = validator;
	}

	/**
	 * Mails a new link to an active account; unknown and unverified addresses get nothing, silently. The
	 * e-mail goes out after the transaction commits, off the request thread.
	 */
	@Transactional
	public void request(String email) {
		EmailInput input = new EmailInput(EmailAddresses.normalise(email));
		validate(input);
		rateLimiter.consume(RateLimit.MAIL_PER_EMAIL, EmailAddresses.rateLimitKey(email));
		users.findByEmailIgnoreCase(input.email())
			.filter(user -> user.getStatus() == UserStatus.ACTIVE)
			.ifPresent(this::issueToken);
	}

	/**
	 * Sets the new password, uses up the user's reset tokens and revokes all their refresh tokens. The input
	 * is validated first, so a rejected password leaves the token usable for another try.
	 */
	@Transactional
	public void reset(String token, String password) {
		validate(new ResetInput(token, password));
		PasswordResetToken stored = tokens.findByTokenHash(SecureTokens.hash(token))
			.orElseThrow(InvalidResetTokenException::new);
		if (!clock.instant().isBefore(stored.getExpiresAt())) {
			throw new InvalidResetTokenException();
		}
		User user = stored.getUser();
		user.changePassword(passwordEncoder.encode(password));
		tokens.deleteByUser(user);
		refreshTokens.deleteByUser(user);
	}

	private void issueToken(User user) {
		// Two requests at once would each delete nothing and save a token, leaving two usable links.
		users.lockById(user.getId());
		tokens.deleteByUser(user);
		String token = SecureTokens.newToken();
		tokens.save(new PasswordResetToken(user, SecureTokens.hash(token), clock.instant().plus(TOKEN_LIFETIME)));
		events.publishEvent(new PasswordResetTokenIssued(user.getEmail(), token));
	}

	private <T> void validate(T input) {
		Set<ConstraintViolation<T>> violations = validator.validate(input);
		if (!violations.isEmpty()) {
			throw new ConstraintViolationException(violations);
		}
	}

	private record EmailInput(@NotBlank @Email @Size(max = 254) String email) {
	}

	private record ResetInput(@NotBlank String token, @NotNull @ValidPassword String password) {

		@Override
		public String toString() {
			return "ResetInput[token=*, password=*]";
		}

	}

}
