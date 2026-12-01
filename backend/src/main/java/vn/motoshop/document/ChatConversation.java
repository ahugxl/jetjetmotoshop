package vn.motoshop.document;

import java.time.Instant;
import java.util.*;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("chat_conversations")
@Getter
@Setter
@NoArgsConstructor
public class ChatConversation {
  @Id private String id;
  private String owner;
  private Instant updatedAt;
  private Instant expiresAt;
  private Instant busyUntil;
  private String lease;
  private List<StoredMessage> messages = new ArrayList<>();

  public record StoredMessage(
      String type, String text, List<Call> calls, List<Response> responses) {}

  public record Call(String id, String type, String name, String arguments) {}

  public record Response(String id, String name, String data) {}
}
