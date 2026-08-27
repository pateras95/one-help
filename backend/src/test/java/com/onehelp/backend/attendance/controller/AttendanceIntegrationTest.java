package com.onehelp.backend.attendance.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.onehelp.backend.actions.dto.ActionCreateRequest;
import com.onehelp.backend.actions.dto.LocalizedActionDescriptionRequest;
import com.onehelp.backend.actions.dto.LocalizedLocationNameRequest;
import com.onehelp.backend.actions.dto.LocalizedMunicipalityRequest;
import com.onehelp.backend.actions.dto.LocalizedTitleRequest;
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
import com.onehelp.backend.attendance.dto.AttendanceResponse;
import com.onehelp.backend.attendance.dto.ManualCheckInRequest;
import com.onehelp.backend.attendance.dto.QrCheckInRequest;
import com.onehelp.backend.attendance.dto.QrSessionResponse;
import com.onehelp.backend.attendance.dto.QrTokenValidationResponse;
import com.onehelp.backend.attendance.entity.AttendanceStatus;
import com.onehelp.backend.attendance.entity.CheckInMethod;
import com.onehelp.backend.attendance.repository.AttendanceRepository;
import com.onehelp.backend.attendance.repository.QrCheckInTokenRepository;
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
import org.springframework.data.domain.PageRequest;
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
 * Full-stack tests against a real MySQL database (no mocks) for the Attendance & QR
 * check-in domain — self-service QR check-in, organizer manual check-in/check-out, QR
 * session generate/regenerate semantics (ADR-6), the check-in window (ADR-11), My
 * Actions / organizer participant attendance embedding, real check-in concurrency, and
 * the organizer-demotion cascade's attendance/QR cleanup. Mirrors {@code
 * ParticipationIntegrationTest}'s exact structure and helper style.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AttendanceIntegrationTest {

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

    @Autowired
    private AttendanceRepository attendanceRepository;

    @Autowired
    private QrCheckInTokenRepository qrCheckInTokenRepository;

    private static final String PASSWORD = "Str0ngPass!";

    private final String suffix = UUID.randomUUID().toString();
    private final String adminEmail = "att-admin-" + suffix + "@onehelp.local";
    private final String organizerEmail = "att-organizer-" + suffix + "@onehelp.local";
    private final String organizer2Email = "att-organizer2-" + suffix + "@onehelp.local";
    private final String volunteerEmail = "att-volunteer-" + suffix + "@onehelp.local";
    private final String volunteer2Email = "att-volunteer2-" + suffix + "@onehelp.local";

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
        // Children before parents (attendance/qr_check_in_tokens both reference
        // actions; attendance.recorded_by_organizer_id and
        // qr_check_in_tokens.issued_by_organizer_id reference users ON DELETE
        // RESTRICT, so these must be gone before the organizer users themselves are
        // deleted below).
        for (UUID orgId : List.of(organizationId, organization2Id)) {
            actionRepository.findByOrganizationId(orgId).forEach(a -> {
                attendanceRepository.deleteByActionIdIn(List.of(a.getId()));
                qrCheckInTokenRepository.deleteByActionIdIn(List.of(a.getId()));
                participationRepository.deleteByActionIdIn(List.of(a.getId()));
                actionRepository.deleteById(a.getId());
            });
        }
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

    /** A real, joinable action: PUBLISHED lifecycle, APPROVED moderation, future date
     * (outside the QR check-in window until {@link #openCheckInWindowNow} is called). */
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

    private void setLifecycleDirectly(UUID actionId, ActionLifecycleStatus status) {
        Action action = actionRepository.findById(actionId).orElseThrow();
        action.setLifecycleStatus(status);
        actionRepository.save(action);
    }

    /** Flips {@code startAt} to "now" — always called AFTER any join (join requires a
     * future {@code startAt}), so the QR check-in window (opens 30 min before start,
     * closes 180 min after) is guaranteed open immediately afterward. */
    private void openCheckInWindowNow(UUID actionId) {
        Action action = actionRepository.findById(actionId).orElseThrow();
        action.setStartAt(Instant.now());
        actionRepository.save(action);
    }

    private ResponseEntity<ParticipationResponse> join(String volunteerEmail, UUID actionId) {
        return restTemplate.exchange(
                "/api/v1/actions/" + actionId + "/participate",
                HttpMethod.POST,
                jsonRequest(null, bearer(volunteerEmail)),
                ParticipationResponse.class);
    }

    private ResponseEntity<ParticipationResponse> cancel(String volunteerEmail, UUID actionId) {
        return restTemplate.exchange(
                "/api/v1/actions/" + actionId + "/participate",
                HttpMethod.DELETE,
                jsonRequest(null, bearer(volunteerEmail)),
                ParticipationResponse.class);
    }

    private UUID confirmedParticipationId(String volunteerEmail, UUID actionId) {
        User volunteer = userRepository.findByEmail(volunteerEmail).orElseThrow();
        return participationRepository
                .findByUserIdAndActionIdAndStatus(volunteer.getId(), actionId, ParticipationStatus.CONFIRMED)
                .orElseThrow()
                .getId();
    }

    private ResponseEntity<QrSessionResponse> generateQrSession(String organizerEmail, UUID actionId) {
        return restTemplate.exchange(
                "/api/v1/organizer/actions/" + actionId + "/qr-token",
                HttpMethod.POST,
                jsonRequest(null, bearer(organizerEmail)),
                QrSessionResponse.class);
    }

    private ResponseEntity<AttendanceResponse> checkInByQr(String volunteerEmail, String token) {
        return restTemplate.exchange(
                "/api/v1/attendance/check-in/qr",
                HttpMethod.POST,
                jsonRequest(new QrCheckInRequest(token), bearer(volunteerEmail)),
                AttendanceResponse.class);
    }

    private ResponseEntity<ApiErrorResponse> checkInByQrExpectingError(String volunteerEmail, String token) {
        return restTemplate.exchange(
                "/api/v1/attendance/check-in/qr",
                HttpMethod.POST,
                jsonRequest(new QrCheckInRequest(token), bearer(volunteerEmail)),
                ApiErrorResponse.class);
    }

    private ResponseEntity<AttendanceResponse> checkInManually(String organizerEmail, UUID participationId) {
        return restTemplate.exchange(
                "/api/v1/attendance/check-in/manual",
                HttpMethod.POST,
                jsonRequest(new ManualCheckInRequest(participationId), bearer(organizerEmail)),
                AttendanceResponse.class);
    }

    private ResponseEntity<ApiErrorResponse> checkInManuallyExpectingError(String organizerEmail, UUID participationId) {
        return restTemplate.exchange(
                "/api/v1/attendance/check-in/manual",
                HttpMethod.POST,
                jsonRequest(new ManualCheckInRequest(participationId), bearer(organizerEmail)),
                ApiErrorResponse.class);
    }

    // ---------------------------------------------------------------------
    // QR check-in
    // ---------------------------------------------------------------------

    @Test
    void qrCheckInHappyPathCreatesAnAttendanceRow() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);
        openCheckInWindowNow(actionId);
        String token = generateQrSession(organizerEmail, actionId).getBody().token();

        ResponseEntity<AttendanceResponse> response = checkInByQr(volunteerEmail, token);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody().checkInMethod()).isEqualTo(CheckInMethod.QR);
        assertThat(response.getBody().actionId()).isEqualTo(actionId);
        assertThat(response.getBody().recordedByOrganizerId()).isNull();
        assertThat(attendanceRepository.findByParticipationId(confirmedParticipationId(volunteerEmail, actionId)))
                .isPresent();
    }

    @Test
    void qrCheckInRejectsAVolunteerWithACancelledParticipation() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);
        cancel(volunteerEmail, actionId);
        openCheckInWindowNow(actionId);
        String token = generateQrSession(organizerEmail, actionId).getBody().token();

        ResponseEntity<ApiErrorResponse> response = checkInByQrExpectingError(volunteerEmail, token);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().code()).isEqualTo("attendance.notConfirmed");
    }

    @Test
    void qrCheckInRejectsAGarbageToken() {
        ResponseEntity<ApiErrorResponse> response = checkInByQrExpectingError(volunteerEmail, "this-is-not-a-jwt");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().code()).isEqualTo("attendance.invalidToken");
    }

    @Test
    void regeneratingTheQrSessionInvalidatesThePreviousToken() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);
        openCheckInWindowNow(actionId);
        String oldToken = generateQrSession(organizerEmail, actionId).getBody().token();

        // Regenerate — always supersedes any previous session (ADR-6).
        generateQrSession(organizerEmail, actionId);

        ResponseEntity<ApiErrorResponse> response = checkInByQrExpectingError(volunteerEmail, oldToken);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().code()).isEqualTo("attendance.invalidToken");
    }

    @Test
    void scanningTheSameValidTokenTwiceForTheSameVolunteerIsRejectedTheSecondTime() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);
        openCheckInWindowNow(actionId);
        String token = generateQrSession(organizerEmail, actionId).getBody().token();

        ResponseEntity<AttendanceResponse> first = checkInByQr(volunteerEmail, token);
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<ApiErrorResponse> second = checkInByQrExpectingError(volunteerEmail, token);

        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(second.getBody().code()).isEqualTo("attendance.alreadyCheckedIn");
    }

    @Test
    void checkInIsRejectedWhenTheActionIsCancelled() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);
        UUID participationId = confirmedParticipationId(volunteerEmail, actionId);
        setLifecycleDirectly(actionId, ActionLifecycleStatus.CANCELLED);

        ResponseEntity<ApiErrorResponse> response = checkInManuallyExpectingError(organizerEmail, participationId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().code()).isEqualTo("attendance.actionNotJoinable");
    }

    @Test
    void validateTokenResolvesTheActionWithoutCheckingIn() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        String token = generateQrSession(organizerEmail, actionId).getBody().token();

        ResponseEntity<QrTokenValidationResponse> response = restTemplate.exchange(
                "/api/v1/attendance/validate-token",
                HttpMethod.POST,
                jsonRequest(new QrCheckInRequest(token), bearer(volunteerEmail)),
                QrTokenValidationResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().action().id()).isEqualTo(actionId);
        // Resolving the token must never itself perform a check-in.
        assertThat(attendanceRepository.findByActionId(actionId, PageRequest.of(0, 10)).getTotalElements()).isZero();
    }

    // ---------------------------------------------------------------------
    // Manual check-in
    // ---------------------------------------------------------------------

    @Test
    void manualCheckInHappyPath() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);
        UUID participationId = confirmedParticipationId(volunteerEmail, actionId);

        ResponseEntity<AttendanceResponse> response = checkInManually(organizerEmail, participationId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody().checkInMethod()).isEqualTo(CheckInMethod.MANUAL);
        assertThat(response.getBody().participationId()).isEqualTo(participationId);
        User organizer = userRepository.findByEmail(organizerEmail).orElseThrow();
        assertThat(response.getBody().recordedByOrganizerId()).isEqualTo(organizer.getId());
    }

    @Test
    void manualCheckInByADifferentOrganizerReturns404NotOwner() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);
        UUID participationId = confirmedParticipationId(volunteerEmail, actionId);

        ResponseEntity<ApiErrorResponse> response = checkInManuallyExpectingError(organizer2Email, participationId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().code()).isEqualTo("attendance.notOwner");
    }

    @Test
    void manualCheckInWithAnUnknownParticipationReturns404ParticipationNotFound() {
        ResponseEntity<ApiErrorResponse> response = checkInManuallyExpectingError(organizerEmail, UUID.randomUUID());

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().code()).isEqualTo("attendance.participationNotFound");
    }

    // ---------------------------------------------------------------------
    // Check-out
    // ---------------------------------------------------------------------

    @Test
    void checkOutHappyPathFlipsStatus() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);
        UUID participationId = confirmedParticipationId(volunteerEmail, actionId);
        UUID attendanceId = checkInManually(organizerEmail, participationId).getBody().id();

        ResponseEntity<AttendanceResponse> response = restTemplate.exchange(
                "/api/v1/attendance/" + attendanceId + "/check-out",
                HttpMethod.POST,
                jsonRequest(null, bearer(organizerEmail)),
                AttendanceResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().status()).isEqualTo(AttendanceStatus.CHECKED_OUT);
        assertThat(response.getBody().checkedOutAt()).isNotNull();
    }

    @Test
    void checkingOutTwiceReturns409NotCheckedIn() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);
        UUID participationId = confirmedParticipationId(volunteerEmail, actionId);
        UUID attendanceId = checkInManually(organizerEmail, participationId).getBody().id();
        restTemplate.exchange(
                "/api/v1/attendance/" + attendanceId + "/check-out",
                HttpMethod.POST,
                jsonRequest(null, bearer(organizerEmail)),
                AttendanceResponse.class);

        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/attendance/" + attendanceId + "/check-out",
                HttpMethod.POST,
                jsonRequest(null, bearer(organizerEmail)),
                ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().code()).isEqualTo("attendance.notCheckedIn");
    }

    @Test
    void checkOutByADifferentOrganizerReturns404NotOwner() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);
        UUID participationId = confirmedParticipationId(volunteerEmail, actionId);
        UUID attendanceId = checkInManually(organizerEmail, participationId).getBody().id();

        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/attendance/" + attendanceId + "/check-out",
                HttpMethod.POST,
                jsonRequest(null, bearer(organizer2Email)),
                ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().code()).isEqualTo("attendance.notOwner");
    }

    // ---------------------------------------------------------------------
    // Visibility: /me, organizer attendance list, active QR session
    // ---------------------------------------------------------------------

    @Test
    void myAttendanceReturnsTheVolunteersOwnHistory() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);
        UUID participationId = confirmedParticipationId(volunteerEmail, actionId);
        checkInManually(organizerEmail, participationId);

        ResponseEntity<PageResponse<AttendanceResponse>> response = restTemplate.exchange(
                "/api/v1/attendance/me", HttpMethod.GET, jsonRequest(null, bearer(volunteerEmail)),
                new ParameterizedTypeReference<>() {});

        assertThat(response.getBody().content()).hasSize(1);
        assertThat(response.getBody().content().get(0).participationId()).isEqualTo(participationId);
        // Own view never sees who recorded a manual check-in on their behalf.
        assertThat(response.getBody().content().get(0).recordedByOrganizerId()).isNull();
    }

    @Test
    void organizerCanListRealAttendanceForTheirOwnAction() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);
        UUID participationId = confirmedParticipationId(volunteerEmail, actionId);
        checkInManually(organizerEmail, participationId);

        ResponseEntity<PageResponse<AttendanceResponse>> response = restTemplate.exchange(
                "/api/v1/organizer/actions/" + actionId + "/attendance",
                HttpMethod.GET,
                jsonRequest(null, bearer(organizerEmail)),
                new ParameterizedTypeReference<>() {});

        assertThat(response.getBody().content()).hasSize(1);
        User organizer = userRepository.findByEmail(organizerEmail).orElseThrow();
        assertThat(response.getBody().content().get(0).recordedByOrganizerId()).isEqualTo(organizer.getId());
    }

    @Test
    void anotherOrganizersActionAttendanceReturns404NotOwner() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);

        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/organizer/actions/" + actionId + "/attendance",
                HttpMethod.GET,
                jsonRequest(null, bearer(organizer2Email)),
                ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().code()).isEqualTo("attendance.notOwner");
    }

    /** Intentional, documented behavior — the signed JWT is never persisted, so GET
     * can never resolve a previously-issued session, even immediately after a
     * successful generate call. Not a bug; see {@code AttendanceServiceImpl
     * .getActiveQrSession}'s own Javadoc. */
    @Test
    void gettingTheActiveQrSessionAlwaysReturns404EvenRightAfterGenerating() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        ResponseEntity<QrSessionResponse> generateResponse = generateQrSession(organizerEmail, actionId);
        assertThat(generateResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<ApiErrorResponse> response = restTemplate.exchange(
                "/api/v1/organizer/actions/" + actionId + "/qr-token",
                HttpMethod.GET,
                jsonRequest(null, bearer(organizerEmail)),
                ApiErrorResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().code()).isEqualTo("attendance.qrSessionNotFound");
    }

    // ---------------------------------------------------------------------
    // My Actions / organizer participants embed attendance
    // ---------------------------------------------------------------------

    @Test
    void myActionsEmbedsAttendanceOnlyOnceCheckedIn() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);

        ResponseEntity<PageResponse<MyActionResponse>> beforeResponse = restTemplate.exchange(
                "/api/v1/participations/me", HttpMethod.GET, jsonRequest(null, bearer(volunteerEmail)),
                new ParameterizedTypeReference<>() {});
        assertThat(beforeResponse.getBody().content()).hasSize(1);
        assertThat(beforeResponse.getBody().content().get(0).attendance()).isNull();

        UUID participationId = confirmedParticipationId(volunteerEmail, actionId);
        checkInManually(organizerEmail, participationId);

        ResponseEntity<PageResponse<MyActionResponse>> afterResponse = restTemplate.exchange(
                "/api/v1/participations/me", HttpMethod.GET, jsonRequest(null, bearer(volunteerEmail)),
                new ParameterizedTypeReference<>() {});
        MyActionResponse entry = afterResponse.getBody().content().get(0);
        assertThat(entry.attendance()).isNotNull();
        assertThat(entry.attendance().status()).isEqualTo(AttendanceStatus.CHECKED_IN);
        assertThat(entry.attendance().checkedInAt()).isNotNull();
        // Volunteer's own "My Actions" view never sees who recorded the check-in.
        assertThat(entry.attendance().recordedByOrganizerId()).isNull();
    }

    @Test
    void organizerParticipantsEmbedsAttendanceOnlyOnceCheckedIn() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);

        ResponseEntity<PageResponse<OrganizerParticipantResponse>> beforeResponse = restTemplate.exchange(
                "/api/v1/organizer/actions/" + actionId + "/participants",
                HttpMethod.GET,
                jsonRequest(null, bearer(organizerEmail)),
                new ParameterizedTypeReference<>() {});
        assertThat(beforeResponse.getBody().content()).hasSize(1);
        assertThat(beforeResponse.getBody().content().get(0).attendance()).isNull();

        UUID participationId = confirmedParticipationId(volunteerEmail, actionId);
        checkInManually(organizerEmail, participationId);

        ResponseEntity<PageResponse<OrganizerParticipantResponse>> afterResponse = restTemplate.exchange(
                "/api/v1/organizer/actions/" + actionId + "/participants",
                HttpMethod.GET,
                jsonRequest(null, bearer(organizerEmail)),
                new ParameterizedTypeReference<>() {});
        OrganizerParticipantResponse entry = afterResponse.getBody().content().get(0);
        assertThat(entry.attendance()).isNotNull();
        assertThat(entry.attendance().status()).isEqualTo(AttendanceStatus.CHECKED_IN);
        // Owning organizer's view DOES see who recorded the check-in.
        User organizer = userRepository.findByEmail(organizerEmail).orElseThrow();
        assertThat(entry.attendance().recordedByOrganizerId()).isEqualTo(organizer.getId());
    }

    // ---------------------------------------------------------------------
    // Concurrency
    // ---------------------------------------------------------------------

    @Test
    void concurrentManualCheckInsForTheSameParticipationOnlyOneSucceeds() throws InterruptedException {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, actionId);
        UUID participationId = confirmedParticipationId(volunteerEmail, actionId);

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

        // Deserialize as String, not AttendanceResponse - the losing thread's body is
        // an ApiErrorResponse; only the raw HTTP status code matters here (same
        // technique ParticipationIntegrationTest's own concurrency test already uses).
        Runnable attemptCheckIn = () -> {
            attempt.run();
            HttpStatusCode status = restTemplate
                    .exchange(
                            "/api/v1/attendance/check-in/manual",
                            HttpMethod.POST,
                            jsonRequest(new ManualCheckInRequest(participationId), bearer(organizerEmail)),
                            String.class)
                    .getStatusCode();
            if (status.equals(HttpStatus.CREATED)) successCount.incrementAndGet();
            else conflictCount.incrementAndGet();
        };

        var future1 = pool.submit(attemptCheckIn);
        var future2 = pool.submit(attemptCheckIn);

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
        assertThat(attendanceRepository.findByActionId(actionId, PageRequest.of(0, 10)).getTotalElements())
                .isEqualTo(1);
    }

    // ---------------------------------------------------------------------
    // Organizer demotion cascade
    // ---------------------------------------------------------------------

    @Test
    void demotionDeletesAttendanceAndQrTokensForOwnedActionsButPreservesUnrelatedVolunteersAttendance() {
        UUID ownedActionId = approvedJoinableAction(organizerEmail, 10);
        join(volunteerEmail, ownedActionId);
        generateQrSession(organizerEmail, ownedActionId);
        UUID participationId = confirmedParticipationId(volunteerEmail, ownedActionId);
        checkInManually(organizerEmail, participationId);

        assertThat(attendanceRepository.findByParticipationId(participationId)).isPresent();
        assertThat(qrCheckInTokenRepository.findById(ownedActionId)).isPresent();

        // A volunteer with attendance history in a DIFFERENT organization's action -
        // this must survive the demotion below completely untouched.
        UUID otherOrgActionId = approvedJoinableAction(organizer2Email, 10);
        join(volunteer2Email, otherOrgActionId);
        generateQrSession(organizer2Email, otherOrgActionId);
        UUID otherParticipationId = confirmedParticipationId(volunteer2Email, otherOrgActionId);
        checkInManually(organizer2Email, otherParticipationId);
        assertThat(attendanceRepository.findByParticipationId(otherParticipationId)).isPresent();

        ResponseEntity<OrganizerDemotionResponse> demoteResponse = restTemplate.exchange(
                "/api/v1/admin/organizations/" + organizationId + "/demote",
                HttpMethod.POST,
                jsonRequest(null, bearer(adminEmail)),
                OrganizerDemotionResponse.class);

        assertThat(demoteResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(organizationRepository.findById(organizationId)).isEmpty();
        assertThat(attendanceRepository.findByParticipationId(participationId)).isEmpty();
        assertThat(qrCheckInTokenRepository.findById(ownedActionId)).isEmpty();

        // Unrelated volunteer's attendance in organization2's action must remain
        // completely untouched.
        assertThat(attendanceRepository.findByParticipationId(otherParticipationId)).isPresent();
        assertThat(qrCheckInTokenRepository.findById(otherOrgActionId)).isPresent();
    }

    // ---------------------------------------------------------------------
    // Authentication
    // ---------------------------------------------------------------------

    @Test
    void everyAttendanceEndpointRejectsAnUnauthenticatedCaller() {
        UUID actionId = approvedJoinableAction(organizerEmail, 10);
        HttpHeaders noAuth = new HttpHeaders();

        assertThat(restTemplate
                        .exchange(
                                "/api/v1/attendance/check-in/qr",
                                HttpMethod.POST,
                                jsonRequest(new QrCheckInRequest("token"), noAuth),
                                ApiErrorResponse.class)
                        .getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        assertThat(restTemplate
                        .exchange(
                                "/api/v1/attendance/check-in/manual",
                                HttpMethod.POST,
                                jsonRequest(new ManualCheckInRequest(UUID.randomUUID()), noAuth),
                                ApiErrorResponse.class)
                        .getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        assertThat(restTemplate
                        .exchange(
                                "/api/v1/attendance/" + UUID.randomUUID() + "/check-out",
                                HttpMethod.POST,
                                jsonRequest(null, noAuth),
                                ApiErrorResponse.class)
                        .getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        assertThat(restTemplate
                        .exchange(
                                "/api/v1/attendance/validate-token",
                                HttpMethod.POST,
                                jsonRequest(new QrCheckInRequest("token"), noAuth),
                                ApiErrorResponse.class)
                        .getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        assertThat(restTemplate
                        .exchange("/api/v1/attendance/me", HttpMethod.GET, jsonRequest(null, noAuth), ApiErrorResponse.class)
                        .getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        assertThat(restTemplate
                        .exchange(
                                "/api/v1/organizer/actions/" + actionId + "/qr-token",
                                HttpMethod.POST,
                                jsonRequest(null, noAuth),
                                ApiErrorResponse.class)
                        .getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        assertThat(restTemplate
                        .exchange(
                                "/api/v1/organizer/actions/" + actionId + "/qr-token",
                                HttpMethod.GET,
                                jsonRequest(null, noAuth),
                                ApiErrorResponse.class)
                        .getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        assertThat(restTemplate
                        .exchange(
                                "/api/v1/organizer/actions/" + actionId + "/attendance",
                                HttpMethod.GET,
                                jsonRequest(null, noAuth),
                                ApiErrorResponse.class)
                        .getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
