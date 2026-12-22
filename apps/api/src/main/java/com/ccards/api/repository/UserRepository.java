package com.ccards.api.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, UUID> {

	Optional<User> findByEmailIgnoreCase(String email);

	boolean existsByEmailIgnoreCase(String email);

	/**
	 * Locks the user's row until the transaction ends, so work on one account runs one request at a time.
	 * Native, because a JPA lock on {@code User} would also join its role collection.
	 */
	@Query(value = "select id from users where id = :id for update", nativeQuery = true)
	UUID lockById(UUID id);

}
