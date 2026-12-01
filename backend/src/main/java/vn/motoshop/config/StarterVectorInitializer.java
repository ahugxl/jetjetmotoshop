package vn.motoshop.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import vn.motoshop.service.DocumentIds;
import vn.motoshop.service.MediaService;

/** Restores the trusted starter snapshot, without calling an embedding provider. */
@Component
@Profile("starter")
@ConditionalOnProperty(name = "app.starter.enabled", havingValue = "true")
public class StarterVectorInitializer {
  private static final Logger log = LoggerFactory.getLogger(StarterVectorInitializer.class);
  private final JdbcTemplate sql;
  private final TransactionTemplate transaction;
  private final int dimensions;
  private final String embeddingModel;

  public StarterVectorInitializer(
      JdbcTemplate sql,
      PlatformTransactionManager transactionManager,
      @Value("${spring.ai.vectorstore.pgvector.dimensions:768}") int dimensions,
      @Value("${spring.ai.google.genai.embedding.text.model:gemini-embedding-001}")
          String embeddingModel) {
    this.sql = sql;
    this.transaction = new TransactionTemplate(transactionManager);
    this.dimensions = dimensions;
    this.embeddingModel = embeddingModel;
  }

  public void restore(Path projectRoot) {
    Path snapshot = projectRoot.resolve("data/starter/vector_store.sql");
    if (!Files.isRegularFile(snapshot)) {
      log.info("Starter vector: không có file sao lưu, bỏ qua");
      return;
    }
    transaction.executeWithoutResult(status -> {
      // The same connection/search_path is used for locking, inserts and validation.
      sql.execute("LOCK TABLE vector_store IN ACCESS EXCLUSIVE MODE");
      Long existing = sql.queryForObject("select count(*) from vector_store", Long.class);
      if (existing != null && existing > 0) {
        log.info("Starter vector: đã có {} mục, giữ nguyên và bỏ qua sao lưu", existing);
        return;
      }
      Properties manifest = readManifest(projectRoot.resolve("data/starter/vector-store.properties"));
      verifyHash(snapshot, manifest.getProperty("sql-sha256"));
      verifyHash(projectRoot.resolve("data/starter/catalog.json"), manifest.getProperty("catalog-sha256"));
      int snapshotDimensions = Integer.parseInt(manifest.getProperty("dimensions"));
      int expectedRows = Integer.parseInt(manifest.getProperty("rows"));
      Integer tableDimensions = sql.queryForObject(
          "select atttypmod from pg_attribute where attrelid='vector_store'::regclass"
              + " and attname='embedding'", Integer.class);
      if (expectedRows < 1 || snapshotDimensions != dimensions
          || tableDimensions == null || tableDimensions != dimensions
          || !embeddingModel.equals(manifest.getProperty("embedding-model")))
        throw new IllegalStateException("Starter vector không khớp model hoặc số chiều cấu hình");
      log.info("Starter vector: bắt đầu nạp {} mục đã sao lưu, không gọi Gemini", expectedRows);
      sql.execute((ConnectionCallback<Void>) connection -> {
        ScriptUtils.executeSqlScript(connection,
            new EncodedResource(new FileSystemResource(snapshot), StandardCharsets.UTF_8));
        return null;
      });
      Long restored = sql.queryForObject("select count(*) from vector_store", Long.class);
      Long mismatched = sql.queryForObject(
          "select count(*) from vector_store v left join product p"
              + " on p.id::text=v.metadata->>'productId'"
              + " where p.id is null or v.metadata->>'type' is distinct from 'PRODUCT'"
              + " or v.metadata->>'brandId' is distinct from p.brand_id::text"
              + " or v.metadata->>'categoryId' is distinct from p.category_id::text"
              + " or v.metadata->>'productType' is distinct from p.product_type"
              + " or v.metadata->>'status' is distinct from p.status"
              + " or left(v.content,length(p.name)+3) is distinct from p.name || ' — '",
          Long.class);
      if (restored == null || restored != expectedRows || mismatched == null || mismatched != 0)
        throw new IllegalStateException("Starter vector không khớp danh mục/ID sản phẩm; hủy lần nạp");
      for (Map<String, Object> row : sql.queryForList(
          "select id::text as id,metadata->>'productId' as product_id from vector_store")) {
        if (!DocumentIds.of("product-" + row.get("product_id")).equals(row.get("id")))
          throw new IllegalStateException("Starter vector có document ID không hợp lệ; hủy lần nạp");
      }
      log.info("Starter vector: nạp thành công {} mục đã sao lưu", restored);
    });
  }

  private Properties readManifest(Path file) {
    Properties manifest = new Properties();
    try (InputStream input = Files.newInputStream(file)) {
      manifest.load(input);
      return manifest;
    } catch (IOException exception) {
      throw new IllegalStateException("Không đọc được manifest của starter vector", exception);
    }
  }

  private void verifyHash(Path file, String expectedHash) {
    try {
      if (expectedHash == null || !expectedHash.equals(MediaService.hash(
          Files.readString(file, StandardCharsets.UTF_8).replace("\r\n", "\n")
              .getBytes(StandardCharsets.UTF_8))))
        throw new IllegalStateException("File starter vector/catalog thay đổi; cần xuất lại bộ sao lưu tương ứng");
    } catch (IOException exception) {
      throw new IllegalStateException("Không đọc được file starter vector/catalog", exception);
    }
  }
}
