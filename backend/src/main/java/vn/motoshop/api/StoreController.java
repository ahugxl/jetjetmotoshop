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
import vn.motoshop.service.StoreBusinessService;

@RestController
@RequestMapping("/api")
public class StoreController {
  private final StoreBusinessService store;
  private final EntityManager db;
  private final CurrentUser current;
  private final org.springframework.data.mongodb.core.MongoTemplate mongo;

  public StoreController(
      StoreBusinessService store,
      EntityManager db,
      CurrentUser current,
      org.springframework.data.mongodb.core.MongoTemplate mongo) {
    this.store = store;
    this.db = db;
    this.current = current;
    this.mongo = mongo;
  }

  public record AddressInput(
      @NotBlank @Size(max = 150) String receiverName,
      @NotBlank @Pattern(regexp = "[+0-9 .()-]{8,20}") String receiverPhone,
      @NotBlank @Size(max = 255) String fullAddress,
      boolean defaultAddress) {}

  @GetMapping("/me/addresses")
  public List<StoreBusinessService.AddressView> addresses() {
    return store.addresses();
  }

  @PostMapping("/me/addresses")
  public Long addAddress(@RequestBody @Valid AddressInput r) {
    return store.address(
        null, r.receiverName(), r.receiverPhone(), r.fullAddress(), r.defaultAddress());
  }

  @PutMapping("/me/addresses/{id}")
  public Long address(@PathVariable Long id, @RequestBody @Valid AddressInput r) {
    return store.address(
        id, r.receiverName(), r.receiverPhone(), r.fullAddress(), r.defaultAddress());
  }

  @DeleteMapping("/me/addresses/{id}")
  public void deleteAddress(@PathVariable Long id) {
    store.deleteAddress(id);
  }

  public record VariantInput(
      @NotBlank @Size(max = 64) String sku,
      @NotBlank @Size(max = 150) String name,
      @Pattern(regexp = "[a-z0-9][a-z0-9_-]{0,39}") String colorCode,
      @Size(max = 80) String colorName,
      @Size(max = 50) String size,
      @NotNull @DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal price,
      @Min(0) int stockQuantity,
      @Min(0) @Max(120) int warrantyMonths,
      boolean active) {}

  @GetMapping("/products/{id}/variants")
  public List<StoreBusinessService.VariantView> variants(@PathVariable Long id) {
    return store.variants(id);
  }

  @GetMapping("/admin/products/{id}/variants")
  public List<StoreBusinessService.VariantView> adminVariants(@PathVariable Long id) {
    return store.adminVariants(id);
  }

  @PostMapping("/admin/products/{id}/variants")
  public StoreBusinessService.VariantView addVariant(
      @PathVariable Long id, @RequestBody @Valid VariantInput r) {
    return variant(id, null, r);
  }

  @PutMapping("/admin/products/{id}/variants/{variantId}")
  public StoreBusinessService.VariantView editVariant(
      @PathVariable Long id, @PathVariable Long variantId, @RequestBody @Valid VariantInput r) {
    return variant(id, variantId, r);
  }

  private StoreBusinessService.VariantView variant(Long productId, Long id, VariantInput r) {
    return store.saveVariant(
        productId,
        id,
        r.sku(),
        r.name(),
        r.colorCode(),
        r.colorName(),
        r.size(),
        r.price(),
        r.stockQuantity(),
        r.warrantyMonths(),
        r.active());
  }

  public record StockInput(int quantity, @NotBlank @Size(max = 255) String reason) {}

  @PostMapping("/admin/variants/{id}/stock")
  public void stock(@PathVariable Long id, @RequestBody @Valid StockInput r) {
    if (r.quantity() == 0) throw ApiException.conflict("Số lượng nhập/xuất phải khác 0");
    store.adjustStock(id, r.quantity(), r.reason());
  }

  public record TransferInput(@Min(1) int quantity, List<@Positive Long> vehicleUnitIds) {}

  @PostMapping("/admin/variants/{id}/transfer/{targetId}")
  public void transfer(
      @PathVariable Long id, @PathVariable Long targetId, @RequestBody @Valid TransferInput r) {
    store.transferStock(id, targetId, r.quantity(), r.vehicleUnitIds());
  }

  public record VehicleInput(
      @NotNull Long variantId,
      @NotBlank @Size(max = 100) String chassisNumber,
      @NotBlank @Size(max = 100) String engineNumber,
      boolean addStock) {}

  @PostMapping("/admin/vehicle-units")
  public Long vehicle(@RequestBody @Valid VehicleInput r) {
    return store.receiveVehicle(r.variantId(), r.chassisNumber(), r.engineNumber(), r.addStock());
  }

  @PutMapping("/admin/vehicle-units/{id}/assignment/{itemId}")
  public void assign(@PathVariable Long id, @PathVariable Long itemId) {
    store.assignVehicle(id, itemId);
  }

  public record VehicleView(
      Long id,
      Long variantId,
      String chassisNumber,
      String engineNumber,
      String status,
      Long orderItemId) {}

  @GetMapping("/admin/vehicle-units")
  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public List<VehicleView> vehicles(
      @RequestParam(defaultValue = "0") @Min(0) @Max(100000) int page,
      @RequestParam(required = false) @Positive Long variantId,
      @RequestParam(required = false) @Size(max = 8)
          List<
                  @Pattern(
                      regexp =
                          "AVAILABLE|RESERVED|DELIVERED|RETURN_INSPECTION|WAITING_REPAIR|SCRAPPED")
                  String>
              statuses) {
    String hql = "select u from VehicleUnit u where 1=1";
    if (variantId != null) hql += " and u.variant.id=:variantId";
    if (statuses != null && !statuses.isEmpty()) hql += " and u.status in :statuses";
    jakarta.persistence.TypedQuery<VehicleUnit> query = db.createQuery(hql + " order by u.id desc", VehicleUnit.class);
    if (variantId != null) query.setParameter("variantId", variantId);
    if (statuses != null && !statuses.isEmpty()) query.setParameter("statuses", statuses);
    return query.setFirstResult(page * 100).setMaxResults(100).getResultList().stream()
        .map(
            u ->
                new VehicleView(
                    u.getId(),
                    u.getVariant().getId(),
                    u.getChassisNumber(),
                    u.getEngineNumber(),
                    u.getStatus(),
                    u.getOrderItem() == null ? null : u.getOrderItem().getId()))
        .toList();
  }

  public record CashInput(
      @NotNull @DecimalMin("0.01") @Digits(integer = 13, fraction = 2) BigDecimal amount,
      @NotBlank @Size(max = 100) String receiptKey) {}

  public record CashConfirmation(
      @NotNull @DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal receivedTotal,
      @NotNull @DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal expectedReceived) {}

  @PostMapping("/admin/orders/{id}/cash-received")
  public Long cash(@PathVariable Long id, @RequestBody @Valid CashConfirmation input) {
    return store.confirmCash(id, input.receivedTotal(), input.expectedReceived());
  }

  @PostMapping("/admin/orders/{id}/cash-refunds")
  public Long refund(@PathVariable Long id, @RequestBody @Valid CashInput r) {
    return store.refundCancelled(id, r.amount(), r.receiptKey());
  }

  @GetMapping("/orders/{id}/cash-ledger")
  public List<StoreBusinessService.Ledger> ledger(@PathVariable Long id) {
    return store.ledger(id);
  }

  public record FulfillmentInput(@Size(max = 100) String trackingNumber, Instant pickupAt) {}

  @PatchMapping("/admin/orders/{id}/fulfillment")
  @PreAuthorize("hasRole('ADMIN')")
  @Transactional
  public void fulfillment(@PathVariable Long id, @RequestBody @Valid FulfillmentInput r) {
    Order o = store.lockedOrder(id);
    if (Set.of("DONE", "CANCELLED").contains(o.getStatus()))
      throw ApiException.conflict("Đơn đã kết thúc");
    if (r.pickupAt() != null
        && (!"PICKUP".equals(o.getFulfillmentMethod()) || !r.pickupAt().isAfter(Instant.now())))
      throw ApiException.conflict("Lịch nhận không hợp lệ");
    o.setTrackingNumber(r.trackingNumber());
    if (r.pickupAt() != null) o.setPickupAt(r.pickupAt());
  }

  public record PromotionInput(
      @NotNull Long productId,
      @NotBlank @Size(max = 150) String name,
      @NotBlank String type,
      @NotNull @DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal discountValue,
      @NotNull Instant startAt,
      @NotNull Instant endAt,
      Long giftVariantId,
      @Min(1) Integer giftQuantity,
      boolean active) {}

  @PostMapping("/admin/promotions")
  public Long promotion(@RequestBody @Valid PromotionInput r) {
    return promotion(null, r);
  }

  @PutMapping("/admin/promotions/{id}")
  public Long promotion(@PathVariable Long id, @RequestBody @Valid PromotionInput r) {
    return store.promotion(
        id,
        r.productId(),
        r.name(),
        r.type(),
        r.discountValue(),
        r.startAt(),
        r.endAt(),
        r.giftVariantId(),
        r.giftQuantity(),
        r.active());
  }

  public record PromotionView(
      Long id,
      Long productId,
      String name,
      String type,
      BigDecimal discountValue,
      Instant startAt,
      Instant endAt,
      Long giftVariantId,
      Integer giftQuantity,
      boolean active) {}

  @GetMapping("/admin/promotions")
  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public List<PromotionView> promotions() {
    return db
        .createQuery("select p from Promotion p order by p.id desc", Promotion.class)
        .setMaxResults(100)
        .getResultList()
        .stream()
        .map(
            p ->
                new PromotionView(
                    p.getId(),
                    p.getProduct().getId(),
                    p.getName(),
                    p.getType(),
                    p.getDiscountValue(),
                    p.getStartAt(),
                    p.getEndAt(),
                    p.getGiftVariant() == null ? null : p.getGiftVariant().getId(),
                    p.getGiftQuantity(),
                    p.isActive()))
        .toList();
  }

  public record ReturnInput(
      @Min(1) int quantity,
      @NotBlank @Size(max = 255) String reason,
      List<@Positive Long> vehicleUnitIds) {}

  @PostMapping("/order-items/{id}/returns")
  public Long requestReturn(@PathVariable Long id, @RequestBody @Valid ReturnInput r) {
    return store.requestReturn(id, r.quantity(), r.reason(), r.vehicleUnitIds());
  }

  public record ReturnDecision(
      boolean approved,
      boolean restock,
      boolean giftsReturned,
      @NotBlank @Size(max = 100) String receiptKey) {}

  @PutMapping("/admin/returns/{id}")
  public void resolveReturn(@PathVariable Long id, @RequestBody @Valid ReturnDecision r) {
    store.resolveReturn(id, r.approved(), r.restock(), r.receiptKey(), r.giftsReturned());
  }

  public record WarrantyInput(Long vehicleUnitId, @NotBlank @Size(max = 255) String issue) {}

  @PostMapping("/order-items/{id}/warranty")
  public Long warranty(@PathVariable Long id, @RequestBody @Valid WarrantyInput r) {
    return store.warranty(id, r.vehicleUnitId(), r.issue());
  }

  public record WarrantyDecision(boolean approved, @NotBlank @Size(max = 255) String resolution) {}

  @PutMapping("/admin/warranty/{id}")
  public void resolveWarranty(@PathVariable Long id, @RequestBody @Valid WarrantyDecision r) {
    store.resolveWarranty(id, r.approved(), r.resolution());
  }

  public record ReturnView(
      Long id,
      Long orderId,
      Long itemId,
      int quantity,
      String reason,
      String status,
      BigDecimal refundAmount,
      boolean refundReview) {}

  @GetMapping("/admin/returns")
  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public List<ReturnView> returns() {
    return returnViews(false);
  }

  @GetMapping("/me/returns")
  @PreAuthorize("hasRole('CUSTOMER')")
  @Transactional(readOnly = true)
  public List<ReturnView> myReturns() {
    return returnViews(true);
  }

  private List<ReturnView> returnViews(boolean mine) {
    jakarta.persistence.TypedQuery<ReturnRequest> query =
        db.createQuery(
            "select r from ReturnRequest r"
                + (mine ? " where r.orderItem.order.user.id=:uid" : "")
                + " order by r.id desc",
            ReturnRequest.class);
    if (mine) query.setParameter("uid", current.id());
    return query.setMaxResults(100).getResultList().stream()
        .map(
            r ->
                new ReturnView(
                    r.getId(),
                    r.getOrderItem().getOrder().getId(),
                    r.getOrderItem().getId(),
                    r.getQuantity(),
                    r.getReason(),
                    r.getStatus(),
                    r.getRefundAmount(),
                    r.isRefundReview()))
        .toList();
  }

  public record WarrantyView(
      Long id,
      Long orderId,
      Long itemId,
      Long vehicleUnitId,
      String issue,
      String status,
      String resolution) {}

  @GetMapping("/admin/warranty")
  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public List<WarrantyView> warranties() {
    return warrantyViews(false);
  }

  @GetMapping("/me/warranty")
  @PreAuthorize("hasRole('CUSTOMER')")
  @Transactional(readOnly = true)
  public List<WarrantyView> myWarranties() {
    return warrantyViews(true);
  }

  private List<WarrantyView> warrantyViews(boolean mine) {
    jakarta.persistence.TypedQuery<WarrantyClaim> query =
        db.createQuery(
            "select w from WarrantyClaim w"
                + (mine ? " where w.orderItem.order.user.id=:uid" : "")
                + " order by w.id desc",
            WarrantyClaim.class);
    if (mine) query.setParameter("uid", current.id());
    return query.setMaxResults(100).getResultList().stream()
        .map(
            w ->
                new WarrantyView(
                    w.getId(),
                    w.getOrderItem().getOrder().getId(),
                    w.getOrderItem().getId(),
                    w.getVehicleUnit() == null ? null : w.getVehicleUnit().getId(),
                    w.getIssue(),
                    w.getStatus(),
                    w.getResolution()))
        .toList();
  }

  public record StockView(
      Long id,
      Long productId,
      Long variantId,
      int quantity,
      String reason,
      Long orderId,
      Instant at) {}

  @GetMapping("/admin/stock-movements")
  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public List<StockView> stockMovements(@RequestParam(defaultValue = "0") @Min(0) int page) {
    return db
        .createQuery("select m from StockMovement m order by m.id desc", StockMovement.class)
        .setFirstResult(page * 100)
        .setMaxResults(100)
        .getResultList()
        .stream()
        .map(
            m ->
                new StockView(
                    m.getId(),
                    m.getProduct().getId(),
                    m.getVariant() == null ? null : m.getVariant().getId(),
                    m.getQuantity(),
                    m.getReason(),
                    m.getOrderId(),
                    m.getCreatedAt()))
        .toList();
  }

  public record PriceView(
      Long id,
      Long variantId,
      BigDecimal oldPrice,
      BigDecimal newPrice,
      Long actorId,
      Instant at) {}

  @GetMapping("/admin/products/{id}/price-history")
  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public List<PriceView> priceHistory(@PathVariable Long id) {
    return db
        .createQuery(
            "select h from PriceHistory h where h.product.id=:id order by h.id desc",
            PriceHistory.class)
        .setParameter("id", id)
        .setMaxResults(100)
        .getResultList()
        .stream()
        .map(
            h ->
                new PriceView(
                    h.getId(),
                    h.getVariant() == null ? null : h.getVariant().getId(),
                    h.getOldPrice(),
                    h.getNewPrice(),
                    h.getChangedBy().getId(),
                    h.getChangedAt()))
        .toList();
  }

  @GetMapping("/orders/{id}/vehicles")
  @PreAuthorize("hasRole('CUSTOMER')")
  @Transactional(readOnly = true)
  public List<VehicleView> purchasedVehicles(@PathVariable Long id) {
    if (!store.required(Order.class, id).getUser().getId().equals(current.id()))
      throw ApiException.notFound();
    return db
        .createQuery(
            "select a from VehicleAssignment a where a.orderItem.order.id=:id and a.cancelledAt is"
                + " null",
            VehicleAssignment.class)
        .setParameter("id", id)
        .getResultList()
        .stream()
        .map(
            a ->
                new VehicleView(
                    a.getVehicleUnit().getId(),
                    a.getVehicleUnit().getVariant().getId(),
                    a.getVehicleUnit().getChassisNumber(),
                    a.getVehicleUnit().getEngineNumber(),
                    a.getReturnedAt() == null ? "DELIVERED" : "RETURNED",
                    a.getOrderItem().getId()))
        .toList();
  }
}
