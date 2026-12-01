package vn.motoshop.api;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.entity.ProductType;
import vn.motoshop.service.IndexingService;
import vn.motoshop.service.RecommendationService;
import vn.motoshop.service.SemanticSearchService;

@RestController
public class VectorController {
  private final IndexingService indexing;
  private final SemanticSearchService search;
  private final RecommendationService recommendations;

  public VectorController(
      IndexingService indexing,
      SemanticSearchService search,
      RecommendationService recommendations) {
    this.indexing = indexing;
    this.search = search;
    this.recommendations = recommendations;
  }

  @PostMapping("/api/admin/ai/reindex")
  public IndexingService.Result reindex(@RequestParam(defaultValue = "false") boolean onlyMissing) {
    return indexing.reindex(onlyMissing);
  }

  @GetMapping("/api/products/semantic-search")
  public List<SemanticSearchService.Hit> search(
      @RequestParam @NotBlank @Size(max = 300) String q,
      @RequestParam(required = false) ProductType type,
      @RequestParam(required = false) @DecimalMin("0") BigDecimal maxPrice) {
    return search.search(q, type, maxPrice);
  }

  @GetMapping("/api/recommendations")
  public List<RecommendationService.Item> recommendations(
      @RequestParam(defaultValue = "home") String context,
      @RequestParam(required = false) @Positive Long productId,
      @RequestParam(defaultValue = "10") @Min(1) @Max(30) int limit,
      @RequestParam(required = false) UUID anonymousId,
      @CookieValue(name = "MOTOSHOP_TRACKING", required = false) String proof) {
    return recommendations.recommend(context, productId, limit, anonymousId, proof);
  }
}
