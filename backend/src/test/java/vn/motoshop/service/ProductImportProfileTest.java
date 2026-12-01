package vn.motoshop.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import vn.motoshop.api.admin.ProductImportController;
import vn.motoshop.repository.BrandRepository;
import vn.motoshop.repository.CategoryRepository;
import vn.motoshop.repository.ProductRepository;

/**
 * Kiểm tra các bean nhập liệu chỉ được bật ở profile dev: 1. ProductImportRunner, ProductImporter,
 * ProductImportController có @Profile("dev"). 2. Khi chạy ở profile dev: cả 3 bean đều tồn tại
 * trong context và route POST /api/admin/import/products được đăng ký. 3. Khi chạy ở profile khác
 * dev (ví dụ "prod"): cả 3 bean KHÔNG tồn tại, route không được đăng ký -> trả 404. 4.
 * ProductImportRunner chỉ chạy khi có tham số --import.file.
 */
class ProductImportProfileTest {

  @Configuration
  static class TestConfig {
    @Bean
    ProductFacade productFacade() {
      return mock(ProductFacade.class);
    }

    @Bean
    ProductRepository productRepository() {
      return mock(ProductRepository.class);
    }

    @Bean
    BrandRepository brandRepository() {
      return mock(BrandRepository.class);
    }

    @Bean
    CategoryRepository categoryRepository() {
      return mock(CategoryRepository.class);
    }

    @Bean
    ObjectMapper objectMapper() {
      return new ObjectMapper();
    }

    @Bean
    RequestMappingHandlerMapping handlerMapping() {
      return new RequestMappingHandlerMapping();
    }
  }

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withUserConfiguration(
              TestConfig.class,
              ProductImporter.class,
              ProductImportRunner.class,
              ProductImportController.class);

  @Test
  void profileAnnotations_areDev() {
    assertThat(ProductImportRunner.class.isAnnotationPresent(Profile.class)).isTrue();
    assertThat(ProductImportRunner.class.getAnnotation(Profile.class).value())
        .containsExactly("dev");

    assertThat(ProductImporter.class.isAnnotationPresent(Profile.class)).isTrue();
    assertThat(ProductImporter.class.getAnnotation(Profile.class).value()).containsExactly("dev");

    assertThat(ProductImportController.class.isAnnotationPresent(Profile.class)).isTrue();
    assertThat(ProductImportController.class.getAnnotation(Profile.class).value())
        .containsExactly("dev");
  }

  @Test
  void whenProfileIsDev_allBeansExist_andRouteRegistered() {
    runner
        .withPropertyValues("spring.profiles.active=dev")
        .run(
            context -> {
              assertThat(context).hasSingleBean(ProductImporter.class);
              assertThat(context).hasSingleBean(ProductImportRunner.class);
              assertThat(context).hasSingleBean(ProductImportController.class);

              // Route POST /api/admin/import/products được ánh xạ trong Spring MVC
              RequestMappingHandlerMapping mapping =
                  context.getBean(RequestMappingHandlerMapping.class);
              MockHttpServletRequest req =
                  new MockHttpServletRequest("POST", "/api/admin/import/products");
              HandlerExecutionChain chain = mapping.getHandler(req);
              assertThat(chain).isNotNull();
              assertThat(chain.getHandler()).isNotNull();
            });
  }

  @Test
  void whenProfileIsProd_noImportBeansExist_andRouteReturnsNull_meaning404() {
    runner
        .withPropertyValues("spring.profiles.active=prod")
        .run(
            context -> {
              // Cả 3 bean đều không tồn tại ở profile prod
              assertThat(context).doesNotHaveBean(ProductImporter.class);
              assertThat(context).doesNotHaveBean(ProductImportRunner.class);
              assertThat(context).doesNotHaveBean(ProductImportController.class);

              // Không có handler mapping nào khớp -> Spring MVC xử lý thành 404 Not Found
              RequestMappingHandlerMapping mapping =
                  context.getBean(RequestMappingHandlerMapping.class);
              MockHttpServletRequest req =
                  new MockHttpServletRequest("POST", "/api/admin/import/products");
              HandlerExecutionChain chain = mapping.getHandler(req);
              assertThat(chain).isNull();
            });
  }

  @Test
  void whenNoProfileSet_noImportBeansExist() {
    runner.run(
        context -> {
          assertThat(context).doesNotHaveBean(ProductImporter.class);
          assertThat(context).doesNotHaveBean(ProductImportRunner.class);
          assertThat(context).doesNotHaveBean(ProductImportController.class);
        });
  }

  @Test
  void runnerExecutes_whenImportFileOptionPresent() throws Exception {
    ProductImporter importer = mock(ProductImporter.class);
    ProductImportRunner importRunner = new ProductImportRunner(importer);
    DefaultApplicationArguments args =
        new DefaultApplicationArguments("--import.file=../data/import/products.json");
    importRunner.run(args);
    verify(importer, times(1)).importFrom(any());
  }

  @Test
  void runnerDoesNothing_whenImportFileOptionMissing() throws Exception {
    ProductImporter importer = mock(ProductImporter.class);
    ProductImportRunner importRunner = new ProductImportRunner(importer);
    DefaultApplicationArguments args = new DefaultApplicationArguments("--server.port=8080");
    importRunner.run(args);
    verifyNoInteractions(importer);
  }
}
