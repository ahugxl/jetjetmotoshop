package vn.motoshop.sales;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.*;
import vn.motoshop.dto.*;
import vn.motoshop.entity.*;
import vn.motoshop.repository.UserRepository;
import vn.motoshop.security.ShopPrincipal;
import vn.motoshop.service.*;

@SpringBootTest(
    properties = {
      "spring.jpa.hibernate.ddl-auto=validate",
      "spring.ai.model.chat=none",
      "spring.ai.model.embedding=none",
      "spring.ai.model.embedding.text=none",
      "app.vector.enabled=false",
      "app.security.seed-demo-users=false",
      "app.tracking.scheduling-enabled=false",
      "app.orders.outbox-delay=3600000",
      "app.security.jwt-secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
    })
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
@ActiveProfiles("dev")
@vn.motoshop.config.CloudDatabaseTest
@org.springframework.test.annotation.DirtiesContext
class StoreBusinessIntegrationTest {
  @Autowired BusinessQueryService businessQueries;
  @Autowired QuoteRequestService quoteRequests;
  @Autowired NegotiatedQuoteService negotiatedQuotes;
  @Autowired InventoryPageService inventory;
  @Autowired PromotionDisplayService promotionDisplay;
  @DynamicPropertySource
  static void database(DynamicPropertyRegistry registry) {
    vn.motoshop.config.ExternalTestDatabases.configure(
        registry, StoreBusinessIntegrationTest.class);
  }

  @Autowired JdbcTemplate jdbc;
  @Autowired org.springframework.test.web.servlet.MockMvc web;

  @Autowired UserRepository users;

  @Autowired StoreBusinessService store;

  @Autowired CartService carts;

  @Autowired CartStore cartStore;

  @Autowired CheckoutService checkout;

  @Autowired OrderService orders;

  @Autowired OutboxWorker outbox;

  @Autowired LifecycleService lifecycle;

  @Autowired ChatOrderService chatOrders;

  @Autowired AccountSecurityService accountSecurity;

  @Autowired org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

  @Autowired vn.motoshop.security.JwtService jwt;

  @Autowired vn.motoshop.api.LifecycleController lifecycleApi;

  @Autowired vn.motoshop.service.ProductFacade catalog;

  @Autowired SalesDashboardService dashboard;

  @Autowired MongoTemplate mongo;

  @Autowired vn.motoshop.api.WishlistController wishlist;

  @Autowired vn.motoshop.api.StoreController api;

  Long customer, seller, product;

  Long variant;

  @BeforeEach
  void fixture() {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    customer = user("c" + suffix, "ROLE_CUSTOMER");
    seller = user("s" + suffix, "ROLE_ADMIN");
    Long brand =
        jdbc.queryForObject(
            "insert into brand(name,slug) values (?,?) returning id",
            Long.class,
            "Brand" + suffix,
            "b" + suffix);
    Long category =
        jdbc.queryForObject(
            "insert into category(name,slug) values (?,?) returning id",
            Long.class,
            "Category" + suffix,
            "c" + suffix);
    product =
        jdbc.queryForObject(
            "insert into"
                + " product(sku,name,slug,product_type,brand_id,category_id,price,stock_quantity,status)"
                + " values (?,?,?,'ACCESSORY',?,?,100,5,'ACTIVE') returning id",
            Long.class,
            "SKU" + suffix,
            "Helmet" + suffix,
            "p" + suffix,
            brand,
            category);
    login(seller);
    variant =
        store
            .saveVariant(
                product,
                null,
                "V" + suffix,
                "Black L",
                "black",
                "Black",
                "L",
                new BigDecimal("120"),
                5,
                12,
                true)
            .id();
  }

  Long user(String name, String role) {
    return jdbc.queryForObject(
        "insert into users(username,email,password_hash,full_name,role,enabled) values"
            + " (?,?,?,'Test',?,true) returning id",
        Long.class,
        name,
        name + "@example.test",
        "test",
        role);
  }

  void login(Long id) {
    vn.motoshop.security.ShopPrincipal principal = new ShopPrincipal(users.findById(id).orElseThrow());
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
  }

  CheckoutForm request(UUID key) {
    return new CheckoutForm(
        key, OrderType.RETAIL, "CASH", "Customer", "0900000000", "Address", null);
  }

  OrderDto order(int quantity) {
    login(customer);
    carts.add(new CartRequests.Item(product, quantity, "black", variant));
    boolean bike =
        "MOTORBIKE"
            .equals(
                jdbc.queryForObject(
                    "select product_type from product where id=?", String.class, product));
    java.util.UUID key = UUID.randomUUID();
    return checkout.place(
        bike
            ? new CheckoutForm(
                key,
                OrderType.RETAIL,
                "CASH",
                "Customer",
                "0900000000",
                "Store",
                null,
                null,
                "PICKUP",
                Instant.now().plusSeconds(3600))
            : request(key));
  }

  void complete(OrderDto order) {
    login(seller);
    store.confirmCash(order.id(), order.totalAmount(), BigDecimal.ZERO);
    orders.transition(order.id(), OrderStatus.CONFIRMED);
    if ("PICKUP".equals(order.fulfillmentMethod())) {
      orders.transition(order.id(), OrderStatus.READY_FOR_PICKUP);
    } else orders.transition(order.id(), OrderStatus.SHIPPING);
    orders.transition(order.id(), OrderStatus.DONE);
  }

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void catalogUsesVariantPriceAndSqlColorIdentity() {
    login(seller);
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    Long cheap =
        store
            .saveVariant(
                product,
                null,
                "CHEAP" + suffix,
                "Red M",
                "red",
                "Red",
                "M",
                new BigDecimal("80"),
                0,
                6,
                true)
            .id();
    vn.motoshop.document.ProductDetails details = new vn.motoshop.document.ProductDetails();
    details.setId("product-" + product);
    details.setProductId(product);
    details.setColors(
        List.of(
            new ProductColor("Wrong color", "green", "#00ff00", "/green.png", List.of()),
            new ProductColor("Old label", "red", "#ff0000", "/red.png", List.of())));
    mongo.save(details);
    vn.motoshop.dto.ProductDto shown = catalog.get(product.toString(), false);
    assertThat(shown.price()).isEqualByComparingTo("80");
    assertThat(shown.colors())
        .extracting(ProductColor::code)
        .containsExactlyInAnyOrder("black", "red", "green");
    ProductColor unallocatedColor = null;
    for (ProductColor color : shown.colors())
      if (color.code().equals("green")) unallocatedColor = color;
    assertThat(unallocatedColor).isNotNull();
    assertThat(unallocatedColor.stockQuantity()).isZero();
    assertThat(
            shown.colors().stream()
                .filter(c -> c.code().equals("red"))
                .findFirst()
                .orElseThrow()
                .name())
        .isEqualTo("Red");
    assertThat(
            catalog
                .list(null, null, null, null, new BigDecimal("90"), null, 0, 100, "priceAsc", false)
                .content())
        .extracting(ProductDto::id)
        .contains(product);
    store.saveVariant(
        product,
        cheap,
        "CHEAP" + suffix,
        "Red M",
        "red",
        "Red",
        "M",
        new BigDecimal("140"),
        0,
        6,
        true);
    assertThat(catalog.get(product.toString(), false).price()).isEqualByComparingTo("120");
    assertThat(
            catalog
                .list(null, null, null, null, new BigDecimal("90"), null, 0, 100, "priceAsc", false)
                .content())
        .extracting(ProductDto::id)
        .doesNotContain(product);
  }

  @Test
  void addressesHaveOneDefaultAndCheckoutUsesIt() {
    login(customer);
    Long first = store.address(null, "First", "0900000000", "First address", false);
    Long second = store.address(null, "Second", "0900000001", "Second address", true);
    store.address(second, "Second", "0900000001", "Second address", true);
    assertThat(
            store.addresses().stream()
                .filter(StoreBusinessService.AddressView::defaultAddress)
                .toList())
        .hasSize(1);
    assertThatThrownBy(
            () -> jdbc.update("update address set default_address=true where id=?", first))
        .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    store.deleteAddress(second);
    assertThat(store.addresses().getFirst().defaultAddress()).isTrue();
    carts.add(new CartRequests.Item(product, 1, "black", variant));
    vn.motoshop.dto.OrderDto order =
        checkout.place(
            new CheckoutForm(
                UUID.randomUUID(),
                OrderType.RETAIL,
                "CASH",
                "Ignored",
                "0900000000",
                null,
                null));
    assertThat(order.address()).isEqualTo("First address");
    assertThat(order.customerName()).isEqualTo("First");
  }

  private Long registeredBike() {
    jdbc.update("update product set product_type='MOTORBIKE' where id=?", product);
    login(seller);
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    return store.receiveVehicle(variant, "CH" + suffix, "EN" + suffix, false);
  }

  @Test
  void vehicleSelectionFiltersBeforePaginationInLargeInventory() {
    Long oldUnit = registeredBike();
    jdbc.update("update vehicle_unit set status='RETURN_INSPECTION' where id=?", oldUnit);
    String suffix = UUID.randomUUID().toString();
    jdbc.update(
        "insert into vehicle_unit(variant_id,chassis_number,engine_number,status,received_at)"
            + " select ?, ?||n, ?||n, 'AVAILABLE',now() from generate_series(1,105) n",
        variant,
        "CH" + suffix,
        "EN" + suffix);
    assertThat(api.vehicles(0, variant, List.of("AVAILABLE")))
        .hasSize(100)
        .allMatch(u -> u.variantId().equals(variant) && u.status().equals("AVAILABLE"));
    assertThat(api.vehicles(1, variant, List.of("AVAILABLE"))).hasSize(5);
    assertThat(api.vehicles(0, variant, List.of("RETURN_INSPECTION")))
        .extracting(v -> v.id())
        .containsExactly(oldUnit);
  }

  private OrderDto deliveredBike(Long unit) {
    vn.motoshop.dto.OrderDto order = order(1);
    login(seller);
    store.assignVehicle(unit, order.items().getFirst().id());
    complete(order);
    return order;
  }

  @Test
  void returnedVehicleRepairsThenRestocksOnce() {
    Long unit = registeredBike();
    vn.motoshop.dto.OrderDto order = deliveredBike(unit);
    login(customer);
    Long returned =
        store.requestReturn(order.items().getFirst().id(), 1, "Engine fault", List.of(unit));
    login(seller);
    store.resolveReturn(returned, true, false, "return-" + returned, true);
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(4);
    lifecycle.inspectVehicle(unit, "REPAIR", "Need replacement part");
    lifecycle.inspectVehicle(unit, "RESTOCK", "Repaired");
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(5);
    assertThatThrownBy(() -> lifecycle.inspectVehicle(unit, "RESTOCK", "Duplicate"))
        .isInstanceOf(vn.motoshop.exception.ApiException.class);
  }

  @Test
  void scrappedVehicleStaysOutOfStock() {
    Long unit = registeredBike();
    vn.motoshop.dto.OrderDto order = deliveredBike(unit);
    login(customer);
    Long returned = store.requestReturn(order.items().getFirst().id(), 1, "Unsafe", List.of(unit));
    login(seller);
    store.resolveReturn(returned, true, false, "unsafe-" + returned, true);
    lifecycle.inspectVehicle(unit, "SCRAP", "Frame damaged");
    assertThat(
            jdbc.queryForObject("select status from vehicle_unit where id=?", String.class, unit))
        .isEqualTo("SCRAPPED");
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(4);
  }

  @Test
  void deliveryFailureRequiresReceiptAndInspectionBeforeRestock() {
    vn.motoshop.dto.OrderDto order = order(2);
    login(seller);
    orders.transition(order.id(), OrderStatus.CONFIRMED);
    orders.transition(order.id(), OrderStatus.SHIPPING);
    lifecycle.reportFailure(order.id(), "Recipient refused");
    assertThat(orders.admin(order.id()).status()).isEqualTo("DELIVERY_FAILED");
    assertThatThrownBy(() -> lifecycle.inspectFailedOrder(order.id(), List.of()))
        .isInstanceOf(vn.motoshop.exception.ApiException.class);
    lifecycle.receiveFailedOrder(order.id(), "Courier returned parcel");
    lifecycle.inspectFailedOrder(
        order.id(),
        List.of(
            new LifecycleService.LineDecision(
                order.items().getFirst().id(), "RESTOCK", "Undamaged")));
    assertThat(orders.admin(order.id()).status()).isEqualTo("CANCELLED");
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(5);
    assertThatThrownBy(() -> lifecycle.inspectFailedOrder(order.id(), List.of()))
        .isInstanceOf(vn.motoshop.exception.ApiException.class);
  }

  @Test
  void failedDamagedDeliveryDoesNotRestock() {
    vn.motoshop.dto.OrderDto order = order(1);
    login(seller);
    orders.transition(order.id(), OrderStatus.CONFIRMED);
    orders.transition(order.id(), OrderStatus.SHIPPING);
    lifecycle.reportFailure(order.id(), "Parcel damaged");
    lifecycle.receiveFailedOrder(order.id(), "Broken helmet");
    lifecycle.inspectFailedOrder(
        order.id(),
        List.of(
            new LifecycleService.LineDecision(order.items().getFirst().id(), "SCRAP", "Unsafe")));
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(4);
  }

  @Test
  void pickupNoShowRequiresExpiredAppointment() {
    login(customer);
    carts.add(new CartRequests.Item(product, 1, "black", variant));
    vn.motoshop.dto.OrderDto order =
        checkout.place(
            new CheckoutForm(
                UUID.randomUUID(),
                OrderType.RETAIL,
                "CASH",
                "Customer",
                "0900000000",
                null,
                null,
                null,
                "PICKUP",
                Instant.now().plusSeconds(3600)));
    login(seller);
    orders.transition(order.id(), OrderStatus.CONFIRMED);
    orders.transition(order.id(), OrderStatus.READY_FOR_PICKUP);
    assertThatThrownBy(() -> lifecycle.reportFailure(order.id(), "No show"))
        .hasMessageContaining("chưa đến");
    jdbc.update("update orders set pickup_at=now()-interval '1 hour' where id=?", order.id());
    lifecycle.reportFailure(order.id(), "No show");
    lifecycle.receiveFailedOrder(order.id(), "Held goods");
    lifecycle.inspectFailedOrder(
        order.id(),
        List.of(
            new LifecycleService.LineDecision(order.items().getFirst().id(), "RESTOCK", "Unused")));
    assertThat(orders.admin(order.id()).status()).isEqualTo("CANCELLED");
  }

  @Test
  void warrantyMilestonesAreAuthorizedAndCannotBeSkipped() {
    vn.motoshop.dto.OrderDto order = order(1);
    complete(order);
    login(customer);
    Long claim = store.warranty(order.items().getFirst().id(), null, "Broken");
    assertThatThrownBy(() -> lifecycle.warrantyTransition(claim, "RECEIVED", "Unauthorized"))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    login(seller);
    assertThatThrownBy(() -> lifecycle.warrantyTransition(claim, "REPAIRED", "Skip"))
        .hasMessageContaining("không hợp lệ");
    for (String step :
        List.of("RECEIVED", "IN_REPAIR", "WAITING_PARTS", "IN_REPAIR", "REPAIRED", "RETURNED"))
      lifecycle.warrantyTransition(claim, step, "Work " + step);
    assertThat(
            jdbc.queryForObject(
                "select status from warranty_claim where id=?", String.class, claim))
        .isEqualTo("RETURNED");
    assertThat(
            jdbc.queryForObject(
                "select handed_back_at is not null and received_at is not null and repaired_at is"
                    + " not null from warranty_claim where id=?",
                Boolean.class,
                claim))
        .isTrue();
  }

  @Test
  void campaignSnapshotSurvivesLaterEdits() {
    login(seller);
    Long promotion =
        store.promotion(
            null,
            product,
            "Original sale",
            "PERCENTAGE",
            new BigDecimal("10"),
            Instant.now().minusSeconds(5),
            Instant.now().plusSeconds(600),
            null,
            null,
            true);
    vn.motoshop.dto.OrderDto order = order(1);
    login(seller);
    jdbc.update("update promotion set name='Changed',discount_value=50 where id=?", promotion);
    vn.motoshop.api.LifecycleController.PromotionView applied = lifecycleApi.appliedPromotions(order.id()).getFirst();
    assertThat(applied.name()).isEqualTo("Original sale");
    assertThat(applied.discountValue()).isEqualByComparingTo("10");
    assertThat(applied.unitDiscount()).isEqualByComparingTo("12");
  }

  @Test
  void vehicleCountAccountsForUnassignedReservations() {
    registeredBike();
    login(seller);
    assertThat(lifecycle.reconcile(product).variants().getFirst().difference()).isEqualTo(4);
    for (int n = 0; n < 4; n++) {
      String suffix = UUID.randomUUID().toString().substring(0, 8);
      store.receiveVehicle(variant, "CH" + suffix, "EN" + suffix, false);
    }
    assertThat(lifecycle.reconcile(product).variants().getFirst().difference()).isZero();
    order(1);
    login(seller);
    vn.motoshop.service.LifecycleService.VariantBalance held = lifecycle.reconcile(product).variants().getFirst();
    assertThat(held.expectedSellable()).isEqualTo(4);
    assertThat(held.recordedSellable()).isEqualTo(4);
  }

  @Test
  void schemaRejectsInvalidCoreValues() {
    assertThatThrownBy(
            () -> jdbc.update("update product_variant set price=null where id=?", variant))
        .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    assertThatThrownBy(
            () -> jdbc.update("update product_variant set warranty_months=-1 where id=?", variant))
        .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    assertThatThrownBy(
            () ->
                jdbc.update(
                    "insert into"
                        + " promotion(product_id,name,type,discount_value,start_at,end_at,active)"
                        + " values (?,'Bad','PERCENTAGE',101,now(),now()+interval '1 day',true)",
                    product))
        .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
  }

  @Test
  void outboxBackoffDeadStateAndAuditedRetry() {
    login(seller);
    Long id =
        jdbc.queryForObject(
            "insert into outbox_event(type,payload,attempts,created_at,status,next_attempt_at)"
                + " values ('ORDER_PLACED','invalid json',0,now(),'PENDING',now()) returning id",
            Long.class);
    for (int attempt = 1; attempt <= 8; attempt++) {
      for (int spin = 0;
          spin < 20
              && jdbc.queryForObject(
                      "select attempts from outbox_event where id=?", Integer.class, id)
                  < attempt;
          spin++) outbox.process();
      assertThat(
              jdbc.queryForObject(
                  "select attempts from outbox_event where id=?", Integer.class, id))
          .isEqualTo(attempt);
      assertThat(
              jdbc.queryForObject(
                  "select next_attempt_at>now() from outbox_event where id=?", Boolean.class, id))
          .isTrue();
      jdbc.update(
          "update outbox_event set next_attempt_at=now()-interval '1 second' where id=?", id);
    }
    assertThat(jdbc.queryForObject("select status from outbox_event where id=?", String.class, id))
        .isEqualTo("DEAD");
    outbox.process();
    assertThat(
            jdbc.queryForObject("select attempts from outbox_event where id=?", Integer.class, id))
        .isEqualTo(8);
    lifecycle.retryOutbox(id, "Corrected payload");
    jdbc.update(
        "update outbox_event set payload=? where id=?",
        "{\"userId\":" + customer + ",\"revision\":null,\"items\":[]}",
        id);
    for (int spin = 0;
        spin < 20
            && !jdbc.queryForObject(
                "select status='DONE' from outbox_event where id=?", Boolean.class, id);
        spin++) outbox.process();
    assertThat(jdbc.queryForObject("select status from outbox_event where id=?", String.class, id))
        .isEqualTo("DONE");
    assertThat(
            jdbc.queryForObject(
                "select last_retried_by_id from outbox_event where id=?", Long.class, id))
        .isEqualTo(seller);
  }

  @Test
  void wishlistIsUniquePerUserAndCanBeRemoved() {
    login(customer);
    vn.motoshop.service.WishlistService.Input input = new vn.motoshop.service.WishlistService.Input(product, variant);
    vn.motoshop.service.WishlistService.Item saved = wishlist.save(input);
    assertThat(wishlist.save(input).id()).isEqualTo(saved.id());
    assertThat(wishlist.list(0)).hasSize(1);
    wishlist.delete(saved.id());
    assertThat(wishlist.list(0)).isEmpty();
  }

  @Test
  void stockTransferKeepsProductTotalAndTracksBothMovements() {
    login(seller);
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    Long target =
        store
            .saveVariant(
                product,
                null,
                "V2" + suffix,
                "Black M",
                "black",
                "Black",
                "M",
                new BigDecimal("100"),
                0,
                6,
                true)
            .id();
    store.transferStock(variant, target, 2, null);
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product where id=?", Integer.class, product))
        .isEqualTo(5);
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, target))
        .isEqualTo(2);
    store.adjustStock(target, 3, "RECEIVE");
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product where id=?", Integer.class, product))
        .isEqualTo(8);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from stock_movement where product_id=?", Integer.class, product))
        .isEqualTo(3);
  }

  @Test
  void twoCustomersCannotOversellSameVariant() throws Exception {
    Long second = user("second" + UUID.randomUUID().toString().substring(0, 7), "ROLE_CUSTOMER");
    login(customer);
    carts.add(new CartRequests.Item(product, 3, "black", variant));
    vn.motoshop.service.CartStore.Snapshot firstCart = cartStore.snapshot(customer);
    login(second);
    carts.add(new CartRequests.Item(product, 3, "black", variant));
    vn.motoshop.service.CartStore.Snapshot secondCart = cartStore.snapshot(second);
    java.util.concurrent.CyclicBarrier barrier = new java.util.concurrent.CyclicBarrier(2);
    try (java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
      java.util.ArrayList<java.util.concurrent.Future<java.lang.Boolean>> futures = new ArrayList<java.util.concurrent.Future<Boolean>>();
      for (java.util.Map.Entry<java.lang.Long,vn.motoshop.service.CartStore.Snapshot> pair : List.of(Map.entry(customer, firstCart), Map.entry(second, secondCart))) {
        futures.add(
            executor.submit(
                () -> {
                  login(pair.getKey());
                  barrier.await();
                  try {
                    orders.place(pair.getValue(), request(UUID.randomUUID()));
                    return true;
                  } catch (vn.motoshop.exception.ApiException expected) {
                    return false;
                  } finally {
                    SecurityContextHolder.clearContext();
                  }
                }));
      }
      int successful = 0;
      for (java.util.concurrent.Future<java.lang.Boolean> future : futures) if (future.get()) successful++;
      assertThat(successful).isEqualTo(1);
    }
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(2);
  }

  @Test
  void cancelledPaidOrderHasSeparateCashRefund() {
    vn.motoshop.dto.OrderDto o = order(1);
    login(seller);
    store.confirmCash(o.id(), o.totalAmount(), BigDecimal.ZERO);
    orders.transition(o.id(), OrderStatus.CANCELLED);
    Long refund = store.refundCancelled(o.id(), o.totalAmount(), "refund" + o.id());
    assertThat(store.refundCancelled(o.id(), o.totalAmount(), "refund" + o.id())).isEqualTo(refund);
    assertThatThrownBy(() -> store.refundCancelled(o.id(), BigDecimal.ONE, "extra" + o.id()))
        .hasMessageContaining("hoàn");
  }

  @Test
  void savedAddressSnapshotAndPickupAreSupported() {
    login(customer);
    Long address = store.address(null, "Receiver", "0900000001", "Saved address", true);
    carts.add(new CartRequests.Item(product, 1, "black", variant));
    vn.motoshop.dto.OrderDto o =
        checkout.place(
            new CheckoutForm(
                UUID.randomUUID(),
                OrderType.RETAIL,
                "CASH",
                "Customer",
                "0900000000",
                null,
                null,
                address,
                "PICKUP",
                Instant.now().plusSeconds(3600)));
    store.address(address, "Changed", "0900000001", "Changed address", true);
    assertThat(orders.mine(o.id()).address()).isEqualTo("Saved address");
    login(seller);
    store.confirmCash(o.id(), o.totalAmount(), BigDecimal.ZERO);
    orders.transition(o.id(), OrderStatus.CONFIRMED);
    assertThatThrownBy(() -> orders.transition(o.id(), OrderStatus.SHIPPING))
        .hasMessageContaining("trạng thái");
    orders.transition(o.id(), OrderStatus.READY_FOR_PICKUP);
    assertThat(orders.transition(o.id(), OrderStatus.DONE).status()).isEqualTo("DONE");
  }

  @Test
  void motorcycleNeedsChassisBeforeDeliveryAndReturnedUnitCanBeSoldAgain() {
    jdbc.update("update product set product_type='MOTORBIKE' where id=?", product);
    login(seller);
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    Long unit = store.receiveVehicle(variant, "CHASSIS" + suffix, "ENGINE" + suffix, false);
    vn.motoshop.dto.OrderDto o = order(1);
    login(seller);
    store.confirmCash(o.id(), o.totalAmount(), BigDecimal.ZERO);
    orders.transition(o.id(), OrderStatus.CONFIRMED);
    assertThatThrownBy(() -> orders.transition(o.id(), OrderStatus.READY_FOR_PICKUP))
        .hasMessageContaining("số khung");
    store.assignVehicle(unit, o.items().getFirst().id());
    orders.transition(o.id(), OrderStatus.READY_FOR_PICKUP);
    orders.transition(o.id(), OrderStatus.DONE);
    login(customer);
    Long claim = store.warranty(o.items().getFirst().id(), unit, "Engine issue");
    assertThat(claim).isPositive();
    assertThatThrownBy(
            () -> store.requestReturn(o.items().getFirst().id(), 1, "Return bike", List.of(unit)))
        .hasMessageContaining("bảo hành");
    login(seller);
    lifecycle.warrantyTransition(claim, "REJECTED", "Customer chose return instead of warranty");
    login(customer);
    Long returned = store.requestReturn(o.items().getFirst().id(), 1, "Return bike", List.of(unit));
    login(seller);
    store.resolveReturn(returned, true, true, "bike-return" + o.id(), true);
    assertThat(
            jdbc.queryForObject("select status from vehicle_unit where id=?", String.class, unit))
        .isEqualTo("AVAILABLE");
    outbox.process();
    vn.motoshop.dto.OrderDto next = order(1);
    login(seller);
    store.assignVehicle(unit, next.items().getFirst().id());
    assertThat(
            jdbc.queryForObject(
                "select count(*) from vehicle_assignment where vehicle_unit_id=?",
                Integer.class,
                unit))
        .isEqualTo(2);
  }

  @Test
  void variantCheckoutSnapshotsAndRetryCreatesOneOrder() {
    login(customer);
    carts.add(new CartRequests.Item(product, 2, "black", variant));
    UUID key = UUID.randomUUID();
    vn.motoshop.dto.OrderDto first = checkout.place(request(key));
    vn.motoshop.dto.OrderDto again = checkout.place(request(key));
    assertThat(again.id()).isEqualTo(first.id());
    assertThat(first.totalAmount()).isEqualByComparingTo("240");
    assertThat(first.items().getFirst().variantId()).isEqualTo(variant);
    assertThat(first.items().getFirst().size()).isEqualTo("L");
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(3);
    outbox.process();
    assertThat(cartStore.snapshot(customer).items()).isEmpty();
  }

  @Test
  void cancelRestoresVariantAndCannotRestoreTwice() {
    vn.motoshop.dto.OrderDto o = order(2);
    login(customer);
    orders.cancelMine(o.id());
    orders.cancelMine(o.id());
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(5);
  }

  @Test
  void completionRequiresCashAndReceiptsAreIdempotent() {
    vn.motoshop.dto.OrderDto o = order(1);
    login(seller);
    orders.transition(o.id(), OrderStatus.CONFIRMED);
    orders.transition(o.id(), OrderStatus.SHIPPING);
    assertThatThrownBy(() -> orders.transition(o.id(), OrderStatus.DONE))
        .hasMessageContaining("tiền mặt");
    Long receipt = store.confirmCash(o.id(), o.totalAmount(), BigDecimal.ZERO);
    assertThat(store.confirmCash(o.id(), o.totalAmount(), BigDecimal.ZERO)).isEqualTo(receipt);
    assertThatThrownBy(() -> store.confirmCash(o.id(), BigDecimal.ONE, o.totalAmount()))
        .hasMessageContaining("vượt");
    assertThat(orders.transition(o.id(), OrderStatus.DONE).status()).isEqualTo("DONE");
  }

  @Test
  void revenueRecognizesCompletedOrdersRatherThanUnfinishedCashCollections() {
    vn.motoshop.dto.OrderDto o = order(1);
    login(seller);
    store.confirmCash(o.id(),o.totalAmount(),BigDecimal.ZERO);
    java.time.Instant from = Instant.parse("2050-01-01T00:00:00Z");
    java.time.Instant to = Instant.parse("2050-01-05T00:00:00Z");
    jdbc.update("update orders set cash_received_at='2050-01-02T10:00:00Z' where id=?",o.id());
    assertThat(dashboard.get(from,to).revenue()).isEmpty();
    orders.transition(o.id(),OrderStatus.CONFIRMED);
    orders.transition(o.id(),OrderStatus.SHIPPING);
    orders.transition(o.id(),OrderStatus.DONE);
    jdbc.update("update orders set delivered_at='2050-01-03T10:00:00Z' where id=?",o.id());
    java.util.List<vn.motoshop.dto.SalesDashboard.Daily> revenue=dashboard.get(from,to).revenue();
    assertThat(revenue).hasSize(1);
    assertThat(revenue.getFirst().day()).isEqualTo("2050-01-03");
    assertThat(revenue.getFirst().amount()).isEqualByComparingTo(o.totalAmount());
  }

  @Test
  void cumulativeCashRejectsStaleAmountsAndDuplicateConfirmationDoesNotEmitAgain() {
    vn.motoshop.dto.OrderDto o = order(1);
    login(seller);
    store.confirmCash(o.id(), new BigDecimal("20"), BigDecimal.ZERO);
    store.confirmCash(o.id(), new BigDecimal("60"), new BigDecimal("20"));
    store.confirmCash(o.id(), new BigDecimal("60"), BigDecimal.ZERO);
    assertThat(jdbc.queryForObject("select cash_received from orders where id=?", BigDecimal.class,o.id())).isEqualByComparingTo("60");
    assertThat(jdbc.queryForObject("select count(*) from outbox_event where order_id=? and type='CASH_COLLECTED'", Long.class,o.id())).isEqualTo(2);
    assertThatThrownBy(() -> store.confirmCash(o.id(), new BigDecimal("80"), new BigDecimal("20"))).hasMessageContaining("tải lại");
    assertThatThrownBy(() -> store.confirmCash(o.id(), new BigDecimal("40"), new BigDecimal("60"))).hasMessageContaining("giảm");
    assertThatThrownBy(() -> store.confirmCash(o.id(), o.totalAmount().add(BigDecimal.ONE), new BigDecimal("60"))).hasMessageContaining("vượt");
  }

  @Test
  void returnRefundAndRestockAreAtomicAndIdempotent() {
    vn.motoshop.dto.OrderDto o = order(2);
    complete(o);
    login(customer);
    Long request = store.requestReturn(o.items().getFirst().id(), 1, "Wrong size", null);
    login(seller);
    store.resolveReturn(request, true, true, "return" + request, true);
    store.resolveReturn(request, true, true, "return" + request, true);
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(4);
    assertThat(
            jdbc.queryForObject(
                "select sum(amount) from refund where order_id=?", BigDecimal.class, o.id()))
        .isEqualByComparingTo("120");
  }

  @Test
  void otherCustomerCannotReturnOrReadLedger() {
    vn.motoshop.dto.OrderDto o = order(1);
    complete(o);
    login(user("other" + UUID.randomUUID().toString().substring(0, 7), "ROLE_CUSTOMER"));
    assertThatThrownBy(() -> store.requestReturn(o.items().getFirst().id(), 1, "x", null))
        .isInstanceOf(vn.motoshop.exception.ApiException.class);
    assertThatThrownBy(() -> store.ledger(o.id()))
        .isInstanceOf(vn.motoshop.exception.ApiException.class);
  }

  @Test
  void warrantyUsesTermCapturedAtSale() {
    vn.motoshop.dto.OrderDto o = order(1);
    complete(o);
    jdbc.update("update product_variant set warranty_months=0 where id=?", variant);
    login(customer);
    assertThat(store.warranty(o.items().getFirst().id(), null, "Broken")).isPositive();
  }

  @Test
  void cashOnlyRejectsSimulatedBankingAndCustomerCannotCollect() {
    login(customer);
    carts.add(new CartRequests.Item(product, 1, "black", variant));
    assertThatThrownBy(
            () ->
                checkout.place(
                    new CheckoutForm(
                        UUID.randomUUID(),
                        OrderType.RETAIL,
                        "BANKING",
                        "Customer",
                        "0900000000",
                        "Address",
                        null)))
        .hasMessageContaining("tiền mặt");
    vn.motoshop.dto.OrderDto o = checkout.place(request(UUID.randomUUID()));
    assertThatThrownBy(() -> store.confirmCash(o.id(), BigDecimal.ONE, o.totalAmount()))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
  }

  @Test
  void giftAndDiscountReserveStockAndCancelRestoresBoth() {
    login(seller);
    store.promotion(
        null,
        product,
        "Sale",
        "PERCENTAGE",
        new BigDecimal("10"),
        Instant.now().minusSeconds(10),
        Instant.now().plusSeconds(600),
        null,
        null,
        true);
    store.promotion(
        null,
        product,
        "Gift",
        "GIFT",
        BigDecimal.ZERO,
        Instant.now().minusSeconds(10),
        Instant.now().plusSeconds(600),
        variant,
        1,
        true);
    vn.motoshop.dto.OrderDto o = order(1);
    assertThat(o.items()).hasSize(2);
    assertThat(o.totalAmount()).isEqualByComparingTo("108");
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(3);
    orders.cancelMine(o.id());
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(5);
  }

  @Test
  void chatDraftDoesNotReserveAndConfirmationIsIdempotent() {
    login(customer);
    int before =
        jdbc.queryForObject(
            "select stock_quantity from product_variant where id=?", Integer.class, variant);
    vn.motoshop.service.ChatOrderService.View draft = chatOrders.prepare(List.of(new ChatOrderService.Input(product, variant, 2)));
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(before);
    vn.motoshop.service.ChatOrderService.Confirm confirmation = new ChatOrderService.Confirm(request(draft.id()), true, true);
    vn.motoshop.dto.OrderDto placed = chatOrders.confirm(draft.id(), confirmation);
    assertThat(placed.status()).isEqualTo("NEW");
    assertThat(placed.totalAmount()).isEqualByComparingTo(draft.quote().subtotal());
    assertThat(chatOrders.confirm(draft.id(), confirmation).id()).isEqualTo(placed.id());
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(before - 2);
  }

  @Test
  void chatPriceChangeRollsBackOrderStockAndOutbox() {
    login(customer);
    vn.motoshop.service.ChatOrderService.View draft = chatOrders.prepare(List.of(new ChatOrderService.Input(product, variant, 1)));
    jdbc.update("update product_variant set price=price+1 where id=?", variant);
    long count = jdbc.queryForObject("select count(*) from orders", Long.class);
    assertThatThrownBy(
            () ->
                chatOrders.confirm(
                    draft.id(), new ChatOrderService.Confirm(request(draft.id()), true, true)))
        .hasMessageContaining("thay đổi");
    assertThat(jdbc.queryForObject("select count(*) from orders", Long.class)).isEqualTo(count);
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(5);
  }

  @Test
  void chatDraftRequiresOwnerAcknowledgementAndUnexpiredQuote() {
    login(customer);
    vn.motoshop.service.ChatOrderService.View d = chatOrders.prepare(List.of(new ChatOrderService.Input(product, variant, 1)));
    assertThatThrownBy(
            () ->
                chatOrders.confirm(
                    d.id(), new ChatOrderService.Confirm(request(d.id()), false, true)))
        .hasMessageContaining("xác nhận");
    Long other = user("other" + UUID.randomUUID().toString().substring(0, 8), "ROLE_CUSTOMER");
    login(other);
    assertThatThrownBy(
            () ->
                chatOrders.confirm(
                    d.id(), new ChatOrderService.Confirm(request(d.id()), true, true)))
        .isInstanceOf(vn.motoshop.exception.ApiException.class);
    login(customer);
    jdbc.update(
        "update chat_order_draft set created_at=now()-interval '1 hour',expires_at=now()-interval"
            + " '1 minute' where id=?",
        d.id());
    assertThatThrownBy(
            () ->
                chatOrders.confirm(
                    d.id(), new ChatOrderService.Confirm(request(d.id()), true, true)))
        .hasMessageContaining("hết hạn");
  }

  @Test
  void expensiveChatOrderMustBeCollectedAtStore() {
    jdbc.update("update product_variant set price=25000000 where id=?", variant);
    login(customer);
    vn.motoshop.service.ChatOrderService.View d = chatOrders.prepare(List.of(new ChatOrderService.Input(product, variant, 1)));
    assertThat(d.quote().highValue()).isTrue();
    assertThatThrownBy(
            () ->
                chatOrders.confirm(
                    d.id(), new ChatOrderService.Confirm(request(d.id()), true, true)))
        .hasMessageContaining("cửa hàng");
    vn.motoshop.dto.CheckoutForm request =
        new CheckoutForm(
            d.id(),
            OrderType.RETAIL,
            "CASH",
            "Customer",
            "0900000000",
            "Store",
            null,
            null,
            "PICKUP",
            Instant.now().plusSeconds(3600));
    assertThat(
            chatOrders
                .confirm(d.id(), new ChatOrderService.Confirm(request, true, true))
                .fulfillmentMethod())
        .isEqualTo("PICKUP");
  }

  @Test
  void cancelledDraftAndInsufficientStockCannotCreateOrder() {
    login(customer);
    assertThatThrownBy(
            () -> chatOrders.prepare(List.of(new ChatOrderService.Input(product, variant, 6))))
        .hasMessageContaining("đủ hàng");
    vn.motoshop.service.ChatOrderService.View d = chatOrders.prepare(List.of(new ChatOrderService.Input(product, variant, 1)));
    chatOrders.cancel(d.id());
    assertThatThrownBy(
            () ->
                chatOrders.confirm(
                    d.id(), new ChatOrderService.Confirm(request(d.id()), true, true)))
        .hasMessageContaining("hủy");
  }

  @Test
  void changePasswordChecksOldPasswordAndRevokesRefreshTokens() {
    jdbc.update(
        "update users set password_hash=? where id=?",
        passwordEncoder.encode("Original123!"),
        customer);
    login(customer);
    assertThatThrownBy(() -> accountSecurity.changePassword("incorrect", "Changed123!"))
        .hasMessageContaining("không đúng");
    accountSecurity.changePassword("Original123!", "Changed123!");
    vn.motoshop.entity.User u = users.findById(customer).orElseThrow();
    assertThat(u.getCredentialsChangedAt()).isNotNull();
    assertThat(passwordEncoder.matches("Changed123!", u.getPasswordHash())).isTrue();
  }

  @Test
  void customerCannotPrepareChatOrderAsAdmin() {
    login(seller);
    assertThatThrownBy(
            () -> chatOrders.prepare(List.of(new ChatOrderService.Input(product, variant, 1))))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
  }

  @Test
  void unpublishedPriceCannotBePurchasedOrQuotedAsFree() {
    jdbc.update("update product_variant set price=0 where id=?", variant);
    login(customer);
    assertThatThrownBy(() -> carts.add(new CartRequests.Item(product, 1, "black", variant)))
        .hasMessageContaining("báo giá");
    assertThatThrownBy(
            () -> chatOrders.prepare(List.of(new ChatOrderService.Input(product, variant, 1))))
        .hasMessageContaining("báo giá");
    assertThat(
            jdbc.queryForObject("select price from product where id=?", BigDecimal.class, product))
        .isEqualByComparingTo(BigDecimal.ZERO);
  }

  @Test
  void orderKeepsEditionNameAfterCatalogRenameAndChatRequiresNewQuote() {
    vn.motoshop.dto.OrderDto o = order(1);
    String before = o.items().getFirst().variantName();
    assertThat(before).isEqualTo("Black L");
    login(customer);
    vn.motoshop.service.ChatOrderService.View d = chatOrders.prepare(List.of(new ChatOrderService.Input(product, variant, 1)));
    jdbc.update("update product_variant set name='Changed edition' where id=?", variant);
    assertThat(orders.mine(o.id()).items().getFirst().variantName()).isEqualTo(before);
    assertThatThrownBy(
            () ->
                chatOrders.confirm(
                    d.id(), new ChatOrderService.Confirm(request(d.id()), true, true)))
        .hasMessageContaining("thay đổi");
  }

  @Autowired CommerceOperationsService commerce;

  @Autowired CounterSalesService counter;

  @Autowired NegotiatedQuoteService negotiated;

  @Autowired ReservationExpiryService expiration;

  @Autowired vn.motoshop.service.SaleDocumentsService documents;

  @Test
  void negotiatedQuoteSellsUnpublishedPriceWithoutChangingCatalogAndChecksOwner() {
    login(seller);
    jdbc.update("update product_variant set price=0 where id=?", variant);
    Long quote =
        negotiated.offer(
            new NegotiatedQuoteService.Offer(
                customer,
                variant,
                1,
                new BigDecimal("140"),
                Instant.now().plusSeconds(3600),
                "Agreed price"));
    Long other = user("other" + UUID.randomUUID(), "ROLE_CUSTOMER");
    login(other);
    assertThatThrownBy(() -> negotiated.prepare(quote)).hasMessageContaining("tìm");
    login(customer);
    UUID draft = negotiated.prepare(quote);
    vn.motoshop.dto.OrderDto o = chatOrders.confirm(draft, new ChatOrderService.Confirm(request(draft), true, true));
    assertThat(o.totalAmount()).isEqualByComparingTo("140");
    assertThat(
            chatOrders
                .confirm(draft, new ChatOrderService.Confirm(request(draft), true, true))
                .id())
        .isEqualTo(o.id());
    assertThat(
            jdbc.queryForObject(
                "select price from product_variant where id=?", BigDecimal.class, variant))
        .isEqualByComparingTo("0");
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(4);
    assertThat(
            jdbc.queryForObject(
                "select admin_quote_id from order_item where order_id=?", Long.class, o.id()))
        .isEqualTo(quote);
  }

  @Test
  void withdrawnQuoteCannotCreateOrder() {
    login(seller);
    Long q =
        negotiated.offer(
            new NegotiatedQuoteService.Offer(
                customer,
                variant,
                1,
                new BigDecimal("110"),
                Instant.now().plusSeconds(3600),
                null));
    login(customer);
    UUID draft = negotiated.prepare(q);
    login(seller);
    negotiated.cancel(q);
    login(customer);
    assertThatThrownBy(
            () ->
                chatOrders.confirm(draft, new ChatOrderService.Confirm(request(draft), true, true)))
        .hasMessageContaining("hiệu lực");
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(5);
  }

  @Test
  void counterSaleDoesNotConsumeOnlineCartAndRetryIsIdempotent() {
    login(customer);
    carts.add(new CartRequests.Item(product, 1, "black", variant));
    login(seller);
    UUID key = UUID.randomUUID();
    vn.motoshop.service.CounterSalesService.Sale sale =
        new CounterSalesService.Sale(
            key,
            customer,
            "Buyer",
            "0900000000",
            List.of(new CounterSalesService.Line(product, variant, 1, List.of())),
            new BigDecimal("120"),
            "At counter");
    vn.motoshop.dto.OrderDto o = counter.sell(sale);
    assertThat(counter.sell(sale).id()).isEqualTo(o.id());
    assertThat(o.status()).isEqualTo("READY_FOR_PICKUP");
    assertThat(
            jdbc.queryForObject(
                "select cash_received from orders where id=?", BigDecimal.class, o.id()))
        .isEqualByComparingTo("120");
    assertThat(
            jdbc.queryForObject(
                "select count(*) from outbox_event where order_id=? and type='ORDER_PLACED'",
                Long.class,
                o.id()))
        .isZero();
    assertThat(cartStore.snapshot(customer).items()).hasSize(1);
    assertThat(jdbc.queryForObject("select channel from orders where id=?", String.class, o.id()))
        .isEqualTo("COUNTER");
  }

  @Test
  void expirationRestoresReservedStockOnceAndPreservesPaidOrder() {
    vn.motoshop.dto.OrderDto o = order(1);
    jdbc.update("update orders set reserved_until=now()-interval '1 minute' where id=?", o.id());
    SecurityContextHolder.clearContext();
    expiration.expire();
    expiration.expire();
    assertThat(jdbc.queryForObject("select status from orders where id=?", String.class, o.id()))
        .isEqualTo("CANCELLED");
    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product_variant where id=?", Integer.class, variant))
        .isEqualTo(5);
    vn.motoshop.dto.OrderDto paid = order(1);
    login(seller);
    store.confirmCash(paid.id(), paid.totalAmount(), BigDecimal.ZERO);
    jdbc.update("update orders set reserved_until=now()-interval '1 minute' where id=?", paid.id());
    SecurityContextHolder.clearContext();
    expiration.expire();
    assertThat(jdbc.queryForObject("select status from orders where id=?", String.class, paid.id()))
        .isEqualTo("NEW");
  }

  @Test
  void profitReportsUnknownCostsInsteadOfInventingProfit() {
    vn.motoshop.dto.OrderDto o = order(1);
    complete(o);
    login(seller);
    java.util.Map<java.lang.String,java.lang.Object> report = commerce.profit(Instant.now().minusSeconds(3600), Instant.now().plusSeconds(1));
    assertThat(((Number) report.get("unknown_cost_lines")).longValue()).isPositive();
    assertThat(report.get("profit")).isNull();
    assertThat(documents.document(o.id())).isNotNull();
  }

  @Test
  void deliveredMotorcycleCompletesWithCashAndAssignedChassis() {
    login(seller);
    jdbc.update("update product set product_type='MOTORBIKE' where id=?", product);
    Long vehicle =
        store.receiveVehicle(variant, "C-" + UUID.randomUUID(), "E-" + UUID.randomUUID(), false);
    login(customer);
    vn.motoshop.dto.CheckoutForm request =
        new CheckoutForm(
            UUID.randomUUID(),
            OrderType.RETAIL,
            "CASH",
            "Buyer",
            "0900000000",
            "Store",
            null,
            null,
            "PICKUP",
            Instant.now().plusSeconds(3600));
    vn.motoshop.dto.OrderDto o =
        orders.place(
            new CartStore.Snapshot(
                customer,
                null,
                List.of(new vn.motoshop.document.Cart.Line(product, null, 1, variant))),
            request);
    login(seller);
    orders.transition(o.id(), OrderStatus.CONFIRMED);
    store.assignVehicle(vehicle, o.items().getFirst().id());
    store.confirmCash(o.id(), o.totalAmount(), BigDecimal.ZERO);
    orders.transition(o.id(), OrderStatus.READY_FOR_PICKUP);
    orders.transition(o.id(), OrderStatus.DONE);

  }

  @Test
  void damagedReturnRemovesRevenueButKeepsTheLostCost() {
    login(seller);
    commerce.openingCost(variant, new BigDecimal("60"), "Opening invoice");
    vn.motoshop.dto.OrderDto o = order(1);
    complete(o);
    login(customer);
    Long returned = store.requestReturn(o.items().getFirst().id(), 1, "Damaged product", List.of());
    login(seller);
    store.resolveReturn(returned, true, false, "return-cost-" + o.id(), true);
    jdbc.update("update orders set delivered_at='2021-04-11T12:00:00Z' where id=?", o.id());
    java.util.Map<java.lang.String,java.lang.Object> report =
        commerce.profit(
            Instant.parse("2021-04-11T00:00:00Z"), Instant.parse("2021-04-12T00:00:00Z"));
    assertThat((BigDecimal) report.get("net_sales")).isEqualByComparingTo("0");
    assertThat((BigDecimal) report.get("known_cost")).isEqualByComparingTo("60");
    assertThat((BigDecimal) report.get("profit")).isEqualByComparingTo("-60");
  }

  @Autowired MediaService media;

  @Autowired vn.motoshop.config.CloudinaryProperties cloudProperties;

  @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
  CloudinaryGateway cloudGateway;

  @Test
  void directStockReceiptIsAtomicIdempotentAndCalculatesWeightedCost() {
    login(seller);
    commerce.openingCost(variant, new BigDecimal("60"), "Opening cost");
    java.util.UUID key = UUID.randomUUID();
    vn.motoshop.service.CommerceOperationsService.StockReceipt input = new CommerceOperationsService.StockReceipt(key, variant, 2, new BigDecimal("100"), List.of(), "Received goods");
    Long id = commerce.receiveStock(input);
    assertThat(commerce.receiveStock(input)).isEqualTo(id);
    assertThat(jdbc.queryForObject("select stock_quantity from product_variant where id=?", Integer.class, variant)).isEqualTo(7);
    assertThat(jdbc.queryForObject("select average_cost from product_variant where id=?", BigDecimal.class, variant)).isEqualByComparingTo("71.43");
    assertThat(jdbc.queryForObject("select count(*) from stock_movement where receipt_key=?", Long.class, key)).isEqualTo(1);
    assertThatThrownBy(() -> commerce.receiveStock(new CommerceOperationsService.StockReceipt(key, variant, 3, new BigDecimal("100"), List.of(), "Received goods"))).hasMessageContaining("nội dung khác");
    login(customer);
    assertThatThrownBy(() -> commerce.receiveStock(input)).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
  }

  @Test
  void directVehicleReceiptRejectsDuplicateSerialsWithoutChangingStock() {
    login(seller);
    jdbc.update("update product set product_type='MOTORBIKE' where id=?", product);
    String serial = UUID.randomUUID().toString();
    vn.motoshop.service.CommerceOperationsService.StockReceipt bad = new CommerceOperationsService.StockReceipt(UUID.randomUUID(), variant, 2, new BigDecimal("70"),
        List.of(new CommerceOperationsService.Serial(serial,"E1"+serial), new CommerceOperationsService.Serial(serial,"E2"+serial)), null);
    assertThatThrownBy(() -> commerce.receiveStock(bad)).isInstanceOf(RuntimeException.class);
    assertThat(jdbc.queryForObject("select stock_quantity from product_variant where id=?", Integer.class, variant)).isEqualTo(5);
    assertThat(jdbc.queryForObject("select count(*) from vehicle_unit where variant_id=?", Long.class, variant)).isZero();
    vn.motoshop.service.CommerceOperationsService.StockReceipt good = new CommerceOperationsService.StockReceipt(UUID.randomUUID(), variant, 1, new BigDecimal("70"),
        List.of(new CommerceOperationsService.Serial(serial,"E1"+serial)), null);
    Long id = commerce.receiveStock(good);
    assertThat(commerce.receiveStock(good)).isEqualTo(id);
    assertThat(jdbc.queryForObject("select acquisition_cost from vehicle_unit where variant_id=?", BigDecimal.class, variant)).isEqualByComparingTo("70");
    assertThat(jdbc.queryForObject("select stock_quantity from product_variant where id=?", Integer.class, variant)).isEqualTo(6);
    assertThatThrownBy(() -> commerce.receiveStock(new CommerceOperationsService.StockReceipt(UUID.randomUUID(), variant, 1, new BigDecimal("70"),good.serials(),null))).isInstanceOf(RuntimeException.class);
    assertThat(jdbc.queryForObject("select stock_quantity from product_variant where id=?", Integer.class, variant)).isEqualTo(6);
  }

  @Test
  void cashConfirmationIsIdempotentAndRejectsStaleCumulativeAmounts() {
    OrderDto order = order(1);
    login(seller);
    store.confirmCash(order.id(),new BigDecimal("20"),BigDecimal.ZERO);
    store.confirmCash(order.id(),new BigDecimal("60"),new BigDecimal("20"));
    store.confirmCash(order.id(),new BigDecimal("60"),BigDecimal.ZERO);
    assertThatThrownBy(() -> store.confirmCash(order.id(),new BigDecimal("80"),new BigDecimal("20"))).hasMessageContaining("tải lại");
    assertThatThrownBy(() -> store.confirmCash(order.id(),order.totalAmount().add(BigDecimal.ONE),new BigDecimal("60"))).hasMessageContaining("vượt");
    assertThat(jdbc.queryForObject("select cash_received from orders where id=?", BigDecimal.class,order.id())).isEqualByComparingTo("60");
  }

  @Test
  void assigningFromOrderPageCannotTargetAnotherOrdersLine() {
    jdbc.update("update product set product_type='MOTORBIKE' where id=?", product);
    login(seller);
    Long unit = store.receiveVehicle(variant, "ORDER-FRAME-"+UUID.randomUUID(), "ORDER-ENGINE-"+UUID.randomUUID(), false);
    OrderDto first=order(1);
    OrderDto second=order(1);
    login(seller);
    assertThat(store.vehiclesForOrder(first.id())).anyMatch(vehicle -> unit.equals(vehicle.id()) && vehicle.orderItemId() == null);
    assertThatThrownBy(() -> store.assignOrderVehicle(first.id(),second.items().getFirst().id(),unit))
        .isInstanceOf(vn.motoshop.exception.ApiException.class);
    store.assignOrderVehicle(first.id(),first.items().getFirst().id(),unit);
    assertThat(store.vehiclesForOrder(first.id())).anyMatch(vehicle -> unit.equals(vehicle.id()) && first.items().getFirst().id().equals(vehicle.orderItemId()));
  }

  @Test
  void adminPricePromotionAndQuoteQueriesReturnHumanNames() {
    login(seller);
    String sku = jdbc.queryForObject("select sku from product_variant where id=?",String.class,variant);
    store.saveVariant(product,variant,sku,"Phiên bản đen","black","Đen","L",new BigDecimal("130"),5,12,true);
    assertThat(businessQueries.admin("prices",0)).anySatisfy(row -> {
      assertThat(row.get("product_name")).isNotNull();
      assertThat(row.get("changed_by")).isEqualTo("Test");
      assertThat(row.get("new_price")).isEqualTo(new BigDecimal("130.00"));
    });
    Long promotion = store.promotion(null,product,"Ưu đãi", "PERCENTAGE",BigDecimal.TEN,
        Instant.now().minusSeconds(60),Instant.now().plusSeconds(3600),null,null,true);
    assertThat(businessQueries.admin("promotions",0)).anyMatch(row -> promotion.equals(((Number)row.get("id")).longValue()) && row.get("product_name")!=null);
    Long quote = negotiated.offer(new NegotiatedQuoteService.Offer(customer,variant,1,new BigDecimal("110"),Instant.now().plusSeconds(3600),null));
    assertThat(commerce.list("quotes",0)).anyMatch(row -> quote.equals(((Number)row.get("id")).longValue())
        && "Test".equals(row.get("customer_name")) && "OFFERED".equals(row.get("display_status")));
  }

  @Test
  void quoteRejectsArchivedProductsAndOversizedMoney() {
    login(seller);
    assertThatThrownBy(() -> negotiated.offer(new NegotiatedQuoteService.Offer(customer,variant,1,
        new BigDecimal("10000000000000"),Instant.now().plusSeconds(3600),null)))
        .isInstanceOf(vn.motoshop.exception.ApiException.class);
    jdbc.update("update product set status='ARCHIVED' where id=?",product);
    assertThatThrownBy(() -> negotiated.offer(new NegotiatedQuoteService.Offer(customer,variant,1,
        new BigDecimal("100"),Instant.now().plusSeconds(3600),null)))
        .isInstanceOf(vn.motoshop.exception.ApiException.class);
  }
  @Test
  void contactQuoteRequestRespondAndPurchaseProtectOwnershipAndAgreedPrice() {
    login(customer);
    QuoteRequestForm form=new QuoteRequestForm();form.setVariantId(variant);form.setMessage("Xin báo giá và tư vấn thời gian nhận hàng");
    assertThatThrownBy(()->quoteRequests.request(form)).isInstanceOf(vn.motoshop.exception.ApiException.class);
    jdbc.update("update product_variant set price=0 where id=?",variant);
    quoteRequests.request(form);
    assertThatThrownBy(()->quoteRequests.request(form)).isInstanceOf(vn.motoshop.exception.ApiException.class);
    Long requestId=((Number)quoteRequests.mine().getFirst().get("id")).longValue();
    login(seller);
    Long quoteId=quoteRequests.respond(requestId,new NegotiatedQuoteService.Offer(999999L,999999L,99,new BigDecimal("135"),Instant.now().plusSeconds(3600),"Giá thỏa thuận"));
    assertThat(jdbc.queryForObject("select customer_id from admin_quote where id=?",Long.class,quoteId)).isEqualTo(customer);
    assertThat(jdbc.queryForObject("select variant_id from admin_quote where id=?",Long.class,quoteId)).isEqualTo(variant);
    assertThatThrownBy(()->quoteRequests.respond(requestId,new NegotiatedQuoteService.Offer(null,null,1,new BigDecimal("135"),Instant.now().plusSeconds(3600),""))).isInstanceOf(vn.motoshop.exception.ApiException.class);
    Long other=user("other"+UUID.randomUUID(),"ROLE_CUSTOMER");login(other);
    assertThat(quoteRequests.mine()).isEmpty();
    assertThatThrownBy(()->negotiatedQuotes.prepare(quoteId)).isInstanceOf(vn.motoshop.exception.ApiException.class);
    login(customer);UUID draft=negotiatedQuotes.prepare(quoteId);
    CheckoutForm checkoutForm=request(draft);
    OrderDto confirmed=chatOrders.confirm(draft,new ChatOrderService.Confirm(checkoutForm,true,true));
    assertThat(confirmed.items().getFirst().unitPrice()).isEqualByComparingTo("135");
    assertThat(jdbc.queryForObject("select status from admin_quote where id=?",String.class,quoteId)).isEqualTo("ACCEPTED");
    assertThat(confirmed.paymentMethod()).isEqualTo("CASH");
  }

  @Test
  void inventorySearchHasBoundFiltersAndExplicitHiddenToggle() {
    login(seller);
    InventoryPageService.Listing listed=inventory.search("variants","Helmet",false,0);
    assertThat(listed.rows()).anyMatch(row->variant.equals(((Number)row.get("id")).longValue()));
    assertThatThrownBy(()->store.visibility(variant,false)).isInstanceOf(vn.motoshop.exception.ApiException.class);
    store.adjustStock(variant,-5,"Kiểm kê hết hàng");
    store.visibility(variant,false);
    assertThat(inventory.search("variants",jdbc.queryForObject("select sku from product_variant where id=?",String.class,variant),false,0).total()).isZero();
    assertThat(inventory.search("variants",jdbc.queryForObject("select sku from product_variant where id=?",String.class,variant),true,0).total()).isEqualTo(1);
    assertThat(inventory.search("variants","%_no_result",true,0).total()).isZero();
    assertThatThrownBy(()->inventory.search("unsafe","",true,0)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void customerPromotionUsesCheckoutPricingAndExcludesExpiredPrograms() {
    login(seller);
    store.promotion(null,product,"Giảm mười phần trăm","PERCENTAGE",BigDecimal.TEN,Instant.now().minusSeconds(60),Instant.now().plusSeconds(3600),null,1,true);
    store.promotion(null,product,"Đã hết hạn","FIXED_AMOUNT",new BigDecimal("100"),Instant.now().minusSeconds(3600),Instant.now().minusSeconds(60),null,1,true);
    PromotionDisplayService.Display display=promotionDisplay.one(product,new BigDecimal("120"));
    assertThat(display.original()).isEqualByComparingTo("120");assertThat(display.price()).isEqualByComparingTo("108");assertThat(display.discounted()).isTrue();
  }

  @Test
  void counterWalkInCreatesDisabledInternalCustomerWithRequiredEmail() {
    login(seller);
    CounterSalesService.Sale sale=new CounterSalesService.Sale(UUID.randomUUID(),null,"Khách tại quầy","0901234567",List.of(new CounterSalesService.Line(product,variant,1,List.of())),BigDecimal.ZERO,"Bán trực tiếp");
    OrderDto order=counter.sell(sale);
    assertThat(order.status()).isEqualTo("READY_FOR_PICKUP");
    Map<String,Object> account=jdbc.queryForMap("select email,enabled,role from users where id=?",order.userId());
    assertThat(account.get("email").toString()).endsWith("@motoshop.invalid");assertThat(account.get("enabled")).isEqualTo(false);assertThat(account.get("role")).isEqualTo("ROLE_CUSTOMER");
    assertThat(counter.sell(sale).id()).isEqualTo(order.id());
  }

  @Test
  void stockTransferCarriesOpeningCostIntoTargetWeightedAverage() {
    login(seller);
    commerce.openingCost(variant,new BigDecimal("60"),"Giá vốn nguồn");
    Long target=store.saveVariant(product,null,"COST-"+UUID.randomUUID(),"Phiên bản nhận",null,null,null,new BigDecimal("140"),0,12,true).id();
    commerce.receiveStock(new CommerceOperationsService.StockReceipt(UUID.randomUUID(),target,2,new BigDecimal("100"),List.of(),"Nhập phiên bản nhận"));
    store.transferStock(variant,target,1,List.of());
    assertThat(jdbc.queryForObject("select average_cost from product_variant where id=?",BigDecimal.class,target)).isEqualByComparingTo("86.67");
    assertThat(jdbc.queryForObject("select average_cost from product_variant where id=?",BigDecimal.class,variant)).isEqualByComparingTo("60");
  }

  @Test
  void customerAfterSaleFormsUseDeliveredVehiclesAndPersistReturnAndWarranty() throws Exception {
    Long returnedUnit=registeredBike();Long warrantyUnit=registeredBike();
    OrderDto returned=order(1);login(seller);store.assignOrderVehicle(returned.id(),returned.items().getFirst().id(),returnedUnit);complete(returned);
    OrderDto covered=order(1);login(seller);store.assignOrderVehicle(covered.id(),covered.items().getFirst().id(),warrantyUnit);complete(covered);
    ShopPrincipal buyer=new ShopPrincipal(users.findById(customer).orElseThrow());
    Long returnedItem=returned.items().getFirst().id(),coveredItem=covered.items().getFirst().id();
    web.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/orders/"+returned.id()).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(buyer)))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(org.hamcrest.Matchers.containsString("name=\"vehicleUnitIds\"")));
    web.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/account/items/"+returnedItem+"/return").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(buyer)).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).param("quantity","1").param("reason","Cần trả xe"))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl("/orders/"+returned.id()+"#after-sales"))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash().attribute("error",org.hamcrest.Matchers.containsString("số khung")));
    web.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/account/items/"+returnedItem+"/return").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(buyer)).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).param("quantity","1").param("reason","Cần trả xe").param("vehicleUnitIds",returnedUnit.toString()))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl("/account/returns"));
    assertThat(jdbc.queryForObject("select count(*) from return_request where order_item_id=? and status='PENDING'",Integer.class,returnedItem)).isEqualTo(1);
    web.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/account/items/"+coveredItem+"/warranty").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(buyer)).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()).param("issue","Đèn báo lỗi").param("vehicleUnitId",warrantyUnit.toString()))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl("/account/warranties"));
    assertThat(jdbc.queryForObject("select count(*) from warranty_claim where order_item_id=? and vehicle_unit_id=? and status='PENDING'",Integer.class,coveredItem,warrantyUnit)).isEqualTo(1);
    Long other=user("otherAfterSale"+UUID.randomUUID(),"ROLE_CUSTOMER");login(other);
    assertThat(commerce.customerOrderVehicles(returned.id())).isEmpty();
    assertThat(store.customerOrderForItem(returnedItem)).isNull();
  }

  @Test
  void restoringArchivedProductPreservesItsInventoryAndRequiresAdmin() {
    login(seller);int before=jdbc.queryForObject("select stock_quantity from product where id=?",Integer.class,product);
    catalog.archive(product);assertThat(jdbc.queryForObject("select status from product where id=?",String.class,product)).isEqualTo("ARCHIVED");
    catalog.restore(product);catalog.restore(product);
    assertThat(jdbc.queryForObject("select status from product where id=?",String.class,product)).isEqualTo("ACTIVE");
    assertThat(jdbc.queryForObject("select stock_quantity from product where id=?",Integer.class,product)).isEqualTo(before);
    login(customer);assertThat(catalog.get(product.toString(),false).id()).isEqualTo(product);
    assertThatThrownBy(()->catalog.restore(product)).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    login(seller);jdbc.update("update product set status='DRAFT' where id=?",product);
    assertThatThrownBy(()->catalog.restore(product)).hasMessageContaining("lưu trữ");
  }

  @Test
  void cashCollectionAddsOnlyMissingAmountAndRetryDoesNotChargeTwice() {
    OrderDto order=order(1);login(seller);
    store.collectCash(order.id(),new BigDecimal("20"),BigDecimal.ZERO);
    assertThat(store.adminOrderCash(order.id())).isEqualByComparingTo("20");
    store.collectCash(order.id(),new BigDecimal("100"),new BigDecimal("20"));
    store.collectCash(order.id(),new BigDecimal("100"),new BigDecimal("20"));
    assertThat(store.adminOrderCash(order.id())).isEqualByComparingTo("120");
    assertThatThrownBy(()->store.collectCash(order.id(),BigDecimal.ONE,new BigDecimal("120"))).isInstanceOf(vn.motoshop.exception.ApiException.class);
  }

  @Test
  void refundBalancesUseRecordedNonVoidedPaymentsAndOnlyAllowOutstandingAmount() {
    OrderDto order=order(1);complete(order);login(customer);
    Long request=store.requestReturn(order.items().getFirst().id(),1,"Trả phụ kiện",List.of());
    login(seller);store.resolveReturn(request,true,true,"REF-"+UUID.randomUUID(),true);
    Map<String,Object> full=null;for(Map<String,Object> row:businessQueries.admin("returns",0))if(request.equals(((Number)row.get("id")).longValue()))full=row;
    assertThat((BigDecimal)full.get("refund_paid")).isEqualByComparingTo("120");assertThat((BigDecimal)full.get("refund_remaining")).isZero();assertThat((BigDecimal)full.get("refund_payable")).isZero();
    jdbc.update("update refund set voided=true where return_request_id=?",request);
    lifecycle.settleReturnRefund(request,new BigDecimal("30"),"PARTIAL-"+UUID.randomUUID());
    Map<String,Object> partial=null;for(Map<String,Object> row:businessQueries.admin("returns",0))if(request.equals(((Number)row.get("id")).longValue()))partial=row;
    assertThat((BigDecimal)partial.get("refund_paid")).isEqualByComparingTo("30");assertThat((BigDecimal)partial.get("refund_payable")).isEqualByComparingTo("90");
    String key="REST-"+UUID.randomUUID();lifecycle.settleReturnRefund(request,new BigDecimal("90"),key);lifecycle.settleReturnRefund(request,new BigDecimal("90"),key);
    assertThatThrownBy(()->lifecycle.settleReturnRefund(request,BigDecimal.ONE,"EXTRA-"+UUID.randomUUID())).isInstanceOf(vn.motoshop.exception.ApiException.class);
  }

  @Test
  void counterDefaultsCanUseSamePromotionTotalAsActualCashSale() {
    login(seller);store.promotion(null,product,"Giảm 10%","PERCENTAGE",BigDecimal.TEN,Instant.now().minusSeconds(60),Instant.now().plusSeconds(3600),null,1,true);
    CounterLineForm input=new CounterLineForm();input.setProductId(product);input.setVariantId(variant);input.setQuantity(2);
    BigDecimal payable=counter.preview(List.of(input));assertThat(payable).isEqualByComparingTo("216");
    OrderDto order=counter.sell(new CounterSalesService.Sale(UUID.randomUUID(),customer,"Khách","0900000000",List.of(new CounterSalesService.Line(product,variant,2,List.of())),payable,"Bán đủ tiền"));
    assertThat(order.totalAmount()).isEqualByComparingTo(payable);assertThat(store.adminOrderCash(order.id())).isEqualByComparingTo(payable);
  }

}
