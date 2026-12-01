package vn.motoshop.service;

import vn.motoshop.entity.*;

import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.*;
import org.springframework.stereotype.Service;
import vn.motoshop.dto.ProductColor;
import vn.motoshop.mongo.ProductDetailsRepository;
import vn.motoshop.repository.ProductVariantRepository;

@Service
public class ProductColorService {
  private final ProductDetailsRepository details;
  private final ProductVariantRepository stocks;

  public ProductColorService(ProductDetailsRepository details, ProductVariantRepository stocks) {
    this.details = details;
    this.stocks = stocks;
  }

  public List<ProductColor> colors(Long id) {
    return details
        .findByProductId(id)
        .map(
            productDetails ->
                productDetails.getColors() == null
                    ? List.<ProductColor>of()
                    : productDetails.getColors())
        .orElse(List.of());
  }

  public ProductColor resolve(Long id, String code) {
    ProductColor selected = resolve(colors(id), code);
    if (selected == null) return null;
    int quantity = 0;
    for (ProductVariant variant :
        stocks.findByProduct_IdAndColorCodeAndActiveTrue(id, selected.code()))
      quantity = Math.addExact(quantity, variant.getStockQuantity());
    return selected.withStock(quantity);
  }

  public static ProductColor resolve(List<ProductColor> colors, String code) {
    if (colors.isEmpty()) {
      if (code != null) throw new IllegalArgumentException("Sản phẩm không có tùy chọn màu");
      return null;
    }
    // Old carts/clients had no code: use the first color, never silently replace an explicit stale
    // code.
    if (code == null) return colors.getFirst();
    for (ProductColor color : colors) {
      if (color.code().equals(code)) return color;
    }
    throw new IllegalArgumentException("Mã màu không thuộc sản phẩm");
  }

  public static int totalStock(List<ProductColor> colors, Integer uncoloredStock) {
    if (colors == null || colors.isEmpty()) {
      if (uncoloredStock == null || uncoloredStock < 0)
        throw new IllegalArgumentException("Tồn kho phải là số nguyên không âm");
      return uncoloredStock;
    }
    int total = 0;
    for (ProductColor color : colors) {
      if (color == null || color.stockQuantity() == null || color.stockQuantity() < 0)
        throw new IllegalArgumentException("Cần nhập số lượng tồn kho không âm cho từng màu");
      try {
        total = Math.addExact(total, color.stockQuantity());
      } catch (ArithmeticException exception) {
        throw new IllegalArgumentException("Tổng tồn kho vượt giới hạn", exception);
      }
    }
    return total;
  }

  public static void validate(List<ProductColor> colors) {
    if (colors == null) return;
    if (colors.size() > 20) throw new IllegalArgumentException("Danh sách màu không hợp lệ");
    for (ProductColor color : colors) {
      if (color == null) throw new IllegalArgumentException("Danh sách màu không hợp lệ");
    }
    Set<String> colorCodes = new HashSet<>();
    for (ProductColor color : colors) {
      if (!colorCodes.add(color.code()))
        throw new IllegalArgumentException("Mã màu không được trùng trong một sản phẩm");
    }
    try (ValidatorFactory factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
      Validator validator = factory.getValidator();
      for (ProductColor color : colors) {
        if (!validator.validate(color).isEmpty())
          throw new IllegalArgumentException("Tên/mã/hex/URL của màu không hợp lệ");
      }
    }
  }
}
