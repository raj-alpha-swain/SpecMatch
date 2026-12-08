-- V1: tenants, users, refresh tokens and the security audit trail.
-- The standards catalogue, analyses, recommendations, AI usage and the outbox arrive in later
-- migrations (V2+), one feature at a time.

CREATE TABLE organizations (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    name        VARCHAR(120) NOT NULL,
    slug        VARCHAR(80)  NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    CONSTRAINT pk_organizations PRIMARY KEY (id),
    CONSTRAINT uk_organizations_slug UNIQUE (slug)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE users (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    organization_id  BIGINT        NOT NULL,
    email            VARCHAR(254)  NOT NULL,
    full_name        VARCHAR(120)  NOT NULL,
    password_hash    VARCHAR(255)  NOT NULL,
    role             VARCHAR(20)   NOT NULL,
    status           VARCHAR(20)   NOT NULL,
    phone_encrypted  VARBINARY(512) NULL,       -- AES-256-GCM: [version][12-byte IV][ciphertext+tag]
    last_login_at    DATETIME(6)   NULL,
    created_at       DATETIME(6)   NOT NULL,
    updated_at       DATETIME(6)   NOT NULL,
    version          BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT fk_users_organization FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT ck_users_role CHECK (role IN ('ADMIN', 'ANALYST', 'VIEWER')),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'DISABLED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_users_org_role ON users (organization_id, role);
CREATE INDEX idx_users_org_created ON users (organization_id, created_at);

CREATE TABLE refresh_tokens (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    user_id        BIGINT       NOT NULL,
    token_hash     VARCHAR(64)  NOT NULL,       -- SHA-256 hex of the opaque token; the raw value is never stored
    family_id      VARCHAR(36)  NOT NULL,       -- all rotations of one login share a family (reuse detection)
    expires_at     DATETIME(6)  NOT NULL,
    revoked_at     DATETIME(6)  NULL,
    revoke_reason  VARCHAR(30)  NULL,
    created_at     DATETIME(6)  NOT NULL,
    created_by_ip  VARCHAR(45)  NULL,
    user_agent     VARCHAR(255) NULL,
    CONSTRAINT pk_refresh_tokens PRIMARY KEY (id),
    CONSTRAINT uk_refresh_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (family_id);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);

-- No foreign keys here on purpose: audit rows must outlive the rows they describe,
-- and failed logins for unknown emails have no user at all.
CREATE TABLE audit_logs (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    organization_id  BIGINT        NULL,
    actor_user_id    BIGINT        NULL,
    action           VARCHAR(60)   NOT NULL,
    outcome          VARCHAR(20)   NOT NULL,
    target_type      VARCHAR(40)   NULL,
    target_id        VARCHAR(64)   NULL,
    ip_address       VARCHAR(45)   NULL,
    details          VARCHAR(1000) NULL,
    created_at       DATETIME(6)   NOT NULL,
    CONSTRAINT pk_audit_logs PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_audit_logs_org_created ON audit_logs (organization_id, created_at);
CREATE INDEX idx_audit_logs_actor_created ON audit_logs (actor_user_id, created_at);
