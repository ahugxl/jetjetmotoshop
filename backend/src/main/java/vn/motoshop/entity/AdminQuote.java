package vn.motoshop.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;

@Entity
@Table(name = "admin_quote")
@Getter
@Setter
@NoArgsConstructor
public class AdminQuote {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Version private Long version;

  @ManyToOne(fetch = FetchType.LAZY)
  private User customer;

  @ManyToOne(fetch = FetchType.LAZY)
  private ProductVariant variant;

  private int quantity;

  @Column(precision = 15, scale = 2)
  private BigDecimal unitPrice;

  @Column(columnDefinition = "text")
  private String note;

  @Column(columnDefinition = "text")
  private String status = "OFFERED";

  @ManyToOne(fetch = FetchType.LAZY)
  private User issuedBy;

  private Instant createdAt = Instant.now();
  private Instant expiresAt;

  @ManyToOne(fetch = FetchType.LAZY)
  private Order confirmedOrder;
}
