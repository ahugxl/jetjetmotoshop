package vn.motoshop.config;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import vn.motoshop.document.ProductDetails;
import vn.motoshop.dto.*;
import vn.motoshop.entity.*;
import vn.motoshop.mongo.ProductDetailsRepository;
import vn.motoshop.repository.*;
import vn.motoshop.security.ShopPrincipal;
import vn.motoshop.service.*;

/** Opt-in fixture installer for an empty database, using the same services as the application. */
@Component
@org.springframework.context.annotation.Profile("starter")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.starter.enabled", havingValue = "true")
public class StarterDataInitializer implements ApplicationRunner {
  private final ProductRepository products;
  private final UserRepository users;
  private final BrandRepository brands;
  private final CategoryRepository categories;
  private final ProductDetailsRepository details;
  private final ProductFacade catalog;
  private final StoreBusinessService store;
  private final MongoTemplate mongo;
  private final JdbcTemplate sql;
  private final PasswordEncoder passwords;
  private final OrderService orderService;
  private final StarterVectorInitializer starterVectors;
  private final StarterBusinessInitializer starterBusiness;
  private final ProductIndexer productIndexer;
  private final ReviewService reviewService;
  private final OrderItemRepository orderItems;
  private final vn.motoshop.mongo.ReviewRepository reviews;
  private final org.springframework.transaction.PlatformTransactionManager transactionManager;

  @Autowired
  @Qualifier("importObjectMapper")
  private ObjectMapper json;

  @Value("${app.project-root:..}")
  private String projectRoot;

  @Value("${app.starter.admin-password:}")
  private String adminPassword;

  @Value("${app.starter.customer-password:}")
  private String customerPassword;

  @Override
  public void run(ApplicationArguments args) throws Exception {
    productIndexer.pauseForStarter();
    initialize(args);
    productIndexer.resumeAfterStarter();
  }

  private void initialize(ApplicationArguments args) throws Exception {
    Path root = Path.of(projectRoot).toAbsolutePath().normalize();
    Path file = root.resolve("data/starter/catalog.json");
    String hash = MediaService.hash(Files.readAllBytes(file));
    com.mongodb.client.MongoCollection<org.bson.Document> states = mongo.getCollection("setup_state");
    org.bson.Document marker = states.find(new Document("_id", "starter-catalog-v1")).first();
    if (marker != null && !hash.equals(marker.getString("checksum"))
        && !isLegacyCatalog(marker.getString("checksum"), file))
      throw new IllegalStateException(
          "Starter catalog changed; use the import workflow or a new database");
    if (marker != null && "DONE".equals(marker.getString("status"))) {
      seedPurchasedReviews(file);
      starterBusiness.initialize(file);
      states.updateOne(new Document("_id", "starter-catalog-v1"),
          new Document("$set", new Document("checksum", hash)));
      starterVectors.restore(root);
      report(root);
      return;
    }
    if (marker == null) {
      if (products.count() != 0 || users.count() != 0)
        throw new IllegalStateException(
            "Starter setup only accepts empty databases; existing data was preserved");
      if (adminPassword.length() < 12 || customerPassword.length() < 12)
        throw new IllegalStateException(
            "Setup must generate separate passwords of at least 12 characters");
      states.insertOne(
          new Document("_id", "starter-catalog-v1")
              .append("status", "RUNNING")
              .append("checksum", hash));
    }
    if (sql.queryForObject("select count(*) from orders", Long.class) != 0)
      throw new IllegalStateException(
          "Orders exist in an unfinished setup; refusing to reset stock");
    User admin = account("admin", "ROLE_ADMIN", "Quản lý", adminPassword);
    account("customer", "ROLE_CUSTOMER", "Khách hàng", customerPassword);
    org.springframework.security.core.context.SecurityContext previous = SecurityContextHolder.getContext();
    org.springframework.security.core.context.SecurityContext context = SecurityContextHolder.createEmptyContext();
    vn.motoshop.security.ShopPrincipal principal = new ShopPrincipal(admin);
    context.setAuthentication(
        new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    SecurityContextHolder.setContext(context);
    try {
      List<JsonNode> source = json.readValue(file.toFile(), new TypeReference<>() {});
      LinkedHashMap<String,Long> bySku = new LinkedHashMap<String, Long>();
      HashMap<String,Long> variantIds = new HashMap<String, Long>();
      for (com.fasterxml.jackson.databind.JsonNode p : source) {
        String sku = p.path("sku").asText();
        Product existing = products.findBySku(sku).orElse(null);
        Long id;
        if (existing == null || existing.getStatus() == ProductStatus.DRAFT) {
          Long brand = brand(p.path("brandSlug").asText(), p.path("brand").asText());
          Long category = category(p.path("categorySlug").asText(), p.path("category").asText());
          vn.motoshop.dto.ProductRequest request =
              new ProductRequest(
                  sku,
                  p.path("name").asText(),
                  p.path("slug").asText(),
                  ProductType.valueOf(p.path("productType").asText()),
                  brand,
                  category,
                  p.path("price").decimalValue(),
                  existing == null ? 0 : existing.getStockQuantity(),
                  p.path("thumbnailUrl").asText(),
                  existing == null ? null : existing.getVersion(),
                  p.path("description").asText(),
                  json.convertValue(p.path("specs"), new TypeReference<Map<String, String>>() {}),
                  json.convertValue(p.path("features"), new TypeReference<List<String>>() {}),
                  json.convertValue(p.path("images"), new TypeReference<List<String>>() {}),
                  json.convertValue(p.path("colors"), new TypeReference<List<ProductColor>>() {}),
                  List.of(),
                    List.of("public-source-catalog", "local-test-inventory"),
                  p.path("name").asText(),
                  p.path("description")
                      .asText()
                      .substring(0, Math.min(500, p.path("description").asText().length())));
          id = catalog.save(existing == null ? null : existing.getId(), request).id();
        } else id = existing.getId();
        bySku.put(sku, id);
        List<vn.motoshop.service.StoreBusinessService.VariantView> current = store.adminVariants(id);
        for (com.fasterxml.jackson.databind.JsonNode v : p.path("variants")) {
          String variantSku = v.path("sku").asText();
          vn.motoshop.service.StoreBusinessService.VariantView found =
              current.stream().filter(x -> x.sku().equals(variantSku)).findFirst().orElse(null);
          if (found == null) {
            vn.motoshop.service.StoreBusinessService.VariantView fallback =
                current.stream()
                    .filter(x -> x.sku().equals(sku + "-DEFAULT"))
                    .findFirst()
                    .orElse(null);
            found =
                store.saveVariant(
                    id,
                    fallback == null ? null : fallback.id(),
                    variantSku,
                    v.path("name")
                        .asText()
                        .substring(0, Math.min(150, v.path("name").asText().length())),
                    text(v, "colorCode"),
                    text(v, "colorName"),
                    text(v, "size"),
                    v.path("price").decimalValue(),
                    fallback == null ? 0 : fallback.stockQuantity(),
                    v.path("warrantyMonths").asInt(),
                    true);
            current = store.adminVariants(id);
          }
          variantIds.put(variantSku, found.id());
          int target = v.path("stockTarget").asInt();
          if ("MOTORBIKE".equals(p.path("productType").asText())) {
            for (int n = 1; n <= target; n++) {
              String chassis = "LOCALTEST-STARTER-" + variantSku + "-" + n;
              if (sql.queryForObject(
                      "select count(*) from vehicle_unit where chassis_number=?",
                      Long.class,
                      chassis)
                  == 0)
                store.receiveVehicle(
                    found.id(), chassis, "LOCALTEST-ENG-" + found.id() + "-" + n, true);
            }
          } else if (sql.queryForObject(
                  "select count(*) from stock_movement where variant_id=? and"
                      + " reason='STARTER_INITIAL_STOCK'",
                  Long.class,
                  found.id())
              == 0) {
            int delta = target - found.stockQuantity();
            if (delta != 0) store.adjustStock(found.id(), delta, "STARTER_INITIAL_STOCK");
          }
        }
        vn.motoshop.document.ProductDetails d = details.findByProductId(id).orElseThrow();
        if (p.hasNonNull("specLabels"))
          d.setSpecLabels(
              json.convertValue(p.get("specLabels"), new TypeReference<Map<String, String>>() {}));
        details.save(d);
        if (bySku.size() % 50 == 0)
          org.slf4j.LoggerFactory.getLogger(getClass())
              .info("Starter catalog: {}/{}", bySku.size(), source.size());
      }
      for (com.fasterxml.jackson.databind.JsonNode p : source) {
        Long id = bySku.get(p.path("sku").asText());
        ArrayList<Long> compatible = new ArrayList<Long>();
        for (com.fasterxml.jackson.databind.JsonNode s : p.path("compatibleSkus"))
          if (bySku.containsKey(s.asText())) compatible.add(bySku.get(s.asText()));
        mongo.updateFirst(
            Query.query(Criteria.where("productId").is(id)),
            new Update()
                .set("compatibleModels", compatible)
                .inc("revision", 1),
            ProductDetails.class);
      }
      long expectedVariants = source.stream().mapToLong(p -> p.path("variants").size()).sum();
      if (products.count() != source.size()
          || sql.queryForObject("select count(*) from product_variant", Long.class)
              != expectedVariants
          || mongo.getCollection("product_details").countDocuments() != source.size())
        throw new IllegalStateException(
            "Starter catalog verification failed; resume setup to finish");
      states.updateOne(
          new Document("_id", "starter-catalog-v1"),
          new Document("$set", new Document("status", "DONE")));
      seedPurchasedReviews(file);
      starterBusiness.initialize(file);
      starterVectors.restore(root);
      report(root);
    } finally {
      SecurityContextHolder.setContext(previous);
    }
  }

  private boolean isLegacyCatalog(String checksum, Path file) throws Exception {
    if (!"d4e1b99a7786f02ff0dc3427dbca9e92e46fc4d4cdaf48300074cc9fabf58329".equals(checksum))
      return false;
    JsonNode source = json.readTree(file.toFile());
    for (JsonNode product : source)
      ((com.fasterxml.jackson.databind.node.ObjectNode) product).remove("purchasedReviews");
    return "64a1cc99751442dea66236c4303fd404eef3e3626a2f9aa9964312f3d2139d02"
        .equals(MediaService.hash(json.writeValueAsBytes(source)));
  }

  private void authenticate(User user) {
    org.springframework.security.core.context.SecurityContext context = SecurityContextHolder.createEmptyContext();
    ShopPrincipal principal = new ShopPrincipal(user);
    context.setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    SecurityContextHolder.setContext(context);
  }

  private void seedPurchasedReviews(Path file) throws Exception {
    String markerId = "starter-purchased-reviews-v1";
    org.bson.Document marker = mongo.getCollection("setup_state")
        .find(new Document("_id", markerId)).first();
    List<JsonNode> source = json.readValue(file.toFile(), new TypeReference<>() {});
    LinkedHashMap<String, List<JsonNode>> purchases = new LinkedHashMap<>();
    for (JsonNode product : source) {
      for (JsonNode review : product.path("purchasedReviews")) {
        com.fasterxml.jackson.databind.node.ObjectNode entry = review.deepCopy();
        entry.put("productSku", product.path("sku").asText());
        String key = review.path("purchaseKey").asText();
        purchases.computeIfAbsent(key, ignored -> new ArrayList<>()).add(entry);
      }
    }
    if (purchases.isEmpty()) return;
    User admin = starterAdmin();
    if (marker != null && "DONE".equals(marker.getString("status"))) return;
    User buyer = users.findByUsernameIgnoreCase("customer").orElse(null);
    if (buyer == null) {
      if (customerPassword.length() < 12) throw new IllegalStateException("Missing starter customer password");
      buyer = account("customer", "ROLE_CUSTOMER", "Khách hàng", customerPassword);
    }
    if (!"ROLE_CUSTOMER".equals(buyer.getRole()) || !buyer.isEnabled())
      throw new IllegalStateException("Starter customer account must be an enabled customer");
    final User customer = buyer;
    org.springframework.security.core.context.SecurityContext previous = SecurityContextHolder.getContext();
    org.springframework.transaction.support.TransactionTemplate transaction =
        new org.springframework.transaction.support.TransactionTemplate(transactionManager);
    try {
      for (Map.Entry<String, List<JsonNode>> purchase : purchases.entrySet()) {
        UUID checkoutKey = UUID.nameUUIDFromBytes(
            (markerId + ":" + purchase.getKey()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        authenticate(admin);
        transaction.executeWithoutResult(status -> {
          List<vn.motoshop.document.Cart.Line> lines = new ArrayList<>();
          for (JsonNode entry : purchase.getValue()) {
            Long productId = products.findBySku(entry.path("productSku").asText()).orElseThrow().getId();
            StoreBusinessService.VariantView variant = null;
            for (StoreBusinessService.VariantView candidate : store.adminVariants(productId))
              if (candidate.sku().equals(entry.path("variantSku").asText())) variant = candidate;
            if (variant == null) throw new IllegalStateException("Missing starter purchase variant");
            lines.add(new vn.motoshop.document.Cart.Line(productId, variant.colorCode(), 1, variant.id()));
          }
          CheckoutForm request = new CheckoutForm(checkoutKey, OrderType.RETAIL, "CASH",
              customer.getFullName(), "0900000000", "Nhận tại cửa hàng", null);
          request.setFulfillmentMethod("PICKUP");
          request.setPickupAt(Instant.now().plusSeconds(3600));
          OrderDto order = orderService.placeCounter(customer.getId(),
              new CartStore.Snapshot(customer.getId(), null, lines), request);
          if ("DONE".equals(order.status())) return;
          for (OrderDto.Item item : order.items()) {
            if (item.productType() != ProductType.MOTORBIKE) continue;
            boolean assigned = false;
            for (StoreBusinessService.OrderVehicle unit : store.vehiclesForOrder(order.id()))
              if (item.id().equals(unit.orderItemId())) assigned = true;
            if (!assigned) {
              Long unitId = null;
              for (StoreBusinessService.OrderVehicle unit : store.vehiclesForOrder(order.id())) {
                if (item.variantId().equals(unit.variantId()) && "AVAILABLE".equals(unit.status())) {
                  unitId = unit.id();
                  break;
                }
              }
              if (unitId == null) throw new IllegalStateException("No vehicle for starter purchase");
              store.assignOrderVehicle(order.id(), item.id(), unitId);
            }
          }
          if ("NEW".equals(order.status())) order = orderService.transition(order.id(), OrderStatus.CONFIRMED);
          if ("CONFIRMED".equals(order.status()))
            order = orderService.transition(order.id(), OrderStatus.READY_FOR_PICKUP);
          store.confirmCash(order.id(), order.totalAmount(), store.adminOrderCash(order.id()));
          orderService.transition(order.id(), OrderStatus.DONE);
        });
        authenticate(buyer);
        for (JsonNode entry : purchase.getValue()) {
          Long productId = products.findBySku(entry.path("productSku").asText()).orElseThrow().getId();
          if (!orderItems.hasCompletedPurchase(buyer.getId(), productId))
            throw new IllegalStateException("Starter review has no completed purchase");
          if (!reviews.existsById(buyer.getId() + "-" + productId))
            reviewService.create(productId, new ReviewForm(entry.path("rating").asInt(),
                entry.path("content").asText(), List.of()));
        }
      }
      mongo.getCollection("setup_state").updateOne(new Document("_id", markerId),
          new Document("$set", new Document("status", "DONE").append("completedAt", Instant.now().toString())),
          new com.mongodb.client.model.UpdateOptions().upsert(true));
    } finally {
      SecurityContextHolder.setContext(previous);
    }
  }

  private User starterAdmin() {
    User admin = users.findByUsernameIgnoreCase("admin").orElse(null);
    if (admin == null) {
      User seller = users.findByUsernameIgnoreCase("seller").orElse(null);
      if (seller != null && "ROLE_ADMIN".equals(seller.getRole())) {
        seller.setUsername("admin");
        seller.setFullName("Quản lý");
        if ("seller@motoshop.example".equals(seller.getEmail()))
          seller.setEmail("admin@motoshop.example");
        admin = users.save(seller);
      } else {
        if (adminPassword.length() < 12) throw new IllegalStateException("Missing starter admin password");
        admin = account("admin", "ROLE_ADMIN", "Quản lý", adminPassword);
      }
    }
    if (!"ROLE_ADMIN".equals(admin.getRole()) || !admin.isEnabled())
      throw new IllegalStateException("Starter admin account must be an enabled administrator");
    return admin;
  }

  private String text(JsonNode node, String field) {
    return node.path(field).isTextual() ? node.path(field).asText() : null;
  }

  private User account(String username, String role, String name, String password) {
    return users
        .findByUsernameIgnoreCase(username)
        .orElseGet(
            () -> {
              User user = new User();
              user.setUsername(username);
              user.setEmail(username + "@motoshop.example");
              user.setFullName(name);
              user.setRole(role);
              user.setEnabled(true);
              user.setCreatedAt(Instant.now());
              user.setPasswordHash(passwords.encode(password));
              return users.save(user);
            });
  }

  private Long brand(String slug, String name) {
    return brands
        .findBySlug(slug)
        .orElseGet(
            () -> {
              vn.motoshop.entity.Brand value = new Brand();
              value.setName(name);
              value.setSlug(slug);
              return brands.save(value);
            })
        .getId();
  }

  private Long category(String slug, String name) {
    return categories
        .findBySlug(slug)
        .orElseGet(
            () -> {
              vn.motoshop.entity.Category value = new Category();
              value.setName(name);
              value.setSlug(slug);
              return categories.save(value);
            })
        .getId();
  }

  private void report(Path root) throws Exception {
    LinkedHashMap<String,Object> result = new LinkedHashMap<String, Object>();
    result.put("status", "DONE");
    result.put("products", products.count());
    result.put("variants", sql.queryForObject("select count(*) from product_variant", Long.class));
    result.put("reviews", reviews.count());
    result.put("completedOrders", sql.queryForObject("select count(*) from orders where status='DONE'", Long.class));
    result.put(
        "stockDrifts",
        sql.queryForObject(
            "select count(*) from product p where p.stock_quantity<>(select"
                + " coalesce(sum(v.stock_quantity),0) from product_variant v where"
                + " v.product_id=p.id)",
            Long.class));
    Path directory = root.resolve(".runtime");
    Files.createDirectories(directory);
    Path temp = directory.resolve("starter-ready.tmp");
    json.writeValue(temp.toFile(), result);
    Files.move(temp, directory.resolve("starter-ready.json"), StandardCopyOption.REPLACE_EXISTING);
  }
}
