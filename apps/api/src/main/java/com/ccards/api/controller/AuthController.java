package com.ccards.api.controller;

import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestController;

import com.ccards.api.generated.api.AuthApi;
import com.ccards.api.generated.model.AccessTokenResponse;
import com.ccards.api.generated.model.ForgotPasswordRequest;
import com.ccards.api.generated.model.LoginRequest;
import com.ccards.api.generated.model.RegisterRequest;
import com.ccards.api.generated.model.ResendVerificationRequest;
import com.ccards.api.generated.model.ResetPasswordRequest;
import com.ccards.api.generated.model.UserResponse;
import com.ccards.api.generated.model.VerifyEmailRequest;
import com.ccards.api.service.AuthenticationService;
import com.ccards.api.service.EmailVerificationService;
import com.ccards.api.service.IssuedTokens;
import com.ccards.api.service.PasswordResetService;
import com.ccards.api.service.RegistrationData;
import com.ccards.api.service.UserService;

@ConditionalOnProperty("spring.datasource.url") // no database in the default profile, so no users
@RestController
public class AuthController implements AuthApi {

	private final UserService service;

	private final UserMapper mapper;

	private final EmailVerificationService verification;

	private final AuthenticationService authentication;

	private final PasswordResetService passwordReset;

	private final boolean secureCookie;

	public AuthController(UserService service, UserMapper mapper, EmailVerificationService verification,
			AuthenticationService authentication, PasswordResetService passwordReset,
			@Value("${ccards.auth.cookie-secure}") boolean secureCookie) {
		this.service = service;
		this.mapper = mapper;
		this.verification = verification;
		this.authentication = authentication;
		this.passwordReset = passwordReset;
		this.secureCookie = secureCookie;
	}

	@Override
	public ResponseEntity<UserResponse> registerUser(RegisterRequest request) {
		var user = service.register(new RegistrationData(request.getEmail(), request.getPassword()));
		return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toUserResponse(user));
	}

	@Override
	public ResponseEntity<Void> verifyEmail(VerifyEmailRequest request) {
		verification.verify(request.getToken());
		return ResponseEntity.noContent().build();
	}

	@Override
	public ResponseEntity<Void> resendVerification(ResendVerificationRequest request) {
		verification.resend(request.getEmail());
		return ResponseEntity.accepted().build();
	}

	@Override
	public ResponseEntity<Void> forgotPassword(ForgotPasswordRequest request) {
		passwordReset.request(request.getEmail());
		return ResponseEntity.accepted().build();
	}

	@Override
	public ResponseEntity<Void> resetPassword(ResetPasswordRequest request) {
		passwordReset.reset(request.getToken(), request.getPassword());
		return ResponseEntity.noContent().build();
	}

	@Override
	public ResponseEntity<AccessTokenResponse> login(LoginRequest request) {
		return withTokens(authentication.login(request.getEmail(), request.getPassword()));
	}

	@Override
	public ResponseEntity<AccessTokenResponse> refreshToken(String refreshToken) {
		return withTokens(authentication.refresh(refreshToken));
	}

	@Override
	public ResponseEntity<Void> logout(String refreshToken) {
		authentication.logout(refreshToken);
		return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, RefreshCookie.clear().toString()).build();
	}

	@Override
	public ResponseEntity<UserResponse> getCurrentUser() {
		// The security chain only lets requests with a valid access token reach this method; its subject is the user id.
		String userId = SecurityContextHolder.getContext().getAuthentication().getName();
		return ResponseEntity.ok(mapper.toUserResponse(authentication.currentUser(UUID.fromString(userId))));
	}

	/** The access token goes in the body, the refresh token only in the HttpOnly cookie. */
	private ResponseEntity<AccessTokenResponse> withTokens(IssuedTokens tokens) {
		AccessTokenResponse body = new AccessTokenResponse(tokens.accessToken(), AccessTokenResponse.TokenTypeEnum.BEARER,
				Math.toIntExact(tokens.accessTokenLifetime().toSeconds()));
		ResponseCookie cookie = RefreshCookie.issue(tokens.refreshToken(), tokens.refreshTokenLifetime(), secureCookie);
		return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.toString()).body(body);
	}

}
