package com.ccards.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;

import com.ccards.api.ratelimit.RateLimit;
import com.ccards.api.ratelimit.RateLimitExceededException;
import com.ccards.api.ratelimit.RateLimiter;
import com.ccards.api.repository.RefreshToken;
import com.ccards.api.repository.RefreshTokenRepository;
import com.ccards.api.repository.User;
import com.ccards.api.repository.UserRepository;
import com.ccards.api.repository.UserRole;
import com.ccards.api.repository.UserStatus;

/** The refresh-token table is an in-memory map, so rotation and revocation behave like the real one. */
class AuthenticationServiceTests {

	private static final Instant LOGIN_AT = Instant.parse("2026-12-02T10:00:00Z");

	private static final String PASSWORD = "correct horse 42";

	private final Map<String, RefreshToken> stored = new HashMap<>();

	private final RefreshTokenRepository refreshTokens = mock(RefreshTokenRepository.class);

	private final UserRepository users = mock(UserRepository.class);

	private final AuthenticationManager authenticationManager = mock(AuthenticationManager.class);

	private final RateLimiter rateLimiter = mock(RateLimiter.class);

	private final AccessTokenIssuer accessTokens = mock(AccessTokenIssuer.class);

	private final User tom = new User("tom@example.com", "h", UserStatus.ACTIVE, Set.of(UserRole.USER));

	@BeforeEach
	void setUp() {
		ReflectionTestUtils.setField(tom, "id", UUID.randomUUID());
		when(users.findByEmailIgnoreCase("tom@example.com")).thenReturn(Optional.of(tom));
		when(users.findById(tom.getId())).thenReturn(Optional.of(tom));
		when(accessTokens.issue(any())).thenReturn("access-token");
		when(authenticationManager.authenticate(any())).thenAnswer(call -> {
			UsernamePasswordAuthenticationToken attempt = call.getArgument(0);
			if (!"tom@example.com".equals(attempt.getName()) || !PASSWORD.equals(attempt.getCredentials())) {
				throw new BadCredentialsException("bad");
			}
			return attempt;
		});
		when(refreshTokens.save(any())).thenAnswer(call -> {
			RefreshToken token = call.getArgument(0);
			stored.put(token.getTokenHash(), token);
			return token;
		});
		when(refreshTokens.findByTokenHash(any()))
			.thenAnswer(call -> Optional.ofNullable(stored.get(call.getArgument(0))));
		when(refreshTokens.deleteByFamilyId(any())).thenAnswer(call -> {
			UUID family = call.getArgument(0);
			stored.values().removeIf(token -> token.getFamilyId().equals(family));
			return 0;
		});
	}

	private AuthenticationService serviceAt(Instant now) {
		return new AuthenticationService(authenticationManager, users, refreshTokens, accessTokens, rateLimiter,
				Clock.fixed(now, ZoneOffset.UTC));
	}

	private IssuedTokens login() {
		return serviceAt(LOGIN_AT).login("tom@example.com", PASSWORD);
	}

	@Test
	void loginIssuesAnAccessTokenAndAStoredRefreshToken() {
		IssuedTokens tokens = login();

		assertThat(tokens.userId()).isEqualTo(tom.getId());
		assertThat(tokens.accessToken()).isEqualTo("access-token");
		assertThat(tokens.accessTokenLifetime()).isEqualTo(Duration.ofMinutes(15));
		assertThat(tokens.refreshTokenLifetime()).isEqualTo(Duration.ofDays(7));
		RefreshToken saved = stored.get(SecureTokens.hash(tokens.refreshToken()));
		assertThat(saved.getUser()).isSameAs(tom);
		assertThat(saved.getExpiresAt()).isEqualTo(LOGIN_AT.plus(Duration.ofDays(7)));
		assertThat(stored).doesNotContainKey(tokens.refreshToken());
	}

	@Test
	void loginNormalisesTheEmail() {
		assertThat(serviceAt(LOGIN_AT).login(" TOM@Example.com ", PASSWORD).accessToken()).isEqualTo("access-token");
	}

	@Test
	void wrongPasswordAndUnknownEmailAreInvalidCredentials() {
		assertThatThrownBy(() -> serviceAt(LOGIN_AT).login("tom@example.com", "wrong"))
			.isInstanceOf(InvalidCredentialsException.class);
		assertThatThrownBy(() -> serviceAt(LOGIN_AT).login("nobody@example.com", PASSWORD))
			.isInstanceOf(InvalidCredentialsException.class);
		assertThat(stored).isEmpty();
	}

	@Test
	void disabledAccountIsInvalidCredentialsToo() {
		doThrow(new DisabledException("pending")).when(authenticationManager).authenticate(any());

		assertThatThrownBy(() -> login()).isInstanceOf(InvalidCredentialsException.class);
	}

	@Test
	void overTheLimitThePasswordIsNotEvenChecked() {
		doThrow(new RateLimitExceededException(Duration.ofSeconds(90))).when(rateLimiter)
			.consume(RateLimit.LOGIN_PER_EMAIL, EmailAddresses.rateLimitKey("tom@example.com"));

		assertThatThrownBy(this::login).isInstanceOf(RateLimitExceededException.class);

		verifyNoInteractions(authenticationManager, users);
	}

	@Test
	void refreshRotatesTheToken() {
		IssuedTokens first = login();

		IssuedTokens second = serviceAt(LOGIN_AT.plusSeconds(60)).refresh(first.refreshToken());

		assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
		assertThat(stored.get(SecureTokens.hash(first.refreshToken())).getUsedAt()).isEqualTo(LOGIN_AT.plusSeconds(60));
		assertThat(stored.get(SecureTokens.hash(second.refreshToken())).getFamilyId())
			.isEqualTo(stored.get(SecureTokens.hash(first.refreshToken())).getFamilyId());
	}

	@Test
	void refreshTokenExpiresAfter7Days() {
		IssuedTokens tokens = login();

		assertThatThrownBy(() -> serviceAt(LOGIN_AT.plus(Duration.ofDays(7))).refresh(tokens.refreshToken()))
			.isInstanceOf(InvalidRefreshTokenException.class);
	}

	@Test
	void reusingATokenRevokesTheWholeLogin() {
		IssuedTokens first = login();
		IssuedTokens second = serviceAt(LOGIN_AT).refresh(first.refreshToken());

		assertThatThrownBy(() -> serviceAt(LOGIN_AT).refresh(first.refreshToken()))
			.isInstanceOf(InvalidRefreshTokenException.class);
		assertThatThrownBy(() -> serviceAt(LOGIN_AT).refresh(second.refreshToken()))
			.isInstanceOf(InvalidRefreshTokenException.class);
	}

	@Test
	void revokingOneLoginLeavesAnotherLoginWorking() {
		IssuedTokens laptop = login();
		IssuedTokens phone = login();
		serviceAt(LOGIN_AT).refresh(laptop.refreshToken());
		assertThatThrownBy(() -> serviceAt(LOGIN_AT).refresh(laptop.refreshToken()))
			.isInstanceOf(InvalidRefreshTokenException.class);

		assertThat(serviceAt(LOGIN_AT).refresh(phone.refreshToken()).accessToken()).isEqualTo("access-token");
	}

	@Test
	void tokenIssuedBeforeAPasswordChangeCannotRefresh() {
		IssuedTokens tokens = login();
		tom.changePassword("new-hash");

		assertThatThrownBy(() -> serviceAt(LOGIN_AT).refresh(tokens.refreshToken()))
			.isInstanceOf(InvalidRefreshTokenException.class);
		assertThat(stored).isEmpty();
	}

	@Test
	void tokenIssuedAfterAPasswordChangeRefreshes() {
		tom.changePassword("new-hash");
		IssuedTokens tokens = login();

		assertThat(serviceAt(LOGIN_AT).refresh(tokens.refreshToken()).accessToken()).isEqualTo("access-token");
	}

	@Test
	void userThatIsNoLongerActiveCannotRefresh() {
		IssuedTokens tokens = login();
		tom.setStatus(UserStatus.PENDING_VERIFICATION);

		assertThatThrownBy(() -> serviceAt(LOGIN_AT).refresh(tokens.refreshToken()))
			.isInstanceOf(InvalidRefreshTokenException.class);
		assertThat(stored).isEmpty();
	}

	@Test
	void missingOrUnknownRefreshTokenIsInvalid() {
		assertThatThrownBy(() -> serviceAt(LOGIN_AT).refresh(null)).isInstanceOf(InvalidRefreshTokenException.class);
		assertThatThrownBy(() -> serviceAt(LOGIN_AT).refresh("never-issued"))
			.isInstanceOf(InvalidRefreshTokenException.class);
	}

	@Test
	void logoutEndsTheLogin() {
		IssuedTokens tokens = login();

		serviceAt(LOGIN_AT).logout(tokens.refreshToken());

		assertThat(stored).isEmpty();
		assertThatThrownBy(() -> serviceAt(LOGIN_AT).refresh(tokens.refreshToken()))
			.isInstanceOf(InvalidRefreshTokenException.class);
	}

	@Test
	void logoutWithoutATokenDoesNothing() {
		login();

		serviceAt(LOGIN_AT).logout(null);
		serviceAt(LOGIN_AT).logout("never-issued");

		assertThat(stored).hasSize(1);
	}

	@Test
	void currentUserOfAVanishedUserDoesNotAuthenticate() {
		assertThat(serviceAt(LOGIN_AT).currentUser(tom.getId())).isSameAs(tom);
		assertThatThrownBy(() -> serviceAt(LOGIN_AT).currentUser(UUID.randomUUID()))
			.isInstanceOf(InsufficientAuthenticationException.class);
	}

}
