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
  private final CommerceOperationsService commerce;
  private final StoreBusinessService store;
  private final LifecycleService lifecycle;
  private final CounterSalesService counter;
  private final NegotiatedQuoteService quotes;
  private final ReviewService reviews;
  private final MediaService media;
  private final CurrentUser current;
  private final SaleDocumentsService documents;
  private final AiAuditService aiAudit;

  private Instant instant(LocalDateTime value) {
    return value == null ? null : value.atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant();
  }

  private String back(String resource) {
    return "redirect:/admin/business/" + resource;
  }

  @GetMapping
  public String home() {
    return back("variants");
  }

  @GetMapping("/{resource}")
  public String page(
      @PathVariable String resource, @RequestParam(defaultValue = "0") int page, Model model)
      throws java.io.IOException {
    if (!Set.of("variants", "vehicles", "stock", "prices", "returns", "warranties",
        "promotions", "outbox", "counter", "receipts", "quotes", "profit", "reviews",
        "media", "ai-audit").contains(resource))
      throw vn.motoshop.exception.ApiException.notFound();
    model.addAttribute("resource", resource);
    model.addAttribute("page", page);
    model.addAttribute("requestKey", UUID.randomUUID());
    switch (resource) {
      case "counter":
        break;
      case "receipts":
        break;
      case "ai-audit":
        model.addAttribute("rows", aiAudit.list(page));
        break;
      case "reviews":
        model.addAttribute("reviews", reviews.all(Math.max(0, page)));
        break;
      case "media":
        break;
      case "profit":
        model.addAttribute(
            "profit", commerce.profit(Instant.now().minus(Duration.ofDays(30)), Instant.now()));
        break;
      default:
        model.addAttribute("rows", queries.admin(resource, page));
    }
    model.addAttribute("choices", commerce.choices());
    return "admin/business";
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

  @PostMapping("/variants/{id}/stock")
  public String stock(@PathVariable Long id, @Valid @ModelAttribute StockForm form) {
    store.adjustStock(id, form.getQuantity(), form.getReason());
    return back("variants");
  }

  @PostMapping("/variants/{id}/transfer")
  public String transfer(@PathVariable Long id, @Valid @ModelAttribute StockForm form) {
    store.transferStock(id, form.getTargetId(), form.getQuantity(), form.getUnitIds());
    return back("variants");
  }

  @PostMapping("/vehicles")
  public String receive(@Valid @ModelAttribute StockForm form) {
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
    if (result.hasErrors()) ra.addFlashAttribute("error", "Tổng tiền mặt không hợp lệ. Vui lòng kiểm tra lại.");
    else {
      try {
        store.confirmCash(id, form.getAmount(), form.getExpectedReceived());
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

}
