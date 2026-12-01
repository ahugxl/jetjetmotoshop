-- Pending review: not applied to cloud. Existing roles and migrations retained.
-- Preflight checks deliberately fail for ambiguous monetary/stock data.
-- The entire PostgreSQL migration rolls back when a required repair is needed.
DO $$
BEGIN
 IF EXISTS(SELECT 1 FROM product_variant WHERE price IS NULL OR price<0 OR stock_quantity<0 OR warranty_months<0)
  THEN RAISE EXCEPTION 'V11: repair product_variant price/stock/warranty values before migration'; END IF;
 IF EXISTS(SELECT 1 FROM payment WHERE amount IS NULL OR amount<=0 OR method IS DISTINCT FROM 'CASH')
  THEN RAISE EXCEPTION 'V11: repair invalid cash receipt amounts/methods before migration'; END IF;
 IF EXISTS(SELECT 1 FROM refund WHERE amount IS NULL OR amount<=0)
  THEN RAISE EXCEPTION 'V11: repair invalid cash refunds before migration'; END IF;
 IF EXISTS(SELECT 1 FROM promotion WHERE type IS NULL OR type NOT IN('PERCENTAGE','FIXED_AMOUNT','GIFT') OR
  start_at IS NULL OR end_at IS NULL OR start_at>=end_at OR discount_value IS NULL OR discount_value<0 OR
  (type='PERCENTAGE' AND discount_value>100) OR (type='GIFT' AND (gift_variant_id IS NULL OR coalesce(gift_quantity,0)<=0)))
  THEN RAISE EXCEPTION 'V11: repair invalid promotions before migration'; END IF;
 IF EXISTS(SELECT 1 FROM address WHERE receiver_name IS NULL OR receiver_phone IS NULL OR full_address IS NULL)
  THEN RAISE EXCEPTION 'V11: repair incomplete saved addresses before migration'; END IF;
 IF EXISTS(SELECT 1 FROM stock_movement WHERE quantity=0 OR reason IS NULL OR created_at IS NULL)
  THEN RAISE EXCEPTION 'V11: repair incomplete stock movement audit records'; END IF;
END $$;

-- Deterministic default selection also repairs users who have no default.
WITH ranked AS (
 SELECT id,row_number() over(partition by user_id order by default_address DESC,id) AS ordinal FROM address
)
UPDATE address a SET default_address=(r.ordinal=1) FROM ranked r WHERE a.id=r.id;
CREATE UNIQUE INDEX uq_address_default_user ON address(user_id) WHERE default_address;

ALTER TABLE address ALTER receiver_name SET NOT NULL, ALTER receiver_phone SET NOT NULL, ALTER full_address SET NOT NULL;
ALTER TABLE address ADD CONSTRAINT ck_address_text CHECK(length(trim(receiver_name))>0 AND length(trim(receiver_phone))>0 AND length(trim(full_address))>0);

UPDATE product_variant v SET name=p.name FROM product p WHERE v.product_id=p.id AND v.name IS NULL;
UPDATE product_variant SET version=0 WHERE version IS NULL;
ALTER TABLE product_variant ALTER price SET NOT NULL, ALTER name SET NOT NULL, ALTER version SET NOT NULL;
ALTER TABLE product_variant ADD CONSTRAINT ck_variant_warranty CHECK(warranty_months BETWEEN 0 AND 120),
 ADD CONSTRAINT uq_variant_product UNIQUE(id,product_id);
ALTER TABLE order_item ADD CONSTRAINT fk_item_variant_product FOREIGN KEY(variant_id,product_id) REFERENCES product_variant(id,product_id);
ALTER TABLE stock_movement ADD CONSTRAINT fk_movement_order FOREIGN KEY(order_id) REFERENCES orders(id),
 ADD CONSTRAINT ck_movement_nonzero CHECK(quantity<>0);
ALTER TABLE stock_movement ALTER reason SET NOT NULL, ALTER created_at SET NOT NULL;

ALTER TABLE price_history ALTER old_price SET NOT NULL, ALTER new_price SET NOT NULL, ALTER changed_at SET NOT NULL;
ALTER TABLE price_history ADD CONSTRAINT ck_history_prices CHECK(old_price>=0 AND new_price>=0);
ALTER TABLE promotion ALTER name SET NOT NULL, ALTER type SET NOT NULL, ALTER discount_value SET NOT NULL,
 ALTER start_at SET NOT NULL, ALTER end_at SET NOT NULL;
ALTER TABLE promotion ADD CONSTRAINT ck_promotion_type CHECK(type IN('PERCENTAGE','FIXED_AMOUNT','GIFT')),
 ADD CONSTRAINT ck_promotion_period CHECK(start_at<end_at),
 ADD CONSTRAINT ck_promotion_discount CHECK(discount_value>=0 AND (type<>'PERCENTAGE' OR discount_value<=100)),
 ADD CONSTRAINT ck_promotion_gift CHECK(type<>'GIFT' OR (gift_variant_id IS NOT NULL AND gift_quantity>0));

ALTER TABLE payment ALTER amount SET NOT NULL, ALTER method SET NOT NULL, ALTER collected_at SET NOT NULL;
ALTER TABLE payment ADD CONSTRAINT ck_payment_amount CHECK(amount>0),
 ADD CONSTRAINT ck_payment_method CHECK(method='CASH');
ALTER TABLE refund ALTER amount SET NOT NULL, ALTER reason SET NOT NULL, ALTER refunded_at SET NOT NULL;
ALTER TABLE refund ADD CONSTRAINT ck_refund_amount CHECK(amount>0),
 ADD COLUMN return_request_id BIGINT REFERENCES return_request(id);
UPDATE refund f SET return_request_id=r.id FROM return_request r
 WHERE f.reason ~ '^RETURN_[0-9]{1,18}$' AND r.id=substring(f.reason FROM 8)::BIGINT
 AND r.order_item_id IN(SELECT id FROM order_item WHERE order_id=f.order_id);
CREATE INDEX idx_refund_return ON refund(return_request_id);

ALTER TABLE vehicle_unit ALTER status SET NOT NULL, ALTER received_at SET NOT NULL;
ALTER TABLE vehicle_unit ADD CONSTRAINT ck_vehicle_status CHECK(status IN('AVAILABLE','RESERVED','DELIVERED','RETURN_INSPECTION','WAITING_REPAIR','SCRAPPED'));
ALTER TABLE order_status_history ALTER status SET NOT NULL, ALTER changed_at SET NOT NULL, ADD COLUMN reason VARCHAR(1000);
ALTER TABLE return_request ALTER status SET NOT NULL, ALTER reason SET NOT NULL, ALTER requested_at SET NOT NULL;
ALTER TABLE return_request ADD CONSTRAINT ck_return_quantity CHECK(quantity>0),
 ADD CONSTRAINT ck_return_status CHECK(status IN('PENDING','REFUNDED','REJECTED')),
 ADD CONSTRAINT ck_return_completed CHECK(status='PENDING' OR resolved_at IS NOT NULL),
 ADD CONSTRAINT ck_return_refund CHECK(status<>'REFUNDED' OR (refund_amount IS NOT NULL AND refund_amount>=0));

ALTER TABLE warranty_claim ADD COLUMN received_at TIMESTAMPTZ, ADD COLUMN repair_started_at TIMESTAMPTZ,
 ADD COLUMN waiting_parts_at TIMESTAMPTZ, ADD COLUMN repaired_at TIMESTAMPTZ, ADD COLUMN handed_back_at TIMESTAMPTZ;
UPDATE warranty_claim SET status='RETURNED',handed_back_at=resolved_at WHERE status='RESOLVED';
ALTER TABLE warranty_claim ALTER status SET NOT NULL, ALTER issue SET NOT NULL, ALTER requested_at SET NOT NULL;
ALTER TABLE warranty_claim ADD CONSTRAINT ck_warranty_status CHECK(status IN('PENDING','RECEIVED','IN_REPAIR','WAITING_PARTS','REPAIRED','RETURNED','REJECTED'));

ALTER TABLE orders ADD COLUMN payment_review BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE orders DROP CONSTRAINT orders_status_check;
ALTER TABLE orders ADD CONSTRAINT orders_status_check CHECK(status IN('NEW','CONFIRMED','PAID','SHIPPING','READY_FOR_PICKUP','DONE','CANCELLED','DELIVERY_FAILED','NO_SHOW','RETURN_INSPECTION')),
 ADD CONSTRAINT ck_fulfillment_method CHECK(fulfillment_method IN('DELIVERY','PICKUP'));
ALTER TABLE order_item ADD CONSTRAINT ck_item_discount CHECK(discount_applied>=0), ADD CONSTRAINT ck_item_warranty CHECK(warranty_months>=0);

ALTER TABLE outbox_event ADD COLUMN status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
 ADD COLUMN next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 ADD COLUMN last_error VARCHAR(1000), ADD COLUMN last_retried_by_id BIGINT REFERENCES users(id), ADD COLUMN last_retried_at TIMESTAMPTZ;
UPDATE outbox_event SET status='DONE' WHERE completed_at IS NOT NULL;
ALTER TABLE outbox_event ALTER type SET NOT NULL, ALTER created_at SET NOT NULL,
 ADD CONSTRAINT fk_outbox_order FOREIGN KEY(order_id) REFERENCES orders(id),
 ADD CONSTRAINT ck_outbox_status CHECK(status IN('PENDING','RETRY','DEAD','DONE')),
 ADD CONSTRAINT ck_outbox_attempts CHECK(attempts>=0);
CREATE INDEX idx_outbox_due ON outbox_event(status,next_attempt_at,id) WHERE completed_at IS NULL;

CREATE TABLE vehicle_inspection (
 id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
 vehicle_unit_id BIGINT REFERENCES vehicle_unit(id) NOT NULL,
 inspected_by_id BIGINT REFERENCES users(id) NOT NULL,
 previous_status VARCHAR(1000),
 status VARCHAR(1000) NOT NULL,
 reason VARCHAR(1000) NOT NULL,
 inspected_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE fulfillment_event (
 id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
 order_id BIGINT REFERENCES orders(id) NOT NULL,
 actor_id BIGINT REFERENCES users(id) NOT NULL,
 type VARCHAR(1000) NOT NULL,
 reason VARCHAR(1000) NOT NULL,
 created_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE order_return_inspection (
 id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
 order_item_id BIGINT REFERENCES order_item(id) NOT NULL,
 inspected_by_id BIGINT REFERENCES users(id) NOT NULL,
 decision VARCHAR(1000) NOT NULL,
 reason VARCHAR(1000) NOT NULL,
 inspected_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE warranty_history (
 id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
 claim_id BIGINT REFERENCES warranty_claim(id) NOT NULL,
 actor_id BIGINT REFERENCES users(id) NOT NULL,
 previous_status VARCHAR(1000),
 status VARCHAR(1000) NOT NULL,
 note VARCHAR(1000) NOT NULL,
 created_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE cash_adjustment (
 id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
 payment_id BIGINT REFERENCES payment(id),
 refund_id BIGINT REFERENCES refund(id),
 replacement_payment_id BIGINT REFERENCES payment(id),
 replacement_refund_id BIGINT REFERENCES refund(id),
 order_id BIGINT REFERENCES orders(id) NOT NULL,
 actor_id BIGINT REFERENCES users(id) NOT NULL,
 reason VARCHAR(1000) NOT NULL,
 request_key VARCHAR(1000) NOT NULL UNIQUE,
 replacement_amount NUMERIC(15,2) NOT NULL,
 created_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE inventory_check (
 id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
 product_id BIGINT REFERENCES product(id) NOT NULL,
 variant_id BIGINT REFERENCES product_variant(id),
 actor_id BIGINT REFERENCES users(id) NOT NULL,
 before_quantity INTEGER NOT NULL,
 counted_quantity INTEGER NOT NULL,
 product_before INTEGER NOT NULL,
 product_after INTEGER NOT NULL,
 reason VARCHAR(1000) NOT NULL,
 created_at TIMESTAMPTZ NOT NULL
);
CREATE TABLE applied_promotion (
 id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
 order_item_id BIGINT REFERENCES order_item(id) NOT NULL,
 promotion_id BIGINT REFERENCES promotion(id),
 name_snapshot VARCHAR(1000) NOT NULL,
 type_snapshot VARCHAR(1000) NOT NULL,
 discount_value_snapshot NUMERIC(15,2) NOT NULL,
 unit_discount NUMERIC(15,2) NOT NULL,
 gift_sku_snapshot VARCHAR(1000),
 gift_quantity_snapshot INTEGER,
 applied_at TIMESTAMPTZ NOT NULL
);

ALTER TABLE cash_adjustment ADD CONSTRAINT ck_adjustment_source CHECK((payment_id IS NOT NULL)::int+(refund_id IS NOT NULL)::int=1),
 ADD CONSTRAINT ck_adjustment_amount CHECK(replacement_amount>=0);
CREATE UNIQUE INDEX uq_adjust_payment ON cash_adjustment(payment_id) WHERE payment_id IS NOT NULL;
CREATE UNIQUE INDEX uq_adjust_refund ON cash_adjustment(refund_id) WHERE refund_id IS NOT NULL;
CREATE UNIQUE INDEX uq_return_inspection_item ON order_return_inspection(order_item_id);
CREATE INDEX idx_warranty_history ON warranty_history(claim_id,id);
CREATE INDEX idx_vehicle_inspection ON vehicle_inspection(vehicle_unit_id,id);
CREATE INDEX idx_fulfillment_event ON fulfillment_event(order_id,id);
CREATE INDEX idx_applied_promotion ON applied_promotion(order_item_id);
CREATE INDEX idx_inventory_check ON inventory_check(product_id,id);
ALTER TABLE applied_promotion ADD CONSTRAINT ck_applied_type CHECK(type_snapshot IN('PERCENTAGE','FIXED_AMOUNT','GIFT')),
 ADD CONSTRAINT ck_applied_discount CHECK(unit_discount>=0 AND discount_value_snapshot>=0);
ALTER TABLE order_return_inspection ADD CONSTRAINT ck_inspection_decision CHECK(decision IN('RESTOCK','REPAIR','SCRAP'));

-- All catalog readers, search filters and AI tools use this same minimum active price.
UPDATE product p SET price=a.price FROM
 (SELECT product_id,min(price) price FROM product_variant WHERE active GROUP BY product_id) a
 WHERE p.id=a.product_id;
CREATE FUNCTION refresh_variant_catalog_price() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE owner_id BIGINT; minimum_price NUMERIC(15,2);
BEGIN
 owner_id=CASE WHEN TG_OP='DELETE' THEN OLD.product_id ELSE NEW.product_id END;
 SELECT min(price) INTO minimum_price FROM product_variant WHERE product_id=owner_id AND active;
 IF minimum_price IS NOT NULL THEN UPDATE product SET price=minimum_price,updated_at=CURRENT_TIMESTAMP WHERE id=owner_id; END IF;
 RETURN NULL;
END $$;
CREATE TRIGGER trg_variant_catalog_price AFTER INSERT OR UPDATE OF price,active OR DELETE ON product_variant
 FOR EACH ROW EXECUTE FUNCTION refresh_variant_catalog_price();
ALTER TABLE return_request ADD COLUMN refund_review BOOLEAN NOT NULL DEFAULT FALSE;
INSERT INTO warranty_history(claim_id,actor_id,previous_status,status,note,created_at)
SELECT w.id,o.user_id,NULL,w.status,'Hồ sơ trước nâng cấp',coalesce(w.resolved_at,w.requested_at)
FROM warranty_claim w JOIN order_item i ON i.id=w.order_item_id JOIN orders o ON o.id=i.order_id;
ALTER TABLE outbox_event ADD COLUMN retry_reason VARCHAR(1000);
ALTER TABLE payment ADD CONSTRAINT uq_payment_order UNIQUE(id,order_id);
ALTER TABLE refund ADD CONSTRAINT uq_refund_order UNIQUE(id,order_id);
ALTER TABLE cash_adjustment ADD CONSTRAINT fk_adjust_payment_order FOREIGN KEY(payment_id,order_id) REFERENCES payment(id,order_id),
 ADD CONSTRAINT fk_adjust_refund_order FOREIGN KEY(refund_id,order_id) REFERENCES refund(id,order_id),
 ADD CONSTRAINT fk_adjust_replacement_payment_order FOREIGN KEY(replacement_payment_id,order_id) REFERENCES payment(id,order_id),
 ADD CONSTRAINT fk_adjust_replacement_refund_order FOREIGN KEY(replacement_refund_id,order_id) REFERENCES refund(id,order_id),
 ADD CONSTRAINT ck_adjust_replacement_kind CHECK((payment_id IS NOT NULL AND replacement_refund_id IS NULL) OR (refund_id IS NOT NULL AND replacement_payment_id IS NULL));
CREATE UNIQUE INDEX uq_adjust_replacement_payment ON cash_adjustment(replacement_payment_id) WHERE replacement_payment_id IS NOT NULL;
CREATE UNIQUE INDEX uq_adjust_replacement_refund ON cash_adjustment(replacement_refund_id) WHERE replacement_refund_id IS NOT NULL;
ALTER TABLE inventory_check ADD CONSTRAINT ck_check_count CHECK(counted_quantity>=0);
ALTER TABLE vehicle_inspection ADD CONSTRAINT ck_vehicle_inspection_status CHECK(status IN('AVAILABLE','WAITING_REPAIR','SCRAPPED'));
ALTER TABLE warranty_history ADD CONSTRAINT ck_warranty_history_status CHECK(status IN('PENDING','RECEIVED','IN_REPAIR','WAITING_PARTS','REPAIRED','RETURNED','REJECTED'));
ALTER TABLE product_variant ADD CONSTRAINT ck_inactive_variant_stock CHECK(active OR stock_quantity=0);
ALTER TABLE warranty_claim ADD CONSTRAINT ck_warranty_repair_times CHECK(repaired_at IS NULL OR repair_started_at IS NULL OR repaired_at>=repair_started_at),
 ADD CONSTRAINT ck_warranty_return_times CHECK(handed_back_at IS NULL OR repaired_at IS NULL OR handed_back_at>=repaired_at);
