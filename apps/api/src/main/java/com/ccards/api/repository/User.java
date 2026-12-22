package com.ccards.api.repository;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

/** Table {@code users}: {@code user} is a reserved word in PostgreSQL. */
@Entity
@Table(name = "users")
@EntityListeners(AuditingEntityListener.class)
public class User {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@Column(nullable = false)
	private String email;

	@Column(nullable = false)
	private String passwordHash;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private UserStatus status;

	/** Goes up with every password change; refresh tokens from an older version stop working. */
	@Column(nullable = false)
	private int passwordVersion;

	/** Eager: authentication always needs the roles, and there are at most a few. */
	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "user_role", joinColumns = @JoinColumn(name = "user_id"))
	@Enumerated(EnumType.STRING)
	@Column(name = "role", nullable = false)
	private Set<UserRole> roles = EnumSet.noneOf(UserRole.class);

	@CreatedDate
	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	@LastModifiedDate
	@Column(nullable = false)
	private Instant updatedAt;

	protected User() {
		// for JPA
	}

	public User(String email, String passwordHash, UserStatus status, Set<UserRole> roles) {
		this.email = email;
		this.passwordHash = passwordHash;
		this.status = status;
		this.roles = EnumSet.copyOf(roles);
	}

	public UUID getId() { return id; }

	public String getEmail() { return email; }

	public String getPasswordHash() { return passwordHash; }

	/** Sets a new password hash and makes every refresh token issued before it unusable. */
	public void changePassword(String passwordHash) {
		this.passwordHash = passwordHash;
		this.passwordVersion++;
	}

	public int getPasswordVersion() { return passwordVersion; }

	public UserStatus getStatus() { return status; }

	public void setStatus(UserStatus status) { this.status = status; }

	public Set<UserRole> getRoles() { return roles; }

	public Instant getCreatedAt() { return createdAt; }

	public Instant getUpdatedAt() { return updatedAt; }

}
