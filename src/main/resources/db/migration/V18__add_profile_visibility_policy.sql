CREATE TABLE profile_visibility_policy (
    id SMALLINT PRIMARY KEY CHECK (id = 1),
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    visibility JSONB NOT NULL DEFAULT '{}'::jsonb CHECK (jsonb_typeof(visibility) = 'object'),
    updated_at TIMESTAMPTZ,
    updated_by_user_id UUID REFERENCES users(id)
);

INSERT INTO profile_visibility_policy (id) VALUES (1);
