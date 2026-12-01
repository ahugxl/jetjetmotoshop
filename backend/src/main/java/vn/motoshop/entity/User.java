package vn.motoshop.entity;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class User {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private String username;
  private String email;
  private String passwordHash;
  private String fullName;
  private String phone;
  private String address;
  private String role;
  private boolean enabled;
  private Instant createdAt;
  private Instant credentialsChangedAt;
}
