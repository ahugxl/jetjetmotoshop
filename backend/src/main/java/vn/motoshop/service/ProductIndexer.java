package vn.motoshop.service;

import vn.motoshop.entity.*;

import java.util.*;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import vn.motoshop.document.ProductDetails;
import vn.motoshop.entity.ProductStatus;
import vn.motoshop.entity.ProductType;
import vn.motoshop.mongo.ProductDetailsRepository;
import vn.motoshop.repository.ProductRepository;

@Service
public class ProductIndexer {
  private final ProductRepository products;
  private final ProductDetailsRepository details;
  private final ObjectProvider<VectorStore> store;
  private final org.springframework.jdbc.core.JdbcTemplate jdbc;
  private final tools.jackson.databind.json.JsonMapper json = tools.jackson.databind.json.JsonMapper.builder().build();
  private volatile boolean starterLoading;

  public ProductIndexer(
      ProductRepository products,
      ProductDetailsRepository details,
      ObjectProvider<VectorStore> store,
      org.springframework.jdbc.core.JdbcTemplate jdbc) {
    this.products = products;
    this.details = details;
    this.store = store;
    this.jdbc = jdbc;
  }

  public void pauseForStarter() { starterLoading = true; }
  public void resumeAfterStarter() { starterLoading = false; }
  public boolean isStarterLoading() { return starterLoading; }

  public String text(Product p, ProductDetails d) {
    String type = p.getProductType() == ProductType.MOTORBIKE ? "xe máy" : "phụ kiện";
    String text =
        p.getName()
            + " — "
            + type
            + ", hãng "
            + p.getBrand().getName()
            + ", danh mục "
            + p.getCategory().getName()
            + ". ";
    if (d != null)
      text +=
          Objects.toString(d.getDescription(), "")
              + ". Thông số: "
              + d.getSpecs()
              + ". Tính năng: "
              + d.getFeatures()
              + ". Từ khóa: "
              + d.getTags();
    return text.substring(0, Math.min(12000, text.length()));
  }

  public Document document(Product p, ProductDetails d) {
    Map<String, Object> metadata = new HashMap<>();
    metadata.put("type", "PRODUCT");
    metadata.put("productId", p.getId());
    metadata.put("productType", p.getProductType().name());
    metadata.put("brandId", p.getBrand().getId());
    metadata.put("categoryId", p.getCategory().getId());
    metadata.put("status", p.getStatus().name());
    metadata.put("price", p.getPrice().doubleValue());
    return Document.builder()
        .id(DocumentIds.of("product-" + p.getId()))
        .text(text(p, d))
        .metadata(metadata)
        .build();
  }

  @org.springframework.transaction.annotation.Transactional
  public void index(Long id) {
    index(id, false);
  }

  @org.springframework.transaction.annotation.Transactional
  public void reindex(Long id) {
    index(id, true);
  }

  private void index(Long id, boolean force) {
    if (starterLoading) return;
    VectorStore vector = store.getIfAvailable();
    if (vector == null) return;
    Product p = products.findById(id).orElse(null);
    if (p == null || p.getStatus() != ProductStatus.ACTIVE) {
      vector.delete(List.of(DocumentIds.of("product-" + id)));
      return;
    }
    Document document = document(p, details.findByProductId(id).orElse(null));
    if (!force && Boolean.TRUE.equals(jdbc.queryForObject(
        "select exists(select 1 from vector_store where id=?::uuid and content=? and metadata=?::jsonb)",
        Boolean.class, document.getId(), document.getText(), json.writeValueAsString(document.getMetadata())))) return;
    vector.add(List.of(document));
  }
}
