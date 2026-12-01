package vn.motoshop.service;

import vn.motoshop.entity.*;

import java.util.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.*;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.document.Cart;

@Component
@org.springframework.scheduling.annotation.EnableScheduling
public class OutboxWorker {
  private final EntityManager db;
  private final CartStore carts;
  private final ObjectMapper mapper;
  private final TrackingService tracking;
  private final ProductIndexer indexer;

  @org.springframework.beans.factory.annotation.Value("${app.orders.outbox-max-attempts:8}")
  private int maxAttempts;

  public OutboxWorker(
      EntityManager db,
      CartStore carts,
      @Qualifier("importObjectMapper") ObjectMapper mapper,
      TrackingService tracking,
      ProductIndexer indexer) {
    this.db = db;
    this.carts = carts;
    this.mapper = mapper;
    this.tracking = tracking;
    this.indexer = indexer;
  }

  @Scheduled(fixedDelayString = "${app.orders.outbox-delay:5000}")
  @Transactional
  public void process() {
    List events =
        db.createNativeQuery(
                """
                select * from outbox_event where completed_at is null and status in ('PENDING','RETRY') and next_attempt_at<=CURRENT_TIMESTAMP order by id
                limit 20 for update skip locked
                """,
                OutboxEvent.class)
            .getResultList();
    for (Object value : events) {
      OutboxEvent event = (OutboxEvent) value;
      if ("PRODUCT_CHANGED".equals(event.getType()) && indexer.isStarterLoading()) continue;
      try {
        if (!Set.of(
                "ORDER_PLACED", "ORDER_COMPLETED", "CASH_COLLECTED", "PRODUCT_CHANGED")
            .contains(event.getType()))
          throw new IllegalArgumentException("Unknown outbox event type");
        if ("PRODUCT_CHANGED".equals(event.getType()))
          indexer.index(Long.valueOf(event.getPayload()));
        if ("ORDER_PLACED".equals(event.getType())) {
          CartStore.Snapshot cart = mapper.readValue(event.getPayload(), CartStore.Snapshot.class);
          carts.removePurchased(cart);
          int index = 0;
          for (Cart.Line line : cart.items()) {
            tracking.recordServer(
                new TrackingPublisher.Event(
                    "ORDER_PLACED",
                    cart.userId(),
                    line.productId(),
                    line.quantity(),
                    line.colorCode()),
                "outbox:" + event.getId() + ":" + index++);
          }
        }
        if ("ORDER_COMPLETED".equals(event.getType())) {
          Order order = db.find(Order.class, event.getOrderId());
          List<OrderItem> lines =
              db.createQuery(
                      "select i from OrderItem i where i.order=:o and i.gift=false",
                      OrderItem.class)
                  .setParameter("o", order)
                  .getResultList();
          for (OrderItem line : lines)
            tracking.recordServer(
                new TrackingPublisher.Event(
                    "PURCHASE",
                    order.getUser().getId(),
                    line.getProduct().getId(),
                    line.getQuantity(),
                    line.getColorCode()),
                "purchase:" + line.getId());
        }
        if ("CASH_COLLECTED".equals(event.getType())) {
          Order order = db.find(Order.class, event.getOrderId());
          tracking.recordServer(
              new TrackingPublisher.Event("CASH_COLLECTED", order.getUser().getId(), null, null),
              "cash:" + event.getId());
        }
        event.setCompletedAt(Instant.now());
        event.setStatus("DONE");
        event.setLastError(null);
      } catch (Exception ex) {
        event.setAttempts(event.getAttempts() + 1);
        event.setLastError(ex.getClass().getSimpleName());
        event.setStatus(event.getAttempts() >= maxAttempts ? "DEAD" : "RETRY");
        long delay = Math.min(3600L, 5L * (1L << Math.min(event.getAttempts() - 1, 10)));
        event.setNextAttemptAt(Instant.now().plusSeconds(delay));
        org.slf4j.LoggerFactory.getLogger(getClass())
            .warn("Outbox {} chưa hoàn tất: {}", event.getId(), ex.getClass().getSimpleName());
      }
    }
  }
}
