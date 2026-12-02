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
  private final QuoteRequestService quoteRequests;
  private final SaleDocumentsService documents;

  private Instant instant(LocalDateTime value) {
    return value == null ? null : value.atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant();
  }

  @GetMapping
  public String home() {
    return "redirect:/account/addresses";
  }

  @GetMapping("/{resource}")
  public String page(@PathVariable String resource, @RequestParam(required=false) UUID draft, Model model) {
    if (!Set.of("addresses", "wishlist", "reviews", "chat-orders", "quotes", "returns",
        "warranties").contains(resource)) throw vn.motoshop.exception.ApiException.notFound();
    if ("quotes".equals(resource)) {
      if (draft!=null) draft(draft,model);
      model.addAttribute("offers",quoteRequests.offers());
      model.addAttribute("requests",quoteRequests.mine());
      return "account/quotes";
    }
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

  @GetMapping("/items")
  public String legacyItems() { return "redirect:/orders"; }

  @PostMapping("/items/{id}/return")
  public String requestReturn(@PathVariable Long id, @Valid @ModelAttribute ReturnForm form,org.springframework.web.servlet.mvc.support.RedirectAttributes flash) {
    store.requestReturn(id, form.getQuantity(), form.getReason(), form.getVehicleUnitIds());
    flash.addFlashAttribute("message","Đã gửi yêu cầu trả hàng. Cửa hàng sẽ tiếp nhận và kiểm tra.");
    return "redirect:/account/returns";
  }

  @PostMapping("/items/{id}/warranty")
  public String warranty(@PathVariable Long id, @Valid @ModelAttribute WarrantyForm form,org.springframework.web.servlet.mvc.support.RedirectAttributes flash) {
    store.warranty(id, form.getVehicleUnitId(), form.getIssue());
    flash.addFlashAttribute("message","Đã gửi yêu cầu bảo hành. Theo dõi kết quả tại trang Bảo hành.");
    return "redirect:/account/warranties";
  }

  @GetMapping("/orders/{id}/documents")
  public String document(@PathVariable Long id, Model model) {
    model.addAttribute("document", documents.document(id));
    return "order/documents";
  }

  @PostMapping("/quote-requests")
  public String requestQuote(@Valid @ModelAttribute QuoteRequestForm form,org.springframework.web.servlet.mvc.support.RedirectAttributes flash) {
    quoteRequests.request(form);
    flash.addFlashAttribute("message","Đã gửi yêu cầu. Cửa hàng sẽ phản hồi tại trang Báo giá của tôi.");
    return "redirect:/account/quotes";
  }

  @PostMapping("/quotes/{id}/prepare")
  public String prepareQuote(@PathVariable Long id) {
    return "redirect:/account/quotes?draft=" + negotiated.prepare(id);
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
    List<StoreBusinessService.AddressView> addresses=store.addresses();
    for(StoreBusinessService.AddressView address:addresses)if(address.defaultAddress()){
      form.setCustomerName(address.receiverName());form.setPhone(address.receiverPhone());
      form.setAddress(selected.quote().highValue()?"Nhận tại cửa hàng":address.fullAddress());
    }
    model.addAttribute("addresses", addresses);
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
  @ExceptionHandler({vn.motoshop.exception.ApiException.class,org.springframework.validation.BindException.class})
  public String businessError(Exception exception,org.springframework.web.servlet.mvc.support.RedirectAttributes flash,
      jakarta.servlet.http.HttpServletRequest request,jakarta.servlet.http.HttpServletResponse response,Model model) {
    if(exception instanceof vn.motoshop.exception.ApiException api && api.status()!=org.springframework.http.HttpStatus.CONFLICT && api.status()!=org.springframework.http.HttpStatus.BAD_REQUEST){
      response.setStatus(api.status().value());model.addAttribute("view",new StorefrontAdvice.Presentation(request.getRequestURI(),Map.of()));model.addAttribute("title","Không tìm thấy nội dung");model.addAttribute("text",api.getMessage());return "shop/info";
    }
    flash.addFlashAttribute("error",exception instanceof vn.motoshop.exception.ApiException ? exception.getMessage():"Vui lòng kiểm tra các ô bắt buộc và thông tin nhận hàng.");
    String path=request.getRequestURI().substring(request.getContextPath().length());
    String[] segments=path.split("/");
    if(segments.length>=5 && "items".equals(segments[2])) {
      Long orderId=segments[3].matches("[0-9]{1,18}")?store.customerOrderForItem(Long.valueOf(segments[3])):null;
      return orderId==null?"redirect:/orders":"redirect:/orders/"+orderId+"#after-sales";
    }
    String resource=segments.length>2?segments[2]:"addresses";
    return "redirect:/account/"+(Set.of("quote-requests","quotes","chat-orders").contains(resource)?"quotes":resource);
  }

}
