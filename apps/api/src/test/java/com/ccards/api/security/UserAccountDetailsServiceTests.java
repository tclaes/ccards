package com.ccards.api.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import com.ccards.api.repository.User;
import com.ccards.api.repository.UserRepository;
import com.ccards.api.repository.UserRole;
import com.ccards.api.repository.UserStatus;

class UserAccountDetailsServiceTests {

	private final UserRepository repository = mock(UserRepository.class);

	private final UserAccountDetailsService service = new UserAccountDetailsService(repository);

	private void stored(UserStatus status, Set<UserRole> roles) {
		when(repository.findByEmailIgnoreCase("tom@example.com"))
			.thenReturn(Optional.of(new User("tom@example.com", "$2a$hash", status, roles)));
	}

	@Test
	void loadsEmailHashAndRole() {
		stored(UserStatus.ACTIVE, Set.of(UserRole.USER));

		UserDetails details = service.loadUserByUsername("tom@example.com");

		assertThat(details.getUsername()).isEqualTo("tom@example.com");
		assertThat(details.getPassword()).isEqualTo("$2a$hash");
		assertThat(details.getAuthorities()).extracting(GrantedAuthority::getAuthority).containsExactly("ROLE_USER");
		assertThat(details.isEnabled()).isTrue();
	}

	@Test
	void userWaitingForVerificationIsDisabled() {
		stored(UserStatus.PENDING_VERIFICATION, Set.of(UserRole.USER));

		assertThat(service.loadUserByUsername("tom@example.com").isEnabled()).isFalse();
	}

	@Test
	void adminGetsBothRoles() {
		stored(UserStatus.ACTIVE, Set.of(UserRole.USER, UserRole.ADMIN));

		assertThat(service.loadUserByUsername("tom@example.com").getAuthorities())
			.extracting(GrantedAuthority::getAuthority)
			.containsExactlyInAnyOrder("ROLE_USER", "ROLE_ADMIN");
	}

	@Test
	void unknownEmailIsUserNotFound() {
		when(repository.findByEmailIgnoreCase("nobody@example.com")).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.loadUserByUsername("nobody@example.com"))
			.isInstanceOf(UsernameNotFoundException.class);
	}

}
