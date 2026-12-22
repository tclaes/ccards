package com.ccards.api.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import jakarta.persistence.EntityManager;

/**
 * Runs against the real migrations on a throwaway PostgreSQL. Skipped (not failed)
 * when Docker is unavailable, so {@code nx test api} stays Docker-optional.
 */
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local") // the default profile has no datasource; @ServiceConnection swaps in the container URL
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(AuditingConfig.class)
class UserRepositoryTests {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

	@Autowired
	private UserRepository repository;

	@Autowired
	private EntityManager entityManager;

	@Autowired
	private JdbcTemplate jdbc;

	private static User newUser(String email) {
		return new User(email, "{hash}", UserStatus.PENDING_VERIFICATION, Set.of(UserRole.USER));
	}

	/** Writes to the database and drops cached entities, so the next load reads real rows. */
	private void flushAndClear() {
		entityManager.flush();
		entityManager.clear();
	}

	@Test
	void savedUserLoadsBackWithAllFields() {
		UUID id = repository.save(newUser("tom@example.com")).getId();
		flushAndClear();

		User loaded = repository.findById(id).orElseThrow();

		assertThat(loaded.getId()).isEqualTo(id);
		assertThat(loaded.getEmail()).isEqualTo("tom@example.com");
		assertThat(loaded.getPasswordHash()).isEqualTo("{hash}");
		assertThat(loaded.getStatus()).isEqualTo(UserStatus.PENDING_VERIFICATION);
		assertThat(loaded.getRoles()).containsExactly(UserRole.USER);
		assertThat(loaded.getCreatedAt()).isNotNull();
		assertThat(loaded.getUpdatedAt()).isNotNull();
	}

	@Test
	void updatedAtMovesOnChangeAndCreatedAtDoesNot() {
		UUID id = repository.saveAndFlush(newUser("tom@example.com")).getId();
		flushAndClear();
		User before = repository.findById(id).orElseThrow();
		var createdAt = before.getCreatedAt();
		var updatedAt = before.getUpdatedAt();

		before.setStatus(UserStatus.ACTIVE);
		flushAndClear();

		User after = repository.findById(id).orElseThrow();
		assertThat(after.getUpdatedAt()).isAfter(updatedAt);
		assertThat(after.getCreatedAt()).isEqualTo(createdAt);
	}

	@Test
	void secondUserWithTheSameEmailIsRejected() {
		repository.saveAndFlush(newUser("tom@example.com"));

		assertThatThrownBy(() -> repository.saveAndFlush(newUser("tom@example.com")))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void databaseRejectsTheSameEmailInAnotherLetterCase() {
		repository.saveAndFlush(newUser("tom@example.com"));

		assertThatThrownBy(() -> jdbc.update(
			"""
			insert into users (id, email, password_hash, status, created_at, updated_at)
			values (?, 'Tom@Example.com', 'h', 'ACTIVE', now(), now())
			""",
			UUID.randomUUID()))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void userWithoutPasswordHashIsRejected() {
		User user = new User("tom@example.com", null, UserStatus.ACTIVE, Set.of(UserRole.USER));

		assertThatThrownBy(() -> repository.saveAndFlush(user))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void unknownStatusIsRejectedByTheDatabase() {
		assertThatThrownBy(() -> jdbc.update(
			"""
			insert into users (id, email, password_hash, status, created_at, updated_at)
			values (?, 'x@example.com', 'h', 'BANNED', now(), now())
			""",
			UUID.randomUUID()))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void everyStatusRoundTrips() {
		for (UserStatus status : UserStatus.values()) {
			UUID id = repository.save(new User(status + "@example.com", "h", status, Set.of(UserRole.USER))).getId();
			flushAndClear();

			assertThat(repository.findById(id).orElseThrow().getStatus()).isEqualTo(status);
		}
	}

	@Test
	void userKeepsSeveralRoles() {
		UUID id = repository.save(new User("tom@example.com", "h", UserStatus.ACTIVE,
				Set.of(UserRole.USER, UserRole.ADMIN))).getId();
		flushAndClear();

		assertThat(repository.findById(id).orElseThrow().getRoles())
			.containsExactlyInAnyOrder(UserRole.USER, UserRole.ADMIN);
	}

	@Test
	void unknownRoleIsRejectedByTheDatabase() {
		UUID id = repository.saveAndFlush(newUser("tom@example.com")).getId();

		assertThatThrownBy(() -> jdbc.update("insert into user_role (user_id, role) values (?, 'ROOT')", id))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void findsByEmailInAnyLetterCase() {
		repository.saveAndFlush(newUser("tom@example.com"));
		flushAndClear();

		assertThat(repository.findByEmailIgnoreCase("TOM@example.com")).isPresent();
		assertThat(repository.existsByEmailIgnoreCase("Tom@Example.COM")).isTrue();
	}

	@Test
	void unknownEmailIsNotFound() {
		assertThat(repository.findByEmailIgnoreCase("nobody@example.com")).isEmpty();
		assertThat(repository.existsByEmailIgnoreCase("nobody@example.com")).isFalse();
	}

	@Test
	void lockByIdLocksAnExistingUser() {
		UUID id = repository.saveAndFlush(newUser("tom@example.com")).getId();

		assertThat(repository.lockById(id)).isEqualTo(id);
	}

}
