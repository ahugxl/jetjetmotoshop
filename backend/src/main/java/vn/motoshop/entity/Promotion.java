package vn.motoshop.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;

@Entity
@Table(name = "promotion")
@Getter
@Setter
@NoArgsConstructor
public class Promotion {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(optional = false)
  private Product product;

  private String name;
  private String type;

  @Column(precision = 15, scale = 2)
  private BigDecimal discountValue;

  private Instant startAt;
  private Instant endAt;
  private boolean active = true;
  @ManyToOne private ProductVariant giftVariant;
  private Integer giftQuantity;
}
