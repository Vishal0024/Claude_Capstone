# Implementation Plan: EPMCDMETST-75162

Story: "As a shopper, I can view a product details page so that I can see full information before purchasing" (https://jiraeu.epam.com/browse/EPMCDMETST-75162).

Inputs (all committed on `feature/EPMCDMETST-75162`):

- `requirements.md` including the stage-1 amendment (commit `0b5e6e0`): AC-7 is "contract verified", FR-10 is clarified, the frontend is out of scope.
- `architecture.md` (commit `ab3dc53`, including section 14 "Changes after design review").
- `design-review.md` (commit `34287d6`, verdict APPROVED WITH CHANGES): D-1 to D-7 agreed, D-1b rejected.

Tasks are derived from `architecture.md` only. Nothing outside it is planned. No production code is written in this step.

All backend paths below are relative to `ecom-project/`. Main sources are under `src/main/java/org/ecom/productcatalog/`, test sources under `src/test/java/org/ecom/productcatalog/`.

## Frontend: no tasks planned

The frontend (`ecom-front/ecom-catalog-react/`) is out of scope (decision D-1; D-1b rejected; requirements stage-1 amendment, FR-10). `ProductDetail.jsx` already calls `GET http://localhost:8080/api/products/${id}` and reads only fields the new response contains, so the backend change alone meets the contract. There is therefore no frontend task, no frontend test and no frontend file change (`ProductDetail.jsx`, `productsApi.js`, `package.json` stay untouched; no new dependency). Wiring (`react-router-dom` dependency, routing, a catalog link, an e2e test, use of `BASE_URL`) belongs to a follow-up Story and is not planned here.

## Task Summary

| Task | Priority | Layer | Title | Depends on |
|---|---|---|---|---|
| T-1 | P1 | Backend (`ecom-project/`) | Add `ProductService.getProductById(Long)` | none |
| T-2 | P1 | Backend (`ecom-project/`) | Add `GET /api/products/{id}` to `ProductController` | T-1 |
| T-3 | P1 | Backend tests (`ecom-project/`) | Extend `ProductServiceTest` for `getProductById` | T-1 |
| T-4 | P1 | Backend tests (`ecom-project/`) | Create `controller/ProductDetailTest` (MockMvc) | T-2 |
| T-5 | P3 (optional) | Backend tests (`ecom-project/`) | Trailing-slash routing test in `ProductDetailTest` | T-4 |
| T-6 | P1 | Backend build / verification (`ecom-project/`) | Run `clean verify`, check JaCoCo 85% and scope | T-3, T-4 (and T-5 if done) |

Frontend tasks: none (see above).

Order is topological, then by priority: T-1, then T-2 and T-3 (both need only T-1; T-2 first because T-4 needs it), then T-4, T-5, T-6.

## Tasks

### T-1 (P1): Service lookup

- **Layer**: Backend, service.
- **Files to change**: `src/main/java/org/ecom/productcatalog/service/ProductService.java`.
- **What to do**: add `import java.util.Optional;` and the method
  `public Optional<Product> getProductById(Long id)` returning `productRepository.findById(id)`. HTTP-free (no `ResponseStatusException` in the service). No change to `ProductRepository`: the inherited `JpaRepository.findById` is used. Keep the existing field injection style (`@Autowired public ProductRepository productRepository`).
- **Unit tests needed**: covered by T-3.
- **Traceability**: FR-1, FR-2, FR-4, NFR-2, NFR-3, NFR-5; architecture sections 3, 4, 6.1.
- **Depends on**: none.
- **Effort**: S.

### T-2 (P1): Controller endpoint

- **Layer**: Backend, controller.
- **Files to change**: `src/main/java/org/ecom/productcatalog/controller/ProductController.java`.
- **What to do**: add after `getProductByCategory`:

  ```java
  @GetMapping("{id}")
  public Product getProductById(@PathVariable Long id){
      return productService.getProductById(id)
              .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
  }
  ```

  Rules: mapping `"{id}"` without a leading slash (same style as `"category/{categoryId}"`); `@PathVariable Long id` (not `String`, no manual parsing, no regex such as `{id:\d+}`); return the `Product` entity unwrapped (no `PagedResponse`, no list, no new DTO). No `@ControllerAdvice`, no custom exception, no change to `application.properties` (do not add `server.error.include-message`). The existing imports (`HttpStatus`, `ResponseStatusException`, `org.springframework.web.bind.annotation.*`) already cover the new code. The class-level `@CrossOrigin` already covers the new method.
- **Unit tests needed**: covered by T-4 (and T-5).
- **Traceability**: FR-1, FR-2, FR-3, FR-4, FR-5, FR-6, FR-7, FR-8, FR-9, FR-10, NFR-1, NFR-2, NFR-3; AC-1 to AC-6; architecture sections 5, 6.1, 7, 9; decisions D-2, D-3, D-7.
- **Depends on**: T-1 (calls `productService.getProductById`).
- **Effort**: S.

### T-3 (P1): `ProductServiceTest` additions

- **Layer**: Backend, unit test (Mockito, no Spring context).
- **Files to change**: `src/test/java/org/ecom/productcatalog/service/ProductServiceTest.java` (existing class; add two methods, keep the four existing tests unchanged). Needs `import java.util.Optional;` and `assertEquals`/`assertSame`/`assertTrue` as required (some already imported).
- **What to do** (use the existing `repo` mock and `service` fixture):
  1. `getProductByIdReturnsProductWhenPresent`: `when(repo.findById(5L)).thenReturn(Optional.of(product))`; assert the returned `Optional` is present and `assertSame(product, result.get())`; `verify(repo).findById(5L)`.
  2. `getProductByIdReturnsEmptyWhenAbsent`: `when(repo.findById(999999L)).thenReturn(Optional.empty())`; assert `result.isEmpty()`.
- **Unit tests needed**: this task is the unit test (service present and empty cases of architecture section 10).
- **Traceability**: FR-2, FR-5 (service side), NFR-4; D-4.
- **Depends on**: T-1.
- **Effort**: S.

### T-4 (P1): `ProductDetailTest` (MockMvc, surefire-run)

- **Layer**: Backend, integration test through MockMvc.
- **Files to create**: `src/test/java/org/ecom/productcatalog/controller/ProductDetailTest.java`. The class name must end in `Test` so the default surefire pattern runs it (NFR-4). Do NOT use or modify `ProductControllerIT` (bug EPMCDMETST-68366, out of scope).
- **Structure** (D-4; same pattern as `ProductPaginationTest`):
  - Annotations: `@SpringBootTest`, `@AutoConfigureMockMvc`, `@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)` (shared named in-memory H2; `DataSeeder` re-seeds on each new context).
  - Autowire `MockMvc`, `ProductRepository`, `CategoryRepository`.
  - `@BeforeEach`: `productRepository.deleteAll()` then `categoryRepository.deleteAll()`, then create a test-owned `Category` and a test-owned `Product` (name, description, imageUrl, price, category) via the repositories and keep the ids returned by `save` in fields (`savedProductId`, `savedCategoryId`). No hardcoded seed ids; never use ids from `DataSeeder`.
  - Error assertions (D-2): MockMvc does not dispatch to the error controller, so assert only the HTTP status and, for 404, `result.getResolvedException()` is a `ResponseStatusException` with `getReason()` equal to "Product not found". Do not assert `$.message` and do not set `server.error.include-message`.
- **Test cases** (architecture section 10 case list; one `@Test` per numbered item, loops over the listed values allowed):
  1. 200 for the saved product id: `jsonPath("$.id")` equals the requested id; assert every field `ProductDetail.jsx` reads: `imageUrl`, `name`, `description`, `price`, `category.name`; also assert the body is a single object (not an array, no `items` envelope). (AC-1, AC-7 "contract verified", FR-2, FR-3, FR-4, FR-10)
  2. 404 for `999999`, `0` and `-1`; resolved exception is `ResponseStatusException` with reason "Product not found". (AC-2, AC-4, FR-5)
  3. 400 for `abc`, `1.5` and `99999999999999999999` (Long overflow); controller never reached. (AC-3, AC-5, FR-6)
  4. 400 for `/api/products/category` with no id (pins the accepted 404 to 400 change, D-3).
  5. Shadowing guard: `/api/products/category/{savedCategoryId}` returns 200 and a JSON array that contains the saved product id (so it is routed to the category handler and not to `{id}`). (FR-9, AC-6)
- **No duplication**: do not add tests for the list endpoint, `GET /api/categories`, array count or pagination; `ProductPaginationTest.categoryEndpointStillBareArray`, `categoriesEndpointUnchanged` and `defaultsApply` already cover those. Case 5 checks routing only (product id present in the category list), not the list shape or count.
- **Unit tests needed**: this task is the test deliverable for FR-1 to FR-10 at the HTTP level.
- **Traceability**: FR-1 to FR-10, NFR-4; AC-1 to AC-7 (AC-7 as restated); D-1, D-2, D-3, D-4, D-7.
- **Depends on**: T-2 (and transitively T-1).
- **Effort**: M.

### T-5 (P3, optional): Trailing-slash routing test

- **Layer**: Backend, integration test.
- **Files to change**: `src/test/java/org/ecom/productcatalog/controller/ProductDetailTest.java` (add one method).
- **What to do**: one test showing `GET /api/products/` is not routed to the new handler (Spring 6 does not match trailing slashes; expected status is 404, not 200 and not 400). Architecture section 10 marks this as optional and low value (F-7). If skipped, record "T-5 skipped" in `test-report.md`; it is not required for Gate 4.
- **Traceability**: FR-9, architecture sections 6.1 and 10 (optional item).
- **Depends on**: T-4.
- **Effort**: S.

### T-6 (P1): Build, test and coverage verification

- **Layer**: Backend build and verification (no file changes).
- **Files**: none changed. The report is written later by the test stage (`test-report.md`), not in this step.
- **What to do**: see "Verification Outline" below.
- **Traceability**: NFR-4, pipeline rule 9 (85% coverage), AC-1 to AC-7.
- **Depends on**: T-3, T-4 (and T-5 if implemented).
- **Effort**: S.

## Dependency Graph and Critical Path

```
T-1 --> T-2 --> T-4 --> T-5 (optional) --> T-6
  \                \_______________________/
   \--> T-3 -------------------------------> T-6
```

Edges: T-2 needs T-1; T-3 needs T-1; T-4 needs T-2; T-5 needs T-4; T-6 needs T-3 and T-4 (and T-5 when done).

The graph is acyclic: every edge goes from a lower to a higher task number, so a topological order exists (T-1, T-2, T-3, T-4, T-5, T-6).

Critical path: T-1 -> T-2 -> T-4 -> T-6 (T-1 service, T-2 controller, T-4 `ProductDetailTest`, T-6 verification). T-3 runs in parallel with T-2 and T-4; T-5 is optional.

## Blocked Tasks

| Task | Blocked until | Why |
|---|---|---|
| T-2 | T-1 done | The controller calls `ProductService.getProductById`, which does not exist yet; the code would not compile. |
| T-3 | T-1 done | The test calls `service.getProductById`; the method must exist. |
| T-4 | T-2 done | The MockMvc tests need the `{id}` mapping to exist (without it every case would return 404 or 405 and the 400 cases would not behave as specified). Transitively needs T-1. |
| T-5 | T-4 done | Adds a method to the class T-4 creates. |
| T-6 | T-3 and T-4 done (T-5 if implemented) | Verification runs the complete test set; running earlier gives a misleading coverage figure. |

Blocked tasks: 5 (T-2, T-3, T-4, T-5, T-6). Not blocked: T-1.

## Test Tasks for Step 5 (summary)

| Test class | Task | Kind | New / extend | Cases |
|---|---|---|---|---|
| `service/ProductServiceTest` | T-3 | Unit (Mockito) | Extend | present, empty |
| `controller/ProductDetailTest` | T-4 | `@SpringBootTest` + MockMvc | New | 200 with fields, 404 x3, 400 x3, 400 `/category`, category shadowing guard |
| `controller/ProductDetailTest` | T-5 | `@SpringBootTest` + MockMvc | Extend (optional) | `/api/products/` not routed to `{id}` |

Not used: `ProductControllerIT` (not run by surefire; bug EPMCDMETST-68366, out of scope). No frontend tests (frontend out of scope).

## Verification Outline (Step 7)

Commands (PowerShell, from `ecom-project/`):

```powershell
cd ecom-project
.\mvnw.cmd clean verify
```

On Linux/macOS the equivalent is `./mvnw clean verify`. If Maven fails with `ETIMEDOUT`-type network errors, report the exact error; do not work around it silently.

Checks:

1. `.\mvnw.cmd clean verify` exits 0. Confirm in `target/surefire-reports/` that `ProductDetailTest` and `ProductServiceTest` were actually executed (test counts match: `ProductDetailTest` runs, `ProductControllerIT` does not). Existing tests (`ProductPaginationTest`, `ProductPaginationSeededIntegrationTest`, `DataSeederTest`, `PagedResponseTest`, `EcomProjectApplicationTests`) still pass; report any failure verbatim and do not weaken or delete tests.
2. Coverage: JaCoCo only runs `prepare-agent` and `report`, so the build never fails on low coverage. The tester agent reads `ecom-project/target/site/jacoco/` and compares with the 85% threshold in `.claude/pipeline/pipeline-config.md`. Report the actual figure; the baseline is not known at planning time and is not assumed.
3. Acceptance criteria mapping: AC-1 to AC-5 by `ProductDetailTest` cases 1 to 3; AC-6 by case 5 plus the existing `ProductPaginationTest` tests; AC-7 as restated ("contract verified" by `ProductDetailTest` case 1 and 2; end-to-end rendering not demonstrable in this Story).
4. Optional manual smoke (not a substitute for the automated tests): `.\mvnw.cmd spring-boot:run`, then `Invoke-WebRequest http://localhost:8080/api/products/1` (200), `.../999999` (404), `.../abc` (400). The 404 body will not contain "Product not found" unless the local-dev property is enabled; the status code is the contract (D-2).
5. Scope check: `git diff --stat master...HEAD` shows only `ProductService.java`, `ProductController.java`, `ProductServiceTest.java`, `ProductDetailTest.java` and `docs/sdlc/EPMCDMETST-75162/`; nothing under `ecom-front/`, no `pom.xml` change (no new dependency), no `application.properties` change.

## Notes carried into later stages

- PR Known Limitations must list: `GET /api/products/category` (no id) changes from 404 to 400 (D-3); AC-7 is verified at contract level only and a follow-up Story is needed for the frontend wiring (D-1); 404 body `message` is not rendered unless `server.error.include-message=always` is set (D-2).
- Open human action D-5 (not a code task): decide the authoritative Epic (EPMCDMETST-67215 per Epic Link vs EPMCDMETST-75137 per "is a story of") before the PR / Jira-link step (requirements OI-1).
- Root `CLAUDE.md` already lists `GET /api/products/{id}`; no documentation change is needed (D-6).

## Definition of Done

- [ ] T-1, T-2, T-3, T-4 and T-6 complete (T-5 complete or recorded as skipped).
- [ ] `ProductService.getProductById(Long)` returns `Optional<Product>`; `ProductController` has `@GetMapping("{id}") getProductById(@PathVariable Long id)` throwing `ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found")` when empty.
- [ ] `ProductDetailTest` runs under surefire and covers all five case groups; `ProductServiceTest` covers present and empty; no duplicated existing tests; `ProductControllerIT` untouched.
- [ ] `.\mvnw.cmd clean verify` passes; JaCoCo coverage read from `target/site/jacoco/` is at least 85%, or the actual figure and gap are reported honestly.
- [ ] No frontend file changed, no new dependency, no config change, no protected path touched, no secrets.
- [ ] Commits use `<type>(EPMCDMETST-75162): <summary>` on `feature/EPMCDMETST-75162`; nothing committed to `main`/`master`; nothing merged.
- [ ] AC-1 to AC-6 verified by tests; AC-7 recorded as "contract verified".
