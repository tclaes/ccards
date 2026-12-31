# Tasks

## 1. Categories in the API

- [ ] 1.1 Add the three category operations, the `Category`, `CategoryInput` and `CardCategory` schemas to `libs/api-contract/openapi.yaml`; verify `npx nx run api-contract:validate` passes and the types are generated for backend and web
- [ ] 1.2 Add `V12__create_category.sql` (table, seven fixed rows, unique index, `loyalty_card.category_id` with foreign key and index); verify the migration tests cover the fixed rows, existing cards without a category, and `on delete set null`
- [ ] 1.3 Add `Category` and `CategoryRepository`; verify repository tests on PostgreSQL cover visibility per user, order and the unique index
- [ ] 1.4 Add `CategoryService`, `CategoryController` and the 409; verify service, controller and API tests cover every API scenario in `specs/card-categories`, including two requests at once and cards keeping `version` and `updatedAt`
- [ ] 1.5 Describe categories in `README.md` and `docs/ARCHITECTURE.md`; verify the documented URLs match the contract

## 2. Category of a card in the API

- [ ] 2.1 Add `Card.category`, `categoryId` in `CardInput` and `CardPatch`, and the `category` filter to the contract; verify `npx nx run api-contract:validate` passes
- [ ] 2.2 Map `LoyaltyCard.category` as a lazy `@ManyToOne` with `@EntityGraph` on the reads; verify a test that listing ten cards in ten categories takes as many queries as listing one card
- [ ] 2.3 Accept `categoryId` in create and patch; verify tests cover every scenario in `specs/card-write-api`
- [ ] 2.4 Add the filter to the list; verify tests cover every filter scenario in `specs/loyalty-card-api`
- [ ] 2.5 Update the card sections of `README.md`; verify the documented fields match the contract

## 3. Manage categories in the web app

- [ ] 3.1 Add the `/categories` page with its route, guard and link from the overview; verify specs cover listing, adding, the field errors, the 409, the empty state and a failed fetch
- [ ] 3.2 Add deleting with confirmation; verify specs cover confirm, cancel and failure

## 4. Category on the card form and the overview

- [ ] 4.1 Add the "Category" select to the card form; verify specs cover every scenario in `specs/card-form`
- [ ] 4.2 Add the filter to the overview, kept in the URL; verify specs cover every scenario in `specs/card-overview`, and that the existing overview specs still pass

## 5. Check

- [ ] 5.1 Run the app on the local stack and check in the browser at phone and desktop width: add a category, give it to a card, filter, reload, go back, delete the category; keep screenshots as proof for the pull request
- [ ] 5.2 Run `/sentry-code-simplifier` and then `/sentry-code-review` on the changed files and fix the correct findings
- [ ] 5.3 Run `npx nx affected -t lint test build` with Docker running, so the database tests are not skipped

## Workflow follow-up

- Archive the change in the same pull request before it is merged.
