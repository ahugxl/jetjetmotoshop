package vn.motoshop.document;

import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("tracking_identities")
@Getter
@Setter
@NoArgsConstructor
public class TrackingIdentity {
  @Id private String id;
  private String proofHash;
  private boolean consent;
  private Long userId;
  private String sessionId;
  private Instant updatedAt;
}
