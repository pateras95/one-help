package com.onehelp.backend.reports.repository;

import com.onehelp.backend.reports.entity.ActionReport;
import com.onehelp.backend.reports.entity.ReportStatus;
import java.util.Collection;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActionReportRepository extends JpaRepository<ActionReport, UUID> {

    boolean existsByReporterUserIdAndActionIdAndStatusIn(UUID reporterUserId, UUID actionId, Collection<ReportStatus> statuses);

    Page<ActionReport> findByStatus(ReportStatus status, Pageable pageable);

    long countByStatus(ReportStatus status);
}
