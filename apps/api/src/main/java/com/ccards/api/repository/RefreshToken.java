package com.ccards.api.repository;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

/** One issued refresh token. Holds only the hash; the token itself is only in the client's cookie. */
@Entity
@EntityListeners(AuditingEntityListener.class)
public class RefreshToken {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false, updatable = false)
	private User user;

	/** All tokens of one login share it; revoking a login deletes the family. */
	@Column(nullable = false, updatable = false)
	private UUID familyId;

	@Column(nullable = false, updatable = false, length = 64)
	private String tokenHash;

	@Column(nullable = false, updatable = false)
	private Instant expiresAt;

	/** Set when the token was exchanged; a used token that comes back is a replay. */
	private Instant usedAt;

	/** The user's password version when the token was issued; see {@link User#changePassword}. */
	@Column(nullable = false, updatable = false)
	private int passwordVersion;

	@CreatedDate
	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	protected RefreshToken() {
		// for JPA
	}

	public RefreshToken(User user, UUID familyId, String tokenHash, Instant expiresAt) {
		this.user = user;
		this.familyId = familyId;
		this.tokenHash = tokenHash;
		this.expiresAt = expiresAt;
		this.passwordVersion = user.getPasswordVersion();
	}

	public UUID getId() { return id; }

	public User getUser() { return user; }

	public UUID getFamilyId() { return familyId; }

	public String getTokenHash() { return tokenHash; }

	public Instant getExpiresAt() { return expiresAt; }

	public Instant getUsedAt() { return usedAt; }

	public void markUsed(Instant at) { this.usedAt = at; }

	public int getPasswordVersion() { return passwordVersion; }

	public Instant getCreatedAt() { return createdAt; }

}
