CREATE TABLE member_push_devices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    installation_id VARCHAR(128) NOT NULL UNIQUE
);

CREATE INDEX idx_member_push_devices_user ON member_push_devices(user_id);

CREATE TABLE member_push_deliveries (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    device_id UUID NOT NULL REFERENCES member_push_devices(id) ON DELETE CASCADE,
    event_type VARCHAR(40) NOT NULL,
    subject_id UUID NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL DEFAULT (now() + INTERVAL '24 hours'),
    UNIQUE (device_id, event_type, subject_id)
);

CREATE INDEX idx_member_push_deliveries_due ON member_push_deliveries(next_attempt_at, id);
CREATE INDEX idx_member_push_deliveries_expiry ON member_push_deliveries(expires_at);
