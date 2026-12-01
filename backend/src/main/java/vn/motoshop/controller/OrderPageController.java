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
import vn.motoshop.dto.CartDto;
import vn.motoshop.exception.ApiException;
import java.math.BigDecimal;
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
    CartDto cart = webCartService.get();
    CheckoutForm checkoutForm = new CheckoutForm();
    checkoutForm.setRequestId(UUID.randomUUID());
    checkoutForm.setOrderType(OrderType.RETAIL);
    checkoutForm.setPaymentMethod("CASH");
    if (pickupOnly(cart)) checkoutForm.setFulfillmentMethod("PICKUP");
    model.addAttribute("form", checkoutForm);
    checkoutModel(cart, model);
    return "order/checkout";
  }

  private boolean pickupOnly(CartDto cart) {
    if (cart.totalAmount().compareTo(new BigDecimal("20000000")) >= 0) return true;
    for (CartDto.Item item : cart.items()) if (item.type() == ProductType.MOTORBIKE) return true;
    return false;
  }

  private void checkoutModel(CartDto cart, Model model) {
    model.addAttribute("cart", cart);
    model.addAttribute("addresses", storeBusinessService.addresses());
    model.addAttribute("pickupOnly", pickupOnly(cart));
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
    model.addAttribute("pickupLocal", pickupLocal);
    if (result.hasErrors()) {
      checkoutModel(webCartService.get(), model);
      return "order/checkout";
    }
    try {
      webCartService.get();
      OrderDto order = checkoutService.place(form);
      return "redirect:/orders/" + order.id();
    } catch (ApiException | IllegalArgumentException exception) {
      result.reject("checkout", exception.getMessage());
      checkoutModel(webCartService.get(), model);
      model.addAttribute("pickupLocal", pickupLocal);
      return "order/checkout";
    }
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
    try {
      orderService.cancelMine(id);
      ra.addFlashAttribute("message", "Đã hủy đơn");
    } catch (ApiException | IllegalArgumentException exception) {
      if (exception instanceof ApiException apiException
          && apiException.status() != org.springframework.http.HttpStatus.CONFLICT) throw apiException;
      ra.addFlashAttribute("error", exception.getMessage());
    }
    return "redirect:/orders/" + id;
  }

}
