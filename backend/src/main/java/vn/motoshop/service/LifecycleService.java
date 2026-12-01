package vn.motoshop.service;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.entity.*;
import vn.motoshop.exception.ApiException;

@Service
@Transactional
@PreAuthorize("hasRole('ADMIN')")
public class LifecycleService {
  private final EntityManager db;
  private final StoreBusinessService store;

  public LifecycleService(EntityManager db, StoreBusinessService store) {
    this.db = db;
    this.store = store;
  }

  private Product lockProduct(Long id) {
    db.flush();
    Product p = db.find(Product.class, id, LockModeType.PESSIMISTIC_WRITE);
    if (p == null) throw ApiException.notFound();
    db.refresh(p, LockModeType.PESSIMISTIC_WRITE);
    return p;
  }

  private void note(String reason) {
    if (reason == null || reason.isBlank() || reason.length() > 1000)
      throw ApiException.conflict("Cần lý do tối đa 1000 ký tự");
  }

  private void status(Order order, String next, String reason) {
    String previous = order.getStatus();
    order.setStatus(next);
  }

  public void reportFailure(Long orderId, String reason) {
    note(reason);
    Order order = store.lockedOrder(orderId);
    String next;
    if ("SHIPPING".equals(order.getStatus())) next = "DELIVERY_FAILED";
    else if ("READY_FOR_PICKUP".equals(order.getStatus())) next = "NO_SHOW";
    else throw ApiException.conflict("Chỉ ghi nhận thất bại khi đang giao hoặc chờ khách nhận");
    if ("NO_SHOW".equals(next)
        && order.getPickupAt() != null
        && order.getPickupAt().isAfter(Instant.now()))
      throw ApiException.conflict("Lịch nhận chưa đến hạn");
    status(order, next, reason);
  }

  public void receiveFailedOrder(Long orderId, String reason) {
    note(reason);
    Order order = store.lockedOrder(orderId);
    if (!Set.of("DELIVERY_FAILED", "NO_SHOW").contains(order.getStatus()))
      throw ApiException.conflict("Đơn chưa ở trạng thái giao thất bại hoặc không đến nhận");
    List<VehicleUnit> units =
        db.createQuery("select u from VehicleUnit u where u.orderItem.order=:o", VehicleUnit.class)
            .setParameter("o", order)
            .getResultList();
    for (VehicleUnit unit : units) {
      lockProduct(unit.getVariant().getProduct().getId());
      db.refresh(unit, LockModeType.PESSIMISTIC_WRITE);
      unit.setStatus("RETURN_INSPECTION");
    }
    status(order, "RETURN_INSPECTION", reason);
  }

  public record LineDecision(Long itemId, String decision, String reason) {}

  public void inspectFailedOrder(Long orderId, List<LineDecision> decisions) {
    Order order = store.lockedOrder(orderId);
    if (!"RETURN_INSPECTION".equals(order.getStatus()))
      throw ApiException.conflict("Cần xác nhận đã nhận lại hàng");
    List<OrderItem> items =
        db.createQuery(
                "select i from OrderItem i where i.order=:o order by i.product.id,i.id",
                OrderItem.class)
            .setParameter("o", order)
            .getResultList();
    HashMap<Long,LifecycleService.LineDecision> byId = new HashMap<Long, LineDecision>();
    for (LifecycleService.LineDecision decision : decisions) {
      note(decision.reason());
      if (!Set.of("RESTOCK", "REPAIR", "SCRAP").contains(decision.decision())
          || byId.put(decision.itemId(), decision) != null)
        throw ApiException.conflict("Kết luận kiểm tra không hợp lệ hoặc trùng dòng");
    }
    if (byId.size() != items.size() || items.stream().anyMatch(i -> !byId.containsKey(i.getId())))
      throw ApiException.conflict("Cần kết luận cho đầy đủ hàng mua và quà");
    for (OrderItem item : items) {
      lockProduct(item.getProduct().getId());
      LifecycleService.LineDecision decision = byId.get(item.getId());
      if (item.getProduct().getProductType() == ProductType.MOTORBIKE) {
        List<VehicleUnit> units =
            db.createQuery("select u from VehicleUnit u where u.orderItem=:i", VehicleUnit.class)
                .setParameter("i", item)
                .getResultList();
        if (units.size() != item.getQuantity())
          throw ApiException.conflict("Danh sách số khung chưa đủ");
        for (VehicleUnit unit : units) inspectVehicleInternal(unit, decision.decision(), decision.reason());
      } else if ("RESTOCK".equals(decision.decision()))
        store.restoreLine(item, item.getQuantity(), "FAILED_DELIVERY_RESTOCK");
    }
    db.createQuery(
            "update VehicleAssignment a set a.cancelledAt=:now where a.orderItem.order=:o and"
                + " a.cancelledAt is null")
        .setParameter("now", Instant.now())
        .setParameter("o", order)
        .executeUpdate();
    status(order, "CANCELLED", "Đã kiểm tra hàng nhận lại");
  }

  public void inspectVehicle(Long unitId, String decision, String reason) {
    note(reason);
    VehicleUnit unit = store.required(VehicleUnit.class, unitId);
    lockProduct(unit.getVariant().getProduct().getId());
    if (unit.getOrderItem() != null) {
      Order order = unit.getOrderItem().getOrder();
      if ("RETURN_INSPECTION".equals(order.getStatus()))
        throw ApiException.conflict("Hãy kết luận toàn bộ đơn giao thất bại trước");
    }
    inspectVehicleInternal(unit, decision, reason);
  }

  private void inspectVehicleInternal(VehicleUnit unit, String decision, String reason) {
    db.flush();
    db.refresh(unit, LockModeType.PESSIMISTIC_WRITE);
    db.refresh(unit.getVariant());
    if (!Set.of("RETURN_INSPECTION", "WAITING_REPAIR").contains(unit.getStatus()))
      throw ApiException.conflict("Xe chưa nằm trong hàng chờ kiểm tra hoặc sửa");
    String next =
        switch (decision) {
          case "RESTOCK" -> "AVAILABLE";
          case "REPAIR" -> "WAITING_REPAIR";
          case "SCRAP" -> "SCRAPPED";
          default -> throw ApiException.conflict("Kết luận xe không hợp lệ");
        };
    if (unit.getStatus().equals(next)) throw ApiException.conflict("Xe đã ở trạng thái này");
    unit.setStatus(next);
    if ("AVAILABLE".equals(next)) {
      unit.setRecoveredAt(Instant.now());
      ProductVariant variant = unit.getVariant();
      Product product = variant.getProduct();
      variant.setStockQuantity(Math.addExact(variant.getStockQuantity(), 1));
      product.setStockQuantity(Math.addExact(product.getStockQuantity(), 1));
      store.movement(
          product,
          variant,
          1,
          "VEHICLE_INSPECTION_RESTOCK",
          unit.getOrderItem() == null ? null : unit.getOrderItem().getOrder().getId());
    }
  }

  public void warrantyTransition(Long claimId, String next, String reason) {
    note(reason);
    WarrantyClaim claim = store.required(WarrantyClaim.class, claimId);
    db.refresh(claim, LockModeType.PESSIMISTIC_WRITE);
    String previous = claim.getStatus();
    boolean allowed =
        switch (previous) {
          case "PENDING" -> Set.of("RECEIVED", "REJECTED").contains(next);
          case "RECEIVED" -> Set.of("IN_REPAIR", "REJECTED").contains(next);
          case "IN_REPAIR" -> Set.of("WAITING_PARTS", "REPAIRED").contains(next);
          case "WAITING_PARTS" -> "IN_REPAIR".equals(next);
          case "REPAIRED" -> "RETURNED".equals(next);
          default -> false;
        };
    if (!allowed) throw ApiException.conflict("Bước xử lý bảo hành không hợp lệ");
    Instant now = Instant.now();
    claim.setStatus(next);
    claim.setResolution(reason);
    switch (next) {
      case "RECEIVED" -> claim.setReceivedAt(now);
      case "IN_REPAIR" -> {
        if (claim.getRepairStartedAt() == null) claim.setRepairStartedAt(now);
      }
      case "WAITING_PARTS" -> claim.setWaitingPartsAt(now);
      case "REPAIRED" -> claim.setRepairedAt(now);
      case "RETURNED" -> {
        claim.setHandedBackAt(now);
        claim.setResolvedAt(now);
      }
      case "REJECTED" -> claim.setResolvedAt(now);
      default -> {}
    }
  }

  public record Reconciliation(
      Long productId, int productStock, long variantStock, List<VariantBalance> variants) {}

  public record VariantBalance(
      Long variantId,
      String sku,
      int recordedSellable,
      long reservedQuantity,
      Long registeredOnHand,
      Long expectedSellable,
      long difference) {}

  private long reserved(ProductVariant variant) {
    return db.createQuery(
            """
            select coalesce(sum(i.quantity),0) from OrderItem i where i.variant=:v
            and i.order.status in ('NEW','CONFIRMED','PAID','READY_FOR_PICKUP','SHIPPING','DELIVERY_FAILED','NO_SHOW','RETURN_INSPECTION')
            """,
            Long.class)
        .setParameter("v", variant)
        .getSingleResult();
  }

  private long expectedVehicleStock(ProductVariant variant) {
    long available =
        db.createQuery(
                "select count(u) from VehicleUnit u where u.variant=:v and u.status='AVAILABLE'",
                Long.class)
            .setParameter("v", variant)
            .getSingleResult();
    long assigned =
        db.createQuery(
                """
                select count(u) from VehicleUnit u where u.variant=:v and u.status in ('RESERVED','RETURN_INSPECTION')
                and u.orderItem.order.status in ('NEW','CONFIRMED','PAID','READY_FOR_PICKUP','SHIPPING','DELIVERY_FAILED','NO_SHOW','RETURN_INSPECTION')
                """,
                Long.class)
            .setParameter("v", variant)
            .getSingleResult();
    return available - (reserved(variant) - assigned);
  }

  public Reconciliation reconcile(Long productId) {
    Product product = lockProduct(productId);
    List<ProductVariant> variants =
        db.createQuery(
                "select v from ProductVariant v where v.product=:p order by v.id",
                ProductVariant.class)
            .setParameter("p", product)
            .getResultList();
    ArrayList<LifecycleService.VariantBalance> balances = new ArrayList<VariantBalance>();
    long sum = 0;
    for (ProductVariant v : variants) {
      sum += v.getStockQuantity();
      Long registered = null, expected = null;
      if (product.getProductType() == ProductType.MOTORBIKE) {
        registered =
            db.createQuery(
                    "select count(u) from VehicleUnit u where u.variant=:v and u.status in"
                        + " ('AVAILABLE','RESERVED')",
                    Long.class)
                .setParameter("v", v)
                .getSingleResult();
        expected = expectedVehicleStock(v);
      }
      balances.add(
          new VariantBalance(
              v.getId(),
              v.getSku(),
              v.getStockQuantity(),
              reserved(v),
              registered,
              expected,
              expected == null ? 0 : v.getStockQuantity() - expected));
    }
    return new Reconciliation(productId, product.getStockQuantity(), sum, balances);
  }

  private BigDecimal received(Order order) { return order.getCashReceived(); }

  private BigDecimal refunded(Order order) {
    return db.createQuery("select coalesce(sum(r.amount),0) from Refund r where r.order=:o and r.voided=false", BigDecimal.class)
        .setParameter("o", order).getSingleResult();
  }

  private BigDecimal returnPaid(ReturnRequest request) {
    return db.createQuery("select coalesce(sum(r.amount),0) from Refund r where r.returnRequest=:r and r.voided=false", BigDecimal.class)
        .setParameter("r", request).getSingleResult();
  }

  private void refreshReturnBalance(ReturnRequest request) {
    BigDecimal paid = returnPaid(request);
    if (paid.compareTo(request.getRefundAmount()) > 0)
      throw ApiException.conflict("Tổng tiền hoàn vượt quyền hoàn của yêu cầu trả hàng");
    request.setRefundReview(paid.compareTo(request.getRefundAmount()) < 0);
  }

  public Long settleReturnRefund(Long requestId, BigDecimal amount, String key) {
    ReturnRequest request = store.required(ReturnRequest.class, requestId);
    Order order = store.lockedOrder(request.getOrderItem().getOrder().getId());
    if (!"REFUNDED".equals(request.getStatus()))
      throw ApiException.conflict("Yêu cầu chưa được duyệt trả");
    Optional<Refund> previous =
        db.createQuery("select r from Refund r where r.receiptKey=:key", Refund.class)
            .setParameter("key", key)
            .getResultStream()
            .findFirst();
    if (previous.isPresent()) {
      Refund old = previous.get();
      if (old.getReturnRequest() == null
          || !old.getReturnRequest().getId().equals(requestId)
          || old.getAmount().compareTo(amount) != 0)
        throw ApiException.conflict("Mã phiếu hoàn đã dùng");
      return old.getId();
    }
    BigDecimal remaining = request.getRefundAmount().subtract(returnPaid(request));
    if (amount.signum() <= 0
        || amount.compareTo(remaining) > 0
        || amount.compareTo(received(order).subtract(refunded(order))) > 0)
      throw ApiException.conflict("Vượt số tiền còn phải hoàn");
    Refund refund = new Refund();
    refund.setOrder(order);
    refund.setReturnRequest(request);
    refund.setRefundedBy(store.actor());
    refund.setAmount(amount);
    refund.setReason("RETURN_" + requestId);
    refund.setReceiptKey(key);
    db.persist(refund);
    refreshReturnBalance(request);
    return refund.getId();
  }

  public void retryOutbox(Long id, String reason) {
    note(reason);
    OutboxEvent event = store.required(OutboxEvent.class, id);
    db.refresh(event, LockModeType.PESSIMISTIC_WRITE);
    if ("DONE".equals(event.getStatus())) throw ApiException.conflict("Sự kiện đã hoàn tất");
    event.setStatus("RETRY");
    event.setAttempts(0);
    event.setNextAttemptAt(Instant.now());
    event.setLastRetriedAt(Instant.now());
    event.setLastRetriedBy(store.actor());
    event.setRetryReason(reason);
  }
}
