ALTER TABLE orders ADD COLUMN cash_received numeric(15,2) NOT NULL DEFAULT 0;
ALTER TABLE orders ADD COLUMN cash_received_at timestamptz;
ALTER TABLE orders ADD COLUMN cash_received_by_id bigint REFERENCES users(id);
UPDATE orders o SET cash_received=p.amount,cash_received_at=p.at FROM
 (SELECT order_id,sum(amount) AS amount,max(collected_at) AS at FROM payment WHERE voided=false GROUP BY order_id) p
 WHERE o.id=p.order_id;
UPDATE orders o SET cash_received_by_id=(SELECT collected_by_id FROM payment p WHERE p.order_id=o.id AND p.voided=false ORDER BY collected_at DESC,id DESC LIMIT 1)
 WHERE cash_received>0;
ALTER TABLE orders ADD CONSTRAINT orders_cash_bounds CHECK(cash_received>=0 AND cash_received<=total_amount);
UPDATE orders SET payment_review=(status='DONE' AND cash_received<total_amount);
INSERT INTO retired_feature_data(source_table,source_key,payload)
 SELECT 'payment',id::text,to_jsonb(p) FROM payment p;
DROP TABLE payment;
ALTER TABLE orders DROP COLUMN payment_method;
