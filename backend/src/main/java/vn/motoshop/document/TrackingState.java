package vn.motoshop.document;

import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("tracking_states")
@Getter
@Setter
@NoArgsConstructor
public class TrackingState {
  @Id private String id;
  private Long userId;
  private boolean consent;
  private boolean dirty;
  private String anonymousId;
  private String sessionId;
  private Instant updatedAt;
}
