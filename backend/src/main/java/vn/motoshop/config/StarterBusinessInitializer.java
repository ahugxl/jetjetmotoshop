package vn.motoshop.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.motoshop.document.Cart;
import vn.motoshop.dto.*;
import vn.motoshop.entity.*;
import vn.motoshop.repository.UserRepository;
import vn.motoshop.security.ShopPrincipal;
import vn.motoshop.service.*;

/** Shared starter enrichment. Costs below are illustrative opening costs, not supplier invoices. */
@Component
public class StarterBusinessInitializer {
  @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager db;
  private final JdbcTemplate sql;
  private final ObjectMapper json;
  private final UserRepository users;
  private final StoreBusinessService store;
  private final OrderService orders;
  private final LifecycleService lifecycle;
  private final QuoteRequestService requests;
  private final CommerceOperationsService commerce;

  public StarterBusinessInitializer(
      JdbcTemplate sql,
      @Qualifier("importObjectMapper") ObjectMapper json,
      UserRepository users,
      StoreBusinessService store,
      OrderService orders,
      LifecycleService lifecycle,
      QuoteRequestService requests,
      CommerceOperationsService commerce) {
    this.sql = sql;
    this.json = json;
    this.users = users;
    this.store = store;
    this.orders = orders;
    this.lifecycle = lifecycle;
    this.requests = requests;
    this.commerce = commerce;
  }

  private void authenticate(User user) {
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    ShopPrincipal principal = new ShopPrincipal(user);
    context.setAuthentication(
        new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    SecurityContextHolder.setContext(context);
  }

  @Transactional
  public void initialize(Path catalog) throws Exception {
    sql.queryForObject("select pg_advisory_xact_lock(83749210)", Object.class);
    if (sql.queryForObject(
            "select count(*) from starter_business_state where id='starter-business-v1'",
            Integer.class)
        > 0) return;
    User admin = users.findByUsernameIgnoreCase("admin").orElseThrow();
    User buyer = users.findByUsernameIgnoreCase("customer").orElseThrow();
    SecurityContext previous = SecurityContextHolder.getContext();
    try {
      authenticate(admin);
      JsonNode products = json.readTree(catalog.toFile());
      Set<UUID> seededPurchases = new HashSet<>();
      for (JsonNode product : products) {
        for (JsonNode review : product.path("purchasedReviews"))
          seededPurchases.add(
              UUID.nameUUIDFromBytes(
                  ("starter-purchased-reviews-v1:" + review.path("purchaseKey").asText())
                      .getBytes(StandardCharsets.UTF_8)));
        for (JsonNode variant : product.path("variants")) {
          BigDecimal price = variant.path("price").decimalValue();
          // Shared opening assumptions only for this catalog. Never overwrite an entered cost.
          BigDecimal cost =
              price.signum() > 0
                  ? price
                      .multiply(
                          new BigDecimal(
                              "MOTORBIKE".equals(product.path("productType").asText())
                                  ? "0.88"
                                  : "0.65"))
                      .setScale(0, RoundingMode.HALF_UP)
                  : new BigDecimal("15000000");
          List<Long> ids =
              sql.queryForList(
                  "select v.id from product_variant v join product p on p.id=v.product_id where"
                      + " p.sku=? and v.sku=?",
                  Long.class,
                  product.path("sku").asText(),
                  variant.path("sku").asText());
          if (ids.isEmpty()) continue;
          Long id = ids.getFirst();
          sql.update(
              "update product_variant set average_cost=? where id=? and average_cost is null",
              cost,
              id);
          sql.update(
              "update vehicle_unit set acquisition_cost=? where variant_id=? and acquisition_cost"
                  + " is null",
              cost,
              id);
        }
      }
      // Repair cost snapshots on known starter purchases only; real customer orders stay immutable.
      for (UUID checkoutKey : seededPurchases)
        sql.update(
            "update order_item i set unit_cost_snapshot=v.average_cost from product_variant"
                + " v,orders o where i.variant_id=v.id and i.order_id=o.id and o.checkout_key=? and"
                + " o.user_id=? and i.unit_cost_snapshot is null",
            checkoutKey,
            buyer.getId());
      Long accessory =
          sql.queryForObject(
              "select v.id from product_variant v join product p on p.id=v.product_id where"
                  + " p.product_type='ACCESSORY' and p.status='ACTIVE' and v.active and v.price>0"
                  + " and v.stock_quantity>=3 order by v.id limit 1",
              Long.class);
      Long bike =
          sql.queryForObject(
              "select v.id from product_variant v join product p on p.id=v.product_id where"
                  + " p.product_type='MOTORBIKE' and p.status='ACTIVE' and v.active and v.price>0"
                  + " and v.warranty_months>0 and v.stock_quantity>=2 and exists(select 1 from"
                  + " vehicle_unit u where u.variant_id=v.id and u.status='AVAILABLE') order by"
                  + " v.id limit 1",
              Long.class);
      OrderDto returned = purchase(buyer, accessory, "starter-business-return-v1");
      OrderDto warranty = purchase(buyer, bike, "starter-business-warranty-v1");
      db.flush();
      authenticate(buyer);
      if (store.addresses().isEmpty())
        store.address(
            null, buyer.getFullName(), "0900000000", "12 Đường số 5, TP. Hồ Chí Minh", true);
      store.requestReturn(
          returned.items().getFirst().id(),
          1,
          "Sản phẩm không vừa kích cỡ, còn nguyên phụ kiện và bao bì",
          List.of());
      Long unitId =
          sql.queryForObject(
              "select id from vehicle_unit where order_item_id=? limit 1",
              Long.class,
              warranty.items().getFirst().id());
      Long warrantyId =
          store.warranty(
              warranty.items().getFirst().id(),
              unitId,
              "Đèn báo tín hiệu hoạt động không ổn định, đề nghị kiểm tra theo bảo hành");
      authenticate(admin);
      lifecycle.warrantyTransition(
          warrantyId, "RECEIVED", "Đã tiếp nhận xe và kiểm tra điều kiện bảo hành");
      db.flush();
      lifecycle.warrantyTransition(
          warrantyId, "IN_REPAIR", "Đang kiểm tra giắc điện và cụm đèn tín hiệu");
      List<Long> promotionProducts =
          sql.queryForList(
              "select id from (select p.id,p.product_type,row_number() over(partition by"
                  + " p.product_type order by p.id desc) as position from product p where"
                  + " p.status='ACTIVE' and p.price>0 and exists(select 1 from product_variant v"
                  + " where v.product_id=p.id and v.active and v.stock_quantity>0)) chosen where"
                  + " position<=5 order by product_type,id",
              Long.class);
      String[] names = {
        "Ưu đãi đồng hành",
        "Tiết kiệm khi sắm phụ kiện",
        "Quà tặng hành trình",
        "Ưu đãi phụ kiện thiết yếu",
        "Giảm giá chăm sóc xe",
        "Tặng phụ kiện đi đường",
        "Ưu đãi khách hàng",
        "Trang bị hành trình mới",
        "Quà tặng cùng xe",
        "Ưu đãi mua sắm"
      };
      for (int index = 0; index < promotionProducts.size(); index++) {
        String type = index % 3 == 2 ? "GIFT" : (index % 3 == 0 ? "PERCENTAGE" : "FIXED_AMOUNT");
        boolean motorcycle =
            "MOTORBIKE"
                .equals(
                    sql.queryForObject(
                        "select product_type from product where id=?",
                        String.class,
                        promotionProducts.get(index)));
        BigDecimal discount =
            "PERCENTAGE".equals(type)
                ? BigDecimal.valueOf(5 + index)
                : ("GIFT".equals(type)
                    ? BigDecimal.ZERO
                    : new BigDecimal(motorcycle ? "500000" : "25000"));
        store.promotion(
            null,
            promotionProducts.get(index),
            names[index],
            type,
            discount,
            Instant.now().minus(Duration.ofDays(1)),
            Instant.now().plus(Duration.ofDays(365)),
            "GIFT".equals(type) ? accessory : null,
            1,
            true);
      }
      List<Long> contact =
          sql.queryForList(
              "select v.id from product_variant v join product p on p.id=v.product_id where"
                  + " p.status='ACTIVE' and p.product_type='MOTORBIKE' and v.active and v.price=0"
                  + " order by v.id limit 2",
              Long.class);
      for (int index = 0; index < contact.size(); index++) {
        authenticate(buyer);
        QuoteRequestForm form = new QuoteRequestForm();
        form.setVariantId(contact.get(index));
        form.setMessage("Tôi muốn được tư vấn giá bán và thời gian nhận xe tại cửa hàng.");
        requests.request(form);
        if (index == 0) {
          authenticate(admin);
          if (sql.queryForObject(
                  "select stock_quantity from product_variant where id=?",
                  Integer.class,
                  contact.get(index))
              == 0) {
            commerce.receiveStock(
                new CommerceOperationsService.StockReceipt(
                    UUID.nameUUIDFromBytes(
                        "starter-quote-vehicle-v1".getBytes(StandardCharsets.UTF_8)),
                    contact.get(index),
                    1,
                    new BigDecimal("220000000"),
                    List.of(
                        new CommerceOperationsService.Serial(
                            "JETQUOTEFRAME001", "JETQUOTEENGINE001")),
                    "Nhập xe cho nghiệp vụ báo giá trong bộ dữ liệu khởi tạo"));
          }
          Long requestId =
              sql.queryForObject(
                  "select id from quote_request where customer_id=? and variant_id=? and"
                      + " status='REQUESTED'",
                  Long.class,
                  buyer.getId(),
                  contact.get(index));
          requests.respond(
              requestId,
              new NegotiatedQuoteService.Offer(
                  null,
                  null,
                  1,
                  new BigDecimal("250000000"),
                  Instant.now().plus(Duration.ofDays(7)),
                  "Giá theo phiên bản đã chọn. Thanh toán tiền mặt và kiểm tra xe tại cửa hàng."));
        }
      }
      sql.update("insert into starter_business_state(id) values('starter-business-v1')");
    } finally {
      SecurityContextHolder.setContext(previous);
    }
  }

  private OrderDto purchase(User buyer, Long variantId, String key) {
    Long productId =
        sql.queryForObject(
            "select product_id from product_variant where id=?", Long.class, variantId);
    CheckoutForm form =
        new CheckoutForm(
            UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)),
            OrderType.RETAIL,
            "CASH",
            buyer.getFullName(),
            "0900000000",
            "Nhận tại cửa hàng",
            "Đơn khởi tạo nghiệp vụ dùng chung");
    form.setFulfillmentMethod("PICKUP");
    form.setPickupAt(Instant.now().plusSeconds(3600));
    OrderDto order =
        orders.placeCounter(
            buyer.getId(),
            new CartStore.Snapshot(
                buyer.getId(), null, List.of(new Cart.Line(productId, null, 1, variantId))),
            form);
    for (OrderDto.Item item : order.items())
      if (item.productType() == ProductType.MOTORBIKE) {
        Long unitId =
            sql.queryForObject(
                "select id from vehicle_unit where variant_id=? and status='AVAILABLE' order by id"
                    + " limit 1",
                Long.class,
                item.variantId());
        store.assignOrderVehicle(order.id(), item.id(), unitId);
      }
    orders.transition(order.id(), OrderStatus.CONFIRMED);
    orders.transition(order.id(), OrderStatus.READY_FOR_PICKUP);
    store.confirmCash(order.id(), order.totalAmount(), store.adminOrderCash(order.id()));
    OrderDto completed = orders.transition(order.id(), OrderStatus.DONE);
    db.flush();
    return completed;
  }
}
