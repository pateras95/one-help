-- Attendance & QR check-in (docs/backend-architecture/database-schema.md § attendance,
-- § qr_check_in_tokens, ADR-6, ADR-11, ADR-15). Attendance is a volunteer's actual
-- presence at an action — distinct from `participations`, which only records who
-- joined. At most one `attendance` row ever exists per participation.
--
-- `attendance`'s FKs to `participations`/`actions`/`users` CAN safely use
-- `ON DELETE CASCADE` here (unlike `participations`' own outgoing FKs in
-- V4__participations_schema.sql) because `attendance` itself has no `STORED`
-- generated column — the MySQL 8 InnoDB restriction that forced V4's FKs to omit
-- cascade only applies to FKs on the columns a generated column is computed from,
-- which is not the case for any column here. Verified empirically against a real
-- MySQL 8.0.46 instance as part of this migration.
--
-- `fk_attendance_recorded_by` uses `ON DELETE RESTRICT`, NOT `ON DELETE SET NULL`,
-- for a different, unrelated MySQL 8 restriction verified empirically here: a column
-- referenced by a `CHECK` constraint cannot also carry a `SET NULL`/`SET DEFAULT`
-- referential action ("needed in a foreign key constraint... referential action" —
-- MySQL cannot guarantee the CHECK still holds after such a cascade without
-- re-validating it). RESTRICT is not a real-world limitation here: users are never
-- hard-deleted anywhere in this application (see V1's own header comment).
--
-- `qr_check_in_tokens` is the server-side "current token pointer" for one action
-- (ADR-6) — NOT the signed JWT itself (never persisted) and NOT a history table: at
-- most one row per action, always upserted on regenerate. `token_id` matches the
-- currently-valid JWT's `jti` claim, which is what makes regenerating a QR code
-- invalidate the previous one even before it expires. No `version` column — an
-- upsert always fully replaces the row, so there is nothing to optimistically lock.

CREATE TABLE attendance (
    id                        CHAR(36)     NOT NULL,
    participation_id          CHAR(36)     NOT NULL,
    action_id                 CHAR(36)     NOT NULL,
    user_id                   CHAR(36)     NOT NULL,
    status                    VARCHAR(20)  NOT NULL DEFAULT 'CHECKED_IN',
    checked_in_at             DATETIME(6)  NOT NULL,
    checked_out_at            DATETIME(6)  NULL,
    check_in_method           VARCHAR(10)  NOT NULL,
    recorded_by_organizer_id  CHAR(36)     NULL,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    version       BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_attendance_participation UNIQUE (participation_id),
    CONSTRAINT fk_attendance_participation
        FOREIGN KEY (participation_id) REFERENCES participations (id) ON DELETE CASCADE,
    CONSTRAINT fk_attendance_action
        FOREIGN KEY (action_id) REFERENCES actions (id) ON DELETE CASCADE,
    CONSTRAINT fk_attendance_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_attendance_recorded_by
        FOREIGN KEY (recorded_by_organizer_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_attendance_status
        CHECK (status IN ('CHECKED_IN', 'CHECKED_OUT')),
    CONSTRAINT chk_attendance_check_in_method
        CHECK (check_in_method IN ('QR', 'MANUAL')),
    CONSTRAINT chk_attendance_checked_out_at_required
        CHECK (status <> 'CHECKED_OUT' OR checked_out_at IS NOT NULL),
    CONSTRAINT chk_attendance_recorded_by_matches_method
        CHECK ((check_in_method = 'MANUAL') = (recorded_by_organizer_id IS NOT NULL))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX ix_attendance_action_id ON attendance (action_id);
CREATE INDEX ix_attendance_user_id ON attendance (user_id);

CREATE TABLE qr_check_in_tokens (
    action_id                CHAR(36)     NOT NULL,
    token_id                 CHAR(36)     NOT NULL,
    issued_at                DATETIME(6)  NOT NULL,
    expires_at               DATETIME(6)  NOT NULL,
    issued_by_organizer_id   CHAR(36)     NOT NULL,
    PRIMARY KEY (action_id),
    CONSTRAINT fk_qr_check_in_tokens_action
        FOREIGN KEY (action_id) REFERENCES actions (id) ON DELETE CASCADE,
    CONSTRAINT fk_qr_check_in_tokens_organizer
        FOREIGN KEY (issued_by_organizer_id) REFERENCES users (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
