package vn.motoshop.entity;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

@Entity
@Table(name = "warranty_claim")
@Getter
@Setter
@NoArgsConstructor
public class WarrantyClaim {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(optional = false)
  private OrderItem orderItem;

  @ManyToOne private VehicleUnit vehicleUnit;
  private String issue;
  private String status = "PENDING";
  private String resolution;
  private Instant requestedAt = Instant.now();
  private Instant resolvedAt;
  private Instant receivedAt;
  private Instant repairStartedAt;
  private Instant waitingPartsAt;
  private Instant repairedAt;
  private Instant handedBackAt;
}
