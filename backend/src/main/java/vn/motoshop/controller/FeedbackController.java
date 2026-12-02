package vn.motoshop.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.validation.BindingResult;
import vn.motoshop.exception.ApiException;
import vn.motoshop.dto.*;
import vn.motoshop.service.*;

@Controller
@RequiredArgsConstructor
public class FeedbackController {
  private final ReviewService reviewService;

  @PostMapping("/products/{id}/reviews")
  @PreAuthorize("hasRole('CUSTOMER')")
  public String review(
      @PathVariable Long id, @Valid @ModelAttribute ReviewForm form,
      BindingResult binding, RedirectAttributes ra) {
    return save(id, form, binding, ra, false);
  }

  @PostMapping("/products/{id}/reviews/edit")
  @PreAuthorize("hasRole('CUSTOMER')")
  public String edit(
      @PathVariable Long id, @Valid @ModelAttribute ReviewForm form,
      BindingResult binding, RedirectAttributes ra) {
    return save(id, form, binding, ra, true);
  }

  private String save(Long id, ReviewForm form, BindingResult binding,
      RedirectAttributes ra, boolean edit) {
    if (binding.hasErrors()) {
      ra.addFlashAttribute("error", "Chọn từ 1 đến 5 sao và nhập nội dung đánh giá tối đa 2.000 ký tự.");
    } else {
      try {
        if (edit) reviewService.editForProduct(id, form);
        else reviewService.create(id, form);
        ra.addFlashAttribute("message", edit ? "Đã cập nhật đánh giá" : "Đã gửi đánh giá");
      } catch (ApiException ex) {
        ra.addFlashAttribute("error", ex.getMessage());
      }
    }
    return "redirect:/products/" + id + "#reviews";
  }
}
