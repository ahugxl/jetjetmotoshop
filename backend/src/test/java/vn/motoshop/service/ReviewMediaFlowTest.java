package vn.motoshop.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.bson.Document;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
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
  void invalidSecondPhotoIsRejectedBeforeUploadingFirstPhoto() throws Exception {
    ReviewRepository reviews = mock(ReviewRepository.class);
    CurrentUser current = mock(CurrentUser.class);
    OrderItemRepository purchases = mock(OrderItemRepository.class);
    MediaService media = mock(MediaService.class);
    ReviewService service = new ReviewService(reviews, purchases, mock(ProductRepository.class), current, mock(MongoTemplate.class));
    ReflectionTestUtils.setField(service, "media", media);
    when(current.id()).thenReturn(7L);
    when(purchases.hasCompletedPurchase(7L, 11L)).thenReturn(true);
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(120, 120, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", bytes);
    ReviewForm form = new ReviewForm(5, "Đã nhận hàng", null);
    form.setFiles(List.of(new MockMultipartFile("files", "valid.png", "image/png", bytes.toByteArray()),
        new MockMultipartFile("files", "broken.png", "image/png", new byte[]{1,2,3})));
    assertThatThrownBy(() -> service.create(11L, form)).isInstanceOf(ApiException.class).hasMessageContaining("PNG");
    verify(media, never()).upload(any(), any(), anyLong());
    verify(reviews, never()).insert(any(Review.class));
  }
  @Test
  void existingSeededReviewBelongsToCurrentCustomerAndCanBeUpdatedWithoutDuplicate() {
    ReviewRepository reviews = mock(ReviewRepository.class);
    CurrentUser current = mock(CurrentUser.class);
    OrderItemRepository purchases = mock(OrderItemRepository.class);
    MongoTemplate mongo = mock(MongoTemplate.class);
    MediaService media = mock(MediaService.class);
    ReviewService service = new ReviewService(reviews, purchases, mock(ProductRepository.class), current, mongo);
    ReflectionTestUtils.setField(service, "media", media);
    when(current.id()).thenReturn(2L);
    when(current.optionalId()).thenReturn(2L);
    when(purchases.hasCompletedPurchase(2L, 11L)).thenReturn(true);
    Review existing = new Review();
    existing.setId("2-11");
    existing.setUserId(2L);
    existing.setProductId(11L);
    existing.setRating(5);
    existing.setContent("Đánh giá có sẵn");
    existing.setImages(List.of("/uploads/reviews/old.png"));
    when(reviews.findById("2-11")).thenReturn(Optional.of(existing));
    Review edited = new Review();
    edited.setId("2-11");
    edited.setUserId(2L);
    edited.setProductId(11L);
    edited.setRating(4);
    edited.setContent("Đánh giá cập nhật");
    edited.setImages(existing.getImages());
    when(mongo.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Review.class)))
        .thenReturn(edited);
    when(mongo.aggregate(any(Aggregation.class), eq(Review.class), eq(Document.class)))
        .thenReturn(new AggregationResults<Document>(List.of(), new Document()));
    assertThat(service.canReview(11L)).isTrue();
    assertThat(service.mineForProduct(11L).content()).isEqualTo("Đánh giá có sẵn");
    assertThat(service.editForProduct(11L, new ReviewForm(4, "Đánh giá cập nhật", null)).rating()).isEqualTo(4);
    verify(media).validateReviewImages(2L, existing.getImages(), existing.getImages());
    verify(reviews, never()).insert(any(Review.class));
  }

  @Test
  void guestHasNoPersonalReviewAndNoPurchaseDoesNotPermitCreatingReview() {
    ReviewRepository reviews = mock(ReviewRepository.class);
    CurrentUser current = mock(CurrentUser.class);
    OrderItemRepository purchases = mock(OrderItemRepository.class);
    ReviewService service = new ReviewService(reviews, purchases, mock(ProductRepository.class), current, mock(MongoTemplate.class));
    when(current.optionalId()).thenReturn(null);
    assertThat(service.mineForProduct(11L)).isNull();
    assertThat(service.canReview(11L)).isFalse();
    verifyNoInteractions(reviews, purchases);
    when(current.id()).thenReturn(2L);
    assertThatThrownBy(() -> service.create(11L, new ReviewForm(5, "Chưa mua", null)))
        .isInstanceOf(ApiException.class).hasMessageContaining("đơn đã DONE");
    verify(reviews, never()).insert(any(Review.class));
  }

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
