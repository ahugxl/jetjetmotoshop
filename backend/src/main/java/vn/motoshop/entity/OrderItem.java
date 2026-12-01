package vn.motoshop.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.*;

@Entity
@Table(name = "order_item")
@Getter
@Setter
@NoArgsConstructor
public class OrderItem {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "order_id")
  private Order order;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "product_id")
  private Product product;

  private String productNameSnapshot;
  private String colorCode;
  private String colorName;

  @Column(precision = 15, scale = 2)
  private BigDecimal unitPrice;

  @Column(precision = 15, scale = 2)
  private BigDecimal unitCostSnapshot;

  private Long adminQuoteId;

  private Integer quantity;

  @ManyToOne(fetch = FetchType.LAZY)
  private ProductVariant variant;

  private String skuSnapshot;
  private String variantNameSnapshot;
  private String sizeSnapshot;
  private int warrantyMonths;
  private boolean gift;

  @ManyToOne(fetch = FetchType.LAZY)
  private OrderItem giftSource;

  @Column(precision = 15, scale = 2)
  private BigDecimal discountApplied = BigDecimal.ZERO;
}
