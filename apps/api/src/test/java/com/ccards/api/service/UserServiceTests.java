package com.ccards.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ccards.api.repository.User;
import com.ccards.api.repository.UserRepository;
import com.ccards.api.repository.UserRole;
import com.ccards.api.repository.UserStatus;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;

class UserServiceTests {

	private static final String PASSWORD = "correct horse 42";

	private final UserRepository repository = mock(UserRepository.class);

	private final PasswordEncoder encoder = new BCryptPasswordEncoder();

	private final EmailVerificationService verification = mock(EmailVerificationService.class);

	private final UserService service = new UserService(repository, encoder,
			Validation.buildDefaultValidatorFactory().getValidator(), verification);

	private User saved() {
		when(repository.saveAndFlush(any(User.class))).thenAnswer(call -> call.getArgument(0));
		return service.register(new RegistrationData("tom@example.com", PASSWORD));
	}

	@Test
	void registersAPendingUserWithTheUserRole() {
		User user = saved();

		assertThat(user.getEmail()).isEqualTo("tom@example.com");
		assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING_VERIFICATION);
		assertThat(user.getRoles()).containsExactly(UserRole.USER);
	}

	@Test
	void issuesAVerificationTokenForTheSavedUser() {
		User user = saved();

		verify(verification).issueToken(user);
	}

	@Test
	void storesAHashThatMatchesButIsNotThePassword() {
		User user = saved();

		assertThat(user.getPasswordHash()).isNotEqualTo(PASSWORD);
		assertThat(encoder.matches(PASSWORD, user.getPasswordHash())).isTrue();
	}

	@Test
	void samePasswordGivesDifferentHashes() {
		assertThat(saved().getPasswordHash()).isNotEqualTo(saved().getPasswordHash());
	}

	@Test
	void trimsAndLowerCasesTheEmail() {
		when(repository.saveAndFlush(any(User.class))).thenAnswer(call -> call.getArgument(0));

		User user = service.register(new RegistrationData("  Tom@Example.COM ", PASSWORD));

		assertThat(user.getEmail()).isEqualTo("tom@example.com");
	}

	@Test
	void rejectsAnEmailThatIsAlreadyRegisteredInAnyLetterCase() {
		when(repository.existsByEmailIgnoreCase("tom@example.com")).thenReturn(true);

		assertThatThrownBy(() -> service.register(new RegistrationData("TOM@example.com", PASSWORD)))
			.isInstanceOf(EmailAlreadyRegisteredException.class);
		verify(repository, never()).saveAndFlush(any());
		verify(verification, never()).issueToken(any());
	}

	@Test
	void turnsALostRaceOnTheUniqueIndexIntoTheSameException() {
		when(repository.saveAndFlush(any(User.class))).thenThrow(new DataIntegrityViolationException("duplicate"));

		assertThatThrownBy(() -> service.register(new RegistrationData("tom@example.com", PASSWORD)))
			.isInstanceOf(EmailAlreadyRegisteredException.class);
		verify(verification, never()).issueToken(any());
	}

	@Test
	void reportsEveryInvalidFieldAndStoresNothing() {
		assertThatThrownBy(() -> service.register(new RegistrationData("not-an-email", "short")))
			.isInstanceOfSatisfying(ConstraintViolationException.class,
					e -> assertThat(e.getConstraintViolations()).extracting(v -> v.getPropertyPath().toString())
						.containsExactlyInAnyOrder("email", "password"));
		verify(repository, never()).saveAndFlush(any());
		verify(verification, never()).issueToken(any());
	}

	@Test
	void registrationDataDoesNotPrintThePassword() {
		assertThat(new RegistrationData("tom@example.com", PASSWORD).toString()).doesNotContain(PASSWORD);
	}

}
