# Spec Delta

## ADDED Requirements

### Requirement: Choose a category
The card form SHALL offer a "Category" select with "No category" and every category the user has. A new card SHALL start with "No category", and an existing card with its own category.

#### Scenario: New card with a category
- **WHEN** the user chooses "Supermarket" and saves a valid new card
- **THEN** the card is created with that category

#### Scenario: Leave it empty
- **WHEN** the user keeps "No category" and saves a valid new card
- **THEN** the card is created without a category

#### Scenario: Edit form is pre-filled
- **WHEN** the user opens the edit page of a card in "Travel"
- **THEN** the select shows "Travel"

#### Scenario: Remove the category
- **WHEN** the user changes the category of a card to "No category" and saves
- **THEN** the request sets the category to `null` and sends no other changed field

#### Scenario: Category was deleted meanwhile
- **WHEN** the server refuses the category
- **THEN** the message is shown at the category field and the entered values are kept

#### Scenario: Categories cannot be fetched
- **WHEN** fetching the categories fails
- **THEN** the user is notified, the card can still be saved, and an existing card keeps its category
