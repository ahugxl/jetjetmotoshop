package vn.motoshop.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;

@Entity
@Table(name = "refund")
@Getter
@Setter
@NoArgsConstructor
public class Refund {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private boolean voided;

  @ManyToOne(optional = false)
  private Order order;

  @ManyToOne(optional = false)
  private User refundedBy;

  @Column(precision = 15, scale = 2)
  private BigDecimal amount;

  @Column(unique = true, nullable = false)
  private String receiptKey;

  private String reason;

  @ManyToOne(fetch = FetchType.LAZY)
  private ReturnRequest returnRequest;

  private Instant refundedAt = Instant.now();
}
