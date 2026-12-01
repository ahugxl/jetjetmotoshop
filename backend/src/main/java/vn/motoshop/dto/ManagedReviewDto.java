package vn.motoshop.dto;

import java.util.*;

import java.time.Instant;
import vn.motoshop.document.Review;

/** Response shared by the owner's review editor and the moderation screen. */
public record ManagedReviewDto(
    String id,
    Long productId,
    int rating,
    String content,
    List<String> images,
    Instant createdAt,
    Instant updatedAt,
    boolean hidden,
    String moderationReason,
    String adminReply,
    Instant repliedAt) {
  public static ManagedReviewDto from(Review review) {
    return new ManagedReviewDto(
        review.getId(),
        review.getProductId(),
        review.getRating(),
        review.getContent(),
        review.getImages() == null ? List.of() : List.copyOf(review.getImages()),
        review.getCreatedAt(),
        review.getUpdatedAt(),
        review.isHidden(),
        review.getModerationReason(),
        review.getAdminReply(),
        review.getRepliedAt());
  }
}
