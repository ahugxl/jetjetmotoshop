package vn.motoshop.service;

import vn.motoshop.entity.*;

import java.util.*;
import java.text.Normalizer;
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
    return rank(candidates, profile, purchased, viewed, limit, null);
  }

  public List<Ranked> rank(
      List<Candidate> candidates,
      UserProfile profile,
      Set<Long> purchased,
      Long viewed,
      int limit,
      Product focus) {
    ArrayList<Ranked> pending =
        candidates.stream()
            .filter(
                c ->
                    c.product().getStatus() == ProductStatus.ACTIVE
                        && c.product().getStockQuantity() > 0
                        && !Objects.equals(c.product().getId(), viewed)
                        && (focus == null || !Objects.equals(c.product().getId(), focus.getId()))
                        && !(focus == null && c.product().getProductType() == ProductType.MOTORBIKE
                            && purchased.contains(c.product().getId())))
            .map(
                c ->
                    new Ranked(
                        c,
                        score(c, profile, focus)))
            .sorted(
                Comparator.<Ranked>comparingInt(
                        r -> focus == null
                            ? (r.candidate().compatible() ? 0 : 1)
                            : relationGroup(r.candidate().product(), focus))
                    .thenComparingInt(r -> focus != null
                        && r.candidate().product().getProductType() == ProductType.MOTORBIKE
                        && purchased.contains(r.candidate().product().getId()) ? 1 : 0)
                    .thenComparing(Comparator.comparingDouble(Ranked::score).reversed())
                    .thenComparing(r -> r.candidate().product().getId()))
            .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    ArrayList<Ranked> result = new ArrayList<Ranked>();
    if (focus != null) {
      for (Ranked ranked : pending) {
        if (result.size() == limit) break;
        result.add(ranked);
      }
      return result;
    }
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
      Ranked next = pending.remove(selected);
      Long brand = next.candidate().product().getBrand().getId();
      run = brand.equals(last) ? run + 1 : 1;
      last = brand;
      result.add(next);
    }
    return result;
  }

  private int relationGroup(Product product, Product focus) {
    if (product.getProductType() != focus.getProductType()) return 2;
    return Objects.equals(product.getCategory().getId(), focus.getCategory().getId()) ? 0 : 1;
  }

  private double score(Candidate candidate, UserProfile profile, Product focus) {
    double historical = config.getVectorWeight() * clamp(candidate.vector())
        + config.getProfileWeight() * profileFit(candidate.product(), profile)
        + config.getPopularityWeight() * clamp(candidate.popularity());
    return focus == null ? historical : 0.7 * relatedFit(candidate.product(), focus) + 0.3 * historical;
  }

  private double relatedFit(Product product, Product focus) {
    if (product.getProductType() != focus.getProductType()) return 0;
    double category = Objects.equals(product.getCategory().getId(), focus.getCategory().getId()) ? 1 : 0;
    double brand = Objects.equals(product.getBrand().getId(), focus.getBrand().getId()) ? 1 : 0;
    double price = 0;
    if (focus.getPrice().signum() > 0 && product.getPrice().signum() > 0) {
      double base = focus.getPrice().doubleValue();
      price = Math.max(0, 1 - Math.abs(product.getPrice().doubleValue() - base) / base);
    }
    Set<String> focusWords = words(focus);
    Set<String> productWords = words(product);
    int common = 0;
    for (String word : focusWords) if (productWords.contains(word)) common++;
    double model = focusWords.isEmpty() ? 0 : (double) common / focusWords.size();
    return 0.45 * category + 0.15 * brand + 0.25 * price + 0.15 * model;
  }

  private Set<String> words(Product product) {
    String name = Normalizer.normalize(product.getName(), Normalizer.Form.NFD)
        .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    String brand = Normalizer.normalize(product.getBrand().getName() == null ? "" : product.getBrand().getName(),
        Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    Set<String> ignored = new HashSet<>(Set.of("xe", "phien", "ban", "mau", "moi", "tieu", "chuan", "cao", "cap"));
    Collections.addAll(ignored, brand.split("[^a-z0-9]+"));
    Set<String> result = new HashSet<>();
    for (String word : name.split("[^a-z0-9]+"))
      if (word.length() > 1 && !ignored.contains(word)) result.add(word);
    return result;
  }

  private double clamp(double v) {
    return Math.max(0, Math.min(1, v));
  }
}
