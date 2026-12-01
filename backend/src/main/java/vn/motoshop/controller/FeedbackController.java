package vn.motoshop.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.motoshop.dto.*;
import vn.motoshop.service.*;

@Controller
@RequiredArgsConstructor
public class FeedbackController {
  private final ReviewService reviewService;

  @PostMapping("/products/{id}/reviews")
  @PreAuthorize("hasRole('CUSTOMER')")
  public String review(
      @PathVariable Long id, @Valid @ModelAttribute ReviewForm form, RedirectAttributes ra) {
    reviewService.create(id, form);
    ra.addFlashAttribute("message", "Đã gửi đánh giá");
    return "redirect:/products/" + id;
  }

}
