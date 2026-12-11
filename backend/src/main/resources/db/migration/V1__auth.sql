CREATE TABLE portal_user (
    id BIGINT NOT NULL AUTO_INCREMENT,
    email VARCHAR(254) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    password_hash VARCHAR(100) CHARACTER SET ascii NOT NULL,
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_portal_user_email (email)
);

CREATE TABLE portal_email_code (
    email VARCHAR(254) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    purpose VARCHAR(10) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    nonce CHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    code_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    sent_at BIGINT NOT NULL,
    expires_at BIGINT NOT NULL,
    window_start BIGINT NOT NULL,
    window_count INT NOT NULL,
    attempts INT NOT NULL,
    PRIMARY KEY (email, purpose)
);

CREATE TABLE portal_session (
    token_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    user_id BIGINT NOT NULL,
    expires_at BIGINT NOT NULL,
    PRIMARY KEY (token_hash),
    KEY idx_portal_session_user (user_id),
    KEY idx_portal_session_expiry (expires_at),
    CONSTRAINT fk_portal_session_user FOREIGN KEY (user_id) REFERENCES portal_user (id) ON DELETE CASCADE
);
