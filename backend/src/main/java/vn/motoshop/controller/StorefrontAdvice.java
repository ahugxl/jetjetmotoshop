package vn.motoshop.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import vn.motoshop.service.MediaService;

@ControllerAdvice
@RequiredArgsConstructor
public class StorefrontAdvice {
  private final MediaService media;

  @ModelAttribute("view")
  public Presentation presentation(HttpServletRequest request) {
    return new Presentation(request.getRequestURI(), media.urls());
  }

  public static class Presentation {
    private final String path;
    private final Map<String, String> urls;
    public Presentation(String path, Map<String, String> urls) {
      this.path = path;
      this.urls = urls == null ? Map.of() : urls;
    }
    public boolean isAdmin() { return path.startsWith("/admin"); }
    public String title(String resource) { return vn.motoshop.service.BusinessPresentation.title(resource); }
    public boolean visible(String field) { return vn.motoshop.service.BusinessPresentation.visible(field); }
    public String label(String field) { return vn.motoshop.service.BusinessPresentation.label(field); }
    public String value(String field, Object value) { return vn.motoshop.service.BusinessPresentation.value(field, value); }
    public String localTime(Object value) { return vn.motoshop.service.BusinessPresentation.localTime(value); }
    public String image(String source) {
      if (source == null || source.isBlank()) return "/art/accessory.svg";
      return urls.getOrDefault(source, source);
    }
    public String status(String status) {
      return switch (status) {
        case "NEW" -> "Chờ xác nhận";
        case "CONFIRMED" -> "Đã xác nhận";
        case "PAID" -> "Đã thanh toán";
        case "SHIPPING" -> "Đang giao";
        case "READY_FOR_PICKUP" -> "Sẵn sàng nhận tại cửa hàng";
        case "DONE" -> "Hoàn thành";
        case "CANCELLED" -> "Đã hủy";
        case "DELIVERY_FAILED" -> "Giao thất bại";
        case "NO_SHOW" -> "Khách chưa đến nhận";
        case "RETURN_INSPECTION" -> "Kiểm tra hàng nhận lại";
        default -> status;
      };
    }
  }
}
