-- Preserve existing staff accounts while unifying management under ADMIN.
DELETE FROM refresh_token WHERE user_id IN (SELECT id FROM users WHERE role='ROLE_SELLER');
UPDATE users SET role='ROLE_ADMIN', credentials_changed_at=now() WHERE role='ROLE_SELLER';
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check;
ALTER TABLE users ADD CONSTRAINT users_role_check CHECK (role IN ('ROLE_CUSTOMER','ROLE_ADMIN'));
