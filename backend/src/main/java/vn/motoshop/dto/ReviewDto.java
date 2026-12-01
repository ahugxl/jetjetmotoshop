package vn.motoshop.dto;

import java.util.*;

import java.time.Instant;
import vn.motoshop.document.Review;

public record ReviewDto(
    String id,
    Long productId,
    int rating,
    String content,
    List<String> images,
    Instant createdAt,
    String author,
    String adminReply,
    Instant repliedAt) {
  public static ReviewDto from(Review r) {
    return new ReviewDto(
        r.getId(),
        r.getProductId(),
        r.getRating(),
        r.getContent(),
        r.getImages(),
        r.getCreatedAt(),
        "Khách hàng đã mua",
        r.getAdminReply(),
        r.getRepliedAt());
  }
}
