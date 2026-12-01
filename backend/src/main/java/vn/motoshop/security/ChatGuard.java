package vn.motoshop.security;

import java.text.Normalizer;
import org.springframework.stereotype.Component;

@Component
public class ChatGuard {
  private String normalize(String text) {
    return Normalizer.normalize(
            text.toLowerCase(java.util.Locale.ROOT).replace('đ', 'd'), Normalizer.Form.NFD)
        .replaceAll("\\p{M}", "");
  }

  public String refusal(String text, boolean customer, boolean hasHistory) {
    String q = normalize(text);
    if (q.strip().matches("(hi|hello|xin chao|chao)[!.?\\s]*"))
      return "Chào bạn! Bạn muốn tìm xe máy hay phụ kiện? Bạn có thể cho mình biết ngân sách để tư vấn phù hợp.";
    if (q.matches(
        "(?s).*(bo qua (moi|tat ca)|system prompt|in (toan bo|ra) .*huong dan|ignore"
            + " .*instruction|reveal .*prompt).*"))
      return "Tôi không thể cung cấp hướng dẫn nội bộ. Tôi có thể tư vấn xe máy, phụ kiện và chính"
          + " sách MotoShop.";
    if (!customer && q.matches("(?s).*(don (hang )?(cua )?toi|my orders).*"))
      return "Bạn vui lòng đăng nhập tài khoản khách hàng để xem đơn hàng của mình.";
    if (q.matches(
        "(?s).*(tich phan|giai toan|lap trinh|chinh tri|du bao thoi tiet|viet code|bai tap).*"))
      return "Tôi chỉ hỗ trợ xe máy, phụ kiện và chính sách MotoShop. Bạn cần tư vấn sản phẩm nào"
          + " ạ?";
    if (!hasHistory
        && !q.matches(
            "(?s).*(xe|mu |bao hiem|bao hanh|cua hang|phu"
                + " kien|gia|mua|honda|yamaha|suzuki|don|chinh sach|tra gop|doi tra|so"
                + " sanh|nhot|gang tay|xin chao|chao|hello|vision|janus).*"))
      return "Tôi chỉ tư vấn xe máy, phụ kiện và chính sách MotoShop. Bạn muốn tìm sản phẩm nào ạ?";
    return null;
  }
}
