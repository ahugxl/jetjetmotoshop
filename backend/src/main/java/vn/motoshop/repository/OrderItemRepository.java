package vn.motoshop.repository;

import vn.motoshop.entity.*;


import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
  List<OrderItem> findByOrder_IdOrderById(Long orderId);

  @Query(
      "select (count(i)>0) from OrderItem i where i.product.id=:product and i.order.user.id=:user"
          + " and i.order.status='DONE'")
  boolean hasCompletedPurchase(@Param("user") Long userId, @Param("product") Long productId);

  @Query(
      "select distinct i.product.id from OrderItem i where i.order.user.id=:user and"
          + " i.product.productType=vn.motoshop.entity.ProductType.MOTORBIKE and"
          + " i.order.status in ('PAID','SHIPPING','DONE')")
  List<Long> purchasedMotorbikes(@Param("user") Long userId);
}
