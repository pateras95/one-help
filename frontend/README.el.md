[🇬🇧 English](README.md) | [🇬🇷 Ελληνικά](README.el.md)

# OneHelp — Frontend

Εφαρμογή web σε Vue 3 για εθελοντές, διοργανωτές και διαχειριστές. Καθαρή
JavaScript — καμία TypeScript πουθενά σε αυτό το project.

Για την πλήρη τοπική εγκατάσταση (εγκατάσταση Node, clone, αρχεία περιβάλλοντος,
εκτέλεση όλων μαζί με το backend και τη MySQL), βλ.
**[`backend/README_LOCAL.md`](../backend/README_LOCAL.md)** — αυτή είναι η ενιαία
πηγή αλήθειας για την τοπική εγκατάσταση σε όλο το αποθετήριο. Αυτό το έγγραφο
καλύπτει την αρχιτεκτονική και τις συμβάσεις του frontend αφού έχετε ήδη
εκκινήσει το project.

## Πίνακας περιεχομένων

- [Stack](#stack)
- [Γρήγορη εκκίνηση](#γρήγορη-εκκίνηση)
- [Δομή φακέλων](#δομή-φακέλων)
- [Αρχιτεκτονική με βάση τα features](#αρχιτεκτονική-με-βάση-τα-features)
- [Ροή αιτήματος: View → Store → Service → HTTP → API](#ροή-αιτήματος-view--store--service--http--api)
- [Κανονικοποίηση API](#κανονικοποίηση-api)
- [Authentication](#authentication)
- [Δρομολόγηση με βάση τον ρόλο](#δρομολόγηση-με-βάση-τον-ρόλο)
- [Localization](#localization)
- [Χάρτης](#χάρτης)
- [QR check-in](#qr-check-in)
- [Ρύθμιση περιβάλλοντος](#ρύθμιση-περιβάλλοντος)
- [Προσθήκη νέου feature](#προσθήκη-νέου-feature)

## Stack

| Κομμάτι | Σε τι χρησιμεύει |
|---|---|
| [Vue 3](https://vuejs.org/) | Framework components — `<script setup>` composition API παντού, όχι Options API |
| [Vite](https://vitejs.dev/) | Dev server και build tool (θύρα `5173`, καρφωμένη στο `vite.config.js`) |
| [Vuetify 3](https://vuetifyjs.com/) | Βιβλιοθήκη Material components — auto-imported (`vite-plugin-vuetify`), οπότε τα αρχεία `.vue` χρησιμοποιούν `<VBtn>`, `<VDialog>` κ.λπ. χωρίς ρητό import |
| [Pinia](https://pinia.vuejs.org/) | Διαχείριση state — ένα store ανά feature domain, συν μερικά stores γενικά για την εφαρμογή |
| [Vue Router](https://router.vuejs.org/) | Δρομολόγηση, με ένα καθολικό navigation guard για ελέγχους authentication/ρόλου |
| [Vue I18n](https://vue-i18n.intlify.org/) | Localization Ελληνικά/Αγγλικά |
| [Axios](https://axios-http.com/) | HTTP client — ένα κοινό instance για κάθε πραγματική κλήση στο backend |
| [Leaflet](https://leafletjs.com/) | Ο χάρτης δράσεων (Actions Map) και ο επιλογέας τοποθεσίας |
| `qrcode` / `vue-qrcode-reader` | Εμφάνιση του κωδικού QR check-in ενός διοργανωτή / σάρωσή του ως εθελοντής |

Καμία TypeScript, καμία άλλη βιβλιοθήκη διαχείρισης state πέρα από το Pinia, κανένα
άλλο CSS framework πέρα από αυτό του ίδιου του Vuetify. Απαιτείται Node `>=22`
(`engines.node` στο `package.json`).

## Γρήγορη εκκίνηση

```bash
cd frontend
npm install
npm run dev      # http://localhost:5173
```

Άλλες εντολές:

```bash
npm run build     # production build στο dist/
npm run preview   # τοπική εξυπηρέτηση του production build
npm run lint      # eslint . --ext .js,.vue
```

Θα χρειαστείτε το `frontend/.env.local` (αντιγραμμένο από το `.env.example`) να
δείχνει σε ένα backend που τρέχει — βλ. [Ρύθμιση περιβάλλοντος](#ρύθμιση-περιβάλλοντος)
παρακάτω, ή τον πλήρη οδηγό στο `backend/README_LOCAL.md`.

## Δομή φακέλων

```text
frontend/src/
├── features/       Domain-oriented modules — δείτε παρακάτω, εδώ ζει ο περισσότερος κώδικας
├── components/     Επαναχρησιμοποιήσιμο UI ανεξάρτητο από feature (common/, feedback/, layout/)
├── views/          Γενικές σελίδες χωρίς έναν συγκεκριμένο ιδιοκτήτη feature (Home, 404, Unauthorized)
├── layouts/        Κελύφη σελίδας που επιλέγονται ανά route (AuthLayout, DefaultLayout)
├── router/         Instance του router, το navigation guard authentication/ρόλου, οι πίνακες routes
├── stores/         Pinia stores που δεν ανήκουν σε ένα feature (locale, notifications)
├── services/       Ο κοινός HTTP client, η γέφυρα token στη μνήμη, και οι normalizers του API
├── locales/        Λεξικά μηνυμάτων vue-i18n (el/, en/), ένα αρχείο ανά feature
├── plugins/        Ρύθμιση plugins της Vue που καλείται από το main.js (i18n, vuetify)
├── constants/      Καθολικοί πίνακες αναζήτησης (ρόλοι, routes, κατηγορίες δράσεων)
├── config/         Μικρά αντικείμενα ρύθμισης εκτέλεσης — branding tokens, ρύθμιση tiles χάρτη
├── utils/          Μικρά γενικά βοηθητικά χωρίς σχέση με συγκεκριμένο feature (μορφοποίηση ημερομηνιών κ.λπ.)
└── styles/         Καθολικό CSS
```

Κάθε φάκελος εδώ υπάρχει για έναν λόγο, όχι απλώς από σύμβαση — αξίζει να
εξηγηθούν μερικοί:

- **`components/` έναντι του δικού του `components/` ενός feature**: το
  `src/components/` περιέχει UI χωρίς καμία γνώση domain (ένα κουμπί, ένα loading
  spinner, το nav του κελύφους της εφαρμογής) — κάτι σαν το `OHButton.vue` δεν
  ξέρει ούτε νοιάζεται τι είναι μια «Participation». Το δικό του
  `features/x/components/` ενός feature περιέχει UI που *γνωρίζει* τα δεδομένα
  αυτού του feature (π.χ. το `features/participation/components/MyActionCard.vue`
  εμφανίζει μια συγκεκριμένη εγγραφή participation).
- **`services/` (top-level) έναντι του δικού του `services/` ενός feature**: το
  `src/services/http.js` είναι το ένα κοινό instance axios που εισάγει κάθε
  πραγματικό service ενός feature — διαχειρίζεται κεντρικά τα headers
  authentication και τη λογική επανάληψης 401/refresh. Τα αρχεία
  `src/services/normalizeApi*.js` είναι το ένα σημείο όπου η μορφή/casing κάθε DTO
  του backend μεταφράζεται σε αυτό που περιμένει το UI (βλ.
  [Κανονικοποίηση API](#κανονικοποίηση-api)). Το δικό του
  `features/x/services/x.service.js` ενός feature είναι εκεί όπου ζουν οι
  πραγματικές κλήσεις endpoint αυτού του feature, χτισμένες πάνω στο κοινό
  `httpClient`.
- **`stores/` (top-level) έναντι του δικού του `stores/` ενός feature**: τα
  top-level stores κρατούν state πραγματικά καθολικό για την εφαρμογή (ποιο locale
  είναι ενεργό, η ουρά ειδοποιήσεων toast). Οτιδήποτε άλλο — τα δικά του δεδομένα
  και το loading state ενός feature — ζει στο δικό του `stores/x.store.js`.

## Αρχιτεκτονική με βάση τα features

Σχεδόν όλος ο κώδικας που αφορά domain ζει κάτω από το `features/<name>/`. Η
εσωτερική διάταξη είναι συνεπής, αν και δεν χρειάζεται κάθε feature όλους τους
φακέλους:

```text
features/participation/
├── services/    participation.service.js — πραγματικές κλήσεις axios στο backend
├── stores/      participation.store.js — Pinia store που περιτυλίγει το service
├── components/  MyActionCard.vue, ParticipationPanel.vue — UI ειδικό για το feature
├── views/       MyActionsView.vue — μια δρομολογημένη σελίδα
└── utils/       participationStatus.js, participationErrors.js — μικρά βοηθητικά domain
```

Τρέχοντα features: `auth`, `actions`, `organizer`, `organizerApplication`,
`participation`, `attendance`, `admin`, `map`. Ένα feature αποκτά δικό του
`routes.js` όταν κατέχει routes απευθείας (τα περισσότερα το κάνουν)· τα views του
`participation`, για παράδειγμα, προσπελαύνονται από routes που είναι
καταχωρημένα αλλού, οπότε δεν έχει δικό του `routes.js`.

Τα features που ακόμα καλούν mock δεδομένα (Reports, το μεγαλύτερο μέρος του
Admin) έχουν επιπλέον έναν φάκελο `mocks/` — fixtures βασισμένα σε `localStorage`
που αντικαθιστούν το backend domain που δεν έχει υλοποιηθεί ακόμα. **Ένα feature
χωρίς φάκελο `mocks/` είναι πλήρως πραγματικό** — τα `attendance`,
`organizerApplication` και `participation` είναι τα πιο καθαρά παραδείγματα: μόλις
δημοσιευτεί η φάση backend ενός domain, ο φάκελος mock του διαγράφεται εντελώς,
δεν κρατιέται «για κάθε ενδεχόμενο».

## Ροή αιτήματος: View → Store → Service → HTTP → API

Κάθε πραγματικό (ενταγμένο στο backend) feature ακολουθεί την ίδια αλυσίδα.
Συγκεκριμένα, η δήλωση συμμετοχής σε μια δράση:

```text
ParticipationPanel.vue                  (component)
    │  participationStore.join(actionId)
    ▼
participation.store.js  join()          (Pinia store)
    │  joinAction(actionId)
    ▼
participation.service.js  joinAction()  (service του feature)
    │  httpClient.post(`/actions/${actionId}/participate`)
    ▼
services/http.js  httpClient            (κοινό instance axios)
    │  POST http://localhost:8080/api/v1/actions/{id}/participate
    ▼
Backend Spring Boot (βλ. backend/README.md)
```

Κάθε επίπεδο έχει ακριβώς μία δουλειά:

- **View/component** — εμφανίζει UI, διαβάζει state από το store, καλεί *actions*
  του store (ποτέ απευθείας το service, ποτέ απευθείας το `httpClient`).
- **Store** (Pinia) — κατέχει το state του feature (`loading`, `error`, τα ίδια τα
  δεδομένα), καλεί το service, και αποφασίζει τι θα κάνει με το αποτέλεσμα (π.χ.
  επαναφορτώνει μια πλήρη λίστα αντί να ενσωματώσει μερική απάντηση, όταν το
  backend υπολογίζει παράγωγα πεδία όπως το `registeredCount` που το store δεν
  μπορεί με ασφάλεια να μαντέψει).
- **Service** (`*.service.js`) — το μόνο σημείο που γνωρίζει το πραγματικό
  path/method/payload του endpoint. Περιτυλίγει την ωμή κλήση axios, μεταφράζει
  ένα σφάλμα που πιάστηκε στον δικό του σταθερό κωδικό σφάλματος του feature
  (μέσω ενός `CODE_MAP`), και περνάει την ωμή απάντηση από έναν normalizer πριν
  την επιστρέψει.
- **`httpClient`** (`services/http.js`) — ένα κοινό instance axios για όλη την
  εφαρμογή: προσαρτά το bearer token σε κάθε αίτημα, και επαναλαμβάνει σιωπηλά ένα
  αίτημα μία φορά μετά από ένα διαφανές refresh token σε 401 (βλ.
  [Authentication](#authentication)).

## Κανονικοποίηση API

Το JSON του backend χρησιμοποιεί μορφές Java-ιδιωματικές: τιμές enum σε
`UPPER_SNAKE_CASE` (`"CONFIRMED"`, `"CHECKED_IN"`), ISO instants, και ονόματα
πεδίων DTO που δεν ταιριάζουν πάντα με αυτό που ιστορικά περίμενε ένα component
(πολλά components χτίστηκαν πρώτα πάνω σε mock δεδομένα, πριν υπάρξει το
πραγματικό backend). Αντί να σπρώξουμε αυτή τη μετάφραση σε κάθε component, κάθε
domain έχει ακριβώς ένα αρχείο normalizer:

| Αρχείο | Μεταφράζει |
|---|---|
| `normalizeApiUser.js` | Casing ρόλου/κατάστασης χρήστη (`"VOLUNTEER"` → `volunteer`) |
| `normalizeApiAction.js` | Casing κατηγορίας/επείγοντος/κατάστασης/lifecycle της Action, UTC instant ↔ ζωνική τοπική ημερομηνία/ώρα |
| `normalizeApiOrganization.js` | Casing κατάστασης/τύπου Organization |
| `normalizeApiParticipation.js` | Casing κατάστασης Participation· αφαιρεί σκόπιμα το `userId` (ένας εθελοντής βλέπει πάντα μόνο τη δική του συμμετοχή) |
| `normalizeApiAttendance.js` | Casing κατάστασης/μεθόδου check-in της Attendance |

Κάθε ένα είναι το μοναδικό σημείο όπου γίνεται η αντιστοίχισή του, και προς τις
δύο κατευθύνσεις όπου ένα request body χρειάζεται την αντίστροφη μετάφραση (π.χ. η
`categoryIdToApi()` στο `normalizeApiAction.js`). Αν προσθέσετε ένα νέο feature
ενταγμένο στο backend, προσθέστε δικό του `normalizeApiX.js` αντί να ενσωματώσετε
λογική casing μέσα σε ένα service ή component.

## Authentication

Το access token ζει **μόνο στη μνήμη** — μια απλή μεταβλητή σε επίπεδο module στο
`services/authSession.js` (`getAccessToken`/`setAccessToken`/`clearAccessToken`),
ποτέ σε `localStorage`, `sessionStorage`, IndexedDB, ή cookie φτιαγμένο από το
frontend. Χάνεται σε κάθε ανανέωση σελίδας, εσκεμμένα.

Το refresh token είναι ένα **HttpOnly cookie** που το frontend δεν διαβάζει ποτέ
απευθείας — το `withCredentials: true` του `httpClient` είναι αυτό που επιτρέπει
στον browser να το στέλνει αυτόματα στο `POST /auth/refresh`.

Κατά τη φόρτωση της εφαρμογής, το `auth.store.js` καλεί απευθείας το `POST
/auth/refresh` (όχι πρώτα το `GET /auth/me` — δεν υπάρχει token στη μνήμη σε μια
φρέσκια φόρτωση, οπότε αυτό θα ήταν απλώς ένα εγγυημένο 401). Αν το HttpOnly
cookie είναι ακόμα έγκυρο, το session αποκαθίσταται σιωπηλά· αν όχι, η εφαρμογή
είναι απλώς στην κανονική της κατάσταση αποσύνδεσης — χωρίς κανένα μήνυμα
σφάλματος.

Ο response interceptor του `services/http.js` διαχειρίζεται τη λήξη του token
διαφανώς κατά την κανονική χρήση: οποιοδήποτε 401 που δεν προέρχεται από τα ίδια
τα `/auth/login`/`/auth/register`/`/auth/refresh` ενεργοποιεί ένα single-flight
σιωπηλό refresh (ταυτόχρονα 401 μοιράζονται ένα ενεργό `POST /auth/refresh`), και
μετά επαναλαμβάνει το αρχικό αίτημα μία φορά με το νέο token.

## Δρομολόγηση με βάση τον ρόλο

Το `constants/roles.js` ορίζει τα κανονικά ids ρόλων:

```js
export const ROLES = {
  VOLUNTEER: 'volunteer',
  ORGANIZER: 'organizer',
  MODERATOR: 'moderator',
  ADMINISTRATOR: 'administrator'
}
```

Το `MODERATOR` είναι δεσμευμένο σε αυτή τη σταθερά αλλά δεν ανατίθεται ποτέ στην
πράξη — το πραγματικό enum `UserRole` του backend έχει ακριβώς τρεις τιμές
(`VOLUNTEER`, `ORGANIZER`, `ADMINISTRATOR`, βλ. `backend/README.md`), και δεν
χτίζεται ποτέ UI για αυτό.

Τα routes δηλώνουν τις δικές τους απαιτήσεις μέσω `meta`:

```js
{
  path: '/organizer/actions/:actionId/check-in',
  component: () => import('@/features/attendance/views/OrganizerCheckInView.vue'),
  meta: { requiresAuth: true, roles: [ROLES.ORGANIZER] }
}
```

Το `router/authGuard.js` τρέχει σε κάθε πλοήγηση: περιμένει την αρχικοποίηση του
session, μετά ελέγχει το `meta.guestOnly` (ανακατευθύνει έναν ήδη
αυθεντικοποιημένο χρήστη μακριά από login/register), το `meta.requiresAuth`
(ανακατευθύνει στο `/login` αν δεν είναι αυθεντικοποιημένος, διατηρώντας τον
προορισμό ως παράμετρο query `redirect`), και το `meta.roles` (ανακατευθύνει στη
σελίδα Unauthorized αν ο ρόλος του αυθεντικοποιημένου χρήστη δεν είναι στη λίστα).

**Αυτό το guard είναι μια ευκολία UX, όχι πραγματική ασφάλεια** — απλώς κρύβει
σελίδες που δεν θα έπρεπε να βλέπει ο τρέχων χρήστης· κάθε endpoint που προστατεύει
ελέγχεται ανεξάρτητα ως προς τον ρόλο και server-side (`@PreAuthorize` στο
controller του Spring — βλ. `backend/README.md` § Authentication & Security), που
είναι το επίπεδο που πραγματικά επιβάλλει κάτι.

## Localization

Ελληνικά (`el`) και Αγγλικά (`en`), ένα module JS ανά feature ανά locale κάτω από
το `locales/{el,en}/`, συγκεντρωμένα από το `locales/index.js` και καταχωρημένα με
`createI18n({ legacy: false, ... })` στο `plugins/i18n.js`.

Ένα component διαβάζει μεταφράσεις με τον τυπικό τρόπο του vue-i18n:

```js
const { t, locale } = useI18n()
t('participation.panelTitle')
```

Η αλλαγή locale δεν περνάει απευθείας από τον δικό του setter του `useI18n()` —
περνάει από το `setLocale()` του `stores/locale.store.js`, το οποίο θέτει το
`i18n.global.locale.value`, αποθηκεύει την επιλογή στο `localStorage`, και
συγχρονίζει το `document.documentElement.lang`. Το
`components/common/OHLanguageSwitcher.vue` είναι το σημείο εισόδου στο UI.

## Χάρτης

Τα `features/map/components/ActionsMap.vue` και `.../LocationPickerMap.vue` είναι
τα μόνα δύο components που αγγίζουν απευθείας το Leaflet — και τα δύο είναι
σκόπιμα λεπτά wrappers, ασφαλή ως προς το lifecycle, που απομονώνουν κάθε
απευθείας πρόσβαση DOM/Leaflet σε ένα μέρος το καθένα. Το URL του tile server
προέρχεται από το `VITE_MAP_TILE_URL` (βλ.
[Ρύθμιση περιβάλλοντος](#ρύθμιση-περιβάλλοντος)) μέσω του `config/map.js`.

## QR check-in

Δύο ξεχωριστοί ρόλοι, δύο ξεχωριστά components:

- **Ο διοργανωτής** (`features/attendance/views/OrganizerCheckInView.vue`)
  δημιουργεί και εμφανίζει έναν κωδικό QR για τη δράση του, αποδοσμένο client-side
  με το πακέτο `qrcode` από το signed token που εκδίδει το backend.
- **Ο εθελοντής** (`features/attendance/views/CheckInView.vue`) τον σαρώνει με την
  κάμερα της συσκευής του μέσω του `<QrcodeStream>` του `vue-qrcode-reader`.

Το ίδιο το token είναι αδιαφανές για το frontend — αποδίδεται/σαρώνεται ως string
και στέλνεται απευθείας στο backend για επικύρωση· το frontend δεν αποκωδικοποιεί
ούτε εμπιστεύεται ποτέ τίποτα μέσα σε αυτό. Βλ.
`docs/backend-discovery/api-attendance-and-qr.md` για το πλήρες μοντέλο ασφάλειας,
και `backend/README.md` § QR Check-In για την πλευρά του backend.

## Ρύθμιση περιβάλλοντος

Αντιγράψτε το `frontend/.env.example` στο `frontend/.env.local` (εξαιρείται από το
git — δική του σύμβαση του Vite για «τοπικές παρακάμψεις») και συμπληρώστε
πραγματικές τιμές:

| Μεταβλητή | Τι ελέγχει |
|---|---|
| `VITE_API_BASE_URL` | Το βασικό URL στο οποίο το frontend καλεί το backend — `http://localhost:8080/api/v1` τοπικά |
| `VITE_DATA_SOURCE` | `api` ή `mock` — διαβάζεται μόνο από το `features/auth/services/auth.service.js`· κάθε άλλο πραγματικό service feature καλεί πάντα το πραγματικό backend ανεξάρτητα από αυτή την τιμή |
| `VITE_MAP_TILE_URL` | Ο tile server OpenStreetMap που χρησιμοποιεί το view του χάρτη |

Ποτέ μην κάνετε commit το `.env.local` ή οποιοδήποτε αρχείο περιέχει πραγματικές
τιμές.

## Προσθήκη νέου feature

Ακολουθώντας την υπάρχουσα σύμβαση του project (όχι έναν αυστηρό κανόνα του
Vue/Vite):

1. Δημιουργήστε το `features/<name>/` με τουλάχιστον `services/`, `stores/`,
   `views/`.
2. Γράψτε το `<name>.service.js` — μόνο πραγματικές κλήσεις `httpClient`,
   ακολουθώντας τη μορφή ενός υπάρχοντος πραγματικού service όπως το
   `participation.service.js`. Προσθέστε ένα `CODE_MAP` που μεταφράζει κωδικούς
   σφάλματος του backend στους δικούς σας σταθερούς κωδικούς του feature.
3. Αν η μορφή DTO του backend δεν ταιριάζει ήδη με αυτό που χρειάζονται τα
   components, προσθέστε `services/normalizeApi<Name>.js`.
4. Γράψτε το `<name>.store.js` — ένα Pinia store που περιτυλίγει το service, με το
   δικό του state loading/error.
5. Χτίστε τα views/components, συνδέοντάς τα μόνο με τις actions και το state του
   store.
6. Καταχωρήστε routes (νέο `routes.js` αν το feature κατέχει δικές του σελίδες) με
   τα σωστά `meta.requiresAuth`/`meta.roles`.
7. Προσθέστε εγγραφές μετάφρασης κάτω από το `locales/{el,en}/<name>.js`.
8. Αν αυτό το feature αντικαθιστά ένα mock, διαγράψτε τον φάκελο/αρχεία του mock
   εντελώς μόλις κανένα component δεν τα εισάγει πια — μην αφήνετε νεκρό κώδικα
   mock «για κάθε ενδεχόμενο».
