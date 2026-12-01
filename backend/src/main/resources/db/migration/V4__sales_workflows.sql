-- Khóa retry theo user, không thay đổi các đơn cũ chưa có checkout_key.
ALTER TABLE orders ADD COLUMN checkout_key UUID;
CREATE UNIQUE INDEX uq_orders_checkout_key ON orders(user_id,checkout_key) WHERE checkout_key IS NOT NULL;
