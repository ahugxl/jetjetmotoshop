package vn.motoshop.service;

import vn.motoshop.entity.*;

import java.util.*;
import org.springframework.stereotype.Component;
import vn.motoshop.config.VectorProperties;
import vn.motoshop.document.UserProfile;
import vn.motoshop.entity.ProductStatus;
import vn.motoshop.entity.ProductType;

@Component
public class RecommendationRanker {
  private final VectorProperties config;

  public RecommendationRanker(VectorProperties config) {
    this.config = config;
  }

  public record Candidate(
      Product product, double vector, double popularity, boolean compatible, String reason) {}

  public record Ranked(Candidate candidate, double score) {}

  public double profileFit(Product p, UserProfile profile) {
    if (profile == null) return 0;
    double category = normalized(profile.getCategoryScores(), p.getCategory().getId().toString());
    double brand = normalized(profile.getBrandScores(), p.getBrand().getId().toString());
    double price = 0;
    if (profile.getPriceRange() != null) {
      double mean = profile.getPriceRange().mean().doubleValue();
      price = mean <= 0 ? 0 : Math.max(0, 1 - Math.abs(p.getPrice().doubleValue() - mean) / mean);
    }
    return (category + brand + price) / 3;
  }

  private double normalized(Map<String, Double> scores, String key) {
    double max = scores.values().stream().mapToDouble(v -> Math.max(0, v)).max().orElse(0);
    return max == 0 ? 0 : Math.max(0, scores.getOrDefault(key, 0.0)) / max;
  }

  public List<Ranked> rank(
      List<Candidate> candidates,
      UserProfile profile,
      Set<Long> purchased,
      Long viewed,
      int limit) {
    ArrayList<RecommendationRanker.Ranked> pending =
        candidates.stream()
            .filter(
                c ->
                    c.product().getStatus() == ProductStatus.ACTIVE
                        && c.product().getStockQuantity() > 0
                        && !Objects.equals(c.product().getId(), viewed)
                        && !(c.product().getProductType() == ProductType.MOTORBIKE
                            && purchased.contains(c.product().getId())))
            .map(
                c ->
                    new Ranked(
                        c,
                        config.getVectorWeight() * clamp(c.vector())
                            + config.getProfileWeight() * profileFit(c.product(), profile)
                            + config.getPopularityWeight() * clamp(c.popularity())))
            .sorted(
                Comparator.<Ranked>comparingInt(r -> r.candidate().compatible() ? 1 : 0)
                    .reversed()
                    .thenComparing(Comparator.comparingDouble(Ranked::score).reversed())
                    .thenComparing(r -> r.candidate().product().getId()))
            .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    ArrayList<RecommendationRanker.Ranked> result = new ArrayList<Ranked>();
    Long last = null;
    int run = 0;
    while (!pending.isEmpty() && result.size() < limit) {
      int selected = -1;
      for (int i = 0; i < pending.size(); i++)
        if (run < 3 || !pending.get(i).candidate().product().getBrand().getId().equals(last)) {
          selected = i;
          break;
        }
      if (selected < 0) break;
      RecommendationRanker.Ranked next = pending.remove(selected);
      Long brand = next.candidate().product().getBrand().getId();
      run = brand.equals(last) ? run + 1 : 1;
      last = brand;
      result.add(next);
    }
    return result;
  }

  private double clamp(double v) {
    return Math.max(0, Math.min(1, v));
  }
}
