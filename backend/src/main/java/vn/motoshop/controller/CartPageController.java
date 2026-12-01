package vn.motoshop.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.motoshop.dto.CartItemForm;
import vn.motoshop.service.WebCartService;

@Controller
@RequestMapping("/cart")
@RequiredArgsConstructor
public class CartPageController {
  private final WebCartService webCartService;

  @GetMapping
  public String view(Model model) {
    model.addAttribute("cart", webCartService.get());
    return "cart/view";
  }

  @PostMapping("/add")
  public String add(@Valid @ModelAttribute CartItemForm item, RedirectAttributes ra) {
    webCartService.add(item.toRequest());
    ra.addFlashAttribute("message", "Đã thêm vào giỏ hàng");
    return "redirect:/cart";
  }

  @PostMapping("/update")
  public String update(
      @RequestParam Long productId,
      @RequestParam int quantity,
      @RequestParam(required = false) String colorCode,
      @RequestParam(required = false) Long variantId) {
    webCartService.update(productId, quantity, colorCode, variantId);
    return "redirect:/cart";
  }

  @PostMapping("/remove/{id}")
  public String remove(
      @PathVariable Long id,
      @RequestParam(required = false) String colorCode,
      @RequestParam(required = false) Long variantId) {
    webCartService.update(id, 0, colorCode, variantId);
    return "redirect:/cart";
  }
}
