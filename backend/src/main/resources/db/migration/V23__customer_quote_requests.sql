CREATE TABLE quote_request (
 id BIGSERIAL PRIMARY KEY,
 customer_id BIGINT NOT NULL REFERENCES users(id),
 variant_id BIGINT NOT NULL REFERENCES product_variant(id),
 message TEXT NOT NULL CHECK (length(message) BETWEEN 5 AND 1000),
 status VARCHAR(20) NOT NULL DEFAULT 'REQUESTED' CHECK (status IN ('REQUESTED','QUOTED','CLOSED')),
 quote_id BIGINT REFERENCES admin_quote(id),
 created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 responded_at TIMESTAMPTZ,
 CHECK ((status = 'QUOTED' AND quote_id IS NOT NULL) OR status <> 'QUOTED')
);
CREATE UNIQUE INDEX quote_request_one_pending ON quote_request(customer_id,variant_id) WHERE status='REQUESTED';
CREATE INDEX quote_request_customer ON quote_request(customer_id,created_at DESC);
CREATE TABLE starter_business_state (id VARCHAR(80) PRIMARY KEY, completed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP);
