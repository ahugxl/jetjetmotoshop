package vn.motoshop.document;

import java.util.*;

import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("ai_audit_log")
@Getter
@Setter
@NoArgsConstructor
public class AiAuditLog {
  @Id private String id;
  private String conversationId;
  private List<String> tools;
  private List<String> sources;
  private long latencyMs;
  private String outcome;
  private Instant ts;
  private Instant expiresAt;
}
