package vn.motoshop.controller;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.exception.ApiException;

@ControllerAdvice(basePackages = "vn.motoshop.controller")
public class WebExceptionHandler {
  @ExceptionHandler(ApiException.class)
  public String api(ApiException ex, Model model, HttpServletResponse response) {
    response.setStatus(ex.status().value());
    model.addAttribute("title", ex.status().value() + " - Yêu cầu không thành công");
    model.addAttribute("text", ex.getMessage());
    return "shop/info";
  }

  @ExceptionHandler({
    IllegalArgumentException.class,
    org.springframework.validation.BindException.class
  })
  public String invalid(Exception ex, Model model, HttpServletResponse response) {
    response.setStatus(400);
    model.addAttribute("title", "Dữ liệu không hợp lệ");
    model.addAttribute("text", "Kiểm tra lại thông tin đã nhập và thử lại.");
    return "shop/info";
  }
}
