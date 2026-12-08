[🇬🇧 English](README.md) | [🇬🇷 Ελληνικά](README.el.md)

# OneHelp

OneHelp is a volunteer coordination platform. It brings volunteer opportunities and
the organizations that run them into one structured environment, instead of leaving
both scattered across social media posts, group chats, and spreadsheets.

## Why OneHelp exists

Volunteer coordination today is usually fragmented and manual:

- Volunteer opportunities are spread across social media, messaging groups, and
  word of mouth — easy to miss, hard to search.
- Useful details (exact location, required equipment, capacity) get lost in a
  caption or a chat thread and are never updated.
- Organizations post a call for volunteers but have no reliable way to know how many
  people will actually show up.
- Uncontrolled attendance creates real problems on the day — overcrowding at a small
  site, or too few hands for a task that needed more.
- Volunteers need one place to discover actions, register, and keep track of what
  they've signed up for.
- Organizers need structured tools to manage participation and to know, not guess,
  who is actually present.
- A registration is not the same thing as a person actually being there — QR
  check-in exists specifically to close that gap and give organizers real attendance
  data, not just a headcount of who clicked "join."

## Who uses it

| Role | Can do |
|---|---|
| **Volunteer** | Discover actions, register (join/cancel), track "My Actions," check in at an action by scanning the organizer's QR code. |
| **Organizer** | Apply to become an organizer, manage an organization's actions (create/edit/publish), see real participants, display the action's QR code for volunteers to scan, or manually check volunteers in/out. |
| **Administrator** | Review and approve/reject organizer applications, moderate actions before they go public, manage user accounts. |

There is **no Moderator role** — an earlier planning document mentioned one, but it
was never built and is permanently out of scope (see
`docs/backend-architecture/architecture-decisions.md`, ADR-18). Do not design for it.

## Architecture

```mermaid
flowchart TD
    Browser["Browser"] -->|HTTP| Frontend["Vue 3 Frontend<br/>Vite dev server · :5173"]
    Frontend -->|"REST API (JSON)<br/>axios, JWT bearer"| Backend["Spring Boot 3 Backend<br/>:8080"]
    Backend -->|JDBC| MySQL[("MySQL 8<br/>:3306")]
    Backend -.->|"Flyway migrations"| MySQL
```

The frontend never talks to MySQL directly — every read and write goes through the
backend's REST API. The backend is the only thing that ever touches the database.

The diagram above is the **local development** setup. The live (production) setup runs
on free tiers and looks like this:

```mermaid
flowchart LR
    Browser["Browser"] --> Pages["Cloudflare Pages<br/>static Vue app + /api proxy"]
    Pages -->|"/api/*"| Render["Render (Docker)<br/>Spring Boot backend"]
    Render -->|"JDBC + TLS"| TiDB[("TiDB Cloud<br/>MySQL-compatible")]
    GitHub["GitHub<br/>repo + Actions"] -.->|"deploys"| Pages
    GitHub -.->|"auto-deploys main"| Render
```

See [Production deployment](#production-deployment) below.

## How the core domains relate

```mermaid
erDiagram
    USER ||--o{ PARTICIPATION : "joins actions as"
    USER ||--o| ORGANIZATION : "owns (if ORGANIZER)"
    ORGANIZATION ||--o{ ACTION : "publishes"
    ACTION ||--o{ PARTICIPATION : "receives"
    PARTICIPATION ||--o| ATTENDANCE : "may result in"
```

- A **User** registers once and starts as a **Volunteer**. They become an
  **Organizer** by applying and being approved by an Administrator, at which point
  they own exactly one **Organization**.
- An **Organization** publishes **Actions** — the actual volunteering opportunities
  (what, where, when, how many spots).
- A Volunteer joining an Action creates a **Participation** — a registration record.
  Participation is the answer to "who signed up."
- Participation is not the same as presence. When a volunteer actually shows up and
  checks in (by QR or an organizer's manual entry), that creates an **Attendance**
  record — the answer to "who actually came." See
  `docs/backend-discovery/api-attendance-and-qr.md` for the full model.

## Repository layout

```text
one-help/
├── frontend/      Vue 3 + Vuetify 4 web application
│   └── functions/   Cloudflare Pages Function: the /api proxy used in production
├── backend/       Spring Boot 3 + MySQL + Flyway REST API (+ Dockerfile for production)
├── docs/          Architecture decisions, API contracts, production guides, and a
│                  dated report for every completed phase of work
├── .github/workflows/   CI and deployment pipelines
├── render.yaml    Render blueprint (backend hosting)
└── compose.yml    Optional local MySQL (development only)
```

Docker is **not** needed to run the application locally — see
`backend/README_LOCAL.md`. In production the backend ships as a Docker image
(`backend/Dockerfile`), built by Render.

## Implementation status

| Domain | Status |
|---|---|
| Authentication (register/login/refresh/logout) | ✅ Real backend |
| Users & Roles | ✅ Real backend |
| Organizations & Organizer Applications | ✅ Real backend |
| Actions (public discovery, organizer management, admin moderation) | ✅ Real backend |
| Participation (join/cancel, capacity, "My Actions") | ✅ Real backend |
| Attendance & QR Check-In | ✅ Real backend |
| Reports (volunteer problem reports + admin review) | ✅ Real backend |
| Admin Activity log | ✅ Real backend |
| Notifications (in-app, for organizers) | ✅ Real backend |

Every "✅ Real backend" domain is backed by MySQL through Spring Boot, with no
localStorage/mock fallback left in the frontend for that domain. See
`docs/reports/` for the dated report of each phase, and `docs/backend-discovery/`
for each domain's exact API contract.

## Technology stack (as actually used)

| Layer | Technology |
|---|---|
| Frontend | Vue 3, Vuetify 4, Pinia, Vue Router, Vue I18n, Axios, Vite — plain JavaScript, **no TypeScript** |
| Backend | Java 21, Spring Boot 3, Spring Web, Spring Data JPA, Spring Security, Bean Validation, JWT (jjwt), MapStruct, Lombok |
| Database | MySQL 8, schema managed exclusively by Flyway |
| Local infrastructure | Maven Wrapper (no separate Maven install needed); Docker is optional and only used to run MySQL locally |
| Production hosting | Cloudflare Pages (frontend), Render Free (backend, Docker), TiDB Cloud Starter (database), GitHub Actions (CI/CD) |

See `frontend/README.md` and `backend/README.md` for the full picture, including
what each piece is actually used for.

## Getting started

The complete, copy-paste local setup guide (prerequisites, database creation,
environment variables, running everything together, troubleshooting) lives in
**`backend/README_LOCAL.md`** — start there. `frontend/README.md` and
`backend/README.md` cover the frontend and backend individually in more depth once
you're up and running.

## Production deployment

OneHelp is deployed on free tiers, with no custom domain:

| Part | Where | Address |
|---|---|---|
| Frontend | Cloudflare Pages (project `onehelp`) | https://onehelp-1wo.pages.dev |
| Backend | Render (service `onehelp-backend`, Docker) | https://onehelp-backend.onrender.com |
| Database | TiDB Cloud Starter (cluster `onehelp`, Frankfurt) | — (private, credentials in Render) |

- The browser only talks to the Pages domain; `/api/*` is proxied to Render, so login
  cookies stay first-party.
- Secrets live only in the Render, Cloudflare and GitHub dashboards — never in the repo.
- The free Render instance sleeps after 15 minutes without traffic; a scheduled GitHub
  workflow (`keepalive`) pings it.

**Everything you need to find or change in production — what runs where, which
variable is set in which dashboard, troubleshooting — is in
[`docs/production-infrastructure.md`](docs/production-infrastructure.md).** The
from-scratch setup walkthrough is in
[`docs/deployment-free-tier.md`](docs/deployment-free-tier.md).

## Making changes

1. Create a branch, make the change, run the checks locally
   (`cd frontend && npm run lint && npm run build`; `cd backend && ./mvnw verify`).
2. Open a Pull Request into `main` — the `ci` workflow runs the same checks.
3. Merge. The frontend is redeployed to Cloudflare by GitHub Actions and the backend by
   Render. New database migrations are applied by Flyway on backend start-up (run the
   manual `db-preflight` workflow first to check them against TiDB).

## Documentation map

- `docs/production-infrastructure.md` — what runs where in production, and how to change it
- `docs/deployment-free-tier.md` — step-by-step production setup from scratch

- `backend/README_LOCAL.md` — the complete local setup guide (start here)
- `frontend/README.md` — frontend architecture and conventions
- `backend/README.md` — backend architecture, and a from-scratch Spring Boot guide
- `docs/backend-architecture/` — approved design decisions (ADRs, schema, security)
- `docs/backend-discovery/` — the exact contract for each real domain's API
- `docs/reports/` — a dated report for every completed phase of work (historical
  record — not updated retroactively)

## Contributing note: keep English and Greek documentation in sync

This README, and every other README in this repository, is maintained in both
English (`README.md`) and Greek (`README.el.md`). **Whenever you change one, update
the other in the same change** — both should describe the same project state. Don't
let one language drift ahead of the other.
