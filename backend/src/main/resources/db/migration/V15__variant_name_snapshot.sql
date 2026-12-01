-- Pending review: not applied to cloud. Existing roles and migrations retained.
ALTER TABLE order_item ADD COLUMN variant_name_snapshot VARCHAR(255);
UPDATE order_item i SET variant_name_snapshot=v.name FROM product_variant v WHERE i.variant_id=v.id;
