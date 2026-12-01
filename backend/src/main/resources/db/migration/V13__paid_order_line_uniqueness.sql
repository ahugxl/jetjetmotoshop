-- Pending review: not applied to cloud. Existing roles and migrations retained.
-- Quà có thể có nhiều dòng theo nguồn; dòng hàng mua không được trùng lựa chọn.
CREATE UNIQUE INDEX uq_paid_order_selection ON order_item
 (order_id,product_id,variant_id,color_code) NULLS NOT DISTINCT WHERE gift=false;
