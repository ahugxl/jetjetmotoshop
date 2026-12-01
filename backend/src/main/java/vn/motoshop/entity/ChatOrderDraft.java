package vn.motoshop.entity;

import java.util.*;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

@Entity
@Table(name = "chat_order_draft")
@Getter
@Setter
@NoArgsConstructor
public class ChatOrderDraft {
  @Id private UUID id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id")
  private User user;

  private String linesJson;
  private String quoteJson;
  private String conversationId;

  @Column(columnDefinition = "text")
  private String cartSnapshotJson;

  private Long adminQuoteId;
  private Instant createdAt;
  private Instant expiresAt;
  private Instant cancelledAt;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "confirmed_order_id")
  private Order confirmedOrder;
}
