package com.ccards.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import com.ccards.api.repository.BarcodeType;
import com.ccards.api.repository.LoyaltyCard;
import com.ccards.api.repository.LoyaltyCardRepository;

import jakarta.validation.Validation;

class CardServiceTests {

	private static final UUID OWNER = UUID.randomUUID();

	private final LoyaltyCardRepository repository = mock(LoyaltyCardRepository.class);

	private final CardService service = new CardService(repository, Validation.buildDefaultValidatorFactory().getValidator(),
			new CardPatchReader());

	private static LoyaltyCard card(UUID id) {
		LoyaltyCard card = new LoyaltyCard("Name", "Store", "123", BarcodeType.QR_CODE, OWNER);
		ReflectionTestUtils.setField(card, "id", id);
		return card;
	}

	@Test
	void getReturnsTheStoredCard() {
		UUID id = UUID.randomUUID();
		LoyaltyCard card = card(id);
		when(repository.findByIdAndOwnerId(id, OWNER)).thenReturn(Optional.of(card));

		assertThat(service.get(id, OWNER)).isSameAs(card);
	}

	@Test
	void getThrowsForUnknownId() {
		UUID id = UUID.randomUUID();
		when(repository.findByIdAndOwnerId(id, OWNER)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.get(id, OWNER)).isInstanceOf(CardNotFoundException.class);
	}

	@Test
	void listPassesTheOwnerAndPageRequestToTheRepository() {
		Pageable pageable = PageRequest.of(1, 5);
		PageImpl<LoyaltyCard> page = new PageImpl<>(List.of(card(UUID.randomUUID())), pageable, 6);
		when(repository.findAllByOwnerId(OWNER, pageable)).thenReturn(page);

		assertThat(service.list(OWNER, pageable)).isSameAs(page);
	}

	@Test
	void recordUseCountsOneUseOfAKnownCard() {
		UUID id = UUID.randomUUID();
		when(repository.recordUse(eq(id), eq(OWNER), any(Instant.class))).thenReturn(1);

		service.recordUse(id, OWNER);

		verify(repository).recordUse(eq(id), eq(OWNER), any(Instant.class));
	}

	@Test
	void recordUseThrowsForUnknownId() {
		UUID id = UUID.randomUUID();
		when(repository.recordUse(eq(id), eq(OWNER), any(Instant.class))).thenReturn(0);

		assertThatThrownBy(() -> service.recordUse(id, OWNER)).isInstanceOf(CardNotFoundException.class);
	}

	@Test
	void setFavoriteStoresTheMarkOfAKnownCard() {
		UUID id = UUID.randomUUID();
		when(repository.setFavorite(id, OWNER, true)).thenReturn(1);

		service.setFavorite(id, OWNER, true);

		verify(repository).setFavorite(id, OWNER, true);
	}

	@Test
	void setFavoriteThrowsForUnknownId() {
		UUID id = UUID.randomUUID();
		when(repository.setFavorite(id, OWNER, false)).thenReturn(0);

		assertThatThrownBy(() -> service.setFavorite(id, OWNER, false)).isInstanceOf(CardNotFoundException.class);
	}

	@Test
	void getThrowsForACardOfAnotherOwner() {
		UUID id = UUID.randomUUID();
		UUID otherOwner = UUID.randomUUID();
		when(repository.findByIdAndOwnerId(id, otherOwner)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.get(id, otherOwner)).isInstanceOf(CardNotFoundException.class);
	}

	@Test
	void createStoresTheCardForTheGivenOwner() {
		when(repository.saveAndFlush(any(LoyaltyCard.class))).thenAnswer(call -> call.getArgument(0));

		LoyaltyCard created = service.create(new CardData("Name", "Store", "123", BarcodeType.QR_CODE, null, null), OWNER);

		assertThat(created.getOwnerId()).isEqualTo(OWNER);
	}

}
