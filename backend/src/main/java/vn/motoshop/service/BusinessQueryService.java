package vn.motoshop.service;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.security.CurrentUser;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class BusinessQueryService {
  private final JdbcTemplate jdbc;
  private final CurrentUser current;
  private final CommerceOperationsService commerce;
  private static final Map<String, String> ADMIN_SQL =
      Map.ofEntries(
          Map.entry(
              "variants",
              "select v.*,p.name as product_name from product_variant v join product p on"
                  + " p.id=v.product_id"),
          Map.entry(
              "vehicles",
              "select u.*,v.sku,v.name as variant_name from vehicle_unit u join product_variant v"
                  + " on v.id=u.variant_id"),
          Map.entry(
              "stock",
              "select m.*,v.sku from stock_movement m left join product_variant v on"
                  + " v.id=m.variant_id"),
          Map.entry("prices", "select h.id,p.name as product_name,v.name as variant_name,v.sku,h.old_price,h.new_price,h.changed_at,u.full_name as changed_by from price_history h join product p on p.id=h.product_id left join product_variant v on v.id=h.variant_id left join users u on u.id=h.changed_by_id"),
          Map.entry(
              "returns",
              "select r.*,i.order_id,i.product_name_snapshot,paid.amount as refund_paid,"
                  + " greatest(coalesce(r.refund_amount,0)-paid.amount,0) as refund_remaining,"
                  + " greatest(least(coalesce(r.refund_amount,0)-paid.amount,o.cash_received-allpaid.amount),0) as refund_payable"
                  + " from return_request r join order_item i on i.id=r.order_item_id join orders o on o.id=i.order_id"
                  + " cross join lateral(select coalesce(sum(f.amount),0) as amount from refund f where f.return_request_id=r.id and f.voided=false) paid"
                  + " cross join lateral(select coalesce(sum(f.amount),0) as amount from refund f where f.order_id=o.id and f.voided=false) allpaid"),
          Map.entry(
              "warranties",
              "select w.*,i.order_id,i.product_name_snapshot from warranty_claim w join order_item"
                  + " i on i.id=w.order_item_id"),
          Map.entry("promotions", "select promo.*,p.name as product_name,concat_ws(' · ',gp.name,g.name) as gift_name from promotion promo join product p on p.id=promo.product_id left join product_variant g on g.id=promo.gift_variant_id left join product gp on gp.id=g.product_id"),
          Map.entry(
              "outbox",
              "select id,type,order_id,attempts,created_at,completed_at from outbox_event"),
          Map.entry("brands", "select * from brand"),
          Map.entry("categories", "select * from category"));

  @PreAuthorize("hasRole('ADMIN')")
  public List<Map<String, Object>> admin(String resource, int page) {
    if (page < 0 || page > 100000) throw new IllegalArgumentException("Trang không hợp lệ");
    String sql = ADMIN_SQL.get(resource);
    if (sql == null) return commerce.list(resource, page);
    return jdbc.queryForList(
        "select * from (" + sql + ") listing order by id desc limit 50 offset ?", page * 50);
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  public List<Map<String, Object>> mine(String resource) {
    String sql;
    switch (resource) {
      case "returns":
        sql =
            "select"
                + " r.id,r.quantity,r.reason,r.status,r.refund_amount,i.order_id,i.product_name_snapshot"
                + " from return_request r join order_item i on i.id=r.order_item_id join orders o"
                + " on o.id=i.order_id where o.user_id=? order by r.id desc limit 100";
        break;
      case "warranties":
        sql =
            "select w.id,w.issue,w.status,w.resolution,i.order_id,i.product_name_snapshot from"
                + " warranty_claim w join order_item i on i.id=w.order_item_id join orders o on"
                + " o.id=i.order_id where o.user_id=? order by w.id desc limit 100";
        break;
      default:
        return commerce.mine(resource);
    }
    return jdbc.queryForList(sql, current.id());
  }
}
