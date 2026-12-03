package vn.motoshop.service;

import vn.motoshop.entity.*;

import java.time.*;
import java.util.*;
import org.bson.Document;
import org.springframework.ai.vectorstore.*;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.*;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import vn.motoshop.config.VectorProperties;
import vn.motoshop.document.Cart;
import vn.motoshop.document.ProductDetails;
import vn.motoshop.document.UserProfile;
import vn.motoshop.document.UserEvent;
import vn.motoshop.dto.ProductDto;
import vn.motoshop.entity.ProductStatus;
import vn.motoshop.entity.ProductType;
import vn.motoshop.mongo.ProductDetailsRepository;
import vn.motoshop.repository.OrderItemRepository;
import vn.motoshop.repository.ProductRepository;
import vn.motoshop.security.CurrentUser;

@Service
@org.springframework.transaction.annotation.Transactional(readOnly = true)
public class RecommendationService {
  private final ProductRepository products;
  private final ProductDetailsRepository details;
  private final OrderItemRepository orders;
  private final ProfileBuilder profiles;
  private final CurrentUser current;
  private final MongoTemplate mongo;
  private final ObjectProvider<VectorStore> stores;
  private final RecommendationRanker ranker;
  private final VectorProperties config;
  private final ProductIndexer indexer;
  private final CartStore carts;

  public RecommendationService(
      ProductRepository products,
      ProductDetailsRepository details,
      OrderItemRepository orders,
      ProfileBuilder profiles,
      CurrentUser current,
      MongoTemplate mongo,
      ObjectProvider<VectorStore> stores,
      RecommendationRanker ranker,
      VectorProperties config,
      ProductIndexer indexer,
      CartStore carts) {
    this.products = products;
    this.details = details;
    this.orders = orders;
    this.profiles = profiles;
    this.current = current;
    this.mongo = mongo;
    this.stores = stores;
    this.ranker = ranker;
    this.config = config;
    this.indexer = indexer;
    this.carts = carts;
  }

  public record Item(ProductDto product, String reason, double score) {}

  public List<Item> recommend(String context, Long productId, int limit) {
    return recommend(context, productId, limit, null, null);
  }

  public List<Item> recommend(
      String context, Long productId, int limit, UUID anonymousId, String proof) {
    if (!Set.of("home", "product", "cart").contains(context) || limit < 1 || limit > 30)
      throw new IllegalArgumentException("Ngữ cảnh hoặc limit không hợp lệ");
    Long uid = current.optionalId();
    UserProfile profile =
        uid == null
            ? profiles.readAnonymous(anonymousId, proof).orElse(null)
            : profiles.readDecayed(uid).orElse(null);
    Product viewed = null;
    if (context.equals("product")) {
      if (productId == null) throw new IllegalArgumentException("Cần productId");
      viewed =
          products
              .findById(productId)
              .filter(p -> p.getStatus() == ProductStatus.ACTIVE)
              .orElseThrow(vn.motoshop.exception.ApiException::notFound);
    }
    Product focus = viewed;
    if (focus == null && profile != null) focus = recentInterest(uid, anonymousId);
    Map<Long, Long> popularity = popularity();
    Map<Long, Double> vectorScores = new LinkedHashMap<>();
    Set<Long> compatible = new HashSet<>();
    String query = profile == null ? "" : profileQuery(profile);
    if (focus != null) {
      query = indexer.text(focus, details.findByProductId(focus.getId()).orElse(null));
      if (focus.getProductType() == ProductType.MOTORBIKE)
        compatible.addAll(compatible(focus.getId()));
    }
    if (context.equals("cart") && uid != null) {
      Authentication auth =
          org.springframework.security.core.context.SecurityContextHolder.getContext()
              .getAuthentication();
      if (auth != null
          && auth.getAuthorities().stream()
              .anyMatch(a -> a.getAuthority().equals("ROLE_CUSTOMER"))) {
        List<Long> ids = carts.snapshot(uid).items().stream().map(Cart.Line::productId).toList();
        if (focus == null) query =
            products.findAllById(ids).stream()
                .map(p -> indexer.text(p, details.findByProductId(p.getId()).orElse(null)))
                .collect(java.util.stream.Collectors.joining(". "));
        for (Product p : products.findAllById(ids))
          if (p.getProductType() == ProductType.MOTORBIKE) compatible.addAll(compatible(p.getId()));
      }
    }
    VectorStore vector = stores.getIfAvailable();
    if (vector != null && !query.isBlank())
      try {
        FilterExpressionBuilder b = new FilterExpressionBuilder();
        FilterExpressionBuilder.Op filter =
            b.and(b.eq("type", "PRODUCT"), b.eq("status", "ACTIVE"));
        if (focus != null) {
          filter = b.and(filter, b.eq("productType", focus.getProductType().name()));
          filter = b.and(filter, b.eq("categoryId", focus.getCategory().getId()));
        } else if (profile != null && !context.equals("cart")) {
          String brand = top(profile.getBrandScores());
          if (brand != null) filter = b.and(filter, b.eq("brandId", Long.parseLong(brand)));
          String preferredType = top(profile.getTypeScores());
          if (preferredType != null) filter = b.and(filter, b.eq("productType", preferredType));
        }
        List<org.springframework.ai.document.Document> docs =
            vector.similaritySearch(
                SearchRequest.builder()
                    .query(query)
                    .topK(config.getTopK())
                    .similarityThreshold(config.getRecommendationThreshold())
                    .filterExpression(filter.build())
                    .build());
        for (org.springframework.ai.document.Document d : docs)
          if (d.getMetadata().get("productId") instanceof Number n)
            vectorScores.put(n.longValue(), d.getScore() == null ? 0 : d.getScore());
      } catch (RuntimeException ex) {
        org.slf4j.LoggerFactory.getLogger(getClass())
            .warn("Gợi ý vector tạm lỗi; dùng trending/new");
      }
    LinkedHashSet<Long> ids = new LinkedHashSet<Long>(vectorScores.keySet());
    Set<Long> relatedIds = new HashSet<>();
    if (focus != null) {
      for (Product related : products.findByProductTypeAndCategory_IdAndStatusAndStockQuantityGreaterThan(
          focus.getProductType(), focus.getCategory().getId(), ProductStatus.ACTIVE, 0)) {
        ids.add(related.getId());
        relatedIds.add(related.getId());
      }
    }
    ids.addAll(compatible);
    ids.addAll(popularity.keySet());
    List<Product> newest =
        products.findByStatusAndStockQuantityGreaterThan(
            ProductStatus.ACTIVE,
            0,
            PageRequest.of(
                0, 60, Sort.by("createdAt").descending().and(Sort.by("id").descending())));
    newest.forEach(p -> ids.add(p.getId()));
    List<Product> core = products.findAllById(ids);
    double max = popularity.values().stream().mapToDouble(Long::doubleValue).max().orElse(1);
    Map<Long, ProductDetails> extra = new HashMap<>();
    details.findByProductIdIn(ids).forEach(d -> extra.put(d.getProductId(), d));
    List<RecommendationRanker.Candidate> candidates = new ArrayList<>();
    for (Product product : core) {
      String reason;
      if (focus != null && relatedIds.contains(product.getId()))
        reason = "Cùng nhóm " + focus.getCategory().getName() + ", gần dòng xe và mức giá của " + focus.getName();
      else if (compatible.contains(product.getId()))
        reason = "Phụ kiện tương thích với xe bạn đang xem";
      else if (vectorScores.containsKey(product.getId()))
        reason = focus != null ? "Tương tự sản phẩm bạn vừa quan tâm"
            : profile != null ? "Phù hợp với hãng, danh mục và khoảng giá bạn quan tâm"
            : "Tương tự sản phẩm bạn đang xem";
      else reason = popularity.containsKey(product.getId())
          ? "Được quan tâm trong 7 ngày qua" : "Sản phẩm mới tại MotoShop";
      candidates.add(new RecommendationRanker.Candidate(product,
          vectorScores.getOrDefault(product.getId(), 0.0),
          popularity.getOrDefault(product.getId(), 0L) / Math.max(1, max),
          compatible.contains(product.getId()), reason));
    }
    Set<Long> purchased = uid == null ? Set.of() : new HashSet<>(orders.purchasedMotorbikes(uid));
    return ranker
        .rank(candidates, profile, purchased, viewed == null ? null : viewed.getId(), limit, focus)
        .stream()
        .map(
            r ->
                new Item(
                    ProductDto.from(
                        r.candidate().product(), extra.get(r.candidate().product().getId())),
                    r.candidate().reason(),
                    r.score()))
        .toList();
  }

  private Product recentInterest(Long userId, UUID anonymousId) {
    Criteria owner = userId != null ? Criteria.where("userId").is(userId)
        : Criteria.where("anonymousId").is(anonymousId.toString()).and("userId").is(null);
    Query query = Query.query(owner.and("eventType").in(
        EventType.PRODUCT_VIEW, EventType.ADD_TO_CART, EventType.GUEST_ADD_TO_CART,
        EventType.RECO_CLICK, EventType.WISHLIST)
        .and("productId").ne(null).and("ts").gte(Instant.now().minus(Duration.ofHours(6))))
        .with(Sort.by("ts").descending()).limit(10);
    for (UserEvent event : mongo.find(query, UserEvent.class)) {
      Product product = products.findById(event.getProductId()).orElse(null);
      if (product != null && product.getStatus() == ProductStatus.ACTIVE) return product;
    }
    return null;
  }

  private String top(Map<String, Double> scores) {
    return scores.entrySet().stream()
        .filter(e -> e.getValue() > 0)
        .max(Map.Entry.comparingByValue())
        .map(Map.Entry::getKey)
        .orElse(null);
  }

  private String profileQuery(UserProfile profile) {
    HashSet<Long> ids = new HashSet<Long>();
    profile.getRecentProductIds().stream().limit(5).forEach(ids::add);
    String text =
        products.findAllById(ids).stream()
            .map(p -> p.getName() + " " + p.getBrand().getName() + " " + p.getCategory().getName())
            .collect(java.util.stream.Collectors.joining(", "));
    return text
        + " "
        + String.join(" ", profile.getTopKeywords())
        + (profile.getPriceRange() == null
            ? ""
            : " khoảng giá "
                + profile.getPriceRange().min()
                + " đến "
                + profile.getPriceRange().max());
  }

  private List<Long> compatible(Long id) {
    return mongo
        .find(
            Query.query(Criteria.where("compatibleModels").is(id)).limit(30), ProductDetails.class)
        .stream()
        .map(ProductDetails::getProductId)
        .toList();
  }

  private Map<Long, Long> popularity() {
    LinkedHashMap<Long, Long> result = new LinkedHashMap<Long, Long>();
    List<Document> pipeline =
        List.of(
            new Document(
                "$match",
                new Document("eventType", "PRODUCT_VIEW")
                    .append(
                        "ts",
                        new Document("$gte", Date.from(Instant.now().minus(Duration.ofDays(7)))))
                    .append("productId", new Document("$ne", null))),
            new Document(
                "$group",
                new Document("_id", "$productId").append("count", new Document("$sum", 1))),
            new Document("$sort", new Document("count", -1)),
            new Document("$limit", 100));
    for (Document d : mongo.getCollection("user_events").aggregate(pipeline))
      result.put(((Number) d.get("_id")).longValue(), ((Number) d.get("count")).longValue());
    return result;
  }
}
