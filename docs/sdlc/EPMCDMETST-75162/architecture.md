# Architecture & Design: EPMCDMETST-75162

Story: "As a shopper, I can view a product details page so that I can see full information before purchasing" (https://jiraeu.epam.com/browse/EPMCDMETST-75162).
Input: `docs/sdlc/EPMCDMETST-75162/requirements.md` (commit 5fdb359). `docs/KNOWN-ISSUES.md` does not exist in the repository (requirements OI-2).

## 1. Architecture Recommendation

Add a single read-only endpoint `GET /api/products/{id}` to the existing Spring Boot layers (controller, service, repository). Nothing else changes.

- **Where the logic lives**: backend only. A single-row lookup by primary key belongs in the backend (`ProductRepository.findById`). The frontend already contains the caller (`ProductDetail.jsx`) and only needs the endpoint to exist. There is no filtering, sorting or in-browser processing involved, so nothing is added to or moved in the React app.
- **Layering**: Controller owns HTTP concerns (path variable, 404 translation). Service owns the lookup and stays HTTP-free (returns `Optional<Product>`). Repository reuses the inherited `JpaRepository.findById`. No new repository method, no new entity, no new DTO.
- **Error mapping**: 404 is thrown in the controller with `ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found")`, matching the existing style (`getAllProducts` throws `ResponseStatusException` for 400). 400 for non-Long ids is produced by Spring MVC itself (`MethodArgumentTypeMismatchException`, resolved by the default `DefaultHandlerExceptionResolver`); no custom handler and no `@ControllerAdvice` is added (none exists today).
- **Response shape**: the `Product` entity serialised exactly as the list endpoint serialises each item (`id`, `name`, `description`, `imageUrl`, `price`, nested `category{id,name}`). `Category.products` is already `@JsonIgnore`, so there is no cycle.

## 2. Component Diagram

```
 Browser (React 19 / Vite, :5173)
   ProductDetail.jsx  --fetch GET http://localhost:8080/api/products/{id}-->  (existing caller, unchanged)
                                         |
                                         v
 +------------------------ Spring Boot (:8080) ---------------------------+
 |  ProductController   @RequestMapping("/api/products")                   |
 |    GET ""                      getAllProducts      (existing)           |
 |    GET "category/{categoryId}" getProductByCategory (existing)          |
 |    GET "{id}"                  getProductById      (NEW)                |
 |         | Long id  (type mismatch -> Spring 400)                        |
 |         v                                                               |
 |  ProductService                                                         |
 |    getProductById(Long) : Optional<Product>   (NEW)                     |
 |         |                                                               |
 |         v                                                               |
 |  ProductRepository extends JpaRepository<Product, Long>                 |
 |    findById(Long)  (inherited, no change)                               |
 |         |                                                               |
 |         v                                                               |
 |  H2 in-memory (Product -> Category, @ManyToOne eager), seeded by        |
 |  DataSeeder                                                             |
 +-------------------------------------------------------------------------+
```

## 3. EPMCDMETST-75162 Components & Responsibilities

### Backend (Spring layers)

| Layer | Class (path under `ecom-project/src/main/java/org/ecom/productcatalog/`) | Change | Responsibility |
|---|---|---|---|
| Controller | `controller/ProductController.java` | add method | Map `GET /api/products/{id}`; bind `id` as `Long`; call service; throw 404 when empty; return the `Product`. |
| Service | `service/ProductService.java` | add method | `getProductById(Long id)` returns `productRepository.findById(id)` as `Optional<Product>`. No HTTP types. |
| Repository | `repository/ProductRepository.java` | none | Inherited `findById` is used. |
| Entity | `Product.java`, `model/Category.java` | none | Serialisation shape unchanged (FR-3, NFR-1). |
| DTO | `dto/PagedResponse.java` | none | Not used: the single product is returned unwrapped (FR-2). |
| Exception handling | n/a | none | `ResponseStatusException` plus Spring defaults. |

### Frontend (React)

No change (D-1: frontend stays out of scope). `ecom-front/ecom-catalog-react/src/pages/ProductDetail.jsx` already calls `GET http://localhost:8080/api/products/${id}`, branches on `res.status === 404` ("Product not found" view), treats any other non-OK status as a generic error with Retry, and reads `imageUrl`, `name`, `description`, `price`, optional `category.name`. All of these are present in the new response, so the API contract FR-10 depends on is met by the backend change alone ("contract verified"; end-to-end rendering is not demonstrable in this Story). See "Verification of the frontend" (section 11) for the observations and the follow-up Story.

## 4. Technology Choices

| Decision | Choice | Reason | Rejected alternative |
|---|---|---|---|
| Lookup | `ProductRepository.findById` via service | Primary-key lookup, parameterised by JPA, no new query (NFR-3, NFR-5). | New derived/JPQL query: unnecessary code. |
| Not-found handling | `ResponseStatusException(NOT_FOUND, "Product not found")` in the controller | Matches existing controller style (FR-5, NFR-2); the status code is the contract and Spring renders its standard error JSON (FR-7); the reason text appears in the body only if `server.error.include-message=always` is enabled (see 5.2). | Custom `ProductNotFoundException` + `@ControllerAdvice`: new infrastructure not required by the Story. Throwing from the service: couples the service to HTTP. |
| Service return type | `Optional<Product>` | Lets the controller decide the HTTP translation; service stays reusable. | Returning `null`: error-prone. |
| Invalid id handling | `@PathVariable Long id` | Spring type-mismatch gives 400 for `abc`, `1.5` and Long overflow with no code (FR-6). | `String id` plus manual parsing: forbidden by FR-6. Primitive `long`: no benefit, `Long` matches `category/{categoryId}`. |
| Response type | `Product` entity directly | Same JSON as list items (FR-3); no new DTO per requirements. | New `ProductDetailDto`: out of scope. |
| Dependencies | none | Nothing in the requirements forces one. | n/a |

## 5. Data Flow

### 5.1 Success (200)

```
Client -> GET /api/products/5
  ProductController.getProductById(5L)
    -> ProductService.getProductById(5L)
      -> ProductRepository.findById(5L)  -> Optional.of(Product{id=5, ..., category})
    <- Optional present
  <- 200 OK, body = Product JSON
```

### 5.2 Unknown id (404)

```
Client -> GET /api/products/999999   (also 0, -1)
  ProductController.getProductById(999999L)
    -> ProductService.getProductById -> ProductRepository.findById -> Optional.empty()
    -> throw ResponseStatusException(404, "Product not found")
  <- 404, Spring default error JSON { timestamp, status:404, error:"Not Found", path }
```

The contract is the status code. The text "Product not found" is the reason on the `ResponseStatusException`; it is rendered in the body as `message` only when `server.error.include-message=always` is enabled. `application.properties` in this repository does not set that property, and this design does not add it (config change, out of scope, contradicts NFR-3). Clients key off the status, as `ProductDetail.jsx` does.

### 5.3 Invalid id (400)

```
Client -> GET /api/products/abc   (also 1.5, 99999999999999999999)
  Spring MVC argument resolution fails: MethodArgumentTypeMismatchException
  (controller method and service are never invoked)
  <- 400, Spring error JSON { status:400, error:"Bad Request", ... }
```

## 6. Low-Level Design

### 6.1 Backend

`ProductController` (add after `getProductByCategory`):

```java
@GetMapping("{id}")
public Product getProductById(@PathVariable Long id){
    return productService.getProductById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
}
```

`ProductService` (add; needs `import java.util.Optional;`):

```java
public Optional<Product> getProductById(Long id){
    return productRepository.findById(id);
}
```

- Mapping style: `"{id}"` without a leading slash, consistent with `"category/{categoryId}"`.
- Entity / repository: unchanged. Validation: only the `Long` binding (FR-6, FR-8). Auth: none (FR-8). CORS: the class-level `@CrossOrigin("http://localhost:5173")` already covers the new method.
- Path precedence (FR-9): `{id}` is a single segment; `category/{categoryId}` has two segments, so `/api/products/category/3` can only match the category handler and is not shadowed. `/api/products` (no segment) matches the paged list handler. Spring 6 does not match trailing slashes, so `/api/products/` is unaffected by this change.
- Accepted behaviour change (D-3): `GET /api/products/category` (no id) now matches `{id}` with value `category` and returns 400 instead of the previous 404 (no handler). This is a consequence of FR-6, not a regression of any documented behaviour; no caller in the repository uses that URL. No regex constraint (`{id:\d+}` would turn `abc` into 404 and break FR-6/AC-3) and no special handler are added. It is pinned by one test (section 10) and listed under Known Limitations in the PR.
- Error JSON (D-2): the status code is the contract. The 404 reason "Product not found" lives on the `ResponseStatusException`; it appears in the response body as `message` only if `server.error.include-message=always` (local-dev only) is enabled. That property is not set in `application.properties` and is not added by this Story. Do not rely on it in production (NFR-3).

### 6.2 Frontend

No state, API module, component or `data-testid` changes. `src/api/productsApi.js` is untouched (NFR-1).

## 7. API Contract (backward compatible)

`GET /api/products/{id}`

| Case | Status | Body |
|---|---|---|
| Existing id | 200 | `{ "id": <id>, "name": "...", "description": "...", "imageUrl": "...", "price": 0.0, "category": { "id": 1, "name": "..." } }` |
| Valid Long, no product (`0`, `-1`, `999999`) | 404 | Spring default error JSON. The status is the contract; `message: "Product not found"` appears only if `server.error.include-message=always` is enabled (not set in `application.properties`). |
| Not a Long (`abc`, `1.5`, overflow), or `/api/products/category` with no id | 400 | Spring default error JSON. Status is the contract. |

`GET /api/products/category` (no id) previously returned 404 (no handler) and now returns 400 (accepted, D-3). Existing endpoints (`GET /api/products`, `GET /api/products/category/{categoryId}`, `GET /api/categories`) are unchanged. The endpoint is purely additive.

## 8. Wireframes (existing UI, unchanged)

```
Found (200)                          Not found (404)
+--------------------------+         +--------------------------+
| Product Details          |         | Product not found        |
| +----------------------+ |         | The product you are      |
| | [image]              | |         | looking for does not     |
| | Name                 | |         | exist.                   |
| | Description          | |         | [Back to catalog]        |
| | $price               | |         +--------------------------+
| | Category: name       | |
| | [Back to catalog]    | |         Other error: "Unable to load product" + [Retry]
| +----------------------+ |         (shown for 400/500 and network failures)
+--------------------------+
```

## 9. Error Handling

| Condition | Mechanism | Status |
|---|---|---|
| Unknown Long id | `ResponseStatusException` thrown in controller | 404 |
| Non-Long id | Spring `MethodArgumentTypeMismatchException` | 400 |
| Database failure | Spring default | 500 |

The frontend maps 404 to the "Product not found" view and any other non-OK status to the generic error view; both are already implemented. The status code, not the body `message`, drives this behaviour (D-2).

## 10. Test Design (input to implementation planning)

Per NFR-4, new tests must be in a class that surefire runs by default (`*Test`), not in `ProductControllerIT` (bug EPMCDMETST-68366, out of scope).

- New `controller/ProductDetailTest.java` (`@SpringBootTest` + `@AutoConfigureMockMvc`, same pattern as `ProductPaginationTest`), with these isolation rules (D-4):
  - `@DirtiesContext(classMode = AFTER_CLASS)`, because tests share a named in-memory H2 and `DataSeeder` re-seeds on every new Spring context.
  - Test-owned data: create the category and product in `@BeforeEach` through the repositories and use the ids returned by `save`. No hardcoded seed ids.
  - Do not duplicate tests that already exist for the list and category endpoints (`ProductPaginationTest.categoryEndpointStillBareArray`, `categoriesEndpointUnchanged`, `defaultsApply`); add only the new cases below.
- Explicit case list for `ProductDetailTest`:
  1. `200` for an existing id, `id` equal to the request, and every field `ProductDetail.jsx` reads asserted: `imageUrl`, `name`, `description`, `price`, `category.name` (AC-1, AC-7 as "contract verified", D-1).
  2. `404` for `999999`, `0`, `-1` (AC-2, AC-4).
  3. `400` for `abc`, `1.5`, `99999999999999999999` (AC-3, AC-5).
  4. `400` for `/api/products/category` with no id (D-3, pins the accepted 404 to 400 change).
  5. Shadowing guard: `/api/products/category/{id}` (using the saved category id) still returns the category product list (FR-9, AC-6).
- Status and error assertions (D-2): MockMvc does not dispatch to the error controller, so tests assert the HTTP status and, for 404, that `result.getResolvedException()` is a `ResponseStatusException` with reason "Product not found". Tests do not assert a JSON `$.message`, and `server.error.include-message` is not set in tests.
- Extend `service/ProductServiceTest.java` with two cases for `getProductById`: product present (`Optional` with the product) and empty (`Optional.empty()`).
- Optional, low value (F-7): a test that `/api/products/` is not routed to the new handler.
- Coverage: 85% threshold checked by the tester agent from the JaCoCo report.
- Coverage: 85% threshold checked by the tester agent from the JaCoCo report.

## 11. Verification of the Frontend (requirement: "verify no frontend change needed")

Contract check: `ProductDetail.jsx` is compatible with the new endpoint (URL, 404 branch, fields used). No change is required for the contract.

Observations found while verifying, all outside this Story's approved scope and not acted upon:

1. `ProductDetail.jsx` imports `Link` and `useParams` from `react-router-dom`, but `react-router-dom` is not in `ecom-front/ecom-catalog-react/package.json`. Any build that includes this file would fail to resolve the import.
2. `ProductDetail` is not referenced anywhere else in `src/` (`main.jsx` renders only `App`; there is no router and no link to `/products/:id`). The page is currently unreachable in the running app.
3. `ProductDetail.jsx` hardcodes `http://localhost:8080` instead of the `BASE_URL` used in `productsApi.js` (D-6, informational for the follow-up Story).

Decision D-1 (accepted; D-1b, widening scope to do the wiring now, is not chosen):

- The frontend stays out of scope for this Story.
- AC-7 is restated as "contract verified": `ProductDetailTest` asserts every field and status `ProductDetail.jsx` reads (200 with `imageUrl`, `name`, `description`, `price`, `category.name`; 404 for an unknown id). End-to-end rendering of the page is not demonstrable in this Story and is recorded as such.
- A follow-up Story is needed for: adding the `react-router-dom` dependency (with justification and `npm audit`), routing, a link from the catalog to the product page, an e2e test, and using `BASE_URL` instead of the hardcoded host.
- The requirements wording of AC-7 and FR-10 needs a stage-1 amendment; `requirements.md` is not edited in this step.

## 12. Risks

| # | Risk | Mitigation |
|---|---|---|
| R1 | AC-7 cannot be demonstrated end to end because of the frontend observations in section 11. | Accepted (D-1): AC-7 restated as "contract verified" by `ProductDetailTest`; follow-up Story for the frontend wiring; stage-1 amendment of AC-7/FR-10 wording. |
| R2 | `GET /api/products/category` (no id) changes from 404 to 400. | Accepted (D-3): follows from FR-6; pinned by one test (section 10); listed under Known Limitations in the PR. |
| R3 | Eager `@ManyToOne` category means the lookup includes the category join. | Intended (FR-3); single-row lookup, negligible cost. |
| R4 | Message in error JSON depends on `server.error.include-message=always`, which `application.properties` does not set. | The status code is the contract (D-2); tests assert status and the resolved `ResponseStatusException` reason; the property is not added. |
| R5 | Root `CLAUDE.md` lists `GET /api/products/{id}` (404 unknown id, 400 non-numeric id). | Resolved by this Story (D-6): that text describes the behaviour delivered here and becomes accurate on merge; no documentation change. The hardcoded `localhost:8080` in `ProductDetail.jsx` is noted for the follow-up Story. |

## 13. Traceability: FR to Design

| Requirement | Design element |
|---|---|
| FR-1 | `ProductController.getProductById`, `@GetMapping("{id}")` |
| FR-2 | Returns `Product` unwrapped (no `PagedResponse`/list); flow 5.1 |
| FR-3, FR-4 | `Product` entity serialised unchanged; `findById` returns the requested id |
| FR-5 | `orElseThrow(ResponseStatusException(NOT_FOUND, "Product not found"))`; flow 5.2 |
| FR-6 | `@PathVariable Long id`; Spring type mismatch; flow 5.3 |
| FR-7 | Spring default error JSON; no custom handler; status code is the contract, `message` only if the dev property is enabled (D-2) |
| FR-8 | GET only, no auth, no extra validation |
| FR-9 | Different segment counts for `{id}` vs `category/{categoryId}`; section 6.1 and tests in section 10 |
| FR-10 | Contract matches `ProductDetail.jsx`; section 11 (AC-7 restated as "contract verified", reachability handled by follow-up Story, D-1) |
| NFR-1 | Entities, DTOs, `productsApi.js` untouched |
| NFR-2 | `ResponseStatusException`, `@Autowired` field injection as in existing classes |
| NFR-3 | `Long` binding, JPA `findById`, no new dependency |
| NFR-4 | Section 10 (`ProductDetailTest`, `ProductServiceTest`) |
| NFR-5 | Primary-key lookup |
| NFR-6 | Changes limited to controller, service and tests |

## 14. Changes after design review

Source: `docs/sdlc/EPMCDMETST-75162/design-review.md` (commit 02e0e38). The user accepted the recommended decisions. Only these were applied.

| Decision | What changed | Where in this document |
|---|---|---|
| D-1 | Frontend kept out of scope (D-1b not chosen). AC-7 restated as "contract verified" by `ProductDetailTest`; end-to-end rendering recorded as not demonstrable here; follow-up Story needed for `react-router-dom` dependency, routing, catalog link and e2e test; stage-1 wording amendment of AC-7/FR-10 noted (`requirements.md` not edited). | Section 3 (Frontend), section 11, R1, traceability FR-10 |
| D-2 | Error-body claim corrected: the status code is the contract; "Product not found" lives on the `ResponseStatusException` and renders as `message` only if `server.error.include-message=always` is enabled, which is not set and not added. Tests assert status and the resolved exception reason, not `$.message`. | Section 4 (not-found row), 5.2, 6.1, 7, 9, 10, R4, traceability FR-7 |
| D-3 | `GET /api/products/category` (no id) 404 to 400 accepted; no regex, no special handler; pinned by one test; to be listed under Known Limitations in the PR. | Section 6.1, 7, 10 (case 4), R2 |
| D-4 | Test design tightened: `@DirtiesContext(AFTER_CLASS)`, test-owned data and saved ids, no seed ids, no duplication of existing list/category tests, explicit case list (200 with fields; 404 for `999999`/`0`/`-1`; 400 for `abc`/`1.5`/overflow and `/category`; category-path shadowing guard; service present and empty). | Section 10 |
| D-5 | No architecture change. Human action: decide the authoritative Epic (OI-1: EPMCDMETST-67215 vs EPMCDMETST-75137) before the PR/Jira-link step. | n/a |
| D-6 | R5 reworded only: the root `CLAUDE.md` API line becomes accurate on merge, no doc change. Hardcoded `localhost:8080` in `ProductDetail.jsx` noted for the follow-up Story. | R5, section 11 (observation 3) |
| D-7 | Core design and test placement confirmed, no change (controller-thrown `ResponseStatusException`, `Optional` service, no `@ControllerAdvice`, `ProductDetailTest` + `ProductServiceTest`, not `ProductControllerIT`). | n/a |
