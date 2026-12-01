package vn.motoshop.repository;

import vn.motoshop.entity.*;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long> {
  Page<Order> findByUser_Id(Long userId, Pageable pageable);

  Optional<Order> findByIdAndUser_Id(Long id, Long userId);

  Optional<Order> findByUser_IdAndCheckoutKey(Long userId, UUID key);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select o from Order o where o.id=:id")
  Optional<Order> lockById(@Param("id") Long id);
  interface StatusCount {
    String getStatus();
    long getCount();
  }

  @Query("select o.status as status,count(o) as count from Order o group by o.status")
  List<StatusCount> countsByStatus();
}
