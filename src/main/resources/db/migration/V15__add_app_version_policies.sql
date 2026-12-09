CREATE TABLE app_version_policy_revisions (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    platform VARCHAR(7) NOT NULL CHECK (platform IN ('ANDROID', 'IOS')),
    latest_version VARCHAR(32) NOT NULL,
    latest_build INTEGER NOT NULL CHECK (latest_build > 0),
    minimum_supported_build INTEGER NOT NULL CHECK (minimum_supported_build BETWEEN 1 AND latest_build),
    store_url VARCHAR(1024) NOT NULL,
    update_message VARCHAR(500),
    updated_at TIMESTAMPTZ NOT NULL,
    updated_by_user_id UUID NOT NULL REFERENCES users(id),
    updated_by VARCHAR(64) NOT NULL
);

CREATE INDEX idx_app_version_policy_platform_revision ON app_version_policy_revisions (platform, id DESC);
