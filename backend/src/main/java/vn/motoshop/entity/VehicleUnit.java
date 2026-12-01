package vn.motoshop.entity;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

@Entity
@Table(name = "vehicle_unit")
@Getter
@Setter
@NoArgsConstructor
public class VehicleUnit {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(optional = false)
  private ProductVariant variant;

  @Column(unique = true, nullable = false)
  private String chassisNumber;

  @Column(unique = true, nullable = false)
  private String engineNumber;

  @Column(precision = 15, scale = 2)
  private java.math.BigDecimal acquisitionCost;

  @ManyToOne private OrderItem orderItem;
  private String status = "AVAILABLE";
  private Instant recoveredAt;
  private Instant receivedAt = Instant.now();
}
