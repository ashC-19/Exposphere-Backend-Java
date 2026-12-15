-- Sub-module 3.1: enquiries sent from the public Contact form.
-- Limits match the web form and the API validation; the database is the final guard.
-- Times are UTC instants (timestamptz). No IP address or other tracking data is stored.

CREATE TABLE enquiries (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    reference              VARCHAR(15)   NOT NULL,
    idempotency_key        UUID          NOT NULL,
    enquiry_type           VARCHAR(20)   NOT NULL,
    status                 VARCHAR(20)   NOT NULL DEFAULT 'NEW',
    full_name              VARCHAR(100)  NOT NULL,
    email                  VARCHAR(254)  NOT NULL,
    phone                  VARCHAR(30),
    organisation           VARCHAR(150),
    service_slug           VARCHAR(60),
    event_date             DATE,
    event_location         VARCHAR(150),
    audience_size          VARCHAR(150),
    budget                 VARCHAR(150),
    proposal_deadline      DATE,
    project_reference      VARCHAR(150),
    partnership_type       VARCHAR(150),
    message                VARCHAR(2000) NOT NULL,
    consent_at             TIMESTAMPTZ   NOT NULL,
    privacy_policy_version VARCHAR(20)   NOT NULL,
    notified_at            TIMESTAMPTZ,
    acknowledged_at        TIMESTAMPTZ,
    created_by             VARCHAR(150),
    created_on             TIMESTAMPTZ   NOT NULL,
    modified_by            VARCHAR(150),
    modified_on            TIMESTAMPTZ,

    CONSTRAINT uq_enquiries_reference UNIQUE (reference),
    CONSTRAINT uq_enquiries_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT ck_enquiries_reference_format CHECK (reference ~ '^EXP-[0-9]{4}-[A-HJ-NP-Z2-9]{6}$'),
    CONSTRAINT ck_enquiries_type CHECK (enquiry_type IN ('EVENT', 'PROPOSAL', 'EXISTING_PROJECT', 'PARTNERSHIP', 'GENERAL')),
    -- Phase 4 replaces this check with the admin workflow statuses.
    CONSTRAINT ck_enquiries_status CHECK (status IN ('NEW')),
    CONSTRAINT ck_enquiries_full_name_not_blank CHECK (btrim(full_name) <> ''),
    CONSTRAINT ck_enquiries_email_not_blank CHECK (btrim(email) <> ''),
    CONSTRAINT ck_enquiries_message_not_blank CHECK (btrim(message) <> '')
);

-- For the Phase 4 admin list: newest first, filter by status, search by email.
CREATE INDEX ix_enquiries_created_on ON enquiries (created_on);
CREATE INDEX ix_enquiries_status ON enquiries (status);
CREATE INDEX ix_enquiries_email_lower ON enquiries (lower(email));
