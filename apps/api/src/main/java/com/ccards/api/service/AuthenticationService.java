package com.ccards.api.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccards.api.ratelimit.RateLimit;
import com.ccards.api.ratelimit.RateLimiter;
import com.ccards.api.repository.RefreshToken;
import com.ccards.api.repository.RefreshTokenRepository;
import com.ccards.api.repository.User;
import com.ccards.api.repository.UserRepository;
import com.ccards.api.repository.UserStatus;

/**
 * Logging in, refreshing and logging out. A login starts a family of refresh tokens; each refresh uses up
 * the presented token and adds a new one to the family. A used token that is presented again means it was
 * copied, so the whole family is revoked and that login has to start over.
 */
@ConditionalOnProperty("spring.datasource.url") // no database in the default profile, so no users
@Service
public class AuthenticationService {

	static final Duration REFRESH_TOKEN_LIFETIME = Duration.ofDays(7);

	private final AuthenticationManager authenticationManager;

	private final UserRepository users;

	private final RefreshTokenRepository refreshTokens;

	private final AccessTokenIssuer accessTokens;

	private final RateLimiter rateLimiter;

	private final Clock clock;

	AuthenticationService(AuthenticationManager authenticationManager, UserRepository users,
			RefreshTokenRepository refreshTokens, AccessTokenIssuer accessTokens, RateLimiter rateLimiter,
			Clock clock) {
		this.authenticationManager = authenticationManager;
		this.users = users;
		this.refreshTokens = refreshTokens;
		this.accessTokens = accessTokens;
		this.rateLimiter = rateLimiter;
		this.clock = clock;
	}

	/** Checks the password of an active account and starts a login. Every attempt counts for the limit. */
	@Transactional
	public IssuedTokens login(String email, String password) {
		rateLimiter.consume(RateLimit.LOGIN_PER_EMAIL, EmailAddresses.rateLimitKey(email));
		String normalised = EmailAddresses.normalise(email);
		try {
			authenticationManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(normalised, password));
		}
		catch (AuthenticationException e) {
			// Bad password, unknown e-mail and inactive account look the same from outside.
			throw new InvalidCredentialsException();
		}
		User user = users.findByEmailIgnoreCase(normalised).orElseThrow(InvalidCredentialsException::new);
		return issue(user, UUID.randomUUID());
	}

	/**
	 * Exchanges a refresh token for new tokens. Revocations must survive the exception that reports them,
	 * hence no rollback for it.
	 */
	@Transactional(noRollbackFor = InvalidRefreshTokenException.class)
	public IssuedTokens refresh(String refreshToken) {
		RefreshToken stored = find(refreshToken);
		if (stored.getUsedAt() != null) {
			refreshTokens.deleteByFamilyId(stored.getFamilyId());
			throw new InvalidRefreshTokenException();
		}
		Instant now = clock.instant();
		if (!now.isBefore(stored.getExpiresAt())) {
			throw new InvalidRefreshTokenException();
		}
		User user = stored.getUser();
		// An older password version means a reset happened since; a refresh racing it may have slipped
		// a token past the reset's bulk delete, and this is where it stops.
		if (user.getStatus() != UserStatus.ACTIVE || stored.getPasswordVersion() != user.getPasswordVersion()) {
			refreshTokens.deleteByFamilyId(stored.getFamilyId());
			throw new InvalidRefreshTokenException();
		}
		stored.markUsed(now);
		return issue(user, stored.getFamilyId());
	}

	/** Ends the login the token belongs to; without a (known) token there is nothing to end. */
	@Transactional
	public void logout(String refreshToken) {
		if (refreshToken == null || refreshToken.isBlank()) {
			return;
		}
		refreshTokens.findByTokenHash(SecureTokens.hash(refreshToken))
			.ifPresent(stored -> refreshTokens.deleteByFamilyId(stored.getFamilyId()));
	}

	/** The user an access token was issued to; a token that outlived its user does not authenticate. */
	@Transactional(readOnly = true)
	public User currentUser(UUID userId) {
		return users.findById(userId)
			.orElseThrow(() -> new InsufficientAuthenticationException("The token's user no longer exists"));
	}

	private RefreshToken find(String refreshToken) {
		if (refreshToken == null || refreshToken.isBlank()) {
			throw new InvalidRefreshTokenException();
		}
		return refreshTokens.findByTokenHash(SecureTokens.hash(refreshToken))
			.orElseThrow(InvalidRefreshTokenException::new);
	}

	private IssuedTokens issue(User user, UUID familyId) {
		String refreshToken = SecureTokens.newToken();
		refreshTokens.save(new RefreshToken(user, familyId, SecureTokens.hash(refreshToken),
				clock.instant().plus(REFRESH_TOKEN_LIFETIME)));
		return new IssuedTokens(user.getId(), accessTokens.issue(user), AccessTokenIssuer.LIFETIME, refreshToken,
				REFRESH_TOKEN_LIFETIME);
	}

}
