# Spec Delta

## ADDED Requirements

### Requirement: A card can be given a category
`POST /api/cards` and `PATCH /api/cards/{id}` SHALL accept an optional `categoryId` of a fixed category or one of the user's own, and the response SHALL contain the category. Any other id SHALL be refused with 400 naming `categoryId`, without telling whether it exists for someone else.

#### Scenario: Create with a category
- **WHEN** a client posts a valid card with the id of "Supermarket"
- **THEN** the response is 201 and `category` holds that id and the name "Supermarket"

#### Scenario: Create without a category
- **WHEN** a client posts a valid card without `categoryId`
- **THEN** the response is 201 and the card has no category

#### Scenario: Change the category
- **WHEN** a client patches only `categoryId` and the current `version`
- **THEN** the response is 200, the card has the new category, all other fields are unchanged and `version` is higher

#### Scenario: Null clears the category
- **WHEN** a client patches `categoryId` to `null`
- **THEN** the response is 200 and the card has no category

#### Scenario: Patch without a category
- **WHEN** a client patches only `name`
- **THEN** the card keeps its category

#### Scenario: Unknown category or one of another user
- **WHEN** a client posts or patches a `categoryId` that is unknown or belongs to another user
- **THEN** both responses are 400 with the same message for `categoryId` and nothing is stored

#### Scenario: Not an id
- **WHEN** a client patches `categoryId` to `"abc"` or to a number
- **THEN** the response is 400 and `errors` names `categoryId`
