-- Pending review: not applied to cloud. Existing roles and migrations retained.
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check;
ALTER TABLE users ADD CONSTRAINT users_role_check CHECK(role IN ('ROLE_CUSTOMER','ROLE_SELLER','ROLE_ADMIN'));
ALTER TABLE users ADD COLUMN credentials_changed_at TIMESTAMPTZ;
CREATE TABLE password_reset (
 id UUID PRIMARY KEY, user_id BIGINT NOT NULL REFERENCES users(id),
 created_at TIMESTAMPTZ NOT NULL, token_hash VARCHAR(64) UNIQUE,
 expires_at TIMESTAMPTZ, used_at TIMESTAMPTZ,
 issued_by BIGINT REFERENCES users(id), verification_note VARCHAR(1000),
 CHECK (expires_at IS NULL OR expires_at>created_at)
);
CREATE INDEX password_reset_user ON password_reset(user_id,created_at);
CREATE TABLE chat_order_draft (
 id UUID PRIMARY KEY, user_id BIGINT NOT NULL REFERENCES users(id),
 lines_json TEXT NOT NULL, quote_json TEXT NOT NULL,
 created_at TIMESTAMPTZ NOT NULL, expires_at TIMESTAMPTZ NOT NULL,
 cancelled_at TIMESTAMPTZ, confirmed_order_id BIGINT UNIQUE REFERENCES orders(id),
 CHECK (expires_at>created_at)
);
CREATE INDEX chat_order_draft_user ON chat_order_draft(user_id,created_at);
