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

/** A one-time e-mail verification token. Holds only the hash; the token itself is only in the e-mail. */
@Entity
@EntityListeners(AuditingEntityListener.class)
public class EmailVerificationToken {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false, updatable = false)
	private User user;

	@Column(nullable = false, updatable = false, length = 64)
	private String tokenHash;

	@Column(nullable = false, updatable = false)
	private Instant expiresAt;

	@CreatedDate
	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	protected EmailVerificationToken() {
		// for JPA
	}

	public EmailVerificationToken(User user, String tokenHash, Instant expiresAt) {
		this.user = user;
		this.tokenHash = tokenHash;
		this.expiresAt = expiresAt;
	}

	public UUID getId() { return id; }

	public User getUser() { return user; }

	public String getTokenHash() { return tokenHash; }

	public Instant getExpiresAt() { return expiresAt; }

	public Instant getCreatedAt() { return createdAt; }

}
