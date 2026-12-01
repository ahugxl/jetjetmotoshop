package vn.motoshop.controller;

import java.util.*;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.motoshop.dto.CheckoutForm;
import vn.motoshop.dto.OrderDto;
import vn.motoshop.entity.*;
import vn.motoshop.service.*;

@Controller
@RequiredArgsConstructor
public class OrderPageController {
  private final WebCartService webCartService;
  private final CheckoutService checkoutService;
  private final OrderService orderService;
  private final StoreBusinessService storeBusinessService;

  @GetMapping("/checkout")
  public String checkout(Model model) {
    model.addAttribute("cart", webCartService.get());
    CheckoutForm checkoutForm = new CheckoutForm();
    checkoutForm.setRequestId(UUID.randomUUID());
    checkoutForm.setOrderType(OrderType.RETAIL);
    checkoutForm.setPaymentMethod("CASH");
    model.addAttribute("form", checkoutForm);
    model.addAttribute("addresses", storeBusinessService.addresses());
    return "order/checkout";
  }

  @PostMapping("/checkout")
  public String place(
      @Valid @ModelAttribute("form") CheckoutForm form,
      BindingResult result,
      Model model,
      @RequestParam(required = false)
          @org.springframework.format.annotation.DateTimeFormat(
              iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME)
          java.time.LocalDateTime pickupLocal) {
    if (pickupLocal != null)
      form.setPickupAt(pickupLocal.atZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).toInstant());
    if (result.hasErrors()) {
      model.addAttribute("cart", webCartService.get());
      model.addAttribute("addresses", storeBusinessService.addresses());
      return "order/checkout";
    }
    webCartService.get();
    OrderDto order = checkoutService.place(form);
    return "redirect:/orders/" + order.id();
  }

  @GetMapping("/orders")
  public String mine(@RequestParam(defaultValue = "0") int page, Model model) {
    model.addAttribute("result", orderService.mine(Math.max(0, page), 20));
    return "order/list";
  }

  @GetMapping("/orders/{id}")
  public String detail(@PathVariable Long id, Model model) {
    model.addAttribute("order", orderService.mine(id));
    return "order/detail";
  }

  @PostMapping("/orders/{id}/cancel")
  public String cancel(@PathVariable Long id, RedirectAttributes ra) {
    orderService.cancelMine(id);
    ra.addFlashAttribute("message", "Đã hủy đơn");
    return "redirect:/orders/" + id;
  }

}
