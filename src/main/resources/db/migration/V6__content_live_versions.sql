-- Sub-module 5.2: the live (published) version of a project is a snapshot taken when it is published. Edits change the
-- working copy only; the website keeps showing the snapshot until the next publish (TC-5.2-04).
ALTER TABLE projects ADD COLUMN live_snapshot JSONB;
ALTER TABLE projects ADD COLUMN live_since TIMESTAMPTZ;

-- Images used by the live version: public on /media, and protected from deletion while live.
CREATE TABLE project_live_assets (
    project_id  BIGINT NOT NULL REFERENCES projects (id) ON DELETE CASCADE,
    asset_id    BIGINT NOT NULL REFERENCES media_assets (id) ON DELETE RESTRICT,
    PRIMARY KEY (project_id, asset_id)
);
CREATE INDEX ix_project_live_assets_asset ON project_live_assets (asset_id);
CREATE INDEX ix_projects_live_position ON projects (position, id) WHERE live_snapshot IS NOT NULL;
