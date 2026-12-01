package vn.motoshop.entity;

import java.util.*;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;

@Entity
@Table(name = "return_request")
@Getter
@Setter
@NoArgsConstructor
public class ReturnRequest {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(optional = false)
  private OrderItem orderItem;

  @ManyToMany
  @JoinTable(
      name = "return_vehicle_unit",
      joinColumns = @JoinColumn(name = "return_request_id"),
      inverseJoinColumns = @JoinColumn(name = "vehicle_unit_id"))
  private Set<VehicleUnit> vehicleUnits = new HashSet<>();

  private int quantity;
  private String reason;
  private String status = "PENDING";
  private boolean restocked;
  private boolean refundReview;

  @Column(precision = 15, scale = 2)
  private BigDecimal refundAmount;

  private Instant requestedAt = Instant.now();
  private Instant resolvedAt;
}
