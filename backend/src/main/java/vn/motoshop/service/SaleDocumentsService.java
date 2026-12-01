package vn.motoshop.service;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.exception.ApiException;
import vn.motoshop.security.CurrentUser;

@org.springframework.stereotype.Service
@org.springframework.transaction.annotation.Transactional(readOnly = true)
public class SaleDocumentsService {
  private final JdbcTemplate db;
  private final CurrentUser current;

  public SaleDocumentsService(JdbcTemplate db, CurrentUser current) {
    this.db = db;
    this.current = current;
  }

  @PreAuthorize("isAuthenticated()")
  public Object document(@PathVariable Long id) {
    List<Map<String, Object>> rows =
        db.queryForList(
            "select"
                + " id,user_id,customer_name,phone,address,status,fulfillment_method,total_amount,shipping_fee,created_at,delivered_at,channel"
                + " from orders where id=?",
            id);
    if (rows.isEmpty()) throw ApiException.notFound();
    boolean admin =
        org.springframework.security.core.context.SecurityContextHolder.getContext()
            .getAuthentication()
            .getAuthorities()
            .stream()
            .anyMatch(
                a -> "ROLE_ADMIN".equals(a.getAuthority()));
    if (!admin
        && !Objects.equals(((Number) rows.getFirst().get("user_id")).longValue(), current.id()))
      throw ApiException.notFound();
    LinkedHashMap<String, Object> result = new LinkedHashMap<String, Object>();
    result.put("order", rows.getFirst());
    result.put(
        "lines",
        db.queryForList(
            "select"
                + " id,product_name_snapshot,variant_name_snapshot,sku_snapshot,color_name,size_snapshot,quantity,unit_price,discount_applied,gift"
                + " from order_item where order_id=? order by id",
            id));
    result.put(
        "cash",
        db.queryForMap(
            "select o.cash_received,o.cash_received_at,u.full_name as received_by from orders o"
                + " left join users u on u.id=o.cash_received_by_id where o.id=?",
            id));
    result.put(
        "refunds",
        db.queryForList(
            "select id,amount,receipt_key,reason,refunded_at from refund where order_id=? and voided=false order by"
                + " id",
            id));
    result.put(
        "vehicles",
        db.queryForList(
            "select u.chassis_number,u.engine_number,i.variant_name_snapshot from vehicle_unit u"
                + " join order_item i on i.id=u.order_item_id where i.order_id=?",
            id));
    result.put("notice", "Chứng từ bán hàng nội bộ; không thay thế hóa đơn điện tử.");
    return result;
  }
}
