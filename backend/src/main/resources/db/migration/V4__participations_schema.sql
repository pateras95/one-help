-- Participation (docs/backend-architecture/database-schema.md § participations,
-- ADR-5, ADR-10, ADR-15/ADR-17). A volunteer's relationship to a single Action —
-- its own aggregate root, not a child of `actions`. Only `CONFIRMED`/`CANCELLED`
-- statuses exist; rejoining after a cancellation always inserts a brand-new row so
-- history is preserved (no `CANCELLED -> CONFIRMED` transition).
--
-- The generated `active_confirmation_key` column and its unique index are declared
-- directly in this CREATE TABLE (not added afterward via ALTER TABLE) — MySQL 8's
-- InnoDB fails an ALTER TABLE that adds a STORED generated column together with an
-- index on a table that already has foreign keys ("Cannot add foreign key
-- constraint", error 1215), so it must be part of the initial table definition.
--
-- Both FKs below deliberately omit `ON DELETE CASCADE` (unlike most other FKs in
-- this schema) for the same reason: InnoDB refuses ANY `ON DELETE CASCADE`/`SET
-- NULL` foreign key whose column is a base column of a STORED generated column
-- ("Cannot add foreign key constraint", verified empirically against MySQL 8.0.46 —
-- `active_confirmation_key` is generated from both `user_id` and `action_id`, so
-- neither FK can cascade). This is not a gap in practice: the one place a parent row
-- is ever deleted (`OrganizerDemotionServiceImpl.demote()`) already explicitly
-- deletes the affected `participations` rows first, before deleting the actions —
-- the FK is a plain integrity guard, not the deletion mechanism. Users are never
-- hard-deleted anywhere in this application.
--
-- Attendance/QR/Reports tables are NOT created here — out of scope for this phase.

CREATE TABLE participations (
    id                       CHAR(36)     NOT NULL,
    user_id                  CHAR(36)     NOT NULL,
    action_id                CHAR(36)     NOT NULL,
    status                   VARCHAR(20)  NOT NULL DEFAULT 'CONFIRMED',
    joined_at                DATETIME(6)  NOT NULL,
    cancelled_at             DATETIME(6)  NULL,
    -- MySQL has no PostgreSQL-style partial/filtered unique index, so this generated
    -- column stands in for "unique only while CONFIRMED": non-confirmed rows generate
    -- NULL, and MySQL's UNIQUE index permits any number of NULLs.
    active_confirmation_key  CHAR(73)
        GENERATED ALWAYS AS (
            CASE WHEN status = 'CONFIRMED' THEN CONCAT(user_id, ':', action_id) ELSE NULL END
        ) STORED,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    version       BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_participations_active_confirmation UNIQUE (active_confirmation_key),
    CONSTRAINT fk_participations_user
        FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_participations_action
        FOREIGN KEY (action_id) REFERENCES actions (id),
    CONSTRAINT chk_participations_status
        CHECK (status IN ('CONFIRMED', 'CANCELLED')),
    CONSTRAINT chk_participations_cancelled_at_required
        CHECK (status <> 'CANCELLED' OR cancelled_at IS NOT NULL)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Doubles as the basis for the live `registeredCount` computation (ADR-5).
CREATE INDEX ix_participations_action_id ON participations (action_id);
CREATE INDEX ix_participations_user_id ON participations (user_id);
