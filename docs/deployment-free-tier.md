# Δωρεάν παραγωγική εγκατάσταση — Cloudflare Pages + Render + TiDB Cloud

> **Η εγκατάσταση έχει ήδη γίνει.** Για το τι τρέχει πού, τα URL, πού είναι τα secrets και
> πώς αλλάζει κάτι, δες [`production-infrastructure.md`](production-infrastructure.md).
> Αυτό το αρχείο είναι ο οδηγός για να στηθεί από το μηδέν (π.χ. σε νέο λογαριασμό).

Στόχος: το OneHelp live, χωρίς κόστος, χωρίς δικό σου domain.

```
Browser ──▶ Cloudflare Pages (https://<όνομα>.pages.dev)
              ├─ στατικό Vue frontend
              └─ /api/*  ──proxy (Pages Function)──▶ Render (Spring Boot, Docker)
                                                          └──▶ TiDB Cloud Starter (MySQL-συμβατή βάση)
```

Ο browser μιλά μόνο με το `*.pages.dev`. Το `/api` προωθείται στο backend από την
`frontend/functions/api/[[path]].js`, άρα το cookie σύνδεσης είναι first-party και
δουλεύει σε όλους τους browsers (Safari/Firefox μπλοκάρουν τα cross-site cookies).

## Περιορισμοί του δωρεάν στησίματος (να τους ξέρεις)
- **Render free:** 512 MB RAM· κοιμάται μετά από 15' χωρίς κίνηση (η πρώτη επίσκεψη
  περιμένει 30+ δευτ.). Το `.github/workflows/keepalive.yml` το κρατά ξύπνιο.
- **TiDB Cloud Starter:** δωρεάν με ορισμένο όριο αποθήκευσης και request units και
  scale-to-zero· δες την τρέχουσα σελίδα τιμών. Είναι MySQL-*συμβατή*, όχι MySQL.
- **Αντίγραφα ασφαλείας:** ενεργοποίησέ τα/έλεγξέ τα στο TiDB dashboard.
- **Email:** δεν υπάρχει (ούτε επαναφορά κωδικού)· **αναζήτηση διευθύνσεων:** δημόσιο
  Nominatim (OpenStreetMap), όχι για μεγάλη κίνηση.

## Βήμα 1 — Βάση (TiDB Cloud)
1. Φτιάξε λογαριασμό στο TiDB Cloud και ένα **Starter** cluster (επίλεξε περιοχή κοντά
   στη Render, π.χ. Frankfurt).
2. **Connect** → αντίγραψε `host`, `port` (4000), `user` (έχει πρόθεμα, π.χ. `xxxx.root`)
   και δώσε κωδικό.
3. Φτιάξε τη βάση: `CREATE DATABASE onehelp CHARACTER SET utf8mb4;`
4. Το JDBC URL έχει τη μορφή:
   `jdbc:mysql://<host>:4000/onehelp?sslMode=VERIFY_IDENTITY&serverTimezone=UTC&characterEncoding=UTF-8`

### Προέλεγχος συμβατότητας (κάν' τον πριν το deploy)
Το schema μας χρησιμοποιεί generated column, foreign keys, CHECK και view· δεν έχει
δοκιμαστεί στην TiDB. Από τον υπολογιστή σου, με τα στοιχεία της TiDB:

```bash
cd backend
export SPRING_DATASOURCE_URL='jdbc:mysql://<host>:4000/onehelp?sslMode=VERIFY_IDENTITY&serverTimezone=UTC'
export DB_USERNAME='<user>' DB_PASSWORD='<password>'
export JWT_SECRET="$(openssl rand -base64 48)" CORS_ALLOWED_ORIGINS=http://localhost:5173
./mvnw spring-boot:run -Dspring-boot.run.profiles=prod
```

Επιτυχία = στα logs `Successfully applied 7 migrations` και `Started OneHelpBackendApplication`.
Αν αποτύχει κάποιο migration ή το Hibernate `validate`, **στείλε μου το σφάλμα** — είτε
προσαρμόζω τα migrations είτε πηγαίνουμε σε κανονική MySQL (π.χ. VM της Oracle).

## Βήμα 2 — Backend (Render)
1. Ανέβασε το repo στο GitHub.
2. Render → **+ New → Blueprint** → διάλεξε το repo και branch `main` (διαβάζει το `render.yaml`).
3. Συμπλήρωσε τα secrets: `SPRING_DATASOURCE_URL`, `DB_USERNAME`, `DB_PASSWORD`,
   `CORS_ALLOWED_ORIGINS` (= `https://<όνομα>.pages.dev`, το βάζεις μετά το Βήμα 3).
   Το `JWT_SECRET` παράγεται αυτόματα.
4. Μετά το deploy: `https://<service>.onrender.com/actuator/health` → `{"status":"UP"}`.

## Βήμα 3 — Frontend (Cloudflare Pages)
1. Cloudflare → **Workers & Pages → Create → Pages → Connect to Git** (το ίδιο repo).
2. Ρυθμίσεις build: Root directory `frontend` · Build command `npm ci && npm run build`
   · Output `dist` · Environment variable `NODE_VERSION=22`.
3. **Settings → Variables and secrets → Production:** `BACKEND_URL` = `https://<service>.onrender.com`
   (το πραγματικό URL, όχι placeholder, χωρίς `/` στο τέλος). **Ισχύει μόνο από το επόμενο
   deployment** — τρέξε ξανά το `deploy-frontend`.
4. Deploy → άνοιξε `https://<όνομα>.pages.dev`.
5. Γύρνα στη Render και βάλε `CORS_ALLOWED_ORIGINS=https://<όνομα>.pages.dev`.

## Βήμα 4 — Keep-alive (προαιρετικό αλλά προτείνεται)
GitHub → Settings → Secrets → Actions → `BACKEND_URL` = `https://<service>.onrender.com`.
Το workflow τρέχει κάθε ~10 λεπτά (το GitHub μπορεί να καθυστερεί λίγο).

## Πρώτοι λογαριασμοί
Δεν υπάρχει seed. Κάνε εγγραφή από το site, και για να γίνει κάποιος διαχειριστής:
```sql
UPDATE users SET role = 'ADMINISTRATOR' WHERE email = 'εσύ@email.gr';
```
(τρέξε το στο SQL editor της TiDB). Μετά κάνε logout/login.

## Τοπική δοκιμή του production image (αν έχεις Docker)
```bash
docker build -t onehelp-backend ./backend
docker run --rm -p 8080:8080 -e SPRING_DATASOURCE_URL=... -e DB_USERNAME=... \
  -e DB_PASSWORD=... -e JWT_SECRET=... -e CORS_ALLOWED_ORIGINS=http://localhost:5173 onehelp-backend
```

---

# Pipelines (GitHub Actions)

| Workflow | Πότε τρέχει | Τι κάνει |
|---|---|---|
| `ci.yml` | κάθε PR και push στο `main` | Backend: `./mvnw verify` με MySQL service· Frontend: lint + build |
| `deploy-frontend.yml` | push στο `main` που αλλάζει `frontend/**` (ή χειροκίνητα) | build + deploy στο Cloudflare Pages (static + `/api` proxy) |
| *(Render)* | push στο `main`, **μόνο αν περάσει το CI** (`autoDeployTrigger: checksPass`) | build του Docker image και deploy του backend· το Flyway μεταφέρει το schema στην εκκίνηση |
| `db-preflight.yml` | **χειροκίνητα** (Actions → Run workflow) | σηκώνει το backend με profile `prod` πάνω στην TiDB και επιβεβαιώνει ότι περνούν όλα τα migrations |
| `keepalive.yml` | κάθε ~10 λεπτά | κρατά ξύπνιο το Render free |

## Secrets / variables που πρέπει να φτιάξεις στο GitHub
Repo → Settings → Secrets and variables → Actions:

| Όνομα | Τύπος | Τιμή |
|---|---|---|
| `CLOUDFLARE_API_TOKEN` | secret | Cloudflare → My Profile → API Tokens → *Create Token* → template **Edit Cloudflare Workers** ή custom με `Account › Cloudflare Pages › Edit` |
| `CLOUDFLARE_ACCOUNT_ID` | secret | Cloudflare dashboard → δεξιά στο Workers & Pages |
| `CF_PAGES_PROJECT` | variable (προαιρετικό) | όνομα project, default `onehelp` |
| `TIDB_JDBC_URL` | secret | `jdbc:mysql://<host>:4000/onehelp?sslMode=VERIFY_IDENTITY&serverTimezone=UTC&characterEncoding=UTF-8` |
| `TIDB_USERNAME` / `TIDB_PASSWORD` | secret | από το TiDB → Connect |
| `BACKEND_URL` | secret | `https://<service>.onrender.com` (για το keepalive) |

Στο **Cloudflare Pages** project (Settings → Environment variables) βάλε
`BACKEND_URL=https://<service>.onrender.com` — το διαβάζει το proxy `functions/api`.
Στο **Render** βάλε τα env vars του Βήματος 2.

## Σειρά πρώτης εκκίνησης
1. Φτιάξε τη βάση `onehelp` στο TiDB και τα secrets `TIDB_*` → τρέξε το **db-preflight**. Πρέπει να πάει πράσινο.
2. Render: *New → Blueprint* από το repo → βάλε τα env vars → περίμενε το πρώτο deploy και δοκίμασε το `/actuator/health`.
3. Βάλε τα secrets Cloudflare και κάνε merge/push στο `main` (ή τρέξε το `deploy-frontend` χειροκίνητα). Το Pages θα δημιουργηθεί αυτόματα.
4. Βάλε `BACKEND_URL` στο Pages και `CORS_ALLOWED_ORIGINS=https://<project>.pages.dev` στο Render· κάνε redeploy και τα δύο.
5. (Προαιρετικά) `BACKEND_URL` secret για το keepalive.

## Ροή εργασίας
`feature branch → Pull Request (τρέχει το ci) → merge → Render deploy (αν πράσινο) + Cloudflare deploy`.

## Γνωστά προβλήματα που λύθηκαν στο στήσιμο (για να μην ξαναχαθεί χρόνος)
- **`Driver … claims to not accept jdbcUrl`** — το secret του JDBC URL είχε αλλαγή γραμμής.
  Γράφεις κάθε secret σε μία γραμμή, χωρίς Enter στο τέλος.
- **Render build: `tar: This does not look like a tar archive` / `Failed to unpack
  downloaded Maven distribution`** — το `mvnw` χρειάζεται `unzip`, που δεν υπάρχει στην
  εικόνα `eclipse-temurin`. Το `backend/Dockerfile` χτίζει με `maven:3.9-eclipse-temurin-21`.
- **Στην εγγραφή `BACKEND_URL is not configured`** — δεν είχε μπει η μεταβλητή στο
  Cloudflare ή δεν έγινε redeploy μετά.
- **Το `BACKEND_URL` στο GitHub και στο Cloudflare είναι δύο διαφορετικά πράγματα:** το
  GitHub secret το διαβάζει μόνο το `keepalive`, ενώ το proxy διαβάζει αυτό του Cloudflare.
