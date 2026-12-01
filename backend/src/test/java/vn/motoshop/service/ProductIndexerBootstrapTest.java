package vn.motoshop.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.motoshop.entity.*;
import vn.motoshop.mongo.ProductDetailsRepository;
import vn.motoshop.repository.ProductRepository;

class ProductIndexerBootstrapTest {
  ProductRepository products = mock(ProductRepository.class);
  ProductDetailsRepository details = mock(ProductDetailsRepository.class);
  ObjectProvider<VectorStore> stores = mock(ObjectProvider.class);
  VectorStore vector = mock(VectorStore.class);
  JdbcTemplate sql = mock(JdbcTemplate.class);
  ProductIndexer indexer = new ProductIndexer(products, details, stores, sql);

  @BeforeEach
  void fixture() {
    Product product = new Product();
    product.setId(1L); product.setName("Vision"); product.setProductType(ProductType.MOTORBIKE);
    product.setStatus(ProductStatus.ACTIVE); product.setPrice(new BigDecimal("30000000"));
    Brand brand = new Brand(); brand.setId(1L); brand.setName("Honda"); product.setBrand(brand);
    Category category = new Category(); category.setId(2L); category.setName("Xe tay ga"); product.setCategory(category);
    when(stores.getIfAvailable()).thenReturn(vector);
    when(products.findById(1L)).thenReturn(Optional.of(product));
    when(details.findByProductId(1L)).thenReturn(Optional.empty());
  }

  @Test
  void starterLoadingNeverCallsTheVectorProvider() {
    indexer.pauseForStarter();
    indexer.index(1L); indexer.reindex(1L);
    assertThat(indexer.isStarterLoading()).isTrue();
    verify(vector, never()).add(anyList());
    indexer.resumeAfterStarter();
    assertThat(indexer.isStarterLoading()).isFalse();
    indexer.index(1L);
    verify(vector).add(anyList());
  }

  @Test
  void unchangedSnapshotDoesNotGenerateEmbeddingAgain() {
    when(sql.queryForObject(anyString(), eq(Boolean.class), any(), any(), any())).thenReturn(true);
    indexer.index(1L);
    verify(vector, never()).add(anyList());
  }

  @Test
  void modifiedProductGetsANewEmbedding() {
    when(sql.queryForObject(anyString(), eq(Boolean.class), any(), any(), any())).thenReturn(false);
    indexer.index(1L);
    verify(vector).add(anyList());
  }

  @Test
  void explicitReindexCanRegenerateAnExistingVector() {
    indexer.reindex(1L);
    verify(vector).add(anyList());
    verifyNoInteractions(sql);
  }
}
