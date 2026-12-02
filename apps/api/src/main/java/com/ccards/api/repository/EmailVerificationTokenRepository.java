package com.ccards.api.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface EmailVerificationTokenRepository extends JpaRepository<EmailVerificationToken, UUID> {

	Optional<EmailVerificationToken> findByTokenHash(String tokenHash);

	/** One bulk statement instead of loading every token first. */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("delete from EmailVerificationToken t where t.user = :user")
	int deleteByUser(User user);

}
