package vn.motoshop.config;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mongodb.client.*;
import java.nio.file.*;
import org.bson.Document;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import vn.motoshop.mongo.ProductDetailsRepository;
import vn.motoshop.repository.*;
import vn.motoshop.service.*;

class StarterDataInitializerTest {
  @TempDir Path root;
  ProductRepository products = mock(ProductRepository.class);
  UserRepository users = mock(UserRepository.class);
  ProductFacade catalog = mock(ProductFacade.class);
  StoreBusinessService stock = mock(StoreBusinessService.class);
  MongoTemplate mongo = mock(MongoTemplate.class);
  JdbcTemplate sql = mock(JdbcTemplate.class);
  MongoCollection<Document> states = mock(MongoCollection.class);
  FindIterable<Document> found = mock(FindIterable.class);
  StarterDataInitializer initializer;
  StarterVectorInitializer starterVectors = mock(StarterVectorInitializer.class);
  ProductIndexer productIndexer = mock(ProductIndexer.class);
  String checksum;

  @BeforeEach
  void prepare() throws Exception {
    Files.createDirectories(root.resolve("data/starter"));
    Files.writeString(root.resolve("data/starter/catalog.json"), "[]");
    checksum = MediaService.hash("[]".getBytes(java.nio.charset.StandardCharsets.UTF_8));
    initializer =
        new StarterDataInitializer(
            products,
            users,
            mock(BrandRepository.class),
            mock(CategoryRepository.class),
            mock(ProductDetailsRepository.class),
            catalog,
            stock,
            mongo,
            sql,
            mock(PasswordEncoder.class),
            mock(OrderService.class),
            starterVectors,
            mock(StarterBusinessInitializer.class),
            productIndexer,
            mock(ReviewService.class),
            mock(OrderItemRepository.class),
            mock(vn.motoshop.mongo.ReviewRepository.class),
            mock(org.springframework.transaction.PlatformTransactionManager.class));
    ReflectionTestUtils.setField(initializer, "json", new ObjectMapper());
    ReflectionTestUtils.setField(initializer, "projectRoot", root.toString());
    when(mongo.getCollection("setup_state")).thenReturn(states);
    when(states.find(any(Document.class))).thenReturn(found);
  }

  @Test
  void neverClaimsOrChangesAnUnmarkedExistingDatabase() {
    when(products.count()).thenReturn(1L);
    assertThatThrownBy(() -> initializer.run(null))
        .hasMessageContaining("existing data was preserved");
    verify(states, never()).insertOne(any(Document.class));
    verifyNoInteractions(users, catalog, stock, sql);
  }

  @Test
  void completedSetupOnlyReportsAndDoesNotResetAccountsOrInventory() throws Exception {
    when(found.first()).thenReturn(new Document("checksum", checksum).append("status", "DONE"));
    when(products.count()).thenReturn(442L);
    when(sql.queryForObject("select count(*) from product_variant", Long.class)).thenReturn(1390L);
    when(sql.queryForObject(contains("stock_quantity<>"), eq(Long.class))).thenReturn(0L);
    initializer.run(null);
    JsonNode report =
        new ObjectMapper().readTree(root.resolve(".runtime/starter-ready.json").toFile());
    verify(starterVectors).restore(root);
    org.mockito.InOrder order = inOrder(productIndexer, starterVectors);
    order.verify(productIndexer).pauseForStarter();
    order.verify(starterVectors).restore(root);
    order.verify(productIndexer).resumeAfterStarter();
    assertThat(report.path("products").asInt()).isEqualTo(442);
    assertThat(report.path("stockDrifts").asInt()).isZero();
    verifyNoInteractions(users, catalog, stock);
    verify(states, never()).insertOne(any(Document.class));
  }

  @Test
  void interruptedSetupWithOrdersRefusesToChangeStock() {
    when(found.first()).thenReturn(new Document("checksum", checksum).append("status", "RUNNING"));
    when(sql.queryForObject("select count(*) from orders", Long.class)).thenReturn(1L);
    assertThatThrownBy(() -> initializer.run(null)).hasMessageContaining("refusing to reset stock");
    verifyNoInteractions(users, catalog, stock);
  }

  @Test
  void legacySellerBecomesAdminWithoutChangingIdOrPassword() {
    vn.motoshop.entity.User seller = new vn.motoshop.entity.User();
    seller.setId(41L);
    seller.setUsername("seller");
    seller.setEmail("seller@motoshop.example");
    seller.setRole("ROLE_ADMIN");
    seller.setEnabled(true);
    seller.setPasswordHash("existing-password-hash");
    when(users.findByUsernameIgnoreCase("admin")).thenReturn(java.util.Optional.empty());
    when(users.findByUsernameIgnoreCase("seller")).thenReturn(java.util.Optional.of(seller));
    when(users.save(seller)).thenReturn(seller);
    vn.motoshop.entity.User admin = ReflectionTestUtils.invokeMethod(initializer, "starterAdmin");
    assertThat(admin.getId()).isEqualTo(41L);
    assertThat(admin.getUsername()).isEqualTo("admin");
    assertThat(admin.getPasswordHash()).isEqualTo("existing-password-hash");
    assertThat(admin.getRole()).isEqualTo("ROLE_ADMIN");
  }

  @Test
  void legacyCatalogUpgradeOnlyAcceptsTheUnchangedProductBundle() throws Exception {
    Path bundle = Path.of("../data/starter/catalog.json");
    String legacy = "d4e1b99a7786f02ff0dc3427dbca9e92e46fc4d4cdaf48300074cc9fabf58329";
    assertThat((Boolean) ReflectionTestUtils.invokeMethod(initializer, "isLegacyCatalog", legacy, bundle)).isTrue();
    JsonNode changed = new ObjectMapper().readTree(bundle.toFile());
    ((com.fasterxml.jackson.databind.node.ObjectNode) changed.get(0)).put("price", 1);
    Path modified = root.resolve("changed.json");
    new ObjectMapper().writeValue(modified.toFile(), changed);
    assertThat((Boolean) ReflectionTestUtils.invokeMethod(initializer, "isLegacyCatalog", legacy, modified)).isFalse();
  }

  @Test
  void changedSeedBundleDoesNotOverwriteCompletedData() {
    when(found.first()).thenReturn(new Document("checksum", "different").append("status", "DONE"));
    assertThatThrownBy(() -> initializer.run(null)).hasMessageContaining("Starter catalog changed");
    verifyNoInteractions(products, users, catalog, stock, sql);
  }
}
