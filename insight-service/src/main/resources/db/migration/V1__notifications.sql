-- V1: in-app notifications.
-- organization_id / recipient_user_id are IDs owned by core-service. They are plain columns, not
-- foreign keys: the rows they point to live in another service's database.
-- subject_type/subject_id point at what the notification is about (BULK_JOB, ANALYSIS, STANDARD).
-- Day 4 adds bulk_jobs, bulk_job_items, recommendation_facts and processed_events in V2.

CREATE TABLE notifications (
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    organization_id    BIGINT       NOT NULL,
    recipient_user_id  BIGINT       NOT NULL,
    type               VARCHAR(40)  NOT NULL,
    title              VARCHAR(160) NOT NULL,
    message            VARCHAR(500) NOT NULL,
    subject_type       VARCHAR(40)  NULL,
    subject_id         BIGINT       NULL,
    read_at            DATETIME(6)  NULL,
    created_at         DATETIME(6)  NOT NULL,
    CONSTRAINT pk_notifications PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Serves "my notifications, newest first" and "my unread count".
CREATE INDEX idx_notifications_recipient ON notifications (recipient_user_id, organization_id, read_at, created_at);
