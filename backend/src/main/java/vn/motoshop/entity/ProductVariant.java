package vn.motoshop.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.*;

@Entity
@Table(name = "product_variant")
@Getter
@Setter
@NoArgsConstructor
public class ProductVariant {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(optional = false)
  private Product product;

  @Column(unique = true, nullable = false)
  private String sku;

  private String name;
  private String colorCode;
  private String colorName;
  private String size;

  @Column(precision = 15, scale = 2)
  private BigDecimal price;

  @Column(precision = 15, scale = 2)
  private BigDecimal averageCost;

  private int stockQuantity;
  private int warrantyMonths;
  private boolean active = true;
  @Version private Long version;
}
