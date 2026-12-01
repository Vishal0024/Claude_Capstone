# EPMCDMETST-75162 – Implementation Notes

Branch: `feature/EPMCDMETST-75162` (baseline taken at commit `9a85f16`, clean tree, before any code change).
Status: Step 5 complete. Baseline recorded in step 5(a) (commit `d5d601e`); backend tasks T-1 to T-5 implemented in step 5(b); verification and notes in step 5(c).

## Baseline (before changes)

Environment: Windows 11, Node v22.12.0, npm 11.21.3, Maven wrapper (`mvnw.cmd`), JaCoCo 0.8.16.
`docs/KNOWN-ISSUES.md` does not exist in the repository (requirements OI-2), so KI-1/KI-2 cannot be matched by id; failures are recorded as observed.

### Backend (`ecom-project/`, `.\mvnw.cmd clean verify`)

| Metric | Value |
|---|---|
| Result | BUILD SUCCESS (exit 0) |
| Tests run | 29 |
| Failures | 0 |
| Errors | 0 |
| Skipped | 0 |

Test classes run by Surefire:

| Class | Tests |
|---|---|
| `config.DataSeederTest` | 2 |
| `controller.ProductPaginationSeededIntegrationTest` | 4 |
| `controller.ProductPaginationTest` | 16 |
| `dto.PagedResponseTest` | 2 |
| `EcomProjectApplicationTests` | 1 |
| `service.ProductServiceTest` | 4 |

Not run: `controller.ProductControllerIT` (exists in `src/test`, but `*IT` classes are not picked up by default Surefire and no Failsafe plugin is configured).

Build warning (pre-existing): `'build.plugins.plugin.version' for org.jacoco:jacoco-maven-plugin is missing. @ line 73, column 21`.

### Backend coverage baseline (`ecom-project/target/site/jacoco/jacoco.csv`)

| Counter | Covered / Total | Coverage |
|---|---|---|
| Instructions | 784 / 837 | 93.67% |
| Branches | 10 / 10 | 100.00% |
| Lines | 105 / 127 | 82.68% |
| Methods | 34 / 41 | 82.93% |

Per-class line coverage below 100%: `Product` 18/28, `Category` 6/16, `EcomProjectApplication` 1/3. All other classes (ProductService, CategoryService, CategoryController, ProductController, DataSeeder, PagedResponse) are at 100% lines.
Note: baseline line coverage (82.68%) is already below the 85% threshold in `pipeline-config.md`.

### Front end (`ecom-front/ecom-catalog-react/`)

`node_modules` was missing; `npm install` ran (exit 0). npm reported: 22 vulnerabilities (3 low, 5 moderate, 11 high, 3 critical) in the existing dependency tree.

| Command | Result |
|---|---|
| `npm test` (vitest 2.1.9) | exit 1. Files: 1 failed, 2 passed (3). Tests: 2 failed, 20 passed (22) |
| `npm run lint` | exit 1. 6 problems (6 errors, 0 warnings) |
| `npm run build` | exit 0. `vite build` succeeded (38 modules) |
| `npm run test:e2e` | not run (backend not running during baseline) |

Failing unit tests (both `ReferenceError: vi is not defined` at `src/api/productsApi.test.js:9:24`):
- `src/api/productsApi.test.js > productsApi > fetchProducts sends query params and returns json`
- `src/api/productsApi.test.js > productsApi > fetchCategories sends request to /api/categories`

Passing files: `src/paginationState.test.js` (12), `src/api/productsApi.paging.test.js` (8).

Lint errors (pre-existing):
- `playwright.config.js` 8:14, 11:14, 13:10 – `'process' is not defined` (no-undef)
- `src/App.jsx` 2:8 – `'reactLogo' is defined but never used` (no-unused-vars)
- `src/App.jsx` 3:8 – `'viteLogo' is defined but never used` (no-unused-vars)
- `src/api/productsApi.test.js` 9:24 – `'vi' is not defined` (no-undef)

These baseline failures are left untouched; they are not fixed, weakened or deleted.

## Tasks completed

All tasks are backend only. There are no frontend tasks (decision D-1).

| Task | Status | Commit | Summary |
|---|---|---|---|
| T-1 | ✅ | `291ef6f` feat(EPMCDMETST-75162): add product lookup by id to service | `ProductService.getProductById(Long)` returns `Optional<Product>` via the inherited `productRepository.findById(id)`. No HTTP types in the service, no repository change. |
| T-2 | ✅ | `8d5b39d` feat(EPMCDMETST-75162): add GET /api/products/{id} endpoint | `@GetMapping("{id}") getProductById(@PathVariable Long id)` returns the `Product` entity, or throws `ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found")`. No new imports, no config change, no `@ControllerAdvice`. |
| T-3 | ✅ | `c2b7354` test(EPMCDMETST-75162): cover ProductService.getProductById present and empty | Two Mockito tests added to `ProductServiceTest` (present, empty). The four existing tests are unchanged. |
| T-4 | ✅ | `6383022` test(EPMCDMETST-75162): add product detail endpoint tests | New `controller/ProductDetailTest` (`@SpringBootTest` + MockMvc, `@DirtiesContext(AFTER_CLASS)`, test-owned data). It covers 200 with all fields and a single-object body, 404 for `999999`/`0`/`-1` with reason "Product not found", 400 for `abc`/`1.5`/Long overflow, 400 for `/api/products/category`, and the category-path shadowing guard. |
| T-5 | ✅ (optional, done) | `ab7639d` test(EPMCDMETST-75162): pin trailing-slash routing for products path | `GET /api/products/` returns 404 (it is not routed to `{id}`). |
| T-6 | ✅ | (no file changes) | Verification results are below. |

## Files changed (`git diff --stat d5d601e HEAD`)

| File | Change |
|---|---|
| `ecom-project/src/main/java/org/ecom/productcatalog/service/ProductService.java` | +5 |
| `ecom-project/src/main/java/org/ecom/productcatalog/controller/ProductController.java` | +6 |
| `ecom-project/src/test/java/org/ecom/productcatalog/service/ProductServiceTest.java` | +20 |
| `ecom-project/src/test/java/org/ecom/productcatalog/controller/ProductDetailTest.java` | +121 (new) |

Scope check: the diff matches the plan. There are no changes under `ecom-front/`, none to `pom.xml`, none to `application.properties`, none to `ProductControllerIT`, and no protected paths. Apart from these notes, only the four planned files changed.

## New unit tests (actual results, from `target/surefire-reports/`)

| Class | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| `controller.ProductDetailTest` (new) | 6 | 0 | 0 | 0 |
| `service.ProductServiceTest` (4 existing + 2 new) | 6 | 0 | 0 | 0 |

New tests: 8 (6 in `ProductDetailTest`, 2 in `ProductServiceTest`). All 8 pass.

## Full suite vs. baseline (`.\mvnw.cmd clean verify`, step 5(c))

| Metric | Baseline | After | Delta |
|---|---|---|---|
| Result | BUILD SUCCESS | BUILD SUCCESS (exit 0) | – |
| Tests run | 29 | 37 | +8 |
| Failures | 0 | 0 | 0 |
| Errors | 0 | 0 | 0 |
| Skipped | 0 | 0 | 0 |

Per class (after): `DataSeederTest` 2, `ProductDetailTest` 6, `ProductPaginationSeededIntegrationTest` 4, `ProductPaginationTest` 16, `PagedResponseTest` 2, `EcomProjectApplicationTests` 1, `ProductServiceTest` 6. `ProductControllerIT` is still not run, as in the baseline.

**New failures vs. baseline: 0.**

### Coverage (`ecom-project/target/site/jacoco/jacoco.csv`)

| Counter | Baseline | After |
|---|---|---|
| Instructions | 784 / 837 (93.67%) | 803 / 856 (93.81%) |
| Branches | 10 / 10 (100%) | 10 / 10 (100%) |
| Lines | 105 / 127 (82.68%) | 108 / 130 (83.08%) |
| Methods | 34 / 41 (82.93%) | 37 / 44 (84.09%) |

Line coverage is 83.08% with 22 lines uncovered. That is below the 85% threshold in `pipeline-config.md`, and the baseline was already below it (82.68%). The uncovered lines are the same pre-existing gaps (`Product` and `Category` accessors, `EcomProjectApplication.main`). All the new code is covered. **This is an open item for the tester stage (stage 7). It is not fixed here.**

## Build and app-start verification

| Check | Result |
|---|---|
| `.\mvnw.cmd clean verify` (`ecom-project/`) | exit 0, BUILD SUCCESS, 37 tests, 0 failures, 0 errors, 0 skipped |
| `npm run build` (`ecom-front/ecom-catalog-react/`) | exit 0, `vite build`: 38 modules transformed, built in 834ms (same as baseline; no frontend change) |
| `npm test` / `npm run lint` | not re-run. No frontend file changed, so the baseline failures above (2 failing vitest tests, 6 lint errors) remain unchanged and out of scope |
| `.\mvnw.cmd spring-boot:run` | Log: `Started EcomProjectApplication in 4.692 seconds`, listening on :8080 |

Smoke test against the running app (real responses, seeded H2 data):

| Request | Status | Body (abridged) |
|---|---|---|
| `GET /api/products/1` | 200 | `{"id":1,"name":"Smart phone","description":"Latest model samsung smart phone.","imageUrl":"https://placehold.co/600x400","price":599.99,"category":{"id":1,"name":"Electronics"}}` |
| `GET /api/products/999999` | 404 | `{"timestamp":"...","status":404,"error":"Not Found","path":"/api/products/999999"}` (no `message`, as expected under D-2) |
| `GET /api/products/abc` | 400 | `{"timestamp":"...","status":400,"error":"Bad Request","path":"/api/products/abc"}` |
| `GET /api/products/category/1` | 200 | JSON array (`[{"id":1,...},{"id":2,...},{"id":5,...}...]`) |

Note: the automated attempt to stop the started backend process (PID 16844) was blocked by the tool permission policy. The process has to be stopped manually.

## Deviations from the plan

None. T-5 (optional) was implemented.

## New dependencies

None. There are no `pom.xml` or `package.json` changes.

## Known limitations carried forward

- `GET /api/products/category` (no id) now returns 400 instead of 404, because it matches `{id}` and `"category"` is not a valid Long. This is an accepted change (D-3) and is pinned by `ProductDetailTest.categoryPathWithoutIdReturns400`.
- AC-7 is verified at contract level only. The frontend is not wired to a route (D-1), so a follow-up Story is needed for routing and an e2e test.
- The 404 body does not include the "Product not found" message unless `server.error.include-message=always` is set (D-2). The status code is the contract.
- Pre-existing frontend failures are unchanged: 2 vitest failures in `src/api/productsApi.test.js` (`vi is not defined`) and 6 lint errors. They are out of scope.
- `ProductDetail.jsx` hardcodes `http://localhost:8080` instead of using a configurable base URL. This is out of scope (follow-up Story).
