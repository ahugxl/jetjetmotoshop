> Biên bản lịch sử. API CRUD của bản trước có thể đã bỏ khi chuyển Thymeleaf; xem [đường dẫn hiện tại](api-surface.md).

# Giai đoạn 9 — Khu quản trị React và dashboard

Ngày: 23/11/2026, Asia/Saigon. Nguồn kiểm chứng là code, lệnh chạy trong phiên và Supabase/MongoDB Atlas thật. Không dùng Docker, không reset database, không đổi mật khẩu tài khoản có sẵn.

## Đã triển khai

- `/admin`: layout riêng, sidebar theo role, trạng thái loading/lỗi/retry, bảng phân trang, dialog xác nhận, thông báo Toast, responsive. CUSTOMER bị chuyển `/403`; guest đến đăng nhập. ADMIN kế thừa SELLER. `/khu-nhan-vien` cũ chuyển sang `/admin`.
- Sản phẩm: danh sách, tạo/đọc/sửa/ẩn ARCHIVED; form chia fieldset SQL lõi và Mongo nội dung/thông số. Template xe có engineCc/transmission/fuelType/weightKg; phụ kiện có size/material/certification; thêm/xóa khóa riêng, kiểm khóa trùng/sai. Có description/features/colors/gallery/compatibleModels/tags/SEO và URL ảnh. Chưa có upload file ảnh.
- Update gửi version hiện tại; khi xung đột có nút đọc lại. DRAFT hiển thị luồng đồng bộ lại qua `PUT /api/admin/products/{id}/sync`. Không giả transaction xuyên SQL/Mongo. Chưa chủ động gây outage Mongo trên cloud để nghiệm thu lỗi DRAFT trong lượt này.
- Đơn hàng: danh sách/chi tiết snapshot, chỉ hiện chuyển trạng thái phù hợp COD/BANKING/DEPOSIT; xác nhận trước thay đổi, server kiểm tra lại. Tư vấn: phân trang, NEW→CONTACTED→DONE hoặc CANCELLED, có xác nhận.
- Bài viết: bổ sung controller `api/admin`, service `service`, request/DTO `dto`; CRUD Mongo, slug unique, ARTICLE/POLICY/FAQ, DRAFT/ACTIVE/ARCHIVED. Ẩn mềm, public chỉ ACTIVE. React hiển thị text an toàn; không render HTML thô. Sau thay đổi bài, ADMIN chạy reindex để cập nhật RAG. Chưa có optimistic version cho sửa bài đồng thời.
- Người dùng ADMIN: phân trang, đổi role, khóa/mở khóa, không tự khóa/hạ quyền; các kiểm tra vẫn ở server. Không thêm chức năng xóa user/password mặc định.
- Reindex ADMIN: dialog xác nhận, trạng thái busy giữ qua điều hướng, kết quả số lượng/lỗi; timeout5phút và thông báo tác vụ có thể còn chạy nếu mất kết nối. Không drop/reset hoặc đổi model/số chiều.

## Dashboard và hợp đồng thống kê

Dashboard SELLER chỉ gọi bán hàng. ADMIN thấy thêm nhóm hành vi; route `/admin/users`, `/admin/analytics`, `/admin/ai` có ProtectedRoute ADMIN và menu riêng, không chỉ ẩn bằng CSS.

Bổ sung `GET /api/admin/orders/stats?view=dashboard&from=ISO&to=ISO` → `{from,to,revenue:[{day,amount}],statuses:[{status,count}]}`. Mặc định7ngày, tối đa180ngày, truy vấn aggregate SQL. Request không có view vẫn trả danh sách đếm trạng thái cũ, không phá hợp đồng giai đoạn trước.

Do chưa có sổ giao dịch/paidAt, **doanh thu mô phỏng tính theo ngày tạo đơn ở Asia/Ho_Chi_Minh**: BANKING ở PAID/SHIPPING/DONE, COD khi DONE; DEPOSIT chỉ cộng depositAmount, RETAIL cộng totalAmount; loại CANCELLED/NEW. Không gọi đây là thu tiền thực tế hoặc doanh thu theo ngày trả tiền. UI có diễn giải, biểu đồ bar, trạng thái rỗng và bảng dữ liệu truy cập được.

Analytics ADMIN lấy đúng `/api/admin/analytics/{funnel,top-products,top-keywords,recommendation-ctr}`. Số liệu tracking có consent; PURCHASE là tạo đơn, không đồng nghĩa thu tiền. Top sản phẩm dùng productId đúng dữ liệu API; không tự đặt tên hoặc bịa dữ liệu khi thiếu. CTR hiển thị cả tử/mẫu số.

## Kiểm chứng cloud và trình duyệt

- Đọc SQL trước setup xác nhận admin1/seller1/customer1 chưa tồn tại. Bật seeder dev opt-in bằng password ngẫu nhiên qua environment tiến trình để tạo bộ demo chuẩn (thêm customer2/locked theo seeder có sẵn). `.env` không đổi, tài khoản cũ không bị reset. Mật khẩu thử chỉ nằm `.cache/phase9-roles.json` ignored, không ghi vào source/tài liệu.
- Backend :8089 health200/UP, OpenAPI59operations. Frontend thử :5179. Boot4.0.10, AI2.0.3, Java21.0.7; Gemini embedding768 chiều giữ nguyên.
- HTTP thật: customer1 vào stats/articles/users/analytics/reindex đều403. seller1 stats và articles200, users/funnel/top-products/top-keywords/CTR/reindex403. admin1 đọc tất cả200. Test UI xác nhận CUSTOMER `/admin` bị403 và SELLER không phát request users/analytics/ai khi mở dashboard; menu ADMIN đầy đủ.
- Bài viết API: tạo201/public200/sửa200/ẩn204/public sau ẩn404. Bài UI tạo và đọc công khai thành công. Đã sửa việc thông báo Toast chưa render ở layout admin và thêm label rõ cho select.
- Playwright Chrome headless: ba bài chính **3/3 PASS,55.4s**: role/menu; seller tạo/sửa xe+mũ và xem public, xử lý đơn COD NEW→SHIPPING→DONE cùng tư vấn NEW→CONTACTED→DONE; admin dashboard/bài viết/users và viewport390×844 không tràn ngang. Không có pageerror JavaScript trong các luồng được kiểm tra.
- Bài riêng Users **1/1 PASS,13.5s**: tạo tài khoản PHASE9 riêng, khóa, đổi SELLER, mở khóa rồi trả về CUSTOMER; không thay role/khóa tài khoản thật khác. Bài kiểm tra sau cùng còn xác nhận form bài mới mở lại không giữ nội dung cũ.
- Sản phẩm cuối dùng nghiệm thu: xe **#76** với engineCc155/transmission vô cấp và mũ **#77** với sizeXL/material sợi carbon/certificationECE22.06; đều ACTIVE, detailsAvailable=true, hiển thị public. Các lần thử trước tạo thêm sản phẩm có nhãn PHASE9; chỉ ẩn sản phẩm thử cũ #71 (HTTP204, public404), giữ #76/#77.
- Bấm nút Reindex bằng ADMIN qua trình duyệt thật: **1/1 PASS, khoảng1.3phút**, xử lý77sản phẩm/15bài ở thời điểm chạy. Đây là embedding thật, không replay/mock.
- Sau reindex, query `xe tay ga 155cc Cobalt xanh coban ABS đi làm` trả #76, mode=semantic, similarity~0.7538; query `mũ bảo hiểm fullface sợi carbon Nebula tím ngân hà` trả #77, mode=semantic, similarity~0.7601. Kiểm tra type đúng MOTORBIKE/ACCESSORY. Scores/số lượng là snapshot quan sát, không benchmark hoặc cam kết thứ tự.
- Gemini chat đã hết quota ngày ở Giai đoạn8; không gọi lại chat trong nghiệm thu này. Quota embedding riêng vẫn phục vụ reindex/search thành công. Không đổi provider để né quota.

## Lệnh và kết quả tự động

Trong frontend: `npm run build`, `npm run lint` exit0; `npm test` **27/27 PASS,7file**. Test mới kiểm các luồng chuyển trạng thái COD/BANKING/DEPOSIT và terminal.

Trong backend (JDK21): `mvnw.cmd -q -Dmaven.repo.local=../.cache/maven-repository test` exit0; **97ca,0failures,0errors,76skipped — 21ca thực thi đạt**. Testcontainers bị bỏ qua vì Docker không khả dụng; không coi tất cả97ca đã chạy. Năm test mới chứng minh method-security CUSTOMER bị chặn, SELLER/ADMIN được phép, slug trùng bị chặn, archive giữ document và validation range180ngày. Một assertion ban đầu đếm nhầm tương tác khởi tạo JdbcTemplate của Spring đã sửa và chạy lại toàn bộ.

Frontend formatter và `git diff --check` đạt sau sửa cuối. Node hiện22.12.0 thấp hơn engines>=22.13.0; các lệnh vẫn thực thi, nên dùng Node>=22.13.0 khi chạy lại. Build còn warning annotation dependency Zod, không phải lỗi build.

## Bằng chứng và chạy lại

- [Dashboard desktop](screenshots/phase9-dashboard-desktop.png), [Products mobile](screenshots/phase9-products-mobile.png).
- Source E2E: `frontend/e2e/admin.e2e.ts`. Các lượt test độc lập: `playwright test admin.e2e.ts` cho3bài chính tại thời điểm chạy; `--grep 'phase9 admin user controls'` và opt-in `E2E_REINDEX=1 --grep 'phase9 reindex'` cho2bài bổ sung. Suite hiện có4bài thường và1bài reindex opt-in. Reindex/CRUD test có ghi dữ liệu demo và gọi embedding thật khi bật cờ; không chạy trên production.
- Lệnh `npm run test:admin` dùng E2E_BASE_URL trỏ đúng Vite và E2E_DEMO_PASSWORD của bộ demo hiện hữu (hoặc file local ignored nói trên). Bài reindex cần kết quả tạo sản phẩm từ bài seller trước đó, lưu `.cache/phase9-created-products.json`.
- Backend cloud test chạy dev,gemini,EMBEDDING_DIMENSIONS=768,SERVER_PORT=8089,VECTOR_INDEX_ON_STARTUP=false. Vite API_PROXY_TARGET=http://127.0.0.1:8089,port5179. CORS của tiến trình test cho localhost5173 và127.0.0.1:5179. Không lưu password/key vào biến VITE_.
- Snapshot/log ignored: phase9-api-proof.json, phase9-final-evidence.json, phase9-reindex-proof.json, phase9-archive-proof.json, phase9-backend-final.log, phase9-build-final.log, phase9-lint-final.log, phase9-front-tests-final.log và các thư mục Playwright dưới `.cache`. Dữ liệu thử mang PHASE9/phase9_; giao dịch và hành vi đều mô phỏng. Chưa kiểm thiết bị mobile vật lý, fault injection cloud hay nhiều backend instance.
