package vn.motoshop.entity;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

@Entity
@Table(name = "outbox_event")
@Getter
@Setter
@NoArgsConstructor
public class OutboxEvent {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private String type;
  private Long orderId;

  @Column(columnDefinition = "text")
  private String payload;

  private int attempts;
  private Instant createdAt = Instant.now();
  private Instant completedAt;
  private String status = "PENDING";
  private Instant nextAttemptAt = Instant.now();

  @Column(length = 1000)
  private String lastError;

  @ManyToOne private User lastRetriedBy;
  private Instant lastRetriedAt;

  @Column(length = 1000)
  private String retryReason;
}
