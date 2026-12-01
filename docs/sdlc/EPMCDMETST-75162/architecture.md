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

No change. `ecom-front/ecom-catalog-react/src/pages/ProductDetail.jsx` already calls `GET http://localhost:8080/api/products/${id}`, branches on `res.status === 404` ("Product not found" view), treats any other non-OK status as a generic error with Retry, and reads `imageUrl`, `name`, `description`, `price`, optional `category.name`. All of these are present in the new response, so FR-10 is met by the backend change alone. See "Verification of the frontend" below for two observations.

## 4. Technology Choices

| Decision | Choice | Reason | Rejected alternative |
|---|---|---|---|
| Lookup | `ProductRepository.findById` via service | Primary-key lookup, parameterised by JPA, no new query (NFR-3, NFR-5). | New derived/JPQL query: unnecessary code. |
| Not-found handling | `ResponseStatusException(NOT_FOUND, "Product not found")` in the controller | Matches existing controller style (FR-5, NFR-2); Spring renders standard error JSON (FR-7). | Custom `ProductNotFoundException` + `@ControllerAdvice`: new infrastructure not required by the Story. Throwing from the service: couples the service to HTTP. |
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
  <- 404, Spring error JSON { timestamp, status:404, error:"Not Found", message:"Product not found", path }
```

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
- Side effect to note: `GET /api/products/category` (no id) now matches `{id}` with value `category` and returns 400 instead of the previous 404 (no handler). This is a consequence of FR-6, not a regression of any documented behaviour.
- Error JSON: relies on Spring Boot's default error response; `server.error.include-message=always` (local-dev only) is what makes `message` appear. Do not rely on it in production (NFR-3).

### 6.2 Frontend

No state, API module, component or `data-testid` changes. `src/api/productsApi.js` is untouched (NFR-1).

## 7. API Contract (backward compatible)

`GET /api/products/{id}`

| Case | Status | Body |
|---|---|---|
| Existing id | 200 | `{ "id": <id>, "name": "...", "description": "...", "imageUrl": "...", "price": 0.0, "category": { "id": 1, "name": "..." } }` |
| Valid Long, no product (`0`, `-1`, `999999`) | 404 | Spring error JSON, `message: "Product not found"` |
| Not a Long (`abc`, `1.5`, overflow) | 400 | Spring error JSON |

Existing endpoints (`GET /api/products`, `GET /api/products/category/{categoryId}`, `GET /api/categories`) are unchanged. The endpoint is purely additive.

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

The frontend maps 404 to the "Product not found" view and any other non-OK status to the generic error view; both are already implemented.

## 10. Test Design (input to implementation planning)

Per NFR-4, new tests must be in a class that surefire runs by default (`*Test`), not in `ProductControllerIT` (bug EPMCDMETST-68366, out of scope).

- New `controller/ProductDetailTest.java` (`@SpringBootTest` + `@AutoConfigureMockMvc`, same pattern as `ProductPaginationTest`; create its own product and category through the repositories rather than relying on seed data): 200 with all fields and `id` equal to the request (AC-1), 404 for `999999`, `0`, `-1` (AC-2, AC-4), 400 for `abc`, `1.5`, `99999999999999999999` (AC-3, AC-5), regression check that `/api/products/category/{id}` and `/api/products` still respond as before (AC-6).
- Extend `service/ProductServiceTest.java` with present and empty `Optional` cases for `getProductById`.
- Coverage: 85% threshold checked by the tester agent from the JaCoCo report.

## 11. Verification of the Frontend (requirement: "verify no frontend change needed")

Contract check: `ProductDetail.jsx` is compatible with the new endpoint (URL, 404 branch, fields used). No change is required for the contract.

Two observations found while verifying, both outside this Story's approved scope and not acted upon:

1. `ProductDetail.jsx` imports `Link` and `useParams` from `react-router-dom`, but `react-router-dom` is not in `ecom-front/ecom-catalog-react/package.json`. Any build that includes this file would fail to resolve the import.
2. `ProductDetail` is not referenced anywhere else in `src/` (`main.jsx` renders only `App`; there is no router and no link to `/products/:id`). The page is currently unreachable in the running app, so AC-7 (page renders the product) can be verified only if the component is mounted by other means.

Both would need a scope change approved at stage 1 (frontend wiring plus a new dependency). Flagged for the human.

## 12. Risks

| # | Risk | Mitigation |
|---|---|---|
| R1 | AC-7 cannot be demonstrated end to end because of the frontend observations in section 11. | Raise at Gate 2; backend contract verified through MockMvc tests; separate Story or scope change for the frontend. |
| R2 | `GET /api/products/category` (no id) changes from 404 to 400. | Documented in section 6.1; behaviour follows from FR-6. Covered by the regression test if desired. |
| R3 | Eager `@ManyToOne` category means the lookup includes the category join. | Intended (FR-3); single-row lookup, negligible cost. |
| R4 | Message in error JSON depends on `server.error.include-message=always`. | Local-dev only; clients must key off status code (as `ProductDetail.jsx` does). |
| R5 | Root `CLAUDE.md` lists `/api/products/{id}` as existing. | Documentation fix is out of scope (requirements); flagged for the human. |

## 13. Traceability: FR to Design

| Requirement | Design element |
|---|---|
| FR-1 | `ProductController.getProductById`, `@GetMapping("{id}")` |
| FR-2 | Returns `Product` unwrapped (no `PagedResponse`/list); flow 5.1 |
| FR-3, FR-4 | `Product` entity serialised unchanged; `findById` returns the requested id |
| FR-5 | `orElseThrow(ResponseStatusException(NOT_FOUND, "Product not found"))`; flow 5.2 |
| FR-6 | `@PathVariable Long id`; Spring type mismatch; flow 5.3 |
| FR-7 | Spring default error JSON; no custom handler |
| FR-8 | GET only, no auth, no extra validation |
| FR-9 | Different segment counts for `{id}` vs `category/{categoryId}`; section 6.1 and tests in section 10 |
| FR-10 | Contract matches `ProductDetail.jsx`; section 11 (reachability caveat) |
| NFR-1 | Entities, DTOs, `productsApi.js` untouched |
| NFR-2 | `ResponseStatusException`, `@Autowired` field injection as in existing classes |
| NFR-3 | `Long` binding, JPA `findById`, no new dependency |
| NFR-4 | Section 10 (`ProductDetailTest`, `ProductServiceTest`) |
| NFR-5 | Primary-key lookup |
| NFR-6 | Changes limited to controller, service and tests |
