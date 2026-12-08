-- Reports (volunteer-filed problem reports about an action), the admin activity
-- log, and in-app notifications. Replaces the frontend's localStorage mocks for
-- Reports / Admin Activity, and adds notifications (new).

CREATE TABLE action_reports (
    id                CHAR(36)      NOT NULL,
    action_id         CHAR(36)      NOT NULL,
    reporter_user_id  CHAR(36)      NOT NULL,
    reason            VARCHAR(40)   NOT NULL,
    description       VARCHAR(2000) NULL,
    status            VARCHAR(20)   NOT NULL DEFAULT 'OPEN',
    resolved_by       CHAR(36)      NULL,
    resolved_at       DATETIME(6)   NULL,
    resolution_note   VARCHAR(1000) NULL,
    created_at        DATETIME(6)   NOT NULL,
    updated_at        DATETIME(6)   NOT NULL,
    version           BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT fk_reports_action FOREIGN KEY (action_id) REFERENCES actions (id) ON DELETE CASCADE,
    CONSTRAINT fk_reports_reporter FOREIGN KEY (reporter_user_id) REFERENCES users (id),
    CONSTRAINT fk_reports_resolved_by FOREIGN KEY (resolved_by) REFERENCES users (id),
    CONSTRAINT chk_reports_reason CHECK (reason IN
        ('INCORRECT_INFORMATION', 'UNSAFE_OR_INAPPROPRIATE', 'SUSPICIOUS_ORGANIZATION', 'ACTION_NO_LONGER_EXISTS', 'OTHER')),
    CONSTRAINT chk_reports_status CHECK (status IN ('OPEN', 'INVESTIGATING', 'RESOLVED', 'DISMISSED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX ix_reports_status ON action_reports (status);
CREATE INDEX ix_reports_action_id ON action_reports (action_id);
CREATE INDEX ix_reports_reporter ON action_reports (reporter_user_id, action_id, status);

CREATE TABLE admin_activity_log (
    id             CHAR(36)     NOT NULL,
    actor_user_id  CHAR(36)     NOT NULL,
    action_type    VARCHAR(50)  NOT NULL,
    target_type    VARCHAR(20)  NOT NULL,
    target_id      CHAR(36)     NULL,
    metadata_json  TEXT         NULL,
    created_at     DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_activity_actor FOREIGN KEY (actor_user_id) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX ix_activity_created_at ON admin_activity_log (created_at);

CREATE TABLE notifications (
    id           CHAR(36)     NOT NULL,
    user_id      CHAR(36)     NOT NULL,
    type         VARCHAR(50)  NOT NULL,
    params_json  TEXT         NULL,
    link         VARCHAR(255) NULL,
    read_at      DATETIME(6)  NULL,
    created_at   DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX ix_notifications_user ON notifications (user_id, created_at);
