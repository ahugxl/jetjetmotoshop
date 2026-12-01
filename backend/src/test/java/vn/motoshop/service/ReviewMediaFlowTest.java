package vn.motoshop.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;
import vn.motoshop.document.Review;
import vn.motoshop.dto.ReviewForm;
import vn.motoshop.exception.ApiException;
import vn.motoshop.mongo.ReviewRepository;
import vn.motoshop.repository.OrderItemRepository;
import vn.motoshop.repository.ProductRepository;
import vn.motoshop.security.CurrentUser;

class ReviewMediaFlowTest {
  @Test
  void tooManyPhotosRejectsBeforeAnyCloudUpload() throws Exception {
    ReviewRepository reviews = mock(ReviewRepository.class);
    OrderItemRepository purchases = mock(OrderItemRepository.class);
    CurrentUser current = mock(CurrentUser.class);
    MediaService media = mock(MediaService.class);
    ReviewService service =
        new ReviewService(
            reviews, purchases, mock(ProductRepository.class), current, mock(MongoTemplate.class));
    ReflectionTestUtils.setField(service, "media", media);
    when(current.id()).thenReturn(7L);
    when(purchases.hasCompletedPurchase(7L, 11L)).thenReturn(true);
    List<MultipartFile> files = new ArrayList<>();
    for (int index = 0; index < 6; index++)
      files.add(
          new MockMultipartFile("files", "photo" + index + ".png", "image/png", new byte[] {1}));
    ReviewForm form = new ReviewForm(5, "Xe đúng mô tả", List.of());
    form.setFiles(files);

    assertThatThrownBy(() -> service.create(11L, form)).isInstanceOf(ApiException.class);
    verify(media, never()).upload(any(), any(), anyLong());
    verify(reviews, never()).insert(any(Review.class));
  }
}
