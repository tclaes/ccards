package com.ccards.api.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, UUID> {

	/**
	 * Locks the row until the transaction ends, so two requests with the same token are served one after
	 * the other: the first uses it up, the second finds nothing.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<PasswordResetToken> findByTokenHash(String tokenHash);

	/** One bulk statement instead of loading every token first. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("delete from PasswordResetToken t where t.user = :user")
	int deleteByUser(User user);

}
