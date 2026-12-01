package vn.motoshop.entity;

import java.util.*;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;

@Entity
@Table(name = "orders")
@Getter
@Setter
@NoArgsConstructor
public class Order {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id")
  private User user;

  private UUID checkoutKey;
  private String orderType;
  private String status;
  @Column(precision = 15, scale = 2, nullable = false)
  private BigDecimal cashReceived = BigDecimal.ZERO;
  private Instant cashReceivedAt;
  @ManyToOne(fetch = FetchType.LAZY)
  private User cashReceivedBy;
  private String customerName;
  private String phone;
  private String address;
  private String note;

  @Column(precision = 15, scale = 2)
  private BigDecimal totalAmount;

  @Column(precision = 15, scale = 2)
  private BigDecimal depositAmount;

  private Instant createdAt;
  private String channel = "ONLINE";
  private Instant reservedUntil;
  private String fulfillmentMethod = "DELIVERY";
  private BigDecimal shippingFee = BigDecimal.ZERO;
  private String trackingNumber;
  private Instant pickupAt;
  private Instant deliveredAt;
  private boolean paymentReview;
}
