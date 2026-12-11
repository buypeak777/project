CREATE TABLE portal_subscription (
    user_id BIGINT NOT NULL PRIMARY KEY,
    pages_subscription_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
    CONSTRAINT fk_portal_subscription_user FOREIGN KEY (user_id) REFERENCES portal_user(id)
);
