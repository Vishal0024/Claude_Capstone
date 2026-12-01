## Summary

Adds a read-only `GET /api/products/{id}` endpoint that returns the full details of one product (id, name, description, price, imageUrl, category), so a shopper can see full product information before purchasing. It returns `200` with the product, `404` for a valid id with no product, and `400` for a non-numeric id.

- Story: [EPMCDMETST-75162](https://jiraeu.epam.com/browse/EPMCDMETST-75162)
- Epic (authoritative for traceability, confirmed by the human at the Step 7 gate): EPMCDMETST-75137
- Scope: backend only. No front-end, `pom.xml` or configuration change.

## Changes Made

Production code (plan tasks T-1 and T-2):
- `ecom-project/src/main/java/org/ecom/productcatalog/service/ProductService.java`: new `getProductById(Long)` returning `Optional<Product>` (T-1, +5 lines).
- `ecom-project/src/main/java/org/ecom/productcatalog/controller/ProductController.java`: new `@GetMapping("{id}")` that maps an empty result to `ResponseStatusException(NOT_FOUND, "Product not found")` (T-2, +6 lines).

Tests (T-3 to T-5, plus integration tests added in Step 7):
- `ProductServiceTest`: 2 new cases, present and empty (T-3).
- `ProductDetailTest` (new, 6 tests): 200 with fields, 404 for unknown ids, 400 for non-Long ids, `/category` routing not shadowed, trailing slash, `/category` without id (T-4, T-5).
- `ProductDetailIntegrationTest` (new, 7 tests): seeded-data checks, id range boundaries, existing endpoints unchanged, read-only (405 for POST, PUT, PATCH, DELETE).

Documentation:
- `README.md`: new "Product detail" section.
- `CHANGELOG.md`: entries under `[Unreleased]` (Added and Changed), each carrying EPMCDMETST-75162.
- `docs/sdlc/EPMCDMETST-75162/`: requirements, architecture, design-review, implementation-plan, implementation-notes, code-review, test-report (including the Step 7 human ruling) and this PR body.

## Test Evidence

Command: `.\mvnw.cmd clean verify` in `ecom-project/` (re-run at Step 8 on the final tree: 44 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS).

| Class | Tests |
|---|---|
| `DataSeederTest` | 2 |
| `ProductDetailIntegrationTest` (new) | 7 |
| `ProductDetailTest` (new) | 6 |
| `ProductPaginationSeededIntegrationTest` | 4 |
| `ProductPaginationTest` | 16 |
| `PagedResponseTest` | 2 |
| `EcomProjectApplicationTests` | 1 |
| `ProductServiceTest` (2 new) | 6 |
| **Total** | **44** |

- Baseline: 29 tests, 0 failures. Now: 44 tests (+15), 0 failures. **0 new failures against the baseline.**
- Acceptance criteria: 7 of 7 have at least one passing test (AC-1 to AC-6 verified; AC-7 verified at contract level only, see Known Limitations). FR-8 (read-only) is covered. The full AC-to-test mapping is in `docs/sdlc/EPMCDMETST-75162/test-report.md`, section 5.
- Code review (`docs/sdlc/EPMCDMETST-75162/code-review.md`): verdict **APPROVE**, 0 Blocker, 0 Critical, 0 Major, 4 Minor, 5 Info.
- Coverage (JaCoCo, module-wide): line **83.08%** (108/130) against the **85% threshold**, baseline 82.68% (105/127). The Story's own code (`ProductController.getProductById`, `ProductService.getProductById`) is 100% covered. Branch 100% (10/10), instruction 93.81%. **The 85% gate is NOT met.** It is accepted under a recorded human exception (see Known Limitations).
- Front-end suites were not run: the Story changes nothing under `ecom-front/`.

## Known Limitations

- **Coverage gate not met (DEF-1, Major).** Line coverage is 83.08% (108/130), 3 lines short of the 85% threshold. This is accepted under a **recorded human exception** (user ruling at the Step 7 gate, option 2; recorded in `test-report.md`, section 10). All 22 missed lines are pre-existing (`Product` 10, `Category` 10, `EcomProjectApplication` 2); the baseline was already 82.68%. No remediation tests, no `pom.xml` change and no JaCoCo `check` goal were added.
- **Behaviour change (D-3).** `GET /api/products/category` with no id now returns `400` instead of `404`, because it matches the new `{id}` mapping. It is pinned by a test.
- **AC-7 is verified at contract level only.** `ProductDetail.jsx` cannot render end to end: `react-router-dom` is missing from `package.json` and nothing routes to the component. A follow-up Story is needed (dependency, routing, catalog link, e2e test).
- `ProductDetail.jsx` hardcodes `http://localhost:8080` (follow-up).
- The 404 error message is not rendered by default, because `server.error.include-message` is not set (D-2). The contract is the status code.
- Pre-existing front-end failures, unchanged and out of scope: 2 vitest failures (`vi is not defined`), 6 lint errors, 22 dev-only npm vulnerabilities (3 critical, all in dev tooling; `npm audit --omit=dev` reports 0). These have no KI ids because `docs/KNOWN-ISSUES.md` does not exist.
- No Maven CVE scanner is configured, so the Maven dependency tree was not scanned for CVEs.
- `ProductControllerIT` still does not run (not picked up by default Surefire, no Failsafe plugin). Same as the baseline.
- No `.feature` file was produced for this Story; the Jira scenarios are covered by MockMvc tests.
- Commit `8b1631e` carries a `Co-Authored-By: Claude Opus 5.5 (1M context)` trailer instead of `Claude Code`. It is already pushed and history was not rewritten.

## Reviewer Checklist

- [ ] `GET /api/products/{id}` returns 200, 404 and 400 as described
- [ ] `/api/products/category/{categoryId}` and the other existing endpoints still behave as before
- [ ] Changes are limited to the plan's files, tests and `docs/sdlc/EPMCDMETST-75162/`, plus `README.md` and `CHANGELOG.md`
- [ ] Test evidence (44 tests, 0 new failures) is acceptable
- [ ] The recorded coverage exception (83.08% vs 85%) is accepted
- [ ] Known Limitations are acceptable, and follow-up Stories are raised for the front-end route, the coverage debt and the dev tooling
- [ ] No secrets, `target/`, `node_modules/` or `dist/` are committed

🤖 Generated with [Claude Code](https://claude.com/claude-code)
