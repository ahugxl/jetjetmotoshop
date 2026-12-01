package vn.motoshop.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;

@Entity
@Table(name = "price_history")
@Getter
@Setter
@NoArgsConstructor
public class PriceHistory {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(optional = false)
  private Product product;

  @ManyToOne private ProductVariant variant;

  @ManyToOne(optional = false)
  private User changedBy;

  @Column(precision = 15, scale = 2)
  private BigDecimal oldPrice;

  @Column(precision = 15, scale = 2)
  private BigDecimal newPrice;

  private Instant changedAt = Instant.now();
}
