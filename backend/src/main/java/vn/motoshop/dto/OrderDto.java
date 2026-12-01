package vn.motoshop.dto;

import vn.motoshop.entity.*;

import java.util.*;

import java.math.BigDecimal;
import java.time.Instant;

public record OrderDto(
    Long id,
    Long userId,
    String orderType,
    String status,
    String paymentMethod,
    String customerName,
    String phone,
    String address,
    String note,
    BigDecimal totalAmount,
    BigDecimal depositAmount,
    Instant createdAt,
    List<Item> items,
    String fulfillmentMethod,
    BigDecimal shippingFee,
    String trackingNumber,
    Instant pickupAt,
    Instant deliveredAt,
    boolean paymentReview,
    Instant reservedUntil,
    String channel) {
  public OrderDto(Long id, Long userId, String orderType, String status, String paymentMethod,
      String customerName, String phone, String address, String note, BigDecimal totalAmount,
      BigDecimal depositAmount, Instant createdAt, List<Item> items) {
    this(id, userId, orderType, status, paymentMethod, customerName, phone, address, note,
        totalAmount, depositAmount, createdAt, items, "DELIVERY", BigDecimal.ZERO, null,
        null, null, false, null, "WEB");
  }
  public record Item(
      Long productId,
      String productNameSnapshot,
      String colorCode,
      String colorName,
      BigDecimal unitPrice,
      int quantity,
      BigDecimal subtotal,
      Long id,
      Long variantId,
      String sku,
      String size,
      BigDecimal discountApplied,
      boolean gift,
      int warrantyMonths,
      vn.motoshop.entity.ProductType productType,
      String variantName) {
    public Item(Long productId, String productNameSnapshot, String colorCode, String colorName,
        BigDecimal unitPrice, int quantity, BigDecimal subtotal) {
      this(productId, productNameSnapshot, colorCode, colorName, unitPrice, quantity, subtotal,
          null, null, null, null, BigDecimal.ZERO, false, 0, null, null);
    }
  }

  public static OrderDto from(Order o, List<OrderItem> items) {
    List<Item> orderItems = new ArrayList<>();
    for (OrderItem orderItem : items) {
      orderItems.add(new Item(
          orderItem.getProduct().getId(), orderItem.getProductNameSnapshot(),
          orderItem.getColorCode(), orderItem.getColorName(), orderItem.getUnitPrice(),
          orderItem.getQuantity(),
          orderItem.getUnitPrice().multiply(BigDecimal.valueOf(orderItem.getQuantity())),
          orderItem.getId(), orderItem.getVariant() == null ? null : orderItem.getVariant().getId(),
          orderItem.getSkuSnapshot(), orderItem.getSizeSnapshot(), orderItem.getDiscountApplied(),
          orderItem.isGift(), orderItem.getWarrantyMonths(), orderItem.getProduct().getProductType(),
          orderItem.getVariantNameSnapshot()));
    }
    return new OrderDto(
        o.getId(),
        o.getUser().getId(),
        o.getOrderType(),
        o.getStatus(),
        "CASH",
        o.getCustomerName(),
        o.getPhone(),
        o.getAddress(),
        o.getNote(),
        o.getTotalAmount(),
        o.getDepositAmount(),
        o.getCreatedAt(),
        orderItems,
        o.getFulfillmentMethod(),
        o.getShippingFee(),
        o.getTrackingNumber(),
        o.getPickupAt(),
        o.getDeliveredAt(),
        o.isPaymentReview(),
        o.getReservedUntil(),
        o.getChannel());
  }
}
