package vn.motoshop.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(properties = {
    "app.starter.enabled=true", "app.starter.admin-password=starter-admin-test-only",
    "app.starter.customer-password=starter-customer-test-only", "app.vector.enabled=false",
    "app.tracking.scheduling-enabled=false", "app.orders.outbox-delay=3600000",
    "app.security.jwt-secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="})
@ActiveProfiles("starter")
@CloudDatabaseTest
@org.springframework.test.annotation.DirtiesContext
class StarterCatalogIntegrationTest {
  @DynamicPropertySource
  static void database(DynamicPropertyRegistry registry) throws Exception {
    ExternalTestDatabases.configure(registry, StarterCatalogIntegrationTest.class);
    Path cache = Path.of("../.cache").toAbsolutePath().normalize();
    Files.createDirectories(cache);
    Path fixture = Files.createTempDirectory(cache, "starter-catalog-test-");
    Files.createDirectories(fixture.resolve("data/starter"));
    Files.copy(Path.of("../data/starter/catalog.json"), fixture.resolve("data/starter/catalog.json"));
    registry.add("app.project-root", fixture::toString);
  }

  @Autowired JdbcTemplate jdbc;
  @Autowired MongoTemplate mongo;
  @Autowired StarterDataInitializer initializer;

  @Test
  void starterLoadsOnV22WithoutOldDemoAndDoesNotDuplicateOnRestart() throws Exception {
    initializer.run(new DefaultApplicationArguments());
    assertThat(jdbc.queryForObject("select count(*) from users where username='admin' and role='ROLE_ADMIN'", Long.class)).isEqualTo(1);
    assertThat(jdbc.queryForObject("select count(*) from users where username='seller'", Long.class)).isZero();
    assertThat(jdbc.queryForObject("select count(*) from product", Long.class)).isEqualTo(442);
    assertThat(jdbc.queryForObject("select count(*) from product_variant", Long.class)).isEqualTo(1390);
    assertThat(jdbc.queryForObject("select count(*) from product where sku like 'DEMO-%'", Long.class)).isZero();
    assertThat(jdbc.queryForObject("select count(*) from users", Long.class)).isEqualTo(2);
    assertThat(jdbc.queryForObject(
        "select count(*) from product p where p.stock_quantity<>(select coalesce(sum(v.stock_quantity),0)"
            + " from product_variant v where v.product_id=p.id)", Long.class)).isZero();
    assertThat(mongo.getCollection("product_details").countDocuments()).isEqualTo(442);
    assertThat(mongo.collectionExists("articles")).isFalse();
    assertThat(mongo.getCollection("setup_state").find(new Document("_id", "starter-catalog-v1"))
        .first().getString("status")).isEqualTo("DONE");
    assertThat(jdbc.queryForObject(
        "select max(version::integer) from flyway_schema_history where success", Integer.class)).isEqualTo(22);
  }
}
