# EPMCDMETST-75162 – Implementation Notes

Branch: `feature/EPMCDMETST-75162` (baseline taken at commit `9a85f16`, clean tree, before any code change).
Status: Step 5(a) baseline recorded. Tasks, changed files, new-test results and regression comparison are added in step 5(c).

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
