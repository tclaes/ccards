package com.ccards.api.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import jakarta.persistence.EntityManager;

/** Runs against the real migrations on a throwaway PostgreSQL; skipped without Docker. */
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(AuditingConfig.class)
class RefreshTokenRepositoryTests {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

	private static final Instant EXPIRES_AT = Instant.parse("2026-12-09T10:00:00Z");

	@Autowired
	private RefreshTokenRepository repository;

	@Autowired
	private UserRepository users;

	@Autowired
	private EntityManager entityManager;

	private User newUser(String email) {
		return users.saveAndFlush(new User(email, "h", UserStatus.ACTIVE, Set.of(UserRole.USER)));
	}

	private static String hash(char c) {
		return String.valueOf(c).repeat(64);
	}

	private void flushAndClear() {
		entityManager.flush();
		entityManager.clear();
	}

	@Test
	void savedTokenLoadsBackByItsHash() {
		User user = newUser("tom@example.com");
		UUID family = UUID.randomUUID();
		RefreshToken token = new RefreshToken(user, family, hash('a'), EXPIRES_AT);
		token.markUsed(EXPIRES_AT.minusSeconds(60));
		repository.save(token);
		flushAndClear();

		RefreshToken loaded = repository.findByTokenHash(hash('a')).orElseThrow();

		assertThat(loaded.getUser().getId()).isEqualTo(user.getId());
		assertThat(loaded.getFamilyId()).isEqualTo(family);
		assertThat(loaded.getPasswordVersion()).isZero();
		assertThat(loaded.getExpiresAt()).isEqualTo(EXPIRES_AT);
		assertThat(loaded.getUsedAt()).isEqualTo(EXPIRES_AT.minusSeconds(60));
		assertThat(loaded.getCreatedAt()).isNotNull();
		assertThat(repository.findByTokenHash(hash('b'))).isEmpty();
	}

	@Test
	void hashIsUnique() {
		User user = newUser("tom@example.com");
		repository.saveAndFlush(new RefreshToken(user, UUID.randomUUID(), hash('a'), EXPIRES_AT));

		assertThatThrownBy(() -> repository
			.saveAndFlush(new RefreshToken(user, UUID.randomUUID(), hash('a'), EXPIRES_AT)))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void deleteByFamilyLeavesOtherFamilies() {
		User user = newUser("tom@example.com");
		UUID laptop = UUID.randomUUID();
		UUID phone = UUID.randomUUID();
		repository.save(new RefreshToken(user, laptop, hash('a'), EXPIRES_AT));
		repository.save(new RefreshToken(user, laptop, hash('b'), EXPIRES_AT));
		repository.save(new RefreshToken(user, phone, hash('c'), EXPIRES_AT));

		assertThat(repository.deleteByFamilyId(laptop)).isEqualTo(2);

		assertThat(repository.findAll()).extracting(RefreshToken::getTokenHash).containsExactly(hash('c'));
	}

	@Test
	void deleteByUserLeavesOtherUsers() {
		User tom = newUser("tom@example.com");
		User ann = newUser("ann@example.com");
		repository.save(new RefreshToken(tom, UUID.randomUUID(), hash('a'), EXPIRES_AT));
		repository.save(new RefreshToken(tom, UUID.randomUUID(), hash('b'), EXPIRES_AT));
		repository.save(new RefreshToken(ann, UUID.randomUUID(), hash('c'), EXPIRES_AT));

		assertThat(repository.deleteByUser(tom)).isEqualTo(2);

		assertThat(repository.findAll()).extracting(RefreshToken::getTokenHash).containsExactly(hash('c'));
	}

	@Test
	void tokensAreDeletedWithTheirUser() {
		User user = newUser("tom@example.com");
		repository.saveAndFlush(new RefreshToken(user, UUID.randomUUID(), hash('a'), EXPIRES_AT));
		flushAndClear();

		entityManager.createNativeQuery("delete from users where id = :id").setParameter("id", user.getId())
			.executeUpdate();

		assertThat(repository.count()).isZero();
	}

}
