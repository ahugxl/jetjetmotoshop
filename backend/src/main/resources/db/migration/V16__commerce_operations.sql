-- Pending review: not applied to cloud. Existing roles and migrations retained.
CREATE TABLE supplier (
 id BIGSERIAL PRIMARY KEY,
 name TEXT,
 phone TEXT,
 email TEXT,
 address TEXT,
 active BOOLEAN NOT NULL DEFAULT TRUE,
 version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE purchase_receipt (
 id BIGSERIAL PRIMARY KEY,
 supplier_id BIGINT REFERENCES supplier(id),
 reference TEXT,
 status TEXT,
 note TEXT,
 actor_id BIGINT REFERENCES users(id),
 created_at TIMESTAMPTZ,
 received_at TIMESTAMPTZ,
 version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE purchase_receipt_line (
 id BIGSERIAL PRIMARY KEY,
 receipt_id BIGINT REFERENCES purchase_receipt(id),
 variant_id BIGINT REFERENCES product_variant(id),
 quantity INTEGER NOT NULL DEFAULT 0,
 unit_cost NUMERIC(15,2),
 vehicle_serials_json TEXT,
 version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE admin_quote (
 id BIGSERIAL PRIMARY KEY,
 customer_id BIGINT REFERENCES users(id),
 variant_id BIGINT REFERENCES product_variant(id),
 quantity INTEGER NOT NULL DEFAULT 0,
 unit_price NUMERIC(15,2),
 note TEXT,
 status TEXT,
 issued_by_id BIGINT REFERENCES users(id),
 created_at TIMESTAMPTZ,
 expires_at TIMESTAMPTZ,
 confirmed_order_id BIGINT REFERENCES orders(id),
 version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE appointment (
 id BIGSERIAL PRIMARY KEY,
 customer_id BIGINT REFERENCES users(id),
 product_id BIGINT REFERENCES product(id),
 customer_name TEXT,
 phone TEXT,
 kind TEXT,
 status TEXT,
 starts_at TIMESTAMPTZ,
 ends_at TIMESTAMPTZ,
 note TEXT,
 handled_by_id BIGINT REFERENCES users(id),
 version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE service_job (
 id BIGSERIAL PRIMARY KEY,
 customer_id BIGINT REFERENCES users(id),
 vehicle_id BIGINT REFERENCES vehicle_unit(id),
 kind TEXT,
 status TEXT,
 odometer INTEGER NOT NULL DEFAULT 0,
 issue TEXT,
 resolution TEXT,
 labor_fee NUMERIC(15,2),
 amount_received NUMERIC(15,2),
 scheduled_at TIMESTAMPTZ,
 created_at TIMESTAMPTZ,
 completed_at TIMESTAMPTZ,
 next_due_at TIMESTAMPTZ,
 handled_by_id BIGINT REFERENCES users(id),
 version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE service_job_line (
 id BIGSERIAL PRIMARY KEY,
 job_id BIGINT REFERENCES service_job(id),
 variant_id BIGINT REFERENCES product_variant(id),
 description TEXT,
 quantity INTEGER NOT NULL DEFAULT 0,
 unit_price NUMERIC(15,2),
 unit_cost NUMERIC(15,2),
 version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE handover_record (
 id BIGSERIAL PRIMARY KEY,
 order_id BIGINT REFERENCES orders(id),
 actor_id BIGINT REFERENCES users(id),
 receiver_name TEXT,
 receiver_phone TEXT,
 checklist_json TEXT,
 documents TEXT,
 accessories TEXT,
 note TEXT,
 accepted BOOLEAN NOT NULL DEFAULT TRUE,
 created_at TIMESTAMPTZ,
 version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE customer_ticket (
 id BIGSERIAL PRIMARY KEY,
 customer_id BIGINT REFERENCES users(id),
 order_id BIGINT REFERENCES orders(id),
 vehicle_id BIGINT REFERENCES vehicle_unit(id),
 conversation_id TEXT,
 subject TEXT,
 status TEXT,
 created_at TIMESTAMPTZ,
 updated_at TIMESTAMPTZ,
 handled_by_id BIGINT REFERENCES users(id),
 version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE ticket_message (
 id BIGSERIAL PRIMARY KEY,
 ticket_id BIGINT REFERENCES customer_ticket(id),
 author_id BIGINT REFERENCES users(id),
 content TEXT,
 created_at TIMESTAMPTZ,
 version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE store_notification (
 id BIGSERIAL PRIMARY KEY,
 recipient_id BIGINT REFERENCES users(id),
 title TEXT,
 content TEXT,
 link TEXT,
 created_at TIMESTAMPTZ,
 read_at TIMESTAMPTZ,
 email_status TEXT,
 attempts INTEGER NOT NULL DEFAULT 0,
 next_attempt_at TIMESTAMPTZ,
 last_error TEXT,
 version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE admin_audit (
 id BIGSERIAL PRIMARY KEY,
 actor_id BIGINT REFERENCES users(id),
 action TEXT,
 resource TEXT,
 resource_id TEXT,
 summary TEXT,
 created_at TIMESTAMPTZ,
 version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE business_expense (
 id BIGSERIAL PRIMARY KEY,
 order_id BIGINT REFERENCES orders(id),
 amount NUMERIC(15,2),
 category TEXT,
 note TEXT,
 actor_id BIGINT REFERENCES users(id),
 created_at TIMESTAMPTZ,
 version BIGINT NOT NULL DEFAULT 0
);

ALTER TABLE product_variant ADD COLUMN average_cost NUMERIC(15,2) CHECK(average_cost>=0);

ALTER TABLE order_item ADD COLUMN unit_cost_snapshot NUMERIC(15,2) CHECK(unit_cost_snapshot>=0);

ALTER TABLE vehicle_unit ADD COLUMN acquisition_cost NUMERIC(15,2) CHECK(acquisition_cost>=0);

ALTER TABLE orders ADD COLUMN channel VARCHAR(20) NOT NULL DEFAULT 'ONLINE';

ALTER TABLE orders ADD COLUMN reserved_until TIMESTAMPTZ;

ALTER TABLE chat_order_draft ADD COLUMN conversation_id VARCHAR(100);

ALTER TABLE chat_order_draft ADD COLUMN admin_quote_id BIGINT REFERENCES admin_quote(id);

ALTER TABLE order_item ADD COLUMN admin_quote_id BIGINT REFERENCES admin_quote(id);

CREATE INDEX notification_recipient ON store_notification(recipient_id,created_at DESC);

CREATE INDEX notification_email_queue ON store_notification(email_status,next_attempt_at);

CREATE INDEX ticket_customer ON customer_ticket(customer_id,updated_at DESC);

CREATE UNIQUE INDEX purchase_reference ON purchase_receipt(reference);

CREATE UNIQUE INDEX handover_per_order ON handover_record(order_id);

ALTER TABLE purchase_receipt_line ADD CHECK(quantity>0 AND unit_cost>=0);

ALTER TABLE admin_quote ADD CHECK(quantity>0 AND unit_price>0 AND expires_at>created_at);

ALTER TABLE appointment ADD CHECK(ends_at>starts_at);

ALTER TABLE business_expense ADD CHECK(amount>0);

ALTER TABLE service_job ADD CHECK(odometer>=0 AND labor_fee>=0 AND amount_received>=0);

ALTER TABLE service_job_line ADD CHECK(quantity>0 AND unit_price>=0 AND(unit_cost IS NULL OR unit_cost>=0));

CREATE INDEX order_expiration ON orders(reserved_until) WHERE status='NEW';

ALTER TABLE store_notification ADD COLUMN encrypted_email_body TEXT;
ALTER TABLE order_status_history ALTER COLUMN changed_by_id DROP NOT NULL;

-- Operational ledgers are append only; a correction is an opposite entry.
CREATE TABLE service_cash_entry (
 id BIGSERIAL PRIMARY KEY, job_id BIGINT NOT NULL REFERENCES service_job(id),
 request_key UUID NOT NULL UNIQUE, amount NUMERIC(15,2) NOT NULL CHECK(amount<>0),
 reverses_id BIGINT UNIQUE REFERENCES service_cash_entry(id), reason TEXT NOT NULL,
 actor_id BIGINT NOT NULL REFERENCES users(id), created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE service_job_history (
 id BIGSERIAL PRIMARY KEY, job_id BIGINT NOT NULL REFERENCES service_job(id),
 status TEXT NOT NULL, note TEXT, actor_id BIGINT NOT NULL REFERENCES users(id),
 created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
ALTER TABLE service_job ADD COLUMN reminder_sent_at TIMESTAMPTZ;
ALTER TABLE customer_ticket ADD COLUMN contact_name TEXT;
ALTER TABLE customer_ticket ADD COLUMN contact_phone TEXT;
CREATE INDEX appointment_window ON appointment(product_id,starts_at,ends_at);
CREATE INDEX service_customer ON service_job(customer_id,created_at DESC);
CREATE INDEX service_history_job ON service_job_history(job_id,id);
CREATE UNIQUE INDEX active_service_vehicle ON service_job(vehicle_id) WHERE status NOT IN('RETURNED','CANCELLED');
ALTER TABLE orders ADD CHECK(channel IN('ONLINE','COUNTER'));
ALTER TABLE purchase_receipt ADD CHECK(status IN('DRAFT','RECEIVED','CANCELLED'));
ALTER TABLE admin_quote ADD CHECK(status IN('OFFERED','ACCEPTED','WITHDRAWN','DECLINED'));
ALTER TABLE appointment ADD CHECK(status IN('REQUESTED','CONFIRMED','DONE','NO_SHOW','CANCELLED'));
ALTER TABLE service_job ADD CHECK(status IN('REQUESTED','SCHEDULED','RECEIVED','IN_REPAIR','WAITING_PARTS','READY','RETURNED','CANCELLED'));
ALTER TABLE customer_ticket ADD CHECK(status IN('OPEN','IN_PROGRESS','RESOLVED','CLOSED'));
ALTER TABLE supplier ALTER COLUMN name SET NOT NULL;
ALTER TABLE purchase_receipt ALTER COLUMN supplier_id SET NOT NULL;
ALTER TABLE purchase_receipt ALTER COLUMN reference SET NOT NULL;
ALTER TABLE purchase_receipt ALTER COLUMN status SET NOT NULL;
ALTER TABLE purchase_receipt ALTER COLUMN actor_id SET NOT NULL;
ALTER TABLE purchase_receipt ALTER COLUMN created_at SET NOT NULL;
ALTER TABLE purchase_receipt_line ALTER COLUMN receipt_id SET NOT NULL;
ALTER TABLE purchase_receipt_line ALTER COLUMN variant_id SET NOT NULL;
ALTER TABLE purchase_receipt_line ALTER COLUMN unit_cost SET NOT NULL;
ALTER TABLE admin_quote ALTER COLUMN customer_id SET NOT NULL;
ALTER TABLE admin_quote ALTER COLUMN variant_id SET NOT NULL;
ALTER TABLE admin_quote ALTER COLUMN unit_price SET NOT NULL;
ALTER TABLE admin_quote ALTER COLUMN status SET NOT NULL;
ALTER TABLE admin_quote ALTER COLUMN issued_by_id SET NOT NULL;
ALTER TABLE admin_quote ALTER COLUMN created_at SET NOT NULL;
ALTER TABLE admin_quote ALTER COLUMN expires_at SET NOT NULL;
ALTER TABLE appointment ALTER COLUMN customer_id SET NOT NULL;
ALTER TABLE appointment ALTER COLUMN product_id SET NOT NULL;
ALTER TABLE appointment ALTER COLUMN customer_name SET NOT NULL;
ALTER TABLE appointment ALTER COLUMN phone SET NOT NULL;
ALTER TABLE appointment ALTER COLUMN kind SET NOT NULL;
ALTER TABLE appointment ALTER COLUMN status SET NOT NULL;
ALTER TABLE appointment ALTER COLUMN starts_at SET NOT NULL;
ALTER TABLE appointment ALTER COLUMN ends_at SET NOT NULL;
ALTER TABLE service_job ALTER COLUMN customer_id SET NOT NULL;
ALTER TABLE service_job ALTER COLUMN vehicle_id SET NOT NULL;
ALTER TABLE service_job ALTER COLUMN kind SET NOT NULL;
ALTER TABLE service_job ALTER COLUMN status SET NOT NULL;
ALTER TABLE service_job ALTER COLUMN issue SET NOT NULL;
ALTER TABLE service_job ALTER COLUMN labor_fee SET NOT NULL;
ALTER TABLE service_job ALTER COLUMN amount_received SET NOT NULL;
ALTER TABLE service_job ALTER COLUMN created_at SET NOT NULL;
ALTER TABLE service_job_line ALTER COLUMN job_id SET NOT NULL;
ALTER TABLE service_job_line ALTER COLUMN description SET NOT NULL;
ALTER TABLE service_job_line ALTER COLUMN unit_price SET NOT NULL;
ALTER TABLE handover_record ALTER COLUMN order_id SET NOT NULL;
ALTER TABLE handover_record ALTER COLUMN actor_id SET NOT NULL;
ALTER TABLE handover_record ALTER COLUMN receiver_name SET NOT NULL;
ALTER TABLE handover_record ALTER COLUMN receiver_phone SET NOT NULL;
ALTER TABLE handover_record ALTER COLUMN checklist_json SET NOT NULL;
ALTER TABLE handover_record ALTER COLUMN created_at SET NOT NULL;
ALTER TABLE customer_ticket ALTER COLUMN subject SET NOT NULL;
ALTER TABLE customer_ticket ALTER COLUMN status SET NOT NULL;
ALTER TABLE customer_ticket ALTER COLUMN created_at SET NOT NULL;
ALTER TABLE customer_ticket ALTER COLUMN updated_at SET NOT NULL;
ALTER TABLE ticket_message ALTER COLUMN ticket_id SET NOT NULL;
ALTER TABLE ticket_message ALTER COLUMN content SET NOT NULL;
ALTER TABLE ticket_message ALTER COLUMN created_at SET NOT NULL;
ALTER TABLE store_notification ALTER COLUMN recipient_id SET NOT NULL;
ALTER TABLE store_notification ALTER COLUMN title SET NOT NULL;
ALTER TABLE store_notification ALTER COLUMN content SET NOT NULL;
ALTER TABLE store_notification ALTER COLUMN created_at SET NOT NULL;
ALTER TABLE store_notification ALTER COLUMN email_status SET NOT NULL;
ALTER TABLE admin_audit ALTER COLUMN actor_id SET NOT NULL;
ALTER TABLE admin_audit ALTER COLUMN action SET NOT NULL;
ALTER TABLE admin_audit ALTER COLUMN resource SET NOT NULL;
ALTER TABLE admin_audit ALTER COLUMN created_at SET NOT NULL;
ALTER TABLE business_expense ALTER COLUMN amount SET NOT NULL;
ALTER TABLE business_expense ALTER COLUMN category SET NOT NULL;
ALTER TABLE business_expense ALTER COLUMN note SET NOT NULL;
ALTER TABLE business_expense ALTER COLUMN actor_id SET NOT NULL;
ALTER TABLE business_expense ALTER COLUMN created_at SET NOT NULL;

ALTER TABLE chat_order_draft ADD COLUMN cart_snapshot_json TEXT;
