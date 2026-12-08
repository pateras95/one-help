# OneHelp — Claude Code Instructions

## Project overview

OneHelp is a responsive web application that connects volunteers with verified social, environmental, health and emergency-support actions. This repository holds the whole product: `frontend/` (Vue), `backend/` (Spring Boot), `docs/`. Most of the rules below were written for the frontend; backend conventions live in `backend/README.md` and `docs/backend-architecture/`.

**Current state: every domain is live on the real backend** — authentication, users & roles, organizations & organizer applications, actions, participation, attendance & QR check-in, reports, admin activity and notifications. The frontend calls the real API (`/api/v1/**`); there is no mock data layer left except an optional local-mock fallback for authentication (`VITE_DATA_SOURCE=mock`). The contracts are in `docs/backend-discovery/api-*.md`; the product-level overview is in `README.md` / `README.el.md`.

Roles: **Volunteer, Organizer, Administrator** only. There is **no Moderator role** (permanently out of scope, ADR-18 in `docs/backend-architecture/architecture-decisions.md`). There is no generic role-change endpoint: a volunteer becomes an organizer only through the approved-application workflow, and an organizer reverts to a volunteer only through the transactional demotion operation (`OrganizerDemotionService.demote()`) — never a direct role edit.

**The product is deployed** (Cloudflare Pages + Render + TiDB Cloud, free tiers). Before changing anything that touches deployment, environment variables, the Dockerfile, CI, migrations or the database, read [Production & deployment](#production--deployment) below and `docs/production-infrastructure.md`.

## Permanently excluded features

The following are permanently out of scope for this project, in any phase, and must never be implemented, stubbed, routed, or referenced as planned work:

* Certificates
* Certificate generation
* PDF certificates
* Exports of any kind
* CSV export
* Excel export
* Participant export
* Payments
* Donations
* Payment integrations
* Payment providers

Rules for these excluded features:

* Do not implement them, even partially or behind a flag.
* Do not create placeholders, routes, buttons, services, stores, or TODOs for them.
* Do not propose them in a "Suggested Next Feature" section or any other forward-looking note.
* Do not add dependencies that exist primarily to support them (e.g. PDF generation, spreadsheet export, payment SDKs).
* If a future request explicitly asks for one of these, point back to this section rather than implementing it, and ask the user to confirm they want to permanently change project scope before proceeding.

## Permanent organization ownership rule

The relationship between an organizer and an organization is permanently one-to-one:

* One organizer (user) owns exactly one organization.
* One organization has exactly one organizer.

This project will never support, in any phase:

* Multiple organizers per organization
* Manager invitations
* Additional organization managers or team members
* Organization teams of any kind
* One organizer owning multiple organizations

Rules for this permanent constraint:

* Do not implement, stub, or route toward any of the above, even partially or behind a flag.
* Do not reserve enum values, fields, or comments implying a future multi-manager/multi-organizer feature.
* Do not propose any of the above in a "Suggested Next Feature" section or any other forward-looking note.
* A user becomes an organizer only by submitting an organization application that an administrator approves (`POST /api/v1/admin/organizations/{id}/approve`, real backend). An organizer only ever reverts to a volunteer through the shared, transactional demotion operation — self-service (`POST /api/v1/organizations/me/demote`) or administrator-triggered (`POST /api/v1/admin/organizations/{id}/demote`), both backed by the same `OrganizerDemotionService.demote()` — never a direct role edit.
* If a future request explicitly asks for one of these, point back to this section rather than implementing it, and ask the user to confirm they want to permanently change project scope before proceeding.

## Technology stack

Use:

* Vue 3
* JavaScript
* Vite
* Vuetify 4
* Pinia
* Vue Router
* Composition API
* `<script setup>`
* Axios
* Vue I18n
* Vitest
* ESLint
* Prettier
* Progressive Web App support

Do not use TypeScript.

Do not create:

* `.ts` files
* `.tsx` files
* TypeScript interfaces
* TypeScript types
* `tsconfig.json`
* `vue-tsc` configuration
* `<script setup lang="ts">`

Do not replace the selected stack without explicit approval.

## JavaScript standards

Use modern JavaScript with ES modules.

Always use:

* `const` by default
* `let` only when reassignment is required
* `async/await` for asynchronous operations
* optional chaining where useful
* nullish coalescing where appropriate
* destructuring where it improves readability
* named functions for important reusable logic
* clear JSDoc comments for complex reusable functions

Avoid:

* `var`
* deeply nested callbacks
* duplicated logic
* global mutable state
* unclear abbreviations
* overly large functions
* silent error handling

Use JSDoc when a service, composable or utility has a non-obvious contract.

Example:

```js
/**
 * Returns volunteering actions matching the provided filters.
 *
 * @param {Object} filters
 * @param {string|null} filters.category
 * @param {number|null} filters.distance
 * @returns {Promise<Array>}
 */
export async function getActions(filters) {
  return []
}
```

## Vue conventions

Always use Vue 3 Composition API with `<script setup>`.

Component structure:

```vue
<script setup>
</script>

<template>
</template>

<style scoped>
</style>
```

Do not use:

* Vue 2 syntax
* Options API unless explicitly requested
* Class-based components
* TypeScript syntax
* Business logic directly inside templates

Component filenames must use PascalCase.

Examples:

* `ActionCard.vue`
* `ActionFilters.vue`
* `VolunteerProfileForm.vue`
* `AppNavigation.vue`

Composable filenames must start with `use`.

Examples:

* `useAuth.js`
* `useActionFilters.js`
* `useQrScanner.js`
* `useNotifications.js`

Pinia store filenames should follow:

* `auth.store.js`
* `actions.store.js`
* `attendance.store.js`

Service filenames should follow:

* `auth.service.js`
* `actions.service.js`
* `attendance.service.js`

## Architecture

Use feature-oriented architecture.

Recommended structure:

```text
src/
├── assets/
│   ├── branding/
│   ├── icons/
│   └── images/
├── components/
│   ├── common/
│   ├── feedback/
│   ├── forms/
│   └── layout/
├── composables/
├── config/
├── features/
│   ├── actions/
│   │   ├── components/
│   │   ├── mocks/
│   │   ├── services/
│   │   ├── stores/
│   │   └── views/
│   ├── auth/
│   ├── attendance/
│   ├── organizations/
│   └── profile/
├── layouts/
├── mocks/
├── plugins/
├── router/
├── services/
├── stores/
├── styles/
├── utils/
├── views/
├── App.vue
└── main.js
```

Feature-specific components, services, stores and mock data must remain inside the appropriate feature directory.

Only genuinely reusable components should be placed in global folders.

## Domain terminology

Use `Action` as the source-code term for a volunteering activity.

Primary domain entities:

* User
* Volunteer
* Organization
* Action
* ActionCategory
* Participation
* CheckIn
* Location
* Notification

Do not use `Event` as the primary domain name because it can be confused with browser events.

## Components

Keep components small and focused.

A component should primarily handle:

* presentation
* user interaction
* local UI state
* emitting events

Move shared or complex logic into:

* composables
* Pinia stores
* service modules
* utility functions

Do not make API or mock service calls directly inside purely presentational components.

## State management

Use Pinia only for state shared across multiple screens or unrelated components.

Examples of appropriate Pinia state:

* current user
* authentication state
* selected organization
* global action filters
* notifications
* theme preferences

Keep local UI state inside components.

Examples:

* dialog visibility
* selected tab
* expansion panel state
* temporary form state
* local loading indicator

Do not place every value inside a Pinia store.

## Data layer

Data comes from the real backend through service modules (`features/*/services/*.service.js`) built on the shared `httpClient` (`services/http.js`). Keep the layering: views → stores/composables → services → `httpClient`. Do not call Axios from components, and do not add mock data or localStorage fallbacks for domains that are already on the real backend (only authentication keeps an optional mock mode, selected by `VITE_DATA_SOURCE=mock`).

The base URL is configurable and differs per environment:

```env
# local dev (.env.local)
VITE_API_BASE_URL=http://localhost:8080/api/v1
# production build (.env.production) — same-origin, proxied to the backend
VITE_API_BASE_URL=/api/v1
```

Maintain an `.env.example` file.

Never commit:

* real API keys
* passwords
* tokens
* private URLs
* secrets

## Authentication

Authentication is live against the real backend — the access token lives only in memory (`services/authSession.js`), never localStorage/sessionStorage/IndexedDB/a frontend-created cookie; the refresh token is an HttpOnly cookie the frontend never reads. `httpClient` uses `withCredentials: true`, a bearer-token request interceptor and a silent-refresh response interceptor (see `features/auth/services/auth.service.js`). Setting `VITE_DATA_SOURCE=mock` falls back to local mock auth (the session then does not survive a reload).

Roles: Visitor (not signed in), Volunteer, Organizer, Administrator. Authorization is enforced by the backend; frontend route guards are for user experience only and must not be described as real security.

## Routing

Use separate route groups where appropriate:

* public routes
* authentication routes
* volunteer routes
* organizer routes
* administration routes

Use lazy-loaded route components.

Include:

* page titles
* route metadata
* authentication metadata
* role metadata where needed
* a not-found route

Do not place all routes inside one large unstructured file if the application grows.

## Responsive design

The application is mobile-first.

Support:

* Mobile: 320px and above
* Tablet: 768px and above
* Desktop: 1280px and above

Every screen must work correctly in a mobile browser.

Use:

* Vuetify responsive utilities
* Vuetify grid
* `useDisplay()`
* touch-friendly buttons
* responsive spacing
* mobile-specific navigation where appropriate

Avoid horizontal scrolling unless intentionally required.

Do not simply shrink desktop layouts for mobile.

## Accessibility

Target WCAG 2.2 AA.

Always include:

* semantic HTML
* keyboard-accessible interactions
* visible focus states
* accessible labels
* sufficient contrast
* descriptive button labels
* form validation messages
* meaningful image alternative text
* loading states
* empty states
* error states

Do not communicate meaning through color alone.

## Styling and branding

Use Vuetify 4 as the main UI framework.

Keep brand colors inside the central Vuetify theme configuration.

Initial brand direction:

* Deep blue for trust
* Teal for support and collaboration
* Green for environment and positive action
* White or light neutral surfaces
* Dark navy body text
* Rounded but professional components
* Clean and friendly interface

Avoid:

* excessive gradients
* excessive shadows
* unnecessary animations
* hard-coded colors in many components
* inconsistent spacing

## Internationalization

The UI is bilingual (Greek is the primary language) using Vue I18n. Do not hard-code user-facing strings in components; add them to the locale files for both languages.

## Error handling

Every asynchronous feature must support:

* loading state
* success state
* empty state
* error state

Do not hide errors silently.

Use reusable feedback components for:

* loading
* empty data
* errors
* confirmations

## QR check-in

QR check-in is live against the real backend (`docs/backend-discovery/api-attendance-and-qr.md`).

The actual flow:

1. The organizer generates/displays a QR code for their action (`POST
   /organizer/actions/{id}/qr-token`) — the volunteer never generates their own QR
   code; they scan the organizer's.
2. The volunteer opens the scanner screen and scans the organizer's QR code.
3. The frontend extracts the token and calls `POST /attendance/validate-token` to
   resolve it to an action before confirming.
4. The real backend validates the token's signature, expiry, current-ness (a
   regenerated token invalidates the previous one), and the claimed organizer against
   the action's real owner.
5. A success or error state is displayed.
6. Attendance history is updated through the real backend (`POST
   /attendance/check-in/qr`, surfaced via `GET /attendance/me` and the organizer's
   own `GET /organizer/actions/{id}/attendance`).

No sensitive personal information is encoded in the QR token — it carries only
`actionId`/`organizerId`/`jti`, never a participant identity, password, or session
token.

The QR token is a signed JWT (HS256, reusing the same signer the access token uses),
never a plain numeric database ID.

## Testing

Use Vitest for meaningful frontend logic.

Prioritize tests for:

* composables
* Pinia stores
* filtering
* validation
* utility functions
* asynchronous mock services
* state transitions

Do not write tests that only verify static text or implementation details.

Before completing a task, run when available:

```bash
npm run lint
npm run test:unit
npm run build
```

Report any command that fails or cannot be executed.

## Git rules

Use branches such as:

```text
feature/*
fix/*
docs/*
refactor/*
```

Use Conventional Commits:

```text
feat:
fix:
docs:
refactor:
test:
chore:
```

Do not:

* commit automatically
* push automatically
* merge branches automatically
* change Git configuration
* delete branches

Only perform Git write operations when explicitly requested.

## Task process

Before modifying files:

1. Inspect relevant project files.
2. Summarize the current implementation.
3. Propose a focused change.
4. List files that will be created or modified.
5. Identify possible risks.

During implementation:

1. Make small, coherent changes.
2. Avoid unrelated refactoring.
3. Preserve existing behavior.
4. Use modern JavaScript.
5. Add tests where useful.

After implementation, follow the "Feature completion reports" rule below.

## Feature completion reports

After every completed feature or phase, Claude must:

1. Return a concise report in the terminal response.
2. Save the same report as a Markdown file inside `docs/reports/` (create the folder if it does not exist).

Filename format:

```text
YYYY-MM-DD-feature-slug.md
```

Report sections, in this exact order and with no others added:

```markdown
# Phase Report — Feature Name

## Summary

## Files Created

## Files Modified

## Files Removed

## Folder Structure

## Packages Installed

## Build Result

## Lint Result

## Test Result

## Manual Verification

## Remaining TODO

## Suggested Next Feature
```

Rules:

* Do not include an Architecture Decisions section.
* Do not include full source files.
* Do not include full git diffs.
* Mention every file created, modified or removed.
* Record the exact validation commands run.
* Record failures honestly.
* Keep reports concise but sufficiently detailed.
* Do not overwrite earlier reports — each feature gets its own dated file.
* Reports must be committed only when the user later explicitly requests a Git commit.
* Creating the report file itself is part of completing each feature, not an optional extra step.

## Production & deployment

Live setup (free tiers, no custom domain) — full details, URLs, where each secret lives and troubleshooting are in **`docs/production-infrastructure.md`**; from-scratch setup is in `docs/deployment-free-tier.md`.

| Part | Where |
|---|---|
| Frontend | Cloudflare Pages, project `onehelp` → https://onehelp-1wo.pages.dev (deployed by the `deploy-frontend` GitHub Action) |
| Backend | Render, service `onehelp-backend` (Free, Docker, built from `backend/Dockerfile`, auto-deploys `main` after CI) → https://onehelp-backend.onrender.com |
| Database | TiDB Cloud Starter, cluster `onehelp` (Frankfurt), database `onehelp`; schema managed by Flyway on backend start-up |
| CI / automation | GitHub Actions in `.github/workflows/` (`ci`, `deploy-frontend`, `db-preflight`, `keepalive`) |

Rules:

* The browser talks only to the Pages domain; `/api/*` is proxied to Render by `frontend/functions/api/[[path]].js`. Keep it that way — the refresh cookie is `SameSite=Strict` and must stay first-party.
* Secrets and environment values live only in the Render, Cloudflare and GitHub dashboards. Never commit them or paste them into docs or chat.
* The backend must run on a 512 MB instance: keep `application-prod.yml` / the Dockerfile `JAVA_TOOL_OPTIONS` sized for it, and keep the Hikari pool small.
* The Dockerfile builds with a `maven:` image, not `./mvnw` — `mvnw` needs `unzip`, which the `eclipse-temurin` image lacks.
* TiDB is MySQL-*compatible*, not MySQL. Run the `db-preflight` workflow before merging new Flyway migrations, and never edit an applied migration — add a new one.
* Changing a Cloudflare Pages variable only takes effect after a new `deploy-frontend` run.
* If you change production setup (hosting, env vars, workflows, URLs), update `docs/production-infrastructure.md` and the "Production deployment" section of `README.md` **and** `README.el.md` in the same change.

## Documentation upkeep

* `README.md` and `README.el.md` (and every other paired README) are kept in sync — change both together.
* Production facts belong in `docs/production-infrastructure.md`; do not scatter them across other files.
* Reports in `docs/reports/` are historical and not edited retroactively.

## Working style

Work in small, reviewable phases and do not mix unrelated changes in one task.
