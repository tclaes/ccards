# Spec Delta

## ADDED Requirements

### Requirement: Filter by category
The overview SHALL offer a control labelled "Category" next to "Sort by", with "All categories" (the default) and every category the user has. Choosing one SHALL show only the cards in it, in the chosen order, and SHALL keep the current cards on screen until the new list arrives.

#### Scenario: Choose a category
- **WHEN** the user chooses "Supermarket"
- **THEN** the cards are requested for that category and only those are shown

#### Scenario: Back to all
- **WHEN** the user chooses "All categories"
- **THEN** all cards are shown

#### Scenario: Together with the order
- **WHEN** a category is chosen and the user changes the order
- **THEN** the cards of that category are shown in the new order

#### Scenario: Categories cannot be fetched
- **WHEN** fetching the categories fails
- **THEN** the overview shows all cards without the category control, and the user is notified

### Requirement: The filter is part of the URL
The chosen category SHALL be in the URL of the overview, so that a reload and the browser's back button keep it. A category in the URL that the user does not have SHALL be ignored.

#### Scenario: Back from a card
- **WHEN** the user chose "Supermarket", opens a card and presses the browser's back button
- **THEN** the overview shows "Supermarket" and its cards

#### Scenario: Reload
- **WHEN** the user reloads the overview with a chosen category
- **THEN** the same category is still chosen

#### Scenario: Deleted category in the URL
- **WHEN** the URL holds a category that no longer exists
- **THEN** the control shows "All categories" and all cards are shown

### Requirement: A new filter is announced
After the user chooses another category, the page SHALL tell screen readers once, when the new list is on screen, which category it is and how many cards it has, without moving focus.

#### Scenario: Announced
- **WHEN** the user chooses "Supermarket" and a list of two cards arrives
- **THEN** "Supermarket, 2 cards" is announced politely and focus stays where it was

#### Scenario: Not on opening
- **WHEN** the overview is opened with a category in the URL
- **THEN** nothing is announced

## MODIFIED Requirements

### Requirement: Empty state
The page SHALL show an empty-state message when the API returns no cards. When a category is chosen, the message SHALL say that this category has no cards, and the category control SHALL stay available.

#### Scenario: No cards
- **WHEN** no category is chosen and the API returns an empty list
- **THEN** the page shows a message that there are no cards yet, and no grid

#### Scenario: No cards in the category
- **WHEN** a category is chosen and the API returns an empty list
- **THEN** the page shows a message that there are no cards in this category, and the user can choose another one
