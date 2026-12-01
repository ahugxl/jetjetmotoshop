package vn.motoshop.config;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;

@Configuration
@ConditionalOnProperty(name = "app.vector.enabled", havingValue = "true")
public class VectorConfig {
  @Bean
  PgVectorStore vectorStore(
      JdbcTemplate jdbc,
      EmbeddingModel model,
      @Value("${spring.ai.vectorstore.pgvector.dimensions}") int dimensions,
      @Value("${spring.ai.vectorstore.pgvector.schema-name:public}") String schema) {
    Integer actual =
        jdbc.queryForObject(
            "select atttypmod from pg_attribute where attrelid='vector_store'::regclass and"
                + " attname='embedding'",
            Integer.class);
    if (actual == null || actual != dimensions)
      throw new IllegalStateException(
          "Số chiều vector_store không khớp cấu hình; cần migration/reindex");
    if (model.embed("Kiểm tra số chiều embedding tiếng Việt").length != dimensions)
      throw new IllegalStateException("EmbeddingModel không khớp số chiều vector_store");
    return PgVectorStore.builder(jdbc, model)
        .schemaName(schema)
        .dimensions(dimensions)
        .initializeSchema(false)
        .indexType(PgVectorStore.PgIndexType.HNSW)
        .distanceType(PgVectorStore.PgDistanceType.COSINE_DISTANCE)
        .build();
  }
}
