# Spec Delta

## Purpose

Lets users group their loyalty cards: a fixed set of categories that everyone has, plus categories of their own that nobody else can see or use.

## ADDED Requirements

### Requirement: Everyone has the fixed categories
The system SHALL provide the fixed categories Clothing, Electronics, Food & drink, Health & beauty, Home & garden, Supermarket and Travel to every user. A user SHALL NOT be able to change or delete them.

#### Scenario: New user
- **WHEN** a user who never added a category lists the categories
- **THEN** the response holds exactly the seven fixed categories

#### Scenario: Delete a fixed category
- **WHEN** a user deletes a fixed category
- **THEN** the response is 404 and the category still exists

### Requirement: Categories can be listed
`GET /api/categories` SHALL return the fixed categories and the logged-in user's own as a JSON array ordered by name, ignoring letter case. Each entry SHALL contain `id`, `name` and `custom`, which is true for the user's own.

#### Scenario: Fixed and own together
- **WHEN** a user with an own category "Pets" lists the categories
- **THEN** the response is 200 and holds "Pets" with `custom` true between "Home & garden" and "Supermarket", which have `custom` false

#### Scenario: Categories of others
- **WHEN** user A has an own category "Pets" and user B lists the categories
- **THEN** the response does not contain "Pets"

#### Scenario: No token
- **WHEN** a client without a token calls a category endpoint
- **THEN** the response is 401 in the problem format

### Requirement: A user can add a category
`POST /api/categories` with a `name` SHALL store a category for the logged-in user and respond 201 with it. Spaces around the name SHALL be removed. The name SHALL NOT be blank and SHALL have at most 50 characters.

#### Scenario: Valid name
- **WHEN** a user posts the name " Pets "
- **THEN** the response is 201 with `name` "Pets", `custom` true and a generated `id`

#### Scenario: Blank or too long
- **WHEN** a user posts a blank name or one of 51 characters
- **THEN** the response is 400 and `errors` names `name`

### Requirement: Category names are unique for a user
A name that the user already sees in their list, whether fixed or their own and ignoring letter case, SHALL be refused with 409 in the problem format. Two users SHALL be able to use the same name.

#### Scenario: Same as an own category
- **WHEN** a user with the category "Pets" posts "pets"
- **THEN** the response is 409 and no category is added

#### Scenario: Same as a fixed category
- **WHEN** a user posts "supermarket"
- **THEN** the response is 409 and no category is added

#### Scenario: Two requests at once
- **WHEN** the same user posts "Pets" twice at the same time
- **THEN** one response is 201, the other is 409 and one category is stored

#### Scenario: Another user has it
- **WHEN** user A has "Pets" and user B posts "Pets"
- **THEN** the response is 201

### Requirement: A user can delete an own category
`DELETE /api/categories/{id}` SHALL delete the user's own category and respond 204. Its cards SHALL be kept and have no category afterwards. This SHALL NOT count as an edit of those cards: their `version` and `updatedAt` stay as they are.

#### Scenario: Category with cards
- **WHEN** a user deletes a category that two of their cards have
- **THEN** the response is 204, both cards still exist without a category, and their `version` and `updatedAt` are unchanged

#### Scenario: Unknown or not yours
- **WHEN** a user deletes an unknown id, or a category of another user
- **THEN** the response is 404 in the same format for both, and nothing is deleted

### Requirement: Manage categories page
The web app SHALL offer a page at `/categories`, for logged-in users only and linked from the card overview, that lists the user's own categories, names the fixed ones and has a form to add a category.

#### Scenario: Add
- **WHEN** the user enters "Pets" and submits
- **THEN** "Pets" appears in the list of own categories and the field is empty again

#### Scenario: Invalid name
- **WHEN** the user submits an empty name or one of 51 characters
- **THEN** the field shows an error and no request is sent

#### Scenario: Name already exists
- **WHEN** the server answers 409
- **THEN** the field shows that the category already exists, the entered name is kept and no toast is shown

#### Scenario: No own categories
- **WHEN** the user has no own categories
- **THEN** the page says so

#### Scenario: Loading fails
- **WHEN** the categories cannot be fetched
- **THEN** the page shows an error message with a retry action

### Requirement: Deleting a category asks for confirmation
The page SHALL delete a category only after the user confirms in a dialog that names the category and says that its cards are kept.

#### Scenario: Confirm
- **WHEN** the user chooses delete for "Pets" and confirms
- **THEN** the category is deleted and no longer listed

#### Scenario: Cancel
- **WHEN** the user cancels the dialog
- **THEN** no request is sent and the category stays

#### Scenario: Delete fails
- **WHEN** the delete request fails
- **THEN** the category stays in the list and the global error notification is shown
