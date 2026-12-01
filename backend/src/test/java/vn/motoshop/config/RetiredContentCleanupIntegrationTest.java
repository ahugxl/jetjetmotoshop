package vn.motoshop.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(properties = {
    "app.vector.enabled=false", "app.tracking.scheduling-enabled=false",
    "app.orders.outbox-delay=3600000",
    "app.security.jwt-secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="})
@ActiveProfiles("test")
@CloudDatabaseTest
@org.springframework.test.annotation.DirtiesContext
class RetiredContentCleanupIntegrationTest {
  @DynamicPropertySource
  static void database(DynamicPropertyRegistry registry) {
    ExternalTestDatabases.configure(registry, RetiredContentCleanupIntegrationTest.class);
  }

  @Autowired MongoTemplate mongo;
  @Autowired ApplicationContext context;

  @Test
  void cleanupRequiresOptInAndArchivesLegacyFieldsBeforeRemovingThem() {
    assertThat(context.getBeansOfType(RetiredContentCleanup.class)).isEmpty();
    mongo.getCollection("articles").insertOne(new Document("_id", "legacy-article")
        .append("content", "Legacy content"));
    mongo.getCollection("product_details").insertOne(new Document("_id", "legacy-product")
        .append("source", new Document("name", "Legacy source"))
        .append("compatibleModels", List.of(1L))
        .append("fitments", List.of(new Document("vehicleId", 2L))));
    mongo.getCollection("reviews").insertOne(new Document("_id", "legacy-review")
        .append("adminReply", "Latest reply").append("replyHistory", List.of("Old reply")));
    RetiredContentCleanup cleanup = new RetiredContentCleanup(mongo);
    cleanup.run(new DefaultApplicationArguments());
    cleanup.run(new DefaultApplicationArguments());
    assertThat(mongo.collectionExists("articles")).isFalse();
    assertThat(mongo.getCollection("retired_articles").countDocuments()).isEqualTo(1);
    Document product = mongo.getCollection("product_details").find().first();
    assertThat(product).doesNotContainKeys("source", "fitments");
    assertThat(product.getList("compatibleModels", Long.class)).containsExactly(1L, 2L);
    Document review = mongo.getCollection("reviews").find().first();
    assertThat(review).containsEntry("adminReply", "Latest reply").doesNotContainKey("replyHistory");
    assertThat(mongo.getCollection("retired_feature_data").countDocuments()).isEqualTo(2);
  }
}
