package com.ccards.api.service;

import java.util.Set;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccards.api.repository.User;
import com.ccards.api.repository.UserRepository;
import com.ccards.api.repository.UserRole;
import com.ccards.api.repository.UserStatus;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;

/**
 * User registration. A write is one transaction: it all happens, or nothing does, and the verification
 * e-mail is only sent once it has committed.
 */
@ConditionalOnProperty("spring.datasource.url") // no database in the default profile, so no users
@Service
public class UserService {

	private final UserRepository repository;

	private final PasswordEncoder passwordEncoder;

	private final Validator validator;

	private final EmailVerificationService verification;

	UserService(UserRepository repository, PasswordEncoder passwordEncoder, Validator validator,
			EmailVerificationService verification) {
		this.repository = repository;
		this.passwordEncoder = passwordEncoder;
		this.validator = validator;
		this.verification = verification;
	}

	/** The e-mail is stored trimmed and in lower case (see {@link EmailAddresses}). */
	@Transactional
	public User register(RegistrationData input) {
		RegistrationData data = new RegistrationData(EmailAddresses.normalise(input.email()), input.password());
		validate(data);
		if (repository.existsByEmailIgnoreCase(data.email())) {
			throw new EmailAlreadyRegisteredException();
		}
		User user = new User(data.email(), passwordEncoder.encode(data.password()), UserStatus.PENDING_VERIFICATION,
				Set.of(UserRole.USER));
		User saved = save(user);
		verification.issueToken(saved);
		return saved;
	}

	private User save(User user) {
		try {
			return repository.saveAndFlush(user);
		}
		catch (DataIntegrityViolationException e) {
			// Another request registered the same e-mail between the check above and this insert;
			// the unique index on lower(email) is the only constraint the validated data can still break.
			throw new EmailAlreadyRegisteredException();
		}
	}

	private void validate(RegistrationData data) {
		Set<ConstraintViolation<RegistrationData>> violations = validator.validate(data);
		if (!violations.isEmpty()) {
			throw new ConstraintViolationException(violations);
		}
	}

}
