package vn.motoshop.dto;

import java.util.*;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

/**
 * Bản ghi trong file data/import/products.json. Trường slug không bắt buộc – nếu thiếu, importer tự
 * sinh từ name.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProductImportRecord(
    String sku,
    String name,
    String slug,
    String brandSlug,
    String categorySlug,
    String productType,
    BigDecimal price,
    Integer stockQuantity,
    String thumbnailUrl,
    Map<String, String> specs,
    String description,
    List<String> features,
    List<ProductColor> colors,
    List<Long> compatibleModels,
    List<String> images,
    String sourceUrl,
    String license) {}
