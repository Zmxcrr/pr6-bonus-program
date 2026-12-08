-- Schema from the original JDBC implementation, tag submission-v1, before Flyway.
CREATE TABLE bonus_accounts (user_id VARCHAR(128) PRIMARY KEY, balance BIGINT NOT NULL DEFAULT 0);
CREATE TABLE bonus_operations (
    operation_id VARCHAR(128) PRIMARY KEY,
    kind VARCHAR(16) NOT NULL CHECK (kind IN ('ACCRUE','SPEND','REFUND')),
    user_id VARCHAR(128) NOT NULL REFERENCES bonus_accounts(user_id),
    order_id VARCHAR(128) NOT NULL,
    requested_points BIGINT,
    delta BIGINT NOT NULL,
    balance_after BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (kind, order_id)
);
