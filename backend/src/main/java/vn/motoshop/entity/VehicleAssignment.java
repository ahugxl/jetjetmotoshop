package vn.motoshop.entity;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

@Entity
@Table(name = "vehicle_assignment")
@Getter
@Setter
@NoArgsConstructor
public class VehicleAssignment {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(optional = false)
  private VehicleUnit vehicleUnit;

  @ManyToOne(optional = false)
  private OrderItem orderItem;

  private Instant assignedAt = Instant.now();
  private Instant returnedAt;
  private Instant cancelledAt;
}
