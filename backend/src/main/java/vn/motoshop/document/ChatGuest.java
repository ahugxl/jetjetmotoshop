package vn.motoshop.document;

import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("chat_guests")
@Getter
@Setter
@NoArgsConstructor
public class ChatGuest {
  @Id private String id;
  private String proofHash;
  private Instant expiresAt;
}
