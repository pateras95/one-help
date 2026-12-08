package com.onehelp.backend.reports.service;

import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.repository.ActionRepository;
import com.onehelp.backend.activity.service.ActivityLogService;
import com.onehelp.backend.common.web.PageResponse;
import com.onehelp.backend.organizations.entity.Organization;
import com.onehelp.backend.organizations.repository.OrganizationRepository;
import com.onehelp.backend.reports.dto.CreateReportRequest;
import com.onehelp.backend.reports.dto.ReportResponse;
import com.onehelp.backend.reports.dto.UpdateReportStatusRequest;
import com.onehelp.backend.reports.entity.ActionReport;
import com.onehelp.backend.reports.entity.ReportStatus;
import com.onehelp.backend.reports.exception.ReportExceptions;
import com.onehelp.backend.reports.repository.ActionReportRepository;
import com.onehelp.backend.users.entity.User;
import com.onehelp.backend.users.repository.UserRepository;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReportService {

    private final ActionReportRepository reportRepository;
    private final ActionRepository actionRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final ActivityLogService activityLogService;

    public ReportService(
            ActionReportRepository reportRepository,
            ActionRepository actionRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            ActivityLogService activityLogService) {
        this.reportRepository = reportRepository;
        this.actionRepository = actionRepository;
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.activityLogService = activityLogService;
    }

    public ReportResponse create(UUID reporterId, UUID actionId, CreateReportRequest request) {
        Action action = actionRepository.findById(actionId).orElseThrow(ReportExceptions.ActionNotFound::new);
        Organization org = organizationRepository.findById(action.getOrganizationId()).orElse(null);
        if (org != null && org.getOrganizerUserId().equals(reporterId)) {
            throw new ReportExceptions.CannotReportOwnAction();
        }
        if (reportRepository.existsByReporterUserIdAndActionIdAndStatusIn(
                reporterId, actionId, EnumSet.of(ReportStatus.OPEN, ReportStatus.INVESTIGATING))) {
            throw new ReportExceptions.DuplicateOpenReport();
        }
        String description =
                request.description() == null || request.description().isBlank() ? null : request.description().trim();
        ActionReport saved = reportRepository.save(new ActionReport(actionId, reporterId, request.reason(), description));
        return toResponse(saved, action, userRepository.findById(reporterId).orElse(null));
    }

    @Transactional(readOnly = true)
    public PageResponse<ReportResponse> list(ReportStatus status, Pageable pageable) {
        var page = status == null ? reportRepository.findAll(pageable) : reportRepository.findByStatus(status, pageable);
        return PageResponse.of(page.map(report -> toResponse(
                report,
                actionRepository.findById(report.getActionId()).orElse(null),
                userRepository.findById(report.getReporterUserId()).orElse(null))));
    }

    @Transactional(readOnly = true)
    public long openCount() {
        return reportRepository.countByStatus(ReportStatus.OPEN) + reportRepository.countByStatus(ReportStatus.INVESTIGATING);
    }

    public ReportResponse updateStatus(UUID adminId, UUID reportId, UpdateReportStatusRequest request) {
        ActionReport report = reportRepository.findById(reportId).orElseThrow(ReportExceptions.NotFound::new);
        ReportStatus from = report.getStatus();
        ReportStatus to = request.status();
        if (!from.canTransitionTo(to)) {
            throw new ReportExceptions.InvalidTransition();
        }
        report.setStatus(to);
        boolean resolution = to == ReportStatus.RESOLVED || to == ReportStatus.DISMISSED;
        report.setResolvedBy(resolution ? adminId : null);
        report.setResolvedAt(resolution ? Instant.now() : null);
        report.setResolutionNote(
                resolution && request.note() != null && !request.note().isBlank() ? request.note().trim() : null);

        activityLogService.record(
                adminId,
                "REPORT_STATUS_CHANGED",
                "REPORT",
                reportId,
                Map.of("fromStatus", from.name().toLowerCase(), "toStatus", to.name().toLowerCase()));

        return toResponse(
                report,
                actionRepository.findById(report.getActionId()).orElse(null),
                userRepository.findById(report.getReporterUserId()).orElse(null));
    }

    private ReportResponse toResponse(ActionReport r, Action action, User reporter) {
        return new ReportResponse(
                r.getId(),
                r.getActionId(),
                action == null ? null : action.getTitleEl(),
                action == null ? null : action.getTitleEn(),
                r.getReporterUserId(),
                reporter == null ? null : (reporter.getFirstName() + " " + reporter.getLastName()).trim(),
                r.getReason(),
                r.getDescription(),
                r.getStatus(),
                r.getResolvedBy(),
                r.getResolvedAt(),
                r.getResolutionNote(),
                r.getCreatedAt());
    }
}
