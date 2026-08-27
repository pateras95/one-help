package com.onehelp.backend.attendance.entity;

/**
 * Only two statuses exist (domain-model-and-state-machines.md § AttendanceStatus).
 * {@code NOT_CHECKED_IN} is never persisted — it is implied by the absence of an
 * {@link Attendance} row for a given participation. {@code CHECKED_OUT} is terminal;
 * there is no re-entry back to {@code CHECKED_IN}.
 */
public enum AttendanceStatus {
    CHECKED_IN,
    CHECKED_OUT
}
