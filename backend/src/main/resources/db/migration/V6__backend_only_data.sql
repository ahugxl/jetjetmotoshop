-- All business access goes through Spring Security, not Supabase Data API.
-- Use the table owner / a backend BYPASSRLS role for JDBC. No public policies.
DO $$
DECLARE
  table_name text;
  api_role text;
BEGIN
  FOREACH table_name IN ARRAY ARRAY['application_baseline','brand','category','product',
      'users','refresh_token','orders','order_item','consultation_request','vector_store']
  LOOP
    EXECUTE format('ALTER TABLE %I.%I ENABLE ROW LEVEL SECURITY', current_schema(), table_name);
    FOREACH api_role IN ARRAY ARRAY['anon','authenticated'] LOOP
      IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = api_role) THEN
        EXECUTE format('REVOKE ALL ON TABLE %I.%I FROM %I', current_schema(), table_name, api_role);
      END IF;
    END LOOP;
  END LOOP;
END $$;
