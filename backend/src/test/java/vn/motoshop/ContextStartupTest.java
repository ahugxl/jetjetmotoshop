package vn.motoshop;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validator;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import vn.motoshop.dto.PageResponse;
import vn.motoshop.dto.ProductDto;
import vn.motoshop.dto.ProductForm;
import vn.motoshop.dto.ProductRequest;
import vn.motoshop.entity.Product;
import vn.motoshop.service.ProductCoreService;

@org.springframework.test.annotation.DirtiesContext(
    classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("dev")
@org.springframework.security.test.context.support.WithMockUser(roles = "ADMIN")
// Opt-in: databases riêng, không dùng dữ liệu ứng dụng hoặc Docker.
@vn.motoshop.config.CloudDatabaseTest
class ContextStartupTest {
  @DynamicPropertySource
  static void databases(DynamicPropertyRegistry registry) {
    vn.motoshop.config.ExternalTestDatabases.configure(registry, ContextStartupTest.class);
    registry.add(
        "app.security.jwt-secret",
        () ->
            java.util.Base64.getEncoder()
                .encodeToString(
                    java.util
                        .UUID
                        .randomUUID()
                        .toString()
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    registry.add("app.security.seed-demo-users", () -> false);
    registry.add("spring.ai.model.embedding", () -> "none");
    registry.add("app.vector.enabled", () -> false);
  }

  @Autowired vn.motoshop.service.ProductFacade facade;
  @Autowired vn.motoshop.repository.ProductRepository products;

  @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
  vn.motoshop.mongo.ProductDetailsRepository details;

  @Autowired org.springframework.context.ApplicationContext applicationContext;
  @Autowired JdbcTemplate jdbc;
  @Autowired MongoTemplate mongoTemplate;
  @LocalServerPort int port;

  @Test
  void contextStartsWithBothDatabasesAndMigration() throws Exception {
    assertThat(applicationContext.getBeansOfType(vn.motoshop.service.DemoUserSeeder.class))
        .isEmpty();
    assertThat(jdbc.queryForObject("select count(*) from application_baseline", Integer.class))
        .isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from pg_extension where extname = 'vector'", Integer.class))
        .isEqualTo(1);
    assertThat(mongoTemplate.executeCommand("{ping:1}").getDouble("ok")).isEqualTo(1.0);
    HttpResponse<String> response =
        HttpClient.newHttpClient()
            .send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/actuator/health"))
                    .GET()
                    .build(),
                HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).isEqualTo(200);
    JsonNode health =
        tools.jackson.databind.json.JsonMapper.builder().build().readTree(response.body());
    assertThat(health.at("/status").asText()).isEqualTo("UP");
    assertThat(health.at("/components/db/status").asText()).isEqualTo("UP");
    assertThat(health.at("/components/mongo/status").asText()).isEqualTo("UP");
  }

  private vn.motoshop.dto.ProductRequest request(
      String sku,
      vn.motoshop.entity.ProductType type,
      java.util.Map<String, String> specs,
      Long version) {
    return new vn.motoshop.dto.ProductRequest(
        sku,
        "Sản phẩm " + sku,
        sku.toLowerCase(),
        type,
        1L,
        type == vn.motoshop.entity.ProductType.MOTORBIKE ? 2L : 5L,
        new java.math.BigDecimal("1000000"),
        5,
        null,
        version,
        "Demo",
        specs,
        java.util.List.of(),
        java.util.List.of(),
        java.util.List.of(),
        java.util.List.of(),
        java.util.List.of(),
        null,
        null);
  }

  @Test
  void seedComposesAndFilterWorks() {
    ProductDto dto = facade.get("1", false);
    assertThat(dto.price()).isPositive();
    assertThat(dto.stockQuantity()).isEqualTo(5);
    assertThat(dto.specs()).containsKey("engineCc");
    assertThat(facade.get(dto.slug(), false).id()).isEqualTo(1L);
    PageResponse<ProductDto> page =
        facade.list(
            vn.motoshop.entity.ProductType.MOTORBIKE,
            1L,
            null,
            new java.math.BigDecimal("29000000"),
            new java.math.BigDecimal("45000000"),
            "Demo",
            0,
            100,
            "priceAsc",
            false);
    assertThat(page.content()).isNotEmpty();
    assertThat(page.content())
        .allSatisfy(
            x -> {
              assertThat(x.brand().id()).isEqualTo(1L);
              assertThat(x.price())
                  .isBetween(
                      new java.math.BigDecimal("29000000"), new java.math.BigDecimal("45000000"));
            });
    assertThat(facade.list(null, null, null, null, null, "%", 0, 20, "newest", false).content())
        .isEmpty();
  }

  @Test
  void createsDifferentSpecsAndRejectsStaleVersion() {
    ProductDto bike =
        facade.save(
            null,
            request(
                "TEST-BIKE",
                vn.motoshop.entity.ProductType.MOTORBIKE,
                java.util.Map.of("engineCc", "150"),
                null));
    ProductDto helmet =
        facade.save(
            null,
            request(
                "TEST-HELMET",
                vn.motoshop.entity.ProductType.ACCESSORY,
                java.util.Map.of("size", "L", "material", "ABS"),
                null));
    assertThat(bike.specs()).containsEntry("engineCc", "150");
    assertThat(helmet.specs()).containsEntry("size", "L").doesNotContainKey("engineCc");
    ProductDto updated =
        facade.save(
            bike.id(),
            request(
                "TEST-BIKE",
                vn.motoshop.entity.ProductType.MOTORBIKE,
                java.util.Map.of("engineCc", "155"),
                bike.version()));
    assertThat(updated.version()).isGreaterThan(bike.version());
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () ->
                facade.save(
                    bike.id(),
                    request(
                        "TEST-BIKE",
                        vn.motoshop.entity.ProductType.MOTORBIKE,
                        java.util.Map.of(),
                        bike.version())))
        .isInstanceOf(vn.motoshop.exception.ApiException.class);
  }

  @Test
  void softDeletePreservesOrderForeignKey() {
    ProductDto p =
        facade.save(
            null,
            request(
                "TEST-ARCHIVE",
                vn.motoshop.entity.ProductType.ACCESSORY,
                java.util.Map.of("size", "M"),
                null));
    Long uid =
        jdbc.queryForObject(
            "insert into users(username,email,password_hash,full_name) values"
                + " ('testbuyer','buyer@example.test','test-only','Người mua demo') returning id",
            Long.class);
    Long oid =
        jdbc.queryForObject(
            "insert into"
                + " orders(user_id,order_type,customer_name,phone,address,total_amount)"
                + " values (?,'RETAIL','Demo','0900000000','Demo',1000000) returning id",
            Long.class,
            uid);
    jdbc.update(
        "insert into order_item(order_id,product_id,product_name_snapshot,unit_price,quantity)"
            + " values (?,?,?,1000000,1)",
        oid,
        p.id(),
        p.name());
    facade.archive(p.id());
    assertThat(products.findById(p.id()).orElseThrow().getStatus())
        .isEqualTo(vn.motoshop.entity.ProductStatus.ARCHIVED);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from order_item where product_id=?", Integer.class, p.id()))
        .isEqualTo(1);
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> facade.get(p.id().toString(), false))
        .isInstanceOf(vn.motoshop.exception.ApiException.class);
  }

  @Test
  void mongoFailureLeavesDraftAndSyncRecovers() {
    org.mockito.Mockito.doThrow(
            new org.springframework.dao.DataAccessResourceFailureException("test unavailable"))
        .when(details)
        .save(org.mockito.ArgumentMatchers.any());
    try {
      org.assertj.core.api.Assertions.assertThatThrownBy(
              () ->
                  facade.save(
                      null,
                      request(
                          "TEST-DRAFT",
                          vn.motoshop.entity.ProductType.ACCESSORY,
                          java.util.Map.of("size", "L"),
                          null)))
          .isInstanceOf(vn.motoshop.exception.ApiException.class);
    } finally {
      org.mockito.Mockito.reset(details);
    }
    Product draft = products.findBySku("TEST-DRAFT").orElseThrow();
    assertThat(draft.getStatus()).isEqualTo(vn.motoshop.entity.ProductStatus.DRAFT);
    ProductDto recovered =
        facade.save(
            draft.getId(),
            request(
                "TEST-DRAFT",
                vn.motoshop.entity.ProductType.ACCESSORY,
                java.util.Map.of("size", "L"),
                draft.getVersion()));
    assertThat(recovered.status()).isEqualTo(vn.motoshop.entity.ProductStatus.ACTIVE);
  }

  private java.net.http.HttpResponse<String> get(String path) throws Exception {
    return HttpClient.newHttpClient()
        .send(
            HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(),
            HttpResponse.BodyHandlers.ofString());
  }

  @Test
  void publicApisSwaggerAndValidation() throws Exception {
    for (String path :
        java.util.List.of(
            "/api/products/1",
            "/api/products?brandId=1&minPrice=100&maxPrice=45000000",
            "/v3/api-docs",
            "/swagger-ui/index.html")) assertThat(get(path).statusCode()).as(path).isEqualTo(200);
    assertThat(get("/api/products?size=101").statusCode()).isEqualTo(400);
    HttpResponse<String> missing = get("/api/products/999999");
    assertThat(missing.statusCode()).isEqualTo(404);
    assertThat(missing.body()).contains("timestamp", "fieldErrors", "path");
    ProductForm invalid = new vn.motoshop.dto.ProductForm();
    Validator validator = applicationContext.getBean(jakarta.validation.Validator.class);
    assertThat(validator.validate(invalid))
        .anySatisfy(v -> assertThat(v.getPropertyPath().toString()).isEqualTo("sku"));
  }

  @Autowired vn.motoshop.config.DevDataSeeder seeder;

  @Test
  void mongoIndexesAndSeedAreIdempotent() {
    long productCount = products.count(),
        detailCount = details.count();
    seeder.run(new org.springframework.boot.DefaultApplicationArguments(new String[0]));
    assertThat(products.count()).isEqualTo(productCount);
    assertThat(details.count()).isEqualTo(detailCount);
    assertThat(detailCount).isGreaterThanOrEqualTo(70);
    assertThat(mongoTemplate.indexOps(vn.motoshop.document.ProductDetails.class).getIndexInfo())
        .anySatisfy(
            index -> {
              assertThat(index.isUnique()).isTrue();
              assertThat(index.getIndexFields())
                  .anySatisfy(field -> assertThat(field.getKey()).isEqualTo("productId"));
            });
  }

  @Test
  void adminServiceCreateAndSoftDelete() throws Exception {
    ProductDto created =
        facade.save(
            null,
            request(
                "HTTP-HELMET",
                vn.motoshop.entity.ProductType.ACCESSORY,
                java.util.Map.of("size", "XL", "material", "ABS"),
                null));
    assertThat(created.specs()).containsEntry("size", "XL");
    assertThat(get("/api/products/" + created.id()).statusCode()).isEqualTo(200);
    facade.archive(created.id());
    assertThat(get("/api/products/" + created.id()).statusCode()).isEqualTo(404);
  }

  @Autowired vn.motoshop.service.ProductCoreService core;
  @Autowired vn.motoshop.service.ProductDetailsService detailWriter;

  @Test
  void mongoWriteHasNoSqlTransactionOrRowLock() {
    org.mockito.Mockito.doAnswer(
            invocation -> {
              assertThat(
                      org.springframework.transaction.support.TransactionSynchronizationManager
                          .isActualTransactionActive())
                  .isFalse();
              vn.motoshop.document.ProductDetails d = invocation.getArgument(0);
              try (Connection connection =
                  java.util.Objects.requireNonNull(jdbc.getDataSource()).getConnection()) {
                connection.setAutoCommit(false);
                try (Statement statement = connection.createStatement()) {
                  statement.execute("set local lock_timeout = '500ms'");
                  try (PreparedStatement query =
                      connection.prepareStatement(
                          "select status from product where id=? for update")) {
                    query.setLong(1, d.getProductId());
                    try (ResultSet rows = query.executeQuery()) {
                      assertThat(rows.next()).isTrue();
                      assertThat(rows.getString(1)).isEqualTo("DRAFT");
                    }
                  }
                } finally {
                  connection.rollback();
                }
              }
              // Fixture là document mới; ghi thật qua template để không gọi abstract method của spy
              // repository.
              return mongoTemplate.insert(d);
            })
        .when(details)
        .save(org.mockito.ArgumentMatchers.any());
    try {
      ProductDto result =
          facade.save(
              null,
              request(
                  "NO-SQL-LOCK",
                  vn.motoshop.entity.ProductType.ACCESSORY,
                  java.util.Map.of("size", "M"),
                  null));
      assertThat(result.status()).isEqualTo(vn.motoshop.entity.ProductStatus.ACTIVE);
    } finally {
      org.mockito.Mockito.reset(details);
    }
  }

  @Test
  void staleMongoWriterCannotOverwriteNewerDetailsOrActivate() {
    ProductDto initial =
        facade.save(
            null,
            request(
                "FENCED-WRITE",
                vn.motoshop.entity.ProductType.ACCESSORY,
                java.util.Map.of("size", "M"),
                null));
    ProductRequest olderRequest =
        request(
            "FENCED-WRITE",
            vn.motoshop.entity.ProductType.ACCESSORY,
            java.util.Map.of("size", "L"),
            initial.version());
    ProductCoreService.StagedProduct older = core.stage(initial.id(), olderRequest);
    ProductRequest newerRequest =
        request(
            "FENCED-WRITE",
            vn.motoshop.entity.ProductType.ACCESSORY,
            java.util.Map.of("size", "XL"),
            older.version());
    ProductCoreService.StagedProduct newer = core.stage(initial.id(), newerRequest);
    assertThat(newer.version()).isGreaterThan(older.version());
    detailWriter.write(newer, newerRequest);
    core.activate(newer);
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> detailWriter.write(older, olderRequest))
        .isInstanceOf(vn.motoshop.exception.ApiException.class);
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> core.activate(older))
        .isInstanceOf(vn.motoshop.exception.ApiException.class);
    assertThat(facade.get(initial.id().toString(), false).specs()).containsEntry("size", "XL");
  }

  @Test
  void existingMongoDocumentWithoutRevisionCanBeUpdated() {
    ProductDto seed =
        facade.save(
            null,
            request(
                "LEGACY-DETAIL",
                vn.motoshop.entity.ProductType.ACCESSORY,
                java.util.Map.of("size", "S"),
                null));
    mongoTemplate.updateFirst(
        org.springframework.data.mongodb.core.query.Query.query(
            org.springframework.data.mongodb.core.query.Criteria.where("productId").is(seed.id())),
        new org.springframework.data.mongodb.core.query.Update().unset("revision"),
        vn.motoshop.document.ProductDetails.class);
    ProductDto updated =
        facade.save(
            seed.id(),
            request(
                "LEGACY-DETAIL",
                vn.motoshop.entity.ProductType.ACCESSORY,
                java.util.Map.of("size", "L"),
                seed.version()));
    assertThat(updated.specs()).containsEntry("size", "L");
  }

  @Test
  void cloudTestsUseOwnedNamespacesAndCannotMutatePublicTables() {
    String schema = jdbc.queryForObject("select current_schema()", String.class);
    String role = jdbc.queryForObject("select current_user", String.class);
    assertThat(schema).startsWith("motoshop_test_").isNotEqualTo("public");
    assertThat(role).isEqualTo(schema);
    assertThat(mongoTemplate.getDb().getName()).isEqualTo(schema);
    assertThat(
            jdbc.queryForObject(
                "select has_schema_privilege(current_user,'public','CREATE')", Boolean.class))
        .isFalse();
    assertThat(
            jdbc.queryForObject(
                "select exists (select 1 from pg_tables where schemaname='public' and"
                    + " has_table_privilege(current_user,quote_ident(schemaname)||'.'||quote_ident(tablename),'INSERT,UPDATE,DELETE,TRUNCATE,REFERENCES,TRIGGER'))",
                Boolean.class))
        .isFalse();
  }
}
