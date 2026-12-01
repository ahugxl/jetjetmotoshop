package vn.motoshop.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;
import vn.motoshop.entity.ProductType;

public record ProductRequest(
    @NotBlank @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9_-]+") String sku,
    @NotBlank @Size(max = 200) String name,
    @NotBlank @Size(max = 220) @Pattern(regexp = "[a-z0-9]+(?:-[a-z0-9]+)*") String slug,
    @NotNull ProductType type,
    @NotNull @Positive Long brandId,
    @NotNull @Positive Long categoryId,
    @NotNull @DecimalMin("0") @Digits(integer = 13, fraction = 2) BigDecimal price,
    @NotNull @Min(0) Integer stockQuantity,
    @Size(max = 1000) @Pattern(regexp = "^(https?://|/).*") String thumbnailUrl,
    @PositiveOrZero Long version,
    @Size(max = 20000) String description,
    @NotNull @Size(max = 50)
        Map<
                @Pattern(regexp = "[a-zA-Z][a-zA-Z0-9]{0,49}") String,
                @NotBlank @Size(max = 500) String>
            specs,
    @Size(max = 30) List<@NotBlank @Size(max = 300) String> features,
    @Size(max = 100) List<@Size(max = 1000) @Pattern(regexp = "^(https?://|/).*") String> gallery,
    @Size(max = 100) List<@jakarta.validation.Valid @NotNull ProductColor> colors,
    @Size(max = 100) List<@NotNull @Positive Long> compatibleModels,
    @Size(max = 30) List<@NotBlank @Size(max = 80) String> tags,
    @Size(max = 200) String seoTitle,
    @Size(max = 500) String seoDescription) {}
