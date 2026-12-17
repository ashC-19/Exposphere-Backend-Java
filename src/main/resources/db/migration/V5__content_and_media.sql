-- Sub-module 5.1: content managed in the admin app (projects / case studies, gallery) and the media library.
-- Files live in media storage (MEDIA_DIR); this database keeps only their metadata (spec 5.4).

CREATE TABLE media_assets (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    file_key       VARCHAR(60)  NOT NULL UNIQUE,
    original_name  VARCHAR(255),
    content_type   VARCHAR(20)  NOT NULL CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp')),
    bytes          BIGINT       NOT NULL CHECK (bytes > 0),
    width          INTEGER      NOT NULL CHECK (width > 0),
    height         INTEGER      NOT NULL CHECK (height > 0),
    alt_text       VARCHAR(300),
    caption        VARCHAR(300),
    credit         VARCHAR(300),
    is_stock       BOOLEAN      NOT NULL DEFAULT FALSE,
    placeholder    BOOLEAN      NOT NULL DEFAULT FALSE,
    uploaded_by    BIGINT       REFERENCES admin_users (id) ON DELETE SET NULL,
    version        BIGINT       NOT NULL DEFAULT 0,
    created_by     VARCHAR(150),
    created_on     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    modified_by    VARCHAR(150),
    modified_on    TIMESTAMPTZ
);
CREATE INDEX ix_media_assets_created_on ON media_assets (created_on);

-- The 8 approved services are the project categories (Q-5.1-1).
CREATE TABLE projects (
    id                       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    title                    VARCHAR(150) NOT NULL,
    slug                     VARCHAR(120) NOT NULL UNIQUE CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    category                 VARCHAR(60)  NOT NULL CHECK (category IN ('exhibitions-trade-shows', 'corporate-events',
                                 'luxury-weddings', 'concerts-entertainment', 'brand-activations',
                                 'festival-cultural-events', 'fashion-shows', 'sports-events')),
    short_description        VARCHAR(300) NOT NULL,
    overview                 VARCHAR(1500),
    challenge                VARCHAR(3000),
    approach                 VARCHAR(3000),
    execution                VARCHAR(3000),
    outcome                  VARCHAR(3000),
    client_name              VARCHAR(150),
    location                 VARCHAR(150),
    event_date               DATE,
    cover_asset_id           BIGINT       REFERENCES media_assets (id) ON DELETE RESTRICT,
    featured                 BOOLEAN      NOT NULL DEFAULT FALSE,
    position                 INTEGER      NOT NULL DEFAULT 0,
    seo_title                VARCHAR(70),
    seo_description          VARCHAR(160),
    status                   VARCHAR(20)  NOT NULL DEFAULT 'DRAFT'
                                 CHECK (status IN ('DRAFT', 'IN_REVIEW', 'APPROVED', 'PUBLISHED', 'ARCHIVED')),
    -- Client permission record (Q-5.2-2), required before publishing
    permission_given_by      VARCHAR(150),
    permission_date          DATE,
    permission_method        VARCHAR(20)  CHECK (permission_method IN ('EMAIL', 'WRITTEN', 'VERBAL')),
    permission_note          VARCHAR(500),
    permission_document_ref  VARCHAR(200),
    placeholder              BOOLEAN      NOT NULL DEFAULT FALSE,
    published_at             TIMESTAMPTZ,
    version                  BIGINT       NOT NULL DEFAULT 0,
    created_by               VARCHAR(150),
    created_on               TIMESTAMPTZ  NOT NULL DEFAULT now(),
    modified_by              VARCHAR(150),
    modified_on              TIMESTAMPTZ
);
CREATE INDEX ix_projects_status_position ON projects (status, position);
CREATE INDEX ix_projects_category ON projects (category);

CREATE TABLE project_services (
    project_id    BIGINT      NOT NULL REFERENCES projects (id) ON DELETE CASCADE,
    service_slug  VARCHAR(60) NOT NULL CHECK (service_slug IN ('exhibitions-trade-shows', 'corporate-events',
                      'luxury-weddings', 'concerts-entertainment', 'brand-activations', 'festival-cultural-events',
                      'fashion-shows', 'sports-events')),
    PRIMARY KEY (project_id, service_slug)
);
CREATE INDEX ix_project_services_slug ON project_services (service_slug);

CREATE TABLE project_images (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    project_id  BIGINT       NOT NULL REFERENCES projects (id) ON DELETE CASCADE,
    asset_id    BIGINT       NOT NULL REFERENCES media_assets (id) ON DELETE RESTRICT,
    position    INTEGER      NOT NULL DEFAULT 0,
    caption     VARCHAR(300),
    UNIQUE (project_id, asset_id)
);
CREATE INDEX ix_project_images_project ON project_images (project_id, position);
CREATE INDEX ix_project_images_asset ON project_images (asset_id);

CREATE TABLE project_related (
    project_id          BIGINT  NOT NULL REFERENCES projects (id) ON DELETE CASCADE,
    related_project_id  BIGINT  NOT NULL REFERENCES projects (id) ON DELETE CASCADE,
    position            INTEGER NOT NULL DEFAULT 0,
    PRIMARY KEY (project_id, related_project_id),
    CHECK (project_id <> related_project_id)
);

CREATE TABLE gallery_items (
    id                       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    asset_id                 BIGINT       NOT NULL REFERENCES media_assets (id) ON DELETE RESTRICT,
    category                 VARCHAR(60)  CHECK (category IN ('exhibitions-trade-shows', 'corporate-events',
                                 'luxury-weddings', 'concerts-entertainment', 'brand-activations',
                                 'festival-cultural-events', 'fashion-shows', 'sports-events')),
    project_id               BIGINT       REFERENCES projects (id) ON DELETE SET NULL,
    position                 INTEGER      NOT NULL DEFAULT 0,
    featured                 BOOLEAN      NOT NULL DEFAULT FALSE,
    status                   VARCHAR(20)  NOT NULL DEFAULT 'DRAFT'
                                 CHECK (status IN ('DRAFT', 'IN_REVIEW', 'APPROVED', 'PUBLISHED', 'ARCHIVED')),
    permission_given_by      VARCHAR(150),
    permission_date          DATE,
    permission_method        VARCHAR(20)  CHECK (permission_method IN ('EMAIL', 'WRITTEN', 'VERBAL')),
    permission_note          VARCHAR(500),
    permission_document_ref  VARCHAR(200),
    placeholder              BOOLEAN      NOT NULL DEFAULT FALSE,
    published_at             TIMESTAMPTZ,
    version                  BIGINT       NOT NULL DEFAULT 0,
    created_by               VARCHAR(150),
    created_on               TIMESTAMPTZ  NOT NULL DEFAULT now(),
    modified_by              VARCHAR(150),
    modified_on              TIMESTAMPTZ
);
CREATE INDEX ix_gallery_items_status_position ON gallery_items (status, position);
CREATE INDEX ix_gallery_items_asset ON gallery_items (asset_id);
CREATE INDEX ix_gallery_items_project ON gallery_items (project_id);
