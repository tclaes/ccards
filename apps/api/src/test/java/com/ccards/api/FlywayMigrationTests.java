package com.ccards.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.exception.FlywayValidateException;
import org.hibernate.tool.schema.spi.SchemaManagementException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.ccards.ghost.GhostScan;

/**
 * Runs the real migrations against a throwaway PostgreSQL. Skipped (not failed)
 * when Docker is unavailable, so {@code nx test api} stays Docker-optional.
 */
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local") // the default profile has no datasource; @ServiceConnection swaps in the container URL
@SpringBootTest(webEnvironment = WebEnvironment.NONE)
class FlywayMigrationTests {

	@Container
	@ServiceConnection
	static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

	private final JdbcTemplate jdbc;

	private final Flyway flyway;

	@Autowired
	FlywayMigrationTests(DataSource dataSource, Flyway flyway) {
		this.jdbc = new JdbcTemplate(dataSource);
		this.flyway = flyway;
	}

	@Test
	void migrationsAreAppliedAtStartup() {
		List<Map<String, Object>> history = jdbc.queryForList(
			"select version, success from flyway_schema_history where version is not null order by installed_rank");

		assertThat(history).extracting(row -> row.get("version")).containsExactly("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11");
		assertThat(history).allSatisfy(row -> assertThat(row).containsEntry("success", true));
	}

	@Test
	void restartAppliesNothingAgain() {
		assertThat(flyway.migrate().migrationsExecuted).isZero();
	}

	@Test
	void cardsFromBeforeTheFavoriteMarkAreNotFavorites() {
		String schema = "favorite_migration";
		String table = schema + ".loyalty_card";
		migrate(schema, "4");
		jdbc.update("""
				insert into %s (id, name, store, card_number, barcode_type, owner_id, created_at, updated_at)
				values (gen_random_uuid(), 'n', 's', '1', 'CODE_128', gen_random_uuid(), now(), now())
				""".formatted(table));

		migrate(schema, "latest");

		assertThat(jdbc.queryForList("select favorite from " + table, Boolean.class)).containsExactly(false);
	}

	private static final String PLACEHOLDER_OWNER = "00000000-0000-0000-0000-000000000001";

	@Test
	void placeholderCardsGoToTheFirstActiveUser() {
		String schema = "owner_migration";
		migrate(schema, "8");
		UUID first = UUID.randomUUID();
		UUID second = UUID.randomUUID();
		UUID otherOwner = UUID.randomUUID();
		insertUser(schema, UUID.randomUUID(), "pending@example.com", "PENDING_VERIFICATION", "2025-12-01T00:00:00Z");
		insertUser(schema, second, "second@example.com", "ACTIVE", "2026-02-01T00:00:00Z");
		insertUser(schema, first, "first@example.com", "ACTIVE", "2026-01-01T00:00:00Z");
		insertCard(schema, "placeholder 1", UUID.fromString(PLACEHOLDER_OWNER));
		insertCard(schema, "placeholder 2", UUID.fromString(PLACEHOLDER_OWNER));
		insertCard(schema, "someone else's", otherOwner);

		migrate(schema, "latest");

		assertThat(ownerOf(schema, "placeholder 1")).isEqualTo(first);
		assertThat(ownerOf(schema, "placeholder 2")).isEqualTo(first);
		assertThat(ownerOf(schema, "someone else's")).isEqualTo(otherOwner);
	}

	@Test
	void placeholderCardsStayWhenThereIsNoActiveUser() {
		String schema = "owner_migration_no_users";
		migrate(schema, "8");
		insertUser(schema, UUID.randomUUID(), "pending@example.com", "PENDING_VERIFICATION", "2026-01-01T00:00:00Z");
		insertCard(schema, "placeholder", UUID.fromString(PLACEHOLDER_OWNER));

		migrate(schema, "latest");

		assertThat(ownerOf(schema, "placeholder")).isEqualTo(UUID.fromString(PLACEHOLDER_OWNER));
	}

	private void insertUser(String schema, UUID id, String email, String status, String createdAt) {
		jdbc.update("""
				insert into %s.users (id, email, password_hash, status, created_at, updated_at)
				values (?, ?, 'hash', ?, ?::timestamptz, now())
				""".formatted(schema), id, email, status, createdAt);
	}

	private void insertCard(String schema, String name, UUID owner) {
		jdbc.update("""
				insert into %s.loyalty_card (id, name, store, card_number, barcode_type, owner_id, created_at, updated_at)
				values (gen_random_uuid(), ?, 's', '1', 'CODE_128', ?, now(), now())
				""".formatted(schema), name, owner);
	}

	private UUID ownerOf(String schema, String name) {
		return jdbc.queryForObject("select owner_id from %s.loyalty_card where name = ?".formatted(schema), UUID.class,
				name);
	}

	/** Migrates a schema of its own, so the one the application uses is left alone. */
	private void migrate(String schema, String target) {
		Flyway.configure()
			.configuration(flyway.getConfiguration())
			.schemas(schema)
			.defaultSchema(schema)
			.target(target)
			.load()
			.migrate();
	}

	@Test
	void editedMigrationIsRejected() {
		Integer originalChecksum = jdbc.queryForObject(
			"select checksum from flyway_schema_history where version = '1'", Integer.class);
		// Simulates V1__init.sql having been edited after it was applied.
		jdbc.update("update flyway_schema_history set checksum = ? where version = '1'", originalChecksum + 1);
		try {
			assertThatThrownBy(flyway::validate)
				.isInstanceOf(FlywayValidateException.class)
				.hasMessageContaining("checksum mismatch")
				.hasMessageContaining("version 1");
		}
		finally {
			jdbc.update("update flyway_schema_history set checksum = ? where version = '1'", originalChecksum);
		}
	}

	@Test
	void entityWithoutMigratedTableFailsStartupAndLeavesSchemaUntouched() {
		assertThatThrownBy(() -> new SpringApplicationBuilder(ApiApplication.class, GhostScan.class)
			.web(WebApplicationType.NONE)
			.run(
				// Command-line arguments outrank application-local.yml.
				"--spring.profiles.active=local",
				"--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
				"--spring.datasource.username=" + POSTGRES.getUsername(),
				"--spring.datasource.password=" + POSTGRES.getPassword()))
			.rootCause()
			.isInstanceOf(SchemaManagementException.class)
			.hasMessageContaining("ghost_entity");

		Integer ghostTables = jdbc.queryForObject(
			"select count(*) from information_schema.tables where table_name = 'ghost_entity'", Integer.class);
		assertThat(ghostTables).isZero();
	}

}
