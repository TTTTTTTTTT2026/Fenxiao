-- No row means the account retains its existing inviter eligibility.
CREATE TABLE IF NOT EXISTS inviter_restriction (
    user_id BIGINT NOT NULL PRIMARY KEY,
    restricted BOOLEAN NOT NULL,
    version_no BIGINT NOT NULL,
    updated_by BIGINT NOT NULL,
    updated_at DATETIME(6) NOT NULL
);
