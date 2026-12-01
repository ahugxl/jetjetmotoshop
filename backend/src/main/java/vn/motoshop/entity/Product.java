package vn.motoshop.entity;

import java.util.*;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;

@Entity
@Table(name = "product")
@Getter
@Setter
@NoArgsConstructor
public class Product {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private String sku;
  private String name;
  private String slug;

  @Enumerated(EnumType.STRING)
  private ProductType productType;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "brand_id")
  private Brand brand;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "category_id")
  private Category category;

  @Column(precision = 15, scale = 2)
  private BigDecimal price;

  private Integer stockQuantity;

  @Enumerated(EnumType.STRING)
  private ProductStatus status;

  private String thumbnailUrl;
  @Version private Long version;
  private Instant createdAt;
  private Instant updatedAt;

  @org.hibernate.annotations.BatchSize(size = 50)
  @OneToMany(mappedBy = "product", fetch = FetchType.EAGER)
  @OrderBy("id ASC")
  private Set<ProductVariant> variants = new LinkedHashSet<>();

  @PrePersist
  void createTimes() {
    createdAt = Instant.now();
    updatedAt = createdAt;
  }

  @PreUpdate
  void updateTime() {
    updatedAt = Instant.now();
  }
}
