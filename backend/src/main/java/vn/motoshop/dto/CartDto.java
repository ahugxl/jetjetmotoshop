package vn.motoshop.dto;

import java.util.*;

import java.math.BigDecimal;
import vn.motoshop.entity.ProductType;

public record CartDto(List<Item> items, BigDecimal totalAmount) {
  public record Item(
      Long productId,
      String colorCode,
      String colorName,
      int quantity,
      String name,
      ProductType type,
      BigDecimal price,
      Integer stockQuantity,
      boolean available,
      BigDecimal subtotal,
      Long variantId,
      String size) {
    public Item(
        Long productId,
        String colorCode,
        String colorName,
        int quantity,
        String name,
        ProductType type,
        BigDecimal price,
        Integer stockQuantity,
        boolean available,
        BigDecimal subtotal) {
      this(
          productId,
          colorCode,
          colorName,
          quantity,
          name,
          type,
          price,
          stockQuantity,
          available,
          subtotal,
          null,
          null);
    }
  }
}
