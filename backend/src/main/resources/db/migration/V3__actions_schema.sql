-- Actions and action moderation (docs/backend-architecture/database-schema.md
-- § actions, § action_moderation, § action_moderation_history, ADR-4/ADR-5/ADR-7/
-- ADR-9/ADR-13). Every action belongs to exactly one organization
-- (`organization_id`, never `organizer_id` — a deliberate correction versus the
-- mock, matching ADR-4's organization-centric model). No `registered_count` column
-- exists (ADR-5 — always computed live from `participations` once that table
-- exists; always 0 until then, see docs/backend-discovery/api-actions.md § Capacity).
--
-- Participation, Attendance, QR, and Reports tables are NOT created here — out of
-- scope for this phase.

CREATE TABLE actions (
    id                     CHAR(36)     NOT NULL,
    organization_id        CHAR(36)     NOT NULL,
    category               VARCHAR(20)  NOT NULL,
    title_el               VARCHAR(200) NOT NULL,
    title_en               VARCHAR(200) NOT NULL,
    description_el         TEXT         NOT NULL,
    description_en         TEXT         NOT NULL,
    location_name_el       VARCHAR(200) NOT NULL,
    location_name_en       VARCHAR(200) NOT NULL,
    municipality_el        VARCHAR(120) NOT NULL,
    municipality_en        VARCHAR(120) NOT NULL,
    latitude               DOUBLE       NULL,
    longitude              DOUBLE       NULL,
    start_at               DATETIME(6)  NOT NULL,
    end_at                 DATETIME(6)  NULL,
    timezone               VARCHAR(50)  NOT NULL DEFAULT 'Europe/Athens',
    capacity               INT          NOT NULL,
    urgency                VARCHAR(10)  NOT NULL DEFAULT 'NORMAL',
    required_equipment_el  JSON         NOT NULL,
    required_equipment_en  JSON         NOT NULL,
    lifecycle_status       VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    created_at             DATETIME(6)  NOT NULL,
    updated_at             DATETIME(6)  NOT NULL,
    version                BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT fk_actions_organization
        FOREIGN KEY (organization_id) REFERENCES organizations (id) ON DELETE CASCADE,
    CONSTRAINT chk_actions_category
        CHECK (category IN ('EMERGENCY', 'HEALTH', 'ENVIRONMENT', 'SOCIAL', 'ANIMALS')),
    CONSTRAINT chk_actions_urgency
        CHECK (urgency IN ('NORMAL', 'HIGH', 'URGENT')),
    CONSTRAINT chk_actions_lifecycle_status
        CHECK (lifecycle_status IN ('DRAFT', 'PUBLISHED', 'CLOSED', 'CANCELLED')),
    CONSTRAINT chk_actions_capacity
        CHECK (capacity > 0),
    CONSTRAINT chk_actions_latitude
        CHECK (latitude IS NULL OR (latitude BETWEEN -90 AND 90)),
    CONSTRAINT chk_actions_longitude
        CHECK (longitude IS NULL OR (longitude BETWEEN -180 AND 180)),
    CONSTRAINT chk_actions_coordinates_both_or_neither
        CHECK ((latitude IS NULL) = (longitude IS NULL))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX ix_actions_organization_id ON actions (organization_id);
CREATE INDEX ix_actions_lifecycle_status ON actions (lifecycle_status);
CREATE INDEX ix_actions_category ON actions (category);
CREATE INDEX ix_actions_start_at ON actions (start_at);

-- 1:1 child of actions (ADR-7) — created eagerly at action-creation time, always
-- PENDING_REVIEW for an organizer-created action.
CREATE TABLE action_moderation (
    action_id     CHAR(36)     NOT NULL,
    status        VARCHAR(20)  NOT NULL DEFAULT 'PENDING_REVIEW',
    reason        TEXT         NULL,
    reviewed_at   DATETIME(6)  NULL,
    reviewed_by   CHAR(36)     NULL,
    updated_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (action_id),
    CONSTRAINT fk_action_moderation_action
        FOREIGN KEY (action_id) REFERENCES actions (id) ON DELETE CASCADE,
    CONSTRAINT fk_action_moderation_reviewed_by
        FOREIGN KEY (reviewed_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_action_moderation_status
        CHECK (status IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED', 'HIDDEN')),
    CONSTRAINT chk_action_moderation_reason_required
        CHECK (status <> 'REJECTED' OR reason IS NOT NULL)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX ix_action_moderation_status ON action_moderation (status);

-- Append-only audit trail of every moderation transition.
CREATE TABLE action_moderation_history (
    id            CHAR(36)     NOT NULL,
    action_id     CHAR(36)     NOT NULL,
    from_status   VARCHAR(20)  NOT NULL,
    to_status     VARCHAR(20)  NOT NULL,
    reason        TEXT         NULL,
    changed_by    CHAR(36)     NOT NULL,
    changed_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_action_moderation_history_action
        FOREIGN KEY (action_id) REFERENCES actions (id) ON DELETE CASCADE,
    CONSTRAINT fk_action_moderation_history_changed_by
        FOREIGN KEY (changed_by) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_action_moderation_history_from_status
        CHECK (from_status IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED', 'HIDDEN')),
    CONSTRAINT chk_action_moderation_history_to_status
        CHECK (to_status IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED', 'HIDDEN'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX ix_action_moderation_history_action_id ON action_moderation_history (action_id);

-- The single authoritative public-visibility policy (ADR-13) — every public/organizer/
-- admin read of "is this action publicly visible" queries this view via
-- ActionRepository's PublicActionView projection; no controller re-derives the boolean.
CREATE VIEW v_public_actions AS
SELECT a.*
FROM actions a
JOIN action_moderation am ON am.action_id = a.id
JOIN organizations o ON o.id = a.organization_id
WHERE a.lifecycle_status IN ('PUBLISHED', 'CLOSED')
  AND am.status = 'APPROVED'
  AND o.status = 'APPROVED';
