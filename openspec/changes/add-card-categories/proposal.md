# Proposal

## Why

The overview is one long list; favourites and sorting help, but there is no way to see only the supermarket cards or only the clothing cards. Issue #23 (CC-23) lets users group their cards and narrow the overview to one group. #25 (search) needs the same filter.

## What Changes

- Database: a new `category` table with seven fixed categories for everyone (Clothing, Electronics, Food & drink, Health & beauty, Home & garden, Supermarket, Travel) and room for each user's own; `loyalty_card` gets an optional `category_id`.
- Contract: `GET /api/categories` lists the fixed categories and the user's own, `POST /api/categories` adds one, `DELETE /api/categories/{id}` removes one of their own. Its cards are kept, without a category.
- Contract: `Card` gains an optional `category` (id and name); `CardInput` and `CardPatch` gain an optional `categoryId`.
- Contract: `GET /api/cards` gains `category` (an id) that limits the list to that category.
- Web: the card form gets a "Category" select, "No category" by default.
- Web: the overview gets a "Category" filter next to "Sort by". The choice is kept in the URL (`/cards?category=...`), so it survives a reload and the browser's back button.
- Web: a page `/categories`, linked from the overview, to add and delete own categories.

Existing cards have no category. Clients that send none of the new fields keep working.

Out of scope: renaming a category (delete and add again), hiding or changing the fixed categories, several categories per card, a filter for "no category", the category on the tile, a colour or icon per category, translations of the fixed names, search (#25), sharing categories (#29, #30).

## Capabilities

### New Capabilities

- `card-categories`: the fixed and own categories: listing, adding and deleting them, who may see and use them, and the page to manage them.

### Modified Capabilities

- `loyalty-card-api`: a card response contains its category, and the list can be limited to one category.
- `card-write-api`: a card can be created with a category, and a patch can set or clear it.
- `card-overview`: the user can filter the cards by category.
- `card-form`: the user can choose the card's category.

## Impact

- API (`apps/api`): `libs/api-contract/openapi.yaml`, migration `V12__create_category.sql`, new `Category`, `CategoryRepository`, `CategoryService`, `CategoryController`; changes to `LoyaltyCard`, `LoyaltyCardRepository`, `CardData`, `CardPatchReader`, `CardService`, `CardController`, `CardMapper`, `GlobalExceptionHandler`.
- Web (`apps/web`): `features/cards/cards-page`, `features/cards/card-form`, a category filter, a new `features/categories` page and its route. The generated `listCards` gains an argument.
- Builds on CC-22 (#83): new endpoints need a token by default, and the contract test checks that.
- No new dependencies.
