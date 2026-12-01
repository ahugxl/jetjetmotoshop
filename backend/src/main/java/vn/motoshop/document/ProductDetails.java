package vn.motoshop.document;

import java.util.*;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import vn.motoshop.dto.ProductColor;

@Document("product_details")
@Getter
@Setter
@NoArgsConstructor
public class ProductDetails {
  @Id private String id;
  private Long productId;
  private Long syncVersion;
  @org.springframework.data.annotation.Version private Long revision;
  private String description;

  private Map<String, String> specLabels = new LinkedHashMap<>();


  private Map<String, String> specs = new LinkedHashMap<>();
  private List<String> features = new ArrayList<>();
  private List<String> gallery = new ArrayList<>();
  private List<ProductColor> colors = new ArrayList<>();
  private List<Long> compatibleModels = new ArrayList<>();

  private List<String> tags = new ArrayList<>();
  private String seoTitle;
  private String seoDescription;
  private long reviewCount;
  private double avgRating;
}
