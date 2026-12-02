package vn.motoshop.service;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.entity.*;
import vn.motoshop.exception.ApiException;
import vn.motoshop.security.CurrentUser;

@Service
@Transactional
public class StoreBusinessService {
  private final EntityManager db;
  private final CurrentUser current;

  @org.springframework.beans.factory.annotation.Value("${app.orders.return-days:7}")
  private int returnDays;

  public StoreBusinessService(
      EntityManager db, CurrentUser current) {
    this.db = db;
    this.current = current;
  }

  public User actor() {
    Long id = current.optionalId();
    return id == null ? null : db.getReference(User.class, id);
  }

  public <T> T required(Class<T> type, Long id) {
    T value = id == null ? null : db.find(type, id);
    if (value == null) throw ApiException.notFound();
    return value;
  }

  public Order lockedOrder(Long id) {
    Order order = db.find(Order.class, id, LockModeType.PESSIMISTIC_WRITE);
    if (order == null) throw ApiException.notFound();
    return order;
  }

  private Product lockProduct(Long id) {
    db.flush();
    Product p = db.find(Product.class, id, LockModeType.PESSIMISTIC_WRITE);
    if (p == null) throw ApiException.notFound();
    db.refresh(p, LockModeType.PESSIMISTIC_WRITE);
    return p;
  }

  public record AddressView(
      Long id,
      String receiverName,
      String receiverPhone,
      String fullAddress,
      boolean defaultAddress) {}

  @PreAuthorize("hasRole('CUSTOMER')")
  public Long address(Long id, String name, String phone, String address, boolean makeDefault) {
    db.find(User.class, current.id(), LockModeType.PESSIMISTIC_WRITE);
    List<Address> existing =
        db.createQuery("select a from Address a where a.user.id=:uid order by a.id", Address.class)
            .setParameter("uid", current.id())
            .getResultList();
    Address value =
        id == null
            ? new Address()
            : existing.stream()
                .filter(x -> x.getId().equals(id))
                .findFirst()
                .orElseThrow(ApiException::notFound);
    Address chosen =
        makeDefault
            ? value
            : existing.stream()
                .filter(x -> x != value && x.isDefaultAddress())
                .findFirst()
                .orElseGet(
                    () -> existing.stream().filter(x -> x != value).findFirst().orElse(value));
    existing.forEach(x -> x.setDefaultAddress(false));
    db.flush();
    value.setUser(actor());
    value.setReceiverName(name);
    value.setReceiverPhone(phone);
    value.setFullAddress(address);
    if (id == null) db.persist(value);
    chosen.setDefaultAddress(true);
    return value.getId();
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  public List<AddressView> addresses() {
    return db
        .createQuery("select a from Address a where a.user.id=:user order by a.id", Address.class)
        .setParameter("user", current.id())
        .getResultList()
        .stream()
        .map(
            a ->
                new AddressView(
                    a.getId(),
                    a.getReceiverName(),
                    a.getReceiverPhone(),
                    a.getFullAddress(),
                    a.isDefaultAddress()))
        .toList();
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  public void deleteAddress(Long id) {
    db.find(User.class, current.id(), LockModeType.PESSIMISTIC_WRITE);
    Address value = required(Address.class, id);
    if (!value.getUser().getId().equals(current.id())) throw ApiException.notFound();
    boolean wasDefault = value.isDefaultAddress();
    db.remove(value);
    db.flush();
    if (wasDefault)
      db.createQuery("select a from Address a where a.user.id=:uid order by a.id", Address.class)
          .setParameter("uid", current.id())
          .setMaxResults(1)
          .getResultStream()
          .findFirst()
          .ifPresent(x -> x.setDefaultAddress(true));
  }

  public record VariantView(
      Long id,
      Long productId,
      String sku,
      String name,
      String colorCode,
      String colorName,
      String size,
      BigDecimal price,
      int stockQuantity,
      int warrantyMonths,
      boolean active) {}

  private VariantView view(ProductVariant v) {
    return new VariantView(
        v.getId(),
        v.getProduct().getId(),
        v.getSku(),
        v.getName(),
        v.getColorCode(),
        v.getColorName(),
        v.getSize(),
        v.getPrice(),
        v.getStockQuantity(),
        v.getWarrantyMonths(),
        v.isActive());
  }

  @PreAuthorize("permitAll()")
  public List<VariantView> variants(Long id) {
    Product p = required(Product.class, id);
    if (p.getStatus() != ProductStatus.ACTIVE) throw ApiException.notFound();
    return db
        .createQuery(
            "select v from ProductVariant v where v.product=:p and v.active=true order by v.id",
            ProductVariant.class)
        .setParameter("p", p)
        .getResultList()
        .stream()
        .map(this::view)
        .toList();
  }

  @PreAuthorize("hasRole('ADMIN')")
  public List<VariantView> adminVariants(Long id) {
    return db
        .createQuery(
            "select v from ProductVariant v where v.product.id=:id order by v.id",
            ProductVariant.class)
        .setParameter("id", id)
        .getResultList()
        .stream()
        .map(this::view)
        .toList();
  }

  @PreAuthorize("hasRole('ADMIN')")
  public VariantView saveVariant(
      Long productId,
      Long id,
      String sku,
      String name,
      String colorCode,
      String colorName,
      String size,
      BigDecimal price,
      int openingStock,
      int warrantyMonths,
      boolean active) {
    Product p = lockProduct(productId);
    ProductVariant v = id == null ? new ProductVariant() : required(ProductVariant.class, id);
    if (id != null && !v.getProduct().getId().equals(productId)) throw ApiException.notFound();
    long count =
        db.createQuery("select count(v) from ProductVariant v where v.product=:p", Long.class)
            .setParameter("p", p)
            .getSingleResult();
    if (id == null && count == 0 && openingStock != p.getStockQuantity())
      throw ApiException.conflict(
          "Biến thể đầu tiên phải nhận toàn bộ tồn cũ; sau đó nhập/xuất qua nghiệp vụ kho");
    if (id == null && count > 0 && openingStock != 0)
      throw ApiException.conflict("Biến thể mới bắt đầu tồn 0, hãy nhập kho sau khi tạo");
    if (id != null && openingStock != v.getStockQuantity())
      throw ApiException.conflict("Thay đổi tồn qua nghiệp vụ kho");
    if (id != null && v.getPrice().compareTo(price) != 0) priceHistory(p, v, v.getPrice(), price);
    v.setProduct(p);
    v.setSku(sku);
    v.setName(name);
    v.setColorCode(colorCode==null || colorCode.isBlank()?null:colorCode.strip());
    v.setColorName(colorName==null || colorName.isBlank()?null:colorName.strip());
    v.setSize(size==null || size.isBlank()?null:size.strip());
    v.setPrice(price);
    v.setWarrantyMonths(warrantyMonths);
    v.setActive(active);
    if (id == null) {
      v.setStockQuantity(openingStock);
      db.persist(v);
    }
    if (!active && v.getStockQuantity() != 0)
      throw ApiException.conflict("Chỉ ngừng biến thể khi tồn đã về 0");
    db.flush();
    OutboxEvent changed = new OutboxEvent();
    changed.setType("PRODUCT_CHANGED");
    changed.setPayload(productId.toString());
    db.persist(changed);
    return view(v);
  }

  @PreAuthorize("hasRole('ADMIN')")
  public void visibility(Long id,boolean active) {
    ProductVariant variant=required(ProductVariant.class,id);
    lockProduct(variant.getProduct().getId());
    db.refresh(variant,LockModeType.PESSIMISTIC_WRITE);
    saveVariant(variant.getProduct().getId(),id,variant.getSku(),variant.getName(),
        variant.getColorCode(),variant.getColorName(),variant.getSize(),variant.getPrice(),
        variant.getStockQuantity(),variant.getWarrantyMonths(),active);
  }

  public void priceHistory(Product p, ProductVariant v, BigDecimal oldPrice, BigDecimal newPrice) {
    vn.motoshop.entity.PriceHistory h = new PriceHistory();
    h.setProduct(p);
    h.setVariant(v);
    h.setOldPrice(oldPrice);
    h.setNewPrice(newPrice);
    h.setChangedBy(actor());
    db.persist(h);
  }

  public StockMovement movement(
      Product p, ProductVariant variant, int quantity, String reason, Long orderId) {
    StockMovement m = new StockMovement();
    m.setProduct(p);
    m.setVariant(variant);
    m.setQuantity(quantity);
    m.setReason(reason);
    m.setOrderId(orderId);
    m.setActor(actor());
    db.persist(m);
    return m;
  }

  @PreAuthorize("hasRole('ADMIN')")
  public void adjustStock(Long variantId, int delta, String reason) {
    ProductVariant v = required(ProductVariant.class, variantId);
    Product p = lockProduct(v.getProduct().getId());
    db.refresh(v);
    if (p.getProductType() == ProductType.MOTORBIKE)
      throw ApiException.conflict("Nhập xe qua số khung và số máy");
    if ((long) v.getStockQuantity() + delta < 0
        || (long) v.getStockQuantity() + delta > Integer.MAX_VALUE)
      throw ApiException.conflict("Số lượng tồn không hợp lệ");
    v.setStockQuantity(v.getStockQuantity() + delta);
    p.setStockQuantity(Math.addExact(p.getStockQuantity(), delta));
    movement(p, v, delta, reason, null);
  }

  @PreAuthorize("hasRole('ADMIN')")
  public void transferStock(Long sourceId, Long targetId, int quantity, List<Long> unitIds) {
    ProductVariant source = required(ProductVariant.class, sourceId);
    ProductVariant target = required(ProductVariant.class, targetId);
    Product product = lockProduct(source.getProduct().getId());
    db.refresh(source);
    db.refresh(target);
    if (sourceId.equals(targetId)
        || !target.getProduct().getId().equals(product.getId())
        || !target.isActive()
        || quantity <= 0
        || source.getStockQuantity() < quantity)
      throw ApiException.conflict("Chuyển tồn không hợp lệ");
    if (product.getProductType() == ProductType.MOTORBIKE) {
      if (unitIds == null || new HashSet<>(unitIds).size() != quantity)
        throw ApiException.conflict("Chọn đủ số khung cần chuyển");
      for (Long id : unitIds) {
        VehicleUnit unit = required(VehicleUnit.class, id);
        db.refresh(unit, LockModeType.PESSIMISTIC_WRITE);
        if (!"AVAILABLE".equals(unit.getStatus()) || !unit.getVariant().getId().equals(sourceId))
          throw ApiException.conflict("Xe không nằm trong tồn nguồn");
        unit.setVariant(target);
      }
    }
    int targetBefore=target.getStockQuantity();
    BigDecimal movedCost=source.getAverageCost();
    BigDecimal targetCost=target.getAverageCost();
    BigDecimal combinedCost=null;
    if(movedCost!=null && (targetBefore==0 || targetCost!=null))
      combinedCost=(targetBefore==0?BigDecimal.ZERO:targetCost.multiply(BigDecimal.valueOf(targetBefore)))
          .add(movedCost.multiply(BigDecimal.valueOf(quantity)))
          .divide(BigDecimal.valueOf((long)targetBefore+quantity),2,java.math.RoundingMode.HALF_UP);
    source.setStockQuantity(source.getStockQuantity() - quantity);
    target.setStockQuantity(Math.addExact(targetBefore, quantity));
    target.setAverageCost(combinedCost);
    movement(product, source, -quantity, "TRANSFER_VARIANT", null).setUnitCost(movedCost);
    movement(product, target, quantity, "TRANSFER_VARIANT", null).setUnitCost(movedCost);
  }

  @PreAuthorize("hasRole('ADMIN')")
  public Long receiveVehicle(Long variantId, String chassis, String engine, boolean addStock) {
    if(variantId==null || chassis==null || chassis.isBlank() || engine==null || engine.isBlank() || chassis.length()>100 || engine.length()>100)
      throw ApiException.conflict("Hãy nhập phiên bản, số khung và số máy hợp lệ");
    chassis=chassis.strip();engine=engine.strip();
    ProductVariant v = required(ProductVariant.class, variantId);
    Product p = lockProduct(v.getProduct().getId());
    db.refresh(v);
    if (p.getProductType() != ProductType.MOTORBIKE)
      throw ApiException.conflict("Chỉ xe máy có số khung");
    if (!addStock) {
      long registered =
          db.createQuery(
                  "select count(u) from VehicleUnit u where u.variant=:v and u.status='AVAILABLE'",
                  Long.class)
              .setParameter("v", v)
              .getSingleResult();
      if (registered >= v.getStockQuantity())
        throw ApiException.conflict("Đã đăng ký đủ số xe tồn cũ");
    }
    VehicleUnit unit = new VehicleUnit();
    unit.setVariant(v);
    unit.setChassisNumber(chassis);
    unit.setEngineNumber(engine);
    db.persist(unit);
    if (addStock) {
      v.setStockQuantity(Math.addExact(v.getStockQuantity(), 1));
      p.setStockQuantity(Math.addExact(p.getStockQuantity(), 1));
      movement(p, v, 1, "RECEIVE_VEHICLE", null);
    }
    return unit.getId();
  }

  @PreAuthorize("hasRole('ADMIN')")
  public void assignVehicle(Long unitId, Long itemId) {
    OrderItem item = required(OrderItem.class, itemId);
    Order order = lockedOrder(item.getOrder().getId());
    lockProduct(item.getProduct().getId());
    VehicleUnit unit = db.find(VehicleUnit.class, unitId, LockModeType.PESSIMISTIC_WRITE);
    if (unit == null
        || item.getVariant() == null
        || !unit.getVariant().getId().equals(item.getVariant().getId())
        || Set.of("CANCELLED", "DONE").contains(order.getStatus()))
      throw ApiException.conflict("Xe không phù hợp dòng đơn");
    if (unit.getOrderItem() != null && !"AVAILABLE".equals(unit.getStatus())) {
      if (unit.getOrderItem().getId().equals(itemId)) return;
      throw ApiException.conflict("Xe đã được gán đơn khác");
    }
    if (!"AVAILABLE".equals(unit.getStatus()))
      throw ApiException.conflict("Xe chưa sẵn sàng bàn giao");
    long count =
        db.createQuery("select count(u) from VehicleUnit u where u.orderItem=:item", Long.class)
            .setParameter("item", item)
            .getSingleResult();
    if (count >= item.getQuantity()) throw ApiException.conflict("Đã gán đủ xe");
    unit.setOrderItem(item);
    unit.setStatus("RESERVED");
    List<java.math.BigDecimal> costs =
        db.createQuery(
                "select u.acquisitionCost from VehicleUnit u where u.orderItem=:i",
                BigDecimal.class)
            .setParameter("i", item)
            .getResultList();
    if (costs.size() == item.getQuantity() && costs.stream().allMatch(Objects::nonNull))
      item.setUnitCostSnapshot(
          costs.stream()
              .reduce(BigDecimal.ZERO, BigDecimal::add)
              .divide(BigDecimal.valueOf(item.getQuantity()), 2, java.math.RoundingMode.HALF_UP));
    vn.motoshop.entity.VehicleAssignment assignment = new VehicleAssignment();
    assignment.setVehicleUnit(unit);
    assignment.setOrderItem(item);
    db.persist(assignment);
  }

  public record OrderVehicle(Long id, Long variantId, String chassisNumber,
      String engineNumber, String status, Long orderItemId) {}

  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public List<OrderVehicle> vehiclesForOrder(Long orderId) {
    required(Order.class, orderId);
    List<VehicleUnit> units = db.createQuery(
        "select u from VehicleUnit u where u.orderItem in "
        + "(select i from OrderItem i where i.order.id=:id) or "
        + "(u.status='AVAILABLE' and u.variant.id in "
        + "(select i.variant.id from OrderItem i where i.order.id=:id)) order by u.id", VehicleUnit.class)
        .setParameter("id", orderId).getResultList();
    List<OrderVehicle> result = new ArrayList<>();
    for (VehicleUnit unit : units) {
      result.add(new OrderVehicle(unit.getId(), unit.getVariant().getId(), unit.getChassisNumber(),
          unit.getEngineNumber(), unit.getStatus(), unit.getOrderItem() == null ? null : unit.getOrderItem().getId()));
    }
    return result;
  }

  @PreAuthorize("hasRole('ADMIN')")
  public void assignOrderVehicle(Long orderId, Long itemId, Long unitId) {
    lockedOrder(orderId);
    OrderItem item = required(OrderItem.class, itemId);
    if (!item.getOrder().getId().equals(orderId)) throw ApiException.notFound();
    assignVehicle(unitId, itemId);
  }

  private BigDecimal received(Order order) { return order.getCashReceived(); }

  private BigDecimal refunded(Order order) {
    return db.createQuery("select coalesce(sum(r.amount),0) from Refund r where r.order=:o and r.voided=false", BigDecimal.class)
        .setParameter("o", order).getSingleResult();
  }

  public BigDecimal outstanding(Order order) {
    return order.getTotalAmount().subtract(received(order));
  }

  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public BigDecimal adminOrderCash(Long orderId) {
    Order order = db.find(Order.class, orderId);
    if (order == null) throw ApiException.notFound();
    return order.getCashReceived();
  }



  @PreAuthorize("hasRole('ADMIN')")
  public Long collectCash(Long orderId,BigDecimal additional,BigDecimal expectedReceived) {
    if(additional==null || additional.signum()<=0 || expectedReceived==null || expectedReceived.signum()<0)
      throw ApiException.conflict("Số tiền thu thêm không hợp lệ");
    return confirmCash(orderId,expectedReceived.add(additional),expectedReceived);
  }

  @PreAuthorize("hasRole('ADMIN')")
  public Long confirmCash(Long orderId, BigDecimal receivedTotal, BigDecimal expectedReceived) {
    Order order = lockedOrder(orderId);
    if (receivedTotal == null || expectedReceived == null || receivedTotal.signum() < 0
        || expectedReceived.signum() < 0 || receivedTotal.scale() > 2
        || receivedTotal.precision() - receivedTotal.scale() > 13)
      throw ApiException.conflict("Tổng tiền mặt không hợp lệ");
    BigDecimal before = order.getCashReceived();
    // A repeated confirmation is a no-op, even when the original response was lost.
    if (receivedTotal.compareTo(before) == 0) return orderId;
    if (before.compareTo(expectedReceived) != 0)
      throw ApiException.conflict("Số tiền đã thay đổi; tải lại đơn trước khi xác nhận");
    if ("CANCELLED".equals(order.getStatus()) || receivedTotal.compareTo(before) < 0
        || receivedTotal.compareTo(order.getTotalAmount()) > 0)
      throw ApiException.conflict("Không được giảm tiền đã nhận, thu vượt tổng đơn hoặc thu đơn đã hủy");
    order.setCashReceived(receivedTotal);
    order.setCashReceivedAt(Instant.now());
    order.setCashReceivedBy(actor());
    order.setPaymentReview("DONE".equals(order.getStatus()) && outstanding(order).signum() > 0);
    OutboxEvent event = new OutboxEvent();
    event.setOrderId(orderId); event.setType("CASH_COLLECTED"); db.persist(event);
    return orderId;
  }

  private Long cashRefund(
      Order order, BigDecimal amount, String key, String reason, ReturnRequest returnRequest) {
    Optional<Refund> existing =
        db.createQuery("select r from Refund r where r.receiptKey=:key", Refund.class)
            .setParameter("key", key)
            .getResultStream()
            .findFirst();
    if (existing.isPresent()) {
      Refund r = existing.get();
      if (!r.getOrder().getId().equals(order.getId())
          || r.getAmount().compareTo(amount) != 0
          || !reason.equals(r.getReason())) throw ApiException.conflict("Mã phiếu hoàn đã dùng");
      return r.getId();
    }
    if (amount.signum() <= 0 || amount.compareTo(received(order).subtract(refunded(order))) > 0)
      throw ApiException.conflict("Số tiền hoàn không hợp lệ");
    Refund r = new Refund();
    r.setOrder(order);
    r.setRefundedBy(actor());
    r.setAmount(amount);
    r.setReceiptKey(key);
    r.setReason(reason);
    r.setReturnRequest(returnRequest);
    db.persist(r);
    return r.getId();
  }

  @PreAuthorize("hasRole('ADMIN')")
  public Long refundCancelled(Long orderId, BigDecimal amount, String key) {
    Order order = lockedOrder(orderId);
    if (!"CANCELLED".equals(order.getStatus()))
      throw ApiException.conflict("Chỉ hoàn đơn hủy qua API này");
    return cashRefund(order, amount, key, "CANCELLED_ORDER", null);
  }

  private OrderItem ownedDeliveredLine(Long itemId) {
    OrderItem item = required(OrderItem.class, itemId);
    Order order = lockedOrder(item.getOrder().getId());
    if (!order.getUser().getId().equals(current.id())) throw ApiException.notFound();
    if (!"DONE".equals(order.getStatus()) || order.getDeliveredAt() == null)
      throw ApiException.conflict("Đơn chưa được bàn giao");
    return item;
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  @Transactional(readOnly=true)
  public Long customerOrderForItem(Long itemId) {
    List<Long> orderIds=db.createQuery(
        "select i.order.id from OrderItem i where i.id=:item and i.order.user.id=:user",Long.class)
        .setParameter("item",itemId).setParameter("user",current.id()).getResultList();
    return orderIds.isEmpty()?null:orderIds.getFirst();
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  public Long requestReturn(Long itemId, int quantity, String reason, List<Long> vehicleUnitIds) {
    OrderItem item = ownedDeliveredLine(itemId);
    if (db.createQuery(
                "select count(w) from WarrantyClaim w where w.orderItem=:i and w.status not in"
                    + " ('RETURNED','REJECTED')",
                Long.class)
            .setParameter("i", item)
            .getSingleResult()
        > 0)
      throw ApiException.conflict("Đang xử lý bảo hành; hãy hoàn tất trước khi yêu cầu trả hàng");
    if (item.isGift()) throw ApiException.conflict("Quà được xử lý cùng mặt hàng mua");
    if (Instant.now().isAfter(item.getOrder().getDeliveredAt().plus(Duration.ofDays(returnDays))))
      throw ApiException.conflict("Đã quá thời hạn đổi trả");
    long existing =
        db.createQuery(
                "select coalesce(sum(r.quantity),0) from ReturnRequest r where r.orderItem=:i and"
                    + " r.status<>'REJECTED'",
                Long.class)
            .setParameter("i", item)
            .getSingleResult();
    if (quantity < 1 || existing + quantity > item.getQuantity())
      throw ApiException.conflict("Vượt số lượng được trả");
    ReturnRequest r = new ReturnRequest();
    r.setOrderItem(item);
    r.setQuantity(quantity);
    r.setReason(reason);
    if (item.getProduct().getProductType() == ProductType.MOTORBIKE) {
      if (vehicleUnitIds == null || new HashSet<>(vehicleUnitIds).size() != quantity)
        throw ApiException.conflict("Chọn đủ xe cần trả theo số khung");
      for (Long unitId : vehicleUnitIds) {
        VehicleUnit unit = required(VehicleUnit.class, unitId);
        if (unit.getOrderItem() == null
            || !unit.getOrderItem().getId().equals(itemId)
            || !"DELIVERED".equals(unit.getStatus()))
          throw ApiException.conflict("Xe không thuộc dòng đơn");
        long pending =
            db.createQuery(
                    "select count(r) from ReturnRequest r join r.vehicleUnits u where u=:unit and"
                        + " r.status='PENDING'",
                    Long.class)
                .setParameter("unit", unit)
                .getSingleResult();
        if (pending > 0) throw ApiException.conflict("Xe đang có yêu cầu trả");
        r.getVehicleUnits().add(unit);
      }
    }
    db.persist(r);
    return r.getId();
  }

  @PreAuthorize("hasRole('ADMIN')")
  public void resolveReturn(
      Long id, boolean approved, boolean restock, String receiptKey, boolean giftsReturned) {
    ReturnRequest request = required(ReturnRequest.class, id);
    Order order = lockedOrder(request.getOrderItem().getOrder().getId());
    db.refresh(request);
    if (!"PENDING".equals(request.getStatus())) {
      if (approved && "REFUNDED".equals(request.getStatus())
          || !approved && "REJECTED".equals(request.getStatus())) return;
      throw ApiException.conflict("Yêu cầu đã xử lý");
    }
    if (approved) {
      List<OrderItem> gifts =
          db.createQuery("select i from OrderItem i where i.giftSource=:source", OrderItem.class)
              .setParameter("source", request.getOrderItem())
              .getResultList();
      if (!gifts.isEmpty() && !giftsReturned)
        throw ApiException.conflict("Cần nhận lại quà kèm đơn trước khi hoàn tiền");
      BigDecimal amount =
          request.getOrderItem().getUnitPrice().multiply(BigDecimal.valueOf(request.getQuantity()));
      if (amount.signum() > 0) cashRefund(order, amount, receiptKey, "RETURN_" + id, request);
      request.setRefundAmount(amount);
      if (restock) {
        OrderItem item = request.getOrderItem();
        restoreLine(item, request.getQuantity(), "RETURN");
        for (OrderItem gift : gifts) {
          int returnedQuantity =
              Math.multiplyExact(gift.getQuantity(), request.getQuantity()) / item.getQuantity();
          restoreLine(gift, returnedQuantity, "RETURN_GIFT");
        }
        request.setRestocked(true);
      }
      for (VehicleUnit unit : request.getVehicleUnits()) {
        unit.setStatus(restock ? "AVAILABLE" : "RETURN_INSPECTION");
        db.createQuery(
                "update VehicleAssignment a set a.returnedAt=:now where a.vehicleUnit=:u and"
                    + " a.orderItem=:i")
            .setParameter("now", Instant.now())
            .setParameter("u", unit)
            .setParameter("i", request.getOrderItem())
            .executeUpdate();
      }
      request.setStatus("REFUNDED");
    } else request.setStatus("REJECTED");
    request.setResolvedAt(Instant.now());
  }

  public void restoreLine(OrderItem item, int quantity, String reason) {
    Product p = lockProduct(item.getProduct().getId());
    if (item.getVariant() != null) {
      ProductVariant v = required(ProductVariant.class, item.getVariant().getId());
      v.setStockQuantity(Math.addExact(v.getStockQuantity(), quantity));
    }
    p.setStockQuantity(Math.addExact(p.getStockQuantity(), quantity));
    movement(p, item.getVariant(), quantity, reason, item.getOrder().getId());
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  public Long warranty(Long itemId, Long unitId, String issue) {
    OrderItem item = ownedDeliveredLine(itemId);
    java.time.Instant expiry =
        item.getOrder()
            .getDeliveredAt()
            .atZone(ZoneOffset.UTC)
            .plusMonths(item.getWarrantyMonths())
            .toInstant();
    if (item.getWarrantyMonths() <= 0 || Instant.now().isAfter(expiry))
      throw ApiException.conflict("Đã hết thời hạn bảo hành");
    long returned =
        db.createQuery(
                "select coalesce(sum(r.quantity),0) from ReturnRequest r where r.orderItem=:i and"
                    + " r.status='REFUNDED'",
                Long.class)
            .setParameter("i", item)
            .getSingleResult();
    if (returned >= item.getQuantity()) throw ApiException.conflict("Hàng đã hoàn trả");
    VehicleUnit unit = unitId == null ? null : required(VehicleUnit.class, unitId);
    if (item.getProduct().getProductType() == ProductType.MOTORBIKE && unit == null)
      throw ApiException.conflict("Chọn xe theo số khung");
    if (unit != null) {
      long owned =
          db.createQuery(
                  "select count(a) from VehicleAssignment a where a.vehicleUnit=:u and"
                      + " a.orderItem=:i and a.returnedAt is null and a.cancelledAt is null",
                  Long.class)
              .setParameter("u", unit)
              .setParameter("i", item)
              .getSingleResult();
      if (owned == 0) throw ApiException.conflict("Xe không còn thuộc lần mua này");
    }
    if (db.createQuery(
                "select count(w) from WarrantyClaim w where w.orderItem=:i and w.status not in"
                    + " ('RETURNED','REJECTED') and (:unit is null or w.vehicleUnit.id=:unit)",
                Long.class)
            .setParameter("i", item)
            .setParameter("unit", unitId)
            .getSingleResult()
        > 0)
      throw ApiException.conflict("Sản phẩm hoặc xe này đang có yêu cầu bảo hành chưa kết thúc");
    if (db.createQuery(
                "select count(r) from ReturnRequest r where r.orderItem=:i and r.status='PENDING'",
                Long.class)
            .setParameter("i", item)
            .getSingleResult()
        > 0) throw ApiException.conflict("Đang xử lý yêu cầu trả hàng");
    WarrantyClaim claim = new WarrantyClaim();
    claim.setOrderItem(item);
    claim.setVehicleUnit(unit);
    claim.setIssue(issue);
    db.persist(claim);
    return claim.getId();
  }

  @PreAuthorize("hasRole('ADMIN')")
  public void resolveWarranty(Long id, boolean approved, String resolution) {
    throw ApiException.conflict("Hãy dùng các bước tiếp nhận, sửa chữa và trả khách của bảo hành");
  }

  @PreAuthorize("hasRole('ADMIN')")
  public Long promotion(
      Long id,
      Long productId,
      String name,
      String type,
      BigDecimal discount,
      Instant start,
      Instant end,
      Long giftVariantId,
      Integer giftQuantity,
      boolean active) {
    Product p = lockProduct(productId);
    if (!Set.of("PERCENTAGE", "FIXED_AMOUNT", "GIFT").contains(type) || !start.isBefore(end))
      throw ApiException.conflict("Loại hoặc thời gian khuyến mãi không hợp lệ");
    if (discount == null
        || discount.signum() < 0
        || ("PERCENTAGE".equals(type) && discount.compareTo(new BigDecimal("100")) > 0))
      throw ApiException.conflict("Mức giảm không hợp lệ");
    ProductVariant gift = null;
    if ("GIFT".equals(type)) {
      gift = required(ProductVariant.class, giftVariantId);
      if (giftQuantity == null
          || giftQuantity <= 0
          || !gift.isActive()
          || gift.getProduct().getProductType() != ProductType.ACCESSORY)
        throw ApiException.conflict("Quà phải là biến thể phụ kiện đang bán");
    }
    Promotion promotion = id == null ? new Promotion() : required(Promotion.class, id);
    promotion.setProduct(p);
    promotion.setName(name);
    promotion.setType(type);
    promotion.setDiscountValue(discount);
    promotion.setStartAt(start);
    promotion.setEndAt(end);
    promotion.setGiftVariant(gift);
    promotion.setGiftQuantity(giftQuantity);
    promotion.setActive(active);
    if (id == null) db.persist(promotion);
    return promotion.getId();
  }

  public record Ledger(Long id, String kind, BigDecimal amount, Instant at) {}

  @PreAuthorize("hasAnyRole('CUSTOMER','ADMIN')")
  public List<Ledger> ledger(Long orderId) {
    Order order = required(Order.class, orderId);
    boolean seller =
        org.springframework.security.core.context.SecurityContextHolder.getContext()
            .getAuthentication()
            .getAuthorities()
            .stream()
            .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    if (!seller && !order.getUser().getId().equals(current.id())) throw ApiException.notFound();
    ArrayList<StoreBusinessService.Ledger> list = new ArrayList<Ledger>();
    if (order.getCashReceived().signum() > 0)
      list.add(new Ledger(order.getId(), "CASH_TOTAL", order.getCashReceived(), order.getCashReceivedAt()));
    db.createQuery("select r from Refund r where r.order=:o and r.voided=false", Refund.class)
        .setParameter("o", order)
        .getResultList()
        .forEach(
            r -> list.add(new Ledger(r.getId(), "CASH_REFUND", r.getAmount(), r.getRefundedAt())));
    list.sort(Comparator.comparing(Ledger::at));
    return list;
  }
}
