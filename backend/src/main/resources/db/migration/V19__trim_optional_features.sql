ALTER TABLE payment ADD COLUMN voided boolean NOT NULL DEFAULT false;
ALTER TABLE refund ADD COLUMN voided boolean NOT NULL DEFAULT false;
ALTER TABLE vehicle_unit ADD COLUMN recovered_at timestamptz;
UPDATE payment SET voided=true WHERE id IN (SELECT payment_id FROM cash_adjustment WHERE payment_id IS NOT NULL);
UPDATE refund SET voided=true WHERE id IN (SELECT refund_id FROM cash_adjustment WHERE refund_id IS NOT NULL);
UPDATE vehicle_unit u SET recovered_at=v.at FROM
 (SELECT vehicle_unit_id,max(inspected_at) AS at FROM vehicle_inspection WHERE status='AVAILABLE' GROUP BY vehicle_unit_id) v
 WHERE u.id=v.vehicle_unit_id;
DO $$ BEGIN
 IF to_regclass(quote_ident(current_schema())||'.vector_store') IS NOT NULL THEN
  EXECUTE format('DELETE FROM %I.vector_store WHERE metadata->>''type'' IN (''ARTICLE'',''FAQ'',''POLICY'',''article'')',current_schema());
 END IF;
END $$;
CREATE TABLE retired_feature_data (
 source_table text NOT NULL, source_key text NOT NULL,
 payload jsonb NOT NULL, archived_at timestamptz NOT NULL DEFAULT now(),
 PRIMARY KEY(source_table,source_key)
);
ALTER TABLE retired_feature_data ENABLE ROW LEVEL SECURITY;
DO $$
DECLARE t text;
BEGIN
 FOREACH t IN ARRAY ARRAY['ticket_message','customer_ticket','service_cash_entry','service_job_history','service_job_line','service_job','appointment','consultation_request','store_notification','admin_audit','order_status_history','warranty_history','fulfillment_event','media_asset','business_expense','cash_adjustment','inventory_check','vehicle_inspection','order_return_inspection'] LOOP
  EXECUTE format('INSERT INTO retired_feature_data(source_table,source_key,payload) SELECT %L,id::text,to_jsonb(row) FROM %I row',t,t);
 END LOOP;
END $$;
DROP TABLE ticket_message, customer_ticket, service_cash_entry, service_job_history, service_job_line, service_job, appointment, consultation_request, store_notification, admin_audit, order_status_history, warranty_history, fulfillment_event, media_asset, business_expense, cash_adjustment, inventory_check, vehicle_inspection, order_return_inspection;
