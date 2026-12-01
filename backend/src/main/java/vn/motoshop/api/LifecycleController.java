package vn.motoshop.api;

import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.entity.*;
import vn.motoshop.exception.ApiException;
import vn.motoshop.security.CurrentUser;
import vn.motoshop.service.*;

@RestController
@RequestMapping("/api")
@PreAuthorize("hasRole('ADMIN')")
public class LifecycleController {
  private final LifecycleService lifecycle;
  private final StoreBusinessService store;
  private final EntityManager db;
  private final CurrentUser current;

  public LifecycleController(
      LifecycleService lifecycle,
      StoreBusinessService store,
      EntityManager db,
      CurrentUser current) {
    this.lifecycle = lifecycle;
    this.store = store;
    this.db = db;
    this.current = current;
  }

  public record Reason(@NotBlank @Size(max = 1000) String reason) {}

  public record Decision(
      @NotBlank @Pattern(regexp = "RESTOCK|REPAIR|SCRAP") String decision,
      @NotBlank @Size(max = 1000) String reason) {}

  @PostMapping("/admin/orders/{id}/delivery-failure")
  public void failed(@PathVariable Long id, @RequestBody @Valid Reason r) {
    lifecycle.reportFailure(id, r.reason());
  }

  @PostMapping("/admin/orders/{id}/receive-back")
  public void receive(@PathVariable Long id, @RequestBody @Valid Reason r) {
    lifecycle.receiveFailedOrder(id, r.reason());
  }

  public record ItemDecision(
      @NotNull Long itemId,
      @NotBlank @Pattern(regexp = "RESTOCK|REPAIR|SCRAP") String decision,
      @NotBlank @Size(max = 1000) String reason) {}

  @PostMapping("/admin/orders/{id}/return-inspection")
  public void inspectOrder(
      @PathVariable Long id,
      @RequestBody @Valid @NotEmpty @Size(max = 200) List<@Valid ItemDecision> decisions) {
    lifecycle.inspectFailedOrder(
        id,
        decisions.stream()
            .map(d -> new LifecycleService.LineDecision(d.itemId(), d.decision(), d.reason()))
            .toList());
  }

  @PostMapping("/admin/vehicle-units/{id}/inspection")
  public void inspectVehicle(@PathVariable Long id, @RequestBody @Valid Decision r) {
    lifecycle.inspectVehicle(id, r.decision(), r.reason());
  }

  public record WarrantyStep(
      @NotBlank @Pattern(regexp = "RECEIVED|IN_REPAIR|WAITING_PARTS|REPAIRED|RETURNED|REJECTED")
          String status,
      @NotBlank @Size(max = 1000) String reason) {}

  @PostMapping("/admin/warranty/{id}/transitions")
  public void warranty(@PathVariable Long id, @RequestBody @Valid WarrantyStep r) {
    lifecycle.warrantyTransition(id, r.status(), r.reason());
  }

  @GetMapping("/admin/products/{id}/reconciliation")
  public LifecycleService.Reconciliation reconcile(@PathVariable Long id) {
    return lifecycle.reconcile(id);
  }

  @PostMapping("/admin/returns/{id}/refund-settlement")
  public Long settleReturn(@PathVariable Long id, @RequestBody @Valid StoreController.CashInput r) {
    return lifecycle.settleReturnRefund(id, r.amount(), r.receiptKey());
  }

  @PostMapping("/admin/outbox/{id}/retry")
  public void retry(@PathVariable Long id, @RequestBody @Valid Reason r) {
    lifecycle.retryOutbox(id, r.reason());
  }

  public record OutboxView(
      Long id,
      Long orderId,
      String type,
      String status,
      int attempts,
      Instant nextAttemptAt,
      String lastError,
      Long lastRetriedBy,
      Instant lastRetriedAt,
      String retryReason) {}

  @GetMapping("/admin/outbox")
  @Transactional(readOnly = true)
  public List<OutboxView> outbox(@RequestParam(defaultValue = "0") @Min(0) int page) {
    return db
        .createQuery(
            "select e from OutboxEvent e where e.status<>'DONE' order by e.id", OutboxEvent.class)
        .setFirstResult(Math.multiplyExact(page, 100))
        .setMaxResults(100)
        .getResultList()
        .stream()
        .map(
            e ->
                new OutboxView(
                    e.getId(),
                    e.getOrderId(),
                    e.getType(),
                    e.getStatus(),
                    e.getAttempts(),
                    e.getNextAttemptAt(),
                    e.getLastError(),
                    e.getLastRetriedBy() == null ? null : e.getLastRetriedBy().getId(),
                    e.getLastRetriedAt(),
                    e.getRetryReason()))
        .toList();
  }

  public record ReceiptView(
      Long id,
      String kind,
      BigDecimal amount,
      String key,
      String reason,
      boolean reversed,
      Long returnRequestId,
      Instant at) {}

  @GetMapping("/admin/orders/{id}/cash-documents")
  @Transactional(readOnly = true)
  public List<ReceiptView> cashDocuments(@PathVariable Long id) {
    Order order = store.required(Order.class, id);
    ArrayList<LifecycleController.ReceiptView> result = new ArrayList<ReceiptView>();
    if (order.getCashReceived().signum() > 0)
      result.add(new ReceiptView(order.getId(), "CASH_TOTAL", order.getCashReceived(), null,
          "Tổng tiền mặt đã nhận", false, null, order.getCashReceivedAt()));
    db.createQuery("select r from Refund r where r.order.id=:id", Refund.class)
        .setParameter("id", id)
        .getResultList()
        .forEach(
            r ->
                result.add(
                    new ReceiptView(
                        r.getId(),
                        "REFUND",
                        r.getAmount(),
                        r.getReceiptKey(),
                        r.getReason(),
                        r.isVoided(),
                        r.getReturnRequest() == null ? null : r.getReturnRequest().getId(),
                        r.getRefundedAt())));
    result.sort(Comparator.comparing(ReceiptView::at));
    return result;
  }

  public record PromotionView(
      Long itemId,
      Long promotionId,
      String name,
      String type,
      BigDecimal discountValue,
      BigDecimal unitDiscount,
      String giftSku,
      Integer giftQuantity,
      Instant at) {}

  @GetMapping({"/admin/orders/{id}/applied-promotions", "/orders/{id}/applied-promotions"})
  @PreAuthorize("hasAnyRole('CUSTOMER','ADMIN')")
  @Transactional(readOnly = true)
  public List<PromotionView> appliedPromotions(@PathVariable Long id) {
    ensureOrderAccess(store.required(Order.class, id));
    return db
        .createQuery(
            "select a from AppliedPromotion a where a.orderItem.order.id=:id order by a.id",
            AppliedPromotion.class)
        .setParameter("id", id)
        .getResultList()
        .stream()
        .map(
            a ->
                new PromotionView(
                    a.getOrderItem().getId(),
                    a.getPromotion() == null ? null : a.getPromotion().getId(),
                    a.getNameSnapshot(),
                    a.getTypeSnapshot(),
                    a.getDiscountValueSnapshot(),
                    a.getUnitDiscount(),
                    a.getGiftSkuSnapshot(),
                    a.getGiftQuantitySnapshot(),
                    a.getAppliedAt()))
        .toList();
  }

  private void ensureOrderAccess(Order order) {
    boolean seller =
        org.springframework.security.core.context.SecurityContextHolder.getContext()
            .getAuthentication()
            .getAuthorities()
            .stream()
            .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    if (!seller && !order.getUser().getId().equals(current.id())) throw ApiException.notFound();
  }
}
