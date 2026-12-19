package com.ccards.api.service;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccards.api.repository.LoyaltyCard;
import com.ccards.api.repository.LoyaltyCardRepository;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import tools.jackson.databind.JsonNode;

/**
 * Card reads and writes for one owner. Every method takes the owner id; a card of another owner behaves like an
 * unknown id. Each write is one transaction: it all happens, or nothing does.
 */
@ConditionalOnProperty("spring.datasource.url") // no database in the default profile, so no cards
@Service
@Transactional(readOnly = true)
public class CardService {

	private final LoyaltyCardRepository repository;

	private final Validator validator;

	private final CardPatchReader patchReader;

	CardService(LoyaltyCardRepository repository, Validator validator, CardPatchReader patchReader) {
		this.repository = repository;
		this.validator = validator;
		this.patchReader = patchReader;
	}

	public Page<LoyaltyCard> list(UUID ownerId, Pageable pageable) {
		return repository.findAllByOwnerId(ownerId, pageable);
	}

	public LoyaltyCard get(UUID id, UUID ownerId) {
		return find(id, ownerId);
	}

	@Transactional
	public LoyaltyCard create(CardData data, UUID ownerId) {
		validate(data);
		LoyaltyCard card = new LoyaltyCard(data.name(), data.store(), data.cardNumber(), data.barcodeType(),
				ownerId);
		card.setColor(data.color());
		card.setNote(data.note());
		return repository.saveAndFlush(card);
	}

	@Transactional
	public LoyaltyCard patch(UUID id, UUID ownerId, JsonNode body) {
		LoyaltyCard card = find(id, ownerId);
		CardPatchReader.Patch patch = patchReader.read(body, toData(card));
		if (patch.version() != card.getVersion()) {
			throw new ObjectOptimisticLockingFailureException(LoyaltyCard.class, id);
		}
		validate(patch.merged());
		apply(card, patch.merged());
		// Flush so the response carries the new version and a stale concurrent write fails here.
		return repository.saveAndFlush(card);
	}

	/** Counts one use of the card. Not an edit: the card's version and updatedAt stay as they are. */
	@Transactional
	public void recordUse(UUID id, UUID ownerId) {
		if (repository.recordUse(id, ownerId, Instant.now()) == 0) {
			throw new CardNotFoundException(id);
		}
	}

	/** Marks or unmarks a favorite. Not an edit: the card's version and updatedAt stay as they are. */
	@Transactional
	public void setFavorite(UUID id, UUID ownerId, boolean favorite) {
		if (repository.setFavorite(id, ownerId, favorite) == 0) {
			throw new CardNotFoundException(id);
		}
	}

	@Transactional
	public void delete(UUID id, UUID ownerId) {
		repository.delete(find(id, ownerId));
	}

	private LoyaltyCard find(UUID id, UUID ownerId) {
		return repository.findByIdAndOwnerId(id, ownerId).orElseThrow(() -> new CardNotFoundException(id));
	}

	private void validate(CardData data) {
		Set<ConstraintViolation<CardData>> violations = validator.validate(data);
		if (!violations.isEmpty()) {
			throw new ConstraintViolationException(violations);
		}
	}

	private static CardData toData(LoyaltyCard card) {
		return new CardData(card.getName(), card.getStore(), card.getCardNumber(), card.getBarcodeType(),
				card.getColor(), card.getNote());
	}

	private static void apply(LoyaltyCard card, CardData data) {
		card.setName(data.name());
		card.setStore(data.store());
		card.setCardNumber(data.cardNumber());
		card.setBarcodeType(data.barcodeType());
		card.setColor(data.color());
		card.setNote(data.note());
	}

}
