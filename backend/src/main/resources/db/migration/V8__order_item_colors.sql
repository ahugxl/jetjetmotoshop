-- REVIEW REQUIRED: not applied to cloud. PostgreSQL >=15 for NULLS NOT DISTINCT.
ALTER TABLE order_item ADD COLUMN color_code VARCHAR(40), ADD COLUMN color_name VARCHAR(80);

-- Match the old two-column uniqueness regardless of its generated constraint name.
DO $$
DECLARE old_constraint text;
BEGIN
  FOR old_constraint IN
    SELECT c.conname FROM pg_constraint c
    WHERE c.conrelid = 'order_item'::regclass AND c.contype = 'u'
      AND c.conkey = ARRAY[
        (SELECT attnum FROM pg_attribute WHERE attrelid='order_item'::regclass AND attname='order_id'),
        (SELECT attnum FROM pg_attribute WHERE attrelid='order_item'::regclass AND attname='product_id')
      ]::smallint[]
  LOOP
    EXECUTE format('ALTER TABLE %I.order_item DROP CONSTRAINT %I', current_schema(), old_constraint);
  END LOOP;
END $$;

ALTER TABLE order_item ADD CONSTRAINT uq_order_item_product_color
  UNIQUE NULLS NOT DISTINCT (order_id, product_id, color_code);
ALTER TABLE order_item ADD CONSTRAINT ck_order_item_color_code
  CHECK (color_code IS NULL OR color_code ~ '^[a-z0-9][a-z0-9_-]{0,39}$');
