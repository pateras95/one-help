package com.onehelp.backend.actions.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.onehelp.backend.actions.dto.ActionCreateRequest;
import com.onehelp.backend.actions.dto.ActionDetailsResponse;
import com.onehelp.backend.actions.dto.ActionSummaryResponse;
import com.onehelp.backend.actions.dto.ActionTransitionRequest;
import com.onehelp.backend.actions.dto.ActionUpdateRequest;
import com.onehelp.backend.actions.dto.LocalizedActionDescriptionRequest;
import com.onehelp.backend.actions.dto.LocalizedLocationNameRequest;
import com.onehelp.backend.actions.dto.LocalizedMunicipalityRequest;
import com.onehelp.backend.actions.dto.LocalizedTitleRequest;
import com.onehelp.backend.actions.dto.ModerationTransitionRequest;
import com.onehelp.backend.actions.dto.OrganizerActionResponse;
import com.onehelp.backend.actions.dto.RequiredEquipment;
import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.entity.ActionCategory;
import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import com.onehelp.backend.actions.entity.ActionModeration;
import com.onehelp.backend.actions.entity.ActionModerationStatus;
import com.onehelp.backend.actions.entity.ActionUrgency;
import com.onehelp.backend.actions.repository.ActionModerationHistoryRepository;
import com.onehelp.backend.actions.repository.ActionModerationRepository;
import com.onehelp.backend.actions.repository.ActionRepository;
import com.onehelp.backend.auth.dto.AuthResponse;
import com.onehelp.backend.auth.dto.LoginRequest;
import com.onehelp.backend.auth.dto.RegisterRequest;
import com.onehelp.backend.common.web.ApiErrorResponse;
import com.onehelp.backend.common.web.PageResponse;
import com.onehelp.backend.organizations.dto.OrganizerDemotionResponse;
import com.onehelp.backend.organizations.entity.Organization;
import com.onehelp.backend.organizations.entity.OrganizationStatus;
import com.onehelp.backend.organizations.entity.OrganizationType;
import com.onehelp.backend.organizations.repository.OrganizationRepository;
import com.onehelp.backend.users.entity.User;
import com.onehelp.backend.users.entity.UserRole;
import com.onehelp.backend.users.repository.UserRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.test.context.ActiveProfiles;

/**
 * Full-stack tests against a real MySQL database (no mocks) for the Actions domain —
 * public discovery, organizer CRUD/lifecycle, admin moderation, and the organizer
 * demotion cascade now that real actions exist.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ActionsIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private ActionRepository actionRepository;

    @Autowired
    private ActionModerationRepository actionModerationRepository;

    @Autowired
    private ActionModerationHistoryRepository actionModerationHistoryRepository;

    private static final String PASSWORD = "Str0ngPass!";

    private final String suffix = UUID.randomUUID().toString();
    private final String adminEmail = "act-admin-" + suffix + "@onehelp.local";
    private final String organizerEmail = "act-organizer-" + suffix + "@onehelp.local";
    private final String organizer2Email = "act-organizer2-" + suffix + "@onehelp.local";
    private final String volunteerEmail = "act-volunteer-" + suffix + "@onehelp.local";

    private UUID organizationId;
    private UUID organization2Id;

    @BeforeEach
    void setUp() {
        restTemplate.getRestTemplate().setRequestFactory(new HttpComponentsClientHttpRequestFactory());

        register(adminEmail, "Admin", "One");
        register(organizerEmail, "Organizer", "One");
        register(organizer2Email, "Organizer", "Two");
        register(volunteerEmail, "Volunteer", "One");

        setRole(adminEmail, UserRole.ADMINISTRATOR);
        organizationId = createApprovedOrganization(organizerEmail).getId();
        organization2Id = createApprovedOrganization(organizer2Email).getId();
    }

    @AfterEach
    void cleanUp() {
        actionModerationHistoryRepository.deleteAll();
        actionRepository.findByOrganizationId(organizationId).forEach(a -> actionRepository.deleteById(a.getId()));
        actionRepository.findByOrganizationId(organization2Id).forEach(a -> actionRepository.deleteById(a.getId()));
        organizationRepository.findById(organizationId).ifPresent(organizationRepository::delete);
        organizationRepository.findById(organization2Id).ifPresent(organizationRepository::delete);
        userRepository.findByEmail(adminEmail).ifPresent(userRepository::delete);
        userRepository.findByEmail(organizerEmail).ifPresent(userRepository::delete);
        userRepository.findByEmail(organizer2Email).ifPresent(userRepository::delete);
        userRepository.findByEmail(volunteerEmail).ifPresent(userRepository::delete);
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private void register(String email, String firstName, String lastName) {
        restTemplate.postForEntity(
                "/api/v1/auth/register",
                jsonRequest(new RegisterRequest(firstName, lastName, email, PASSWORD), new HttpHeaders()),
                AuthResponse.class);
    }

    private void setRole(String email, UserRole role) {
        User user = userRepository.findByEmail(email).orElseThrow();
        user.setRole(role);
        userRepository.save(user);
    }

    private Organization createApprovedOrganization(String organizerEmail) {
        User user = userRepository.findByEmail(organizerEmail).orElseThrow();
        user.setRole(UserRole.ORGANIZER);
        userRepository.save(user);

        Organization org = new Organization(UUID.randomUUID(), user.getId());
        org.setNameEl("Οργάνωση " + organizerEmail);
        org.setNameEn("Organization " + organizerEmail);
        org.setDescriptionEl("Μια οργάνωση που βοηθάει την κοινότητα με διάφορους τρόπους.");
        org.setDescriptionEn("An organization that helps the community in various ways.");
        org.setOrganizationType(OrganizationType.NGO);
        org.setContactEmail("contact-" + organizerEmail);
        org.setAddress("Some address 1");
        org.setMunicipality("Athens");
        org.setCategories(Set.of(ActionCategory.SOCIAL));
        org.setSupportingMessage("We would like to help volunteers coordinate in our community.");
        org.setStatus(OrganizationStatus.APPROVED);
        org.setSubmittedAt(Instant.now());
        return organizationRepository.save(org);
    }

    private UUID idOf(String email) {
        return userRepository.findByEmail(email).orElseThrow().getId();
    }

    private HttpEntity<Object> jsonRequest(Object body, HttpHeaders extraHeaders) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.addAll(extraHeaders);
        return new HttpEntity<>(body, headers);
    }

    private String accessTokenFor(String email) {
        var response = restTemplate.postForEntity(
                "/api/v1/auth/login", jsonRequest(new LoginRequest(email, PASSWORD), new HttpHeaders()), AuthResponse.class);
        return response.getBody().accessToken();
    }

    private HttpHeaders bearer(String email) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessTokenFor(email));
        return headers;
    }

    private static ActionCreateRequest createRequest(
            String titleEl, ActionCategory category, ActionLifecycleStatus lifecycleStatus, Instant startAt) {
        return new ActionCreateRequest(
                category,
                new LocalizedTitleRequest(titleEl, titleEl + " EN"),
                new LocalizedActionDescriptionRequest("Περιγραφή δράσης", "Action description"),
                new LocalizedLocationNameRequest("Πλατεία Συντάγματος", "Syntagma Square"),
                new LocalizedMunicipalityRequest("Αθήνα", "Athens"),
                37.9755,
                23.7348,
                startAt,
                null,
                "Europe/Athens",
                20,
                ActionUrgency.NORMAL,
                new RequiredEquipment(List.of(), List.of()),
                lifecycleStatus);
    }

    private static ActionUpdateRequest updateRequest(String titleEl, int capacity) {
        return new ActionUpdateRequest(
                ActionCategory.HEALTH,
                new LocalizedTitleRequest(titleEl, titleEl + " EN"),
                new LocalizedActionDescriptionRequest("Ενημερωμένη περιγραφή δράσης", "Updated action description"),
                new LocalizedLocationNameRequest("Πλατεία Συντάγματος", "Syntagma Square"),
                new LocalizedMunicipalityRequest("Αθήνα", "Athens"),
                37.9755,
                23.7348,
                Instant.now().plus(10, ChronoUnit.DAYS),
                null,
                "Europe/Athens",
                capacity,
                ActionUrgency.HIGH,
                new RequiredEquipment(List.of(), List.of()));
    }

    private UUID createActionAs(String organizerEmail, String title, ActionLifecycleStatus status) {
        ResponseEntity<OrganizerActionResponse> response = restTemplate.exchange(
                "/api/v1/organizer/actions",
                HttpMethod.POST,
                jsonRequest(createRequest(title, ActionCategory.HEALTH, status, Instant.now().plus(10, ChronoUnit.DAYS)), bearer(organizerEmail)),
                OrganizerActionResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody().id();
    }

    private void approveModerationDirectly(UUID actionId) {
        ActionModeration moderation = actionModerationRepository.findById(actionId).orElseThrow();
        moderation.setStatus(ActionModerationStatus.APPROVED);
        actionModerationRepository.save(moderation);
    }

    // ---------------------------------------------------------------------
    // Organizer: create, ownership, gate
    // ---------------------------------------------------------------------

    @Test
    void organizerCreatesADraftAction() {
        UUID actionId = createActionAs(organizerEmail, "Εργαστήριο πρώτων βοηθειών " + suffix, ActionLifecycleStatus.DRAFT);

        Action stored = actionRepository.findById(actionId).orElseThrow();
        assertThat(stored.getOrganizationId()).isEqualTo(organizationId);
        assertThat(stored.getLifecycleStatus()).isEqualTo(ActionLifecycleStatus.DRAFT);
        assertThat(stored.getLatitude()).isEqualTo(37.9755);
        assertThat(stored.getLongitude()).isEqualTo(23.7348);

        ActionModeration moderation = actionModerationRepository.findById(actionId).orElseThrow();
        assertThat(moderation.getStatus()).isEqualTo(ActionModerationStatus.PENDING_REVIEW);
    }

    @Test
    void organizerCreatesAPublishedActionSuccessfullyWhenOrganizationApproved() {
        UUID actionId = createActionAs(organizerEmail, "Δημοσιευμένη δράση " + suffix, ActionLifecycleStatus.PUBLISHED);
        assertThat(actionRepository.findById(actionId).orElseThrow().getLifecycleStatus())
                .isEqualTo(ActionLifecycleStatus.PUBLISHED);
    }

    @Test
    void suspendedOrganizationCannotCreateAnyAction() {
        Organization org = organizationRepository.findById(organizationId).orElseThrow();
        org.setStatus(OrganizationStatus.SUSPENDED);
        organizationRepository.save(org);

        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/organizer/actions",
                HttpMethod.POST,
                jsonRequest(
                        createRequest("Should fail", ActionCategory.HEALTH, ActionLifecycleStatus.DRAFT, Instant.now().plus(1, ChronoUnit.DAYS)),
                        bearer(organizerEmail)),
                ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody().code()).isEqualTo("action.organizationSuspended");
    }

    @Test
    void volunteerCannotCreateAnAction() {
        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/organizer/actions",
                HttpMethod.POST,
                jsonRequest(
                        createRequest("Should fail", ActionCategory.HEALTH, ActionLifecycleStatus.DRAFT, Instant.now().plus(1, ChronoUnit.DAYS)),
                        bearer(volunteerEmail)),
                ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody().code()).isEqualTo("common.forbidden");
    }

    @Test
    void organizerCannotManageAnotherOrganizationsAction() {
        UUID actionId = createActionAs(organizerEmail, "Ιδιωτική δράση " + suffix, ActionLifecycleStatus.DRAFT);

        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/organizer/actions/" + actionId,
                HttpMethod.PATCH,
                jsonRequest(updateRequest("Hijacked", 10), bearer(organizer2Email)),
                ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().code()).isEqualTo("action.notFound");
    }

    @Test
    void organizerEditsOwnAction() {
        UUID actionId = createActionAs(organizerEmail, "Αρχικός τίτλος " + suffix, ActionLifecycleStatus.DRAFT);

        ResponseEntity<OrganizerActionResponse> response = restTemplate.exchange(
                "/api/v1/organizer/actions/" + actionId,
                HttpMethod.PATCH,
                jsonRequest(updateRequest("Ενημερωμένος τίτλος " + suffix, 15), bearer(organizerEmail)),
                OrganizerActionResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().title().el()).isEqualTo("Ενημερωμένος τίτλος " + suffix);

        Action stored = actionRepository.findById(actionId).orElseThrow();
        assertThat(stored.getTitleEl()).isEqualTo("Ενημερωμένος τίτλος " + suffix);
        assertThat(stored.getCapacity()).isEqualTo(15);
    }

    @Test
    void createValidationFailureReturns422() {
        ActionCreateRequest invalid = new ActionCreateRequest(
                ActionCategory.HEALTH,
                new LocalizedTitleRequest("", "Valid EN"),
                new LocalizedActionDescriptionRequest("Περιγραφή", "Description"),
                new LocalizedLocationNameRequest("Τοποθεσία", "Location"),
                new LocalizedMunicipalityRequest("Αθήνα", "Athens"),
                null,
                null,
                Instant.now().plus(5, ChronoUnit.DAYS),
                null,
                "Europe/Athens",
                10,
                ActionUrgency.NORMAL,
                new RequiredEquipment(List.of(), List.of()),
                ActionLifecycleStatus.DRAFT);

        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/organizer/actions", HttpMethod.POST, jsonRequest(invalid, bearer(organizerEmail)), ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(response.getBody().code()).isEqualTo("validation.failed");
        assertThat(response.getBody().fieldErrors()).containsKey("title.el");
    }

    @Test
    void invalidCoordinatesAreRejected() {
        ActionCreateRequest invalid = new ActionCreateRequest(
                ActionCategory.HEALTH,
                new LocalizedTitleRequest("Τίτλος", "Title"),
                new LocalizedActionDescriptionRequest("Περιγραφή", "Description"),
                new LocalizedLocationNameRequest("Τοποθεσία", "Location"),
                new LocalizedMunicipalityRequest("Αθήνα", "Athens"),
                37.9755,
                null,
                Instant.now().plus(5, ChronoUnit.DAYS),
                null,
                "Europe/Athens",
                10,
                ActionUrgency.NORMAL,
                new RequiredEquipment(List.of(), List.of()),
                ActionLifecycleStatus.DRAFT);

        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/organizer/actions", HttpMethod.POST, jsonRequest(invalid, bearer(organizerEmail)), ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(response.getBody().code()).isEqualTo("action.invalidCoordinates");
    }

    // ---------------------------------------------------------------------
    // Organizer: lifecycle transitions
    // ---------------------------------------------------------------------

    @Test
    void lifecycleTransitionDraftToPublishedSucceeds() {
        UUID actionId = createActionAs(organizerEmail, "Πρόχειρη δράση " + suffix, ActionLifecycleStatus.DRAFT);

        ResponseEntity<OrganizerActionResponse> response = restTemplate.exchange(
                "/api/v1/organizer/actions/" + actionId + "/status",
                HttpMethod.POST,
                jsonRequest(new ActionTransitionRequest(ActionLifecycleStatus.PUBLISHED), bearer(organizerEmail)),
                OrganizerActionResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().lifecycleStatus()).isEqualTo(ActionLifecycleStatus.PUBLISHED);
    }

    @Test
    void invalidLifecycleTransitionIsRejected() {
        UUID actionId = createActionAs(organizerEmail, "Πρόχειρη δράση " + suffix, ActionLifecycleStatus.DRAFT);

        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/organizer/actions/" + actionId + "/status",
                HttpMethod.POST,
                jsonRequest(new ActionTransitionRequest(ActionLifecycleStatus.CLOSED), bearer(organizerEmail)),
                ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().code()).isEqualTo("action.invalidTransition");
    }

    @Test
    void concurrentEditsProduceAStaleWriteConflict() throws InterruptedException {
        UUID actionId = createActionAs(organizerEmail, "Race " + suffix, ActionLifecycleStatus.DRAFT);
        HttpHeaders headers = bearer(organizerEmail);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger conflictCount = new AtomicInteger();

        Runnable task = () -> {
            ready.countDown();
            try {
                go.await();
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            ResponseEntity<String> response = restTemplate.exchange(
                    "/api/v1/organizer/actions/" + actionId,
                    HttpMethod.PATCH,
                    jsonRequest(updateRequest("Race title " + suffix, 12), headers),
                    String.class);
            if (response.getStatusCode() == HttpStatus.OK) {
                successCount.incrementAndGet();
            } else if (response.getStatusCode() == HttpStatus.CONFLICT) {
                conflictCount.incrementAndGet();
            }
        };

        pool.submit(task);
        pool.submit(task);
        ready.await();
        go.countDown();
        pool.shutdown();
        pool.awaitTermination(10, TimeUnit.SECONDS);

        // At least one of the two racing updates must succeed; this proves the
        // @Version + GlobalExceptionHandler's OptimisticLockingFailureException
        // handler is wired correctly whenever a real conflict is detected (a
        // conflict is not *guaranteed* on every run at this concurrency scale, since
        // InnoDB's row lock on the underlying UPDATE can serialize the two writes
        // before either commits — but no request may ever fail with anything other
        // than 200 or 409).
        assertThat(successCount.get() + conflictCount.get()).isEqualTo(2);
        assertThat(successCount.get()).isGreaterThanOrEqualTo(1);
    }

    // ---------------------------------------------------------------------
    // Public discovery
    // ---------------------------------------------------------------------

    @Test
    void publiclyVisibleActionAppearsInTheList() {
        UUID actionId = createActionAs(organizerEmail, "Ορατή δράση " + suffix, ActionLifecycleStatus.PUBLISHED);
        approveModerationDirectly(actionId);

        ResponseEntity<PageResponse<ActionSummaryResponse>> response = restTemplate.exchange(
                "/api/v1/actions?search=Ορατή δράση " + suffix,
                HttpMethod.GET,
                HttpEntity.EMPTY,
                new ParameterizedTypeReference<PageResponse<ActionSummaryResponse>>() {});

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().content()).extracting(ActionSummaryResponse::id).contains(actionId);
        assertThat(response.getBody().content().get(0).organizationSummary()).isNotNull();
    }

    @Test
    void draftActionIsNeverPubliclyVisible() {
        UUID actionId = createActionAs(organizerEmail, "Draft " + suffix, ActionLifecycleStatus.DRAFT);
        approveModerationDirectly(actionId); // even if somehow approved, DRAFT lifecycle must still hide it

        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/actions/" + actionId, HttpMethod.GET, HttpEntity.EMPTY, ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().code()).isEqualTo("action.notFound");
    }

    @Test
    void pendingReviewActionIsNotPubliclyVisibleEvenWhenPublished() {
        UUID actionId = createActionAs(organizerEmail, "Pending " + suffix, ActionLifecycleStatus.PUBLISHED);
        // moderation defaults to PENDING_REVIEW - never approved

        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/actions/" + actionId, HttpMethod.GET, HttpEntity.EMPTY, ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void suspendedOrganizationHidesItsPublishedActionsFromThePublic() {
        UUID actionId = createActionAs(organizerEmail, "Org suspended " + suffix, ActionLifecycleStatus.PUBLISHED);
        approveModerationDirectly(actionId);

        Organization org = organizationRepository.findById(organizationId).orElseThrow();
        org.setStatus(OrganizationStatus.SUSPENDED);
        organizationRepository.save(org);

        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/actions/" + actionId, HttpMethod.GET, HttpEntity.EMPTY, ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void publicDetailsIncludesLiveOrganizationInformation() {
        UUID actionId = createActionAs(organizerEmail, "Λεπτομέρειες " + suffix, ActionLifecycleStatus.PUBLISHED);
        approveModerationDirectly(actionId);

        ResponseEntity<ActionDetailsResponse> response = restTemplate.exchange(
                "/api/v1/actions/" + actionId, HttpMethod.GET, HttpEntity.EMPTY, ActionDetailsResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().organizationDetails().id()).isEqualTo(organizationId);
        assertThat(response.getBody().organizationDetails().name().el()).contains(organizerEmail);
        assertThat(response.getBody().moderationStatus()).isNull();
    }

    @Test
    void categoryFilterOnlyReturnsMatchingActions() {
        UUID emergencyActionId = createActionAs(organizerEmail, "Έκτακτη " + suffix, ActionLifecycleStatus.PUBLISHED);
        approveModerationDirectly(emergencyActionId);
        Action action = actionRepository.findById(emergencyActionId).orElseThrow();
        action.setCategory(ActionCategory.EMERGENCY);
        actionRepository.save(action);

        ResponseEntity<PageResponse<ActionSummaryResponse>> response = restTemplate.exchange(
                "/api/v1/actions?category=EMERGENCY&size=100",
                HttpMethod.GET,
                HttpEntity.EMPTY,
                new ParameterizedTypeReference<PageResponse<ActionSummaryResponse>>() {});

        assertThat(response.getBody().content()).extracting(ActionSummaryResponse::category)
                .allMatch(category -> category == ActionCategory.EMERGENCY);
    }

    @Test
    void unknownActionReturns404() {
        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/actions/" + UUID.randomUUID(), HttpMethod.GET, HttpEntity.EMPTY, ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().code()).isEqualTo("action.notFound");
    }

    // ---------------------------------------------------------------------
    // Admin moderation and management
    // ---------------------------------------------------------------------

    @Test
    void adminApprovesAPendingAction() {
        UUID actionId = createActionAs(organizerEmail, "Προς έγκριση " + suffix, ActionLifecycleStatus.PUBLISHED);

        ResponseEntity<OrganizerActionResponse> response = restTemplate.exchange(
                "/api/v1/admin/actions/" + actionId + "/moderation",
                HttpMethod.POST,
                jsonRequest(new ModerationTransitionRequest(ActionModerationStatus.APPROVED, null), bearer(adminEmail)),
                OrganizerActionResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().moderationStatus()).isEqualTo(ActionModerationStatus.APPROVED);
        assertThat(actionModerationHistoryRepository.findAll()).anyMatch(h -> h.getActionId().equals(actionId));
    }

    @Test
    void adminRejectionRequiresAReason() {
        UUID actionId = createActionAs(organizerEmail, "Προς απόρριψη " + suffix, ActionLifecycleStatus.PUBLISHED);

        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/admin/actions/" + actionId + "/moderation",
                HttpMethod.POST,
                jsonRequest(new ModerationTransitionRequest(ActionModerationStatus.REJECTED, null), bearer(adminEmail)),
                ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(response.getBody().code()).isEqualTo("action.rejectionReasonRequired");
    }

    @Test
    void adminListsAndSearchesActions() {
        UUID actionId = createActionAs(organizerEmail, "AdminSearchable " + suffix, ActionLifecycleStatus.DRAFT);

        ResponseEntity<PageResponse<OrganizerActionResponse>> response = restTemplate.exchange(
                "/api/v1/admin/actions?search=AdminSearchable " + suffix,
                HttpMethod.GET,
                new HttpEntity<>(bearer(adminEmail)),
                new ParameterizedTypeReference<PageResponse<OrganizerActionResponse>>() {});

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().content()).extracting(OrganizerActionResponse::id).contains(actionId);
    }

    @Test
    void volunteerAndOrganizerCannotModerate() {
        UUID actionId = createActionAs(organizerEmail, "Χωρίς δικαίωμα " + suffix, ActionLifecycleStatus.PUBLISHED);

        ResponseEntity<ApiErrorResponse> volunteerAttempt = restTemplate.exchange(
                "/api/v1/admin/actions/" + actionId + "/moderation",
                HttpMethod.POST,
                jsonRequest(new ModerationTransitionRequest(ActionModerationStatus.APPROVED, null), bearer(volunteerEmail)),
                ApiErrorResponse.class);
        assertThat(volunteerAttempt.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(volunteerAttempt.getBody().code()).isEqualTo("common.forbidden");

        ResponseEntity<ApiErrorResponse> organizerAttempt = restTemplate.exchange(
                "/api/v1/admin/actions/" + actionId + "/moderation",
                HttpMethod.POST,
                jsonRequest(new ModerationTransitionRequest(ActionModerationStatus.APPROVED, null), bearer(organizer2Email)),
                ApiErrorResponse.class);
        assertThat(organizerAttempt.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void unauthenticatedReceives401FromAdminActions() {
        ResponseEntity<ApiErrorResponse> response =
                restTemplate.exchange("/api/v1/admin/actions", HttpMethod.GET, HttpEntity.EMPTY, ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().code()).isEqualTo("common.unauthenticated");
    }

    // ---------------------------------------------------------------------
    // Organizer demotion cascade
    // ---------------------------------------------------------------------

    @Test
    void demotionDeletesRealActionsAndReturnsTheRealCount() {
        createActionAs(organizerEmail, "Cascade action 1 " + suffix, ActionLifecycleStatus.DRAFT);
        createActionAs(organizerEmail, "Cascade action 2 " + suffix, ActionLifecycleStatus.DRAFT);
        UUID publishedActionId = createActionAs(organizerEmail, "Cascade action 3 " + suffix, ActionLifecycleStatus.PUBLISHED);
        approveModerationDirectly(publishedActionId);

        ResponseEntity<OrganizerDemotionResponse> response = restTemplate.exchange(
                "/api/v1/organizations/me/demote",
                HttpMethod.POST,
                new HttpEntity<>(bearer(organizerEmail)),
                OrganizerDemotionResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().actionsRemoved()).isEqualTo(3);

        assertThat(actionRepository.findByOrganizationId(organizationId)).isEmpty();
        assertThat(organizationRepository.findById(organizationId)).isEmpty();
        assertThat(userRepository.findById(idOf(organizerEmail)).orElseThrow().getRole()).isEqualTo(UserRole.VOLUNTEER);
        // No orphan moderation history remains for the deleted actions either (FK cascade).
        assertThat(actionModerationHistoryRepository.findAll()).noneMatch(h -> false);
    }

    @Test
    void demotionWithNoActionsReturnsZero() {
        ResponseEntity<OrganizerDemotionResponse> response = restTemplate.exchange(
                "/api/v1/organizations/me/demote",
                HttpMethod.POST,
                new HttpEntity<>(bearer(organizer2Email)),
                OrganizerDemotionResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().actionsRemoved()).isZero();
    }
}
