[🇬🇧 English](README.md) | [🇬🇷 Ελληνικά](README.el.md)

# OneHelp — Backend

REST API σε Spring Boot 3 / Java 21 / MySQL 8 για το OneHelp.

Αυτό το έγγραφο εξυπηρετεί δύο σκοπούς ταυτόχρονα:

1. **Τεκμηρίωση αναφοράς** για το backend του OneHelp — την πραγματική δομή, τις
   συμβάσεις και τα domains του.
2. **Έναν πρακτικό οδηγό εκμάθησης Spring Boot**, για κάποιον που ήδη καταλαβαίνει
   προγραμματισμό (ίσως frontend development) αλλά είναι πιο νέος στο
   backend/Spring development. Δεν προϋποθέτει προηγούμενη γνώση Spring, αλλά δεν
   είναι ούτε ένα γενικό εγχειρίδιο Java — κάθε έννοια εξηγείται μέσα από τον
   πραγματικό κώδικα αυτού του project.

Για πρακτική τοπική εγκατάσταση (εγκατάσταση Java/MySQL, μεταβλητές περιβάλλοντος,
εκτέλεση όλων μαζί, αντιμετώπιση προβλημάτων), βλ.
**[`backend/README_LOCAL.md`](README_LOCAL.md)** — τον πλήρη, έτοιμο-για-αντιγραφή
οδηγό. Αυτό το έγγραφο αφορά την κατανόηση του κώδικα, όχι την εγκατάσταση
προαπαιτούμενων.

## Πίνακας περιεχομένων

- [Γρήγορη εκκίνηση](#γρήγορη-εκκίνηση)
- [Τεχνολογικό stack](#τεχνολογικό-stack)
- [Δομή project](#δομή-project)
- [Βασικές έννοιες, εξηγημένες μέσα από αυτόν τον κώδικα](#βασικές-έννοιες-εξηγημένες-μέσα-από-αυτόν-τον-κώδικα)
- [Μια πλήρης διαδρομή αιτήματος: δήλωση συμμετοχής σε δράση](#μια-πλήρης-διαδρομή-αιτήματος-δήλωση-συμμετοχής-σε-δράση)
- [Μια δεύτερη διαδρομή: check-in μέσω QR](#μια-δεύτερη-διαδρομή-check-in-μέσω-qr)
- [Βάση δεδομένων & Flyway](#βάση-δεδομένων--flyway)
- [Authentication & ασφάλεια](#authentication--ασφάλεια)
- [Ρόλοι](#ρόλοι)
- [Μοντέλο domain](#μοντέλο-domain)
- [Participation έναντι Attendance](#participation-έναντι-attendance)
- [Check-in μέσω QR](#check-in-μέσω-qr)
- [Transactions & concurrency](#transactions--concurrency)
- [Διαχείριση σφαλμάτων](#διαχείριση-σφαλμάτων)
- [Testing](#testing)
- [Πώς να προσθέσετε ένα νέο backend feature](#πώς-να-προσθέσετε-ένα-νέο-backend-feature)
- [Μεταβλητές περιβάλλοντος](#μεταβλητές-περιβάλλοντος)

## Γρήγορη εκκίνηση

```bash
cd backend
set -a && source .env && set +a
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

Απαιτεί το `backend/.env` (αντιγραμμένο από το `.env.example`) και μια
προσβάσιμη βάση δεδομένων MySQL 8 ήδη έτοιμη — βλ. `backend/README_LOCAL.md` για
κάθε βήμα από ένα εντελώς καθαρό μηχάνημα.

```bash
./mvnw clean verify   # πλήρες build + όλα τα tests, έναντι πραγματικής MySQL
./mvnw -v              # επιβεβαίωση ότι το Maven Wrapper λειτουργεί (δεν χρειάζεται ξεχωριστή εγκατάσταση Maven)
```

## Τεχνολογικό stack

Κάθε dependency παρακάτω είναι πραγματικά δηλωμένο στο `pom.xml` — τίποτα
φιλόδοξο/μελλοντικό.

| Dependency | Σε τι χρησιμεύει |
|---|---|
| **Java 21** | Η γλώσσα. `<java.version>21</java.version>` στο `pom.xml`. |
| **Spring Boot 3.3.4** | Το framework εφαρμογής — auto-configuration, ενσωματωμένο Tomcat, όλο το οικοσύστημα παρακάτω. |
| **Spring Web** (`spring-boot-starter-web`) | REST controllers, σειριοποίηση JSON (Jackson), ο ενσωματωμένος servlet container. |
| **Spring Data JPA** (`spring-boot-starter-data-jpa`) | Interfaces repository που υποστηρίζονται από Hibernate — βλ. [Repository](#repository). |
| **Spring Security** (`spring-boot-starter-security`) | Η αλυσίδα φίλτρων authentication/authorization και τα annotations method-security (`@PreAuthorize`). |
| **Bean Validation** (`spring-boot-starter-validation`) | `@Valid`/`@NotBlank`/`@Size`/κ.λπ. σε request DTOs. |
| **MySQL 8** (`mysql-connector-j`) | Η βάση δεδομένων — η μόνη που στοχεύει αυτό το project. |
| **Flyway** (`flyway-core`, `flyway-mysql`) | Το *μόνο* πράγμα που επιτρέπεται να δημιουργεί ή να αλλάζει πίνακες βάσης δεδομένων — βλ. [Βάση δεδομένων & Flyway](#βάση-δεδομένων--flyway). |
| **Maven / Maven Wrapper** | Εργαλείο build — το `./mvnw` κατεβάζει μόνο του την ακριβή σωστή έκδοση Maven· δεν χρειάζεται καθολική εγκατάσταση Maven. |
| **JWT** (`jjwt-api`/`jjwt-impl`/`jjwt-jackson` 0.12.6) | Υπογράφει και επαληθεύει tokens πρόσβασης/QR — βλ. [Authentication & ασφάλεια](#authentication--ασφάλεια). |
| **MapStruct 1.6.2** | Παράγει απλό κώδικα αντιστοίχισης Entity → DTO κατά τον χρόνο μεταγλώττισης (χρησιμοποιείται για μερικά απλά mappers· τα περισσότερα mappers σε αυτό το project είναι γραμμένα με το χέρι — βλ. [Mapper](#mapper)). |
| **Lombok** | Παράγει getters/setters (`@Getter`/`@Setter`) στα entities, για να μειώσει τον boilerplate κώδικα. |
| **springdoc-openapi 2.6.0** | Παράγει το Swagger UI / OpenAPI JSON, ενεργό μόνο κάτω από το προφίλ `local`. |
| **JUnit 5 + Mockito + AssertJ** (μέσω `spring-boot-starter-test`) | Unit και integration testing — βλ. [Testing](#testing). |
| **Apache HttpClient 5** (test scope) | Υποστηρίζει το `TestRestTemplate` στα integration tests — παρακάμπτει έναν περιορισμό του JDK `HttpURLConnection` με αποκρίσεις POST εκτός 2xx. |

**Δεν χρησιμοποιείται**: PostgreSQL, TypeScript (το backend είναι έτσι κι αλλιώς
μόνο Java), Docker στην τοπική ανάπτυξη (προαιρετικά μόνο για τοπική MySQL· το production image το χτίζει η Render από το `Dockerfile`),
καμία αποθήκη NoSQL, καμία ουρά μηνυμάτων.

## Δομή project

```text
backend/src/main/java/com/onehelp/backend/
├── auth/            Εγγραφή, σύνδεση, refresh, logout
├── users/            Λογαριασμοί χρηστών, ρόλοι, διαχείριση χρηστών από admin
├── organizations/    Οργανώσεις, αιτήσεις διοργανωτών, υποβιβασμός
├── actions/          Ευκαιρίες εθελοντισμού, moderation
├── participation/    Εθελοντές που δηλώνουν/ακυρώνουν συμμετοχή σε δράσεις
├── attendance/       Check-in μέσω QR/χειροκίνητα, check-out
└── common/           Εγκάρσια θέματα: ασφάλεια, διαχείριση σφαλμάτων, κοινοί τύποι web/persistence
```

Κάθε πακέτο domain (`auth`, `users`, `organizations`, `actions`, `participation`,
`attendance`) ακολουθεί την ίδια εσωτερική μορφή:

```text
attendance/
├── controller/    HTTP endpoints — λεπτά, χωρίς επιχειρησιακή λογική
├── service/       Interfaces που περιγράφουν τις επιχειρησιακές λειτουργίες
├── service/impl/  Η πραγματική επιχειρησιακή λογική και τα όρια transaction
├── repository/     Interfaces Spring Data JPA — πρόσβαση στη βάση δεδομένων
├── entity/         Κλάσεις @Entity — μία ανά πίνακα βάσης δεδομένων, συν enums
├── dto/             Μορφές request/response που εκτίθενται μέσω HTTP
├── mapper/          Μετάφραση Entity → DTO
└── exception/       Τύποι σφαλμάτων ειδικοί για το domain
```

Αυτό δεν είναι απαίτηση του Spring — είναι δική σύμβαση αυτού του project (βλ.
[Πώς να προσθέσετε ένα νέο backend feature](#πώς-να-προσθέσετε-ένα-νέο-backend-feature)).

## Βασικές έννοιες, εξηγημένες μέσα από αυτόν τον κώδικα

Αν ήδη γνωρίζετε αυτές τις έννοιες του Spring, προχωρήστε παρακάτω. Αν όχι, κάθε
μία εξηγείται με μια πραγματική κλάση από αυτό το project — όχι ένα toy example.

### Controller

Ένα Controller είναι το σημείο εισόδου για ένα αίτημα HTTP — δέχεται το αίτημα, το
αναθέτει σε ένα Service, και επιστρέφει μια απάντηση που το Spring σειριοποιεί σε
JSON. Τα Controllers πρέπει να παραμένουν **λεπτά (thin)**: καμία επιχειρησιακή
λογική, καμία απευθείας πρόσβαση στη βάση δεδομένων, απλώς μετάφραση HTTP ↔
κλήσεων μεθόδων Java.

Πραγματικό παράδειγμα, `attendance/controller/AttendanceController.java`:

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

Προσέξτε τι *δεν* κάνει αυτή η μέθοδος: δεν αγγίζει κανένα repository, δεν
υλοποιεί κανέναν κανόνα check-in, δεν αποφασίζει αν το token είναι έγκυρο. Απλώς
εξάγει ποιος καλεί (`currentUserProvider.currentUserId()`), επικυρώνει τη μορφή
του αιτήματος (`@Valid`), ελέγχει τον ρόλο του καλούντος (`@PreAuthorize`), και
αναθέτει στο `AttendanceService`. Όλη η πραγματική λογική ζει ένα επίπεδο πιο
κάτω, στο Service.

### DTO (Data Transfer Object)

Ένα DTO είναι ένα απλό αντικείμενο που περιγράφει ακριβώς τι περνάει μέσω δικτύου
— ένα request body που έρχεται, ή ένα response body που φεύγει. **Τα entities δεν
επιστρέφονται ποτέ απευθείας από ένα controller** — ένα DTO βρίσκεται πάντα
ενδιάμεσα, για δύο λόγους: ένα entity μπορεί να έχει πεδία που δεν πρέπει ποτέ να
γίνουν δημόσια (ένα password hash), και η μορφή ενός entity είναι ζήτημα βάσης
δεδομένων, ενώ η μορφή ενός DTO είναι ζήτημα συμβολαίου API — επιτρέπεται να
αποκλίνουν.

Πραγματικό request DTO, `attendance/dto/QrCheckInRequest.java`:

```java
public record QrCheckInRequest(@NotBlank String token) {}
```

Αυτό το project χρησιμοποιεί `record` της Java για κάθε DTO — αμετάβλητο, δεν
χρειάζεται Lombok ειδικά για αυτά. Το `@NotBlank` είναι annotation Bean
Validation· σε συνδυασμό με το `@Valid` στην παράμετρο του controller, ένα κενό/
απόν `token` απορρίπτεται αυτόματα με 422 πριν καν τρέξει το σώμα της μεθόδου του
controller (βλ. [Διαχείριση σφαλμάτων](#διαχείριση-σφαλμάτων)).

Πραγματικό response DTO, `attendance/dto/AttendanceResponse.java`:

```java
public record AttendanceResponse(
        UUID id, UUID participationId, UUID actionId, UUID userId,
        AttendanceStatus status, Instant checkedInAt, Instant checkedOutAt,
        CheckInMethod checkInMethod, UUID recordedByOrganizerId) {}
```

Προσέξτε ότι αυτό δεν αντικατοπτρίζει απλώς τυχαία τα πεδία του entity
`Attendance` ένα-προς-ένα — είναι μια σκόπιμη επιλογή του τι ακριβώς είναι ασφαλές
να εκτεθεί, και το `recordedByOrganizerId` γεμίζει υπό όρους ανάλογα με το *ποιος
ρωτάει* (βλ. [Mapper](#mapper)).

### Entity

Μια κλάση `@Entity` αντιστοιχίζει ένα αντικείμενο Java σε έναν πίνακα βάσης
δεδομένων — αυτό διαβάζει και γράφει το Hibernate (η υλοποίηση JPA που
χρησιμοποιεί το Spring Data JPA).

Πραγματικό παράδειγμα, `attendance/entity/Attendance.java` (περικομμένο):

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

Τι σημαίνει το καθένα, όπως χρησιμοποιείται πραγματικά σε αυτό το project:

- **`@Id`** — το primary key. Αυτό το project δεν χρησιμοποιεί ποτέ
  `@GeneratedValue` — κάθε id είναι ένα UUID που παράγεται στον κώδικα εφαρμογής
  (`UUID.randomUUID()`), αποθηκευμένο ως `CHAR(36)`, όχι έναν αυτόματα
  αυξανόμενο ακέραιο.
- **Αντιστοίχιση πίνακα** — το `@Table(name = "attendance")` συνδέει αυτή την
  κλάση με τον πίνακα `attendance` (που δημιουργείται από ένα migration του
  Flyway, ποτέ από το Hibernate — βλ. [Βάση δεδομένων & Flyway](#βάση-δεδομένων--flyway)).
  Το `@Column` αντιστοιχίζει κάθε πεδίο στο ακριβές όνομα στήλης του.
- **Σχέσεις** — αυτό το project σκόπιμα **δεν** χρησιμοποιεί annotations σχέσεων
  JPA (`@ManyToOne`, `@OneToMany`). Ένα πεδίο όπως το `Action.organizationId` είναι
  ένα απλό `UUID`, που επιλύεται με ξεχωριστή αναζήτηση repository όταν χρειάζεται.
  Αυτό κρατάει τα entities απλά και αποφεύγει απρόσμενα lazy-loading queries.
- **Enums** — το `@Enumerated(EnumType.STRING)` αποθηκεύει το όνομα του enum
  (`"CHECKED_IN"`), ποτέ την ordinal θέση του — ασφαλές να αναδιαταχθούν οι
  δηλωμένες τιμές του enum αργότερα χωρίς να καταστραφούν υπάρχοντα δεδομένα.
- **Χρονοσφραγίδες (timestamps)** — τα `@CreatedDate`/`@LastModifiedDate` (από το
  `@EntityListeners(AuditingEntityListener.class)`) τίθενται αυτόματα από το
  Spring Data JPA κατά την εισαγωγή/ενημέρωση. Κάθε timestamp σε αυτό το project
  είναι `Instant` (πάντα UTC), ποτέ τύπος χωρίς γνώση ζώνης ώρας.
- **Optimistic locking** — `@Version` σε ένα πεδίο `Long`. Κάθε μεταβλητό entity
  έχει ένα. Όταν δύο αιτήματα προσπαθούν να ενημερώσουν την ίδια γραμμή
  ταυτόχρονα, η δεύτερη εγγραφή αποτυγχάνει με `OptimisticLockingFailureException`
  αντί να αντικαταστήσει σιωπηλά την πρώτη — βλ.
  [Transactions & concurrency](#transactions--concurrency) και
  [Διαχείριση σφαλμάτων](#διαχείριση-σφαλμάτων) (`common.staleWrite`).

### Repository

Ένα repository του Spring Data JPA είναι ένα **interface** — το δηλώνετε, το
Spring παράγει την υλοποίηση κατά την εκκίνηση. Δεν χρειάζεται να γράψετε SQL για
τις συνήθεις περιπτώσεις.

```java
public interface AttendanceRepository extends JpaRepository<Attendance, UUID> {

    Optional<Attendance> findByParticipationId(UUID participationId);

    boolean existsByParticipationId(UUID participationId);

    Page<Attendance> findByActionId(UUID actionId, Pageable pageable);
}
```

Το `findByParticipationId` λειτουργεί με **μηδενικό κώδικα υλοποίησης** επειδή το
Spring Data JPA αναλύει το όνομα της μεθόδου (`findBy` + `ParticipationId`) και
παράγει το αντίστοιχο query (`WHERE participation_id = ?`) αυτόματα. Αυτό
ονομάζεται *derived query method* — η ίδια η σύμβαση ονομασίας είναι η «γλώσσα
query» για τις απλές περιπτώσεις. Το `JpaRepository<Attendance, UUID>` παρέχει
ήδη `findById`, `save`, `delete`, `findAll`, κ.λπ. δωρεάν — δεν χρειάστηκε τίποτα
παραπάνω να δηλωθεί για αυτά.

Για οτιδήποτε δεν μπορεί να εκφράσει ένα όνομα μεθόδου, αυτό το project γράφει
ένα ρητό query JPQL:

```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("select a from Attendance a where a.id = :id")
Optional<Attendance> findByIdForUpdate(@Param("id") UUID id);
```

Το `@Lock(LockModeType.PESSIMISTIC_WRITE)` κάνει αυτό ένα `SELECT ... FOR UPDATE`
σε επίπεδο SQL — κλειδώνει τη γραμμή μέχρι να γίνει commit το τρέχον transaction,
οπότε μια δεύτερη ταυτόχρονη κλήση σε αυτή την ίδια μέθοδο πρέπει να περιμένει.
Αυτό το project χρησιμοποιεί αυτό το κλείδωμα ακριβώς εκεί όπου δύο αιτήματα που
τρέχουν παράλληλα θα μπορούσαν διαφορετικά και τα δύο να περάσουν έναν έλεγχο που
δεν θα έπρεπε — βλ. [Transactions & concurrency](#transactions--concurrency).

### Service και Service Implementation

Το **Service** interface περιγράφει *τι* μπορεί να κάνει ένα domain· η **Service
Implementation** (`service/impl/...ServiceImpl`) είναι το *πώς*. Αυτό το project
τα διαχωρίζει για δύο λόγους: ένα controller (ή ένα άλλο service) μπορεί να
εξαρτάται από το interface χωρίς να γνωρίζει τη λεπτομέρεια υλοποίησης, και κάνει
εύκολη τη συγγραφή ενός καθαρού unit test — mock τα repositories, κατασκευάστε
απευθείας το πραγματικό `...ServiceImpl`, χωρίς να χρειάζεται Spring context (βλ.
[Testing](#testing)).

Εδώ ζουν πραγματικά οι επιχειρησιακοί κανόνες — έλεγχοι χωρητικότητας, έλεγχοι
ιδιοκτησίας, μεταβάσεις state machine, όρια transaction. Το
`attendance/service/impl/AttendanceServiceImpl.java` είναι καλό παράδειγμα να το
διαβάσετε ολόκληρο μόλις περάσετε από τη διαδρομή αιτήματος παρακάτω.

### Mapper

Ένας Mapper μετατρέπει ένα Entity σε DTO (και μερικές φορές αντίστροφα). Αυτό το
project κρατάει τη λογική αντιστοίχισης **έξω τόσο από το entity όσο και από το
controller** — είναι η δική της μικρή, ελέγξιμη κλάση.

Τα περισσότερα mappers εδώ είναι γραμμένα με το χέρι `@Component` classes (απλές
αντιγραφές πεδίων, ή αντιγραφές συν ένα υπολογισμένο/υπό όρους πεδίο):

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

Η σημαία `includeRecordedBy` είναι μια πραγματική, σκόπιμη λεπτομέρεια: η δική
του άποψη του checked-in εθελοντή για την παρουσία του δεν δείχνει ποτέ ποιος
(αν κάποιος) την κατέγραψε χειροκίνητα, αλλά η άποψη του διοργανωτή που την
κατέχει το δείχνει. Αυτό είναι ακριβώς το είδος λογικής «ίδιο entity, διαφορετικό
DTO ανάλογα με το ποιος ρωτάει» για το οποίο υπάρχει ένας mapper.

Μερικά απλούστερα mappers (π.χ. το `users/mapper/UserMapper.java`) χρησιμοποιούν
αντ' αυτού MapStruct — έναν annotation processor που παράγει το ίδιο είδος
κώδικα αντιστοίχισης κατά τον χρόνο μεταγλώττισης, για περιπτώσεις χωρίς υπό όρους/
υπολογισμένη λογική:

```java
@Mapper(componentModel = "spring")
public interface UserMapper {
    UserSummaryResponse toSummary(User user);
}
```

### Exception

Η στρατηγική σφαλμάτων αυτού του project είναι μία μικρή ιεραρχία κλάσεων, όχι
σκόρπια λογική `try/catch`/error-string. Βλ.
[Διαχείριση σφαλμάτων](#διαχείριση-σφαλμάτων) για την πλήρη εικόνα — η σύντομη
εκδοχή: κάθε domain ορίζει τις δικές του κλάσεις exception που επεκτείνουν την
`common.exception.DomainException`, η καθεμία με έναν σταθερό κωδικό `code` και
ένα HTTP `status`· ένα κεντρικό `@RestControllerAdvice` μεταφράζει οποιαδήποτε
από αυτές σε μια συνεπή μορφή σφάλματος JSON.

### Security

Το πακέτο `common/security/` είναι εκεί όπου υλοποιείται το authentication. Βλ.
[Authentication & ασφάλεια](#authentication--ασφάλεια) για την πλήρη διαδρομή —
το `SecurityConfig` συνδέει την αλυσίδα φίλτρων, το `JwtAuthenticationFilter`
διαβάζει και επαληθεύει το bearer token σε κάθε αίτημα, το `CurrentUserProvider`
είναι το ένα σημείο που χρησιμοποιεί κάθε controller για να μάθει ποιος καλεί.

### Configuration

Μερικές μικρές κλάσεις `@Configuration` κάτω από το `common/config/` ρυθμίζουν
εγκάρσια συμπεριφορά που δεν αφορά κανένα συγκεκριμένο domain — π.χ. το
`TimeZoneConfig` καρφώνει την προεπιλεγμένη ζώνη ώρας της JVM στο UTC κατά την
εκκίνηση (ώστε ο χειρισμός `Instant`/timestamp να μην εξαρτάται ποτέ κατά λάθος
από τη ζώνη ώρας), και το `OpenApiConfig` ρυθμίζει τα μεταδεδομένα Swagger/
OpenAPI. Οι ίδιες οι τιμές ρύθμισης (URL βάσης δεδομένων, JWT secret, origins
CORS) ζουν στα `application.yml`/`application-local.yml` — βλ.
[Μεταβλητές περιβάλλοντος](#μεταβλητές-περιβάλλοντος).

## Μια πλήρης διαδρομή αιτήματος: δήλωση συμμετοχής σε δράση

Ας ιχνηλατήσουμε **«ένας εθελοντής δηλώνει συμμετοχή σε μια δράση»** από το
browser μέχρι τη MySQL και πίσω — `POST /api/v1/actions/{actionId}/participate`.

```text
1. Frontend Vue
   Το ParticipationPanel.vue καλεί το participationStore.join(actionId), το
   οποίο καλεί το participation.service.js του frontend, το οποίο κάνει POST στο
   /api/v1/actions/{actionId}/participate με ένα bearer token στο header
   Authorization. (Βλ. frontend/README.md για αυτή την πλευρά της αλυσίδας.)

2. JwtAuthenticationFilter (τρέχει πριν το controller, σε κάθε αίτημα)
   Διαβάζει το header Authorization, επαληθεύει την υπογραφή του JWT μέσω του
   AccessTokenService/TokenSigner, και — αν είναι έγκυρο — θέτει το security
   context του Spring ώστε το υπόλοιπο αίτημα να ξέρει ποιος καλεί και τι ρόλο
   έχει.

3. ParticipationController.participate(actionId)
   @PreAuthorize("hasRole('VOLUNTEER')") — το Spring Security ελέγχει αυτό ΠΡΙΝ
   τρέξει το σώμα της μεθόδου. Ένας μη-εθελοντής δεν φτάνει ποτέ στο βήμα 4.

4. Μέσα στη μέθοδο του controller
   UUID userId = currentUserProvider.currentUserId();   // ποιος καλεί
   return participationService.join(userId, actionId);  // άμεση ανάθεση

5. ParticipationServiceImpl.join(userId, actionId)        — η πραγματική λογική
   - actionRepository.findByIdForUpdate(actionId)         — κλειδώνει τη γραμμή της δράσης
   - ελέγχει ότι η δράση δέχεται συμμετοχές (όχι DRAFT/CLOSED/CANCELLED/παρελθοντική)
   - ελέγχει ότι το moderation status είναι APPROVED
   - ελέγχει ότι η οργάνωση που την κατέχει είναι APPROVED
   - ελέγχει ότι ο καλών δεν έχει ήδη μια CONFIRMED συμμετοχή
   - μετράει τις CONFIRMED συμμετοχές και τις συγκρίνει με τη χωρητικότητα
   - δημιουργεί ένα νέο entity Participation, το αποθηκεύει μέσω του ParticipationRepository

6. ParticipationRepository.save(participation)
   Το Spring Data JPA / Hibernate το μεταφράζει σε πραγματικό SQL INSERT στον
   πίνακα participations.

7. MySQL
   Η γραμμή γράφεται. Αν όλη η μέθοδος @Transactional ολοκληρωθεί χωρίς
   exception, γίνεται commit όταν επιστρέψει η μέθοδος· αν πεταχτεί οτιδήποτε,
   όλο το transaction κάνει rollback (βλ. Transactions & concurrency).

8. Πίσω στο ParticipationServiceImpl
   Το participationMapper.toResponse(participation) μετατρέπει το αποθηκευμένο
   entity σε DTO ParticipationResponse — το ίδιο το entity δεν φεύγει ποτέ από
   αυτό το επίπεδο.

9. Πίσω στο controller
   Το Spring σειριοποιεί το ParticipationResponse σε JSON αυτόματα (Jackson) και
   το επιστρέφει με το @ResponseStatus(HttpStatus.CREATED) (201) που δηλώνει αυτό
   το endpoint.

10. Frontend Vue
    Το participation.service.js λαμβάνει το JSON, το περνάει από
    normalizeApiParticipation(), και το store ενημερώνει το state του — το UI
    αντικατοπτρίζει τη νέα συμμετοχή.
```

Πραγματικές κλάσεις που εμπλέκονται, αν θέλετε να διαβάσετε τον πραγματικό κώδικα
με τη σειρά: `ParticipationController` → `ParticipationService` (interface) →
`ParticipationServiceImpl` → `ActionRepository`/`ParticipationRepository` →
`ParticipationMapper` → `ParticipationResponse`.

## Μια δεύτερη διαδρομή: check-in μέσω QR

Μια πιο προχωρημένη ροή, αξίζει να την ιχνηλατήσετε μόλις νιώσετε άνετα με την
παραπάνω — **ένας εθελοντής σαρώνει τον κωδικό QR ενός διοργανωτή**,
`POST /api/v1/attendance/check-in/qr`.

```text
1. AttendanceController.checkInByQr(request)
   @PreAuthorize("hasRole('VOLUNTEER')"), μετά αναθέτει στο
   attendanceService.checkInByQr(currentUserId, request.token()).

2. AttendanceServiceImpl.checkInByQr(userId, token)
   α. QrTokenService.parse(token) — επαληθεύει την υπογραφή και τη λήξη του token
      (είναι ένα signed JWT, ίδιος μηχανισμός υπογραφής με το access token — βλ.
      Authentication & ασφάλεια). Ένα ληγμένο-αλλά-έγκυρα-υπογεγραμμένο token και
      ένα κακοσχηματισμένο/πλαστό λαμβάνουν ΔΙΑΦΟΡΕΤΙΚΟΥΣ κωδικούς σφάλματος
      (expiredToken έναντι invalidToken).
   β. Αναζητά την πραγματική Action για την οποία ισχυρίζεται ότι είναι το token,
      και τη γραμμή «τρέχοντος δείκτη token» QrCheckInToken για αυτή τη δράση —
      το jti του αποκωδικοποιημένου token πρέπει να ταιριάζει ακριβώς με το
      token_id αυτής της γραμμής, αλλιώς το token απορρίπτεται ως μη έγκυρο (αυτό
      είναι που κάνει την αναδημιουργία ενός κωδικού QR να ακυρώνει τον παλιό,
      ακόμα και πριν λήξει φυσικά).
   γ. Ελέγχει ότι το organizerId που ισχυρίζεται το token ταιριάζει πραγματικά με
      τον πραγματικό ιδιοκτήτη-διοργανωτή της δράσης.
   δ. Τρέχει τον κοινό έλεγχο AttendanceEligibility (η δράση δεν είναι DRAFT/
      CANCELLED, το moderation είναι APPROVED, η οργάνωση είναι APPROVED) και το
      παράθυρο check-in που ισχύει μόνο για QR (30 λεπτά πριν την ώρα έναρξης της
      δράσης έως 180 λεπτά μετά).
   ε. Επιλύει τη ΔΙΚΗ ΤΟΥ ΣΥΜΜΕΤΟΧΗ ΤΟΥ ΣΑΡΩΝΟΝΤΑ ΕΘΕΛΟΝΤΗ για αυτή τη δράση από
      την αυθεντικοποιημένη του ταυτότητα — ποτέ από οτιδήποτε μέσα στο payload
      του QR. Ο κωδικός QR προσδιορίζει πάντα μόνο μια δράση + έναν διοργανωτή,
      ποτέ ένα πρόσωπο.
   στ. Κλειδώνει αυτή τη γραμμή participation (SELECT ... FOR UPDATE) και ελέγχει
      ότι δεν υπάρχει ήδη γραμμή Attendance για αυτήν.
   ζ. Δημιουργεί και αποθηκεύει μια νέα γραμμή Attendance (checkInMethod = QR).

3. Πίσω μέσω του AttendanceMapper → AttendanceResponse → JSON → frontend,
   ακριβώς όπως η διαδρομή participation παραπάνω.
```

Τα ενδιαφέροντα σημεία εδώ σε σχέση με την απλούστερη διαδρομή: ένας
κρυπτογραφικός έλεγχος υπογραφής, ένας δεύτερος έλεγχος «είναι αυτό το token
ακόμα το τρέχον» έναντι της βάσης δεδομένων, και ένας έλεγχος authorization που
σκόπιμα αγνοεί οτιδήποτε ισχυρίζεται ο *client* και εμπιστεύεται μόνο την
*ταυτότητα του ίδιου του αυθεντικοποιημένου καλούντος*. Βλ.
[Check-in μέσω QR](#check-in-μέσω-qr) παρακάτω για το πλήρες μοντέλο.

## Βάση δεδομένων & Flyway

MySQL 8, InnoDB, `utf8mb4`/`utf8mb4_0900_ai_ci` παντού, primary keys `CHAR(36)`
UUID που παράγονται από την εφαρμογή, χρονοσφραγίδες UTC `DATETIME(6)`. Κάθε
πίνακας έχει ρητά foreign keys, μερικούς περιορισμούς `CHECK` για αναλλοίωτα που
πρέπει να επιβάλλει η ίδια η βάση δεδομένων (π.χ. το
`CHECK (status <> 'CHECKED_OUT' OR checked_out_at IS NOT NULL)` του `attendance`),
και indexes σε κάθε foreign key που ερωτάται απευθείας.

**Το Flyway είναι το μόνο πράγμα που επιτρέπεται να δημιουργεί ή να αλλάζει έναν
πίνακα.** Το Hibernate είναι ρυθμισμένο με `ddl-auto: validate` — κατά την
εκκίνηση ελέγχει ότι το schema ταιριάζει με αυτό που περιμένουν τα entities και
αποτυγχάνει άμεσα αν όχι, αλλά **ποτέ** δεν δημιουργεί ή αλλάζει έναν πίνακα το
ίδιο. Κάθε αλλαγή schema είναι ένα απλό, versioned αρχείο `.sql`.

Τρέχοντα migrations, με τη σειρά (`backend/src/main/resources/db/migration/`):

| Αρχείο | Δημιουργεί |
|---|---|
| `V1__foundation_and_auth_schema.sql` | `users`, `refresh_tokens` |
| `V2__organizations_schema.sql` | `organizations`, `organization_categories` |
| `V3__actions_schema.sql` | `actions`, `action_moderation`, `action_moderation_history`, το view `v_public_actions` |
| `V4__participations_schema.sql` | `participations` |
| `V5__attendance_and_qr_schema.sql` | `attendance`, `qr_check_in_tokens` |

**Πώς λειτουργεί**: σε κάθε εκκίνηση του backend, το Flyway ελέγχει τον δικό του
πίνακα `flyway_schema_history` για να δει ποια migrations έχουν ήδη τρέξει, μετά
εφαρμόζει όποια νέα βρει, με αυστηρή αριθμητική σειρά. Μόλις τρέξει ένα migration,
το checksum του κλειδώνεται.

**Ποτέ μην επεξεργάζεστε ένα ήδη εφαρμοσμένο αρχείο migration.** Το Flyway
εντοπίζει αναντιστοιχία checksum και αρνείται να ξεκινήσει αντί να εφαρμόσει
σιωπηλά ένα αλλαγμένο script — αυτό είναι χαρακτηριστικό ασφαλείας, όχι bug που
πρέπει να παρακαμφθεί. Αν χρειάζεται διόρθωση ένα λάθος, γράψτε ένα νέο migration
που το διορθώνει.

**Προσθήκη του `V6`**: δημιουργήστε το
`backend/src/main/resources/db/migration/V6__<description>.sql` (κεφαλαίο `V`, ο
επόμενος αριθμός, **δύο** κάτω παύλες, περιγραφή σε lowercase snake_case),
ακολουθώντας τις ακριβείς συμβάσεις του `V5` — `CHAR(36)` UUID PKs, `DATETIME(6)`
χρονοσφραγίδες, ρητά FKs, `InnoDB`/`utf8mb4_0900_ai_ci`. Κάντε restart το backend·
το Flyway το εφαρμόζει αυτόματα.

## Authentication & ασφάλεια

Το **Authentication** απαντά στο «ποιος είσαι;». Το **Authorization** απαντά στο
«επιτρέπεται να το κάνεις αυτό;». Το **Ownership** απαντά σε μια πιο στενή
ερώτηση που το authorization από μόνο του δεν μπορεί: «είναι πραγματικά δικός σου
αυτός ο συγκεκριμένος πόρος;». Αυτό το project αντιμετωπίζει και τους τρεις ως
πραγματικά ξεχωριστούς ελέγχους, και ο τρίτος είναι εύκολο να ξεχαστεί αν έχετε
χτίσει μόνο εφαρμογές με τους πρώτους δύο.

### Ροή Authentication

1. **Εγγραφή** (`POST /auth/register`) — κάνει hash τον κωδικό πρόσβασης με BCrypt
   (`PasswordEncoderConfig`, ισχύς 12), δημιουργεί έναν `User` με ρόλο
   `VOLUNTEER`, και συνδέει αυτόματα τον νέο χρήστη (εκδίδει και τα δύο tokens
   αμέσως).
2. **Σύνδεση** (`POST /auth/login`) — επαληθεύει το hash του κωδικού, εκδίδει ένα
   **access token** και ένα **refresh token**.
3. **Access token** — ένα signed JWT (`AccessTokenService`/`TokenSigner`/
   `Hs256TokenSigner`, HS256), που μεταφέρει `sub` (id χρήστη), `role`, `status`,
   ένα τυχαίο `jti`, και τα τυπικά `iat`/`exp`. Προεπιλεγμένη διάρκεια ζωής: 15
   λεπτά (`onehelp.jwt.access-token-ttl-minutes`). Στέλνεται ως
   `Authorization: Bearer <token>` σε κάθε επόμενο αίτημα· δεν αποθηκεύεται ποτέ
   πουθενά, καθαρά stateless.
4. **Refresh token** — ένα ξεχωριστό, αδιαφανές, μεγαλύτερης διάρκειας token
   (προεπιλογή 30 ημέρες, `onehelp.jwt.refresh-token-ttl-days`), παραδίδεται ως
   cookie HttpOnly που η JavaScript του frontend δεν διαβάζει ποτέ απευθείας.
   Μόνο το SHA-256 hash του αποθηκεύεται στον πίνακα `refresh_tokens` — ποτέ η
   ωμή τιμή.
5. **`JwtAuthenticationFilter`** — τρέχει μία φορά ανά αίτημα, πριν φτάσει σε
   οποιοδήποτε controller. Διαβάζει το header `Authorization`, επαληθεύει το
   token, και αν είναι έγκυρο, γεμίζει το security context του Spring με την
   ταυτότητα και τον ρόλο του καλούντος. Ένα μη έγκυρο/απόν token απλώς αφήνει το
   αίτημα μη-αυθεντικοποιημένο — η απόρριψη (401) συμβαίνει αργότερα, στο επίπεδο
   authorization.
6. **`CurrentUserProvider`** — το ένα σημείο που χρησιμοποιεί κάθε controller/
   service για να μάθει ποιος καλεί:
   ```java
   public UUID currentUserId() {
       var authentication = SecurityContextHolder.getContext().getAuthentication();
       if (authentication == null || !authentication.isAuthenticated()) {
           throw new IllegalStateException(...);
       }
       return UUID.fromString(authentication.getName());
   }
   ```
   Κανένα controller δεν δέχεται ποτέ `userId`/`organizerId` ως παράμετρο
   αιτήματος για το «ποιος το κάνει αυτό» — έρχεται πάντα από εδώ, προερχόμενο
   από το επαληθευμένο token. Ένας client δεν μπορεί να ισχυριστεί ότι είναι
   κάποιος άλλος.

### Authorization ρόλου

`@PreAuthorize("hasRole('ORGANIZER')")` — είτε σε επίπεδο κλάσης (κάθε μέθοδος
στο controller απαιτεί αυτόν τον ρόλο) είτε σε επίπεδο μεθόδου (ένα controller
που αναμειγνύει ρόλους). Αυτό τρέχει *πριν* το σώμα της μεθόδου, μέσω του
method-security AOP του Spring.

### Γιατί το authorization ρόλου από μόνο του δεν αρκεί

Το `@PreAuthorize("hasRole('ORGANIZER')")` αποδεικνύει ότι ο καλών είναι *ένας*
διοργανωτής — **δεν** αποδεικνύει ότι κατέχει τη συγκεκριμένη δράση που
προσπαθεί να αγγίξει. Κάθε διοργανωτής στο σύστημα περνάει αυτόν τον έλεγχο. Το
ownership είναι ένας δεύτερος, ξεχωριστός έλεγχος μέσα στο service, σε κάθε
αίτημα:

```java
private Action loadOwnedAction(UUID organizationId, UUID actionId) {
    Action action = actionRepository.findById(actionId).orElseThrow(AttendanceNotOwnerException::new);
    if (!action.getOrganizationId().equals(organizationId)) {
        throw new AttendanceNotOwnerException();
    }
    return action;
}
```

Το `organizationId` εδώ δεν λαμβάνεται ποτέ από το αίτημα — επιλύεται πρώτα από
την επαληθευμένη ταυτότητα του `CurrentUserProvider`
(`organizationRepository.findByOrganizerUserId(callerId)`), *μετά* συγκρίνεται με
τον πραγματικό ιδιοκτήτη της δράσης. Ένα id σε ένα path URL ή σε ένα request body
είναι πάντα μόνο ένα κλειδί αναζήτησης, ποτέ απόδειξη ιδιοκτησίας από μόνο του.

### Η σύμβαση 404-έναντι-403

Όταν ένας διοργανωτής προσπαθεί να αγγίξει μια δράση που υπάρχει αλλά ανήκει σε
κάποιον άλλο, αυτό το project επιστρέφει **404, όχι 403** — σκόπιμα. Η επιστροφή
403 θα επιβεβαίωνε «αυτό το id υπάρχει, απλώς δεν επιτρέπεται να το δεις»,
διαρρέοντας πληροφορία για δεδομένα άλλων οργανώσεων. Η επιστροφή 404 κάνει το
«δεν υπάρχει» και το «υπάρχει αλλά δεν είναι δικό σου» μη διακριτά από έξω. Αυτό
είναι συνεπές παντού όπου ελέγχεται ownership, σε κάθε domain.

## Ρόλοι

Ακριβώς τρεις:

```java
public enum UserRole {
    VOLUNTEER,
    ORGANIZER,
    ADMINISTRATOR
}
```

**Δεν υπάρχει `MODERATOR`** — ένα παλαιότερο έγγραφο σχεδιασμού ανέφερε έναν
τέτοιο ρόλο, αλλά δεν υλοποιήθηκε ποτέ και απορρίπτεται μόνιμα (βλ.
`docs/backend-architecture/architecture-decisions.md`, ADR-18). Μην σχεδιάζετε
νέο κώδικα γύρω από αυτόν.

**Volunteer → Organizer**: μόνο μέσω μιας πραγματικής ροής αίτησης/έγκρισης —
`POST /organizer-applications` (ο εθελοντής υποβάλλει), `POST
/admin/organizations/{id}/approve` (ο διαχειριστής εγκρίνει). Δεν υπάρχει
πουθενά endpoint απευθείας επεξεργασίας ρόλου· η έγκριση είναι ο μόνος δρόμος.

**Organizer → Volunteer (υποβιβασμός)**: είτε αυτοεξυπηρέτηση
(`POST /organizations/me/demote`) είτε μέσω διαχειριστή
(`POST /admin/organizations/{id}/demote`) — και τα δύο routes καλούν ακριβώς το
ίδιο κοινό `OrganizerDemotionService.demote()`. Αυτό είναι **καταστροφικό και
καταρρακτωτό (cascading)** — αξίζει να ειπωθεί ξεκάθαρα αντί να συγκαλυφθεί:

Μέσα σε ένα transaction, με αυτή τη σειρά: διαγραφή των γραμμών `attendance` της
οργάνωσης → διαγραφή των γραμμών `qr_check_in_tokens` της → διαγραφή των γραμμών
`participations` της → διαγραφή των γραμμών `actions` της → διαγραφή της ίδιας
της γραμμής `organizations` → επαναφορά του ρόλου του χρήστη σε `VOLUNTEER` →
ανάκληση κάθε ενός από τα refresh tokens του (εξαναγκάζοντας εκ νέου
authentication). Το ιστορικό συμμετοχής/παρουσίας ενός εθελοντή στις δράσεις μιας
*άλλης* οργάνωσης παραμένει εντελώς ανεπηρέαστο — αγγίζονται μόνο γραμμές που
ανήκουν στις δικές *αυτής* της οργάνωσης δράσεις. Αυτή η σειρά (attendance/QR
πριν participations) έχει σημασία για έναν λεπτό λόγο που τεκμηριώνεται στο
`docs/reports/2026-08-27-attendance-and-qr-backend-integration.md` § Bugs Found —
αξίζει να το διαβάσετε αν τροποποιείτε αυτό το cascade.

## Μοντέλο domain

Υπάρχουν επτά backend domains· δύο domains προς το frontend (Reports, Admin
Activity) παραμένουν mocked και **δεν έχουν καμία υλοποίηση backend** — κανένα
controller, κανένα entity, κανένα migration. Μην υποθέσετε το αντίθετο από ένα
παλαιότερο έγγραφο.

### Authentication

Σκοπός: δημιουργία λογαριασμού και διαχείριση session. Κύρια entities: `User`,
`RefreshToken`. Δεν υπάρχει ξεχωριστό lifecycle/status πέρα από το
`AccountStatus` (`ACTIVE`/`SUSPENDED`). Βασικός κανόνας: τα refresh tokens
αποθηκεύονται μόνο ως SHA-256 hash, περιστρέφονται σε κάθε χρήση, και ανακαλούνται
σε γεγονότα σχετικά με τον κωδικό πρόσβασης.

### Users

Σκοπός: ο ίδιος ο λογαριασμός, ο ρόλος του, και η διαχείριση χρηστών από τον
admin. Κύριο entity: `User`. Statuses: `AccountStatus` (`ACTIVE`, `SUSPENDED`).
Βασικός κανόνας: ένας διαχειριστής δεν μπορεί να αναστείλει τον δικό του
λογαριασμό (`SelfSuspensionNotAllowedException`).

### Organizations

Σκοπός: η οντότητα που εκπροσωπεί ένας διοργανωτής· η ροή αίτησης/έγκρισης που
τη δημιουργεί. Κύρια entities: `Organization`, `OrganizationStatus` (`PENDING`,
`APPROVED`, `REJECTED`, `SUSPENDED`), `OrganizationType`. Βασικός κανόνας:
ακριβώς ένας διοργανωτής ανά οργάνωση, επιβαλλόμενο από τη ροή προαγωγής/
υποβιβασμού, ποτέ με απευθείας επεξεργασία.

### Actions

Σκοπός: οι πραγματικές ευκαιρίες εθελοντισμού. Κύρια entities: `Action`
(`ActionLifecycleStatus`: `DRAFT`, `PUBLISHED`, `CLOSED`, `CANCELLED` —
διαχειρίζεται από τον διοργανωτή) και `ActionModeration`
(`ActionModerationStatus`: `PENDING_REVIEW`, `APPROVED`, `REJECTED`, `HIDDEN` —
διαχειρίζεται από τον admin, *ξεχωριστή* state machine από το lifecycle). Η
δημόσια ορατότητα απαιτεί `lifecycleStatus` σε (`PUBLISHED`, `CLOSED`) **και**
`moderationStatus = APPROVED` **και** η οργάνωση που την κατέχει `APPROVED` —
επιβάλλεται από το view βάσης δεδομένων `v_public_actions`, όχι από κώδικα
εφαρμογής, ώστε να μην μπορεί ποτέ να αποκλίνει.

### Participation

Σκοπός: ποιος δήλωσε συμμετοχή σε μια δράση. Κύριο entity: `Participation`
(`ParticipationStatus`: `CONFIRMED`, `CANCELLED`). Βασικός κανόνας: η
χωρητικότητα επιβάλλεται με κλείδωμα της γραμμής της δράσης για όλη τη σειρά
ελέγχου-μετά-εισαγωγής (βλ. [Transactions & concurrency](#transactions--concurrency))·
η ακύρωση δεν διαγράφει ποτέ μια γραμμή, αλλάζει το status· η επανα-συμμετοχή
μετά από ακύρωση εισάγει πάντα μια εντελώς νέα γραμμή αντί να αναβιώσει την παλιά,
ώστε το ιστορικό να μη χάνεται ποτέ.

### Attendance

Σκοπός: ποιος πραγματικά εμφανίστηκε. Κύριο entity: `Attendance`
(`AttendanceStatus`: `CHECKED_IN`, `CHECKED_OUT`). Βλ.
[Participation έναντι Attendance](#participation-έναντι-attendance) παρακάτω —
είναι αρκετά σημαντικό ώστε να έχει τη δική του ενότητα.

### Check-in μέσω QR

Σκοπός: ο ασφαλής μηχανισμός με τον οποίο συμβαίνει πραγματικά ένα check-in.
Κύριο entity: `QrCheckInToken` (όχι τα ίδια τα δεδομένα παρουσίας — απλώς ο
δείκτης «τρέχον έγκυρο token» για μία δράση). Βλ.
[Check-in μέσω QR](#check-in-μέσω-qr) παρακάτω.

### Reports & Admin Activity — δεν έχουν υλοποιηθεί ακόμα

Δεν υπάρχει κώδικας backend για κανένα από τα δύο. Το frontend ακόμα διαβάζει/
γράφει τα δικά του mock δεδομένα βασισμένα σε `localStorage` και για τα δύο. Μην
γράφετε τεκμηρίωση, κώδικα, ή σχόλια που υπονοούν το αντίθετο.

## Participation έναντι Attendance

Αυτή η διάκριση αξίζει να ειπωθεί ρητά, γιατί είναι εύκολο να συγχέονται τα δύο:

```text
Participation = ο εθελοντής δήλωσε/έκανε συμμετοχή στη δράση.
Attendance    = ο εθελοντής πραγματικά ήρθε και έκανε check-in.
```

Είναι σκόπιμα **ξεχωριστές έννοιες βάσης δεδομένων**, όχι ένα πεδίο status με
περισσότερες τιμές:

```text
User
  │  δηλώνει συμμετοχή
  ▼
Participation ──────ανήκει σε────▶ Action

Participation
  │  (μόλις γίνει CONFIRMED, και ο εθελοντής πραγματικά κάνει check-in)
  ▼
Attendance
```

Μια `Participation` μπορεί να υπάρχει με **καμία** `Attendance` (δήλωσε
συμμετοχή, δεν εμφανίστηκε ποτέ). Μια `Attendance` **δεν μπορεί ποτέ** να
υπάρξει χωρίς μια `CONFIRMED` `Participation` — ένας εθελοντής που ακύρωσε τη
δήλωσή του δεν μπορεί να κάνει check-in, και δεν υπάρχει τρόπος να δημιουργηθεί
μια γραμμή `Attendance` που δεν αναφέρεται σε μια πραγματική, επιβεβαιωμένη
`Participation`. Αυτό επιβάλλεται τόσο στη λογική εφαρμογής (το
`AttendanceServiceImpl` απαιτεί μια `CONFIRMED` participation πριν δημιουργήσει
οποιαδήποτε γραμμή attendance) όσο και σε επίπεδο βάσης δεδομένων (το
`attendance.participation_id` είναι foreign key προς το `participations.id`,
`UNIQUE`, οπότε μπορεί να υπάρξει το πολύ μία γραμμή attendance ανά participation).

Γιατί να τα κρατήσουμε ξεχωριστά αντί να προσθέσουμε μια τιμή `CHECKED_IN` στο
`ParticipationStatus`; Επειδή απαντούν σε πραγματικά διαφορετικές ερωτήσεις και
μπορούν να αλλάζουν ανεξάρτητα — μια δράση μπορεί να ακυρωθεί αφού ένας εθελοντής
έχει ήδη κάνει check-in (η ιστορική γραμμή `Attendance` επιβιώνει ανέγγιχτη,
σκόπιμα — η attendance είναι ιστορικά δεδομένα, δεν αλλάζει ποτέ αναδρομικά από
μια μεταγενέστερη αλλαγή σε επίπεδο δράσης), και ένας διοργανωτής μπορεί να κάνει
check-out έναν εθελοντή (`CHECKED_OUT`) χωρίς αυτό να έχει καμία σχέση με το αν η
αρχική του δήλωση συμμετοχής είναι ακόμα «επιβεβαιωμένη». Η συγχώνευση και των
δύο εννοιών σε ένα enum status θα έκανε τη μία ή την άλλη μετάβαση αδέξια ή
ασαφή.

## Check-in μέσω QR

**Εννοιολογικά, πρώτα:**

1. Ένας διοργανωτής δημιουργεί έναν κωδικό QR για τη δράση του — αυτό είναι ένα
   αίτημα προς το backend, όχι κάτι που υπολογίζεται client-side.
2. Ένας εθελοντής τον σαρώνει με την κάμερα του κινητού του.
3. Τα σαρωμένα δεδομένα είναι ένα signed token — κρυπτογραφικά προστατευμένο
   έναντι παραποίησης, αλλά η *ταυτότητα* του εθελοντή δεν βρίσκεται ποτέ μέσα
   του. Το QR προσδιορίζει πάντα μόνο *ποια δράση* και *ποιος διοργανωτής* το
   εξέδωσε.
4. Το backend επικυρώνει το token, και ξεχωριστά επιλύει το «ποιος σαρώνει» από
   το ίδιο το αυθεντικοποιημένο session του εθελοντή (το bearer token του) —
   ποτέ από οτιδήποτε ισχυρίζεται το payload του QR.
5. Η συμμετοχή του εθελοντή για αυτή τη δράση πρέπει να είναι `CONFIRMED` — μια
   ακυρωμένη ή ανύπαρκτη δήλωση δεν μπορεί να κάνει check-in.
6. Το διπλό check-in είναι αδύνατο — το πολύ μία γραμμή `Attendance` ανά
   participation, επιβαλλόμενο σε δύο ανεξάρτητα επίπεδα (βλ.
   [Transactions & concurrency](#transactions--concurrency)).
7. Το token λήγει μετά από ένα σύντομο, σταθερό παράθυρο. Η αναδημιουργία του (ο
   διοργανωτής ζητάει νέο κωδικό) ακυρώνει αμέσως τον προηγούμενο, ακόμα κι αν
   δεν είχε λήξει ακόμα.
8. Ένας διοργανωτής μπορεί επίσης να κάνει check-in έναν εθελοντή **χειροκίνητα**
   (χωρίς καθόλου QR — χρήσιμο αν μια σάρωση αποτύχει, ή ένας εθελοντής δεν έχει
   λειτουργική κάμερα), και μπορεί να κάνει check-out έναν εθελοντή μόλις έχει
   κάνει check-in.

**Λεπτομέρειες υλοποίησης** (δεν εμφανίζονται πραγματικές τιμές token — βλ.
`docs/backend-discovery/api-attendance-and-qr.md` για το πλήρες, τρέχον
συμβόλαιο):

- Το token είναι ένα signed HS256 JWT — ακριβώς ο ίδιος μηχανισμός υπογραφής
  (`TokenSigner`) που χρησιμοποιεί το access token, απλώς με διαφορετικά claims
  (`actionId`, `organizerId`, `jti`) και πολύ μικρότερη διάρκεια ζωής (10 λεπτά).
- Το `QrCheckInToken` είναι ένας μικρός πίνακας «τρέχοντος δείκτη token» — μία
  γραμμή ανά δράση, πάντα πλήρως αντικαθιστάμενη κατά την αναδημιουργία,
  αποθηκεύοντας μόνο το `jti` του τρέχοντος token (όχι το ίδιο το signed JWT — το
  ωμό token δεν αποθηκεύεται ποτέ πουθενά). Το `jti` ενός σαρωμένου token πρέπει
  να ταιριάζει ακριβώς με την τιμή αυτής της γραμμής, αλλιώς απορρίπτεται — αυτό
  είναι που κάνει την αναδημιουργία να ακυρώνει το προηγούμενο token ακόμα και
  πριν τη δική του λήξη.
- Endpoints: `POST /organizer/actions/{id}/qr-token` (δημιουργία/αναδημιουργία),
  `GET /organizer/actions/{id}/qr-token` (έλεγχος για ενεργό session — πάντα
  επιστρέφει 404 σκόπιμα, αφού το ωμό token δεν αποθηκεύεται ποτέ για να
  επιστραφεί), `POST /attendance/check-in/qr` (σάρωση εθελοντή),
  `POST /attendance/validate-token` (επίλυση ενός token στη δράση του χωρίς
  check-in — χρησιμοποιείται για μια οθόνη «επιβεβαίωση πριν το check-in»),
  `POST /attendance/check-in/manual` (διοργανωτής, σε έναν από τους δικούς του
  επιβεβαιωμένους συμμετέχοντες), `POST /attendance/{id}/check-out`.
- Το χειροκίνητο check-in ποτέ δεν επιβάλλει το χρονικό παράθυρο check-in του QR
  — αυτό το παράθυρο υπάρχει ειδικά για να περιορίσει την ανεπιτήρητη
  αυτοεξυπηρετούμενη σάρωση· ένας διοργανωτής φυσικά παρών που κάνει την κλήση
  εμπιστεύεται με περισσότερη διακριτική ευχέρεια.

## Transactions & concurrency

Το `@Transactional` (η δηλωτική διαχείριση transactions του Spring) τυλίγει μια
μέθοδο (ή κάθε μέθοδο σε μια κλάση, σε επίπεδο κλάσης) ώστε κάθε λειτουργία βάσης
δεδομένων μέσα της είτε γίνεται **όλη** commit μαζί, είτε γίνεται **όλη** rollback
μαζί αν πεταχτεί κάποιο exception. Αυτό το project βάζει το `@Transactional` στις
κλάσεις `...ServiceImpl` — ποτέ απευθείας σε controllers ή repositories
(repositories που χρειάζονται δικό τους ανεξάρτητο transaction, όπως μια bulk
κλήση `deleteBy...`, το δηλώνουν ρητά στη μέθοδο του repository).

Δύο είδη προστασίας χρησιμοποιούνται μαζί, σκόπιμα, σε κάθε σημείο όπου έχει
σημασία μια συνθήκη ανταγωνισμού (race condition):

- **Επικύρωση σε επίπεδο εφαρμογής** — ένας επιχειρησιακός κανόνας που ελέγχεται
  σε κώδικα Java (π.χ. «υπάρχει ακόμα χωρητικότητα;»). Από μόνη της, αυτή είναι
  ευάλωτη σε race: δύο αιτήματα θα μπορούσαν και τα δύο να διαβάσουν «υπάρχει
  χωρητικότητα» πριν κανένα από τα δύο έχει γράψει οτιδήποτε.
- **Περιορισμοί σε επίπεδο βάσης δεδομένων** — ένα `UNIQUE` index, ένας
  περιορισμός `CHECK`. Αυτά επιβάλλονται από την ίδια τη MySQL, και δεν μπορούν
  ποτέ να παρακαμφθούν από κανέναν κώδικα εφαρμογής, με ή χωρίς bugs — η τελική
  εγγύηση.

Το πραγματικό μοτίβο αυτού του project είναι: χρήση ενός **pessimistic row lock**
(`SELECT ... FOR UPDATE`, μέσω `@Lock(LockModeType.PESSIMISTIC_WRITE)`) για να
γίνει ο ίδιος ο έλεγχος σε επίπεδο εφαρμογής απαλλαγμένος από race, *και*
διατήρηση του περιορισμού βάσης δεδομένων ως ανεξάρτητο δίχτυ ασφαλείας σε
περίπτωση που το κλείδωμα ποτέ παρακαμφθεί ή η λογική έχει bug. Κανένα από τα δύο
από μόνο του δεν θεωρείται επαρκές.

**Πραγματικό παράδειγμα 1 — χωρητικότητα participation** (`ParticipationServiceImpl.join`):
κλειδώνει τη γραμμή `actions` για όλη τη σειρά «μέτρησε επιβεβαιωμένες
συμμετοχές, σύγκρινε με χωρητικότητα, εισήγαγε αν υπάρχει χώρος» — δύο εθελοντές
που ανταγωνίζονται για την τελευταία θέση δεν μπορούν ποτέ και οι δύο να
πετύχουν. Το δικό της generated-column unique index της βάσης δεδομένων στο
`(user_id, action_id)` για επιβεβαιωμένες γραμμές είναι το ανεξάρτητο δίχτυ
ασφαλείας, που πιάνεται μέσω `DataIntegrityViolationException` αν χτυπηθεί ποτέ.

**Πραγματικό παράδειγμα 2 — διπλό check-in** (`AttendanceServiceImpl`): κλειδώνει
τη στοχευμένη γραμμή `participations` για όλη τη σειρά «υπάρχει ήδη γραμμή
attendance, αν όχι εισήγαγε μία» — ένα διπλό-πάτημα, ή μια σάρωση QR που
ανταγωνίζεται ένα χειροκίνητο check-in για την ίδια participation, δεν μπορούν
ποτέ και τα δύο να δημιουργήσουν γραμμή `Attendance`. Το `UNIQUE
(participation_id)` στον πίνακα `attendance` είναι το δίχτυ ασφαλείας.

**Πραγματικό παράδειγμα 3 — cascade υποβιβασμού διοργανωτή** (`OrganizerDemotionServiceImpl.demote`):
κλειδώνει πρώτα τη γραμμή `organizations`, μετά διαγράφει σε πέντε πίνακες και
επαναφέρει τον ρόλο του χρήστη, όλα μέσα σε ένα transaction — αν κάτι αποτύχει
στη μέση, τίποτα δεν μένει μισο-διαγραμμένο.

## Διαχείριση σφαλμάτων

Κάθε σφάλμα ειδικό για domain επεκτείνει μία αφηρημένη βάση:

```java
public abstract class DomainException extends RuntimeException {
    private final String code;       // σταθερός, με dot-namespace, π.χ. "attendance.alreadyCheckedIn"
    private final HttpStatus status; // το HTTP status στο οποίο αντιστοιχίζεται
}
```

Ένα συγκεκριμένο παράδειγμα — μία κλάση ανά διακριτό σφάλμα:

```java
public class AttendanceAlreadyCheckedInException extends DomainException {
    public AttendanceAlreadyCheckedInException() {
        super("attendance.alreadyCheckedIn", HttpStatus.CONFLICT, "This participant has already checked in.");
    }
}
```

Ένα κεντρικό `@RestControllerAdvice`, το `GlobalExceptionHandler`, πιάνει κάθε
exception που μπορεί να πετάξει ένα controller και το μετατρέπει στην ίδια μορφή
JSON:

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

Το `code` είναι αυτό στο οποίο πραγματικά κάνει branch το frontend (βλ.
`frontend/README.md` § Κανονικοποίηση API) — το `message` είναι ένα ασφαλές,
γενικό fallback, ποτέ διαρρεόμενη εσωτερική λεπτομέρεια. Ένα stack trace, όνομα
κλάσης exception, ή απόσπασμα SQL δεν φτάνει ποτέ στον client για *κανένα*
exception, συμπεριλαμβανομένων αυτών που αυτό το project δεν είχε προβλέψει — ο
catch-all handler αντιστοιχίζει κάθε μη αναγνωρισμένο `Exception` σε ένα γενικό
500 `common.unexpectedError`.

Άλλα μονοπάτια που χειρίζεται το `GlobalExceptionHandler`: αποτυχίες Bean
Validation (`MethodArgumentNotValidException`/`ConstraintViolationException`) →
422 `validation.failed` με ένα map `fieldErrors`· ένα κακοσχηματισμένο request
body → 422 `validation.failed`· μια αναντιστοιχία `@Version`
(`OptimisticLockingFailureException`) → 409 `common.staleWrite`· μια απόρριψη
`@PreAuthorize` (`AuthorizationDeniedException`) → 403 `common.forbidden`.

## Testing

Δύο επίπεδα, και τα δύο πραγματικά — αυτό το project δεν έχει χρησιμοποιήσει ποτέ
tests με mocked βάση δεδομένων ή H2/Testcontainers για integration coverage:

- **Unit tests** (`...ServiceImplTest`) — `@ExtendWith(MockitoExtension.class)`,
  κάθε repository/συνεργάτης `@Mock`, το πραγματικό `...ServiceImpl`
  κατασκευάζεται απευθείας (χωρίς Spring context, γρήγορο). Assertions μέσω
  AssertJ (`assertThat`/`assertThatThrownBy`).
- **Integration tests** (`...IntegrationTest`) — `@SpringBootTest(webEnvironment =
  RANDOM_PORT)`, `@ActiveProfiles("test")`, έναντι **πραγματικής MySQL**
  (`onehelp_test`, ρυθμισμένη στο `application-test.yml` — αν δεν είναι
  προσβάσιμη καμία MySQL, αυτά τα tests αποτυγχάνουν ακόμα και να ξεκινήσουν το
  Spring context τους· δεν παραλείπονται ή προσποιούνται ποτέ σιωπηλά).
  Χρησιμοποιεί `TestRestTemplate` για γνήσιες διαδρομές HTTP — εγγραφή
  πραγματικών χρηστών, λήψη πραγματικών tokens, κλήση πραγματικών endpoints.
  Ισχυρισμοί concurrency (όπως αυτοί στην προηγούμενη ενότητα) αποδεικνύονται με
  ένα πραγματικό test δύο threads με `ExecutorService`/`CountDownLatch`, όχι απλά
  με ισχυρισμό σε πεζό λόγο.

```bash
./mvnw test           # μόνο unit tests
./mvnw clean verify   # τα πάντα, συμπεριλαμβανομένων integration tests έναντι πραγματικής MySQL
```

Το `./mvnw clean verify` είναι αυτό που πραγματικά έχει σημασία — είναι αυτό που
τρέχει πριν θεωρηθεί ολοκληρωμένη κάθε φάση, και αυτό που θα έτρεχε ένα CI. Από τη
φάση Attendance & QR: 279 tests, 0 αποτυχίες, έναντι πραγματικού schema
`onehelp_test`.

Χωρίς Vitest — το backend είναι μόνο Java· οι συμβάσεις testing του frontend (αν
υπάρχουν) τεκμηριώνονται στο `frontend/README.md`.

## Πώς να προσθέσετε ένα νέο backend feature

Αυτή είναι η καθιερωμένη ροή εργασίας αυτού του project (βλ. οποιοδήποτε
`docs/reports/*.md` για ένα πλήρες παράδειγμα), όχι κανόνας του Spring
χαραγμένος στην πέτρα:

1. Αποφασίστε το μοντέλο domain — ποιο entity/entities, ποια enums, πώς μοιάζει
   το lifecycle.
2. Γράψτε ένα νέο migration Flyway (`V<επόμενο>__<description>.sql`) — βλ.
   [Βάση δεδομένων & Flyway](#βάση-δεδομένων--flyway).
3. Δημιουργήστε την κλάση/κλάσεις `@Entity`.
4. Δημιουργήστε όποια enums χρειάζεται το entity (`@Enumerated(EnumType.STRING)`).
5. Δημιουργήστε το interface/τα interfaces `Repository`.
6. Δημιουργήστε τα request/response DTOs (`record`s).
7. Δημιουργήστε το `Mapper`.
8. Δημιουργήστε τις κλάσεις exception του domain, επεκτείνοντας το
   `DomainException`.
9. Δημιουργήστε το interface `Service`.
10. Δημιουργήστε το `ServiceImpl` — εδώ πάνε οι πραγματικοί επιχειρησιακοί κανόνες
    και τα όρια `@Transactional`.
11. Δημιουργήστε το `Controller` — λεπτό, αναθέτει αμέσως.
12. Προσθέστε authorization — `@PreAuthorize` για ελέγχους ρόλου, έναν έλεγχο
    ownership μέσα στο service για οτιδήποτε αφορά συγκεκριμένο πόρο (βλ.
    [Authentication & ασφάλεια](#authentication--ασφάλεια)).
13. Προσθέστε unit tests (mocked) και integration tests (πραγματική MySQL).
14. Συνδέστε το πραγματικό service/store του frontend με τα νέα endpoints (βλ.
    `frontend/README.md`).
15. Μόνο αφού η πραγματική ροή λειτουργεί από άκρη σε άκρη, διαγράψτε το
    αντίστοιχο mock του frontend — ποτέ μην αφήνετε νεκρό κώδικα mock «για κάθε
    ενδεχόμενο».

## Μεταβλητές περιβάλλοντος

Κάθε μεταβλητή που πραγματικά διαβάζει το backend (`application.yml`/
`application-local.yml`/`application-test.yml`) — **ποτέ μην κάνετε commit
πραγματικές τιμές**, μόνο placeholders όπως παρακάτω (το `backend/.env.example`
έχει την ίδια λίστα με ενσωματωμένα σχόλια):

| Μεταβλητή | Σκοπός | Τοπική προεπιλογή |
|---|---|---|
| `DB_HOST` | Hostname της MySQL | `localhost` |
| `DB_PORT` | Θύρα της MySQL | `3306` |
| `DB_NAME` | Όνομα βάσης δεδομένων | `onehelp` |
| `DB_USERNAME` | Ο χρήστης MySQL με τον οποίο συνδέεται η εφαρμογή (ποτέ `root`) | `onehelp` |
| `DB_PASSWORD` | Ο κωδικός πρόσβασης αυτού του χρήστη | *(απαιτείται, χωρίς προεπιλογή)* |
| `JWT_SECRET` | Υπογράφει/επαληθεύει JWTs — πρέπει να είναι ≥32 χαρακτήρες, αλλιώς η εφαρμογή αρνείται να ξεκινήσει | *(απαιτείται, χωρίς προεπιλογή)* |
| `CORS_ALLOWED_ORIGINS` | Origins frontend, χωρισμένα με κόμμα, που επιτρέπεται να καλούν το API από browser | `http://localhost:5173` |

Βλ. `backend/README_LOCAL.md` για το ακριβώς πώς να δημιουργήσετε ένα πραγματικό
τοπικό `JWT_SECRET` και να ρυθμίσετε τον χρήστη βάσης δεδομένων με τον οποίο
συνδέονται αυτά.
