package vn.motoshop.controller;

import jakarta.validation.Valid;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.dto.*;
import vn.motoshop.service.*;

@Controller
@RequestMapping("/account")
@PreAuthorize("hasRole('CUSTOMER')")
@RequiredArgsConstructor
public class CustomerBusinessController {
  private final StoreBusinessService store;
  private final CommerceOperationsService commerce;
  private final BusinessQueryService queries;
  private final WishlistService wishlist;
  private final ReviewService reviews;
  private final ChatOrderService chatOrders;
  private final NegotiatedQuoteService negotiated;
  private final SaleDocumentsService documents;

  private Instant instant(LocalDateTime value) {
    return value == null ? null : value.atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant();
  }

  @GetMapping
  public String home() {
    return "redirect:/account/addresses";
  }

  @GetMapping("/{resource}")
  public String page(@PathVariable String resource, Model model) {
    if (!Set.of("addresses", "wishlist", "reviews", "chat-orders", "quotes", "returns",
        "warranties").contains(resource)) throw vn.motoshop.exception.ApiException.notFound();
    model.addAttribute("resource", resource);
    switch (resource) {
      case "addresses":
        model.addAttribute("addresses", store.addresses());
        break;
      case "wishlist":
        model.addAttribute("wishlist", wishlist.list(0));
        break;
      case "reviews":
        model.addAttribute("reviews", reviews.mine());
        break;
      case "chat-orders":
        model.addAttribute("drafts", chatOrders.pending());
        break;
      default:
        model.addAttribute("rows", queries.mine(resource));
    }
    model.addAttribute("vehicles", commerce.vehicles());
    return "account/business";
  }

  @PostMapping("/addresses")
  public String address(
      @RequestParam(required = false) Long id, @Valid @ModelAttribute AddressForm form) {
    store.address(
        id,
        form.getReceiverName(),
        form.getReceiverPhone(),
        form.getFullAddress(),
        form.isDefaultAddress());
    return "redirect:/account/addresses";
  }

  @PostMapping("/addresses/{id}/delete")
  public String deleteAddress(@PathVariable Long id) {
    store.deleteAddress(id);
    return "redirect:/account/addresses";
  }

  @PostMapping("/wishlist")
  public String wishlist(
      @RequestParam Long productId, @RequestParam(required = false) Long variantId) {
    wishlist.save(new WishlistService.Input(productId, variantId));
    return "redirect:/account/wishlist";
  }

  @PostMapping("/wishlist/{id}/delete")
  public String deleteWishlist(@PathVariable String id) {
    wishlist.remove(id);
    return "redirect:/account/wishlist";
  }

  @PostMapping("/reviews/{id}/edit")
  public String review(@PathVariable String id, @Valid @ModelAttribute ReviewForm form) {
    reviews.edit(id, form);
    return "redirect:/account/reviews";
  }

  @PostMapping("/reviews/{id}/delete")
  public String deleteReview(@PathVariable String id) {
    reviews.delete(id);
    return "redirect:/account/reviews";
  }

  @PostMapping("/items/{id}/return")
  public String requestReturn(@PathVariable Long id, @Valid @ModelAttribute ReturnForm form) {
    store.requestReturn(id, form.getQuantity(), form.getReason(), form.getVehicleUnitIds());
    return "redirect:/account/returns";
  }

  @PostMapping("/items/{id}/warranty")
  public String warranty(@PathVariable Long id, @Valid @ModelAttribute WarrantyForm form) {
    store.warranty(id, form.getVehicleUnitId(), form.getIssue());
    return "redirect:/account/warranties";
  }

  @GetMapping("/orders/{id}/documents")
  public String document(@PathVariable Long id, Model model) {
    model.addAttribute("document", documents.document(id));
    return "order/documents";
  }

  @PostMapping("/quotes/{id}/prepare")
  public String prepareQuote(@PathVariable Long id) {
    return "redirect:/account/chat-orders/" + negotiated.prepare(id);
  }

  @GetMapping("/chat-orders/{id}")
  public String draft(@PathVariable UUID id, Model model) {
    ChatOrderService.View selected = null;
    for (ChatOrderService.View draft : chatOrders.pending())
      if (id.equals(draft.id())) selected = draft;
    if (selected == null) throw vn.motoshop.exception.ApiException.notFound();
    CheckoutForm form = new CheckoutForm();
    form.setRequestId(id);
    form.setOrderType(vn.motoshop.entity.OrderType.RETAIL);
    form.setPaymentMethod("CASH");
    form.setFulfillmentMethod(selected.quote().highValue() ? "PICKUP" : "DELIVERY");
    model.addAttribute("draft", selected);
    model.addAttribute("form", form);
    model.addAttribute("addresses", store.addresses());
    return "order/quote";
  }

  @PostMapping("/chat-orders/{id}/confirm")
  public String confirm(
      @PathVariable UUID id,
      @Valid @ModelAttribute CheckoutForm form,
      @RequestParam(required = false)
          @org.springframework.format.annotation.DateTimeFormat(
              iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME)
          LocalDateTime pickupLocal,
      @RequestParam(defaultValue = "false") boolean accepted,
      @RequestParam(defaultValue = "false") boolean highValueAcknowledged) {
    form.setPickupAt(instant(pickupLocal));
    OrderDto order =
        chatOrders.confirm(id, new ChatOrderService.Confirm(form, accepted, highValueAcknowledged));
    return "redirect:/orders/" + order.id();
  }

  @PostMapping("/chat-orders/{id}/cancel")
  public String cancelDraft(@PathVariable UUID id) {
    chatOrders.cancel(id);
    return "redirect:/account/chat-orders";
  }
}
