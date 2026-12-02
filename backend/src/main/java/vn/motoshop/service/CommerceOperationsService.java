package vn.motoshop.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.entity.*;
import vn.motoshop.exception.ApiException;
import vn.motoshop.security.CurrentUser;

@Service
@Transactional
public class CommerceOperationsService {
  private final EntityManager db;
  private final JdbcTemplate jdbc;
  private final CurrentUser current;
  private final StoreBusinessService store;
  private final ObjectMapper json;

  public CommerceOperationsService(
      EntityManager db,
      JdbcTemplate jdbc,
      CurrentUser current,
      StoreBusinessService store,
      @Qualifier("importObjectMapper") ObjectMapper json) {
    this.db = db;
    this.jdbc = jdbc;
    this.current = current;
    this.store = store;
    this.json = json;
  }

  public record Serial(String chassisNumber, String engineNumber) {}

  private <T> T required(Class<T> type, Long id) {
    T value = id == null ? null : db.find(type, id, LockModeType.PESSIMISTIC_WRITE);
    if (value == null) throw ApiException.notFound();
    return value;
  }

  private User actor() {
    return db.getReference(User.class, current.id());
  }

  private String encode(Object o) {
    try {
      return json.writeValueAsString(o);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private void text(String value, int max) {
    if (value == null || value.isBlank() || value.length() > max)
      throw ApiException.conflict("Nội dung bắt buộc, tối đa " + max + " ký tự");
  }

  private void money(BigDecimal value, boolean positive) {
    if (value == null
        || value.scale() > 2
        || value.precision() - value.scale() > 13
        || value.compareTo(BigDecimal.ZERO) < (positive ? 1 : 0))
      throw ApiException.conflict("Số tiền không hợp lệ");
  }

  public record StockReceipt(UUID requestKey, Long variantId, int quantity,
      BigDecimal unitCost, List<Serial> serials, String note) {}

  @PreAuthorize("hasRole('ADMIN')")
  public Long receiveStock(StockReceipt r) {
    if (r.requestKey() == null || r.variantId() == null || r.quantity() < 1 || r.quantity() > 9999)
      throw ApiException.conflict("Thiếu mã yêu cầu, biến thể hoặc số lượng nhập không hợp lệ");
    money(r.unitCost(), false);
    if (r.note() != null && r.note().length() > 1000) throw ApiException.conflict("Ghi chú tối đa 1000 ký tự");
    ProductVariant v = db.find(ProductVariant.class, r.variantId());
    if (v == null) throw ApiException.notFound();
    Product p = required(Product.class, v.getProduct().getId());
    db.refresh(v, LockModeType.PESSIMISTIC_WRITE);
    if (!v.isActive()) throw ApiException.conflict("Biến thể đã ngừng dùng");
    List<CommerceOperationsService.Serial> serials = r.serials() == null ? List.<Serial>of() : r.serials();
    CommerceOperationsService.StockReceipt normalized = new StockReceipt(r.requestKey(), r.variantId(), r.quantity(),
        r.unitCost().stripTrailingZeros(), serials, Objects.toString(r.note(), "").strip());
    String payload = encode(normalized);
    Optional<StockMovement> previous = db.createQuery("select m from StockMovement m where m.receiptKey=:key", StockMovement.class)
        .setParameter("key", r.requestKey()).getResultStream().findFirst();
    if (previous.isPresent()) {
      if (!payload.equals(previous.get().getReceiptPayload())) throw ApiException.conflict("Mã nhập kho đã dùng cho nội dung khác");
      return previous.get().getId();
    }
    if (p.getProductType() == ProductType.MOTORBIKE) {
      if (serials.size() != r.quantity() || serials.size() > 100)
        throw ApiException.conflict("Mỗi xe cần số khung/số máy; tối đa 100 xe mỗi lần nhập");
      HashSet<String> chassis = new HashSet<String>(); HashSet<String> engines = new HashSet<String>();
      for (CommerceOperationsService.Serial serial : serials) {
        if (serial == null) throw ApiException.conflict("Thiếu số khung/số máy");
        text(serial.chassisNumber(), 100); text(serial.engineNumber(), 100);
        if (!chassis.add(serial.chassisNumber().strip()) || !engines.add(serial.engineNumber().strip()))
          throw ApiException.conflict("Trùng số khung hoặc số máy trong lần nhập");
        VehicleUnit unit = new VehicleUnit(); unit.setVariant(v);
        unit.setChassisNumber(serial.chassisNumber().strip()); unit.setEngineNumber(serial.engineNumber().strip());
        unit.setAcquisitionCost(r.unitCost()); db.persist(unit);
      }
    } else if (!serials.isEmpty()) throw ApiException.conflict("Phụ kiện không nhập số khung/số máy");
    int before = v.getStockQuantity();
    java.math.BigDecimal average = v.getAverageCost();
    BigDecimal nextAverage = null;
    if (before == 0 || average != null)
      nextAverage = ((before == 0 ? BigDecimal.ZERO : average.multiply(BigDecimal.valueOf(before)))
          .add(r.unitCost().multiply(BigDecimal.valueOf(r.quantity()))))
          .divide(BigDecimal.valueOf((long) before + r.quantity()), 2, RoundingMode.HALF_UP);
    v.setStockQuantity(Math.addExact(before, r.quantity()));
    p.setStockQuantity(Math.addExact(p.getStockQuantity(), r.quantity()));
    v.setAverageCost(nextAverage);
    StockMovement movement = store.movement(p, v, r.quantity(), "STOCK_RECEIPT", null);
    movement.setReceiptKey(r.requestKey()); movement.setReceiptPayload(payload); movement.setUnitCost(r.unitCost());
    db.flush();
    return movement.getId();
  }

  @PreAuthorize("hasRole('ADMIN')")
  public void openingCost(Long variantId, BigDecimal cost, String reason) {
    money(cost, false);
    text(reason, 1000);
    ProductVariant v = required(ProductVariant.class, variantId);
    v.setAverageCost(cost);
  }

  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public Map<String, Object> profit(Instant from, Instant to) {
    SalesDashboardService.validate(from, to);
    Map<String,Object> totals =
        jdbc.queryForMap(
            """
with returned as (
 select r.order_item_id,sum(r.quantity) as quantity,
 sum(case when r.restocked then r.quantity else 0 end) as gift_recovered,
 sum(case when r.restocked then r.quantity else (
   select count(distinct rv.vehicle_unit_id) from return_vehicle_unit rv
   join vehicle_unit vu on vu.id=rv.vehicle_unit_id
   where rv.return_request_id=r.id and vu.recovered_at>=r.resolved_at) end) as recovered
 from return_request r where r.status='REFUNDED' group by r.order_item_id
), lines as (
 select i.*,greatest(0,i.quantity-coalesce(r.quantity,0)) as net_qty,
 greatest(0,i.quantity-case when i.gift then coalesce(g.gift_recovered,0)*i.quantity/nullif(parent.quantity,0) else coalesce(r.recovered,0) end) as cost_qty
 from order_item i join orders o on o.id=i.order_id
 left join returned r on r.order_item_id=i.id
 left join order_item parent on parent.id=i.gift_source_id
 left join returned g on g.order_item_id=parent.id
 where o.status='DONE' and o.delivered_at>=? and o.delivered_at<?
)
select coalesce(sum(unit_price*net_qty),0) as net_sales,
 coalesce(sum(unit_cost_snapshot*cost_qty),0) as known_cost,
 count(*)filter(where unit_cost_snapshot is null and cost_qty>0) as unknown_cost_lines from lines
""",
            java.sql.Timestamp.from(from),
            java.sql.Timestamp.from(to));
    LinkedHashMap<String,Object> result = new LinkedHashMap<String, Object>(totals);
    boolean complete = ((Number) totals.get("unknown_cost_lines")).longValue() == 0;
    result.put("complete", complete);
    result.put("profit", complete
        ? ((BigDecimal) totals.get("net_sales")).subtract((BigDecimal) totals.get("known_cost"))
        : null);
    return result;
  }

  private static final Map<String, String> TABLES =
      Map.ofEntries(
          Map.entry("quotes", "admin_quote"));

  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public List<Map<String, Object>> list(String resource, int page) {
    String table = TABLES.get(resource);
    if (table == null) throw ApiException.notFound();
    if (page < 0 || page > 100000) throw new IllegalArgumentException("Trang không hợp lệ");
    if ("quotes".equals(resource))
      return jdbc.queryForList("select q.*,u.full_name as customer_name,u.phone,p.name as product_name,v.name as variant_name,v.sku,case when q.status='OFFERED' and q.expires_at<=CURRENT_TIMESTAMP then 'EXPIRED' else q.status end as display_status from admin_quote q join users u on u.id=q.customer_id join product_variant v on v.id=q.variant_id join product p on p.id=v.product_id order by q.id desc limit 50 offset ?", page * 50);
    String fields = "*";
    return jdbc.queryForList(
        "select " + fields + " from " + table + " order by id desc limit 50 offset ?", page * 50);
  }

  @PreAuthorize("isAuthenticated()")
  @Transactional(readOnly = true)
  public List<Map<String, Object>> mine(String resource) {
    if (!"quotes".equals(resource)) throw ApiException.notFound();
    return jdbc.queryForList("select * from admin_quote where customer_id=? order by id desc limit 100", current.id());
  }

  @PreAuthorize("hasRole('ADMIN')")
  @Transactional(readOnly = true)
  public Map<String, Object> choices() {
    return Map.of(
        "deliveredVehicles",
            jdbc.queryForList(
                "select v.id,v.chassis_number,p.name,o.customer_name from vehicle_unit v join"
                    + " order_item i on i.id=v.order_item_id join orders o on o.id=i.order_id join"
                    + " product p on p.id=i.product_id where v.status='DELIVERED' order by v.id"),
        "variants",
            jdbc.queryForList(
                "select v.id,v.product_id,p.name as"
                    + " product_name,v.name,v.color_name,v.size,v.price,v.stock_quantity,p.product_type,v.average_cost"
                    + " from product_variant v join product p on p.id=v.product_id where"
                    + " v.active=true and p.status='ACTIVE' order by p.name,v.name"),
        "customers",
            jdbc.queryForList(
                "select id,full_name,phone from users where role='ROLE_CUSTOMER' and enabled=true"
                    + " order by full_name"),
        "products", jdbc.queryForList("select id,name,sku from product where status='ACTIVE' order by name"),
        "vehicles",
            jdbc.queryForList(
                "select id,variant_id,chassis_number,engine_number,status from vehicle_unit where"
                    + " status='AVAILABLE' order by id"));
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  @Transactional(readOnly = true)
  public List<Map<String, Object>> vehicles() {
    return jdbc.queryForList(
        "select v.id,v.chassis_number,v.engine_number,p.name from vehicle_unit v join order_item i"
            + " on i.id=v.order_item_id join orders o on o.id=i.order_id join product p on"
            + " p.id=i.product_id where o.user_id=? and v.status='DELIVERED' order by v.id",
        current.id());
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  @Transactional(readOnly=true)
  public List<Map<String,Object>> customerOrderVehicles(Long orderId) {
    return jdbc.queryForList(
        "select v.id,v.order_item_id,v.chassis_number,v.engine_number from vehicle_unit v "
        + "join order_item i on i.id=v.order_item_id join orders o on o.id=i.order_id "
        + "where o.user_id=? and o.id=? and v.status='DELIVERED' order by v.id",
        current.id(),orderId);
  }

}
