[🇬🇧 English](README.md) | [🇬🇷 Ελληνικά](README.el.md)

# OneHelp — Frontend

Vue 3 web application for volunteers, organizers, and administrators. Plain
JavaScript — no TypeScript anywhere in this project.

For the full local setup (installing Node, cloning, environment files, running
everything together with the backend and MySQL), see
**[`backend/README_LOCAL.md`](../backend/README_LOCAL.md)** — that is the single
source of truth for local setup across the whole repository. This document covers
the frontend's architecture and conventions once you're up and running.

## Table of contents

- [Stack](#stack)
- [Quick start](#quick-start)
- [Folder structure](#folder-structure)
- [Feature-oriented architecture](#feature-oriented-architecture)
- [Request flow: View → Store → Service → HTTP → API](#request-flow-view--store--service--http--api)
- [API normalization](#api-normalization)
- [Authentication](#authentication)
- [Role-based routing](#role-based-routing)
- [Localization](#localization)
- [Map](#map)
- [QR check-in](#qr-check-in)
- [Environment configuration](#environment-configuration)
- [Adding a new feature](#adding-a-new-feature)

## Stack

| Piece | What it's for |
|---|---|
| [Vue 3](https://vuejs.org/) | Component framework — `<script setup>` composition API throughout, no Options API |
| [Vite](https://vitejs.dev/) | Dev server and build tool (port `5173`, pinned in `vite.config.js`) |
| [Vuetify 3](https://vuetifyjs.com/) | Material component library — auto-imported (`vite-plugin-vuetify`), so `.vue` files use `<VBtn>`, `<VDialog>`, etc. with no explicit import |
| [Pinia](https://pinia.vuejs.org/) | State management — one store per domain feature, plus a couple of app-global stores |
| [Vue Router](https://router.vuejs.org/) | Routing, with a global navigation guard for auth/role checks |
| [Vue I18n](https://vue-i18n.intlify.org/) | Greek/English localization |
| [Axios](https://axios-http.com/) | HTTP client — one shared instance for every real backend call |
| [Leaflet](https://leafletjs.com/) | The Actions Map and the location picker |
| `qrcode` / `vue-qrcode-reader` | Rendering an organizer's check-in QR code / scanning it as a volunteer |

No TypeScript, no state-management library other than Pinia, no CSS framework other
than Vuetify's own. Node `>=22` is required (`package.json`'s `engines.node`).

## Quick start

```bash
cd frontend
npm install
npm run dev      # http://localhost:5173
```

Other commands:

```bash
npm run build     # production build to dist/
npm run preview   # serve the production build locally
npm run lint      # eslint . --ext .js,.vue
```

You'll need `frontend/.env.local` (copied from `.env.example`) pointing at a running
backend — see [Environment configuration](#environment-configuration) below, or the
full walkthrough in `backend/README_LOCAL.md`.

## Folder structure

```text
frontend/src/
├── features/       Domain-oriented modules — see below, this is where most code lives
├── components/     Cross-feature reusable UI (common/, feedback/, layout/)
├── views/          Generic top-level pages with no single feature owner (Home, 404, Unauthorized)
├── layouts/        Page shells picked per-route (AuthLayout, DefaultLayout)
├── router/         Router instance, the auth/role navigation guard, route tables
├── stores/         Pinia stores not owned by one feature (locale, notifications)
├── services/       The shared HTTP client, the in-memory token bridge, and API normalizers
├── locales/        vue-i18n message dictionaries (el/, en/), one file per feature
├── plugins/        Vue plugin setup called from main.js (i18n, vuetify)
├── constants/      App-wide lookup tables (roles, routes, action categories)
├── config/         Small runtime config objects — branding tokens, map tile config
├── utils/          Small generic helpers with no feature affinity (date formatting, etc.)
└── styles/         Global CSS
```

Every directory here exists for a reason, not just convention — a few worth
explaining:

- **`components/` vs. a feature's own `components/`**: `src/components/` holds UI
  with zero domain knowledge (a button, a loading spinner, the app shell nav) —
  something like `OHButton.vue` doesn't know or care what a "Participation" is. A
  feature's own `features/x/components/` holds UI that *does* know about that
  feature's data shapes (e.g. `features/participation/components/MyActionCard.vue`
  renders a specific participation record).
- **`services/` (top-level) vs. a feature's own `services/`**: `src/services/http.js`
  is the one shared axios instance every real feature service imports — it owns
  auth headers and the 401/refresh retry logic centrally. `src/services/normalizeApi*.js`
  files are the one place each backend DTO's field-casing/shape gets translated into
  what the UI expects (see [API normalization](#api-normalization)). A feature's own
  `features/x/services/x.service.js` is where that feature's actual endpoint calls
  live, built on top of the shared `httpClient`.
- **`stores/` (top-level) vs. a feature's own `stores/`**: top-level stores hold
  state genuinely global to the app (which locale is active, the notification
  toast queue). Everything else — a feature's own data and loading state — lives in
  that feature's own `stores/x.store.js`.

## Feature-oriented architecture

Almost everything domain-specific lives under `features/<name>/`. The internal
layout is consistent, though not every feature needs every folder:

```text
features/participation/
├── services/    participation.service.js — real axios calls to the backend
├── stores/      participation.store.js — Pinia store wrapping the service
├── components/  MyActionCard.vue, ParticipationPanel.vue — feature-specific UI
├── views/       MyActionsView.vue — a routed page
└── utils/       participationStatus.js, participationErrors.js — small domain helpers
```

Current features: `auth`, `actions`, `organizer`, `organizerApplication`,
`participation`, `attendance`, `admin`, `map`. A feature gets its own `routes.js`
when it owns routes directly (most do); `participation`'s views, for example, are
reached from routes registered elsewhere, so it has no `routes.js` of its own.

Features still calling mock data (Reports, most of Admin) additionally have a
`mocks/` folder — `localStorage`-backed fixtures standing in for the not-yet-built
backend domain. **A feature with no `mocks/` folder is fully real** — `attendance`,
`organizerApplication`, and `participation` are the clearest examples: once a
domain's backend phase ships, its mock folder is deleted entirely, not kept around
"just in case."

## Request flow: View → Store → Service → HTTP → API

Every real (backend-integrated) feature follows the same chain. Concretely, joining
an action:

```text
ParticipationPanel.vue                  (component)
    │  participationStore.join(actionId)
    ▼
participation.store.js  join()          (Pinia store)
    │  joinAction(actionId)
    ▼
participation.service.js  joinAction()  (feature service)
    │  httpClient.post(`/actions/${actionId}/participate`)
    ▼
services/http.js  httpClient            (shared axios instance)
    │  POST http://localhost:8080/api/v1/actions/{id}/participate
    ▼
Spring Boot backend (see backend/README.md)
```

Each layer has exactly one job:

- **View/component** — renders UI, reads store state, calls store *actions* (never
  the service directly, never `httpClient` directly).
- **Store** (Pinia) — owns feature state (`loading`, `error`, the data itself),
  calls the service, and decides what to do with the result (e.g. reload a full list
  rather than splice in a partial response, when the backend computes derived
  fields like `registeredCount` that the store can't safely guess at).
- **Service** (`*.service.js`) — the only place that knows the actual endpoint
  path/method/payload shape. Wraps the raw axios call, translates a caught error
  into the feature's own stable error code (via a `CODE_MAP`), and runs the raw
  response through a normalizer before returning it.
- **`httpClient`** (`services/http.js`) — one shared axios instance for the whole
  app: attaches the bearer token to every request, and silently retries a request
  once after a transparent token refresh on a 401 (see [Authentication](#authentication)).

## API normalization

The backend's JSON uses Java-idiomatic shapes: `UPPER_SNAKE_CASE` enum values
(`"CONFIRMED"`, `"CHECKED_IN"`), ISO instants, and DTO field names that don't always
match what a component historically expected (many components were first built
against mock data, before the real backend existed). Rather than push that
translation into every component, each domain has exactly one normalizer file:

| File | Translates |
|---|---|
| `normalizeApiUser.js` | User role/status casing (`"VOLUNTEER"` → `volunteer`) |
| `normalizeApiAction.js` | Action category/urgency/status/lifecycle casing, UTC instant ↔ zoned local date/time |
| `normalizeApiOrganization.js` | Organization status/type casing |
| `normalizeApiParticipation.js` | Participation status casing; deliberately drops `userId` (a volunteer only ever sees their own participation) |
| `normalizeApiAttendance.js` | Attendance status/check-in-method casing |

Each is the single place its mapping happens, in both directions where a request
body needs the reverse translation (e.g. `categoryIdToApi()` in
`normalizeApiAction.js`). If you add a new backend-integrated feature, add its own
`normalizeApiX.js` rather than inlining casing logic in a service or component.

## Authentication

The access token lives **only in memory** — a plain module-scoped variable in
`services/authSession.js` (`getAccessToken`/`setAccessToken`/`clearAccessToken`),
never `localStorage`, `sessionStorage`, IndexedDB, or a frontend-created cookie. It
is gone on every page reload, by design.

The refresh token is an **HttpOnly cookie** the frontend never reads directly —
`httpClient`'s `withCredentials: true` is what lets the browser send it
automatically on `POST /auth/refresh`.

On app load, `auth.store.js` calls `POST /auth/refresh` directly (not `GET /auth/me`
first — there's no in-memory token yet on a fresh load, so that would just be a
guaranteed 401). If the HttpOnly cookie is still valid, the session is restored
silently; if not, the app is simply in its normal logged-out state — no error shown.

`services/http.js`'s response interceptor handles token expiry transparently during
normal use: any 401 that isn't from `/auth/login`/`/auth/register`/`/auth/refresh`
itself triggers a single-flight silent refresh (concurrent 401s share one in-flight
`POST /auth/refresh`), then retries the original request once with the new token.

## Role-based routing

`constants/roles.js` defines the canonical role ids:

```js
export const ROLES = {
  VOLUNTEER: 'volunteer',
  ORGANIZER: 'organizer',
  MODERATOR: 'moderator',
  ADMINISTRATOR: 'administrator'
}
```

`MODERATOR` is reserved in this constant but is never actually assignable — the
real backend's `UserRole` enum has exactly three values (`VOLUNTEER`, `ORGANIZER`,
`ADMINISTRATOR`, see `backend/README.md`), and no UI is ever built for it.

Routes declare their own requirements via `meta`:

```js
{
  path: '/organizer/actions/:actionId/check-in',
  component: () => import('@/features/attendance/views/OrganizerCheckInView.vue'),
  meta: { requiresAuth: true, roles: [ROLES.ORGANIZER] }
}
```

`router/authGuard.js` runs on every navigation: it waits for session
initialization, then checks `meta.guestOnly` (redirect an already-authenticated
user away from login/register), `meta.requiresAuth` (redirect to `/login` if not
authenticated, preserving the intended destination as a `redirect` query param),
and `meta.roles` (redirect to the Unauthorized page if the authenticated user's
role isn't in the list).

**This guard is a UX convenience, not real security** — it just hides pages the
current user shouldn't see; every endpoint it protects is independently
role-checked server-side too (`@PreAuthorize` on the Spring controller — see
`backend/README.md` § Authentication & Security), which is the layer that actually
enforces anything.

## Localization

Greek (`el`) and English (`en`), one JS module per feature per locale under
`locales/{el,en}/`, aggregated by `locales/index.js` and registered with
`createI18n({ legacy: false, ... })` in `plugins/i18n.js`.

A component reads translations the standard vue-i18n way:

```js
const { t, locale } = useI18n()
t('participation.panelTitle')
```

Switching locale doesn't go through `useI18n()`'s own setter directly — it goes
through `stores/locale.store.js`'s `setLocale()`, which sets
`i18n.global.locale.value`, persists the choice to `localStorage`, and syncs
`document.documentElement.lang`. `components/common/OHLanguageSwitcher.vue` is the
UI entry point.

## Map

`features/map/components/ActionsMap.vue` and `.../LocationPickerMap.vue` are the
only two components that touch Leaflet directly — both are deliberately thin,
lifecycle-safe wrappers isolating all direct DOM/Leaflet access to one place each.
The tile server URL comes from `VITE_MAP_TILE_URL` (see
[Environment configuration](#environment-configuration)) via `config/map.js`.

## QR check-in

Two distinct roles, two distinct components:

- **Organizer** (`features/attendance/views/OrganizerCheckInView.vue`) generates
  and displays a QR code for their action, rendered client-side with the `qrcode`
  package from the backend-issued signed token.
- **Volunteer** (`features/attendance/views/CheckInView.vue`) scans it with their
  device camera via `vue-qrcode-reader`'s `<QrcodeStream>`.

The token itself is opaque to the frontend — it's rendered/scanned as a string and
sent straight to the backend for validation; the frontend never decodes or trusts
anything inside it. See `docs/backend-discovery/api-attendance-and-qr.md` for the
full security model, and `backend/README.md` § QR Check-In for the backend side.

## Environment configuration

Copy `frontend/.env.example` to `frontend/.env.local` (gitignored — Vite's own
"local overrides" convention) and fill in real values:

| Variable | What it controls |
|---|---|
| `VITE_API_BASE_URL` | Base URL the frontend calls the backend at — `http://localhost:8080/api/v1` locally |
| `VITE_DATA_SOURCE` | `api` or `mock` — read only by `features/auth/services/auth.service.js`; every other real feature's service always calls the real backend regardless of this value |
| `VITE_MAP_TILE_URL` | The OpenStreetMap tile server the map view uses |

Never commit `.env.local` or any file containing real values.

## Adding a new feature

Following the project's existing convention (not a hard Vue/Vite rule):

1. Create `features/<name>/` with `services/`, `stores/`, `views/` at minimum.
2. Write `<name>.service.js` — real `httpClient` calls only, following the shape of
   an existing real service like `participation.service.js`. Add a `CODE_MAP`
   translating backend error codes to your feature's own stable codes.
3. If the backend DTO shape doesn't already match what components need, add
   `services/normalizeApi<Name>.js`.
4. Write `<name>.store.js` — a Pinia store wrapping the service, owning
   loading/error state.
5. Build the views/components, wiring them to the store's actions and state only.
6. Register routes (a new `routes.js` if the feature owns its own pages) with the
   right `meta.requiresAuth`/`meta.roles`.
7. Add translation entries under `locales/{el,en}/<name>.js`.
8. If this feature is replacing a mock, delete the mock's folder/files entirely
   once zero components still import them — don't leave dead mock code "just in
   case."
