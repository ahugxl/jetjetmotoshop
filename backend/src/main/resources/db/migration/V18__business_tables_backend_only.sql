-- These tables were introduced after V6. Keep customer, payment and chat records
-- behind Spring Security rather than exposing them through the Supabase Data API.
DO $$
DECLARE
  business_table text;
  api_role text;
BEGIN
  FOREACH business_table IN ARRAY ARRAY[
    'product_color_stock', 'address', 'product_variant', 'vehicle_unit',
    'stock_movement', 'price_history', 'promotion', 'payment', 'refund',
    'order_status_history', 'return_request', 'warranty_claim', 'outbox_event',
    'return_vehicle_unit', 'vehicle_assignment', 'applied_promotion',
    'password_reset', 'chat_order_draft', 'supplier', 'purchase_receipt',
    'purchase_receipt_line', 'admin_quote', 'appointment', 'service_job',
    'service_job_line', 'handover_record', 'customer_ticket', 'ticket_message',
    'store_notification', 'admin_audit', 'business_expense',
    'service_cash_entry', 'service_job_history', 'cash_adjustment',
    'fulfillment_event', 'inventory_check', 'order_return_inspection',
    'vehicle_inspection', 'warranty_history', 'media_asset'
  ] LOOP
    EXECUTE format('ALTER TABLE %I.%I ENABLE ROW LEVEL SECURITY', current_schema(), business_table);
    FOREACH api_role IN ARRAY ARRAY['anon', 'authenticated'] LOOP
      IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = api_role) THEN
        EXECUTE format('REVOKE ALL ON TABLE %I.%I FROM %I', current_schema(), business_table, api_role);
      END IF;
    END LOOP;
  END LOOP;
END $$;
