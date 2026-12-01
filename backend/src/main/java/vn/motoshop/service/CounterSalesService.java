package vn.motoshop.service;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.document.Cart;
import vn.motoshop.dto.*;
import vn.motoshop.entity.*;
import vn.motoshop.exception.ApiException;

@Service
@Transactional
@PreAuthorize("hasRole('ADMIN')")
public class CounterSalesService {
  private final EntityManager db;
  private final OrderService orders;
  private final StoreBusinessService store;
  private final PasswordEncoder passwords;

  public CounterSalesService(
      EntityManager db,
      OrderService orders,
      StoreBusinessService store,
      PasswordEncoder passwords) {
    this.db = db;
    this.orders = orders;
    this.store = store;
    this.passwords = passwords;
  }

  public record Line(Long productId, Long variantId, int quantity, List<Long> vehicleIds) {}

  public record Sale(
      UUID requestId,
      Long customerId,
      String customerName,
      String phone,
      List<Line> items,
      BigDecimal cashReceived,
      String note) {}

  public OrderDto sell(Sale r) {
    if (r.requestId() == null
        || r.items() == null
        || r.items().isEmpty()
        || r.items().size() > 100
        || r.customerName() == null
        || r.customerName().isBlank()
        || r.phone() == null
        || !r.phone().matches("[+0-9 .()-]{8,20}"))
      throw ApiException.conflict("Thông tin bán tại quầy chưa đủ");
    if (r.cashReceived() != null
        && (r.cashReceived().signum() < 0
            || r.cashReceived().scale() > 2
            || r.cashReceived().precision() - r.cashReceived().scale() > 13))
      throw ApiException.conflict("Số tiền nhận không hợp lệ");
    User customer;
    if (r.customerId() != null) {
      customer = db.find(User.class, r.customerId(), LockModeType.PESSIMISTIC_WRITE);
      if (customer == null || !"ROLE_CUSTOMER".equals(customer.getRole()) || !customer.isEnabled())
        throw ApiException.conflict("Tài khoản khách không hợp lệ");
    } else {
      db.createNativeQuery("select pg_advisory_xact_lock(4865219)").getSingleResult();
      List<User> existing =
          db.createQuery("select u from User u where u.username='__walk_in__'", User.class)
              .getResultList();
      if (existing.isEmpty()) {
        customer = new User();
        customer.setUsername("__walk_in__");
        customer.setFullName("Khách mua tại quầy");
        customer.setRole("ROLE_CUSTOMER");
        customer.setEnabled(false);
        customer.setPasswordHash(passwords.encode(UUID.randomUUID().toString()));
        customer.setCreatedAt(Instant.now());
        db.persist(customer);
        db.flush();
      } else customer = existing.getFirst();
    }
    List<Order> repeated =
        db.createQuery("select o from Order o where o.user=:u and o.checkoutKey=:key", Order.class)
            .setParameter("u", customer)
            .setParameter("key", r.requestId())
            .getResultList();
    if (!repeated.isEmpty()) return orders.admin(repeated.getFirst().getId());
    if (r.items().stream().map(l -> l.productId() + ":" + l.variantId()).distinct().count()
        != r.items().size())
      throw ApiException.conflict("Gộp số lượng cùng phiên bản vào một dòng");
    for (CounterSalesService.Line l : r.items())
      if (l.quantity() < 1 || l.quantity() > 99)
        throw ApiException.conflict("Số lượng phải từ 1–99");
    CartStore.Snapshot snapshot =
        new CartStore.Snapshot(
            customer.getId(),
            null,
            r.items().stream()
                .map(l -> new Cart.Line(l.productId(), null, l.quantity(), l.variantId()))
                .toList());
    vn.motoshop.dto.CheckoutForm request =
        new CheckoutForm(
            r.requestId(),
            OrderType.RETAIL,
            "CASH",
            r.customerName(),
            r.phone(),
            "Mua trực tiếp tại cửa hàng",
            r.note(),
            null,
            "PICKUP",
            Instant.now().plusSeconds(60));
    vn.motoshop.dto.OrderDto order = orders.placeCounter(customer.getId(), snapshot, request);
    orders.transition(order.id(), OrderStatus.CONFIRMED);
    List<OrderItem> lines =
        db.createQuery(
                "select i from OrderItem i where i.order.id=:id order by i.id", OrderItem.class)
            .setParameter("id", order.id())
            .getResultList();
    for (OrderItem item : lines)
      if (item.getProduct().getProductType() == ProductType.MOTORBIKE) {
        CounterSalesService.Line input =
            r.items().stream()
                .filter(l -> Objects.equals(l.variantId(), item.getVariant().getId()))
                .findFirst()
                .orElseThrow();
        if (input.vehicleIds() == null
            || new HashSet<>(input.vehicleIds()).size() != item.getQuantity())
          throw ApiException.conflict("Chọn đủ xe theo số khung tại quầy");
        for (Long id : input.vehicleIds()) store.assignVehicle(id, item.getId());
      }
    if (r.cashReceived() != null && r.cashReceived().signum() > 0)
      store.confirmCash(order.id(), r.cashReceived(), BigDecimal.ZERO);
    orders.transition(order.id(), OrderStatus.READY_FOR_PICKUP);
    return orders.admin(order.id());
  }
}
