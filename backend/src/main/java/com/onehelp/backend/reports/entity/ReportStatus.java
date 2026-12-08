package com.onehelp.backend.reports.entity;

public enum ReportStatus {
    OPEN,
    INVESTIGATING,
    RESOLVED,
    DISMISSED;

    public boolean canTransitionTo(ReportStatus to) {
        return switch (this) {
            case OPEN -> to == INVESTIGATING || to == RESOLVED || to == DISMISSED;
            case INVESTIGATING -> to == RESOLVED || to == DISMISSED || to == OPEN;
            case RESOLVED, DISMISSED -> to == INVESTIGATING;
        };
    }
}
