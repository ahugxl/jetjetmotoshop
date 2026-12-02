package vn.motoshop.controller;

import java.util.*;

import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.dto.PageResponse;
import vn.motoshop.dto.ProductColor;
import vn.motoshop.dto.ProductDto;
import vn.motoshop.entity.ProductType;
import vn.motoshop.service.*;
import vn.motoshop.service.SemanticSearchService;

@Controller
@RequiredArgsConstructor
public class         ShopController {
  private final ProductFacade productFacade;
  private final PromotionDisplayService promotionDisplay;
  private final StoreBusinessService storeBusinessService;
  private final ReferenceService referenceService;
  private final ReviewService reviewService;
  private final SemanticSearchService semanticSearchService;

  @GetMapping("/")
  public String home(Model model) {
    for (ProductDto.ReferenceDto category : referenceService.categories(0, 100).content())
      if ("xe-dien".equals(category.slug())) model.addAttribute("electricCategoryId", category.id());
    model.addAttribute(
        "products",
        productFacade.list(ProductType.MOTORBIKE, null, null, null, null, null, 0, 4, "newest", false).content());
    @SuppressWarnings("unchecked")
    List<ProductDto> homeProducts=(List<ProductDto>)model.getAttribute("products");
    model.addAttribute("promotionalPrices",promotionDisplay.products(homeProducts));
    return "shop/home";
  }

  @GetMapping({"/products", "/motorcycles", "/accessories", "/search"})
  public String list(
      @RequestParam(value = "type", required = false) ProductType productType,
      @RequestParam(value = "brand", required = false) Long brandId,
      @RequestParam(value = "category", required = false) Long categoryId,
      @RequestParam(value = "min", required = false) BigDecimal minPrice,
      @RequestParam(value = "max", required = false) BigDecimal maxPrice,
      @RequestParam(value = "q", defaultValue = "") String keyword,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "newest") String sort,
      @RequestParam(required = false) Long compatibleModelId,
      @RequestParam(defaultValue = "false") boolean semantic,
      jakarta.servlet.http.HttpServletRequest request,
      Model model) {
    if (request.getRequestURI().equals("/motorcycles")) productType = ProductType.MOTORBIKE;
    if (request.getRequestURI().equals("/accessories")) productType = ProductType.ACCESSORY;
    if (page < 0) throw new IllegalArgumentException("Trang không hợp lệ");
    PageResponse<ProductDto> result =
        productFacade.list(
            productType,
            brandId,
            categoryId,
            minPrice,
            maxPrice,
            keyword,
            page,
            12,
            sort,
            false,
            compatibleModelId);
    model.addAttribute("result", result);
    List<ProductDto> displayedProducts = result.content();
    if (semantic && !keyword.isBlank()) {
      displayedProducts = new ArrayList<>();
      for (SemanticSearchService.Hit searchHit :
          semanticSearchService.search(keyword, productType, maxPrice)) {
        displayedProducts.add(searchHit.product());
      }
    }
    model.addAttribute("products", displayedProducts);
    model.addAttribute("promotionalPrices",promotionDisplay.products(displayedProducts));
    model.addAttribute("brands", referenceService.brands(0, 100).content());
    model.addAttribute("categories", referenceService.categories(0, 100).content());
    model.addAttribute("q", keyword);
    model.addAttribute("sort", sort);
    model.addAttribute("type", productType);
    model.addAttribute("brand", brandId);
    model.addAttribute("category", categoryId);
    model.addAttribute("min", minPrice);
    model.addAttribute("max", maxPrice);
    model.addAttribute("compatibleModelId", compatibleModelId);
    model.addAttribute("semantic", semantic);
    return "shop/index";
  }

  @GetMapping("/products/{slug}")
  public String detail(
      @PathVariable String slug,
      @RequestParam(value = "mau", required = false) String colorCode,
      @RequestParam(required = false) Long variantId,
      Model model) {
    ProductDto product = productFacade.get(slug, false);
    ProductColor color = product.colors().isEmpty() ? null : product.colors().getFirst();
    boolean knownColor = colorCode == null;
    for (ProductColor productColor : product.colors()) {
      if (productColor.code().equals(colorCode)) {
        color = productColor;
        knownColor = true;
        break;
      }
    }
    if (!knownColor) throw vn.motoshop.exception.ApiException.notFound();
    List<StoreBusinessService.VariantView> variants = new ArrayList<>();
    for (StoreBusinessService.VariantView variant : storeBusinessService.variants(product.id())) {
      if (!variant.active()) continue;
      if (!product.colors().isEmpty() && variant.colorCode() == null) continue;
      variants.add(variant);
    }
    StoreBusinessService.VariantView selectedVariant = null;
    for (StoreBusinessService.VariantView variant : variants) {
      if (variantId != null && variantId.equals(variant.id())
          && (colorCode == null || colorCode.equals(variant.colorCode()))) {
        selectedVariant = variant;
        break;
      }
      if (variantId == null && selectedVariant == null
          && (colorCode == null || java.util.Objects.equals(colorCode, variant.colorCode())))
        selectedVariant = variant;
    }
    if (variantId != null && selectedVariant == null)
      throw vn.motoshop.exception.ApiException.notFound();
    if (selectedVariant != null && selectedVariant.colorCode() != null)
      for (ProductColor productColor : product.colors())
        if (selectedVariant.colorCode().equals(productColor.code())) color = productColor;
    List<StoreBusinessService.VariantView> colorVariants = new ArrayList<>();
    for (StoreBusinessService.VariantView variant : variants) {
      if (color == null || Objects.equals(color.code(), variant.colorCode())) colorVariants.add(variant);
    }
    model.addAttribute("variants", colorVariants);
    model.addAttribute("pickupOnly", product.type() == ProductType.MOTORBIKE);

    model.addAttribute("selectedVariant", selectedVariant);
    model.addAttribute("promotion",promotionDisplay.one(product.id(),selectedVariant==null?product.price():selectedVariant.price()));
    model.addAttribute(
        "selectedPrice", selectedVariant == null ? product.price() : selectedVariant.price());
    model.addAttribute("product", product);
    model.addAttribute("selectedColor", color);
    model.addAttribute(
        "selectedStock", selectedVariant == null ? 0 : selectedVariant.stockQuantity());
    model.addAttribute(
        "mainImage",
        color != null && color.image() != null && !color.image().isBlank()
            ? color.image()
            : product.thumbnailUrl());
    model.addAttribute(
        "gallery",
        color != null && !color.gallery().isEmpty() ? color.gallery() : product.gallery());
    model.addAttribute("reviews", reviewService.list(product.id(), 0, 20).content());
    model.addAttribute("ownReview", reviewService.mineForProduct(product.id()));
    model.addAttribute("canReview", reviewService.canReview(product.id()));
    return "shop/detail";
  }

  @GetMapping({"/about", "/contact", "/403", "/401"})
  public String info(jakarta.servlet.http.HttpServletRequest request, Model model) {
    String path = request.getRequestURI();
    model.addAttribute(
        "title",
        path.equals("/about")
            ? "Giới thiệu"
            : path.equals("/contact")
                ? "Liên hệ"
                : path.equals("/403")
                    ? "403 - Không có quyền truy cập"
                    : "401 - Vui lòng đăng nhập");
    model.addAttribute(
        "text",
        path.equals("/about")
            ? "MotoShop - cửa hàng xe máy và phụ kiện."
            : path.equals("/contact")
                ? "Để lại yêu cầu tư vấn ở trang sản phẩm. Chúng tôi sẽ liên hệ theo số điện thoại"
                    + " bạn cung cấp."
                : "Vui lòng đăng nhập bằng tài khoản có quyền phù hợp.");
    return "shop/info";
  }
}
