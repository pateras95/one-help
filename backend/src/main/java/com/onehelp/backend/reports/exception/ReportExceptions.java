package com.onehelp.backend.reports.exception;

import com.onehelp.backend.common.exception.DomainException;
import org.springframework.http.HttpStatus;

/** Error codes for the reports domain. */
public final class ReportExceptions {

    private ReportExceptions() {}

    /** {@code report.actionNotFound}, 404. */
    public static class ActionNotFound extends DomainException {
        public ActionNotFound() {
            super("report.actionNotFound", HttpStatus.NOT_FOUND, "Action not found.");
        }
    }

    /** {@code report.notFound}, 404. */
    public static class NotFound extends DomainException {
        public NotFound() {
            super("report.notFound", HttpStatus.NOT_FOUND, "Report not found.");
        }
    }

    /** {@code report.cannotReportOwnAction}, 409. */
    public static class CannotReportOwnAction extends DomainException {
        public CannotReportOwnAction() {
            super("report.cannotReportOwnAction", HttpStatus.CONFLICT, "You cannot report your own action.");
        }
    }

    /** {@code report.duplicateOpenReport}, 409. */
    public static class DuplicateOpenReport extends DomainException {
        public DuplicateOpenReport() {
            super("report.duplicateOpenReport", HttpStatus.CONFLICT, "You already have an open report for this action.");
        }
    }

    /** {@code report.invalidTransition}, 409. */
    public static class InvalidTransition extends DomainException {
        public InvalidTransition() {
            super("report.invalidTransition", HttpStatus.CONFLICT, "This report status change is not allowed.");
        }
    }
}
