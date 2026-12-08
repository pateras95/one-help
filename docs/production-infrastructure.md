# Παραγωγή (production) — τι τρέχει πού

Αυτό είναι το «χάρτης» της παραγωγής. Αν αναρωτιέσαι «πού ζει αυτό;» ή «πώς το αλλάζω;»,
ξεκίνα από εδώ. Η αναλυτική εγκατάσταση από το μηδέν είναι στο
[`deployment-free-tier.md`](deployment-free-tier.md).

Όλα τρέχουν σε **δωρεάν πλάνα**, χωρίς δικό μας domain.

## 1. Η εικόνα με μια ματιά

```
Browser ─▶ Cloudflare Pages ─────────▶ Render ─────────▶ TiDB Cloud
           https://onehelp-1wo        https://onehelp-    MySQL-συμβατή βάση
           .pages.dev                 backend.onrender    (Frankfurt, AWS)
           ├ στατικό Vue frontend     .com
           └ /api/* = proxy function  Spring Boot (Docker)
```

Ο browser μιλά **μόνο** με το `*.pages.dev`. Το `/api/*` το προωθεί το Pages Function
(`frontend/functions/api/[[path]].js`) στη Render. Έτσι το refresh cookie είναι
first-party και δουλεύει σε όλους τους browsers.

| Κομμάτι | Πού τρέχει | Τι είναι | Από πού έρχεται ο κώδικας |
|---|---|---|---|
| Frontend | **Cloudflare Pages**, project `onehelp` | Vue build (`frontend/dist`) + proxy function | GitHub Action `deploy-frontend` |
| Backend | **Render**, service `onehelp-backend` (Free, Docker) | Spring Boot, profile `prod` | Η Render χτίζει το `backend/Dockerfile` από το `main` |
| Βάση | **TiDB Cloud**, cluster `onehelp` (Starter, Frankfurt `eu-central-1`, v8.5.3) | MySQL-συμβατή, βάση `onehelp` | Το Flyway δημιουργεί/αναβαθμίζει τους πίνακες όταν ξεκινά το backend |
| CI / αυτοματισμοί | **GitHub Actions** | Tests, deploy frontend, keepalive | `.github/workflows/` |
| Κώδικας | **GitHub**, repo `pateras95/one-help`, branch `main` | | |

### Διευθύνσεις
| Τι | URL |
|---|---|
| Εφαρμογή (αυτό δίνεις στον κόσμο) | `https://onehelp-1wo.pages.dev` |
| Backend | `https://onehelp-backend.onrender.com` |
| Έλεγχος υγείας backend | `https://onehelp-backend.onrender.com/actuator/health` → `{"status":"UP"}` |
| Βάση (host) | `gateway01.eu-central-1.prod.aws.tidbcloud.com:4000` (βάση `onehelp`) |

Τα URL της μορφής `https://<κωδικός>.onehelp-1wo.pages.dev` είναι προεπισκοπήσεις ανά
deployment και αλλάζουν — μην τα βάζεις πουθενά σε ρυθμίσεις.

## 2. Πού ρυθμίζεται τι (μεταβλητές και secrets)

**Κανένας κωδικός ή secret δεν υπάρχει στον κώδικα.** Βρίσκονται μόνο εδώ:

### Render → service `onehelp-backend` → Environment
| Μεταβλητή | Τιμή |
|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:mysql://gateway01.eu-central-1.prod.aws.tidbcloud.com:4000/onehelp?sslMode=VERIFY_IDENTITY&serverTimezone=UTC&characterEncoding=UTF-8` |
| `DB_USERNAME` | από TiDB → Connect (έχει πρόθεμα και τελειώνει σε `.root`) |
| `DB_PASSWORD` | ο κωδικός της TiDB (αν χαθεί: TiDB → Connect → Reset password, και ενημέρωσέ τον **παντού** όπου υπάρχει, δες παρακάτω) |
| `JWT_SECRET` | παράγεται αυτόματα από τη Render. **Αν αλλάξει, αποσυνδέονται όλοι.** |
| `CORS_ALLOWED_ORIGINS` | `https://onehelp-1wo.pages.dev` (χωρίς `/` στο τέλος) |

### Cloudflare → Workers & Pages → `onehelp` → Settings → Variables and secrets (Production)
| Μεταβλητή | Τιμή |
|---|---|
| `BACKEND_URL` | `https://onehelp-backend.onrender.com` (χωρίς `/` στο τέλος) |

> Οι αλλαγές μεταβλητών στο Cloudflare ισχύουν **μόνο από το επόμενο deployment**.
> Μετά από κάθε αλλαγή τρέξε ξανά το workflow `deploy-frontend`.

### GitHub → repo → Settings → Secrets and variables → Actions
| Secret | Χρήση |
|---|---|
| `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID` | Το `deploy-frontend` ανεβάζει στο Pages |
| `TIDB_JDBC_URL`, `TIDB_USERNAME`, `TIDB_PASSWORD` | Μόνο για το χειροκίνητο `db-preflight` |
| `BACKEND_URL` | Για το `keepalive` (ping του backend) |
| *(variable, προαιρετικό)* `CF_PAGES_PROJECT` | Όνομα Pages project, default `onehelp` |

> **Προσοχή στο paste:** ένα newline ή κενό στο τέλος ενός secret το χαλάει
> («Driver claims to not accept jdbcUrl»). Γράψε κάθε τιμή σε μία γραμμή, χωρίς Enter.

Αν αλλάξεις τον κωδικό της βάσης, ενημέρωσε: Render (`DB_PASSWORD`) και GitHub
(`TIDB_PASSWORD`).

## 3. Πώς γίνεται μια αλλαγή (ροή εργασίας)

```
branch → αλλαγές → Pull Request (τρέχει το ci) → merge στο main
                                                   ├─▶ Render: χτίζει και ανεβάζει το backend (αν πέρασε το CI)
                                                   └─▶ GitHub Action: ανεβάζει το frontend στο Cloudflare
```

| Αν άλλαξες… | Τι ξανατρέχει αυτόματα | Χρόνος |
|---|---|---|
| `frontend/**` | `deploy-frontend` → Cloudflare Pages | 1–2' |
| `backend/**` | Render build + deploy | 3–10' |
| Νέο migration σε `backend/src/main/resources/db/migration` | Το Flyway το εφαρμόζει στην TiDB όταν ξεκινήσει το νέο backend | μαζί με το deploy |
| Μόνο μεταβλητές στη Render | Η Render κάνει restart μόνη της | ~1' |
| Μόνο μεταβλητές στο Cloudflare | Χρειάζεται χειροκίνητο `deploy-frontend` | 1–2' |

**Πριν από νέα migrations** τρέξε το `db-preflight` (Actions → db-preflight → Run
workflow) για να δεις ότι περνούν και στην TiDB, που δεν είναι ακριβώς MySQL.

**Χειροκίνητο deploy:**
- Frontend: GitHub → Actions → `deploy-frontend` → Run workflow.
- Backend: Render → `onehelp-backend` → Manual Deploy → Deploy latest commit.

## 4. Συντήρηση και συνήθη προβλήματα

| Σύμπτωμα | Αιτία / λύση |
|---|---|
| Το site «κολλάει» 30–60" στην πρώτη επίσκεψη | Η Render (Free) κοιμάται μετά από 15' αδράνειας. Το `keepalive` workflow την ξυπνά κάθε ~10'. Έλεγξε ότι υπάρχει το secret `BACKEND_URL` στο GitHub. |
| Στο login/εγγραφή: «Κάτι πήγε στραβά» και στο Network `BACKEND_URL is not configured` | Λείπει η μεταβλητή `BACKEND_URL` στο Cloudflare, ή δεν έγινε redeploy μετά. |
| CORS / 403 στο login | Το `CORS_ALLOWED_ORIGINS` στη Render δεν ταιριάζει ακριβώς με το `https://onehelp-1wo.pages.dev`. |
| Η Render αποτυγχάνει στο build | Δες Render → Deploys → Logs (τελευταίες γραμμές). Το `backend/Dockerfile` χτίζει με εικόνα `maven:3.9-eclipse-temurin-21` (το `mvnw` χρειάζεται `unzip`, που λείπει από την εικόνα `eclipse-temurin`). |
| `Driver … claims to not accept jdbcUrl` | Λάθος/πολυγραμμικό `SPRING_DATASOURCE_URL` ή `TIDB_JDBC_URL`. Ξαναγράψ' το σε μία γραμμή. |
| Το backend δεν ξεκινά, σφάλμα βάσης | Λάθος `DB_USERNAME`/`DB_PASSWORD` ή το cluster της TiDB κοιμάται· δες TiDB → Overview (Status: Active). |
| Ξέχασα ποιος είναι ο διαχειριστής | TiDB → SQL Editor: `USE onehelp; SELECT id, email, role FROM users;` |

### Να γίνει κάποιος διαχειριστής
Δεν υπάρχει seed. Ο χρήστης κάνει εγγραφή από το site και μετά, στο TiDB → SQL Editor:
```sql
USE onehelp;
UPDATE users SET role = 'ADMINISTRATOR' WHERE email = 'email@χρήστη.gr';
```
Μετά logout/login.

### Όρια των δωρεάν πλάνων
- **Render Free:** 512 MB RAM, κοιμάται όταν δεν έχει κίνηση, build μέσα στο όριο.
- **TiDB Cloud Starter:** δωρεάν έως ορισμένο όριο αποθήκευσης και request units. Βάλε
  *Spending limit = 0* (TiDB → Overview → Set Spending limit) ώστε να μην υπάρξει χρέωση.
  Έλεγξε τα **backups** στο TiDB dashboard.
- **Cloudflare Pages:** πολύ γενναιόδωρο δωρεάν όριο για το μέγεθος του project.
- **Δεν υπάρχει email** (ούτε επαναφορά κωδικού). Η αναζήτηση διευθύνσεων χρησιμοποιεί
  το δημόσιο Nominatim (OpenStreetMap) — όχι για μεγάλη κίνηση.

## 5. Ποια αρχεία του repo ορίζουν την παραγωγή

| Αρχείο | Ρόλος |
|---|---|
| `backend/Dockerfile` | Πώς χτίζεται και τρέχει το backend στη Render (μνήμη ρυθμισμένη για 512 MB) |
| `backend/src/main/resources/application-prod.yml` | Ρυθμίσεις production (όλα από μεταβλητές περιβάλλοντος) |
| `render.yaml` | Blueprint της Render (service, μεταβλητές, auto-deploy μετά το CI) |
| `frontend/functions/api/[[path]].js` | Το proxy `/api` → backend |
| `frontend/public/_redirects` | SPA fallback στο Pages |
| `frontend/.env.production` | `VITE_API_BASE_URL=/api/v1` (ο browser μιλά στο ίδιο origin) |
| `.github/workflows/ci.yml` | Tests backend (MySQL) + lint/build frontend, σε κάθε PR και push στο `main` |
| `.github/workflows/deploy-frontend.yml` | Build και deploy στο Cloudflare Pages |
| `.github/workflows/db-preflight.yml` | Χειροκίνητος έλεγχος migrations πάνω στην TiDB |
| `.github/workflows/keepalive.yml` | Κρατά ξύπνια τη Render |

Το `compose.yml` (τοπική MySQL) είναι **μόνο για τοπική ανάπτυξη** — δεν σχετίζεται με
την παραγωγή.
