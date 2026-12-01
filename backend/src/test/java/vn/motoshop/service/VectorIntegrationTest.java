package vn.motoshop.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.*;
import java.util.List;
import org.junit.jupiter.api.*;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.*;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.context.annotation.*;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import vn.motoshop.document.ProductDetails;
import vn.motoshop.document.TrackingState;
import vn.motoshop.document.UserEvent;
import vn.motoshop.document.UserProfile;
import vn.motoshop.dto.PageResponse;
import vn.motoshop.dto.ProductDto;
import vn.motoshop.dto.ProductRequest;
import vn.motoshop.entity.Product;
import vn.motoshop.entity.ProductType;
import vn.motoshop.entity.User;
import vn.motoshop.mongo.ProductDetailsRepository;
import vn.motoshop.repository.ProductRepository;
import vn.motoshop.security.ShopPrincipal;

@org.springframework.test.annotation.DirtiesContext(
    classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest
@ActiveProfiles("dev")
@vn.motoshop.config.CloudDatabaseTest
@Import(VectorIntegrationTest.FakeConfig.class)
class VectorIntegrationTest {
  @DynamicPropertySource
  static void config(DynamicPropertyRegistry r) {
    vn.motoshop.config.ExternalTestDatabases.configure(r, VectorIntegrationTest.class);
    r.add("spring.ai.model.embedding", () -> "none");
    r.add("app.vector.enabled", () -> false);
    r.add(
        "app.security.jwt-secret",
        () ->
            Base64.getEncoder()
                .encodeToString(
                    UUID.randomUUID()
                        .toString()
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    r.add("app.security.seed-demo-users", () -> false);
    r.add("app.tracking.seed-demo-events", () -> false);
    r.add("app.tracking.scheduling-enabled", () -> false);
    r.add("app.vector.enabled", () -> true);
    r.add("app.vector.initialize-on-startup", () -> false);
    r.add("spring.ai.model.embedding.text", () -> "none");
    r.add("spring.ai.vectorstore.pgvector.dimensions", () -> 1024);
  }

  @Autowired ProductIndexer indexer;
  @Autowired SemanticSearchService search;
  @Autowired RecommendationService recommendations;
  @Autowired ProductFacade facade;
  @Autowired ProductRepository products;
  @Autowired ProductDetailsRepository details;
  @Autowired JdbcTemplate jdbc;
  @Autowired MongoTemplate db;

  @BeforeEach
  void clearVectors() {
    jdbc.update("delete from vector_store");
    org.springframework.security.core.context.SecurityContextHolder.clearContext();
  }

  @AfterEach
  void clearSecurity() {
    org.springframework.security.core.context.SecurityContextHolder.clearContext();
  }

  

  @Test
  void compatibleModelFilterIsAppliedBeforePagination() {
    ProductDetails d = details.findByProductId(21L).orElseThrow();
    List<Long> previous = d.getCompatibleModels();
    d.setCompatibleModels(List.of(1L));
    details.save(d);
    try {
      PageResponse<ProductDto> page =
          facade.list(ProductType.ACCESSORY, null, null, null, null, "Mũ", 0, 1, "name", false, 1L);
      assertThat(page.content()).hasSize(1);
      assertThat(page.content().getFirst().compatibleModels()).contains(1L);
      assertThat(
              facade
                  .list(
                      ProductType.ACCESSORY,
                      null,
                      null,
                      null,
                      null,
                      null,
                      0,
                      12,
                      "name",
                      false,
                      999999L)
                  .content())
          .isEmpty();
    } finally {
      d.setCompatibleModels(previous);
      details.save(d);
    }
  }

  @Test
  void paraphraseSearchUsesPgvectorAndMetadataSqlFilters() {
    Product helmet = products.findById(21L).orElseThrow();
    ProductDetails d = details.findByProductId(21L).orElseThrow();
    d.setDescription("Bảo vệ đầu khi trời ẩm ướt, chống nước và giữ tầm nhìn rõ");
    details.save(d);
    indexer.index(21L);
    indexer.index(1L);
    List<SemanticSearchService.Hit> hits =
        search.search("mũ bảo hiểm đi mưa", ProductType.ACCESSORY, null);
    assertThat(hits).extracting(h -> h.product().id()).contains(21L);
    assertThat(hits.getFirst().mode()).isEqualTo("semantic");
    jdbc.update("update product set stock_quantity=0 where id=21");
    assertThat(search.search("mũ bảo hiểm đi mưa", ProductType.ACCESSORY, null)).isEmpty();
    jdbc.update("update product set stock_quantity=30 where id=21");
  }

  @Test
  void studentFuelQueryFindsVehicleAndSqlPriceWinsStaleMetadata() {
    indexer.index(1L);
    List<SemanticSearchService.Hit> hits =
        search.search("xe tiết kiệm xăng cho sinh viên", ProductType.MOTORBIKE, null);
    assertThat(hits).extracting(h -> h.product().id()).contains(1L);
    jdbc.update("update product set price=10000000 where id=1");
    assertThat(
            search.search(
                "xe tiết kiệm xăng cho sinh viên",
                ProductType.MOTORBIKE,
                new java.math.BigDecimal("15000000")))
        .anySatisfy(
            h -> {
              assertThat(h.product().id()).isEqualTo(1L);
              assertThat(h.product().price()).isEqualByComparingTo("10000000");
            });
    jdbc.update("update product set price=29000000 where id=1");
  }

  @Test
  @org.springframework.security.test.context.support.WithMockUser(roles = "ADMIN")
  void changedDescriptionUpsertsSameDocumentAfterCommit() {
    org.springframework.security.core.context.SecurityContextHolder.getContext()
        .setAuthentication(
            new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                "test-seller",
                null,
                List.of(
                    new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "ROLE_ADMIN"))));
    ProductDto original = facade.get("1", true);
    ProductRequest request =
        new ProductRequest(
            original.sku(),
            original.name(),
            original.slug(),
            original.type(),
            original.brand().id(),
            original.category().id(),
            original.price(),
            original.stockQuantity(),
            original.thumbnailUrl(),
            original.version(),
            "Mô tả mới tiết kiệm nhiên liệu dành cho sinh viên",
            Map.of("engineCc", "110"),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            null,
            null);
    indexer.index(1L);
    facade.save(1L, request);
    assertThat(
            jdbc.queryForObject(
                "select count(*) from vector_store where id=?::uuid",
                Integer.class,
                DocumentIds.of("product-1")))
        .isEqualTo(1);
    assertThat(
            jdbc.queryForObject(
                "select content from vector_store where id=?::uuid",
                String.class,
                DocumentIds.of("product-1")))
        .contains("Mô tả mới");
  }

  

  @Test
  void coldStartReceivesTrendingAndNoOutOfStock() {
    for (int i = 0; i < 4; i++) {
      UserEvent e = new UserEvent();
      e.setId(UUID.randomUUID().toString());
      e.setEventType(vn.motoshop.entity.EventType.PRODUCT_VIEW);
      e.setTs(java.time.Instant.now());
      e.setProductId(21L);
      db.insert(e);
    }
    List<RecommendationService.Item> result = recommendations.recommend("home", null, 5);
    assertThat(result.getFirst().product().id()).isEqualTo(21L);
    assertThat(result.getFirst().reason()).contains("7 ngày");
    assertThat(result).allSatisfy(i -> assertThat(i.product().stockQuantity()).isPositive());
  }

  @Test
  void distinctProfilesProduceDistinctRecommendations() {
    indexer.index(1L);
    indexer.index(2L);
    Long a = 501L, b = 502L;
    for (long id : List.of(a, b)) {
      TrackingState state = new TrackingState();
      state.setId(Long.toString(id));
      state.setUserId(id);
      state.setConsent(true);
      db.save(state);
      UserProfile p = new UserProfile();
      p.setId(Long.toString(id));
      p.setUserId(id);
      p.setComputedAt(java.time.Instant.now());
      p.setBrandScores(Map.of(id == a ? "1" : "2", 10.0));
      p.setCategoryScores(Map.of("2", 10.0));
      p.setRecentProductIds(List.of(id == a ? 1L : 2L));
      db.save(p);
    }
    List<RecommendationService.Item> first =
        asUser(a, () -> recommendations.recommend("home", null, 1));
    List<RecommendationService.Item> second =
        asUser(b, () -> recommendations.recommend("home", null, 1));
    assertThat(first.getFirst().product().id()).isNotEqualTo(second.getFirst().product().id());
  }

  private <T> T asUser(Long id, java.util.function.Supplier<T> action) {
    User u = new User();
    u.setId(id);
    u.setUsername("vector-test");
    u.setPasswordHash("test");
    u.setEnabled(true);
    u.setRole("ROLE_CUSTOMER");
    ShopPrincipal p = new ShopPrincipal(u);
    org.springframework.security.core.context.SecurityContextHolder.getContext()
        .setAuthentication(
            new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                p, null, p.getAuthorities()));
    try {
      return action.get();
    } finally {
      org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }
  }

  // Embedding fixture chỉ kiểm pipeline/pgvector, không chứng minh model thật hiểu tiếng Việt.
  @TestConfiguration(proxyBeanMethods = false)
  static class FakeConfig {
    @Bean
    @Primary
    EmbeddingModel embeddingModel() {
      EmbeddingModel model = mock(EmbeddingModel.class);
      when(model.dimensions()).thenReturn(1024);
      when(model.embed(anyString())).thenAnswer(i -> vector(i.getArgument(0)));
      when(model.embed(
              anyList(),
              any(EmbeddingOptions.class),
              any(org.springframework.ai.embedding.BatchingStrategy.class)))
          .thenAnswer(
              i -> {
                List<Document> docs = i.getArgument(0);
                return docs.stream().map(d -> vector(d.getText())).toList();
              });
      return model;
    }

    static float[] vector(String text) {
      float[] v = new float[1024];
      String t = text.toLowerCase(Locale.ROOT);
      if (t.contains("ẩm ướt") || t.contains("mưa") || t.contains("mũ")) {
        v[0] = 1;
      } else {
        v[1] = 1;
      }
      return v;
    }
  }
}
