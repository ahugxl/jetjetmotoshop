package vn.motoshop.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;

/** Exercises the V8-to-V18 data bridge using only this run's manifest-owned test namespace. */
@CloudDatabaseTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@org.junit.jupiter.api.TestMethodOrder(org.junit.jupiter.api.MethodOrderer.OrderAnnotation.class)
class LegacyMigrationUpgradeTest {
  private final Map<String, Supplier<Object>> properties = new HashMap<>();
  private HikariDataSource dataSource;
  private JdbcTemplate jdbc;
  private String schema;
  private Long coloredProduct;
  private Long plainProduct;
  private Long oldRedLine;
  private Long oldBlueLine;
  private Long oldPlainLine;

  @BeforeAll
  void prepareLegacyDatabase() {
    DynamicPropertyRegistry registry =
        new DynamicPropertyRegistry() {
          @Override
          public void add(String name, Supplier<Object> supplier) {
            properties.put(name, supplier);
          }
        };
    ExternalTestDatabases.configure(registry, getClass());

    String jdbcUrl = property("spring.datasource.url");
    schema = schemaFrom(jdbcUrl);
    HikariConfig hikari = new HikariConfig();
    hikari.setJdbcUrl(jdbcUrl);
    hikari.setUsername(property("spring.datasource.username"));
    hikari.setPassword(property("spring.datasource.password"));
    hikari.setConnectionInitSql("SET ROLE \"" + schema + "\"");
    hikari.setMaximumPoolSize(2);
    dataSource = new HikariDataSource(hikari);
    jdbc = new JdbcTemplate(dataSource);

    migrate("8");
    createLegacyRows();
    migrate("9");
    assertThat(legacyBucketStock(coloredProduct)).isEqualTo(8);
    allocateKnownLegacyStock();
    migrate("18");
  }

  @AfterAll
  void closeDataSource() {
    if (dataSource != null) dataSource.close();
  }

  @Test
  @org.junit.jupiter.api.Order(1)
  void upgradesLegacyOrdersAndInventoryWithoutGuessingOrDuplicatingStock() {
    assertThat(
            jdbc.queryForObject(
                "select max(version::integer) from flyway_schema_history where success",
                Integer.class))
        .isEqualTo(18);

    List<VariantRow> coloredVariants =
        jdbc.query(
            "select color_code,stock_quantity,active from product_variant where product_id=?",
            (rows, rowNumber) ->
                new VariantRow(
                    rows.getString("color_code"),
                    rows.getInt("stock_quantity"),
                    rows.getBoolean("active")),
            coloredProduct);
    assertThat(coloredVariants)
        .containsExactlyInAnyOrder(
            new VariantRow(null, 0, false),
            new VariantRow("red", 5, true),
            new VariantRow("black", 3, true),
            new VariantRow("blue", 0, false));

    assertThat(
            jdbc.queryForObject(
                "select stock_quantity from product where id=?", Integer.class, coloredProduct))
        .isEqualTo(8);
    assertThat(
            jdbc.queryForObject(
                "select sum(stock_quantity) from product_variant where product_id=? and active",
                Integer.class,
                coloredProduct))
        .isEqualTo(8);

    assertThat(orderLineColor(oldRedLine)).isEqualTo("red");
    assertThat(orderLineColor(oldBlueLine)).isEqualTo("blue");
    assertThat(orderLineSnapshotColorName(oldRedLine)).isEqualTo("Đỏ");
    assertThat(orderLineSnapshotColorName(oldBlueLine)).isEqualTo("Xanh");
    assertThat(orderLineVariantStock(oldRedLine)).isEqualTo(5);
    assertThat(orderLineVariantActive(oldBlueLine)).isFalse();
    assertThat(orderLineVariantStock(oldBlueLine)).isZero();

    assertThat(
            jdbc.queryForObject(
                "select color_code from product_variant where product_id=? and active",
                String.class,
                plainProduct))
        .isNull();
    assertThat(orderLineVariantStock(oldPlainLine)).isEqualTo(4);

    assertThat(rlsEnabled("product_color_stock")).isTrue();
    assertThat(rlsEnabled("product_variant")).isTrue();
    assertThat(rlsEnabled("payment")).isTrue();
    assertThat(rlsEnabled("media_asset")).isTrue();
  }

  @Test
  @org.junit.jupiter.api.Order(2)
  void upgradesV18ToV22PreservingMoneyAndConvertingLegacyStaff() {
    Long orderId = jdbc.queryForObject(
        "select order_id from order_item where id=?", Long.class, oldRedLine);
    Long userId = jdbc.queryForObject("select user_id from orders where id=?", Long.class, orderId);
    Long paymentId = jdbc.queryForObject(
        "insert into payment(order_id,amount,method,receipt_key,collected_by_id,collected_at)"
            + " values (?,1,'CASH','migration-cash-test',?,now()) returning id", Long.class, orderId, userId);
    Long staffId = jdbc.queryForObject("insert into users(username,email,password_hash,full_name,role,enabled) values ('legacy-staff','legacy-staff@example.test','preserved-hash','Legacy staff','ROLE_SELLER',false) returning id", Long.class);
    jdbc.update("insert into refresh_token(user_id,token_hash,expires_at) values (?,repeat('a',64),now()+interval '1 day')", staffId);
    migrate(null);
    assertThat(jdbc.queryForObject("select role from users where id=?", String.class, staffId)).isEqualTo("ROLE_ADMIN");
    assertThat(jdbc.queryForObject("select password_hash from users where id=?", String.class, staffId)).isEqualTo("preserved-hash");
    assertThat(jdbc.queryForObject("select enabled from users where id=?", Boolean.class, staffId)).isFalse();
    assertThat(jdbc.queryForObject("select credentials_changed_at is not null from users where id=?", Boolean.class, staffId)).isTrue();
    assertThat(jdbc.queryForObject("select count(*) from refresh_token where user_id=?", Long.class, staffId)).isZero();
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update("update users set role='ROLE_SELLER' where id=?", staffId)).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    assertThat(jdbc.queryForObject(
        "select max(version::integer) from flyway_schema_history where success", Integer.class))
        .isEqualTo(22);
    assertThat(jdbc.queryForObject(
        "select cash_received from orders where id=?", java.math.BigDecimal.class, orderId))
        .isEqualByComparingTo("1");
    assertThat(jdbc.queryForObject(
        "select count(*) from retired_feature_data where source_table='payment' and source_key=?"
            + " and (payload->>'amount')::numeric=1", Integer.class, paymentId.toString())).isEqualTo(1);
    assertThat(jdbc.queryForObject(
        "select count(*) from information_schema.tables where table_schema=?"
            + " and table_name in ('payment','supplier','service_job','appointment','media_asset')",
        Integer.class, schema)).isZero();
    assertThat(jdbc.queryForObject(
        "select sum(stock_quantity) from product_variant where product_id=? and active",
        Integer.class, coloredProduct)).isEqualTo(8);
    assertThat(rlsEnabled("retired_feature_data")).isTrue();
  }

  private void migrate(String target) {
    FluentConfiguration configuration =
        Flyway.configure()
            .dataSource(dataSource)
            .locations("classpath:db/migration")
            .schemas(schema)
            .defaultSchema(schema)
            .initSql("SET ROLE \"" + schema + "\"")
            .placeholders(Map.of("vectorDimensions", "1024"));
    if (target != null) configuration.target(target);
    configuration.load().migrate();
  }

  private void createLegacyRows() {
    String suffix = Long.toString(System.nanoTime());
    Long brand =
        jdbc.queryForObject(
            "insert into brand(name,slug) values (?,?) returning id",
            Long.class,
            "Migration brand " + suffix,
            "migration-brand-" + suffix);
    Long category =
        jdbc.queryForObject(
            "insert into category(name,slug) values (?,?) returning id",
            Long.class,
            "Migration category " + suffix,
            "migration-category-" + suffix);
    coloredProduct = product("MIG-COLOR-" + suffix, brand, category, 8);
    plainProduct = product("MIG-PLAIN-" + suffix, brand, category, 4);

    Long customer =
        jdbc.queryForObject(
            "insert into users(username,email,password_hash,full_name,role,enabled)"
                + " values (?,?,?,'Migration fixture','ROLE_CUSTOMER',true) returning id",
            Long.class,
            "migration-" + suffix,
            "migration-" + suffix + "@example.test",
            "not-a-login-password");
    Long orderId =
        jdbc.queryForObject(
            "insert into orders(user_id,order_type,status,payment_method,customer_name,phone,address,total_amount)"
                + " values (?,'RETAIL','NEW','COD','Legacy customer','0900000000','Test address',300) returning id",
            Long.class,
            customer);
    oldRedLine = orderLine(orderId, coloredProduct, "red", "Đỏ");
    oldBlueLine = orderLine(orderId, coloredProduct, "blue", "Xanh");
    oldPlainLine = orderLine(orderId, plainProduct, null, null);
  }

  private Long product(String sku, Long brand, Long category, int quantity) {
    return jdbc.queryForObject(
        "insert into product(sku,name,slug,product_type,brand_id,category_id,price,stock_quantity,status)"
            + " values (?,? ,?,'ACCESSORY',?,?,100000,?,'ACTIVE') returning id",
        Long.class,
        sku,
        sku,
        sku.toLowerCase(java.util.Locale.ROOT),
        brand,
        category,
        quantity);
  }

  private Long orderLine(Long order, Long product, String colorCode, String colorName) {
    return jdbc.queryForObject(
        "insert into order_item(order_id,product_id,product_name_snapshot,unit_price,quantity,color_code,color_name)"
            + " values (?,?,?,100000,1,?,?) returning id",
        Long.class,
        order,
        product,
        "Legacy product " + product,
        colorCode,
        colorName);
  }

  private void allocateKnownLegacyStock() {
    jdbc.update(
        "update product_color_stock set stock_quantity=0,active=false where product_id=? and color_code=''",
        coloredProduct);
    jdbc.update(
        "insert into product_color_stock(product_id,color_code,stock_quantity,active) values"
            + " (?, 'red',5,true),(?, 'black',3,true)",
        coloredProduct,
        coloredProduct);
  }

  private String orderLineColor(Long lineId) {
    return jdbc.queryForObject(
        "select v.color_code from order_item i join product_variant v on v.id=i.variant_id where i.id=?",
        String.class,
        lineId);
  }

  private String orderLineSnapshotColorName(Long lineId) {
    return jdbc.queryForObject(
        "select color_name from order_item where id=?", String.class, lineId);
  }

  private int legacyBucketStock(Long productId) {
    return jdbc.queryForObject(
        "select stock_quantity from product_color_stock where product_id=? and color_code=''",
        Integer.class,
        productId);
  }

  private int orderLineVariantStock(Long lineId) {
    return jdbc.queryForObject(
        "select v.stock_quantity from order_item i join product_variant v on v.id=i.variant_id where i.id=?",
        Integer.class,
        lineId);
  }

  private boolean orderLineVariantActive(Long lineId) {
    return jdbc.queryForObject(
        "select v.active from order_item i join product_variant v on v.id=i.variant_id where i.id=?",
        Boolean.class,
        lineId);
  }

  private boolean rlsEnabled(String table) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select c.relrowsecurity from pg_class c join pg_namespace n on n.oid=c.relnamespace"
                + " where n.nspname=? and c.relname=?",
            Boolean.class,
            schema,
            table));
  }

  private String property(String name) {
    return Objects.requireNonNull(properties.get(name), "Missing test property " + name)
        .get()
        .toString();
  }

  private static String schemaFrom(String jdbcUrl) {
    for (String parameter : jdbcUrl.substring(jdbcUrl.indexOf('?') + 1).split("&")) {
      if (parameter.startsWith("currentSchema="))
        return parameter.substring("currentSchema=".length()).split(",", 2)[0];
    }
    throw new IllegalArgumentException("Test JDBC URL does not pin currentSchema");
  }

  private record VariantRow(String colorCode, int stockQuantity, boolean active) {}
}
