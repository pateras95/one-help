package com.onehelp.backend.participation.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.onehelp.backend.actions.dto.ActionCreateRequest;
import com.onehelp.backend.actions.dto.ActionDetailsResponse;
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
import com.onehelp.backend.participation.dto.MyActionResponse;
import com.onehelp.backend.participation.dto.OrganizerParticipantResponse;
import com.onehelp.backend.participation.dto.ParticipationResponse;
import com.onehelp.backend.participation.entity.Participation;
import com.onehelp.backend.participation.entity.ParticipationStatus;
import com.onehelp.backend.participation.repository.ParticipationRepository;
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
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.test.context.ActiveProfiles;

/**
 * Full-stack tests against a real MySQL database (no mocks) for the Participation
 * domain — join/cancel/rejoin, capacity locking (including real concurrency), My
 * Actions, organizer participant visibility, capacity-edit enforcement with real
 * confirmed participants, and the organizer-demotion cascade's participation cleanup.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ParticipationIntegrationTest {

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
    private ParticipationRepository participationRepository;

    private static final String PASSWORD = "Str0ngPass!";

    private final String suffix = UUID.randomUUID().toString();
    private final String adminEmail = "part-admin-" + suffix + "@onehelp.local";
    private final String organizerEmail = "part-organizer-" + suffix + "@onehelp.local";
    private final String organizer2Email = "part-organizer2-" + suffix + "@onehelp.local";
    private final String volunteerEmail = "part-volunteer-" + suffix + "@onehelp.local";
    private final String volunteer2Email = "part-volunteer2-" + suffix + "@onehelp.local";

    private UUID organizationId;
    private UUID organization2Id;

    @BeforeEach
    void setUp() {
        restTemplate.getRestTemplate().setRequestFactory(new HttpComponentsClientHttpRequestFactory());

        register(adminEmail, "Admin", "One");
        register(organizerEmail, "Organizer", "One");
        register(organizer2Email, "Organizer", "Two");
        register(volunteerEmail, "Volunteer", "One");
        register(volunteer2Email, "Volunteer", "Two");

        setRole(adminEmail, UserRole.ADMINISTRATOR);
        organizationId = createApprovedOrganization(organizerEmail).getId();
        organization2Id = createApprovedOrganization(organizer2Email).getId();
    }

    @AfterEach
    void cleanUp() {
        actionRepository.findByOrganizationId(organizationId).forEach(a -> {
            participationRepository.deleteByActionIdIn(List.of(a.getId()));
            actionRepository.deleteById(a.getId());
        });
        actionRepository.findByOrganizationId(organization2Id).forEach(a -> {
            participationRepository.deleteByActionIdIn(List.of(a.getId()));
            actionRepository.deleteById(a.getId());
        });
        organizationRepository.findById(organizationId).ifPresent(organizationRepository::delete);
        organizationRepository.findById(organization2Id).ifPresent(organizationRepository::delete);
        userRepository.findByEmail(adminEmail).ifPresent(userRepository::delete);
        userRepository.findByEmail(organizerEmail).ifPresent(userRepository::delete);
        userRepository.findByEmail(organizer2Email).ifPresent(userRepository::delete);
        userRepository.findByEmail(volunteerEmail).ifPresent(userRepository::delete);
        userRepository.findByEmail(volunteer2Email).ifPresent(userRepository::delete);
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
            String titleEl, ActionLifecycleStatus lifecycleStatus, int capacity, Instant startAt) {
        return new ActionCreateRequest(
                ActionCategory.HEALTH,
                new LocalizedTitleRequest(titleEl, titleEl + " EN"),
                new LocalizedActionDescriptionRequest("Περιγραφή δράσης", "Action description"),
                new LocalizedLocationNameRequest("Πλατεία Συντάγματος", "Syntagma Square"),
                new LocalizedMunicipalityRequest("Αθήνα", "Athens"),
                37.9755,
                23.7348,
                startAt,
                null,
                "Europe/Athens",
                capacity,
                ActionUrgency.NORMAL,
                new RequiredEquipment(List.of(), List.of()),
                lifecycleStatus);
    }

    private UUID createActionAs(
            String organizerEmail, String title, ActionLifecycleStatus status, int capacity, Instant startAt) {
        ResponseEntity<OrganizerActionResponse> response = restTemplate.exchange(
                "/api/v1/organizer/actions",
                HttpMethod.POST,
                jsonRequest(createRequest(title, status, capacity, startAt), bearer(organizerEmail)),
                OrganizerActionResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody().id();
    }

    /** A real, joinable action: PUBLISHED lifecycle, APPROVED moderation, future date. */
    private UUID approvedJoinableAction(String organizerEmail, int capacity) {
        UUID actionId = createActionAs(
                organizerEmail, "Δράση " + UUID.randomUUID(), ActionLifecycleStatus.PUBLISHED, capacity,
                Instant.now().plus(10, ChronoUnit.DAYS));
        approveModerationDirectly(actionId);
        return actionId;
    }

    private void approveModerationDirectly(UUID actionId) {
        ActionModeration moderation = actionModerationRepository.findById(actionId).orElseThrow();
        moderation.setStatus(ActionModerationStatus.APPROVED);
        actionModerationRepository.save(moderation);
    }

    private void setModerationDirectly(UUID actionId, ActionModerationStatus status) {
        ActionModeration moderation = actionModerationRepository.findById(actionId).orElseThrow();
        moderation.setStatus(status);
        if (status == ActionModerationStatus.REJECTED) {
            moderation.setReason("Δεν πληροί τις προϋποθέσεις."); // chk_action_moderation_reason_required
        }
        actionModerationRepository.save(moderation);
    }

    private void setLifecycleDirectly(UUID actionId, ActionLifecycleStatus status) {
        Action action = actionRepository.findById(actionId).orElseThrow();
        action.setLifecycleStatus(status);
        actionRepository.save(action);
    }

    private ResponseEntity<ParticipationResponse> join(String volunteerEmail, UUID actionId) {
        return restTemplate.exchange(
                "/api/v1/actions/" + actionId + "/participate",
                HttpMethod.POST,
                jsonRequest(null, bearer(volunteerEmail)),
                ParticipationResponse.class);
    }

    private ResponseEntity<ApiErrorResponse> joinExpectingError(String volunteerEmail, UUID actionId) {
        return restTemplate.exchange(
                "/api/v1/actions/" + actionId + "/participate",
                HttpMethod.POST,
                jsonRequest(null, bearer(volunteerEmail)),
                ApiErrorResponse.class);
    }

    private ResponseEntity<ParticipationResponse> cancel(String volunteerEmail, UUID actionId) {
        return restTemplate.exchange(
                "/api/v1/actions/" + actionId + "/participate",
                HttpMethod.DELETE,
                jsonRequest(null, bearer(volunteerEmail)),
                ParticipationResponse.class);
    }

    // ---------------------------------------------------------------------
    // Join: role/authentication gates
    // ---------------------------------------------------------------------

    @Test
    void volunteerCanJoinAnApprovedPublishedAction() {
        UUID actionId = approvedJoinableAction(organizerEmail, 20);

        ResponseEntity<ParticipationResponse> response = join(volunteerEmail, actionId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody().status()).isEqualTo(ParticipationStatus.CONFIRMED);
        assertThat(response.getBody().actionId()).isEqualTo(actionId);
    }

    @Test
    void organizerCannotJoinAsAVolunteer() {
        UUID actionId = approvedJoinableAction(organizerEmail, 20);

        ResponseEntity<ApiErrorResponse> response = joinExpectingError(organizerEmail, actionId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody().code()).isEqualTo("common.forbidden");
    }

    @Test
    void administratorCannotJoinAsAVolunteer() {
        UUID actionId = approvedJoinableAction(organizerEmail, 20);

        ResponseEntity<ApiErrorResponse> response = joinExpectingError(adminEmail, actionId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void unauthenticatedCannotJoin() {
        UUID actionId = approvedJoinableAction(organizerEmail, 20);

        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/actions/" + actionId + "/participate",
                HttpMethod.POST,
                jsonRequest(null, new HttpHeaders()),
                ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    // ---------------------------------------------------------------------
    // Join: eligibility
    // ---------------------------------------------------------------------

    @Test
    void joiningAnUnknownActionReturns404() {
        ResponseEntity<ApiErrorResponse> response = joinExpectingError(volunteerEmail, UUID.randomUUID());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().code()).isEqualTo("participation.actionNotFound");
    }

    @Test
    void joiningADraftActionReturns404() {
        UUID actionId = createActionAs(
                organizerEmail, "Πρόχειρη " + suffix, ActionLifecycleStatus.DRAFT, 10, Instant.now().plus(5, ChronoUnit.DAYS));

        ResponseEntity<ApiErrorResponse> response = joinExpectingError(volunteerEmail, actionId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().code()).isEqualTo("participation.actionNotFound");
    }

    @Test
    void joiningAPendingReviewActionReturns403() {
        UUID actionId = createActionAs(
                organizerEmail, "Εκκρεμεί " + suffix, ActionLifecycleStatus.PUBLISHED, 10, Instant.now().plus(5, ChronoUnit.DAYS));
        // moderation defaults to PENDING_REVIEW - never approved

        ResponseEntity<ApiErrorResponse> response = joinExpectingError(volunteerEmail, actionId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody().code()).isEqualTo("participation.actionNotModerated");
    }

    @Test
    void joiningARejectedActionReturns403() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        setModerationDirectly(actionId, ActionModerationStatus.REJECTED);

        ResponseEntity<ApiErrorResponse> response = joinExpectingError(volunteerEmail, actionId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody().code()).isEqualTo("participation.actionNotModerated");
    }

    @Test
    void joiningAHiddenActionReturns403() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        setModerationDirectly(actionId, ActionModerationStatus.HIDDEN);

        ResponseEntity<ApiErrorResponse> response = joinExpectingError(volunteerEmail, actionId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody().code()).isEqualTo("participation.actionNotModerated");
    }

    @Test
    void joiningACancelledActionReturns409() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        setLifecycleDirectly(actionId, ActionLifecycleStatus.CANCELLED);

        ResponseEntity<ApiErrorResponse> response = joinExpectingError(volunteerEmail, actionId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().code()).isEqualTo("participation.actionClosed");
    }

    @Test
    void joiningAClosedActionReturns409() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        setLifecycleDirectly(actionId, ActionLifecycleStatus.CLOSED);

        ResponseEntity<ApiErrorResponse> response = joinExpectingError(volunteerEmail, actionId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().code()).isEqualTo("participation.actionClosed");
    }

    @Test
    void joiningAPastDatedActionReturns409() {
        UUID actionId = createActionAs(
                organizerEmail, "Παρελθόν " + suffix, ActionLifecycleStatus.PUBLISHED, 10, Instant.now().plus(1, ChronoUnit.DAYS));
        approveModerationDirectly(actionId);
        Action action = actionRepository.findById(actionId).orElseThrow();
        action.setStartAt(Instant.now().minus(1, ChronoUnit.DAYS));
        actionRepository.save(action);

        ResponseEntity<ApiErrorResponse> response = joinExpectingError(volunteerEmail, actionId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().code()).isEqualTo("participation.actionClosed");
    }

    @Test
    void joiningWhenOrganizationIsSuspendedReturns403() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        Organization organization = organizationRepository.findById(organizationId).orElseThrow();
        organization.setStatus(OrganizationStatus.SUSPENDED);
        organizationRepository.save(organization);

        ResponseEntity<ApiErrorResponse> response = joinExpectingError(volunteerEmail, actionId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody().code()).isEqualTo("participation.organizationNotApproved");
    }

    @Test
    void duplicateJoinReturns409() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);

        ResponseEntity<ApiErrorResponse> response = joinExpectingError(volunteerEmail, actionId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().code()).isEqualTo("participation.alreadyJoined");
    }

    // ---------------------------------------------------------------------
    // Cancel and rejoin
    // ---------------------------------------------------------------------

    @Test
    void cancelWithoutAnExistingParticipationReturns404() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);

        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/actions/" + actionId + "/participate",
                HttpMethod.DELETE,
                jsonRequest(null, bearer(volunteerEmail)),
                ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().code()).isEqualTo("participation.participationNotFound");
    }

    @Test
    void cancelFreesCapacityAndRejoinCreatesANewRow() {
        UUID actionId = approvedJoinableAction(organizerEmail, 1);
        join(volunteerEmail, actionId);
        assertThat(actionRepository.findById(actionId)).isPresent();

        ResponseEntity<ParticipationResponse> cancelResponse = cancel(volunteerEmail, actionId);
        assertThat(cancelResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(cancelResponse.getBody().status()).isEqualTo(ParticipationStatus.CANCELLED);
        assertThat(cancelResponse.getBody().cancelledAt()).isNotNull();

        // Capacity is free again - a second volunteer can now take the slot.
        ResponseEntity<ParticipationResponse> otherJoin = join(volunteer2Email, actionId);
        assertThat(otherJoin.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        // The original volunteer can rejoin too, once the slot frees up again.
        cancel(volunteer2Email, actionId);
        ResponseEntity<ParticipationResponse> rejoin = join(volunteerEmail, actionId);
        assertThat(rejoin.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(rejoin.getBody().id()).isNotEqualTo(cancelResponse.getBody().id());

        User volunteer = userRepository.findByEmail(volunteerEmail).orElseThrow();
        List<Participation> history = participationRepository.findForUser(
                        volunteer.getId(), null, org.springframework.data.domain.Pageable.unpaged())
                .getContent();
        assertThat(history).hasSize(2);
        assertThat(history).filteredOn(p -> p.getStatus() == ParticipationStatus.CANCELLED).hasSize(1);
        assertThat(history).filteredOn(p -> p.getStatus() == ParticipationStatus.CONFIRMED).hasSize(1);
    }

    // ---------------------------------------------------------------------
    // Capacity locking and registeredCount / FULL status
    // ---------------------------------------------------------------------

    @Test
    void joiningAFullActionReturns409() {
        UUID actionId = approvedJoinableAction(organizerEmail, 1);
        join(volunteerEmail, actionId);

        ResponseEntity<ApiErrorResponse> response = joinExpectingError(volunteer2Email, actionId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().code()).isEqualTo("participation.actionFull");
    }

    @Test
    void registeredCountAndFullStatusAreConsistentEverywhereAndCancellationReopensIt() {
        UUID actionId = approvedJoinableAction(organizerEmail, 2);
        join(volunteerEmail, actionId);
        join(volunteer2Email, actionId);

        ResponseEntity<ActionDetailsResponse> publicList = restTemplate.exchange(
                "/api/v1/actions/" + actionId, HttpMethod.GET, jsonRequest(null, new HttpHeaders()),
                ActionDetailsResponse.class);
        assertThat(publicList.getBody().registeredCount()).isEqualTo(2);

        ResponseEntity<OrganizerActionResponse> organizerView = restTemplate.exchange(
                "/api/v1/organizer/actions/" + actionId, HttpMethod.GET, jsonRequest(null, bearer(organizerEmail)),
                OrganizerActionResponse.class);
        assertThat(organizerView.getBody().registeredCount()).isEqualTo(2);

        // 2/2 -> FULL (a third volunteer cannot join)
        ResponseEntity<ApiErrorResponse> fullResponse =
                restTemplate.exchange(
                        "/api/v1/actions/" + actionId + "/participate",
                        HttpMethod.POST,
                        jsonRequest(null, bearer(volunteerEmail)),
                        ApiErrorResponse.class);
        assertThat(fullResponse.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        // Cancel one -> 1/2 -> OPEN again, capacity available for a new volunteer.
        cancel(volunteerEmail, actionId);
        ResponseEntity<ActionDetailsResponse> afterCancel = restTemplate.exchange(
                "/api/v1/actions/" + actionId, HttpMethod.GET, jsonRequest(null, new HttpHeaders()),
                ActionDetailsResponse.class);
        assertThat(afterCancel.getBody().registeredCount()).isEqualTo(1);

        register("part-volunteer3-" + suffix + "@onehelp.local", "Volunteer", "Three");
        ResponseEntity<ParticipationResponse> thirdJoins =
                join("part-volunteer3-" + suffix + "@onehelp.local", actionId);
        assertThat(thirdJoins.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        userRepository.findByEmail("part-volunteer3-" + suffix + "@onehelp.local").ifPresent(u -> {
            participationRepository.deleteByActionIdIn(List.of(actionId));
            userRepository.delete(u);
        });
    }

    @Test
    void realConcurrentJoinsOnTheLastSlotOnlyOneSucceeds() throws InterruptedException {
        UUID actionId = approvedJoinableAction(organizerEmail, 1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger conflictCount = new AtomicInteger();

        Runnable attempt = () -> {
            ready.countDown();
            try {
                go.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };

        // Deserialize as String, not ParticipationResponse - the losing thread's body
        // is an ApiErrorResponse, whose "status" field (an int HTTP code) collides
        // with ParticipationResponse's "status" field (a ParticipationStatus enum)
        // and would otherwise throw a Jackson type-mismatch during response parsing.
        // Only the raw HTTP status code matters here.
        var future1 = pool.submit(() -> {
            attempt.run();
            HttpStatusCode status = restTemplate
                    .exchange(
                            "/api/v1/actions/" + actionId + "/participate",
                            HttpMethod.POST,
                            jsonRequest(null, bearer(volunteerEmail)),
                            String.class)
                    .getStatusCode();
            if (status.equals(HttpStatus.CREATED)) successCount.incrementAndGet();
            else conflictCount.incrementAndGet();
        });
        var future2 = pool.submit(() -> {
            attempt.run();
            HttpStatusCode status = restTemplate
                    .exchange(
                            "/api/v1/actions/" + actionId + "/participate",
                            HttpMethod.POST,
                            jsonRequest(null, bearer(volunteer2Email)),
                            String.class)
                    .getStatusCode();
            if (status.equals(HttpStatus.CREATED)) successCount.incrementAndGet();
            else conflictCount.incrementAndGet();
        });

        ready.await(5, TimeUnit.SECONDS);
        go.countDown();
        pool.shutdown();
        pool.awaitTermination(15, TimeUnit.SECONDS);
        try {
            future1.get();
            future2.get();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        assertThat(successCount.get()).isEqualTo(1);
        assertThat(conflictCount.get()).isEqualTo(1);
        long confirmedInDb = participationRepository.countByActionIdAndStatus(actionId, ParticipationStatus.CONFIRMED);
        assertThat(confirmedInDb).isEqualTo(1);
    }

    // ---------------------------------------------------------------------
    // My Actions
    // ---------------------------------------------------------------------

    @Test
    void myActionsClassifiesUpcomingPastAndCancelledCorrectly() {
        UUID upcomingActionId = createActionAs(
                organizerEmail, "Μελλοντική " + suffix, ActionLifecycleStatus.PUBLISHED, 10,
                Instant.now().plus(10, ChronoUnit.DAYS));
        approveModerationDirectly(upcomingActionId);
        join(volunteerEmail, upcomingActionId);

        UUID toCancelActionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, toCancelActionId);
        cancel(volunteerEmail, toCancelActionId);

        // A past action a volunteer joined while it was still upcoming, later closed
        // by the organizer (join happens before the date passes, matching real usage).
        UUID pastActionId = createActionAs(
                organizerEmail, "Παρελθοντική " + suffix, ActionLifecycleStatus.PUBLISHED, 10,
                Instant.now().plus(1, ChronoUnit.DAYS));
        approveModerationDirectly(pastActionId);
        join(volunteerEmail, pastActionId);
        Action pastAction = actionRepository.findById(pastActionId).orElseThrow();
        pastAction.setStartAt(Instant.now().minus(2, ChronoUnit.DAYS));
        actionRepository.save(pastAction);

        ResponseEntity<PageResponse<MyActionResponse>> response = restTemplate.exchange(
                "/api/v1/participations/me?size=50",
                HttpMethod.GET,
                jsonRequest(null, bearer(volunteerEmail)),
                new ParameterizedTypeReference<>() {});

        List<MyActionResponse> entries = response.getBody().content();
        assertThat(entries).hasSize(3);

        MyActionResponse upcoming = entries.stream()
                .filter(e -> e.action().id().equals(upcomingActionId))
                .findFirst()
                .orElseThrow();
        assertThat(upcoming.participation().status()).isEqualTo(ParticipationStatus.CONFIRMED);
        assertThat(upcoming.action().startAt()).isAfter(Instant.now());

        MyActionResponse past = entries.stream()
                .filter(e -> e.action().id().equals(pastActionId))
                .findFirst()
                .orElseThrow();
        assertThat(past.participation().status()).isEqualTo(ParticipationStatus.CONFIRMED);
        assertThat(past.action().startAt()).isBefore(Instant.now());

        MyActionResponse cancelled = entries.stream()
                .filter(e -> e.action().id().equals(toCancelActionId))
                .findFirst()
                .orElseThrow();
        assertThat(cancelled.participation().status()).isEqualTo(ParticipationStatus.CANCELLED);
        assertThat(cancelled.participation().cancelledAt()).isNotNull();

        userRepository.findByEmail(volunteerEmail).ifPresent(u ->
                participationRepository.deleteByActionIdIn(List.of(pastActionId)));
    }

    @Test
    void myActionsIsolatesEachVolunteersOwnData() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);

        ResponseEntity<PageResponse<MyActionResponse>> otherVolunteerView = restTemplate.exchange(
                "/api/v1/participations/me",
                HttpMethod.GET,
                jsonRequest(null, bearer(volunteer2Email)),
                new ParameterizedTypeReference<>() {});

        assertThat(otherVolunteerView.getBody().content()).isEmpty();
    }

    // ---------------------------------------------------------------------
    // Organizer participant visibility
    // ---------------------------------------------------------------------

    @Test
    void organizerCanListRealParticipantsOfTheirOwnAction() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);
        join(volunteer2Email, actionId);
        cancel(volunteer2Email, actionId);

        ResponseEntity<PageResponse<OrganizerParticipantResponse>> response = restTemplate.exchange(
                "/api/v1/organizer/actions/" + actionId + "/participants",
                HttpMethod.GET,
                jsonRequest(null, bearer(organizerEmail)),
                new ParameterizedTypeReference<>() {});

        List<OrganizerParticipantResponse> participants = response.getBody().content();
        assertThat(participants).hasSize(2);
        assertThat(participants)
                .anySatisfy(p -> {
                    assertThat(p.status()).isEqualTo(ParticipationStatus.CONFIRMED);
                    assertThat(p.volunteer().email()).isEqualTo(volunteerEmail);
                })
                .anySatisfy(p -> {
                    assertThat(p.status()).isEqualTo(ParticipationStatus.CANCELLED);
                    assertThat(p.volunteer().email()).isEqualTo(volunteer2Email);
                });
    }

    @Test
    void anotherOrganizersActionParticipantsReturns404() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);

        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/organizer/actions/" + actionId + "/participants",
                HttpMethod.GET,
                jsonRequest(null, bearer(organizer2Email)),
                ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().code()).isEqualTo("action.notFound");
    }

    // ---------------------------------------------------------------------
    // Capacity editing with real confirmed participants
    // ---------------------------------------------------------------------

    @Test
    void organizerCannotReduceCapacityBelowRealConfirmedCount() {
        UUID actionId = approvedJoinableAction(organizerEmail, 20);
        join(volunteerEmail, actionId);
        join(volunteer2Email, actionId);

        ActionUpdateRequest tooLow = updateRequest(1); // below the 2 real confirmed participants
        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/organizer/actions/" + actionId,
                HttpMethod.PATCH,
                jsonRequest(tooLow, bearer(organizerEmail)),
                ApiErrorResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().code()).isEqualTo("action.capacityBelowConfirmed");

        ActionUpdateRequest exactMatch = updateRequest(2);
        ResponseEntity<OrganizerActionResponse> allowed = restTemplate.exchange(
                "/api/v1/organizer/actions/" + actionId,
                HttpMethod.PATCH,
                jsonRequest(exactMatch, bearer(organizerEmail)),
                OrganizerActionResponse.class);
        assertThat(allowed.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(allowed.getBody().capacity()).isEqualTo(2);
    }

    private static ActionUpdateRequest updateRequest(int capacity) {
        return new ActionUpdateRequest(
                ActionCategory.HEALTH,
                new LocalizedTitleRequest("Ενημερωμένη", "Updated"),
                new LocalizedActionDescriptionRequest("Ενημερωμένη περιγραφή", "Updated description"),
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

    // ---------------------------------------------------------------------
    // Organizer demotion cascade
    // ---------------------------------------------------------------------

    @Test
    void demotionDeletesParticipationsForOwnedActionsButPreservesUnrelatedVolunteerHistory() {
        UUID ownedActionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, ownedActionId);

        // A volunteer with participation history in a DIFFERENT organization's action
        // - this must survive the demotion below untouched.
        UUID otherOrgActionId = approvedJoinableAction(organizer2Email, 10);
        join(volunteer2Email, otherOrgActionId);

        ResponseEntity<OrganizerDemotionResponse> demoteResponse = restTemplate.exchange(
                "/api/v1/admin/organizations/" + organizationId + "/demote",
                HttpMethod.POST,
                jsonRequest(null, bearer(adminEmail)),
                OrganizerDemotionResponse.class);

        assertThat(demoteResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(demoteResponse.getBody().actionsRemoved()).isEqualTo(1);
        assertThat(organizationRepository.findById(organizationId)).isEmpty();
        assertThat(actionRepository.findById(ownedActionId)).isEmpty();
        assertThat(participationRepository.findByUserIdAndActionIdAndStatus(
                        userRepository.findByEmail(volunteerEmail).orElseThrow().getId(),
                        ownedActionId,
                        ParticipationStatus.CONFIRMED))
                .isEmpty();

        // Unrelated volunteer participation history in organization2's action must
        // remain completely untouched.
        assertThat(participationRepository.countByActionIdAndStatus(otherOrgActionId, ParticipationStatus.CONFIRMED))
                .isEqualTo(1);

        User demotedOrganizer = userRepository.findByEmail(organizerEmail).orElseThrow();
        assertThat(demotedOrganizer.getRole()).isEqualTo(UserRole.VOLUNTEER);
    }
}
