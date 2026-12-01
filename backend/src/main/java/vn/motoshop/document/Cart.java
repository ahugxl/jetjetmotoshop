package vn.motoshop.document;

import java.time.Instant;
import java.util.*;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("carts")
@Getter
@Setter
@NoArgsConstructor
public class Cart {
  @Id private String id;
  private Long userId;
  @Version private Long revision;
  private Instant updatedAt;
  private List<Line> items = new ArrayList<>();

  public record Key(Long productId, String colorCode, Long variantId) implements Comparable<Key> {
    public Key(Long productId, String colorCode) {
      this(productId, colorCode, null);
    }

    public int compareTo(Key other) {
      int product = productId.compareTo(other.productId);
      if (product != 0) return product;
      int variant =
          Comparator.nullsFirst(Comparator.<Long>naturalOrder())
              .compare(variantId, other.variantId);
      return variant != 0
          ? variant
          : Comparator.nullsFirst(Comparator.<String>naturalOrder())
              .compare(colorCode, other.colorCode);
    }
  }

  public record Line(Long productId, String colorCode, int quantity, Long variantId) {
    public Line(Long productId, String colorCode, int quantity) {
      this(productId, colorCode, quantity, null);
    }

    public Line(Long productId, int quantity) {
      this(productId, null, quantity, null);
    }

    public Key key() {
      return new Key(productId, colorCode, variantId);
    }
  }
}
