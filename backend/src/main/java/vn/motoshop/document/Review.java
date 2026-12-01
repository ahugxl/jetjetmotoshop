package vn.motoshop.document;

import java.util.*;

import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("reviews")
@Getter
@Setter
@NoArgsConstructor
public class Review {
  @Id private String id;
  private Long userId;
  private Long productId;
  private int rating;
  private String content;
  private List<String> images;
  private Instant createdAt;
  private Instant updatedAt;
  private boolean hidden;
  private String moderationReason;
  private String adminReply;
  private Instant repliedAt;
  private Long repliedBy;

  private Long moderatedBy;
  private Instant moderatedAt;
}
