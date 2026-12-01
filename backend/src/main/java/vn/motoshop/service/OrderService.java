package vn.motoshop.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.document.Cart;
import vn.motoshop.dto.*;
import vn.motoshop.entity.*;
import vn.motoshop.exception.ApiException;
import vn.motoshop.repository.*;
import vn.motoshop.security.CurrentUser;

@Service
public class OrderService {
  private final OrderRepository orders;
  private final OrderItemRepository items;
  private final CurrentUser current;
  private final EntityManager db;
  private final SelectionService selections;
  private final StoreBusinessService business;
  private final ObjectMapper mapper;
  private final BigDecimal shippingFee;

  @Value("${app.orders.reservation-minutes:120}")
  private long reservationMinutes;

  public OrderService(
      OrderRepository orders,
      OrderItemRepository items,
      CurrentUser current,
      EntityManager db,
      SelectionService selections,
      StoreBusinessService business,
      @org.springframework.beans.factory.annotation.Qualifier("importObjectMapper")
          ObjectMapper mapper,
      @Value("${app.orders.delivery-fee:0}") BigDecimal shippingFee) {
    this.orders = orders;
    this.items = items;
    this.current = current;
    this.db = db;
    this.selections = selections;
    this.business = business;
    this.mapper = mapper;
    this.shippingFee = shippingFee;
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  @Transactional(readOnly = true)
  public Optional<OrderDto> existing(UUID requestId) {
    return orders.findByUser_IdAndCheckoutKey(current.id(), requestId).map(this::detail);
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  @Transactional
  public OrderDto place(CartStore.Snapshot cart, CheckoutForm request) {
    Long uid = current.id();
    if (!uid.equals(cart.userId())) throw ApiException.notFound();
    return create(uid, cart, request, null);
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  @Transactional
  public OrderDto placeQuoted(CartStore.Snapshot cart, CheckoutForm request, Long quoteId) {
    AdminQuote quote = db.find(AdminQuote.class, quoteId, LockModeType.PESSIMISTIC_WRITE);
    if (quote == null || !quote.getCustomer().getId().equals(current.id()))
      throw ApiException.notFound();
    if (quote.getConfirmedOrder() != null) return mine(quote.getConfirmedOrder().getId());
    if (!"OFFERED".equals(quote.getStatus()) || !quote.getExpiresAt().isAfter(Instant.now()))
      throw ApiException.conflict("Báo giá đã hết hiệu lực");
    if (cart.items().size() != 1
        || !Objects.equals(cart.items().getFirst().variantId(), quote.getVariant().getId())
        || cart.items().getFirst().quantity() != quote.getQuantity())
      throw ApiException.conflict("Lựa chọn không khớp báo giá");
    vn.motoshop.dto.OrderDto order = create(current.id(), cart, request, quote);
    quote.setConfirmedOrder(db.getReference(Order.class, order.id()));
    quote.setStatus("ACCEPTED");
    return order;
  }

  @PreAuthorize("hasRole('ADMIN')")
  @Transactional
  public OrderDto placeCounter(Long customerId, CartStore.Snapshot cart, CheckoutForm request) {
    vn.motoshop.dto.OrderDto order = create(customerId, cart, request, null);
    Order stored = db.find(Order.class, order.id());
    db.createQuery("delete from OutboxEvent e where e.orderId=:id and e.type='ORDER_PLACED'")
        .setParameter("id", order.id())
        .executeUpdate();
    stored.setChannel("COUNTER");
    stored.setReservedUntil(null);
    return detail(stored);
  }

  private OrderDto create(
      Long uid, CartStore.Snapshot cart, CheckoutForm request, AdminQuote negotiated) {
    db.find(User.class, uid, LockModeType.PESSIMISTIC_WRITE);
    Optional<Order> previous = orders.findByUser_IdAndCheckoutKey(uid, request.getRequestId());
    if (previous.isPresent()) return detail(previous.get());
    if (!"CASH".equals(request.getPaymentMethod()) || request.getOrderType() != OrderType.RETAIL)
      throw ApiException.conflict("Cửa hàng nhận tiền mặt, chọn đơn RETAIL và thanh toán tiền mặt");
    if (cart.items().isEmpty()) throw ApiException.conflict("Giỏ hàng đang trống");
    Instant now = Instant.now();
    java.util.TreeMap<vn.motoshop.document.Cart.Key,Integer> selected = new TreeMap<Cart.Key, Integer>();
    cart.items().forEach(line -> selected.merge(line.key(), line.quantity(), Math::addExact));
    if (selected.values().stream().anyMatch(q -> q < 1 || q > 99))
      throw ApiException.conflict("Số lượng không hợp lệ");

    java.util.TreeSet<Long> productIds = new TreeSet<Long>();
    selected.keySet().forEach(key -> productIds.add(key.productId()));
    List<Promotion> promotions =
        db.createQuery(
                """
                select p from Promotion p where p.product.id in :ids and p.active=true
                and p.startAt<=:now and p.endAt>:now order by p.id
                """,
                Promotion.class)
            .setParameter("ids", productIds)
            .setParameter("now", now)
            .getResultList();
    promotions.stream()
        .filter(p -> p.getGiftVariant() != null)
        .forEach(p -> productIds.add(p.getGiftVariant().getProduct().getId()));
    for (Long id : productIds) {
      if (db.find(Product.class, id, LockModeType.PESSIMISTIC_WRITE) == null)
        throw ApiException.notFound();
    }
    Order order = new Order();
    order.setUser(db.getReference(User.class, uid));
    order.setCheckoutKey(request.getRequestId());
    order.setOrderType("RETAIL");
    order.setStatus("NEW");
    order.setCustomerName(request.getCustomerName());
    order.setPhone(request.getPhone());
    order.setAddress(request.getAddress());
    order.setNote(request.getNote());
    order.setCreatedAt(now);
    order.setReservedUntil(now.plusSeconds(reservationMinutes * 60));
    order.setFulfillmentMethod(
        request.getFulfillmentMethod() == null ? "DELIVERY" : request.getFulfillmentMethod());
    Long addressId = request.getAddressId();
    if (addressId == null && (request.getAddress() == null || request.getAddress().isBlank())) {
      addressId =
          db.createQuery(
                  "select a.id from Address a where a.user.id=:uid and a.defaultAddress=true",
                  Long.class)
              .setParameter("uid", uid)
              .getResultStream()
              .findFirst()
              .orElse(null);
    }
    if (addressId != null) {
      Address address = db.find(Address.class, addressId);
      if (address == null || !address.getUser().getId().equals(uid)) throw ApiException.notFound();
      order.setCustomerName(address.getReceiverName());
      order.setPhone(address.getReceiverPhone());
      order.setAddress(address.getFullAddress());
    }
    if ("PICKUP".equals(order.getFulfillmentMethod())) {
      if (request.getPickupAt() == null || !request.getPickupAt().isAfter(now))
        throw ApiException.conflict("Lịch nhận phải ở tương lai");
      order.setPickupAt(request.getPickupAt());
      order.setShippingFee(BigDecimal.ZERO);
      if (order.getAddress() == null) order.setAddress("Nhận tại cửa hàng");
    } else if ("DELIVERY".equals(order.getFulfillmentMethod())) {
      if (order.getAddress() == null || order.getAddress().isBlank())
        throw ApiException.conflict("Cần địa chỉ giao");
      if (shippingFee.signum() < 0) throw new IllegalStateException("Phí giao không hợp lệ");
      order.setShippingFee(shippingFee);
    } else throw ApiException.conflict("Hình thức nhận hàng không hợp lệ");
    order.setTotalAmount(BigDecimal.ZERO);
    orders.saveAndFlush(order);
    ArrayList<OrderItem> lines = new ArrayList<OrderItem>();
    BigDecimal total = order.getShippingFee();
    for (Map.Entry<vn.motoshop.document.Cart.Key,Integer> entry : selected.entrySet()) {
      Product p = db.find(Product.class, entry.getKey().productId());
      SelectionService.Selection selection = selections.resolve(p, entry.getKey().variantId(), entry.getKey().colorCode());
      if (negotiated != null)
        selection =
            new SelectionService.Selection(
                selection.variantId(),
                selection.colorCode(),
                selection.colorName(),
                selection.size(),
                negotiated.getUnitPrice(),
                selection.stock(),
                selection.warrantyMonths());
      PromotionPricing.Offer offer =
          PromotionPricing.select(
              selection.price(),
              (negotiated == null ? promotions : List.<Promotion>of())
                  .stream().filter(promo -> promo.getProduct().getId().equals(p.getId())).toList());
      BigDecimal discount = offer.discount();
      Promotion gift = offer.gift();
      Promotion bestDiscount = offer.bestDiscount();
      OrderItem line = line(order, p, selection, entry.getValue(), discount, false);
      if (negotiated != null) line.setAdminQuoteId(negotiated.getId());
      lines.add(line);
      if (bestDiscount != null) snapshotPromotion(line, bestDiscount, discount);
      total = total.add(line.getUnitPrice().multiply(BigDecimal.valueOf(line.getQuantity())));
      if (gift != null) {
        ProductVariant v = gift.getGiftVariant();
        SelectionService.Selection giftSelection = selections.resolve(v.getProduct(), v.getId(), v.getColorCode());
        int quantity = Math.multiplyExact(entry.getValue(), gift.getGiftQuantity());
        if (quantity > 9999) throw ApiException.conflict("Số lượng quà vượt giới hạn");
        OrderItem giftLine =
            line(order, v.getProduct(), giftSelection, quantity, giftSelection.price(), true);
        giftLine.setGiftSource(line);
        snapshotPromotion(line, gift, BigDecimal.ZERO);
        lines.add(giftLine);
      }
    }
    if (total.precision() - total.scale() > 13)
      throw ApiException.conflict("Tổng tiền vượt giới hạn");
    order.setTotalAmount(total);
    boolean containsBike =
        lines.stream().anyMatch(i -> i.getProduct().getProductType() == ProductType.MOTORBIKE);
    if ((containsBike || total.compareTo(new BigDecimal("20000000")) >= 0)
        && !"PICKUP".equals(order.getFulfillmentMethod()))
      throw ApiException.conflict("Đơn có xe hoặc từ 20 triệu đồng phải nhận tại cửa hàng");
    items.saveAllAndFlush(lines);
    OutboxEvent outbox = new OutboxEvent();
    outbox.setType("ORDER_PLACED");
    outbox.setOrderId(order.getId());
    try {
      outbox.setPayload(mapper.writeValueAsString(cart));
    } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
      throw new IllegalStateException(ex);
    }
    db.persist(outbox);
    return OrderDto.from(order, lines);
  }

  private void snapshotPromotion(OrderItem item, Promotion promotion, BigDecimal discount) {
    vn.motoshop.entity.AppliedPromotion applied = new AppliedPromotion();
    applied.setOrderItem(item);
    applied.setPromotion(promotion);
    applied.setNameSnapshot(promotion.getName());
    applied.setTypeSnapshot(promotion.getType());
    applied.setDiscountValueSnapshot(promotion.getDiscountValue());
    applied.setUnitDiscount(discount);
    if (promotion.getGiftVariant() != null)
      applied.setGiftSkuSnapshot(promotion.getGiftVariant().getSku());
    applied.setGiftQuantitySnapshot(promotion.getGiftQuantity());
    db.persist(applied);
  }

  private OrderItem line(
      Order order,
      Product product,
      SelectionService.Selection selection,
      int quantity,
      BigDecimal discount,
      boolean gift) {
    if (!gift && selection.price().signum() <= 0)
      throw ApiException.conflict("Phiên bản chưa có giá bán, vui lòng liên hệ cửa hàng");
    if (product.getStatus() != ProductStatus.ACTIVE || selection.stock() < quantity)
      throw ApiException.conflict("Không đủ hàng cho " + product.getName());
    ProductVariant variant =
        selection.variantId() == null ? null : db.find(ProductVariant.class, selection.variantId());
    if (variant != null) {
      if (!variant.isActive() || variant.getStockQuantity() < quantity)
        throw ApiException.conflict("Biến thể không đủ hàng");
      variant.setStockQuantity(variant.getStockQuantity() - quantity);
    }
    if (product.getStockQuantity() < quantity) throw ApiException.conflict("Tồn tổng không đủ");
    product.setStockQuantity(product.getStockQuantity() - quantity);
    OrderItem item = new OrderItem();
    item.setOrder(order);
    item.setProduct(product);
    item.setVariant(variant);
    item.setProductNameSnapshot(product.getName());
    item.setSkuSnapshot(variant == null ? product.getSku() : variant.getSku());
    item.setVariantNameSnapshot(variant == null ? null : variant.getName());
    item.setColorCode(selection.colorCode());
    item.setColorName(selection.colorName());
    item.setSizeSnapshot(selection.size());
    item.setWarrantyMonths(selection.warrantyMonths());
    item.setQuantity(quantity);
    item.setGift(gift);
    item.setDiscountApplied(discount);
    item.setUnitPrice(selection.price().subtract(discount));
    item.setUnitCostSnapshot(variant == null ? null : variant.getAverageCost());
    db.persist(item);
    business.movement(
        product, variant, -quantity, gift ? "GIFT_RESERVED" : "ORDER_RESERVED", order.getId());
    return item;
  }

  private OrderDto detail(Order order) {
    return OrderDto.from(order, items.findByOrder_IdOrderById(order.getId()));
  }

  private Pageable page(int page, int size) {
    return PageRequest.of(
        page, size, Sort.by("createdAt").descending().and(Sort.by("id").descending()));
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  @Transactional(readOnly = true)
  public PageResponse<OrderSummaryDto> mine(int page, int size) {
    return PageResponse.of(
        orders.findByUser_Id(current.id(), page(page, size)).map(OrderSummaryDto::from));
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  @Transactional(readOnly = true)
  public OrderDto mine(Long id) {
    return detail(orders.findByIdAndUser_Id(id, current.id()).orElseThrow(ApiException::notFound));
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  @Transactional
  public OrderDto cancelMine(Long id) {
    Order order = business.lockedOrder(id);
    if (!order.getUser().getId().equals(current.id())) throw ApiException.notFound();
    if ("CANCELLED".equals(order.getStatus())) return detail(order);
    if (!"NEW".equals(order.getStatus()))
      throw ApiException.conflict("Khách chỉ hủy đơn chưa xác nhận");
    cancel(order);
    return detail(order);
  }

  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public PageResponse<OrderSummaryDto> all(int page, int size) {
    return PageResponse.of(orders.findAll(page(page, size)).map(OrderSummaryDto::from));
  }

  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public OrderDto admin(Long id) {
    return detail(orders.findById(id).orElseThrow(ApiException::notFound));
  }

  public record StatusCount(String status, long count) {}

  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public List<StatusCount> stats() {
    List<StatusCount> result = new ArrayList<>();
    for (vn.motoshop.repository.OrderRepository.StatusCount status : orders.countsByStatus())
      result.add(new StatusCount(status.getStatus(), status.getCount()));
    return result;
  }

  public static List<OrderStatus> allowedTransitions(String status, String fulfillmentMethod) {
    return switch (status) {
      case "NEW" -> List.of(OrderStatus.CONFIRMED, OrderStatus.CANCELLED);
      case "CONFIRMED" -> List.of("PICKUP".equals(fulfillmentMethod)
          ? OrderStatus.READY_FOR_PICKUP : OrderStatus.SHIPPING, OrderStatus.CANCELLED);
      case "SHIPPING", "READY_FOR_PICKUP" -> List.of(OrderStatus.DONE);
      case "PAID" -> List.of(OrderStatus.SHIPPING, OrderStatus.DONE, OrderStatus.CANCELLED);
      default -> List.of();
    };
  }

  @PreAuthorize("hasRole('ADMIN')")
  @Transactional
  public OrderDto transition(Long id, OrderStatus next) {
    Order order = business.lockedOrder(id);
    String old = order.getStatus();
    if (old.equals(next.name())) return detail(order);
    boolean allowed = allowedTransitions(order.getStatus(), order.getFulfillmentMethod()).contains(next);
    if (!allowed) throw ApiException.conflict("Chuyển trạng thái không hợp lệ");
    if (next == OrderStatus.CANCELLED) {
      cancel(order);
      return detail(order);
    }
    if (next == OrderStatus.DONE
        || next == OrderStatus.SHIPPING
        || next == OrderStatus.READY_FOR_PICKUP) {
      if (next == OrderStatus.DONE
          && business.outstanding(order).signum() != 0)
        throw ApiException.conflict("Cần ghi nhận đủ tiền mặt trước khi hoàn tất");
      for (OrderItem item : items.findByOrder_IdOrderById(id)) {
        if (item.getProduct().getProductType() == ProductType.MOTORBIKE) {
          long count =
              db.createQuery("select count(u) from VehicleUnit u where u.orderItem=:i", Long.class)
                  .setParameter("i", item)
                  .getSingleResult();
          if (count != item.getQuantity())
            throw ApiException.conflict("Cần gán đủ số khung và số máy trước bàn giao");
        }
      }
    }
    if (next == OrderStatus.DONE) {
      order.setDeliveredAt(Instant.now());
      OutboxEvent completed = new OutboxEvent();
      completed.setType("ORDER_COMPLETED");
      completed.setOrderId(id);
      db.persist(completed);
      db.createQuery(
              "update VehicleUnit u set u.status='DELIVERED' where u.orderItem.id in (select i.id"
                  + " from OrderItem i where i.order.id=:id)")
          .setParameter("id", id)
          .executeUpdate();
    }
    order.setStatus(next.name());
    return detail(order);
  }

  private void cancel(Order order) {
    List<OrderItem> lines = items.findByOrder_IdOrderById(order.getId());
    lines.stream()
        .sorted(Comparator.comparing(i -> i.getProduct().getId()))
        .forEach(i -> business.restoreLine(i, i.getQuantity(), "CANCEL_ORDER"));
    db.createQuery(
            "update VehicleUnit u set u.orderItem=null,u.status='AVAILABLE' where u.orderItem.id in"
                + " (select i.id from OrderItem i where i.order.id=:id)")
        .setParameter("id", order.getId())
        .executeUpdate();
    db.createQuery(
            "update VehicleAssignment a set a.cancelledAt=:now where a.orderItem.order.id=:id and"
                + " a.returnedAt is null")
        .setParameter("now", Instant.now())
        .setParameter("id", order.getId())
        .executeUpdate();
    String old = order.getStatus();
    order.setStatus("CANCELLED");
  }
}
