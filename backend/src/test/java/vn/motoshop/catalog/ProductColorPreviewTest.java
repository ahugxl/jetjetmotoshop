package vn.motoshop.catalog;
import static org.assertj.core.api.Assertions.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.motoshop.dto.ProductColor;
class ProductColorPreviewTest {
 @Test void missingHexStillShowsNamedColorAndTwoTone() {
  assertThat(new ProductColor("Đen", "black", null, null, List.of()).swatchStyle()).isEqualTo("background:#242729");
  assertThat(new ProductColor("Bạc xanh", "silver-blue", null, null, List.of()).swatchStyle()).contains("linear-gradient", "#b9c0c4", "#315d87");
  assertThat(new ProductColor("Xanh lá", "green", null, null, List.of()).swatchStyle()).isEqualTo("background:#376e55");
 }
 @Test void suppliedHexWinsAndUntrustedCssIsNeverInterpolated() {
  assertThat(new ProductColor("Đen", "black", "#123ABC", null, List.of()).swatchStyle()).isEqualTo("background:#123ABC");
  assertThat(new ProductColor("Màu khác", "other", "url(javascript:bad)", null, List.of()).swatchStyle()).isEqualTo("background:#b8bfc0");
 }
}
