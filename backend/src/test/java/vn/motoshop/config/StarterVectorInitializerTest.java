package vn.motoshop.config;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;
import vn.motoshop.service.DocumentIds;
import vn.motoshop.service.MediaService;

class StarterVectorInitializerTest {
  @TempDir Path root;
  private final JdbcTemplate sql = mock(JdbcTemplate.class);
  private final PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
  private final TransactionStatus status = new SimpleTransactionStatus();
  private final Statement statement = mock(Statement.class);
  private StarterVectorInitializer initializer;

  @BeforeEach
  void prepare() throws Exception {
    initializer = new StarterVectorInitializer(sql, manager, 768, "gemini-embedding-001");
    when(manager.getTransaction(any())).thenReturn(status);
    when(sql.queryForObject("select count(*) from vector_store", Long.class)).thenReturn(0L, 1L);
    when(sql.queryForObject(contains("atttypmod"), eq(Integer.class))).thenReturn(768);
    when(sql.queryForObject(startsWith("select count(*) from vector_store v"), eq(Long.class)))
        .thenReturn(0L);
    when(sql.queryForList(startsWith("select id::text"))).thenReturn(
        List.of(Map.of("id", DocumentIds.of("product-1"), "product_id", "1")));
    Connection connection = mock(Connection.class);
    when(connection.createStatement()).thenReturn(statement);
    when(statement.execute(anyString())).thenReturn(false);
    when(statement.getUpdateCount()).thenReturn(-1);
    when(sql.execute(any(ConnectionCallback.class))).thenAnswer(invocation -> {
      ConnectionCallback<?> callback = invocation.getArgument(0);
      return callback.doInConnection(connection);
    });
  }

  private void fixture(String model, int dimensions) throws Exception {
    Path directory = root.resolve("data/starter");
    Files.createDirectories(directory);
    Files.writeString(directory.resolve("catalog.json"), "[]", StandardCharsets.UTF_8);
    String insert = "INSERT INTO vector_store (id, content, metadata, embedding) VALUES ('"
        + DocumentIds.of("product-1") + "', 'Tên có dấu; khách ''A''', '{}', '[0,1]');\n";
    Files.writeString(directory.resolve("vector_store.sql"), insert, StandardCharsets.UTF_8);
    Files.writeString(directory.resolve("vector-store.properties"),
        "rows=1\ndimensions=" + dimensions + "\nembedding-model=" + model
            + "\nsql-sha256=" + MediaService.hash(insert.getBytes(StandardCharsets.UTF_8))
            + "\ncatalog-sha256=" + MediaService.hash("[]".getBytes(StandardCharsets.UTF_8)) + "\n");
  }

  @Test
  void absentBackupDoesNothing() {
    initializer.restore(root);
    verifyNoInteractions(sql, manager);
  }

  @Test
  void existingVectorsAreNeverOverwrittenEvenWithoutManifest() throws Exception {
    Files.createDirectories(root.resolve("data/starter"));
    Files.writeString(root.resolve("data/starter/vector_store.sql"), "not executed");
    when(sql.queryForObject("select count(*) from vector_store", Long.class)).thenReturn(7L);
    initializer.restore(root);
    verify(sql, never()).execute(any(ConnectionCallback.class));
    verify(manager).commit(status);
  }

  @Test
  void importsUtf8AndQuotedSemicolonInOneTransaction() throws Exception {
    fixture("gemini-embedding-001", 768);
    initializer.restore(root);
    verify(statement).execute(contains("Tên có dấu; khách ''A''"));
    verify(statement, times(1)).execute(anyString());
    verify(manager).commit(status);
    verify(manager, never()).rollback(any());
  }

  @Test
  void changedSqlIsRejectedBeforeExecution() throws Exception {
    fixture("gemini-embedding-001", 768);
    Files.writeString(root.resolve("data/starter/vector_store.sql"), "DELETE FROM vector_store;");
    assertThatThrownBy(() -> initializer.restore(root)).isInstanceOf(IllegalStateException.class);
    verify(sql, never()).execute(any(ConnectionCallback.class));
    verify(manager).rollback(status);
  }

  @Test
  void changedCatalogIsRejected() throws Exception {
    fixture("gemini-embedding-001", 768);
    Files.writeString(root.resolve("data/starter/catalog.json"), "[{}]");
    assertThatThrownBy(() -> initializer.restore(root)).hasMessageContaining("thay đổi");
    verify(sql, never()).execute(any(ConnectionCallback.class));
  }

  @Test
  void differentModelOrDimensionsAreRejected() throws Exception {
    fixture("different-model", 768);
    assertThatThrownBy(() -> initializer.restore(root)).hasMessageContaining("model");
    when(sql.queryForObject("select count(*) from vector_store", Long.class)).thenReturn(0L);
    fixture("gemini-embedding-001", 1536);
    assertThatThrownBy(() -> initializer.restore(root)).hasMessageContaining("số chiều");
    verify(sql, never()).execute(any(ConnectionCallback.class));
  }

  @Test
  void catalogIdMismatchAfterImportRollsBack() throws Exception {
    fixture("gemini-embedding-001", 768);
    when(sql.queryForObject(startsWith("select count(*) from vector_store v"), eq(Long.class)))
        .thenReturn(1L);
    assertThatThrownBy(() -> initializer.restore(root)).hasMessageContaining("ID sản phẩm");
    verify(statement).execute(anyString());
    verify(manager).rollback(status);
    verify(manager, never()).commit(any());
  }

  @Test
  void invalidDocumentIdRollsBack() throws Exception {
    fixture("gemini-embedding-001", 768);
    when(sql.queryForList(startsWith("select id::text"))).thenReturn(
        List.of(Map.of("id", DocumentIds.of("product-2"), "product_id", "1")));
    assertThatThrownBy(() -> initializer.restore(root)).hasMessageContaining("document ID");
    verify(manager).rollback(status);
  }

  @Test
  void scriptFailureRollsBack() throws Exception {
    fixture("gemini-embedding-001", 768);
    when(statement.execute(anyString())).thenThrow(new java.sql.SQLException("test failure"));
    assertThatThrownBy(() -> initializer.restore(root)).isInstanceOf(RuntimeException.class);
    verify(manager).rollback(status);
    verify(manager, never()).commit(any());
  }
  @Test
  void windowsLineEndingsDoNotInvalidateSnapshotChecksum() throws Exception {
    fixture("gemini-embedding-001", 768);
    Path snapshot = root.resolve("data/starter/vector_store.sql");
    Files.writeString(snapshot, Files.readString(snapshot).replace("\n", "\r\n"));
    initializer.restore(root);
    verify(manager).commit(status);
  }

  @Test
  void bundledSnapshotParsesAsExactly442InsertStatements() throws Exception {
    Connection connection = mock(Connection.class);
    when(connection.createStatement()).thenReturn(statement);
    org.springframework.jdbc.datasource.init.ScriptUtils.executeSqlScript(connection,
        new org.springframework.core.io.support.EncodedResource(
            new org.springframework.core.io.FileSystemResource(
                Path.of("../data/starter/vector_store.sql")), StandardCharsets.UTF_8));
    verify(statement, times(442)).execute(startsWith("INSERT INTO vector_store"));
    verify(statement, times(442)).execute(anyString());
  }

  @Test
  void bundledSnapshotAndCatalogMatchTheirManifest() throws Exception {
    when(sql.queryForObject("select count(*) from vector_store", Long.class)).thenReturn(0L, 442L);
    initializer.restore(Path.of("..").toAbsolutePath().normalize());
    verify(statement, times(442)).execute(startsWith("INSERT INTO vector_store"));
    verify(manager).commit(status);
  }

}


