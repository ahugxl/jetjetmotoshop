# Demo 10 phút — bản nháp

Chuẩn bị trước: health UP cả DB, ba tài khoản đúng role, catalog đủ tồn kho, hai sản phẩm có specs khác nhau, đã reindex bằng ADMIN, consent đã reset ở trình duyệt demo. Không đưa password/key lên màn hình hoặc mở .env. Kiểm quota chat trước buổi trình bày; không gọi thử liên tục. Không tính thời gian reindex vào 10phút vì tùy quota.

| Mốc | Thao tác | Điều cần chứng minh |
|---|---|---|
| 0:00–1:00 | Trang chủ, lọc xe/phụ kiện, mở xe và mũ | React responsive, SQL giá/tồn kho + Mongo specs hai cấu trúc |
| 1:00–2:00 | Cho xem sơ đồ phân bổ; chỉ mở query không chứa secret | Hai DB thật, FK/transaction SQL, nội dung linh hoạt Mongo |
| 2:00–3:00 | Guest đồng ý consent, xem2–3xe, search/click gợi ý | Tracking có proof, batch và sự kiện Mongo; không chỉ console |
| 3:00–4:00 | Login customer, reload, /admin bị403 | JWT+refresh, route và server role; guest merge đã xác minh |
| 4:00–5:00 | Thêm phụ kiện, checkout COD, xem/hủy đơn | Luồng React/SQL hoàn chỉnh; thanh toán có nhãn mô phỏng |
| 5:00–6:00 | Chờ/build profile trước demo, quay Home, đối chiếu profile | Tracking→profile decay→gợi ý; không cam kết đổi chỉ sau1click |
| 6:00–7:30 | Hỏi tư vấn xe/ngân sách và chính sách, mở card/source | Vector chatbot RAG + tool lấy giá hiện tại, SSE, memory |
| 7:30–8:30 | SELLER vào admin, xem sales/đơn/sản phẩm | Không có Users/Behavior/Reindex; server chặn URL trực tiếp |
| 8:30–9:30 | ADMIN dashboard behavior/Users/Reindex | Full role, hai nhóm biểu đồ, dữ liệu aggregate thật |
| 9:30–10:00 | Mở báo cáo kiểm thử và giới hạn | Test pass/skip thật, mock vs live, rủi ro còn lại |

Nếu model429/503: hiển thị lỗi, dùng clip/ảnh bằng chứng đã ghi đúng ngày hoặc replay có nhãn để giải thích UI; tuyên bố rõ chưa demo được model live, không nói replay chứng minh chất lượng chatbot. Nếu không có profile mới thì hiển thị trace/profile thật và diễn giải scheduler, không giả thay đổi thứ tự.
