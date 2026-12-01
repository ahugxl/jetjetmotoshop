package vn.motoshop.service;

import java.util.*;

import jakarta.persistence.*;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.entity.*;

@Service
public class ReservationExpiryService {
  private final EntityManager db;
  private final StoreBusinessService store;

  public ReservationExpiryService(
      EntityManager db, StoreBusinessService store) {
    this.db = db;
    this.store = store;
  }

  @Scheduled(fixedDelayString = "${app.orders.expiry-poll-ms:60000}")
  @Transactional
  public void expire() {
    List rows =
        db.createNativeQuery(
                "select * from orders where status='NEW' and reserved_until<=now() and cash_received=0 order by id"
                    + " limit 25 for update skip locked",
                Order.class)
            .getResultList();
    for (Object value : rows) {
      Order o = (Order) value;
      List<OrderItem> items =
          db.createQuery(
                  "select i from OrderItem i where i.order=:o order by i.product.id,i.id",
                  OrderItem.class)
              .setParameter("o", o)
              .getResultList();
      for (OrderItem item : items) store.restoreLine(item, item.getQuantity(), "RESERVATION_EXPIRED");
      db.createQuery(
              "update VehicleUnit u set u.orderItem=null,u.status='AVAILABLE'where"
                  + " u.orderItem.order=:o")
          .setParameter("o", o)
          .executeUpdate();
      db.createQuery(
              "update VehicleAssignment a set a.cancelledAt=:now where a.orderItem.order=:o and"
                  + " a.returnedAt is null and a.cancelledAt is null")
          .setParameter("now", Instant.now())
          .setParameter("o", o)
          .executeUpdate();
      o.setStatus("CANCELLED");

    }
  }
}
