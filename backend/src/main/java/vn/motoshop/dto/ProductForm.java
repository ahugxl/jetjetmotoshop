package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;
import lombok.Getter;
import lombok.Setter;
import vn.motoshop.entity.ProductType;

@Getter
@Setter
public class ProductForm {
  private Long id;

  @NotBlank
  @Pattern(regexp = "[A-Za-z0-9_-]+")
  @Size(max = 64)
  private String sku;

  @NotBlank
  @Size(max = 200)
  private String name;

  @NotBlank
  @Pattern(regexp = "[a-z0-9]+(?:-[a-z0-9]+)*")
  @Size(max = 220)
  private String slug;

  @NotNull private ProductType type = ProductType.MOTORBIKE;
  @NotNull @Positive private Long brandId;
  @NotNull @Positive private Long categoryId;

  @NotNull
  @DecimalMin("0")
  private BigDecimal price;

  @NotNull
  @Min(0)
  private Integer stockQuantity = 0;

  @NotBlank(message = "Cần ảnh đại diện sản phẩm: chọn ảnh từ máy hoặc nhập URL.")
  private String thumbnailUrl;
  private Long version;
  @NotBlank(message = "Cần mô tả sản phẩm để khách biết thông tin trước khi mua.")
  private String description;
  private String specs = "";
  private String features = "";
  private String gallery = "";
  private String colors = "";
  private String compatibleModels = "";
  private String tags = "";
  private String seoTitle;
  private String seoDescription;

  private List<String> lines(String text) {
    List<String> values = new ArrayList<>();
    if (text != null) {
      for (String line : text.split("\\r\\n|\\r|\\n")) {
        String value = line.strip();
        if (!value.isEmpty()) values.add(value);
      }
    }
    return values;
  }

  private String optional(String text) {
    return text == null || text.isBlank() ? null : text.strip();
  }

  public ProductRequest toRequest() {
    Map<String, String> attributes = new LinkedHashMap<>();
    for (String line : lines(specs)) {
      int separator = line.indexOf('=');
      if (separator < 1)
        throw new IllegalArgumentException("Thông số phải có dạng tenThuocTinh=giá trị");
      attributes.put(line.substring(0, separator).strip(), line.substring(separator + 1).strip());
    }
    List<ProductColor> productColors = new ArrayList<>();
    for (String line : lines(colors)) {
      String[] colorFields = line.split("\\|", -1);
      if (colorFields.length != 6)
        throw new IllegalArgumentException(
            "Mỗi màu: tên|mã|hex|ảnh|ảnh thư viện phân cách dấu phẩy|số lượng");
      List<String> colorGallery = new ArrayList<>();
      if (colorFields.length > 4 && !colorFields[4].isBlank()) {
        for (String image : colorFields[4].split(",")) colorGallery.add(image.strip());
      }
      productColors.add(
          new ProductColor(
              colorFields[0].strip(),
              colorFields[1].strip(),
              colorFields.length > 2 ? optional(colorFields[2]) : null,
              colorFields.length > 3 ? optional(colorFields[3]) : null,
              colorGallery,
              Integer.valueOf(colorFields[5].strip())));
    }
    List<Long> compatibleProductIds = new ArrayList<>();
    for (String modelId : lines(compatibleModels)) compatibleProductIds.add(Long.valueOf(modelId));
    return new ProductRequest(
        sku,
        name,
        slug,
        type,
        brandId,
        categoryId,
        price,
        stockQuantity,
        optional(thumbnailUrl),
        version,
        description,
        attributes,
        lines(features),
        lines(gallery),
        productColors,
        compatibleProductIds,
        lines(tags),
        seoTitle,
        seoDescription);
  }

  public static ProductForm from(ProductDto product) {
    ProductForm form = new ProductForm();
    form.setId(product.id());
    form.setSku(product.sku());
    form.setName(product.name());
    form.setSlug(product.slug());
    form.setType(product.type());
    form.setBrandId(product.brand().id());
    form.setCategoryId(product.category().id());
    form.setPrice(product.price());
    form.setStockQuantity(product.stockQuantity());
    form.setThumbnailUrl(product.thumbnailUrl());
    form.setVersion(product.version());
    form.setDescription(product.description());
    List<String> specLines = new ArrayList<>();
    for (Map.Entry<String, String> attribute : product.specs().entrySet())
      specLines.add(attribute.getKey() + "=" + attribute.getValue());
    form.setSpecs(String.join("\n", specLines));
    form.setFeatures(String.join("\n", product.features()));
    form.setGallery(String.join("\n", product.gallery()));
    List<String> colorLines = new ArrayList<>();
    for (ProductColor color : product.colors()) {
      colorLines.add(
          color.name()
              + "|"
              + color.code()
              + "|"
              + (color.hex() == null ? "" : color.hex())
              + "|"
              + (color.image() == null ? "" : color.image())
              + "|"
              + String.join(",", color.gallery())
              + "|"
              + (color.stockQuantity() == null ? 0 : color.stockQuantity()));
    }
    form.setColors(String.join("\n", colorLines));
    List<String> compatibleModelIds = new ArrayList<>();
    for (Long modelId : product.compatibleModels()) compatibleModelIds.add(modelId.toString());
    form.setCompatibleModels(String.join("\n", compatibleModelIds));
    form.setTags(String.join("\n", product.tags()));
    form.setSeoTitle(product.seoTitle());
    form.setSeoDescription(product.seoDescription());
    return form;
  }
}
