package vn.motoshop.service;

import vn.motoshop.entity.*;

import java.io.IOException;
import java.time.Instant;
import java.util.*;
import org.bson.Document;
import org.slf4j.*;
import org.springframework.dao.*;
import org.springframework.data.domain.*;
import org.springframework.data.mongodb.core.*;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import vn.motoshop.document.ProductDetails;
import vn.motoshop.document.Review;
import vn.motoshop.dto.ManagedReviewDto;
import vn.motoshop.dto.PageResponse;
import vn.motoshop.dto.ReviewDto;
import vn.motoshop.dto.ReviewForm;
import vn.motoshop.entity.ProductStatus;
import vn.motoshop.exception.ApiException;
import vn.motoshop.mongo.ReviewRepository;
import vn.motoshop.repository.OrderItemRepository;
import vn.motoshop.repository.ProductRepository;
import vn.motoshop.security.CurrentUser;

@Service
public class ReviewService {
  private static final Logger log = LoggerFactory.getLogger(ReviewService.class);
  private final ReviewRepository reviews;
  private final OrderItemRepository purchases;
  private final ProductRepository products;
  private final CurrentUser current;
  private final MongoTemplate mongo;
  @org.springframework.beans.factory.annotation.Autowired private MediaService media;

  public ReviewService(
      ReviewRepository reviews,
      OrderItemRepository purchases,
      ProductRepository products,
      CurrentUser current,
      MongoTemplate mongo) {
    this.reviews = reviews;
    this.purchases = purchases;
    this.products = products;
    this.current = current;
    this.mongo = mongo;
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  public ReviewDto create(Long productId, ReviewForm request) {
    Long uid = current.id();
    if (!purchases.hasCompletedPurchase(uid, productId))
      throw new ApiException(
          HttpStatus.FORBIDDEN, "Chỉ đánh giá sản phẩm trong đơn đã DONE của bạn");
    if (reviews.existsById(uid + "-" + productId))
      throw ApiException.conflict("Bạn đã đánh giá sản phẩm này");
    Review review = new Review();
    review.setId(uid + "-" + productId);
    review.setUserId(uid);
    review.setProductId(productId);
    review.setRating(request.getRating());
    review.setContent(request.getContent());
    review.setImages(reviewImages(uid, request, List.of()));
    review.setCreatedAt(Instant.now());
    try {
      reviews.insert(review);
    } catch (DuplicateKeyException ex) {
      throw ApiException.conflict("Bạn đã đánh giá sản phẩm này");
    }
    refreshStats(productId);
    return ReviewDto.from(review);
  }

  @PreAuthorize("permitAll()")
  public ManagedReviewDto mineForProduct(Long productId) {
    Long userId = current.optionalId();
    if (userId == null) return null;
    return reviews.findById(userId + "-" + productId).map(ManagedReviewDto::from).orElse(null);
  }

  @PreAuthorize("permitAll()")
  public boolean canReview(Long productId) {
    Long userId = current.optionalId();
    return userId != null && purchases.hasCompletedPurchase(userId, productId);
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  public ReviewDto editForProduct(Long productId, ReviewForm request) {
    return edit(current.id() + "-" + productId, request);
  }

  @PreAuthorize("permitAll()")
  public PageResponse<ReviewDto> list(Long productId, int page, int size) {
    Product p = products.findById(productId).orElseThrow(ApiException::notFound);
    if (p.getStatus() != ProductStatus.ACTIVE) throw ApiException.notFound();
    // Đọc lại giúp sửa projection nếu lần cập nhật thống kê sau insert từng bị lỗi.
    refreshStats(productId);
    return PageResponse.of(
        reviews
            .findByProductIdAndHiddenNot(
                productId,
                true,
                PageRequest.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id"))))
            .map(ReviewDto::from));
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  public List<ManagedReviewDto> mine() {
    List<ManagedReviewDto> result = new ArrayList<>();
    for (Review review : reviews.findByUserId(current.id()))
      result.add(ManagedReviewDto.from(review));
    return result;
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  public ReviewDto edit(String id, ReviewForm request) {
    Review r =
        reviews
            .findById(id)
            .filter(v -> v.getUserId().equals(current.id()))
            .orElseThrow(ApiException::notFound);
    if (r.isHidden())
      throw ApiException.conflict("Đánh giá đã bị ẩn, liên hệ quản lý để được xử lý");
    List<String> images = reviewImages(current.id(), request, r.getImages());
    Review edited =
        mongo.findAndModify(
            Query.query(
                Criteria.where("_id").is(id).and("userId").is(current.id()).and("hidden").ne(true)),
            new Update()
                .set("rating", request.getRating())
                .set("content", request.getContent())
                .set("images", images)
                .set("updatedAt", Instant.now()),
            FindAndModifyOptions.options().returnNew(true),
            Review.class);
    if (edited == null)
      throw ApiException.conflict("Đánh giá đã được quản lý xử lý, vui lòng tải lại");
    refreshStats(edited.getProductId());
    return ReviewDto.from(edited);
  }

  @PreAuthorize("hasRole('CUSTOMER')")
  public void delete(String id) {
    Review r =
        reviews
            .findById(id)
            .filter(v -> v.getUserId().equals(current.id()))
            .orElseThrow(ApiException::notFound);
    reviews.delete(r);
    refreshStats(r.getProductId());
  }

  @PreAuthorize("hasRole('ADMIN')")
  public PageResponse<ManagedReviewDto> all(int page) {
    return PageResponse.of(
        reviews
            .findAll(PageRequest.of(page, 20, Sort.by("createdAt").descending()))
            .map(ManagedReviewDto::from));
  }

  @PreAuthorize("hasRole('ADMIN')")
  public void moderate(String id, boolean hidden, String reason) {
    if (reason == null || reason.isBlank() || reason.length() > 1000)
      throw ApiException.conflict("Cần lý do kiểm duyệt");
    Review r = reviews.findById(id).orElseThrow(ApiException::notFound);
    mongo.updateFirst(
        Query.query(Criteria.where("_id").is(id)),
        new Update()
            .set("hidden", hidden)
            .set("moderationReason", reason.trim())
            .set("moderatedBy", current.id())
            .set("moderatedAt", Instant.now()),
        Review.class);
    refreshStats(r.getProductId());
  }

  @PreAuthorize("hasRole('ADMIN')")
  public void reply(String id, String content) {
    if (content == null || content.isBlank() || content.length() > 2000)
      throw ApiException.conflict("Phản hồi cần 1–2000 ký tự");
    if (!reviews.existsById(id)) throw ApiException.notFound();
    mongo.updateFirst(
        Query.query(Criteria.where("_id").is(id)),
        new Update()
            .set("adminReply", content.trim())
            .set("repliedAt", Instant.now())
            .set("repliedBy", current.id()),
        Review.class);
  }

  private void refreshStats(Long productId) {
    try {
      Document result =
          mongo
              .aggregate(
                  Aggregation.newAggregation(
                      Aggregation.match(
                          Criteria.where("productId").is(productId).and("hidden").ne(true)),
                      Aggregation.group().avg("rating").as("avg").count().as("count")),
                  Review.class,
                  Document.class)
              .getUniqueMappedResult();
      long count = result == null ? 0 : ((Number) result.get("count")).longValue();
      double avg = result == null ? 0 : ((Number) result.get("avg")).doubleValue();
      Criteria criteria = Criteria.where("productId").is(productId);
      mongo.updateFirst(
          Query.query(criteria),
          new Update().set("reviewCount", count).set("avgRating", avg).inc("revision", 1),
          ProductDetails.class);
    } catch (DataAccessException ex) {
      log.warn("Đã lưu review nhưng thống kê tạm lỗi cho productId={}", productId);
    }
  }

  private List<String> reviewImages(Long owner, ReviewForm request, List<String> previous) {
    List<String> selected = request.getImages() == null ? previous : request.getImages();
    List<String> images = new ArrayList<>(selected == null ? List.of() : selected);
    int newFiles = 0;
    if (request.getFiles() != null)
      for (MultipartFile file : request.getFiles()) if (file != null && !file.isEmpty()) newFiles++;
    if (images.size() + newFiles > 5) throw ApiException.conflict("Tối đa 5 ảnh cho một đánh giá");
    media.validateReviewImages(owner, images, previous);
    // Check the whole selection before uploading any file.
    if (request.getFiles() != null) {
      for (MultipartFile file : request.getFiles()) {
        if (file == null || file.isEmpty()) continue;
        try {
          MediaService.validate(file.getBytes());
        } catch (IOException exception) {
          throw ApiException.conflict("Không đọc được ảnh đánh giá, vui lòng chọn lại ảnh.");
        }
      }
    }
    if (request.getFiles() != null) {
      for (MultipartFile file : request.getFiles()) {
        if (file == null || file.isEmpty()) continue;
        try {
          images.add((String) media.upload(file, "REVIEW", owner).get("url"));
        } catch (IOException ex) {
          throw ApiException.conflict("Không tải được ảnh đánh giá, vui lòng thử lại");
        }
      }
    }
    return images;
  }
}
