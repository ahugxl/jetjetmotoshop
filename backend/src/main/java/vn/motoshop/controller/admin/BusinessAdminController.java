package vn.motoshop.controller.admin;

import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.motoshop.dto.*;
import vn.motoshop.security.CurrentUser;
import vn.motoshop.service.*;

@Controller
@RequestMapping("/admin/business")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class BusinessAdminController {
  private final BusinessQueryService queries;
  private final InventoryPageService inventory;
  private final QuoteRequestService quoteRequests;
  private final CommerceOperationsService commerce;
  private final StoreBusinessService store;
  private final LifecycleService lifecycle;
  private final CounterSalesService counter;
  private final NegotiatedQuoteService quotes;
  private final ReviewService reviews;
  private final MediaService media;
  private final CurrentUser current;
  private final SaleDocumentsService documents;

  private Instant instant(LocalDateTime value) {
    return value == null ? null : value.atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant();
  }

  private String back(String resource) {
    if (Set.of("variants","vehicles","stock","receipts").contains(resource))
      return "redirect:/admin/business/inventory?section="+("receipts".equals(resource)?"stock":resource);
    return "redirect:/admin/business/" + resource;
  }

  @GetMapping
  public String home() {
    return back("variants");
  }

  @GetMapping("/inventory")
  public String inventory(@RequestParam(defaultValue="variants") String section,
      @RequestParam(defaultValue="") String q,@RequestParam(defaultValue="false") boolean all,
      @RequestParam(defaultValue="0") int page,Model model) {
    model.addAttribute("resource","variants"); model.addAttribute("section",section);
    model.addAttribute("q",q); model.addAttribute("all",all);
    model.addAttribute("listing",inventory.search(section,q,all,page));
    model.addAttribute("choices",commerce.choices()); model.addAttribute("requestKey",UUID.randomUUID());
    return "admin/inventory";
  }

  @PostMapping("/quote-requests/{id}/respond")
  public String respondQuote(@PathVariable Long id,@RequestParam BigDecimal unitPrice,
      @RequestParam @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME) LocalDateTime expiresAt,
      @RequestParam(defaultValue="") String note) {
    quoteRequests.respond(id,new NegotiatedQuoteService.Offer(null,null,1,unitPrice,instant(expiresAt),note));
    return back("quotes");
  }

  @GetMapping("/{resource}")
  public String page(
      @PathVariable String resource, @RequestParam(defaultValue = "0") int page,
      @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate to,
      Model model)
      throws java.io.IOException {
    if (!Set.of("variants", "vehicles", "stock", "prices", "returns", "warranties",
        "promotions", "counter", "receipts", "quotes", "profit").contains(resource))
      throw vn.motoshop.exception.ApiException.notFound();
    if (Set.of("variants","vehicles","stock","receipts").contains(resource))
      return "redirect:/admin/business/inventory?section=" + ("receipts".equals(resource) ? "stock" : resource);
    model.addAttribute("resource", resource);
    if ("quotes".equals(resource)) model.addAttribute("requests",quoteRequests.inbox());
    model.addAttribute("page", page);
    model.addAttribute("requestKey", UUID.randomUUID());
    switch (resource) {
      case "counter":
        break;
      case "receipts":
        break;
      case "profit":
        LocalDate until = to == null ? LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")) : to;
        LocalDate since = from == null ? until.minusDays(29) : from;
        model.addAttribute("from", since);
        model.addAttribute("to", until);
        model.addAttribute("profit", commerce.profit(since.atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant(),
            until.plusDays(1).atStartOfDay(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant()));
        break;
      default:
        model.addAttribute("rows", queries.admin(resource, page));
    }
    model.addAttribute("choices", commerce.choices());
    if ("counter".equals(resource)) return "admin/counter";
    if (Set.of("quotes", "promotions", "prices", "profit").contains(resource)) {
      model.addAttribute("newPromotion", Map.of("discount_value", BigDecimal.ZERO, "active", true,
          "type", "PERCENTAGE", "gift_quantity", 1));
      return "admin/" + resource;
    }
    if (Set.of("returns","warranties").contains(resource)) return "admin/after-sales";
    throw vn.motoshop.exception.ApiException.notFound();
  }

  @GetMapping("/orders/{id}/documents")
  public String document(@PathVariable Long id, Model model) {
    model.addAttribute("document", documents.document(id));
    return "order/documents";
  }

  @PostMapping("/variants")
  public String variant(@Valid @ModelAttribute VariantForm form) {
    store.saveVariant(
        form.getProductId(),
        form.getId(),
        form.getSku(),
        form.getName(),
        form.getColorCode(),
        form.getColorName(),
        form.getSize(),
        form.getPrice(),
        form.getStockQuantity(),
        form.getWarrantyMonths(),
        form.isActive());
    return back("variants");
  }

  @PostMapping("/receipts")
  @PreAuthorize("hasRole('ADMIN')")
  public String receiveStock(@Valid @ModelAttribute StockReceiptForm form) {
    List<CommerceOperationsService.Serial> serialNumbers = new ArrayList<>();
    if (form.getSerials() != null && !form.getSerials().isBlank()) {
      for (String line : form.getSerials().split("\\R")) {
        String[] values = line.strip().split("\\|", -1);
        if (values.length != 2)
          throw vn.motoshop.exception.ApiException.conflict("Mỗi dòng cần số khung | số máy");
        serialNumbers.add(new CommerceOperationsService.Serial(values[0].strip(), values[1].strip()));
      }
    }
    commerce.receiveStock(new CommerceOperationsService.StockReceipt(
        form.getRequestKey(), form.getVariantId(), form.getQuantity(), form.getUnitCost(),
        serialNumbers, form.getNote()));
    return back("stock");
  }

  @PostMapping("/variants/{id}/visibility")
  public String visibility(@PathVariable Long id,@RequestParam boolean active) {
    store.visibility(id,active);return back("variants");
  }

  @PostMapping("/variants/{id}/stock")
  public String stock(@PathVariable Long id, @Valid @ModelAttribute StockForm form) {
    store.adjustStock(id, form.getQuantity(), form.getReason());
    return back("variants");
  }

  @PostMapping("/variants/{id}/transfer")
  public String transfer(@PathVariable Long id, @org.springframework.validation.annotation.Validated(StockForm.Transfer.class) @ModelAttribute StockForm form) {
    store.transferStock(id, form.getTargetId(), form.getQuantity(), form.getUnitIds());
    return back("variants");
  }

  @PostMapping("/vehicles")
  public String receive(@org.springframework.validation.annotation.Validated(StockForm.Vehicle.class) @ModelAttribute StockForm form) {
    store.receiveVehicle(
        form.getVariantId(), form.getChassisNumber(), form.getEngineNumber(), form.isAddStock());
    return back("vehicles");
  }

  @PostMapping("/vehicles/{id}/assign")
  public String assign(@PathVariable Long id, @RequestParam Long itemId) {
    store.assignVehicle(id, itemId);
    return back("vehicles");
  }

  @PostMapping("/vehicles/{id}/inspect")
  public String inspect(
      @PathVariable Long id, @RequestParam String decision, @RequestParam String reason) {
    lifecycle.inspectVehicle(id, decision, reason);
    return back("vehicles");
  }

  @GetMapping("/products/{id}/reconcile")
  public String balance(@PathVariable Long id, Model model) {
    model.addAttribute("balance", lifecycle.reconcile(id));
    return "admin/balance";
  }

  @PostMapping("/variants/{id}/opening-cost")
  public String cost(
      @PathVariable Long id, @RequestParam BigDecimal cost, @RequestParam String reason) {
    commerce.openingCost(id, cost, reason);
    return back("variants");
  }

  @PostMapping("/counter/preview")
  @ResponseBody
  public org.springframework.http.ResponseEntity<Map<String,Object>> counterPreview(@RequestBody List<CounterLineForm> lines) {
    try {
      return org.springframework.http.ResponseEntity.ok(Map.of("total",counter.preview(lines)));
    }catch(vn.motoshop.exception.ApiException exception){
      return org.springframework.http.ResponseEntity.status(exception.status()).body(Map.of("message",exception.getMessage()));
    }
  }

  @PostMapping("/counter")
  public String counter(@Valid @ModelAttribute CounterSaleForm form) {
    List<CounterSalesService.Line> lines = new ArrayList<>();
    for (CounterLineForm line : form.getLines())
      if (line.getVariantId() != null && line.getProductId() != null)
        lines.add(
            new CounterSalesService.Line(
                line.getProductId(),
                line.getVariantId(),
                line.getQuantity(),
                line.getVehicleIds()));
    OrderDto order =
        counter.sell(
            new CounterSalesService.Sale(
                form.getRequestId(),
                form.getCustomerId(),
                form.getCustomerName(),
                form.getPhone(),
                lines,
                form.getCashReceived(),
                form.getNote()));
    return "redirect:/admin/orders/" + order.id();
  }

  @PostMapping("/quotes")
  public String quote(@Valid @ModelAttribute QuoteForm form) {
    quotes.offer(
        new NegotiatedQuoteService.Offer(
            form.getCustomerId(),
            form.getVariantId(),
            form.getQuantity(),
            form.getUnitPrice(),
            instant(form.getExpiresAt()),
            form.getNote()));
    return back("quotes");
  }

  @PostMapping("/quotes/{id}/cancel")
  public String cancelQuote(@PathVariable Long id) {
    quotes.cancel(id);
    return back("quotes");
  }

  @PostMapping("/promotions")
  public String promotion(@Valid @ModelAttribute PromotionForm form) {
    store.promotion(
        form.getId(),
        form.getProductId(),
        form.getName(),
        form.getType(),
        form.getDiscount(),
        instant(form.getStartAt()),
        instant(form.getEndAt()),
        form.getGiftVariantId(),
        form.getGiftQuantity(),
        form.isActive());
    return back("promotions");
  }

  @PostMapping("/orders/{id}/cash")
  public String collect(@PathVariable Long id,
      @org.springframework.validation.annotation.Validated(MoneyForm.Cash.class) @ModelAttribute MoneyForm form, org.springframework.validation.BindingResult result,
      RedirectAttributes ra) {
    if (result.hasErrors()) ra.addFlashAttribute("error", "Số tiền thu thêm không hợp lệ. Vui lòng kiểm tra lại.");
    else {
      try {
        store.collectCash(id, form.getAmount(), form.getExpectedReceived());
        ra.addFlashAttribute("message", "Đã xác nhận tiền mặt.");
      } catch (vn.motoshop.exception.ApiException | IllegalArgumentException exception) {
        ra.addFlashAttribute("error", exception.getMessage());
      }
    }
    return "redirect:/admin/orders/" + id;
  }

  @PostMapping("/orders/{id}/refund")
  public String refund(@PathVariable Long id, @Valid @ModelAttribute MoneyForm form,
      org.springframework.validation.BindingResult result, RedirectAttributes ra) {
    if (result.hasErrors()) ra.addFlashAttribute("error", "Số tiền hoặc thông tin hoàn tiền không hợp lệ.");
    else {
      try {
        store.refundCancelled(id, form.getAmount(), form.getRequestKey());
        ra.addFlashAttribute("message", "Đã hoàn tiền mặt.");
      } catch (vn.motoshop.exception.ApiException | IllegalArgumentException exception) {
        ra.addFlashAttribute("error", exception.getMessage());
      }
    }
    return "redirect:/admin/orders/" + id;
  }

  @PostMapping("/orders/{id}/failure")
  public String failed(@PathVariable Long id, @RequestParam String reason, RedirectAttributes ra) {
    try {
      lifecycle.reportFailure(id, reason);
      ra.addFlashAttribute("message", "Đã cập nhật xử lý giao nhận.");
    } catch (vn.motoshop.exception.ApiException | IllegalArgumentException exception) {
      ra.addFlashAttribute("error", exception.getMessage());
    }
    return "redirect:/admin/orders/" + id;
  }

  @PostMapping("/orders/{id}/receive-failed")
  public String receiveFailed(@PathVariable Long id, @RequestParam String reason, RedirectAttributes ra) {
    try {
      lifecycle.receiveFailedOrder(id, reason);
      ra.addFlashAttribute("message", "Đã cập nhật xử lý giao nhận.");
    } catch (vn.motoshop.exception.ApiException | IllegalArgumentException exception) {
      ra.addFlashAttribute("error", exception.getMessage());
    }
    return "redirect:/admin/orders/" + id;
  }

  @PostMapping("/orders/{id}/inspect-failed")
  public String inspectFailed(
      @PathVariable Long id,
      @RequestParam List<Long> itemId,
      @RequestParam List<String> decision,
      @RequestParam List<String> reason, RedirectAttributes ra) {
    try {
    if (itemId.size() != decision.size() || itemId.size() != reason.size())
      throw vn.motoshop.exception.ApiException.conflict("Cần kết luận cho từng dòng hàng");
    List<LifecycleService.LineDecision> decisions = new ArrayList<>();
    for (int index = 0; index < itemId.size(); index++)
      decisions.add(
          new LifecycleService.LineDecision(
              itemId.get(index), decision.get(index), reason.get(index)));
    lifecycle.inspectFailedOrder(id, decisions);
    ra.addFlashAttribute("message", "Đã ghi nhận kiểm tra hàng nhận lại.");
    } catch (vn.motoshop.exception.ApiException | IllegalArgumentException exception) {
      ra.addFlashAttribute("error", exception.getMessage());
    }
    return "redirect:/admin/orders/" + id;
  }

  @PostMapping("/returns/{id}/resolve")
  public String returns(
      @PathVariable Long id,
      @RequestParam boolean approved,
      @RequestParam(defaultValue = "false") boolean restock,
      @RequestParam(defaultValue = "false") boolean giftsReturned,
      @RequestParam String receiptKey) {
    store.resolveReturn(id, approved, restock, receiptKey, giftsReturned);
    return back("returns");
  }

  @PostMapping("/returns/{id}/refund")
  public String returnRefund(@PathVariable Long id, @Valid @ModelAttribute MoneyForm form) {
    lifecycle.settleReturnRefund(id, form.getAmount(), form.getRequestKey());
    return back("returns");
  }

  @PostMapping("/warranties/{id}/status")
  public String warranty(
      @PathVariable Long id, @RequestParam String status, @RequestParam String reason) {
    lifecycle.warrantyTransition(id, status, reason);
    return back("warranties");
  }

  @PostMapping("/outbox/{id}/retry")
  public String retry(@PathVariable Long id, @RequestParam String reason) {
    lifecycle.retryOutbox(id, reason);
    return back("outbox");
  }

  @PostMapping("/reviews/{id}/moderate")
  public String moderate(
      @PathVariable String id, @RequestParam boolean hidden, @RequestParam String reason) {
    reviews.moderate(id, hidden, reason);
    return back("reviews");
  }

  @PostMapping("/reviews/{id}/reply")
  public String reply(@PathVariable String id, @RequestParam String content) {
    reviews.reply(id, content);
    return back("reviews");
  }

  @PostMapping("/media/upload")
  @PreAuthorize("hasRole('ADMIN')")
  public String upload(@RequestParam MultipartFile file, RedirectAttributes redirect)
      throws java.io.IOException {
    Map<String, Object> result = media.upload(file, "CATALOG", current.id());
    redirect.addFlashAttribute("uploadedUrl", result.get("url"));
    return back("media");
  }

  @ExceptionHandler({vn.motoshop.exception.ApiException.class, IllegalArgumentException.class,
      org.springframework.validation.BindException.class, org.springframework.dao.DataIntegrityViolationException.class})
  public String operationError(Exception exception, jakarta.servlet.http.HttpServletRequest request,
      RedirectAttributes redirect, Model model, jakarta.servlet.http.HttpServletResponse response) {
    if (exception instanceof vn.motoshop.exception.ApiException apiException
        && apiException.status() != org.springframework.http.HttpStatus.CONFLICT
        && apiException.status() != org.springframework.http.HttpStatus.BAD_REQUEST) {
      response.setStatus(apiException.status().value());
      model.addAttribute("view", new vn.motoshop.controller.StorefrontAdvice.Presentation(request.getRequestURI(), media.urls()));
      model.addAttribute("title", "Không tìm thấy trang yêu cầu");
      model.addAttribute("text", apiException.getMessage());
      return "shop/info";
    }
    String message = exception instanceof org.springframework.validation.BindException
        ? "Thông tin chưa hợp lệ. Kiểm tra các ô bắt buộc, số tiền và thời gian đã nhập."
        : exception instanceof org.springframework.dao.DataIntegrityViolationException
            ? "Không thể lưu: mã hàng, số khung hoặc số máy có thể đã tồn tại. Kiểm tra lại thông tin."
            : exception.getMessage();
    redirect.addFlashAttribute("error", message);
    String path = request.getRequestURI().substring(request.getContextPath().length());
    String[] segments = path.split("/");
    if (segments.length > 4 && "orders".equals(segments[3]))
      return "redirect:/admin/orders/" + segments[4];
    String resource = segments.length > 3 ? segments[3] : "variants";
    if ("products".equals(resource)) resource = "variants";
    if ("quote-requests".equals(resource)) resource="quotes";
    return back(resource);
  }

}
