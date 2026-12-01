package vn.motoshop.config;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.context.annotation.*;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import vn.motoshop.service.OutboxWorker;

@CloudDatabaseTest
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"local", "starter"})
@Import(StarterFullVectorIntegrationTest.FakeEmbedding.class)
@org.springframework.test.annotation.DirtiesContext
class StarterFullVectorIntegrationTest {
  @DynamicPropertySource
  static void settings(DynamicPropertyRegistry registry) throws Exception {
    ExternalTestDatabases.configure(registry, StarterFullVectorIntegrationTest.class);
    Path root = Files.createTempDirectory("motoshop-starter-full-");
    Path data = Files.createDirectories(root.resolve("data/starter"));
    for (String file : List.of("catalog.json", "media-urls.json", "vector_store.sql", "vector-store.properties"))
      Files.copy(Path.of("../data/starter", file), data.resolve(file));
    registry.add("app.project-root", () -> root.toString());
    registry.add("spring.flyway.placeholders.vectorDimensions", () -> 768);
    registry.add("spring.ai.vectorstore.pgvector.dimensions", () -> 768);
    registry.add("app.vector.enabled", () -> true);
    registry.add("app.vector.initialize-on-startup", () -> false);
    registry.add("app.starter.enabled", () -> true);
    registry.add("app.starter.admin-password", () -> "StarterAdmin123!");
    registry.add("app.starter.customer-password", () -> "StarterCustomer123!");
    registry.add("app.security.jwt-secret", () -> Base64.getEncoder().encodeToString(new byte[48]));
    registry.add("app.tracking.scheduling-enabled", () -> false);
    registry.add("app.orders.outbox-delay", () -> 100);
  }

  @Autowired JdbcTemplate sql;
  @Autowired MongoTemplate mongo;
  @Autowired EmbeddingModel embedding;
  @Autowired OutboxWorker outbox;

  @Test
  void freshCloneLoadsFullCatalogAndSavedVectorsWithoutReembeddingProducts() {
    assertThat(sql.queryForObject("select count(*) from product", Long.class)).isEqualTo(442L);
    assertThat(sql.queryForObject("select count(*) from product_variant", Long.class)).isEqualTo(1390L);
    assertThat(sql.queryForObject("select count(*) from vector_store", Long.class)).isEqualTo(442L);
    assertThat(sql.queryForObject("select count(*) from orders where status='DONE' and cash_received=total_amount", Long.class))
        .isEqualTo(13L);
    assertThat(mongo.getCollection("reviews").countDocuments()).isEqualTo(390L);
    for (int attempt = 0; attempt < 200; attempt++) {
      if (sql.queryForObject("select count(*) from outbox_event where type='PRODUCT_CHANGED' and completed_at is null",
          Long.class) == 0) break;
      outbox.process();
    }
    assertThat(sql.queryForObject("select count(*) from outbox_event where type='PRODUCT_CHANGED' and completed_at is null",
        Long.class)).isZero();
    verify(embedding, times(1)).embed(anyString());
    verify(embedding, never()).embed(anyList(), any(EmbeddingOptions.class), any(BatchingStrategy.class));
    assertThat(sql.queryForObject("select count(*) from product p where p.stock_quantity<>(select coalesce(sum(v.stock_quantity),0) from product_variant v where v.product_id=p.id)",
        Long.class)).isZero();
  }

  @TestConfiguration(proxyBeanMethods = false)
  static class FakeEmbedding {
    @Bean @Primary
    EmbeddingModel embedding() {
      EmbeddingModel model = mock(EmbeddingModel.class);
      when(model.dimensions()).thenReturn(768);
      when(model.embed(anyString())).thenAnswer(invocation -> vector());
      when(model.embed(anyList(), any(EmbeddingOptions.class), any(BatchingStrategy.class)))
          .thenAnswer(invocation -> {
            List<Document> documents = invocation.getArgument(0);
            List<float[]> result = new ArrayList<>();
            for (Document ignored : documents) result.add(vector());
            return result;
          });
      return model;
    }

    private static float[] vector() {
      float[] vector = new float[768];
      vector[0] = 1;
      return vector;
    }
  }
}
