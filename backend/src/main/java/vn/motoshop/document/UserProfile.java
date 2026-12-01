package vn.motoshop.document;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("user_profiles")
@Getter
@Setter
@NoArgsConstructor
public class UserProfile {
  @Id private String id;
  private Long userId;
  private Instant computedAt;
  private Map<String, Double> categoryScores = new TreeMap<>(),
      brandScores = new TreeMap<>(),
      typeScores = new TreeMap<>();
  private PriceRange priceRange;
  private List<String> topKeywords = List.of();
  private List<Long> recentProductIds = List.of();

  public record PriceRange(BigDecimal min, BigDecimal max, BigDecimal mean) {}
}
