package vn.motoshop.dto;

import vn.motoshop.entity.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import vn.motoshop.document.ProductDetails;
import vn.motoshop.entity.ProductStatus;
import vn.motoshop.entity.ProductType;

public record ProductDto(
    Long id,
    String sku,
    String name,
    String slug,
    ProductType type,
    ReferenceDto brand,
    ReferenceDto category,
    BigDecimal price,
    int stockQuantity,
    ProductStatus status,
    String thumbnailUrl,
    Long version,
    Instant createdAt,
    Instant updatedAt,
    boolean detailsAvailable,
    String description,
    Map<String, String> specs,
    List<String> features,
    List<String> gallery,
    List<ProductColor> colors,
    List<Long> compatibleModels,
    List<String> tags,
    String seoTitle,
    String seoDescription,
    long reviewCount,
    double avgRating,
    Map<String, String> specLabels) {
  public ProductDto(
      Long id,
      String sku,
      String name,
      String slug,
      ProductType type,
      ReferenceDto brand,
      ReferenceDto category,
      BigDecimal price,
      int stockQuantity,
      ProductStatus status,
      String thumbnailUrl,
      Long version,
      Instant createdAt,
      Instant updatedAt,
      boolean detailsAvailable,
      String description,
      Map<String, String> specs,
      List<String> features,
      List<String> gallery,
      List<ProductColor> colors,
      List<Long> compatibleModels,
      List<String> tags,
      String seoTitle,
      String seoDescription,
      long reviewCount,
      double avgRating) {
    this(
        id,
        sku,
        name,
        slug,
        type,
        brand,
        category,
        price,
        stockQuantity,
        status,
        thumbnailUrl,
        version,
        createdAt,
        updatedAt,
        detailsAvailable,
        description,
        specs,
        features,
        gallery,
        colors,
        compatibleModels,
        tags,
        seoTitle,
        seoDescription,
        reviewCount,
        avgRating,
        Map.of());
  }

  public record ReferenceDto(Long id, String name, String slug) {}

  private static int displayStock(Product product, ProductDetails details) {
    if (details == null || details.getColors() == null || details.getColors().isEmpty())
      return product.getStockQuantity();
    int total = 0;
    for (ProductVariant variant : product.getVariants()) {
      if (variant.isActive() && variant.getColorCode() != null)
        total = Math.addExact(total, variant.getStockQuantity());
    }
    return total;
  }

  private static List<ProductColor> catalogColors(Product product, ProductDetails details) {
    Map<String, ProductColor> metadata = new LinkedHashMap<>();
    if (details != null && details.getColors() != null)
      for (ProductColor color : details.getColors()) metadata.put(color.code(), color.withStock(0));
    Map<String, ProductColor> result = new LinkedHashMap<>();
    for (ProductVariant variant : product.getVariants()) {
      if (!variant.isActive() || variant.getColorCode() == null) continue;
      String code = variant.getColorCode();
      ProductColor color = metadata.get(code);
      if (color == null)
        color =
            new ProductColor(
                variant.getColorName() == null ? code : variant.getColorName(),
                code,
                null,
                null,
                List.of());
      int quantity = variant.getStockQuantity();
      if (variant.getColorName() != null)
        color = new ProductColor(variant.getColorName(), code, color.hex(), color.image(),
            color.gallery());
      if (result.containsKey(code)) quantity += result.get(code).stockQuantity();
      result.put(code, color.withStock(quantity));
    }
    for (ProductColor color : metadata.values()) result.putIfAbsent(color.code(), color);
    return List.copyOf(result.values());
  }

  public static ProductDto from(Product p, ProductDetails d) {
    return new ProductDto(
        p.getId(),
        p.getSku(),
        p.getName(),
        p.getSlug(),
        p.getProductType(),
        new ReferenceDto(p.getBrand().getId(), p.getBrand().getName(), p.getBrand().getSlug()),
        new ReferenceDto(
            p.getCategory().getId(), p.getCategory().getName(), p.getCategory().getSlug()),
        p.getPrice(),
        displayStock(p, d),
        p.getStatus(),
        p.getThumbnailUrl(),
        p.getVersion(),
        p.getCreatedAt(),
        p.getUpdatedAt(),
        d != null,
        d == null ? null : d.getDescription(),
        d == null ? Map.of() : d.getSpecs(),
        d == null ? List.of() : d.getFeatures(),
        d == null ? List.of() : d.getGallery(),
        catalogColors(p, d).stream()
            .map(
                c -> {
                  if (p.getSku().startsWith("DEMO-")
                      && c.image() == null
                      && Set.of("black", "red", "white", "blue").contains(c.code())) {
                    String art =
                        p.getProductType() == ProductType.MOTORBIKE
                            ? "scooter"
                            : p.getName().toLowerCase(Locale.ROOT).contains("mũ")
                                ? "helmet"
                                : "accessory";
                    String path = "/art/colors/" + art + "-" + c.code();
                    return new ProductColor(
                        c.name(),
                        c.code(),
                        c.hex(),
                        path + ".svg",
                        List.of(path + "-detail.svg"),
                        c.stockQuantity());
                  }
                  return c;
                })
            .toList(),
        d == null ? List.of() : d.getCompatibleModels(),
        d == null ? List.of() : d.getTags(),
        d == null ? null : d.getSeoTitle(),
        d == null ? null : d.getSeoDescription(),
        d == null ? 0 : d.getReviewCount(),
        d == null ? 0 : d.getAvgRating(),
        d == null || d.getSpecLabels() == null ? Map.of() : d.getSpecLabels());
  }
}
