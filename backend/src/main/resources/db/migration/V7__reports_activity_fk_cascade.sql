-- Users are never hard-deleted by the application, but when one is removed (admin tooling,
-- test cleanup) their own activity-log rows and reports must go with them rather than block
-- the delete — the same policy `attendance` already uses. A report's resolver is simply
-- forgotten (SET NULL).
-- MySQL cannot drop and re-add a foreign key of the same name in one ALTER (error 1826),
-- so each is dropped first and re-created in a second statement.
ALTER TABLE admin_activity_log DROP FOREIGN KEY fk_activity_actor;
ALTER TABLE admin_activity_log
    ADD CONSTRAINT fk_activity_actor FOREIGN KEY (actor_user_id) REFERENCES users (id) ON DELETE CASCADE;

ALTER TABLE action_reports DROP FOREIGN KEY fk_reports_reporter;
ALTER TABLE action_reports DROP FOREIGN KEY fk_reports_resolved_by;
ALTER TABLE action_reports
    ADD CONSTRAINT fk_reports_reporter FOREIGN KEY (reporter_user_id) REFERENCES users (id) ON DELETE CASCADE,
    ADD CONSTRAINT fk_reports_resolved_by FOREIGN KEY (resolved_by) REFERENCES users (id) ON DELETE SET NULL;
