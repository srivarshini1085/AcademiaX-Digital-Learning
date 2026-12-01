You are a senior Spring Boot / Spring Cloud engineer working on my existing project **AcademiaX** (a course-enrollment platform). The code already exists and works — do NOT rewrite it from scratch. Your job is to upgrade it so that it scores the **full 10/10 on every row** of my new review rubric below, without breaking anything that already works (backend tests, frontend, Docker Compose, Postman collection, smoke scripts).

## The rubric (Review 1 – Architecture, Design & Initial Implementation)

| # | Criterion | What 10/10 requires |
|---|-----------|---------------------|
| 1 | Microservices Design & Service Discovery | Complete modular microservices with reliable service discovery, proper configuration and robust error handling |
| 2 | REST API Development & HTTP Methods | Complete RESTful API with proper resource handling, validation, status codes and standardized responses |
| 3 | Security Implementation | Complete security with JWT validation, role-based authorization, protected endpoints and appropriate security configuration (incl. CORS) |
| 4 | Database Integration & CRUD | Efficient DB integration with complete CRUD, entity relationships, query methods and proper transaction management |
| 5 | Team Coordination & Code Management | Clear responsibilities, meaningful commits, proper branch management, conflict resolution, demonstrable individual contributions |

## What already exists (read it first, don't duplicate it)

- `backend/` Maven multi-module: `eureka-server` (8761), `api-gateway` (Spring Cloud Gateway, JWT filter, `AdminSecurityWebFilter`, `RegistryController`, `TraceStore`), `auth-service`, `course-service`, `enrollment-service`, `payment-service`, `notification-service`. Each uses MySQL (DB-per-service), Eureka client, OpenFeign + Spring Cloud LoadBalancer, springdoc OpenAPI, a `GlobalExceptionHandler` + `ApiError`, and a `ResponseHeaderFilter`.
- Gateway validates JWT, strips client-sent `X-User-Id` / `X-User-Role`, injects them from the token, blocks saga-internal endpoints, guards `/admin/**`.
- Only `auth-service` has Spring Security; its chain ends with `.anyRequest().permitAll()`. Downstream services trust gateway headers and do role checks by hand in code (no `@PreAuthorize`).
- No JPA relationships anywhere (`@ManyToOne` / `@OneToMany` are absent); every entity is a single flat table.
- Resilience4j circuit breaker is only used in `enrollment-service`.
- `frontend/` is React + Vite + Tailwind; `frontend/src/lib/api.js` consumes the current response shapes.
- `PROGRESS.md`, `docs/TEST_REPORT.md`, `docs/REVIEW2_DEMO.md`, `postman/`, `scripts/smoke-test.mjs`, `scripts/concurrency-demo.mjs`, `docker-compose.yml`, `run-local.ps1`.
- **The folder is NOT a git repository yet.**

Before changing anything: build the backend (`mvn -q -DskipTests package` from `backend/`), run the backend tests, and build the frontend, and note the baseline. Re-run all of them at the end.

---

## Work to do, per rubric row

### 1. Microservices design & service discovery → 10/10
1. Eureka server: keep current tuning; add a short comment block explaining each setting. Add basic auth to the Eureka dashboard/registry via env vars (`EUREKA_USER`, `EUREKA_PASSWORD`, no hard-coded defaults in prod profile) and update every client's `defaultZone` accordingly (local profile may use a dev default).
2. Every service: enable `/actuator/health` with `show-details: when-authorized` and liveness/readiness probes; add `eureka.instance.health-check-url-path` / `status-page-url-path`.
3. Add Resilience4j **circuit breaker + retry + timeout with fallbacks** to *every* Feign client (course→enrollment, enrollment→course/payment/notification, payment→enrollment), not just enrollment-service. Business exceptions (409/422) must stay in `ignoreExceptions`. Fallbacks return a meaningful `503 SERVICE_UNAVAILABLE` `ApiError`, never a silent null. Notification failures must not fail an enrollment.
4. Configure Feign `connectTimeout`/`readTimeout` and a `CustomFeignErrorDecoder` in every service that has Feign clients (one already exists in enrollment-service — reuse the pattern).
5. Use Spring profiles consistently: `application.yml` (shared), `application-local.yml`, `application-docker.yml`; no secrets in YAML, everything from env with `.env.example` updated.
6. Gateway: add a global fallback route/handler for downstream-down cases that returns the standard `ApiError` JSON with 503, plus a request-size limit and rate limiting (`RequestRateLimiter` with an in-memory/Redis-free key resolver is fine, or a simple Bucket4j filter).
7. Write `docs/ARCHITECTURE.md`: a Mermaid component diagram (gateway, Eureka, 5 services, 5 DBs, frontend), a table of services with port, DB, responsibilities and owned entities, the Feign call graph, and a sequence diagram for "student enrolls → hold seat → pay → confirm → notify".

### 2. REST API & HTTP methods → 10/10
1. Audit every controller. Enforce REST semantics:
   - `POST` create → **201 Created** + `Location` header (`ServletUriComponentsBuilder`).
   - `GET` → 200, `404` when missing.
   - `PUT` full update → 200; add `PATCH` for partial updates where it fits (course partial update, user status, notification read).
   - `DELETE` → **204 No Content**.
   - Conflict → 409, validation → 400 with `fieldErrors`, business rule → 422, auth → 401, role → 403.
   - Make sure every resource has full CRUD (e.g. notification-service has no delete; add `DELETE /notifications/{id}` for the owner).
2. **Standardized responses**: make `ApiError` identical across all services (same fields: `timestamp, status, error, message, path, correlationId, fieldErrors`). Add a shared `PageResponse<T>` (`content, page, size, totalElements, totalPages, last`) and use it for every paginated list instead of raw Spring `Page`. Do **not** wrap normal success bodies in a new envelope unless you also update `frontend/src/lib/api.js` and the Postman collection in the same change — the frontend must keep working.
3. Every `GlobalExceptionHandler` must handle: `MethodArgumentNotValidException`, `ConstraintViolationException`, `HttpMessageNotReadableException` (bad JSON → 400), `MethodArgumentTypeMismatchException`, `MissingServletRequestParameterException`, `HttpRequestMethodNotSupportedException` (405), `NoResourceFoundException` (404), `AccessDeniedException` (403), `AuthenticationException` (401), `ObjectOptimisticLockingFailureException` (409), `DataIntegrityViolationException` (409), and a catch-all 500 that never leaks stack traces.
4. Bean Validation on every request DTO (`@NotBlank`, `@Size`, `@Email`, `@Positive`, `@Future`, `@Pattern` as appropriate) + `@Validated` on controllers for path/query params (`@Min(0)` page, `@Max(100)` size).
5. Add `@Operation`, `@ApiResponse` and `@Tag` OpenAPI annotations to every endpoint, and configure the bearer-JWT security scheme in each `OpenApiConfig` so Swagger UI has an "Authorize" button.
6. Version the API consistently only if it doesn't break the frontend; otherwise document why `/api` prefix routing at the gateway is the versioning boundary.
7. Regenerate/extend `postman/AcademiaX.postman_collection.json` (via `postman/build-collection.mjs`) with tests asserting the status codes above, including negative cases (400, 401, 403, 404, 405, 409).

### 3. Security → 10/10
1. Add **Spring Security to every downstream service** (course, enrollment, payment, notification). Create a `GatewayHeaderAuthenticationFilter` (or re-validate the JWT with the same `JWT_SECRET` — choose re-validation if simple; defence in depth is better) that builds an `Authentication` with authority `ROLE_<role>`. Configure `SecurityFilterChain`: stateless, CSRF disabled, `/actuator/health`, Swagger and public GETs (course catalogue) permitted, everything else `authenticated()`, custom JSON `AuthenticationEntryPoint` (401) and `AccessDeniedHandler` (403) that return `ApiError`.
2. Enable `@EnableMethodSecurity` everywhere and put `@PreAuthorize` on every protected endpoint, e.g. `hasRole('ADMIN')`, `hasAnyRole('INSTRUCTOR','ADMIN')`, `hasRole('STUDENT')`. Keep existing ownership checks (instructor owns course, student owns enrollment/payment) — move them into a reusable `@PreAuthorize("@ownership.isOwner(...)")` bean where clean.
3. Internal saga endpoints (`/reserve-seat`, `/release-seat`, `/enrollments/{id}/confirm|fail|refund`, `POST /notifications`): in addition to the gateway block, protect them in the service itself with a shared internal service token header (`X-Internal-Token` from env, added by a Feign `RequestInterceptor`) checked by a filter → `ROLE_INTERNAL`.
4. auth-service: replace `.anyRequest().permitAll()` with `.anyRequest().authenticated()` and correct `@PreAuthorize` on `/auth/users/**` (ADMIN). Keep BCrypt(12), lockout, refresh-token rotation/reuse detection.
5. JWT: confirm HS256 with ≥32-byte secret from env, `iss`/`aud`/`exp`/`iat`/`jti` claims validated, clock skew ≤ 30 s, short access TTL (15 min) and longer refresh TTL.
6. CORS: one env-driven config at the gateway (already exists) — confirm allowed origins, methods (`GET,POST,PUT,PATCH,DELETE,OPTIONS`), headers (`Authorization, Content-Type, Idempotency-Key, X-Correlation-Id`), exposed headers (`X-Correlation-Id, X-Served-By, Location`), `allowCredentials` consistent with origins. Disable CORS in downstream services (they are not called by browsers directly) and document why.
7. Security headers at the gateway: `X-Content-Type-Options`, `X-Frame-Options: DENY`, `Referrer-Policy`, `Strict-Transport-Security` (docker/prod profile).
8. Write `docs/SECURITY.md`: auth flow diagram (login → access+refresh → gateway validation → header propagation → method security), role/permission matrix table (endpoint × STUDENT/INSTRUCTOR/ADMIN/INTERNAL), and threat → mitigation table.
9. Add tests: `@WebMvcTest` + `spring-security-test` (`@WithMockUser(roles=...)`) for each service proving 401 without auth, 403 with wrong role, 200/201 with right role.

### 4. Database integration & CRUD → 10/10
Add **real JPA entity relationships inside each service's own database** (never across services — cross-service links stay as IDs; explain this in ARCHITECTURE.md):
- **auth-service**: `RefreshToken @ManyToOne(fetch = LAZY) User` (replace raw userId), `User @OneToMany(mappedBy="user", cascade = ALL, orphanRemoval = true) refreshTokens`.
- **course-service**: new `Category` entity (`Course @ManyToOne Category`, `Category @OneToMany courses`) and new `CourseModule` / `Lesson` entities (`Course @OneToMany modules`, `CourseModule @OneToMany lessons`, ordered with `@OrderBy("position")`). Full CRUD endpoints: `/categories`, `/courses/{id}/modules`, `/courses/{id}/modules/{moduleId}/lessons`. Seed sample data in `CourseDataSeeder`. Show modules/lessons on the frontend course detail page and in the course editor (minimal, matching existing UI style).
- **enrollment-service**: new `EnrollmentStatusHistory` entity (`Enrollment @OneToMany(cascade = ALL) history`) written on every state transition; expose `GET /enrollments/{id}/history` and use it in the existing `EnrollmentTimeline.jsx` component.
- **payment-service**: new `Refund` entity (`Payment @OneToMany refunds`, `Refund @ManyToOne Payment`) instead of only a status flag.
Also:
1. Avoid N+1: use `@EntityGraph` or `JOIN FETCH` queries where lists load children; map entities → DTOs (never return entities from controllers; break bidirectional JSON cycles via DTOs).
2. Query methods: add meaningful derived queries (`findByCategoryIdAndActiveTrue`, `findByTitleContainingIgnoreCase`, `existsByStudentIdAndCourseId`, `countByStatus`, …), at least one JPQL `@Query` with projection/aggregate per service (e.g. revenue by course, enrollments per course), plus `Pageable` + `Sort` support and search/filter params on list endpoints.
3. Transactions: `@Transactional(readOnly = true)` on read service methods, `@Transactional` on writes, explicit `propagation`/`isolation` where it matters (seat reservation, payment), `rollbackFor`/`noRollbackFor` documented. Keep the existing atomic seat UPDATE and `@Version` optimistic locking.
4. Auditing: enable `@EnableJpaAuditing` with `@CreatedDate`, `@LastModifiedDate`, `@CreatedBy` via a `BaseEntity` `@MappedSuperclass`.
5. Schema: switch `ddl-auto: update` → `validate` and add **Flyway** migrations (`V1__init.sql`, `V2__relationships.sql`, …) per service with indexes and FK constraints. Tests can use H2 in MySQL mode or Testcontainers.
6. Add `@DataJpaTest` repository tests for the relationships, cascade/orphan removal, and custom queries.
7. Add an ER diagram (Mermaid `erDiagram`) per service to `docs/ARCHITECTURE.md`.

### 5. Team coordination & code management → 10/10
Our team members are: **<NAME 1>, <NAME 2>, <NAME 3>, <NAME 4>** (replace with real names). Do the setup; do **not** fake commit authors — each member will commit their own part.
1. `git init`, verify `.gitignore` covers `target/`, `node_modules/`, `.env`, IDE files, logs. Make an initial commit of the current baseline on `main` *before* any of the changes above, then create `develop`.
2. Do all the work above on feature branches cut from `develop`, one per area, and merge each with `--no-ff` so the history shows the branching:
   `feature/service-discovery-resilience`, `feature/rest-standardization`, `feature/security-method-auth`, `feature/jpa-relationships-flyway`, `docs/architecture-security`. Use **Conventional Commits** (`feat(course): add Category entity with ManyToOne mapping`, `fix(gateway): …`, `test(payment): …`, `docs: …`), small and meaningful — never one giant commit.
3. Create:
   - `CONTRIBUTING.md`: branching model (main ← develop ← feature/*, hotfix/*), commit convention, PR rules (1 reviewer, tests green), how to resolve merge conflicts (rebase on develop, run tests, describe resolution in PR).
   - `TEAM.md`: responsibility matrix table — member → services/modules owned → rubric rows → branches. Suggested split: Member 1 = eureka + gateway + security; Member 2 = auth + course (+ categories/modules); Member 3 = enrollment + payment + notification; Member 4 = frontend + docs + Postman + tests/CI.
   - `.github/pull_request_template.md`, `.github/ISSUE_TEMPLATE/feature.md` and `bug.md`, `.github/CODEOWNERS` mapping folders to the members' GitHub usernames (placeholders).
   - `.github/workflows/ci.yml`: on push/PR to `main`/`develop` → JDK 21 + `mvn -B verify` for backend, `npm ci && npm run build` for frontend.
4. Write `docs/GIT_WORKFLOW_DEMO.md`: the exact commands to show the examiner (`git log --oneline --graph --all`, `git shortlog -sn`, branch list, an example of a resolved conflict) and a step-by-step plan for each member to push their own branch to GitHub and open PRs so individual contributions are visible.

---

## Rules
- Don't break existing behaviour, tests, the frontend, `docker-compose.yml`, `run-local.ps1` or the smoke/concurrency scripts. If you change a response shape, update every consumer in the same commit.
- Keep the code style already used (Lombok, `@RequiredArgsConstructor`, DTO + service + repository layering, package names `com.academiax.<service>`).
- No secrets in code or YAML. Update `.env.example` for every new env var.
- After each area: compile, run that service's tests, commit. At the end: full backend `mvn verify`, frontend build, `docker compose up --build` sanity check, run `scripts/smoke-test.mjs`.
- Finish by updating `README.md` (how to run, ports, default seeded accounts, Swagger URLs) and adding `docs/REVIEW1_RUBRIC_MAPPING.md`: a table mapping **each rubric row → the exact files/classes/endpoints/tests that prove it**, plus a 10-minute demo script (Eureka dashboard → gateway routing/load balancing → Swagger with JWT → 401/403 demos → CRUD with relationships → git graph).
- At the end, report: what changed per rubric row, test results (pass/fail counts), anything you could not do and why.
