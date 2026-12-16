-- Sub-module 4.1: staff accounts for the admin app and the audit log of sensitive actions.
-- Passwords are stored only as BCrypt hashes. Times are UTC instants (timestamptz).

CREATE TABLE admin_users (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email                VARCHAR(254) NOT NULL,
    display_name         VARCHAR(100) NOT NULL,
    password_hash        VARCHAR(100) NOT NULL,
    role                 VARCHAR(10)  NOT NULL,
    enabled              BOOLEAN      NOT NULL DEFAULT TRUE,
    must_change_password BOOLEAN      NOT NULL DEFAULT FALSE,
    failed_attempts      INTEGER      NOT NULL DEFAULT 0,
    locked_until         TIMESTAMPTZ,
    last_sign_in_at      TIMESTAMPTZ,
    password_changed_at  TIMESTAMPTZ,
    version              BIGINT       NOT NULL DEFAULT 0,
    created_by           VARCHAR(150),
    created_on           TIMESTAMPTZ  NOT NULL,
    modified_by          VARCHAR(150),
    modified_on          TIMESTAMPTZ,

    CONSTRAINT ck_admin_users_role CHECK (role IN ('ADMIN', 'STAFF')),
    CONSTRAINT ck_admin_users_email_not_blank CHECK (btrim(email) <> ''),
    CONSTRAINT ck_admin_users_name_not_blank CHECK (btrim(display_name) <> ''),
    CONSTRAINT ck_admin_users_failed_attempts CHECK (failed_attempts >= 0)
);

CREATE UNIQUE INDEX uq_admin_users_email_lower ON admin_users (lower(email));

-- Who did what, when. Never the enquiry's personal data: only references and short, fixed details.
CREATE TABLE audit_log (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at    TIMESTAMPTZ  NOT NULL,
    actor_user_id  BIGINT       REFERENCES admin_users (id) ON DELETE SET NULL,
    actor_label    VARCHAR(254) NOT NULL,
    action         VARCHAR(40)  NOT NULL,
    target_type    VARCHAR(30),
    target_ref     VARCHAR(80),
    detail         VARCHAR(500),
    correlation_id VARCHAR(64)
);

CREATE INDEX ix_audit_log_occurred_at ON audit_log (occurred_at);
CREATE INDEX ix_audit_log_target ON audit_log (target_type, target_ref);
