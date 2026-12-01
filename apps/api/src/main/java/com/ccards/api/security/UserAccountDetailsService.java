package com.ccards.api.security;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.ccards.api.repository.User;
import com.ccards.api.repository.UserRepository;
import com.ccards.api.repository.UserStatus;

/** Loads a user by e-mail address, the "username" of this application. */
@ConditionalOnProperty("spring.datasource.url") // no database in the default profile, so no users
@Service
class UserAccountDetailsService implements UserDetailsService {

	private final UserRepository repository;

	UserAccountDetailsService(UserRepository repository) {
		this.repository = repository;
	}

	@Override
	public UserDetails loadUserByUsername(String email) {
		User user = repository.findByEmailIgnoreCase(email)
			.orElseThrow(() -> new UsernameNotFoundException("No user with this e-mail address"));
		return toDetails(user);
	}

	private static UserDetails toDetails(User user) {
		List<SimpleGrantedAuthority> authorities = user.getRoles()
			.stream()
			.map(role -> new SimpleGrantedAuthority("ROLE_" + role))
			.toList();
		return org.springframework.security.core.userdetails.User.withUsername(user.getEmail())
			.password(user.getPasswordHash())
			.authorities(authorities)
			// Only a verified e-mail address may log in.
			.disabled(user.getStatus() != UserStatus.ACTIVE)
			.build();
	}

}
