package vn.motoshop.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;

@Entity
@Table(name = "applied_promotion")
@Getter
@Setter
@NoArgsConstructor
public class AppliedPromotion {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(optional = false)
  private OrderItem orderItem;

  @ManyToOne private Promotion promotion;
  private String nameSnapshot;
  private String typeSnapshot;

  @Column(precision = 15, scale = 2)
  private BigDecimal discountValueSnapshot;

  @Column(precision = 15, scale = 2)
  private BigDecimal unitDiscount;

  private String giftSkuSnapshot;
  private Integer giftQuantitySnapshot;
  private Instant appliedAt = Instant.now();
}
