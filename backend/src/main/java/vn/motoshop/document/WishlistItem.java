package vn.motoshop.document;

import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("wishlist_items")
@Getter
@Setter
@NoArgsConstructor
public class WishlistItem {
  @Id private String id;
  private Long userId;
  private Long productId;
  private Long variantId;
  private Instant addedAt = Instant.now();
}
