package vn.motoshop.service;

import java.text.NumberFormat;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Vietnamese labels and formatting for the shared store-operation tables. */
public final class BusinessPresentation {
  private BusinessPresentation() {}

  private static final Map<String, String> TITLES =
      Map.ofEntries(
          Map.entry("variants", "Phiên bản & tồn kho"),
          Map.entry("vehicles", "Xe trong kho"),
          Map.entry("stock", "Lịch sử nhập xuất kho"),
          Map.entry("receipts", "Nhập hàng"),
          Map.entry("prices", "Lịch sử thay đổi giá"),
          Map.entry("quotes", "Báo giá cho khách"),
          Map.entry("promotions", "Chương trình khuyến mãi"),
          Map.entry("profit", "Giá vốn & lợi nhuận"),
          Map.entry("counter", "Bán hàng tại quầy"),
          Map.entry("returns", "Yêu cầu đổi trả"),
          Map.entry("warranties", "Bảo hành"),
          Map.entry("addresses", "Sổ địa chỉ"),
          Map.entry("wishlist", "Sản phẩm yêu thích"),
          Map.entry("reviews", "Đánh giá của tôi"),
          Map.entry("chat-orders", "Xác nhận báo giá"));

  private static final Map<String, String> LABELS =
      Map.ofEntries(
          Map.entry("id", "Mã"),
          Map.entry("sku", "Mã hàng"),
          Map.entry("name", "Tên"),
          Map.entry("product_name", "Sản phẩm"),
          Map.entry("variant_name", "Phiên bản"),
          Map.entry("customer_name", "Khách hàng"),
          Map.entry("phone", "Điện thoại"),
          Map.entry("color_name", "Màu sắc"),
          Map.entry("size", "Kích cỡ"),
          Map.entry("price", "Giá bán"),
          Map.entry("unit_price", "Đơn giá thỏa thuận"),
          Map.entry("old_price", "Giá trước"),
          Map.entry("new_price", "Giá sau"),
          Map.entry("average_cost", "Giá vốn bình quân"),
          Map.entry("unit_cost", "Giá vốn nhập"),
          Map.entry("acquisition_cost", "Giá vốn xe"),
          Map.entry("stock_quantity", "Tồn có thể bán"),
          Map.entry("quantity", "Số lượng"),
          Map.entry("warranty_months", "Bảo hành (tháng)"),
          Map.entry("active", "Áp dụng"),
          Map.entry("status", "Trạng thái"),
          Map.entry("type", "Loại ưu đãi"),
          Map.entry("discount_value", "Mức ưu đãi"),
          Map.entry("start_at", "Bắt đầu"),
          Map.entry("end_at", "Kết thúc"),
          Map.entry("expires_at", "Hiệu lực đến"),
          Map.entry("created_at", "Ngày tạo"),
          Map.entry("changed_at", "Thời điểm thay đổi"),
          Map.entry("changed_by", "Người thay đổi"),
          Map.entry("issued_by", "Người lập"),
          Map.entry("actor_name", "Người thực hiện"),
          Map.entry("gift_quantity", "Số lượng quà"),
          Map.entry("gift_name", "Quà tặng"),
          Map.entry("note", "Ghi chú"),
          Map.entry("reason", "Lý do"),
          Map.entry("chassis_number", "Số khung"),
          Map.entry("engine_number", "Số máy"),
          Map.entry("product_name_snapshot", "Sản phẩm đã mua"),
          Map.entry("order_id", "Đơn hàng"),
          Map.entry("refund_amount", "Tiền hoàn"),
          Map.entry("amount", "Số tiền"),
          Map.entry("issue", "Vấn đề cần bảo hành"),
          Map.entry("resolution", "Kết quả xử lý"),
          Map.entry("resolved_at", "Ngày xử lý"),
          Map.entry("received_at", "Ngày tiếp nhận"),
          Map.entry("restocked", "Đã nhập lại kho"),
          Map.entry("receiver_name", "Người nhận"),
          Map.entry("receiver_phone", "Điện thoại nhận hàng"),
          Map.entry("full_address", "Địa chỉ"),
          Map.entry("default_address", "Địa chỉ mặc định"));

  private static final Map<String, String> VALUES =
      Map.ofEntries(
          Map.entry("OFFERED", "Đang chờ khách xác nhận"),
              Map.entry("ACCEPTED", "Khách đã chấp nhận"),
          Map.entry("WITHDRAWN", "Cửa hàng đã thu hồi"), Map.entry("DECLINED", "Khách đã từ chối"),
          Map.entry("EXPIRED", "Đã hết hạn"), Map.entry("PERCENTAGE", "Giảm phần trăm"),
          Map.entry("FIXED_AMOUNT", "Giảm số tiền"), Map.entry("GIFT", "Tặng phụ kiện"),
          Map.entry("AVAILABLE", "Sẵn sàng bán"), Map.entry("RESERVED", "Đã giữ cho đơn"),
          Map.entry("DELIVERED", "Đã bàn giao"), Map.entry("RETURN_INSPECTION", "Chờ kiểm tra"),
          Map.entry("WAITING_REPAIR", "Chờ sửa chữa"),
              Map.entry("SCRAPPED", "Đã loại khỏi kho bán"),
          Map.entry("PENDING", "Chờ xử lý"), Map.entry("RECEIVED", "Đã tiếp nhận"),
          Map.entry("IN_REPAIR", "Đang sửa chữa"), Map.entry("WAITING_PARTS", "Chờ linh kiện"),
          Map.entry("REPAIRED", "Đã sửa xong"), Map.entry("RETURNED", "Đã trả khách"),
          Map.entry("REJECTED", "Đã từ chối"), Map.entry("REFUNDED", "Đã hoàn tiền"),
          Map.entry("STOCK_RECEIPT", "Nhập hàng"), Map.entry("RECEIVE_VEHICLE", "Nhập xe"),
          Map.entry("TRANSFER_VARIANT", "Chuyển phiên bản"),
              Map.entry("ORDER_RESERVED", "Giữ hàng cho đơn"),
          Map.entry("GIFT_RESERVED", "Giữ quà tặng"),
              Map.entry("CANCEL_ORDER", "Hoàn kho do hủy đơn"),
          Map.entry("RESERVATION_EXPIRED", "Đơn hết hạn giữ hàng"),
              Map.entry("RETURN", "Nhập lại hàng trả"),
          Map.entry("RETURN_GIFT", "Nhập lại quà tặng"),
              Map.entry("VEHICLE_INSPECTION_RESTOCK", "Nhập lại xe đã kiểm tra"));

  public static String title(String resource) {
    return TITLES.getOrDefault(resource, "Quản lý cửa hàng");
  }

  public static boolean visible(String field) {
    return LABELS.containsKey(field);
  }

  public static String label(String field) {
    return LABELS.getOrDefault(field, "Thông tin");
  }

  public static String value(String field, Object value) {
    if (value == null || value.toString().isBlank()) return "—";
    if (value instanceof Boolean flag) return flag ? "Có" : "Không";
    if (Set.of(
                "price",
                "unit_price",
                "old_price",
                "new_price",
                "average_cost",
                "unit_cost",
                "acquisition_cost",
                "amount",
                "refund_amount")
            .contains(field)
        && value instanceof Number number) return money(number);
    Instant instant = null;
    if (value instanceof java.sql.Timestamp time) instant = time.toInstant();
    else if (value instanceof Instant time) instant = time;
    else if (value instanceof OffsetDateTime time) instant = time.toInstant();
    if (instant != null)
      return DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
          .withZone(ZoneId.of("Asia/Ho_Chi_Minh"))
          .format(instant);
    if (Set.of("status", "type", "reason").contains(field))
      return VALUES.getOrDefault(value.toString(), value.toString());
    return value.toString();
  }

  public static String money(Number value) {
    NumberFormat format = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"));
    format.setMaximumFractionDigits(0);
    format.setMinimumFractionDigits(0);
    return format.format(value) + " ₫";
  }

  public static String localTime(Object value) {
    if (value instanceof java.sql.Timestamp timestamp) return localTime(timestamp.toInstant());
    if (value instanceof Instant instant)
      return instant
          .atZone(ZoneId.of("Asia/Ho_Chi_Minh"))
          .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"));
    if (value instanceof OffsetDateTime time) return localTime(time.toInstant());
    return "";
  }
}
