# Changelog

All notable changes to this project are documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [Unreleased]

### Added
- `GET /api/products/{id}` returns a single product: `200` with the product, `404` for an unknown id, `400` for a non-numeric id (EPMCDMETST-75162)
- Backend tests for the product detail endpoint: `ProductDetailTest`, `ProductDetailIntegrationTest` and two `ProductServiceTest` cases (EPMCDMETST-75162)
- Previous/Next pagination controls in the React catalog, backed by the paged `GET /api/products` endpoint, with loading, error-rollback and Retry handling (EPMCDMETST-69860)
- Unit tests for the paging API module and pagination helpers, and a Playwright spec `catalog-pagination-nav.spec.js` (EPMCDMETST-69860)
- JaCoCo `prepare-agent` and `report` goals in `ecom-project/pom.xml` (EPMCDMETST-69860)
- `GET /api/products` accepts `page` (default 0) and `size` (default 10, maximum 100) query parameters and returns a paged envelope (EPMCDMETST-69858)
- `400` responses for negative or non-numeric `page` and out-of-range or non-numeric `size` (EPMCDMETST-69858)
- Seed data extended to at least 25 products so pagination spans several pages (EPMCDMETST-69858)
- Backend pagination tests and a Playwright API spec covering acceptance criteria AC-1 to AC-10 (EPMCDMETST-69858)

### Changed
- `GET /api/products/category` with no id now returns `400` instead of `404`, because it matches the new `{id}` mapping (EPMCDMETST-75162)
- The catalog front end now consumes the paged envelope, resolving the follow-up noted for EPMCDMETST-69858; the empty-catalog message reads "No products available." (EPMCDMETST-69860)
- **Breaking:** `GET /api/products` now returns a paged envelope instead of a bare array; the current front end `App.jsx` needs a follow-up Story to consume it (EPMCDMETST-69858)
- Products are returned ordered by ascending id (EPMCDMETST-69858)
- Vitest excludes `tests/**` so Playwright specs are no longer collected by `npm test` (EPMCDMETST-69858)

### Fixed
- Front end no longer breaks against the paged `GET /api/products` response (EPMCDMETST-69860)
- `npm test` no longer fails on the Playwright spec (known issue KI-1 resolved) (EPMCDMETST-69858)
- `docs/KNOWN-ISSUES.md` KI-4 corrected to the measured 3 failures (EPMCDMETST-69858)
