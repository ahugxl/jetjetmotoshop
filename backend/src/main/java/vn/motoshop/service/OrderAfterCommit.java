package vn.motoshop.service;

import org.slf4j.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.*;
import vn.motoshop.document.Cart;

@Component
public class OrderAfterCommit {
  private static final Logger log = LoggerFactory.getLogger(OrderAfterCommit.class);
  private final CartStore carts;
  private final TrackingPublisher tracking;

  public OrderAfterCommit(CartStore carts, TrackingPublisher tracking) {
    this.carts = carts;
    this.tracking = tracking;
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void placed(OrderPlacedEvent event) {
    try {
      if (!carts.removePurchased(event.cart()))
        log.warn("Đơn {} đã tạo; giỏ đã thay đổi nên giữ lại", event.orderId());
    } catch (RuntimeException ex) {
      log.warn(
          "Đơn {} đã tạo; không dọn được giỏ: {}", event.orderId(), ex.getClass().getSimpleName());
    }
    try {
      for (Cart.Line line : event.cart().items())
        tracking.publish(
            new TrackingPublisher.Event(
                "PURCHASE", event.cart().userId(), line.productId(), line.quantity()));
    } catch (RuntimeException ex) {
      log.warn("Không phát được tracking đơn {}", event.orderId());
    }
  }
}
