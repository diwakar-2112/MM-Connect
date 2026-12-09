CREATE TABLE member_email_otp_challenges (
    email_key VARCHAR(64) PRIMARY KEY,
    challenge_id UUID NOT NULL UNIQUE,
    code_mac VARCHAR(64) NOT NULL,
    issued_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    attempts_left SMALLINT NOT NULL CHECK (attempts_left >= 0)
);

CREATE INDEX member_email_otp_challenges_expiry ON member_email_otp_challenges(expires_at);

CREATE TABLE member_email_otp_send_limits (
    bucket VARCHAR(72) NOT NULL,
    window_start TIMESTAMPTZ NOT NULL,
    sent_count INTEGER NOT NULL CHECK (sent_count > 0),
    PRIMARY KEY (bucket, window_start)
);

CREATE INDEX member_email_otp_send_limits_window ON member_email_otp_send_limits(window_start);
