[🇬🇧 English](README.md) | [🇬🇷 Ελληνικά](README.el.md)

# OneHelp — Backend

Spring Boot 3 / Java 21 / MySQL 8 REST API for OneHelp.

This document serves two purposes at once:

1. **Reference documentation** for the OneHelp backend — its actual structure,
   conventions, and domains.
2. **A practical Spring Boot learning guide**, for someone who already understands
   programming (maybe frontend development) but is newer to backend/Spring
   development. It doesn't assume prior Spring knowledge, but it also isn't a
   generic Java textbook — every concept is explained through this project's own
   real code.

For hands-on local setup (installing Java/MySQL, environment variables, running
everything together, troubleshooting), see
**[`backend/README_LOCAL.md`](README_LOCAL.md)** — the complete, copy-paste guide.
This document is about understanding the code, not installing prerequisites.

## Table of contents

- [Quick start](#quick-start)
- [Technology stack](#technology-stack)
- [Project structure](#project-structure)
- [Core concepts, explained through this codebase](#core-concepts-explained-through-this-codebase)
- [A complete request walkthrough: joining an action](#a-complete-request-walkthrough-joining-an-action)
- [A second walkthrough: QR check-in](#a-second-walkthrough-qr-check-in)
- [Database & Flyway](#database--flyway)
- [Authentication & security](#authentication--security)
- [Roles](#roles)
- [Domain model](#domain-model)
- [Participation vs. Attendance](#participation-vs-attendance)
- [QR check-in](#qr-check-in)
- [Transactions & concurrency](#transactions--concurrency)
- [Error handling](#error-handling)
- [Testing](#testing)
- [How to add a new backend feature](#how-to-add-a-new-backend-feature)
- [Environment variables](#environment-variables)

## Quick start

```bash
cd backend
set -a && source .env && set +a
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

Requires `backend/.env` (copied from `.env.example`) and a reachable MySQL 8
database already set up — see `backend/README_LOCAL.md` for every step from a
completely clean machine.

```bash
./mvnw clean verify   # full build + all tests, against real MySQL
./mvnw -v              # confirm the Maven Wrapper works (no separate Maven install needed)
```

## Technology stack

Every dependency below is actually declared in `pom.xml` — nothing aspirational.

| Dependency | What it's for |
|---|---|
| **Java 21** | The language. `<java.version>21</java.version>` in `pom.xml`. |
| **Spring Boot 3.3.4** | The application framework — auto-configuration, embedded Tomcat, the whole ecosystem below. |
| **Spring Web** (`spring-boot-starter-web`) | REST controllers, JSON serialization (Jackson), the embedded servlet container. |
| **Spring Data JPA** (`spring-boot-starter-data-jpa`) | Repository interfaces backed by Hibernate — see [Repository](#repository). |
| **Spring Security** (`spring-boot-starter-security`) | The authentication/authorization filter chain and method-security annotations (`@PreAuthorize`). |
| **Bean Validation** (`spring-boot-starter-validation`) | `@Valid`/`@NotBlank`/`@Size`/etc. on request DTOs. |
| **MySQL 8** (`mysql-connector-j`) | The database — the only one this project targets. |
| **Flyway** (`flyway-core`, `flyway-mysql`) | The *only* thing allowed to create or change database tables — see [Database & Flyway](#database--flyway). |
| **Maven / Maven Wrapper** | Build tool — `./mvnw` downloads the exact right Maven version itself; no global Maven install needed. |
| **JWT** (`jjwt-api`/`jjwt-impl`/`jjwt-jackson` 0.12.6) | Signs and verifies access/QR tokens — see [Authentication & security](#authentication--security). |
| **MapStruct 1.6.2** | Generates simple Entity → DTO mapping code at compile time (used for a few straightforward mappers; most mappers in this project are hand-written — see [Mapper](#mapper)). |
| **Lombok** | Generates getters/setters (`@Getter`/`@Setter`) on entities, to cut boilerplate. |
| **springdoc-openapi 2.6.0** | Generates the Swagger UI / OpenAPI JSON, enabled only under the `local` profile. |
| **JUnit 5 + Mockito + AssertJ** (via `spring-boot-starter-test`) | Unit and integration testing — see [Testing](#testing). |
| **Apache HttpClient 5** (test scope) | Backs `TestRestTemplate` in integration tests — works around a JDK `HttpURLConnection` limitation with non-2xx POST responses. |

**Not used**: PostgreSQL, TypeScript (backend is Java-only anyway), Docker for local
development (optional, only for local MySQL; the production image is built by Render from
`Dockerfile`), any NoSQL store, any
message queue.

## Project structure

```text
backend/src/main/java/com/onehelp/backend/
├── auth/            Registration, login, refresh, logout
├── users/            User accounts, roles, admin user management
├── organizations/    Organizations, organizer applications, demotion
├── actions/          Volunteering opportunities, moderation
├── participation/    Volunteers joining/cancelling actions
├── attendance/       QR/manual check-in, check-out
└── common/           Cross-cutting: security, error handling, shared web/persistence types
```

Every domain package (`auth`, `users`, `organizations`, `actions`, `participation`,
`attendance`) follows the same internal shape:

```text
attendance/
├── controller/    HTTP endpoints — thin, no business logic
├── service/       Interfaces describing the business operations
├── service/impl/  The actual business logic and transaction boundaries
├── repository/     Spring Data JPA interfaces — database access
├── entity/         @Entity classes — one per database table, plus enums
├── dto/             Request/response shapes exposed over HTTP
├── mapper/          Entity → DTO translation
└── exception/       Domain-specific error types
```

This isn't a Spring requirement — it's this project's own consistent convention
(see [How to add a new backend feature](#how-to-add-a-new-backend-feature)).

## Core concepts, explained through this codebase

If you already know these Spring concepts, skip ahead. If not, each one below is
explained with a real class from this project — not a toy example.

### Controller

A Controller is the entry point for an HTTP request — it receives the request,
delegates to a Service, and returns a response that Spring serializes to JSON.
Controllers should stay **thin**: no business logic, no direct database access,
just translating HTTP ↔ Java method calls.

Real example, `attendance/controller/AttendanceController.java`:

```java
@RestController
@RequestMapping("/api/v1/attendance")
public class AttendanceController {

    private final AttendanceService attendanceService;
    private final CurrentUserProvider currentUserProvider;

    @PostMapping("/check-in/qr")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('VOLUNTEER')")
    public AttendanceResponse checkInByQr(@Valid @RequestBody QrCheckInRequest request) {
        return attendanceService.checkInByQr(currentUserProvider.currentUserId(), request.token());
    }
}
```

Notice what this method does *not* do: it doesn't touch a repository, doesn't
implement any check-in rule, doesn't decide whether the token is valid. It just
extracts who's calling (`currentUserProvider.currentUserId()`), validates the
request shape (`@Valid`), checks the caller's role (`@PreAuthorize`), and hands off
to `AttendanceService`. All the real logic lives one layer down, in the Service.

### DTO (Data Transfer Object)

A DTO is a plain object describing exactly what goes over the wire — a request
body coming in, or a response body going out. **Entities are never returned
directly from a controller** — a DTO is always in between, for two reasons: an
entity might carry fields that should never be public (a password hash), and an
entity's shape is a database concern, while a DTO's shape is an API-contract
concern — they're allowed to diverge.

Real request DTO, `attendance/dto/QrCheckInRequest.java`:

```java
public record QrCheckInRequest(@NotBlank String token) {}
```

This project uses Java `record`s for every DTO — immutable, no Lombok needed for
them specifically. `@NotBlank` is a Bean Validation annotation; combined with
`@Valid` on the controller parameter, a blank/missing `token` is rejected
automatically with a 422 before the controller method body ever runs (see
[Error handling](#error-handling)).

Real response DTO, `attendance/dto/AttendanceResponse.java`:

```java
public record AttendanceResponse(
        UUID id, UUID participationId, UUID actionId, UUID userId,
        AttendanceStatus status, Instant checkedInAt, Instant checkedOutAt,
        CheckInMethod checkInMethod, UUID recordedByOrganizerId) {}
```

Notice this doesn't just mirror the `Attendance` entity's fields one-to-one by
accident — it's a deliberate choice of exactly what's safe to expose, and
`recordedByOrganizerId` is conditionally populated depending on *who's asking* (see
[Mapper](#mapper)).

### Entity

An `@Entity` class maps a Java object onto a database table — this is what
Hibernate (the JPA implementation Spring Data JPA uses) reads and writes.

Real example, `attendance/entity/Attendance.java` (trimmed):

```java
@Entity
@Table(name = "attendance")
@EntityListeners(AuditingEntityListener.class)
@Getter @Setter
public class Attendance {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", columnDefinition = "CHAR(36)", updatable = false, nullable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AttendanceStatus status = AttendanceStatus.CHECKED_IN;

    @Column(name = "checked_in_at", nullable = false)
    private Instant checkedInAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
```

What each piece means, as actually used in this project:

- **`@Id`** — the primary key. This project never uses `@GeneratedValue` — every
  id is a UUID generated in application code (`UUID.randomUUID()`), stored as
  `CHAR(36)`, not an auto-incrementing integer.
- **Table mapping** — `@Table(name = "attendance")` ties this class to the
  `attendance` table (created by a Flyway migration, never by Hibernate — see
  [Database & Flyway](#database--flyway)). `@Column` maps each field to its exact
  column name.
- **Relationships** — this project deliberately does **not** use JPA relationship
  annotations (`@ManyToOne`, `@OneToMany`). A field like `Action.organizationId` is
  a plain `UUID`, resolved with a separate repository lookup when needed. This
  keeps entities simple and avoids surprise lazy-loading queries.
- **Enums** — `@Enumerated(EnumType.STRING)` stores the enum's name (`"CHECKED_IN"`),
  never its ordinal position — safe to reorder the enum's declared values later
  without corrupting existing data.
- **Timestamps** — `@CreatedDate`/`@LastModifiedDate` (from
  `@EntityListeners(AuditingEntityListener.class)`) are set automatically by
  Spring Data JPA on insert/update. Every timestamp in this project is an
  `Instant` (always UTC), never a timezone-naive type.
- **Optimistic locking** — `@Version` on a `Long` field. Every mutable entity has
  one. When two requests try to update the same row concurrently, the second
  write fails with an `OptimisticLockingFailureException` rather than silently
  overwriting the first — see [Transactions & concurrency](#transactions--concurrency)
  and [Error handling](#error-handling) (`common.staleWrite`).

### Repository

A Spring Data JPA repository is an **interface** — you declare it, Spring
generates the implementation at startup. No SQL to write for the common cases.

```java
public interface AttendanceRepository extends JpaRepository<Attendance, UUID> {

    Optional<Attendance> findByParticipationId(UUID participationId);

    boolean existsByParticipationId(UUID participationId);

    Page<Attendance> findByActionId(UUID actionId, Pageable pageable);
}
```

`findByParticipationId` works with **zero implementation code** because Spring
Data JPA parses the method name (`findBy` + `ParticipationId`) and generates the
matching query (`WHERE participation_id = ?`) automatically. This is called a
*derived query method* — the naming convention itself is the "query language" for
simple cases. `JpaRepository<Attendance, UUID>` already provides `findById`,
`save`, `delete`, `findAll`, etc. for free — nothing above needed to declare those.

For anything a method name can't express, this project writes an explicit JPQL
query:

```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("select a from Attendance a where a.id = :id")
Optional<Attendance> findByIdForUpdate(@Param("id") UUID id);
```

`@Lock(LockModeType.PESSIMISTIC_WRITE)` makes this a `SELECT ... FOR UPDATE` at the
SQL level — it locks the row until the current transaction commits, so a second
concurrent call to this same method has to wait. This project uses that lock in
exactly the places where two requests racing each other could otherwise both pass
a check they shouldn't both pass — see [Transactions & concurrency](#transactions--concurrency).

### Service and Service Implementation

The **Service** interface describes *what* a domain can do; the **Service
Implementation** (`service/impl/...ServiceImpl`) is *how*. This project splits
them for two reasons: a controller (or another service) can depend on the
interface without knowing the implementation detail, and it makes writing a pure
unit test easy — mock the repositories, construct the real `...ServiceImpl`
directly, no Spring context needed (see [Testing](#testing)).

This is where business rules actually live — capacity checks, ownership checks,
state-machine transitions, transaction boundaries. `attendance/service/impl/AttendanceServiceImpl.java`
is a good example to read end to end once you've gone through the request
walkthrough below.

### Mapper

A Mapper converts an Entity into a DTO (and sometimes back). This project keeps
mapping logic **out of both the entity and the controller** — it's its own small,
testable class.

Most mappers here are hand-written `@Component` classes (trivial field copies, or
copies plus one computed/conditional field):

```java
@Component
public class AttendanceMapper {
    public AttendanceResponse toResponse(Attendance attendance, boolean includeRecordedBy) {
        return new AttendanceResponse(
                attendance.getId(), attendance.getParticipationId(), attendance.getActionId(),
                attendance.getUserId(), attendance.getStatus(), attendance.getCheckedInAt(),
                attendance.getCheckedOutAt(), attendance.getCheckInMethod(),
                includeRecordedBy ? attendance.getRecordedByOrganizerId() : null);
    }
}
```

The `includeRecordedBy` flag is a real, deliberate detail: the checked-in
volunteer's own view of their attendance never shows who (if anyone) manually
recorded it, but the owning organizer's view does. This is exactly the kind of
"same entity, different DTO depending on who's asking" logic a mapper is for.

A few simpler mappers (e.g. `users/mapper/UserMapper.java`) use MapStruct instead
— an annotation processor that generates the same kind of mapping code at compile
time, for cases with no conditional/computed logic:

```java
@Mapper(componentModel = "spring")
public interface UserMapper {
    UserSummaryResponse toSummary(User user);
}
```

### Exception

This project's error strategy is one small class hierarchy, not scattered
`try/catch`/error-string logic. See [Error handling](#error-handling) for the full
picture — the short version: every domain defines its own exception classes
extending `common.exception.DomainException`, each carrying a stable error `code`
and an HTTP `status`; one central `@RestControllerAdvice` translates any of them
into a consistent JSON error shape.

### Security

The `common/security/` package is where authentication is implemented. See
[Authentication & security](#authentication--security) for the full walkthrough —
`SecurityConfig` wires the filter chain, `JwtAuthenticationFilter` reads and
verifies the bearer token on every request, `CurrentUserProvider` is the one seam
every controller uses to find out who's calling.

### Configuration

A few small `@Configuration` classes under `common/config/` set up cross-cutting
behavior not specific to any one domain — e.g. `TimeZoneConfig` pins the JVM's
default timezone to UTC at startup (so `Instant`/timestamp handling is never
accidentally timezone-dependent), and `OpenApiConfig` sets up the Swagger/OpenAPI
metadata. Configuration values themselves (database URL, JWT secret, CORS origins)
live in `application.yml`/`application-local.yml` — see
[Environment variables](#environment-variables).

## A complete request walkthrough: joining an action

Let's trace **"a volunteer joins an action"** from the browser all the way to
MySQL and back — `POST /api/v1/actions/{actionId}/participate`.

```text
1. Vue frontend
   ParticipationPanel.vue calls participationStore.join(actionId), which calls
   the frontend's participation.service.js, which POSTs to
   /api/v1/actions/{actionId}/participate with a bearer token in the
   Authorization header. (See frontend/README.md for this side of the chain.)

2. JwtAuthenticationFilter (runs before the controller, on every request)
   Reads the Authorization header, verifies the JWT's signature via
   AccessTokenService/TokenSigner, and — if valid — sets the Spring Security
   context so the rest of the request knows who's calling and what role they have.

3. ParticipationController.participate(actionId)
   @PreAuthorize("hasRole('VOLUNTEER')") — Spring Security checks this BEFORE the
   method body runs. A non-volunteer never reaches step 4.

4. Inside the controller method
   UUID userId = currentUserProvider.currentUserId();   // who is calling
   return participationService.join(userId, actionId);  // delegate immediately

5. ParticipationServiceImpl.join(userId, actionId)        — the real logic
   - actionRepository.findByIdForUpdate(actionId)         — locks the action row
   - checks the action is joinable (not DRAFT/CLOSED/CANCELLED/past-dated)
   - checks moderation status is APPROVED
   - checks the owning organization is APPROVED
   - checks the caller doesn't already have a CONFIRMED participation
   - counts CONFIRMED participations and compares against capacity
   - creates a new Participation entity, saves it via ParticipationRepository

6. ParticipationRepository.save(participation)
   Spring Data JPA / Hibernate translates this into a real SQL INSERT against
   the participations table.

7. MySQL
   The row is written. If the whole @Transactional method completes without an
   exception, it commits when the method returns; if anything throws, the whole
   transaction rolls back (see Transactions & concurrency).

8. Back in ParticipationServiceImpl
   participationMapper.toResponse(participation) turns the saved entity into a
   ParticipationResponse DTO — the entity itself never leaves this layer.

9. Back in the controller
   Spring serializes the ParticipationResponse to JSON automatically (Jackson) and
   returns it with the @ResponseStatus(HttpStatus.CREATED) (201) this endpoint declares.

10. Vue frontend
    participation.service.js receives the JSON, runs it through
    normalizeApiParticipation(), and the store updates its state — the UI reflects
    the new participation.
```

Real classes involved, if you want to read the actual code in order:
`ParticipationController` → `ParticipationService` (interface) →
`ParticipationServiceImpl` → `ActionRepository`/`ParticipationRepository` →
`ParticipationMapper` → `ParticipationResponse`.

## A second walkthrough: QR check-in

A more advanced flow, worth tracing once you're comfortable with the one above —
**a volunteer scanning an organizer's QR code**, `POST /api/v1/attendance/check-in/qr`.

```text
1. AttendanceController.checkInByQr(request)
   @PreAuthorize("hasRole('VOLUNTEER')"), then delegates to
   attendanceService.checkInByQr(currentUserId, request.token()).

2. AttendanceServiceImpl.checkInByQr(userId, token)
   a. QrTokenService.parse(token) — verifies the token's signature and expiry
      (it's a signed JWT, same signing mechanism as the access token — see
      Authentication & security). An expired-but-validly-signed token and a
      malformed/forged one get DIFFERENT error codes (expiredToken vs invalidToken).
   b. Looks up the real Action the token claims to be for, and the
      QrCheckInToken "current token pointer" row for that action — the decoded
      token's jti must match that row's token_id exactly, or the token is
      rejected as invalid (this is what makes regenerating a QR code invalidate
      the old one, even before it naturally expires).
   c. Checks the token's claimed organizerId actually matches the action's real
      owning organizer.
   d. Runs the shared AttendanceEligibility check (action not DRAFT/CANCELLED,
      moderation APPROVED, organization APPROVED) and the QR-only check-in
      window (30 minutes before the action's start time to 180 minutes after).
   e. Resolves the SCANNING VOLUNTEER'S OWN participation for that action from
      their authenticated identity — never from anything inside the QR payload.
      The QR code only ever identifies an action + organizer, never a person.
   f. Locks that participation row (SELECT ... FOR UPDATE) and checks no
      Attendance row exists for it yet.
   g. Creates and saves a new Attendance row (checkInMethod = QR).

3. Back through AttendanceMapper → AttendanceResponse → JSON → frontend,
   exactly like the participation walkthrough above.
```

The interesting parts here versus the simpler walkthrough: a cryptographic
signature check, a second "is this token still the current one" check against the
database, and an authorization check that deliberately ignores anything the
*client* claims and only trusts the *authenticated caller's own identity*. See
[QR check-in](#qr-check-in) below for the full model.

## Database & Flyway

MySQL 8, InnoDB, `utf8mb4`/`utf8mb4_0900_ai_ci` everywhere, `CHAR(36)`
application-generated UUID primary keys, `DATETIME(6)` UTC timestamps. Every table
has explicit foreign keys, a handful of `CHECK` constraints for invariants the
database itself should enforce (e.g. `attendance`'s
`CHECK (status <> 'CHECKED_OUT' OR checked_out_at IS NOT NULL)`), and indexes on
every foreign key that's queried directly.

**Flyway is the only thing allowed to create or change a table.** Hibernate is
configured with `ddl-auto: validate` — on startup it checks the schema matches
what the entities expect and fails fast if not, but it **never** creates or alters
a table itself. Every schema change is a plain versioned `.sql` file.

Current migrations, in order (`backend/src/main/resources/db/migration/`):

| File | Creates |
|---|---|
| `V1__foundation_and_auth_schema.sql` | `users`, `refresh_tokens` |
| `V2__organizations_schema.sql` | `organizations`, `organization_categories` |
| `V3__actions_schema.sql` | `actions`, `action_moderation`, `action_moderation_history`, the `v_public_actions` view |
| `V4__participations_schema.sql` | `participations` |
| `V5__attendance_and_qr_schema.sql` | `attendance`, `qr_check_in_tokens` |

**How it works**: on every backend startup, Flyway checks its own
`flyway_schema_history` table to see which migrations have already run, then
applies any new ones it finds, in strict numeric order. Once a migration has run,
its checksum is locked in.

**Never edit an already-applied migration file.** Flyway detects a checksum
mismatch and refuses to start rather than silently applying a changed script — this
is a safety feature, not a bug to work around. If a mistake needs fixing, write a
new migration that corrects it.

**Adding `V6`**: create `backend/src/main/resources/db/migration/V6__<description>.sql`
(capital `V`, the next number, **two** underscores, lowercase snake_case
description), following the exact conventions of `V5` — `CHAR(36)` UUID PKs,
`DATETIME(6)` timestamps, explicit FKs, `InnoDB`/`utf8mb4_0900_ai_ci`. Restart the
backend; Flyway applies it automatically.

## Authentication & security

**Authentication** answers "who are you?" **Authorization** answers "are you
allowed to do this?" **Ownership** answers a narrower question authorization alone
can't: "is this specific resource actually yours?" This project treats all three
as genuinely separate checks, and the third one is easy to forget if you've only
built apps with the first two.

### Authentication flow

1. **Register** (`POST /auth/register`) — hashes the password with BCrypt
   (`PasswordEncoderConfig`, strength 12), creates a `User` with role `VOLUNTEER`,
   and auto-logs the new user in (issues both tokens immediately).
2. **Login** (`POST /auth/login`) — verifies the password hash, issues an
   **access token** and a **refresh token**.
3. **Access token** — a signed JWT (`AccessTokenService`/`TokenSigner`/
   `Hs256TokenSigner`, HS256), carrying `sub` (user id), `role`, `status`, a random
   `jti`, and standard `iat`/`exp`. Default TTL: 15 minutes
   (`onehelp.jwt.access-token-ttl-minutes`). Sent as `Authorization: Bearer <token>`
   on every subsequent request; never persisted anywhere, purely stateless.
4. **Refresh token** — a separate, opaque, longer-lived token (default 30 days,
   `onehelp.jwt.refresh-token-ttl-days`), delivered as an HttpOnly cookie the
   frontend's JavaScript never reads directly. Only its SHA-256 hash is stored in
   the `refresh_tokens` table — never the raw value.
5. **`JwtAuthenticationFilter`** — runs once per request, before it reaches any
   controller. Reads the `Authorization` header, verifies the token, and if valid,
   populates the Spring Security context with the caller's identity and role. An
   invalid/missing token simply leaves the request unauthenticated — rejection
   (401) happens later, at the authorization layer.
6. **`CurrentUserProvider`** — the one seam every controller/service uses to find
   out who's calling:
   ```java
   public UUID currentUserId() {
       var authentication = SecurityContextHolder.getContext().getAuthentication();
       if (authentication == null || !authentication.isAuthenticated()) {
           throw new IllegalStateException(...);
       }
       return UUID.fromString(authentication.getName());
   }
   ```
   No controller ever accepts a `userId`/`organizerId` as a request parameter for
   "who is doing this" — it always comes from here, derived from the verified
   token. A client cannot claim to be someone else.

### Role authorization

`@PreAuthorize("hasRole('ORGANIZER')")` — either at class level (every method in
the controller requires that role) or method level (a controller mixing roles).
This runs *before* the method body, via Spring's method-security AOP.

### Why role authorization alone isn't enough

`@PreAuthorize("hasRole('ORGANIZER')")` proves the caller is *an* organizer — it
does **not** prove they own the specific action they're trying to touch. Every
organizer in the system passes that check. Ownership is a second, separate check
inside the service, on every single request:

```java
private Action loadOwnedAction(UUID organizationId, UUID actionId) {
    Action action = actionRepository.findById(actionId).orElseThrow(AttendanceNotOwnerException::new);
    if (!action.getOrganizationId().equals(organizationId)) {
        throw new AttendanceNotOwnerException();
    }
    return action;
}
```

The `organizationId` here is never taken from the request — it's resolved from
`CurrentUserProvider`'s verified identity first (`organizationRepository.findByOrganizerUserId(callerId)`),
*then* compared against the action's real owner. An id in a URL path or request
body is only ever a lookup key, never proof of ownership by itself.

### The 404-vs-403 convention

When an organizer tries to touch an action that exists but belongs to someone
else, this project returns **404, not 403** — deliberately. Returning 403 would
confirm "this id exists, you're just not allowed to see it," leaking information
about other organizations' data. Returning 404 makes "doesn't exist" and "exists
but isn't yours" indistinguishable from the outside. This is consistent everywhere
ownership is checked, across every domain.

## Roles

Exactly three:

```java
public enum UserRole {
    VOLUNTEER,
    ORGANIZER,
    ADMINISTRATOR
}
```

**There is no `MODERATOR`** — an earlier planning document mentioned one, but it
was never built and is permanently rejected (see
`docs/backend-architecture/architecture-decisions.md`, ADR-18). Don't design new
code around it.

**Volunteer → Organizer**: only through a real application/approval workflow —
`POST /organizer-applications` (volunteer submits), `POST
/admin/organizations/{id}/approve` (administrator approves). There is no direct
role-edit endpoint anywhere; approval is the only path.

**Organizer → Volunteer (demotion)**: either self-service
(`POST /organizations/me/demote`) or administrator-triggered
(`POST /admin/organizations/{id}/demote`) — both routes call the exact same shared
`OrganizerDemotionService.demote()`. This is **destructive and cascading** — worth
stating plainly rather than glossing over:

Inside one transaction, in this order: delete the organization's `attendance` rows
→ delete its `qr_check_in_tokens` rows → delete its `participations` rows → delete
its `actions` rows → delete the `organizations` row itself → reset the user's role
back to `VOLUNTEER` → revoke every one of their refresh tokens (forcing
re-authentication). A volunteer's participation/attendance history in some *other*
organization's actions is completely unaffected — only rows belonging to *this*
organization's own actions are touched. This ordering (attendance/QR before
participations) matters for a subtle reason documented in
`docs/reports/2026-08-27-attendance-and-qr-backend-integration.md` § Bugs Found —
worth reading if you're modifying this cascade.

## Domain model

Seven backend domains exist; two frontend-facing domains (Reports, Admin Activity)
remain mocked and have **no backend implementation at all** — no controller, no
entity, no migration. Don't assume otherwise from an older doc.

### Authentication

Purpose: account creation and session management. Main entities: `User`,
`RefreshToken`. No separate lifecycle/status beyond `AccountStatus` (`ACTIVE`/
`SUSPENDED`). Key rule: refresh tokens are stored only as a SHA-256 hash, rotated
on every use, and revoked on password-relevant events.

### Users

Purpose: the account itself, its role, and admin-facing user management. Main
entity: `User`. Statuses: `AccountStatus` (`ACTIVE`, `SUSPENDED`). Key rule: an
administrator cannot suspend their own account (`SelfSuspensionNotAllowedException`).

### Organizations

Purpose: the entity an organizer represents; the application/approval workflow
that creates one. Main entities: `Organization`, `OrganizationStatus` (`PENDING`,
`APPROVED`, `REJECTED`, `SUSPENDED`), `OrganizationType`. Key rule: exactly one
organizer per organization, enforced by the promotion/demotion workflow, never by
direct editing.

### Actions

Purpose: the actual volunteering opportunities. Main entities: `Action`
(`ActionLifecycleStatus`: `DRAFT`, `PUBLISHED`, `CLOSED`, `CANCELLED` — organizer-
managed) and `ActionModeration` (`ActionModerationStatus`: `PENDING_REVIEW`,
`APPROVED`, `REJECTED`, `HIDDEN` — admin-managed, a *separate* state machine from
lifecycle). Public visibility requires `lifecycleStatus` in (`PUBLISHED`,
`CLOSED`) **and** `moderationStatus = APPROVED` **and** the owning organization
`APPROVED` — enforced by the `v_public_actions` database view, not application
code, so it can never drift.

### Participation

Purpose: who registered for an action. Main entity: `Participation`
(`ParticipationStatus`: `CONFIRMED`, `CANCELLED`). Key rule: capacity is enforced
by locking the action row for the entire check-then-insert (see
[Transactions & concurrency](#transactions--concurrency)); cancelling never deletes
a row, it flips status; rejoining after a cancellation always inserts a brand-new
row rather than reviving the old one, so history is never lost.

### Attendance

Purpose: who actually showed up. Main entity: `Attendance`
(`AttendanceStatus`: `CHECKED_IN`, `CHECKED_OUT`). See
[Participation vs. Attendance](#participation-vs-attendance) below — this is
important enough to get its own section.

### QR Check-In

Purpose: the secure mechanism by which a check-in actually happens. Main entity:
`QrCheckInToken` (not attendance data itself — just the "current valid token"
pointer for one action). See [QR check-in](#qr-check-in) below.

### Reports & Admin Activity — not yet implemented

No backend code exists for either. The frontend still reads/writes its own
`localStorage`-backed mock data for both. Do not write documentation, code, or
comments implying otherwise.

## Participation vs. Attendance

This distinction matters enough to spell out explicitly, because the two are easy
to conflate:

```text
Participation = the volunteer registered/joined the action.
Attendance    = the volunteer actually arrived and checked in.
```

They are deliberately **separate database concepts**, not one status field with
more values:

```text
User
  │  joins
  ▼
Participation ──────belongs to────▶ Action

Participation
  │  (once CONFIRMED, and the volunteer actually checks in)
  ▼
Attendance
```

A `Participation` can exist with **no** `Attendance` (registered, never showed
up). An `Attendance` can **never** exist without a `CONFIRMED` `Participation` — a
volunteer who cancelled their registration cannot check in, and there is no way to
create an `Attendance` row that doesn't reference a real, confirmed
`Participation`. This is enforced both in application logic (`AttendanceServiceImpl`
requires a `CONFIRMED` participation before creating any attendance row) and at
the database level (`attendance.participation_id` is a foreign key to
`participations.id`, `UNIQUE`, so at most one attendance row can ever exist per
participation).

Why keep them separate instead of adding a `CHECKED_IN` value to
`ParticipationStatus`? Because they answer genuinely different questions and can
change independently — an action can be cancelled after a volunteer already
checked in (the historical `Attendance` row survives untouched, deliberately —
attendance is historical data, never retroactively altered by a later action-level
change), and an organizer might check a volunteer out (`CHECKED_OUT`) without that
having any bearing on whether their original registration is still "confirmed."
Collapsing both concepts into one status enum would make either transition
awkward or ambiguous.

## QR check-in

**Conceptually, first:**

1. An organizer generates a QR code for their action — this is a request to the
   backend, not something computed client-side.
2. A volunteer scans it with their phone camera.
3. The scanned data is a signed token — cryptographically proof against tampering,
   but the volunteer's *identity* is never inside it. The QR only ever identifies
   *which action* and *which organizer* issued it.
4. The backend validates the token, and separately resolves "who is scanning" from
   the volunteer's own authenticated session (their bearer token) — never from
   anything the QR payload claims.
5. The volunteer's participation for that action must be `CONFIRMED` — a cancelled
   or nonexistent registration can't check in.
6. Duplicate check-in is impossible — at most one `Attendance` row per
   participation, enforced at two independent layers (see
   [Transactions & concurrency](#transactions--concurrency)).
7. The token expires after a short, fixed window. Regenerating it (the organizer
   asking for a fresh code) immediately invalidates the previous one, even if it
   hadn't expired yet.
8. An organizer can also check a volunteer in **manually** (no QR at all — useful
   if a scan fails, or a volunteer has no working camera), and can check a
   volunteer **out** once checked in.

**Implementation details** (no real token values shown — see
`docs/backend-discovery/api-attendance-and-qr.md` for the complete, current
contract):

- The token is a signed HS256 JWT — the exact same signing mechanism
  (`TokenSigner`) the access token uses, just with different claims (`actionId`,
  `organizerId`, `jti`) and a much shorter TTL (10 minutes).
- `QrCheckInToken` is a tiny "current token pointer" table — one row per action,
  always fully overwritten on regenerate, storing only the current token's `jti`
  (not the signed JWT itself — the raw token is never persisted anywhere). A
  scanned token's `jti` must match this row's value exactly, or it's rejected —
  this is what makes regeneration invalidate the previous token even before its
  own expiry.
- Endpoints: `POST /organizer/actions/{id}/qr-token` (generate/regenerate),
  `GET /organizer/actions/{id}/qr-token` (check for an active session — always
  404s by design, since the raw token is never stored to return),
  `POST /attendance/check-in/qr` (volunteer scan), `POST /attendance/validate-token`
  (resolve a token to its action without checking in — used for a "confirm before
  checking in" screen), `POST /attendance/check-in/manual` (organizer, on one of
  their own confirmed participants), `POST /attendance/{id}/check-out`.
- Manual check-in never enforces the QR check-in time window — that window exists
  specifically to constrain unattended self-service scanning; an organizer
  physically present making the call is trusted with more discretion.

## Transactions & concurrency

`@Transactional` (Spring's declarative transaction management) wraps a method (or
every method in a class, at class level) so that every database operation inside
it either **all** commits together, or **all** rolls back together if any
exception is thrown. This project puts `@Transactional` on the `...ServiceImpl`
classes — never on controllers or repositories directly (repositories that need
their own standalone transaction, like a bulk `deleteBy...` call, declare it
explicitly on the repository method instead).

Two kinds of protection are used together, deliberately, in every place a race
condition matters:

- **Application-level validation** — a business rule checked in Java code (e.g.
  "is there still capacity?"). On its own, this is vulnerable to a race: two
  requests could both read "capacity available" before either has written
  anything.
- **Database-level constraints** — a `UNIQUE` index, a `CHECK` constraint. These
  are enforced by MySQL itself, and can never be bypassed by any application
  code, buggy or not — the final guarantee.

This project's actual pattern is: use a **pessimistic row lock**
(`SELECT ... FOR UPDATE`, via `@Lock(LockModeType.PESSIMISTIC_WRITE)`) to make the
application-level check itself race-free, *and* keep the database constraint as an
independent backstop in case the lock is ever bypassed or the logic has a bug.
Neither one alone is considered sufficient.

**Real example 1 — participation capacity** (`ParticipationServiceImpl.join`):
locks the `actions` row for the entire "count confirmed participations, compare
against capacity, insert if there's room" sequence — two volunteers racing for the
very last spot can never both succeed. The database's own generated-column unique
index on `(user_id, action_id)` for confirmed rows is the independent backstop,
caught via a `DataIntegrityViolationException` if it's ever hit.

**Real example 2 — duplicate check-in** (`AttendanceServiceImpl`): locks the
target `participations` row for the entire "does an attendance row already exist,
if not insert one" sequence — a double-tap, or a QR-scan racing a manual check-in
for the same participation, can never both create an `Attendance` row. `UNIQUE
(participation_id)` on the `attendance` table is the backstop.

**Real example 3 — organizer demotion cascade** (`OrganizerDemotionServiceImpl.demote`):
locks the `organizations` row first, then deletes across five tables and resets
the user's role, all inside one transaction — if anything fails partway, nothing
is left half-deleted.

## Error handling

Every domain-specific error extends one abstract base:

```java
public abstract class DomainException extends RuntimeException {
    private final String code;       // stable, dot-namespaced, e.g. "attendance.alreadyCheckedIn"
    private final HttpStatus status; // the HTTP status this maps to
}
```

A concrete example — one class per distinct error:

```java
public class AttendanceAlreadyCheckedInException extends DomainException {
    public AttendanceAlreadyCheckedInException() {
        super("attendance.alreadyCheckedIn", HttpStatus.CONFLICT, "This participant has already checked in.");
    }
}
```

One central `@RestControllerAdvice`, `GlobalExceptionHandler`, catches every
exception a controller can throw and turns it into the same JSON shape:

```json
{
  "timestamp": "2026-08-27T09:16:40.19Z",
  "status": 409,
  "code": "attendance.alreadyCheckedIn",
  "message": "This participant has already checked in.",
  "fieldErrors": null,
  "traceId": "f388560c-..."
}
```

`code` is what the frontend actually branches on (see `frontend/README.md` §
API normalization) — `message` is a safe, generic fallback, never leaked internal
detail. A stack trace, exception class name, or SQL fragment never reaches the
client for *any* exception, including ones this project didn't anticipate — the
handler's catch-all maps any unrecognized `Exception` to a generic 500
`common.unexpectedError`.

Other paths `GlobalExceptionHandler` handles: Bean Validation failures
(`MethodArgumentNotValidException`/`ConstraintViolationException`) → 422
`validation.failed` with a `fieldErrors` map; a malformed request body → 422
`validation.failed`; an `@Version` mismatch (`OptimisticLockingFailureException`)
→ 409 `common.staleWrite`; a `@PreAuthorize` rejection
(`AuthorizationDeniedException`) → 403 `common.forbidden`.

## Testing

Two layers, both real — this project has never used mocked-database tests or
H2/Testcontainers for integration coverage:

- **Unit tests** (`...ServiceImplTest`) — `@ExtendWith(MockitoExtension.class)`,
  every repository/collaborator `@Mock`ed, the real `...ServiceImpl` constructed
  directly (no Spring context, fast). Assertions via AssertJ
  (`assertThat`/`assertThatThrownBy`).
- **Integration tests** (`...IntegrationTest`) — `@SpringBootTest(webEnvironment =
  RANDOM_PORT)`, `@ActiveProfiles("test")`, against a **real MySQL** database
  (`onehelp_test`, configured in `application-test.yml` — if no MySQL is reachable,
  these tests fail to even start their Spring context; they are never silently
  skipped or faked). Uses `TestRestTemplate` for genuine HTTP round trips —
  register real users, get real tokens, hit real endpoints. Concurrency claims
  (like the ones in the previous section) are proven with a real
  `ExecutorService`/`CountDownLatch` two-thread test, not just asserted in prose.

```bash
./mvnw test           # unit tests only
./mvnw clean verify   # everything, including real-MySQL integration tests
```

`./mvnw clean verify` is what actually matters — it's what runs before every
phase is considered done, and what CI would run. As of the Attendance & QR phase:
279 tests, 0 failures, against a real `onehelp_test` schema.

No Vitest — the backend is Java-only; frontend testing conventions (if any) are
documented in `frontend/README.md`.

## How to add a new backend feature

This is this project's own established workflow (see any `docs/reports/*.md` for a
worked example), not a Spring rule carved in stone:

1. Decide the domain model — what entity/entities, what enums, what the lifecycle
   looks like.
2. Write a new Flyway migration (`V<next>__<description>.sql`) — see
   [Database & Flyway](#database--flyway).
3. Create the `@Entity` class(es).
4. Create any enums the entity needs (`@Enumerated(EnumType.STRING)`).
5. Create the `Repository` interface(s).
6. Create request/response DTOs (`record`s).
7. Create the `Mapper`.
8. Create the domain's exception classes, extending `DomainException`.
9. Create the `Service` interface.
10. Create the `ServiceImpl` — this is where the actual business rules and
    `@Transactional` boundaries go.
11. Create the `Controller` — thin, delegates immediately.
12. Add authorization — `@PreAuthorize` for role checks, an ownership check inside
    the service for anything resource-specific (see
    [Authentication & security](#authentication--security)).
13. Add unit tests (mocked) and integration tests (real MySQL).
14. Wire the frontend's real service/store to the new endpoints (see
    `frontend/README.md`).
15. Only once the real flow works end to end, delete the corresponding frontend
    mock — never leave dead mock code "just in case."

## Environment variables

Every variable the backend actually reads (`application.yml`/
`application-local.yml`/`application-test.yml`) — **never commit real values**,
only ever placeholders like below (`backend/.env.example` has the same list with
inline comments):

| Variable | Purpose | Local default |
|---|---|---|
| `DB_HOST` | MySQL hostname | `localhost` |
| `DB_PORT` | MySQL port | `3306` |
| `DB_NAME` | Database name | `onehelp` |
| `DB_USERNAME` | MySQL user the app connects as (never `root`) | `onehelp` |
| `DB_PASSWORD` | That user's password | *(required, no default)* |
| `JWT_SECRET` | Signs/verifies JWTs — must be ≥32 characters, the app refuses to start otherwise | *(required, no default)* |
| `CORS_ALLOWED_ORIGINS` | Comma-separated frontend origins allowed to call the API from a browser | `http://localhost:5173` |

See `backend/README_LOCAL.md` for exactly how to generate a real local
`JWT_SECRET` and set up the database user these connect to.
