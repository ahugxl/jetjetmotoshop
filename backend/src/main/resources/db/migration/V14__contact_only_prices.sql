-- Pending review: not applied to cloud. Existing roles and migrations retained.
-- Price 0 represents a catalog entry awaiting a verified selling price, never a free sale.
CREATE OR REPLACE FUNCTION refresh_variant_catalog_price() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE owner_id BIGINT; minimum_price NUMERIC(15,2);
BEGIN
 owner_id:=CASE WHEN TG_OP='DELETE' THEN OLD.product_id ELSE NEW.product_id END;
 SELECT min(price) INTO minimum_price FROM product_variant WHERE product_id=owner_id AND active AND price>0;
 IF minimum_price IS NOT NULL THEN
  UPDATE product SET price=minimum_price,updated_at=CURRENT_TIMESTAMP WHERE id=owner_id;
 ELSIF EXISTS(SELECT 1 FROM product_variant WHERE product_id=owner_id AND active) THEN
  UPDATE product SET price=0,updated_at=CURRENT_TIMESTAMP WHERE id=owner_id;
 END IF;
 RETURN NULL;
END $$;
UPDATE product p SET price=(SELECT coalesce(min(v.price) FILTER(WHERE v.price>0),0) FROM product_variant v WHERE v.product_id=p.id AND v.active)
 WHERE EXISTS(SELECT 1 FROM product_variant v WHERE v.product_id=p.id AND v.active);
