[🇬🇧 English](README.md) | [🇬🇷 Ελληνικά](README.el.md)

# OneHelp

Το OneHelp είναι μια πλατφόρμα συντονισμού εθελοντών. Φέρνει τις ευκαιρίες
εθελοντισμού και τις οργανώσεις που τις διοργανώνουν σε ένα ενιαίο, δομημένο
περιβάλλον, αντί να μένουν σκορπισμένες σε social media, ομάδες συνομιλίας και
υπολογιστικά φύλλα.

## Γιατί υπάρχει το OneHelp

Ο συντονισμός εθελοντών σήμερα είναι συνήθως κατακερματισμένος και χειροκίνητος:

- Οι ευκαιρίες εθελοντισμού είναι διάσπαρτες σε social media, ομάδες μηνυμάτων και
  προφορικό λόγο — εύκολο να τις χάσεις, δύσκολο να τις αναζητήσεις.
- Χρήσιμες λεπτομέρειες (ακριβής τοποθεσία, απαιτούμενος εξοπλισμός, χωρητικότητα)
  χάνονται μέσα σε μια λεζάντα ή ένα thread συνομιλίας και δεν ενημερώνονται ποτέ.
- Οι οργανώσεις δημοσιεύουν μια πρόσκληση για εθελοντές αλλά δεν έχουν αξιόπιστο
  τρόπο να ξέρουν πόσοι θα εμφανιστούν τελικά.
- Η ανεξέλεγκτη προσέλευση δημιουργεί πραγματικά προβλήματα την ημέρα της δράσης —
  συνωστισμό σε έναν μικρό χώρο, ή πολύ λίγα χέρια για μια εργασία που χρειαζόταν
  περισσότερα.
- Οι εθελοντές χρειάζονται ένα σημείο για να ανακαλύπτουν δράσεις, να δηλώνουν
  συμμετοχή και να παρακολουθούν τι έχουν δηλώσει.
- Οι διοργανωτές χρειάζονται δομημένα εργαλεία για να διαχειρίζονται τη συμμετοχή
  και να γνωρίζουν, όχι να μαντεύουν, ποιος είναι πραγματικά παρών.
- Μια δήλωση συμμετοχής δεν είναι το ίδιο με την πραγματική παρουσία ενός ατόμου —
  το check-in μέσω QR υπάρχει ακριβώς για να καλύψει αυτό το κενό και να δώσει στους
  διοργανωτές πραγματικά δεδομένα προσέλευσης, όχι απλώς μια καταμέτρηση όσων
  πάτησαν «συμμετοχή».

## Ποιος τη χρησιμοποιεί

| Ρόλος | Μπορεί να κάνει |
|---|---|
| **Εθελοντής (Volunteer)** | Ανακάλυψη δράσεων, δήλωση συμμετοχής (συμμετοχή/ακύρωση), παρακολούθηση «Οι δράσεις μου», check-in σε μια δράση σκανάροντας τον κωδικό QR του διοργανωτή. |
| **Διοργανωτής (Organizer)** | Αίτηση για να γίνει διοργανωτής, διαχείριση των δράσεων της οργάνωσης (δημιουργία/επεξεργασία/δημοσίευση), προβολή πραγματικών συμμετεχόντων, εμφάνιση του κωδικού QR της δράσης για να τον σκανάρουν οι εθελοντές ή χειροκίνητο check-in/check-out. |
| **Διαχειριστής (Administrator)** | Έλεγχος και έγκριση/απόρριψη αιτήσεων διοργανωτών, έλεγχος δράσεων πριν δημοσιευτούν, διαχείριση λογαριασμών χρηστών. |

**Δεν υπάρχει ρόλος Moderator** — ένα παλαιότερο έγγραφο σχεδιασμού ανέφερε έναν
τέτοιο ρόλο, αλλά δεν υλοποιήθηκε ποτέ και είναι μόνιμα εκτός πεδίου εφαρμογής
(βλ. `docs/backend-architecture/architecture-decisions.md`, ADR-18). Μην σχεδιάζετε
με βάση αυτόν.

## Αρχιτεκτονική

```mermaid
flowchart TD
    Browser["Browser"] -->|HTTP| Frontend["Vue 3 Frontend<br/>Vite dev server · :5173"]
    Frontend -->|"REST API (JSON)<br/>axios, JWT bearer"| Backend["Spring Boot 3 Backend<br/>:8080"]
    Backend -->|JDBC| MySQL[("MySQL 8<br/>:3306")]
    Backend -.->|"Flyway migrations"| MySQL
```

Το frontend δεν επικοινωνεί ποτέ απευθείας με τη MySQL — κάθε ανάγνωση και εγγραφή
περνάει μέσα από το REST API του backend. Το backend είναι το μόνο κομμάτι που
αγγίζει ποτέ τη βάση δεδομένων.

Το παραπάνω διάγραμμα είναι το περιβάλλον **τοπικής ανάπτυξης**. Η πραγματική
(production) εγκατάσταση τρέχει σε δωρεάν πλάνα και έχει ως εξής:

```mermaid
flowchart LR
    Browser["Browser"] --> Pages["Cloudflare Pages<br/>στατικό Vue + /api proxy"]
    Pages -->|"/api/*"| Render["Render (Docker)<br/>Spring Boot backend"]
    Render -->|"JDBC + TLS"| TiDB[("TiDB Cloud<br/>MySQL-συμβατή")]
    GitHub["GitHub<br/>repo + Actions"] -.->|"deploy"| Pages
    GitHub -.->|"αυτόματο deploy του main"| Render
```

Βλ. [Παραγωγική εγκατάσταση](#παραγωγική-εγκατάσταση-production) παρακάτω.

## Πώς σχετίζονται τα βασικά domains

```mermaid
erDiagram
    USER ||--o{ PARTICIPATION : "συμμετέχει ως"
    USER ||--o| ORGANIZATION : "κατέχει (αν είναι ORGANIZER)"
    ORGANIZATION ||--o{ ACTION : "δημοσιεύει"
    ACTION ||--o{ PARTICIPATION : "δέχεται"
    PARTICIPATION ||--o| ATTENDANCE : "μπορεί να καταλήξει σε"
```

- Ένας **User** εγγράφεται μία φορά και ξεκινάει ως **Volunteer**. Γίνεται
  **Organizer** υποβάλλοντας αίτηση και εγκρίνοντάς την ένας Administrator, οπότε
  αποκτά ακριβώς μία **Organization**.
- Μια **Organization** δημοσιεύει **Actions** — τις πραγματικές ευκαιρίες
  εθελοντισμού (τι, πού, πότε, πόσες θέσεις).
- Όταν ένας εθελοντής δηλώνει συμμετοχή σε μια Action, δημιουργείται μια
  **Participation** — μια εγγραφή δήλωσης. Η Participation απαντά στο «ποιος
  δήλωσε συμμετοχή».
- Η Participation δεν είναι το ίδιο με την παρουσία. Όταν ένας εθελοντής εμφανιστεί
  πραγματικά και κάνει check-in (μέσω QR ή χειροκίνητης καταχώρησης από τον
  διοργανωτή), δημιουργείται μια εγγραφή **Attendance** — η απάντηση στο «ποιος
  ήρθε πραγματικά». Βλ. `docs/backend-discovery/api-attendance-and-qr.md` για το
  πλήρες μοντέλο.

## Δομή αποθετηρίου

```text
one-help/
├── frontend/      Εφαρμογή web Vue 3 + Vuetify 4
│   └── functions/   Cloudflare Pages Function: το proxy /api της παραγωγής
├── backend/       REST API Spring Boot 3 + MySQL + Flyway (+ Dockerfile για παραγωγή)
├── docs/          Αποφάσεις αρχιτεκτονικής, συμβόλαια API, οδηγοί παραγωγής, και
│                  χρονολογημένη αναφορά για κάθε ολοκληρωμένη φάση εργασίας
├── .github/workflows/   Pipelines CI και deployment
├── render.yaml    Blueprint της Render (φιλοξενία backend)
└── compose.yml    Προαιρετική τοπική MySQL (μόνο για ανάπτυξη)
```

Το Docker **δεν** χρειάζεται για να τρέξει η εφαρμογή τοπικά — βλ.
`backend/README_LOCAL.md`. Στην παραγωγή το backend τρέχει ως Docker image
(`backend/Dockerfile`) που χτίζει η Render.

## Κατάσταση υλοποίησης

| Domain | Κατάσταση |
|---|---|
| Authentication (εγγραφή/σύνδεση/refresh/logout) | ✅ Πραγματικό backend |
| Users & Roles | ✅ Πραγματικό backend |
| Organizations & Organizer Applications | ✅ Πραγματικό backend |
| Actions (δημόσια ανακάλυψη, διαχείριση από διοργανωτή, έλεγχος από admin) | ✅ Πραγματικό backend |
| Participation (συμμετοχή/ακύρωση, χωρητικότητα, «Οι δράσεις μου») | ✅ Πραγματικό backend |
| Attendance & QR Check-In | ✅ Πραγματικό backend |
| Reports (αναφορές προβλημάτων από εθελοντές + έλεγχος από admin) | ✅ Πραγματικό backend |
| Admin Activity log | ✅ Πραγματικό backend |
| Notifications (in-app, για διοργανωτές) | ✅ Πραγματικό backend |

Κάθε domain με «✅ Πραγματικό backend» υποστηρίζεται από MySQL μέσω Spring Boot,
χωρίς κανένα εναπομείναν localStorage/mock fallback στο frontend για αυτό το
domain. Βλ. `docs/reports/` για τη χρονολογημένη αναφορά κάθε φάσης, και
`docs/backend-discovery/` για το ακριβές συμβόλαιο API κάθε domain.

## Τεχνολογικό stack (όπως χρησιμοποιείται πραγματικά)

| Επίπεδο | Τεχνολογία |
|---|---|
| Frontend | Vue 3, Vuetify 4, Pinia, Vue Router, Vue I18n, Axios, Vite — καθαρή JavaScript, **χωρίς TypeScript** |
| Backend | Java 21, Spring Boot 3, Spring Web, Spring Data JPA, Spring Security, Bean Validation, JWT (jjwt), MapStruct, Lombok |
| Βάση δεδομένων | MySQL 8, το schema διαχειρίζεται αποκλειστικά το Flyway |
| Τοπική υποδομή | Maven Wrapper (δεν χρειάζεται ξεχωριστή εγκατάσταση Maven)· το Docker είναι προαιρετικό και χρησιμοποιείται μόνο για τοπική MySQL |
| Παραγωγή | Cloudflare Pages (frontend), Render Free (backend, Docker), TiDB Cloud Starter (βάση), GitHub Actions (CI/CD) |

Βλ. `frontend/README.md` και `backend/README.md` για την πλήρη εικόνα, μαζί με το
τι χρησιμοποιείται πραγματικά για κάθε κομμάτι.

## Ξεκινώντας

Ο πλήρης, έτοιμος-για-αντιγραφή οδηγός τοπικής εγκατάστασης (προαπαιτούμενα,
δημιουργία βάσης δεδομένων, μεταβλητές περιβάλλοντος, εκτέλεση όλων μαζί,
αντιμετώπιση προβλημάτων) βρίσκεται στο **`backend/README_LOCAL.md`** — ξεκινήστε
από εκεί. Τα `frontend/README.md` και `backend/README.md` καλύπτουν το frontend και
το backend ξεχωριστά σε μεγαλύτερο βάθος μόλις είστε έτοιμοι.

## Παραγωγική εγκατάσταση (production)

Το OneHelp τρέχει σε δωρεάν πλάνα, χωρίς δικό μας domain:

| Κομμάτι | Πού | Διεύθυνση |
|---|---|---|
| Frontend | Cloudflare Pages (project `onehelp`) | https://onehelp-1wo.pages.dev |
| Backend | Render (service `onehelp-backend`, Docker) | https://onehelp-backend.onrender.com |
| Βάση | TiDB Cloud Starter (cluster `onehelp`, Frankfurt) | — (ιδιωτική, τα στοιχεία είναι στη Render) |

- Ο browser μιλά μόνο με το domain του Pages· το `/api/*` προωθείται στη Render, ώστε τα
  cookies σύνδεσης να είναι first-party.
- Τα secrets υπάρχουν μόνο στα dashboards της Render, του Cloudflare και του GitHub —
  ποτέ στο repo.
- Η δωρεάν Render κοιμάται μετά από 15 λεπτά χωρίς κίνηση· ένα προγραμματισμένο workflow
  του GitHub (`keepalive`) την ξυπνά.

**Ό,τι χρειάζεται να βρεις ή να αλλάξεις στην παραγωγή — τι τρέχει πού, ποια
μεταβλητή ρυθμίζεται σε ποιο dashboard, αντιμετώπιση προβλημάτων — βρίσκεται στο
[`docs/production-infrastructure.md`](docs/production-infrastructure.md).** Ο οδηγός
εγκατάστασης από το μηδέν είναι στο
[`docs/deployment-free-tier.md`](docs/deployment-free-tier.md).

## Πώς κάνω αλλαγές

1. Φτιάξε branch, κάνε την αλλαγή και τρέξε τους ελέγχους τοπικά
   (`cd frontend && npm run lint && npm run build`· `cd backend && ./mvnw verify`).
2. Άνοιξε Pull Request προς το `main` — το workflow `ci` τρέχει τους ίδιους ελέγχους.
3. Κάνε merge. Το frontend ξανανεβαίνει στο Cloudflare μέσω GitHub Actions και το
   backend μέσω Render. Τα νέα migrations της βάσης τα εφαρμόζει το Flyway όταν ξεκινά
   το backend (τρέξε πρώτα το χειροκίνητο workflow `db-preflight` για να τα ελέγξεις
   πάνω στην TiDB).

## Χάρτης τεκμηρίωσης

- `docs/production-infrastructure.md` — τι τρέχει πού στην παραγωγή και πώς αλλάζει
- `docs/deployment-free-tier.md` — βήμα-βήμα εγκατάσταση παραγωγής από το μηδέν

- `backend/README_LOCAL.md` — ο πλήρης οδηγός τοπικής εγκατάστασης (ξεκινήστε εδώ)
- `frontend/README.md` — αρχιτεκτονική και συμβάσεις του frontend
- `backend/README.md` — αρχιτεκτονική του backend, και ένας οδηγός Spring Boot από
  το μηδέν
- `docs/backend-architecture/` — εγκεκριμένες αποφάσεις σχεδιασμού (ADRs, schema,
  ασφάλεια)
- `docs/backend-discovery/` — το ακριβές συμβόλαιο για το API κάθε πραγματικού
  domain
- `docs/reports/` — μια χρονολογημένη αναφορά για κάθε ολοκληρωμένη φάση εργασίας
  (ιστορικό αρχείο — δεν ενημερώνεται αναδρομικά)

## Σημείωση για συνεισφορά: κρατήστε συγχρονισμένη την Αγγλική και την Ελληνική τεκμηρίωση

Αυτό το README, όπως και κάθε άλλο README σε αυτό το αποθετήριο, διατηρείται τόσο
στα Αγγλικά (`README.md`) όσο και στα Ελληνικά (`README.el.md`). **Όποτε αλλάζετε
το ένα, ενημερώστε και το άλλο στην ίδια αλλαγή** — και τα δύο πρέπει να
περιγράφουν την ίδια κατάσταση του project. Μην αφήνετε τη μία γλώσσα να μείνει
πίσω από την άλλη.
