-- Also supports the explicitly baselined legacy schema (baseline version 0).
CREATE TABLE IF NOT EXISTS bonus_accounts (
    user_id VARCHAR(128) PRIMARY KEY,
    balance BIGINT NOT NULL DEFAULT 0
);
