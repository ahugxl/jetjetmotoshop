package vn.motoshop.service;

import vn.motoshop.entity.*;

import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.*;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import vn.motoshop.config.VectorProperties;
import vn.motoshop.document.ProductDetails;
import vn.motoshop.dto.ProductDto;
import vn.motoshop.entity.ProductStatus;
import vn.motoshop.entity.ProductType;
import vn.motoshop.mongo.ProductDetailsRepository;
import vn.motoshop.repository.ProductRepository;

@Service
public class SemanticSearchService {
  private final ObjectProvider<VectorStore> stores;
  private final ProductRepository products;
  private final ProductDetailsRepository details;
  private final VectorProperties properties;

  public SemanticSearchService(
      ObjectProvider<VectorStore> stores,
      ProductRepository products,
      ProductDetailsRepository details,
      VectorProperties properties) {
    this.stores = stores;
    this.products = products;
    this.details = details;
    this.properties = properties;
  }

  public record Hit(ProductDto product, double similarity, String mode) {}

  public List<Hit> search(String query, ProductType type, BigDecimal maxPrice) {
    if (query == null || query.isBlank() || query.strip().length() > 300)
      throw new IllegalArgumentException("Từ khóa không hợp lệ");
    try {
      return searchAvailable(query, type, maxPrice);
    } catch (RuntimeException ex) {
      org.slf4j.LoggerFactory.getLogger(getClass())
          .warn("Tìm kiếm vector tạm lỗi; dùng tìm từ khóa: {}", ex.getClass().getSimpleName());
      return keyword(query.strip(), type, maxPrice);
    }
  }

  private List<Hit> searchAvailable(String query, ProductType type, BigDecimal maxPrice) {
    if (query == null || query.isBlank())
      throw new IllegalArgumentException("Cần từ khóa tìm kiếm");
    String q = query.strip();
    if (q.length() < 3 || products.findBySku(q).isPresent()) return keyword(q, type, maxPrice);
    VectorStore vector = stores.getIfAvailable();
    if (vector == null) return keyword(q, type, maxPrice);
    FilterExpressionBuilder b = new FilterExpressionBuilder();
    FilterExpressionBuilder.Op filter = b.and(b.eq("type", "PRODUCT"), b.eq("status", "ACTIVE"));
    if (type != null) filter = b.and(filter, b.eq("productType", type.name()));
    if (maxPrice != null) filter = b.and(filter, b.lte("price", maxPrice.doubleValue()));
    List<Document> docs =
        vector.similaritySearch(
            SearchRequest.builder()
                .query(q)
                .topK(10)
                .similarityThreshold(properties.getSemanticThreshold())
                .filterExpression(filter.build())
                .build());
    List<SemanticSearchService.Hit> hits = compose(docs, type, maxPrice);
    if (maxPrice != null && hits.size() < 10) {
      b = new FilterExpressionBuilder();
      FilterExpressionBuilder.Op broad = b.and(b.eq("type", "PRODUCT"), b.eq("status", "ACTIVE"));
      if (type != null) broad = b.and(broad, b.eq("productType", type.name()));
      List<SemanticSearchService.Hit> more =
          compose(
              vector.similaritySearch(
                  SearchRequest.builder()
                      .query(q)
                      .topK(30)
                      .similarityThreshold(properties.getSemanticThreshold())
                      .filterExpression(broad.build())
                      .build()),
              type,
              maxPrice);
      HashSet<Long> ids = new HashSet<Long>();
      hits.forEach(h -> ids.add(h.product().id()));
      for (SemanticSearchService.Hit h : more)
        if (ids.add(h.product().id()) && hits.size() < 10) hits.add(h);
    }
    return hits;
  }

  private List<Hit> compose(
      List<org.springframework.ai.document.Document> docs, ProductType type, BigDecimal max) {
    Map<Long, Double> scores = new LinkedHashMap<>();
    for (Document d : docs)
      if (d.getMetadata().get("productId") instanceof Number n)
        scores.merge(n.longValue(), d.getScore() == null ? 0 : d.getScore(), Math::max);
    Map<Long, Product> core = new HashMap<>();
    products.findAllById(scores.keySet()).forEach(p -> core.put(p.getId(), p));
    Map<Long, ProductDetails> extra = new HashMap<>();
    details.findByProductIdIn(scores.keySet()).forEach(d -> extra.put(d.getProductId(), d));
    ArrayList<SemanticSearchService.Hit> result = new ArrayList<Hit>();
    for (Map.Entry<Long, Double> entry : scores.entrySet()) {
      Product p = core.get(entry.getKey());
      if (p != null
          && p.getStatus() == ProductStatus.ACTIVE
          && p.getStockQuantity() > 0
          && (type == null || p.getProductType() == type)
          && (max == null || p.getPrice().compareTo(max) <= 0))
        result.add(new Hit(ProductDto.from(p, extra.get(p.getId())), entry.getValue(), "semantic"));
    }
    return result;
  }

  private List<Hit> keyword(String q, ProductType type, BigDecimal max) {
    Page<Product> page =
        products.findAll(
            (root, query, cb) -> {
              ArrayList<Predicate> ps = new ArrayList<jakarta.persistence.criteria.Predicate>();
              ps.add(cb.equal(root.get("status"), ProductStatus.ACTIVE));
              ps.add(cb.greaterThan(root.get("stockQuantity"), 0));
              if (type != null) ps.add(cb.equal(root.get("productType"), type));
              if (max != null) ps.add(cb.lessThanOrEqualTo(root.get("price"), max));
              String escaped =
                  q.toLowerCase(Locale.ROOT)
                      .replace("!", "!!")
                      .replace("%", "!%")
                      .replace("_", "!_");
              ps.add(
                  cb.or(
                      cb.like(cb.lower(root.get("name")), "%" + escaped + "%", '!'),
                      cb.equal(cb.lower(root.get("sku")), q.toLowerCase(Locale.ROOT))));
              return cb.and(ps.toArray(jakarta.persistence.criteria.Predicate[]::new));
            },
            org.springframework.data.domain.PageRequest.of(0, 10));
    Map<Long, ProductDetails> extra = new HashMap<>();
    details
        .findByProductIdIn(page.stream().map(Product::getId).toList())
        .forEach(d -> extra.put(d.getProductId(), d));
    return page.stream()
        .map(p -> new Hit(ProductDto.from(p, extra.get(p.getId())), 0, "keyword"))
        .toList();
  }
}
