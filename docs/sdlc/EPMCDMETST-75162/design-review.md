# Design Review: EPMCDMETST-75162

Reviewed: `architecture.md` (commit 89f9f5e) against `requirements.md` (commit 5fdb359) and the code in `ecom-project/` and `ecom-front/ecom-catalog-react/`. Reviewer mode: `review`; agreed decisions recorded in mode `record` (see "Agreed design decisions" below; updated architecture commit `ab3dc53`).

Scope of the check: requirement coverage, fit with existing Spring layers and conventions, backend-vs-frontend placement, backward compatibility, and testability. Nothing in `architecture.md` or the code was modified.

## Summary

The core design is sound and minimal: one `@GetMapping("{id}")` in `ProductController`, one `Optional<Product> getProductById(Long)` in `ProductService`, reuse of inherited `findById`, 404 via `ResponseStatusException`, 400 via Spring's `Long` type-mismatch. Placement of logic (backend only) is correct and matches existing layering. The review found no blocker. It found two MAJOR issues (an acceptance criterion the design cannot satisfy, and an incorrect claim about the error body) and several MINOR clarifications.

Verified against the code:

- `ProductController` has only `@GetMapping` (paged list) and `@GetMapping("category/{categoryId}")`; `{id}` is a new single-segment mapping, so it cannot shadow the two-segment category mapping (FR-9 holds). Class-level `@CrossOrigin("http://localhost:5173")` covers the new method.
- `Product.category` is `@ManyToOne` (default EAGER, `nullable=false`); `Category.products` is `@JsonIgnore`. No serialisation cycle, same JSON as list items (FR-3 holds).
- `pom.xml` contains no surefire or failsafe configuration, so `*IT` classes (`ProductControllerIT`) are not run by default and `*Test` classes are (NFR-4 premise holds).
- The only file under `ecom-project/src/main/resources/` is `application.properties`. It does NOT contain `server.error.include-message` (see F-2).
- `ProductDetail.jsx` imports `react-router-dom`; `package.json` has no such dependency; `main.jsx` renders only `<App />`; `App.jsx` and `ProductList.jsx` have no link to a product page; no test imports `ProductDetail`. Nothing in the frontend (including `tests/*.spec.js` and `productsApi.js`) calls `/api/products/category` without an id.

## Findings

| ID | Severity | Area | Risk or gap | Recommendation |
|---|---|---|---|---|
| F-1 | MAJOR | Requirement coverage / frontend scope (AC-7, FR-10, R1, section 11) | Requirements are internally inconsistent: AC-7 says "with the backend running, `ProductDetail.jsx` renders the product", but "Out of Scope" forbids any frontend change and FR-10 says none is required. AC-7 cannot be met without a frontend change: `react-router-dom` is missing from `package.json` (any bundle that includes the file fails to resolve the import), and nothing mounts, routes to, or links to `ProductDetail`. The architecture flags this (R1) but leaves AC-7 as an unmet acceptance criterion with no agreed resolution, so Gate 5/6 verification would be ambiguous. Note `npm run build` and `npm run lint` do not currently fail only because nothing imports the file. | Decide at stage 1 / Gate 2. Recommended: keep the frontend out of scope, restate AC-7 as "contract verified" (backend returns every field `ProductDetail.jsx` reads and 404 for unknown ids; asserted in `ProductDetailTest`), record AC-7 as not demonstrable end to end, and raise a follow-up Story for router wiring (add `react-router-dom`, routes, a link from `ProductList`, e2e). Alternative (widen scope: add dependency, `BrowserRouter`, route, link, Playwright test) touches the existing catalog UI and needs a dependency justification and `npm audit` per pipeline rules. |
| F-2 | MAJOR | Error body / FR-7 / test design | `architecture.md` (5.2, 6.1, 7) states the 404 body contains `message: "Product not found"` and attributes this to `server.error.include-message=always`. That property is not set in this repository's `application.properties` (it appears only in docs). With Spring Boot 3.4.4 defaults the `message` field is not exposed (blank), so the runtime 404 body will not contain the text. Also, MockMvc does not dispatch to the error controller, so a `@SpringBootTest`+`MockMvc` test sees only the status, never the error JSON; the existing `ProductControllerIT` asserts `$.message` but never runs. As written, FR-7's "404 message shall be 'Product not found'" is unverifiable by the planned tests and unreliable at runtime. | Correct the architecture text: clients (and tests) key off the status code; the message is set on the exception (`ResponseStatusException` reason) but is only rendered if the local-dev property is enabled. Tests should assert status and `result.getResolvedException()` is a `ResponseStatusException` with reason "Product not found". Do not add the property (config change, out of scope, contradicts NFR-3). If a body assertion is wanted, it needs a real-server test with the property set in the test only, which is not recommended. |
| F-3 | MINOR | Backward compatibility / R2 | `GET /api/products/category` (no id) changes from 404 (no handler) to 400 (`"category"` bound to `Long`). Verified: no caller in the repo (backend tests, `productsApi.js`, Playwright specs). It is a direct consequence of FR-6. Alternatives are worse: a regex constraint such as `{id:\d+}` would turn `abc` into 404 and break FR-6/AC-3; a dedicated handler for the literal `category` is unrequested code. Not marked a regression, but it is currently only "documented" and not pinned by a test, so it could change silently. | Accept the behaviour change. Pin it with one explicit test (`/api/products/category` returns 400) and mention it under Known Limitations in the PR. |
| F-4 | MINOR | Test design / isolation (section 10, NFR-4) | Tests run against a shared named in-memory H2 (`jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1`) and `DataSeeder` re-seeds on every new Spring context. Existing sibling tests use `@DirtiesContext(AFTER_CLASS)` and `deleteAll()` in `@BeforeEach`. The architecture says "same pattern as `ProductPaginationTest`" but does not state `@DirtiesContext`, nor that ids must come from the saved entities. A test that hardcodes seed ids, or leaves data behind in a cached context, can make `DataSeederTest` and the pagination tests order-dependent. Also, the "regression check" for the list and category endpoints duplicates tests that already exist (`ProductPaginationTest.categoryEndpointStillBareArray`, `categoriesEndpointUnchanged`, `defaultsApply`). | Specify in the test design: `@DirtiesContext(AFTER_CLASS)`; create category and product in `@BeforeEach` and use the returned saved ids; no seed ids; do not re-test list/category behaviour already covered, add only the new cases. Cases: 200 with all fields and id equal to request (assert the fields `ProductDetail.jsx` reads: `imageUrl`, `name`, `description`, `price`, `category.name`), 404 for `999999`, `0`, `-1`, 400 for `abc`, `1.5`, `99999999999999999999`, 400 for `/api/products/category`, and that `/api/products/category/{id}` still returns the category list (shadowing guard). Service tests: present and empty `Optional`. |
| F-5 | MINOR | Traceability / OI-1 | Epic ambiguity: Jira Epic Link is EPMCDMETST-67215 but the "is a story of" link points to Epic EPMCDMETST-75137. No design impact; it only matters for Jira linking and traceability at the PR stage. This reviewer has no Jira access in this step and did not verify either value. | Human decides which Epic is authoritative before the PR/Jira-link step. Until then use only the Story id EPMCDMETST-75162 in branch, commits, PR title (already the case). No change to `architecture.md`. |
| F-6 | MINOR | Documentation (R5) | Requirements and architecture say the root `CLAUDE.md` "wrongly" lists `GET /api/products/{id}` (404 unknown id, 400 non-numeric id). That text describes exactly the behaviour this Story delivers, so it becomes accurate on merge; no documentation fix is needed. Separately, `ProductDetail.jsx` hardcodes `http://localhost:8080` instead of the `BASE_URL` used in `productsApi.js` (informational, for the follow-up frontend Story). | Treat R5 as resolved by this Story; reword R5 in the architecture. Note the hardcoded URL in the follow-up Story. |
| F-7 | MINOR | Conventions / confirmation | Controller 404 via `ResponseStatusException`, service returning `Optional<Product>` and HTTP-free, no `@ControllerAdvice`, field injection, `"{id}"` mapping without leading slash, test placement in `ProductDetailTest` plus `ProductServiceTest` (not `ProductControllerIT`) all fit existing conventions and NFR-2/NFR-4. Primitive/`Long` choice matches `category/{categoryId}`. `-parameters` is provided by the Boot parent, as for the existing `@PathVariable`. Trailing-slash claim (`/api/products/` unaffected) is correct for Spring 6 but is not covered by a test. | No change needed. Optionally add one test that `/api/products/` is not routed to the new handler (low value). |

No BLOCKER findings.

## Proposed design decisions

Recommendation column is the reviewer's suggestion to accept or reject; the user chooses.

| ID | Decision | Resolves | Severity | Recommended | Changes `architecture.md`? |
|---|---|---|---|---|---|
| D-1 | Keep the frontend out of scope. Restate AC-7 as "contract verified" (every field and status `ProductDetail.jsx` consumes is asserted in `ProductDetailTest`), record that end-to-end rendering is not demonstrable in this Story, and open a follow-up Story for `react-router-dom` dependency, routing, link from the catalog and an e2e test. The requirements wording of AC-7/FR-10 needs a stage-1 amendment. Alternative D-1b (widen scope to do the wiring now) is the user's option if a demonstrable page is required. | F-1 | MAJOR | Accept D-1; reject D-1b | Yes (section 11, R1, traceability FR-10; plus a stage-1 note in `requirements.md`) |
| D-2 | Correct the error-body claims: the 404/400 contract is the status code; the 404 reason "Product not found" lives on the `ResponseStatusException` and is rendered only when `server.error.include-message=always` is enabled, which `application.properties` does not set. Tests assert status and the resolved exception reason, not a JSON `$.message`. Do not add the property. | F-2 | MAJOR | Accept | Yes (sections 5.2, 6.1, 7, 9, R4, test design) |
| D-3 | Accept the `GET /api/products/category` 404 to 400 change; pin it with one test; list it under Known Limitations in the PR. No regex constraint and no special handler. | F-3 | MINOR | Accept | Yes (R2 status becomes "accepted", plus the test case) |
| D-4 | Tighten the test design: `@DirtiesContext(AFTER_CLASS)`, test-owned data and saved ids, no seed ids, no duplication of existing list/category tests, add the explicit case list from F-4. | F-4 | MINOR | Accept | Yes (section 10) |
| D-5 | Epic ambiguity (OI-1) is a human traceability decision, not a design one; confirm the authoritative Epic before the PR/Jira-link step. | F-5 | MINOR | Accept (human action) | No |
| D-6 | Treat the root `CLAUDE.md` API line as correct after merge; no doc change; reword R5. Record the hardcoded URL in `ProductDetail.jsx` for the follow-up Story. | F-6 | MINOR | Accept | Yes (R5 wording only) |
| D-7 | Confirm the core design and test placement as is: controller-thrown `ResponseStatusException`, `Optional` service, no `@ControllerAdvice`, `ProductDetailTest` + `ProductServiceTest`, not `ProductControllerIT`. | F-7 | MINOR | Accept | No |

## Traceability

| Requirement | Design element (architecture.md) | Review result |
|---|---|---|
| FR-1 | `@GetMapping("{id}")` in `ProductController` | Covered |
| FR-2 | Unwrapped `Product`, flow 5.1 | Covered |
| FR-3, FR-4 | `Product` serialised unchanged; `findById` | Covered (verified entity and `@JsonIgnore`) |
| FR-5 | `orElseThrow(ResponseStatusException(NOT_FOUND, ...))` | Covered for status; message text not reliably in body (F-2, D-2) |
| FR-6 | `@PathVariable Long id`; Spring type mismatch | Covered |
| FR-7 | Spring default error JSON | Partially covered: message rendering not guaranteed (F-2, D-2) |
| FR-8 | GET only, no auth | Covered |
| FR-9 | Single vs two segment mappings; tests | Covered; `/category` no-id change accepted and pinned (F-3, D-3) |
| FR-10 | Contract matches `ProductDetail.jsx` | Contract covered; reachability gap (F-1, D-1) |
| NFR-1 | No change to entities, DTOs, `productsApi.js` | Covered |
| NFR-2 | Existing style | Covered (F-7) |
| NFR-3 | `Long` binding, JPA, no dependency | Covered |
| NFR-4 | `ProductDetailTest`, `ProductServiceTest` | Covered; isolation details added (F-4, D-4) |
| NFR-5 | Primary-key lookup | Covered |
| NFR-6 | Controller, service, tests only | Covered |
| AC-1 | Success test | Covered |
| AC-2, AC-4 | 404 tests (`999999`, `0`, `-1`) | Covered |
| AC-3, AC-5 | 400 tests (`abc`, `1.5`, overflow) | Covered |
| AC-6 | Existing endpoints unchanged | Covered; existing tests already pin list and category (F-4) |
| AC-7 | Section 11 / R1 | NOT satisfiable end to end; needs decision D-1 (F-1) |
| OI-1 | n/a | Human decision (F-5, D-5) |
| OI-2 | `KNOWN-ISSUES.md` absent | Noted, no design impact |

## Agreed design decisions

The user replied "accept recommended" to the proposed decisions: D-1 (not D-1b), D-2, D-3, D-4, D-5, D-6 and D-7 are accepted, all as proposed (none modified). The architect applied them in commit `ab3dc53` (`architecture.md`, new section 14 "Changes after design review"). This reviewer checked section 14 and the affected sections against the decisions; `architecture.md` was not edited by this reviewer.

| Decision | Agreed as | Status | Applied in commit | Verification of `architecture.md` |
|---|---|---|---|---|
| D-1 | As proposed (D-1b rejected) | Agreed, applied to architecture; the stage-1 amendment of `requirements.md` (AC-7, FR-10) is recorded in a separate commit (see below) | `ab3dc53` | Section 3 (Frontend), section 11, R1 and traceability FR-10 state the frontend stays out of scope, AC-7 is "contract verified" by `ProductDetailTest`, end-to-end rendering is not demonstrable, and a follow-up Story is needed. Matches. |
| D-1b | Rejected (widen scope to wire the frontend now) | Rejected | n/a | Section 11 records D-1b as not chosen. Matches. |
| D-2 | As proposed | Agreed, applied | `ab3dc53` | Sections 4, 5.2, 6.1, 7, 9, 10, R4 and FR-7 traceability say the status code is the contract, `message` appears only if `server.error.include-message=always` is enabled, the property is not added, and tests assert status plus the resolved `ResponseStatusException` reason. Matches. |
| D-3 | As proposed | Agreed, applied | `ab3dc53` | Sections 6.1, 7, 10 (case 4) and R2 record `GET /api/products/category` 404 to 400 as accepted and pinned by a test; PR Known Limitations to list it. Matches. |
| D-4 | As proposed | Agreed, applied | `ab3dc53` | Section 10 has `@DirtiesContext(AFTER_CLASS)`, test-owned data and saved ids, no duplication of existing tests, and the explicit case list plus service cases. Matches. |
| D-5 | As proposed (human action) | Agreed; OPEN human action, no design change. The human must decide the authoritative Epic for OI-1 (EPMCDMETST-67215 per Epic Link vs EPMCDMETST-75137 per "is a story of" link) before the PR / Jira-link step. | `ab3dc53` (noted as n/a) | Section 14 records it as a human action with no architecture change. Matches. |
| D-6 | As proposed | Agreed, applied | `ab3dc53` | R5 reworded; hardcoded `localhost:8080` noted in section 11 (observation 3) for the follow-up Story. Matches. |
| D-7 | As proposed | Agreed, no change needed | `ab3dc53` (noted as n/a) | Section 14 confirms the core design and test placement. Matches. |

Cosmetic note (not a finding, no design impact): section 10 of `architecture.md` repeats the "Coverage: 85% threshold" bullet twice (lines 192 and 193). It may be tidied by the architect; it does not affect any decision.

Related artifact change: per D-1, a clearly labelled "Stage-1 amendment" note was added to `requirements.md` restating AC-7 as "contract verified" and clarifying FR-10. No other requirement text was changed.

## Verdict

APPROVED WITH CHANGES. No BLOCKER was raised. All agreed changes (D-1 to D-4, D-6, D-7) are applied in `architecture.md` (commit `ab3dc53`) and the D-1 stage-1 amendment is recorded in `requirements.md`. The design may proceed to implementation planning (Gate 3). One human action remains open and does not block planning: D-5, resolve the Epic ambiguity OI-1 before the PR / Jira-link step. Known limitation carried forward: AC-7 is verified at contract level only; the frontend follow-up Story is required for end-to-end rendering.
