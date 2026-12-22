package com.ccards.api.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Every lookup and change here takes the owner, so a card of another user is simply not found. Use these
 * for card access, not the owner-blind {@code findById} and {@code findAll} inherited from {@link JpaRepository}.
 */
public interface LoyaltyCardRepository extends JpaRepository<LoyaltyCard, UUID> {

	Page<LoyaltyCard> findAllByOwnerId(UUID ownerId, Pageable pageable);

	Optional<LoyaltyCard> findByIdAndOwnerId(UUID id, UUID ownerId);

	/**
	 * Counts one use in a single statement, so concurrent uses are all counted. A bulk update skips entity
	 * versioning and auditing on purpose: a use is not an edit and must not change the version, the ETag or
	 * {@code updatedAt}. Returns the number of cards changed (0 when the id is unknown or not the owner's).
	 */
	@Modifying
	@Query("""
			update LoyaltyCard c set c.usageCount = c.usageCount + 1, c.lastUsedAt = :now
			where c.id = :id and c.ownerId = :ownerId""")
	int recordUse(@Param("id") UUID id, @Param("ownerId") UUID ownerId, @Param("now") Instant now);

	/**
	 * Marks or unmarks a favorite. A bulk update for the same reason as {@link #recordUse}: it is not an edit.
	 * Returns the number of cards matched (0 when the id is unknown or not the owner's).
	 */
	@Modifying
	@Query("update LoyaltyCard c set c.favorite = :favorite where c.id = :id and c.ownerId = :ownerId")
	int setFavorite(@Param("id") UUID id, @Param("ownerId") UUID ownerId, @Param("favorite") boolean favorite);

}
