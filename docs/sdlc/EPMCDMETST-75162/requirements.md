# Requirements Specification: EPMCDMETST-75162

- **User Story**: EPMCDMETST-75162 - "As a shopper, I can view a product details page so that I can see full information before purchasing" (Jira: https://jiraeu.epam.com/browse/EPMCDMETST-75162, type Story, status Open, priority Average).

  As a shopper, I want to open a product details page, so that I can see full information about a product before purchasing.

  Jira scope: add backend endpoint `GET /api/products/{id}`; return a single Product JSON payload; return HTTP 404 when the product id does not exist. Jira note: must remain compatible with the existing frontend call in `ProductDetail.jsx`.

  Traceability: this Story is the only Story id cited by the pipeline artifacts. Sub-tasks listed in Jira: EPMCDMETST-75163 (implement endpoint in ProductController), EPMCDMETST-75164 (error handling for product not found, 404). Cloned from EPMCDMETST-67216. Related bug: EPMCDMETST-68366 (out of scope, see Out of Scope).

## Current State (read-only findings)

- `ProductController` (`ecom-project/src/main/java/org/ecom/productcatalog/controller/ProductController.java`, base path `/api/products`) exposes only `GET /api/products` (paged) and `GET /api/products/category/{categoryId}`. There is no `GET /api/products/{id}` handler. The root `CLAUDE.md` wrongly lists `/api/products/{id}` as existing; this Story adds it.
- `ProductService` has no single-product lookup; `ProductRepository` extends `JpaRepository<Product, Long>`, so `findById` is available.
- `Product` fields: `id` (Long), `name`, `description`, `imageUrl`, `price` (double), `category` (nested `Category`).
- Existing controller style for errors: `throw new ResponseStatusException(HttpStatus.<status>, "<message>")`.
- Frontend `ecom-front/ecom-catalog-react/src/pages/ProductDetail.jsx` already calls `GET http://localhost:8080/api/products/${id}`; it treats HTTP 404 as "not found", any other non-OK status as a generic error, and reads `imageUrl`, `name`, `description`, `price` and optional `category.name` from the JSON.
- `docs/KNOWN-ISSUES.md`: Not Found (file does not exist in the repository).

## Functional Requirements

- **FR-1**: The backend shall expose `GET /api/products/{id}` on `ProductController` (base path `/api/products`).
- **FR-2**: When a product with the given id exists, the endpoint shall respond with HTTP 200 and a single Product JSON object (not wrapped in `PagedResponse` or a list).
- **FR-3**: The response body shall use the same Product JSON the list endpoint returns per item: `id`, `name`, `description`, `imageUrl`, `price`, and the nested `category` object. No new DTO and no new fields.
- **FR-4**: The `id` in the response body shall equal the requested `{id}`.
- **FR-5**: When `{id}` is a valid Long but no product matches (for example `0`, negative values, `999999`), the endpoint shall respond with HTTP 404, raised via `ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found")`, matching the existing controller style.
- **FR-6**: When `{id}` is not a valid Long (for example `abc`, `1.5`, or a value that overflows Long), the endpoint shall respond with HTTP 400 through Spring's standard method-argument type-mismatch handling (path variable typed as `Long`); no custom parsing.
- **FR-7**: Error responses (400 and 404) shall use Spring's standard error JSON. The 404 message shall be "Product not found".
- **FR-8**: The endpoint shall be read-only (GET only). No authentication and no validation beyond FR-5 and FR-6.
- **FR-9**: Existing endpoints (`GET /api/products`, `GET /api/products/category/{categoryId}`, `GET /api/categories`) shall behave unchanged. `GET /api/products/category/{categoryId}` shall not be shadowed by the new `{id}` mapping.
- **FR-10**: The new endpoint shall remain compatible with the existing `ProductDetail.jsx` call: 200 with the Product JSON (fields listed in FR-3), 404 for an unknown id. No frontend change is required by this Story.

## Non-Functional Requirements

- **NFR-1 (Compatibility)**: No change to the Product JSON shape of existing endpoints and no breaking change to the existing frontend (`ProductDetail.jsx`, `productsApi.js`).
- **NFR-2 (Consistency)**: Follow existing code style: `ResponseStatusException` for errors, constructor/field injection as used in the existing controller and service layers.
- **NFR-3 (Security)**: Read-only; the id path variable is typed as `Long` and resolved through the JPA repository (no string concatenation into queries). No new dependencies, no secrets. `server.error.include-message=always` remains a local-dev setting and must not be relied on in production.
- **NFR-4 (Testing)**: New automated tests must live in a test class that actually runs under `./mvnw clean verify` (the surefire default pattern; `pom.xml` has no surefire/failsafe configuration, so `*IT` classes such as `ProductControllerIT` are not picked up by default; see Out of Scope). Test coverage must meet the 85% threshold in `.claude/pipeline/pipeline-config.md`, enforced by the tester agent from the JaCoCo report, not by the build.
- **NFR-5 (Performance)**: Single lookup by primary key; no additional performance target beyond that.
- **NFR-6 (Scope)**: Changes limited to what this Story requires (backend endpoint, service lookup, tests). Anything beyond goes back to stage 1.

## Acceptance Criteria

Taken from the Jira Story (Gherkin), plus the clarified edge cases.

```gherkin
Feature: Product details API

  Scenario: Retrieve product by id successfully
    Given a product exists with id "<id>"
    When the client sends a GET request to "/api/products/<id>"
    Then the response status should be 200
    And the response body should contain the product id "<id>"
    And the response body should include "name"
    And the response body should include "description"
    And the response body should include "price"

  Scenario: Product id does not exist
    Given no product exists with id "999999"
    When the client sends a GET request to "/api/products/999999"
    Then the response status should be 404

  Scenario: Invalid product id format
    When the client sends a GET request to "/api/products/abc"
    Then the response status should be 400
```

- **AC-1** (Jira scenario 1, FR-2, FR-3, FR-4): GET `/api/products/<id>` for an existing product returns 200; body contains the product id, `name`, `description`, `price` (and also `imageUrl` and nested `category`).
- **AC-2** (Jira scenario 2, FR-5): GET `/api/products/999999` returns 404.
- **AC-3** (Jira scenario 3, FR-6): GET `/api/products/abc` returns 400.
- **AC-4** (clarified, FR-5): Valid Long ids with no matching product (`0`, a negative id) return 404.
- **AC-5** (clarified, FR-6): Non-Long values (`1.5`, a number exceeding Long range) return 400.
- **AC-6** (FR-9): `GET /api/products` and `GET /api/products/category/{categoryId}` still return their previous responses.
- **AC-7** (FR-10): With the backend running, `ProductDetail.jsx` renders the product for a valid id and its "Product not found" view for an unknown id.

## Clarifications

| # | Question | Answer (user accepted suggested default) | Effect on requirements |
|---|---|---|---|
| 1 | Which fields should the response contain? | Return the same Product JSON the list endpoint returns per item: `id`, `name`, `description`, `imageUrl`, `price`, nested `category` object. No new DTO, no new fields. | FR-3, AC-1, NFR-1 |
| 2 | How should edge-case ids and errors behave? | Any value that is not a valid Long (`abc`, `1.5`, overflow) returns 400 via Spring's standard type-mismatch handling. Any valid Long with no matching product (`0`, negatives, `999999`) returns 404. Errors use Spring's standard error JSON; 404 thrown via `ResponseStatusException` with message "Product not found", matching existing controller style. Endpoint is read-only, no auth or validation beyond this. | FR-5, FR-6, FR-7, FR-8, AC-2 to AC-5 |

## Out of Scope

- Bug EPMCDMETST-68366 ("ProductControllerIT never executes and asserts unimplemented price-filter/sort behaviour"): not fixed by this Story. Constraint carried into NFR-4: new tests must go in a test class that actually runs, not into `ProductControllerIT`.
- Any frontend change (the existing `ProductDetail.jsx` is already compatible).
- Authentication, authorization, caching, new DTOs, new fields, create/update/delete product endpoints.
- Correcting the root `CLAUDE.md` text that wrongly lists `/api/products/{id}` as existing (documentation fix outside this Story's code scope; flagged for the human).

## Open Items

- **OI-1 (Epic relationship ambiguous)**: Jira "Epic Link" (`customfield_14500`) is `EPMCDMETST-67215`, but the issue link "is a story of" points to EPMCDMETST-75137 (Epic "Product Details API (GET /api/products/{id})"). It is unclear which Epic is authoritative. Pipeline artifacts cite only EPMCDMETST-75162 for traceability. Needs a human decision if Epic traceability matters.
- **OI-2**: `docs/KNOWN-ISSUES.md`: Not Found.
- No other open questions.

## Stage-1 Amendment (from design review decision D-1)

Added after design review (`design-review.md`, decision D-1, accepted by the user; D-1b rejected). This amendment only restates AC-7 and clarifies FR-10. All other requirement text above is unchanged.

- **AC-7 (restated)**: Contract verified by `ProductDetailTest` (asserts every field and status `ProductDetail.jsx` reads); end-to-end rendering not demonstrable in this Story.
- **FR-10 (clarified)**: The frontend is out of scope for this Story. The backend contract (200 with the Product JSON fields in FR-3, 404 for an unknown id) is what this Story delivers and verifies. A follow-up Story is needed for the `react-router-dom` dependency, routing, a link from the catalog to the product page, and an e2e test.
