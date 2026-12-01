# V8 — kiểm tra PostgreSQL cloud thực tế

Ngày 23/11/2026, Asia/Saigon. Người dùng đã cho phép áp cloud/kiểm thử SQL V8. Chỉ dùng terminal; không Docker, không IDE.

## Trạng thái migration

Preflight chỉ đọc phát hiện **V8 đã có trong `public.flyway_schema_history`, success=true trước khi lượt này ghi bất kỳ DDL/DML nào**. PostgreSQL17.12, bảng order_item có15dòng. Vì vậy **không áp lại migration** và không tự sửa lịch sử/checksum. Không xác định ai/tiến trình nào đã áp V8 từ kết quả này.

Flyway SDK từ dependency hiện có chạy `validate()` với các file V1–V8 và V3 dev; **đạt**. Không gọi `migrate()`, không khởi động Spring backend/seed/import hoặc gọi AI. File V8 được giữ nguyên, bao gồm comment chờ duyệt của thời điểm soạn file, vì đã là migration có checksum.

Catalog SQL trên bảng ứng dụng xác nhận:

- color_code: nullable VARCHAR(40); color_name: nullable VARCHAR(80).
- `uq_order_item_product_color`: UNIQUE NULLS NOT DISTINCT(order_id,product_id,color_code); `pg_index.indnullsnotdistinct=true`.
- `ck_order_item_color_code`: constraint có trạng thái validated.
- Unique hai cột cũ: còn0.
- 15dòng hiện có vẫn có hai trường màu NULL; không suy đoán hoặc ghi bù màu cho đơn cũ.

## Các ca SQL thực tế

Tạo đúng schema **motoshop_test_v8_7cf018644cc7**, ghi marker run UUID trên server và manifest local trước khi tạo tài nguyên. Tạo bảng `order_item` bằng `LIKE public.order_item INCLUDING ALL` trong schema này: copy cấu trúc/index/check, không copy dữ liệu ứng dụng. LIKE không sao FK; lượt này kiểm constraint màu, không kiểm FK/checkout end-to-end.

Tất cả fixture dùng ID ghi rõ và bảng có tên schema đầy đủ, không sử dụng sequence/order/user/product của ứng dụng. Kết quả:

| Ca | Quan sát thực tế |
|---|---|
| Cùng đơn/sản phẩm, black và red | Cả hai insert thành công |
| Trùng đơn/sản phẩm/black | Bị chặn, SQLState23505 |
| Hai dòng NULL cùng đơn/sản phẩm | Dòng thứ hai bị chặn, SQLState23505 |
| Khác sản phẩm hoặc khác đơn | Insert thành công |
| Mã màu `RED!` | Bị chặn, SQLState23514 |
| Tên màu `Đen lúc đặt hàng` | Lưu và SELECT lại đúng Unicode |

Probe có **15 assertion PASS**, gồm catalog/checksum, các ca SQL, bảo toàn dữ liệu và kiểm quyền sở hữu cleanup. Đây không phải số test JUnit.

## Bảo toàn và cleanup

Toàn bộ15dòng order_item ứng dụng được kiểm bằng số dòng và SHA-256 của các trường ID/order/product/name/price/quantity/color trước/sau. Hash cả hai thời điểm:

`68b84d577d94bb41a19990a6776ffd7a9ae022d8b884fbdc7b77b3c5a5b75606`

Không INSERT/UPDATE/DELETE/TRUNCATE bảng ứng dụng, không sửa dữ liệu Mongo. DML fixture và bảng clone rollback; finally xác minh prefix, manifest đúng run và comment sở hữu rồi DROP đúng schema thử. Có shutdown hook dự phòng.

Manifest cuối: created=false, state=cleaned. Postcheck chỉ đọc xác nhận `test_schema_remaining=0`; không còn namespace của probe. Không dọn namespace cũ hoặc tài nguyên từ lượt khác.

## Lệnh và bằng chứng

- `java --class-path <PostgreSQL JDBC jar> .cache/V8Preflight.java`: exit0; log `.cache/v8-cloud-preflight.log`.
- `java @.cache/v8-java.args`: exit0; script `.cache/V8CloudSqlCheck.java`; log `.cache/v8-cloud-sql-check.log`; kết quả `.cache/v8-cloud-sql-evidence.json`.
- `java --class-path <PostgreSQL JDBC jar> .cache/V8Postcheck.java`: exit0; log `.cache/v8-cloud-postcheck.log`.
- Manifest: `.cache/test-namespaces/v8-7cf01864-4cc7-4c09-a2f6-1ce8d1957042.json`.

Credentials chỉ đọc trong tiến trình từ `.env`, không đưa vào command line/log/manifest. Classpath dùng dependency đã resolve của backend, không thêm plugin migration hoặc thay phiên bản.

**Giới hạn:** đã chứng minh schema/checksum/SQL constraint và khả năng lưu tên màu trên PostgreSQL cloud thật. Chưa chạy toàn bộ backend integration suite hoặc thao tác giỏ→checkout→hủy qua HTTP với Mongo thật ở lượt này. Kiểm snapshot tại service/hoàn kho và React đã có ở [biên bản tính năng màu](product-colors-validation.md), nhưng không đồng nhất chúng với SQL probe này.
