package vn.motoshop.sales;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.cloudinary.Cloudinary;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import vn.motoshop.config.*;
import vn.motoshop.document.Review;
import vn.motoshop.dto.*;
import vn.motoshop.entity.*;
import vn.motoshop.repository.UserRepository;
import vn.motoshop.security.ShopPrincipal;
import vn.motoshop.service.*;

/** Explicit opt-in: real Cloudinary upload, isolated databases, test assets removed afterwards. */
@EnabledIfEnvironmentVariable(named = "CLOUDINARY_LIVE_TEST", matches = "true")
@SpringBootTest(properties = {
    "spring.jpa.hibernate.ddl-auto=validate", "spring.ai.model.chat=none",
    "spring.ai.model.embedding=none", "spring.ai.model.embedding.text=none",
    "app.vector.enabled=false", "app.starter.enabled=false", "app.security.seed-demo-users=false",
    "app.tracking.scheduling-enabled=false", "app.orders.outbox-delay=3600000",
    "app.cloudinary.folder=jetjetmotoshop-verification",
    "app.security.jwt-secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
})
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@CloudDatabaseTest
@org.springframework.test.annotation.DirtiesContext
class MediaCloudinaryIntegrationTest {
  @DynamicPropertySource
  static void database(DynamicPropertyRegistry registry) {
    ExternalTestDatabases.configure(registry, MediaCloudinaryIntegrationTest.class);
  }
  @Autowired MockMvc web;
  @Autowired JdbcTemplate jdbc;
  @Autowired MongoTemplate mongo;
  @Autowired UserRepository users;
  @Autowired CloudinaryProperties config;
  @Autowired CartService carts;
  @Autowired CheckoutService checkout;
  @Autowired StoreBusinessService store;
  @Autowired OrderService orders;
  @Autowired ProductFacade products;

  private Long account(String username, String role) {
    return jdbc.queryForObject("insert into users(username,email,password_hash,full_name,role,enabled) values (?,?,?,'Media check',?,true) returning id",
        Long.class, username, username + "@example.test", "not-a-login-password", role);
  }
  private ShopPrincipal login(Long id) {
    ShopPrincipal principal = new ShopPrincipal(users.findById(id).orElseThrow());
    SecurityContextHolder.getContext().setAuthentication(
        new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    return principal;
  }
  private byte[] png(int color) throws Exception {
    BufferedImage image = new BufferedImage(160, 120, BufferedImage.TYPE_INT_RGB);
    for (int y = 0; y < 120; y++) for (int x = 0; x < 160; x++) image.setRGB(x, y, color + x + y);
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    ImageIO.write(image, "png", bytes);
    return bytes.toByteArray();
  }
  private void downloadable(String url) throws Exception {
    HttpResponse<byte[]> response = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build()
        .send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(40)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(ImageIO.read(new java.io.ByteArrayInputStream(response.body()))).isNotNull();
  }

  @Test
  void productAndPurchasedReviewPhotosUploadPersistAndRenderFromCloudinary() throws Exception {
    assertThat(config.configured()).as("Real Cloudinary credentials are required for this opt-in test").isTrue();
    Cloudinary cloud = new Cloudinary(Map.of("cloud_name", config.getCloudName(), "api_key", config.getApiKey(), "api_secret", config.getApiSecret(), "secure", true));
    List<String> uploadedIds = new ArrayList<>();
    Long admin = account("media-admin", "ROLE_ADMIN"), customer = account("media-customer", "ROLE_CUSTOMER");
    try {
      ShopPrincipal administrator = login(admin);
      Long brand = jdbc.queryForObject("insert into brand(name,slug) values ('Media Brand','media-brand') returning id", Long.class);
      Long category = jdbc.queryForObject("insert into category(name,slug) values ('Media Category','media-category') returning id", Long.class);
      List<String> urls = new ArrayList<>();
      for (int index = 0; index < 3; index++) {
        byte[] bytes = png(0x225533 + index * 50000);
        uploadedIds.add(config.folder() + "/catalog/" + admin + "/" + MediaService.hash(bytes));
        String body = web.perform(multipart("/api/admin/media")
                .file(new MockMultipartFile("file", "catalog.png", "image/png", bytes)).with(user(administrator)).with(csrf()))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String url = tools.jackson.databind.json.JsonMapper.builder().build().readTree(body).get("url").asText();
        urls.add(url); downloadable(url);
      }
      web.perform(post("/admin/products/save").with(user(administrator)).with(csrf())
              .param("sku", "MEDIA-HELMET").param("name", "Mũ có đủ ảnh và thông tin")
              .param("slug", "media-helmet").param("type", "ACCESSORY")
              .param("brandId", brand.toString()).param("categoryId", category.toString())
              .param("price", "250000").param("stockQuantity", "0")
              .param("thumbnailUrl", urls.get(0)).param("description", "Mũ bảo hiểm và phụ kiện theo màu")
              .param("gallery", urls.get(1)).param("specs", "material=ABS\nsize=L")
              .param("features", "Dây khóa chắc chắn").param("tags", "bao-hiem")
              .param("seoTitle", "Mũ có đủ hình ảnh").param("seoDescription", "Thông tin và hình ảnh của mũ")
              .param("colors", "Xanh|green|#225533|" + urls.get(2) + "|" + urls.get(1) + "|2"))
          .andExpect(redirectedUrl("/admin/products"));
      login(admin);
      ProductDto product = products.get("media-helmet", true);
      assertThat(product.thumbnailUrl()).isEqualTo(urls.get(0));
      assertThat(product.gallery()).contains(urls.get(1));
      assertThat(product.colors().getFirst().image()).isEqualTo(urls.get(2));
      assertThat(product.specs()).containsEntry("material", "ABS");
      web.perform(get("/products/media-helmet")).andExpect(status().isOk())
          .andExpect(content().string(org.hamcrest.Matchers.containsString(urls.get(2))));
      Long variant = jdbc.queryForObject("select id from product_variant where product_id=?", Long.class, product.id());
      ShopPrincipal buyer = login(customer);
      carts.add(new CartRequests.Item(product.id(), 1, "green", variant));
      OrderDto order = checkout.place(new CheckoutForm(UUID.randomUUID(), OrderType.RETAIL, "CASH", "Người mua", "0900000000", "Địa chỉ nhận hàng", null));
      login(admin);
      store.confirmCash(order.id(), order.totalAmount(), BigDecimal.ZERO);
      orders.transition(order.id(), OrderStatus.CONFIRMED);
      orders.transition(order.id(), OrderStatus.SHIPPING);
      orders.transition(order.id(), OrderStatus.DONE);
      login(customer);
      byte[] photo = png(0x993355);
      uploadedIds.add(config.folder() + "/review/" + customer + "/" + MediaService.hash(photo));
      web.perform(multipart("/products/" + product.id() + "/reviews").with(user(buyer)).with(csrf())
              .file(new MockMultipartFile("files", "received.png", "image/png", photo))
              .param("rating", "5").param("content", "Đã mua và nhận đúng hàng"))
          .andExpect(redirectedUrl("/products/" + product.id() + "#reviews"))
          .andExpect(flash().attribute("message", "Đã gửi đánh giá"));
      Review review = mongo.findById(customer + "-" + product.id(), Review.class);
      assertThat(review).isNotNull();
      assertThat(review.getImages()).hasSize(1);
      String reviewUrl = review.getImages().getFirst(); downloadable(reviewUrl);
      web.perform(get("/products/media-helmet").with(user(buyer))).andExpect(status().isOk())
          .andExpect(content().string(org.hamcrest.Matchers.containsString(reviewUrl)))
          .andExpect(content().string(org.hamcrest.Matchers.containsString("Cập nhật đánh giá")));
      web.perform(post("/products/" + product.id() + "/reviews/edit").with(user(buyer)).with(csrf())
              .param("rating", "4").param("content", "Nội dung cập nhật, giữ ảnh"))
          .andExpect(flash().attribute("message", "Đã cập nhật đánh giá"));
      assertThat(mongo.findById(review.getId(), Review.class).getImages()).containsExactly(reviewUrl);
      System.out.println("CLOUDINARY_LIVE_OK: thumbnail, gallery, color image and purchased-review image uploaded, downloaded, persisted and rendered; review edit retained image.");
    } finally {
      SecurityContextHolder.clearContext();
      for (String publicId : uploadedIds) {
        Map result = cloud.uploader().destroy(publicId, Map.of("invalidate", true));
        assertThat(result.get("result")).isIn("ok", "not found");
      }
    }
  }
}
