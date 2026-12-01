package vn.motoshop.api;

import java.util.*;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import vn.motoshop.exception.ApiException;
import vn.motoshop.repository.OrderItemRepository;
import vn.motoshop.security.CurrentUser;
import vn.motoshop.service.*;

@RestController
public class PublicMediaController {
  private final MediaService media;
  private final CurrentUser current;
  private final OrderItemRepository purchases;

  public PublicMediaController(
      MediaService media,
      CurrentUser current,
      OrderItemRepository purchases) {
    this.media = media;
    this.current = current;
    this.purchases = purchases;
  }

  @GetMapping("/api/media/urls")
  public Map<String, String> urls() {
    return media.urls();
  }

  @PostMapping(
      value = "/api/me/media/reviews/{productId}",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @PreAuthorize("hasRole('CUSTOMER')")
  public Object review(@PathVariable Long productId, @RequestParam MultipartFile file)
      throws java.io.IOException {
    if (!purchases.hasCompletedPurchase(current.id(), productId))
      throw new ApiException(
          org.springframework.http.HttpStatus.FORBIDDEN,
          "Chỉ tải ảnh đánh giá cho sản phẩm đã mua và nhận");
    return media.upload(file, "REVIEW", current.id());
  }

}
