# Tracking — bổ sung frontend và nghiệm thu (bản nháp)

Hợp nhất với docs/tracking.md sau commit; tài liệu cũ còn câu SDK chưa xây cần thay bằng trạng thái thực tế.

SDK React ở features/tracking: anonymousId localStorage, sessionId theo phiên; mặc định tắt. Consent banner gọi API cấp proof HttpOnly; queue tối đa100, flush5giây/20event, mỗi batch tối đa50; retry giữ eventId, tối đa3lần gửi. pagehide dùng sendBeacon; Beacon không có Bearer nên không tự coi là sự kiện user đã xác thực. Thu hồi consent tăng epoch và xóa queue, không requeue request cũ. Dwell đo thời gian xem, impression dùng IntersectionObserver; gắn search/filter/click gợi ý. Sự kiện nghiệp vụ PURCHASE/ADD_TO_CART/CHAT_QUESTION do server phát, client không được giả.

Đăng nhập gửi anonymousId; chỉ gộp khi proof đúng và identity chưa thuộc người khác. Body userId không quyết định danh tính. Logout xóa proof và quay danh tính guest để không trộn người dùng chung máy. Tắt consent chặn cả event client/server; không tự bật lại khi login. Xóa lịch sử/profile không để builder tái tạo từ snapshot cũ.

Giảm PII: bỏ query/fragment URL, giới hạn và che mẫu email/SĐT phổ biến trong keyword/User-Agent; không phải DLP hoàn chỉnh. CHAT_QUESTION chỉ metadata, không nội dung chat. Tránh gửi tên/email/SĐT vào từ khóa.

Profile weight/half-life từ application.properties, half-life14ngày, cửa sổ180ngày. Scheduler5phút và PURCHASE/link có thể build; không cam kết gợi ý đổi ngay từng click. Đo phễu/CTR theo semantics API, PURCHASE là tạo đơn mô phỏng, không thu tiền.

Kịch bản test cần chạy sau commit: guest xem → cookie/event lưu; retry batch không nhân bản; anonymousId bị đánh cắp không merge; login đúng proof merge; opt-out accepted0 và không server event; hai builder/delete race không hồi sinh; recommendation loại ARCHIVED và dùng giá SQL mới. Explain userId/ts phải quan sát IXSCAN, không khẳng định trước khi chạy.
