package com.ccards.api.controller;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import com.ccards.api.generated.api.AuthApi;
import com.ccards.api.generated.model.RegisterRequest;
import com.ccards.api.generated.model.ResendVerificationRequest;
import com.ccards.api.generated.model.UserResponse;
import com.ccards.api.generated.model.VerifyEmailRequest;
import com.ccards.api.service.EmailVerificationService;
import com.ccards.api.service.RegistrationData;
import com.ccards.api.service.UserService;

@ConditionalOnProperty("spring.datasource.url") // no database in the default profile, so no users
@RestController
public class AuthController implements AuthApi {

	private final UserService service;

	private final UserMapper mapper;

	private final EmailVerificationService verification;

	public AuthController(UserService service, UserMapper mapper, EmailVerificationService verification) {
		this.service = service;
		this.mapper = mapper;
		this.verification = verification;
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

}
