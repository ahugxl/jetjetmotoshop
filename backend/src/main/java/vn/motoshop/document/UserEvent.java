package vn.motoshop.document;

import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import vn.motoshop.entity.EventType;

@Document("user_events")
@Getter
@Setter
@NoArgsConstructor
public class UserEvent {
  @Id private String id;
  private EventType eventType;
  private Instant ts;
  private Long userId;
  private String anonymousId;
  private String sessionId;
  private Long productId;
  private String colorCode;
  private Long categoryId;
  private Long brandId;
  private String productType;
  private String keyword;

  @org.springframework.data.mongodb.core.mapping.Field(
      targetType = org.springframework.data.mongodb.core.mapping.FieldType.DECIMAL128)
  private BigDecimal price;

  private Integer quantity;
  private Long dwellMs;
  private String source;
  private String page;
  private String referrer;
  private String device;
  private String userAgent;
}
