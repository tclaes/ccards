# Design

## Context

See proposal.md for motivation. What shapes the approach:

- `LoyaltyCard` has no relations; `ownerId` is a plain id. Every repository lookup takes the owner, so another user's card is "not found".
- `CardController` maps entities to DTOs after the service transaction has ended.
- Usage and favourites change through bulk updates because they are not edits: no new `version` or `updatedAt`.
- `CardData` holds the editable fields for create and patch; `CardPatchReader` merges a patch into it and reports type problems per field.
- `CardsPage` fetches with a `resource()` whose `params` hold the sort order, keeps the last list on screen and announces a new order from one live region.
- `SecurityConfig` denies by default since CC-22, so new endpoints need no security code.

## Goals / Non-Goals

**Goals:**

- The learning goal of the issue: a `@ManyToOne` with lazy loading, and a visible, tested answer to the N+1 problem.
- Filtering happens in the database, so #25 can combine it with search.

**Non-Goals:**

- JPA Specifications (#25); one extra repository method is enough for one filter.
- A general store for categories in the web app.

## Decisions

1. **One table for fixed and own categories.** `category(id, name, owner_id)`, where `owner_id` is null for a fixed one. A card then points to one table with one foreign key, and "the categories of this user" is `owner_id is null or owner_id = :user`. The fixed rows are inserted by the migration with fixed UUIDs. Alternatives: an enum for the fixed ones (a card would need two fields), a copy of the fixed ones per user (duplicates, and every registration must create them).
2. **Real foreign keys.** `category.owner_id` references `users` with `on delete cascade`; `loyalty_card.category_id` references `category` with `on delete set null`. The database clears the cards when a category goes, which leaves `version` and `updatedAt` alone, as with usage and favourites. `category_id` gets an index, for the filter and for that delete.
3. **Unique names in two places.** A unique index on `(owner_id, lower(name))` settles two requests at once, like the one on e-mail addresses. The service also checks fixed and own names first, because the index cannot compare with the fixed rows. Both end in one exception, mapped to 409.
4. **`@ManyToOne(fetch = LAZY)` on `LoyaltyCard.category`, loaded with `@EntityGraph`.** The two owner-scoped reads (`findAllByOwnerId`, `findByIdAndOwnerId`) and the filtered one name `category` in an entity graph, so it comes with a join. Without it the list would run one query per category. A database test compares Hibernate's statement count for one card and for ten. Alternatives: `EAGER` (still one query per category for JPQL queries, and it applies everywhere), a plain `categoryId` (the name would need a second lookup in Java, and it skips the learning goal).
5. **The category goes in `CardData` as an id.** `CardService` looks it up with `CategoryRepository.findVisible(id, ownerId)`. Nothing found becomes a 400 with a violation on `categoryId`, not a 404: the card exists, the input is wrong. The message is the same for an unknown id and one of another user. `CardData` stays free of entities, so the patch reader needs no database.
6. **`Card.category` is an object with `id` and `name`; the input is `categoryId`.** The web app can show the name without a second call. `Category` in the category list also has `custom`; the card does not need it, so it gets a small schema of its own.
7. **The filter is a repository method,** `findAllByOwnerIdAndCategoryId`. It is owner-scoped, so a category of another user gives an empty list and needs no extra check.
8. **The category list has no pages.** It is short by nature and the select needs all of it.
9. **Web: `CategoriesService` is called by the three pages that need the list,** each with its own `resource()`. No shared store: the list is small and always fresh this way.
10. **Web: the filter lives in the query parameter `category`.** The page reads it from the route and writes it with `router.navigate`. The remembered sort order is a preference, but a filter that is still on days later hides cards. The page ignores an id that is not in the list; with an id in the URL it therefore waits for the categories before it fetches cards. Alternative: `localStorage` like the order; rejected for that reason.
11. **Web: `CategorySelect` is a dumb component like `CardSortSelect`,** in `features/cards/category-filter`. The control shows in the grid state and in the filtered empty state.
12. **Web: the form keeps `categoryId` as a string,** empty for none, like the other optional fields. When the categories cannot be fetched, the options hold only "No category" and the card's own category, so saving never clears it by accident.
13. **Web: `/categories` is a new feature folder** with a smart page and `ui/` parts: `InputField`, `ConfirmDialog`, `StateMessage`.

Before writing markup and CSS, run `/modern-web-guidance` (project rule).

## Risks / Trade-offs

- [A category is deleted at the very moment a card is saved with it] → the foreign key refuses the card. The service maps that failure to the same 400 on `categoryId`.
- [The names of the fixed categories are English, like the rest of the app] → translating them comes with translating the app.
- [No limit on the number of own categories] → only the user's own list gets long; a limit can be added when it is a problem.
- [A renamed category means delete and add, and its cards lose it] → accepted for now; renaming can be its own issue.

## Migration Plan

Flyway applies V12 on API start. The new column is nullable, so existing cards need no backfill. An older API ignores the new table and column.
