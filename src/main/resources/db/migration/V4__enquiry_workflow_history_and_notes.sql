-- Sub-module 4.2: the admin workflow for enquiries (Q-4.2-1), assignment, history and internal notes (Q-4.2-2).

ALTER TABLE enquiries DROP CONSTRAINT ck_enquiries_status;
ALTER TABLE enquiries ADD CONSTRAINT ck_enquiries_status
    CHECK (status IN ('NEW', 'IN_PROGRESS', 'CONTACTED', 'CLOSED', 'SPAM'));
ALTER TABLE enquiries ADD COLUMN assigned_to BIGINT REFERENCES admin_users (id) ON DELETE SET NULL;
ALTER TABLE enquiries ADD COLUMN closed_reason VARCHAR(300);
-- Optimistic locking: a change based on an old version is refused (409) instead of overwriting someone else's.
ALTER TABLE enquiries ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
CREATE INDEX ix_enquiries_assigned_to ON enquiries (assigned_to);
CREATE INDEX ix_enquiries_type ON enquiries (enquiry_type);

-- Every status change and assignment: who, when, from, to. Deleted with the enquiry.
CREATE TABLE enquiry_history (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    enquiry_id    BIGINT       NOT NULL REFERENCES enquiries (id) ON DELETE CASCADE,
    occurred_at   TIMESTAMPTZ  NOT NULL,
    actor_user_id BIGINT       REFERENCES admin_users (id) ON DELETE SET NULL,
    actor_label   VARCHAR(100) NOT NULL,
    kind          VARCHAR(20)  NOT NULL,
    from_value    VARCHAR(100),
    to_value      VARCHAR(100),
    note          VARCHAR(300),
    CONSTRAINT ck_enquiry_history_kind CHECK (kind IN ('STATUS', 'ASSIGNMENT'))
);
CREATE INDEX ix_enquiry_history_enquiry ON enquiry_history (enquiry_id, occurred_at);

-- Internal notes by staff; never shown to the visitor. Deleted with the enquiry.
CREATE TABLE enquiry_notes (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    enquiry_id     BIGINT        NOT NULL REFERENCES enquiries (id) ON DELETE CASCADE,
    author_user_id BIGINT        REFERENCES admin_users (id) ON DELETE SET NULL,
    author_label   VARCHAR(100)  NOT NULL,
    body           VARCHAR(2000) NOT NULL,
    created_on     TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_enquiry_notes_body_not_blank CHECK (btrim(body) <> '')
);
CREATE INDEX ix_enquiry_notes_enquiry ON enquiry_notes (enquiry_id, created_on);
