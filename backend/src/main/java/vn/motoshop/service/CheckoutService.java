package vn.motoshop.service;

import java.util.*;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import vn.motoshop.dto.CheckoutForm;
import vn.motoshop.dto.OrderDto;
import vn.motoshop.security.CurrentUser;

@Service
public class CheckoutService {
  private final CartStore carts;
  private final OrderService orders;
  private final CurrentUser current;
  private final TrackingPublisher tracking;

  public CheckoutService(
      CartStore carts, OrderService orders, CurrentUser current, TrackingPublisher tracking) {
    this.carts = carts;
    this.orders = orders;
    this.current = current;
    this.tracking = tracking;
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  public OrderDto place(CheckoutForm request) {
    Optional<OrderDto> existing = orders.existing(request.getRequestId());
    if (existing.isPresent()) return existing.get();
    Long uid = current.id();
    CartStore.Snapshot cart = carts.snapshot(uid);
    tracking.publish(new TrackingPublisher.Event("CHECKOUT_START", uid, null, null));
    OrderDto order;
    try {
      order = orders.place(cart, request);
    } catch (OptimisticLockingFailureException ex) {
      throw vn.motoshop.exception.ApiException.conflict(
          "Sản phẩm vừa được khách khác đặt, vui lòng kiểm tra lại giỏ hàng");
    }
    try {
      carts.removePurchased(cart);
    } catch (RuntimeException ex) {
      org.slf4j.LoggerFactory.getLogger(getClass())
          .warn("Giỏ đơn {} sẽ được outbox xử lý lại", order.id());
    }
    return order;
  }
}
