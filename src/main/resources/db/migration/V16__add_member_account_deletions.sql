-- Cleanup requests outlive the deleted member row until storage and Firebase are cleared.
CREATE TABLE member_account_deletions (
    user_id UUID PRIMARY KEY,
    firebase_uid VARCHAR(128) NOT NULL UNIQUE,
    next_attempt_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX member_account_deletions_due ON member_account_deletions(next_attempt_at, user_id);
