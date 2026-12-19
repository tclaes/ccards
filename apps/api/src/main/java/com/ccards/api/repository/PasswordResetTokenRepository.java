package com.ccards.api.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, UUID> {

	Optional<PasswordResetToken> findByTokenHash(String tokenHash);

	/** One bulk statement instead of loading every token first. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("delete from PasswordResetToken t where t.user = :user")
	int deleteByUser(User user);

}
