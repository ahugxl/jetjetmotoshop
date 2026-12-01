INSERT INTO retired_feature_data(source_table,source_key,payload)
SELECT 'supplier',id::text,to_jsonb(s) FROM supplier s;
INSERT INTO retired_feature_data(source_table,source_key,payload)
SELECT 'purchase_receipt',id::text,to_jsonb(s) FROM purchase_receipt s;
INSERT INTO retired_feature_data(source_table,source_key,payload)
SELECT 'purchase_receipt_line',id::text,to_jsonb(s) FROM purchase_receipt_line s;
INSERT INTO retired_feature_data(source_table,source_key,payload)
SELECT 'handover_record',id::text,to_jsonb(s) FROM handover_record s;
INSERT INTO retired_feature_data(source_table,source_key,payload)
SELECT 'password_reset',id::text,to_jsonb(s) FROM password_reset s;
DROP TABLE purchase_receipt_line,purchase_receipt,supplier,handover_record,password_reset;
ALTER TABLE stock_movement ADD COLUMN receipt_key uuid UNIQUE;
ALTER TABLE stock_movement ADD COLUMN receipt_payload text;
ALTER TABLE stock_movement ADD COLUMN unit_cost numeric(15,2) CHECK(unit_cost>=0);
