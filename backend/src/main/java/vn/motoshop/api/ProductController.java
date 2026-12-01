package vn.motoshop.api;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.dto.PageResponse;
import vn.motoshop.dto.ProductDto;
import vn.motoshop.entity.ProductType;
import vn.motoshop.service.ProductFacade;

@RestController
@RequestMapping("/api/products")
public class ProductController {
  private final ProductFacade facade;

  public ProductController(ProductFacade facade) {
    this.facade = facade;
  }

  @GetMapping
  public PageResponse<ProductDto> list(
      @RequestParam(required = false) ProductType type,
      @RequestParam(required = false) @Positive Long brandId,
      @RequestParam(required = false) @Positive Long categoryId,
      @RequestParam(required = false) @DecimalMin("0") BigDecimal minPrice,
      @RequestParam(required = false) @DecimalMin("0") BigDecimal maxPrice,
      @RequestParam(required = false) @Size(max = 200) String keyword,
      @RequestParam(defaultValue = "0") @Min(0) int page,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
      @RequestParam(defaultValue = "newest") String sort,
      @RequestParam(required = false) @Positive Long compatibleModelId) {
    return facade.list(
        type,
        brandId,
        categoryId,
        minPrice,
        maxPrice,
        keyword,
        page,
        size,
        sort,
        false,
        compatibleModelId);
  }

  @GetMapping("/{idOrSlug}")
  public ProductDto get(@PathVariable @Size(max = 220) String idOrSlug) {
    return facade.get(idOrSlug, false);
  }
}
