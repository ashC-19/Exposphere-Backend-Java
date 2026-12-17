-- 5.6 (Q-5.6-1): the published case study an enquiry started from ("Discuss Your Event" on a case study).
-- Slug only; the application stores it only for a published project and drops anything else.
ALTER TABLE enquiries
    ADD COLUMN context_project VARCHAR(120)
        CONSTRAINT ck_enquiries_context_project CHECK (context_project ~ '^[a-z0-9]+(-[a-z0-9]+)*$');
