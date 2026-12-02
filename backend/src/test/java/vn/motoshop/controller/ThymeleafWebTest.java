package vn.motoshop.controller;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import vn.motoshop.api.TrackingController;
import vn.motoshop.controller.admin.*;
import vn.motoshop.dto.*;
import vn.motoshop.dto.OrderDto;
import vn.motoshop.dto.ProductDto;
import vn.motoshop.entity.*;
import vn.motoshop.entity.User;
import vn.motoshop.entity.Order;
import vn.motoshop.security.*;
import vn.motoshop.security.TrackingRateLimiter;
import vn.motoshop.service.*;
import vn.motoshop.service.IndexingService;
import vn.motoshop.service.SemanticSearchService;
import vn.motoshop.service.TrackingAnalyticsService;
import vn.motoshop.service.TrackingService;

@WebMvcTest(
    controllers = {
      ShopController.class,
      AccountController.class,
      CartPageController.class,
      OrderPageController.class,
      FeedbackController.class,
      vn.motoshop.api.admin.MediaController.class,
      AdminPageController.class,
      ProductPageController.class,
      TrackingController.class,
      CustomerBusinessController.class,
      AccountSecurityPageController.class,
      BusinessAdminController.class,
      ReferencePageController.class
    },
    properties = {
      "app.security.cors-origins=http://localhost:8080",
      "app.security.cookie-secure=false"
    })
@Import({SecurityConfig.class, ApiAccessPolicy.class, SecurityErrorHandler.class})
class ThymeleafWebTest {
  @Autowired MockMvc mvc;
  @Autowired org.springframework.security.crypto.password.PasswordEncoder encoder;
  @MockitoBean ProductFacade products;
  @MockitoBean InventoryPageService inventory;
  @MockitoBean QuoteRequestService quoteRequests;
  @MockitoBean PromotionDisplayService promotionDisplay;
  @MockitoBean ReferenceService references;
  @MockitoBean ReviewService reviews;
  @MockitoBean SemanticSearchService search;
  @MockitoBean AuthService auth;
  @MockitoBean WebCartService cart;
  @MockitoBean CheckoutService checkout;
  @MockitoBean OrderService orders;
  @MockitoBean SalesDashboardService dashboard;
  @MockitoBean UserAdminService users;
  @MockitoBean TrackingAnalyticsService analytics;
  @MockitoBean vn.motoshop.repository.ProductRepository productRepository;
  @MockitoBean IndexingService indexing;
  @MockitoBean JwtService jwt;
  @MockitoBean CustomUserDetailsService userDetails;
  @MockitoBean AuthRateLimiter limiter;
  @MockitoBean TrackingRateLimiter trackingLimiter;
  @MockitoBean TrackingService tracking;
  @MockitoBean StoreBusinessService storeBusiness;
  @MockitoBean vn.motoshop.repository.UserRepository userRepository;
  @MockitoBean BusinessQueryService businessQueries;
  @MockitoBean CommerceOperationsService commerce;
  @MockitoBean LifecycleService lifecycle;
  @MockitoBean CounterSalesService counterSales;
  @MockitoBean NegotiatedQuoteService negotiatedQuotes;
  @MockitoBean AccountSecurityService accountSecurity;
  @MockitoBean MediaService media;
  @MockitoBean CurrentUser currentUser;
  @MockitoBean SaleDocumentsService saleDocuments;
  @MockitoBean AiAuditService aiAudit;
  @MockitoBean WishlistService wishlist;
  @MockitoBean ChatOrderService chatOrders;
  @MockitoBean ReferenceAdminService referenceAdmin;
  ProductDto product;
  ShopPrincipal customer;

  @BeforeEach
  void prepare() {
    User u = new User();
    u.setId(1L);
    u.setUsername("customer1");
    u.setPasswordHash(encoder.encode("password123"));
    u.setRole("ROLE_CUSTOMER");
    u.setEnabled(true);
    customer = new ShopPrincipal(u);
    when(userRepository.findById(1L)).thenReturn(Optional.of(u));
    when(storeBusiness.addresses()).thenReturn(List.of());
    when(storeBusiness.adminOrderCash(anyLong())).thenReturn(BigDecimal.ZERO);
    when(storeBusiness.ledger(anyLong())).thenReturn(List.of());
    when(storeBusiness.vehiclesForOrder(anyLong())).thenReturn(List.of());
    when(commerce.vehicles()).thenReturn(List.of());
    when(inventory.search(anyString(),anyString(),anyBoolean(),anyInt())).thenReturn(new InventoryPageService.Listing(List.of(),0,0,0));
    when(inventory.productNames(anyCollection())).thenReturn(Map.of());
    when(quoteRequests.inbox()).thenReturn(List.of());when(quoteRequests.mine()).thenReturn(List.of());when(quoteRequests.offers()).thenReturn(List.of());
    when(promotionDisplay.products(anyList())).thenReturn(Map.of());
    when(commerce.choices()).thenReturn(Map.of("variants", List.of(), "products", List.of(), "customers", List.of(), "vehicles", List.of()));
    when(businessQueries.admin(anyString(), anyInt())).thenReturn(List.of());
    when(referenceAdmin.list(anyString())).thenReturn(List.of());
    when(userDetails.loadUserByUsername("customer1")).thenReturn(customer);
    when(limiter.allowRequest(anyString())).thenReturn(true);
    when(trackingLimiter.allow(anyString())).thenReturn(true);
    ProductDto.ReferenceDto ref = new ProductDto.ReferenceDto(1L, "Honda", "honda");
    product =
        new ProductDto(
            1L,
            "TEST",
            "Xe thử",
            "xe-thu",
            ProductType.MOTORBIKE,
            ref,
            ref,
            new BigDecimal("100000"),
            5,
            ProductStatus.ACTIVE,
            "/art/colors/scooter-black-main.svg",
            0L,
            Instant.now(),
            Instant.now(),
            true,
            "<script>alert(1)</script>",
            Map.of("engineCc", "150"),
            List.of(),
            List.of(),
            List.of(
                new ProductColor(
                    "Đen", "black", "#222222", "/art/colors/scooter-black-main.svg", List.of(), 3),
                new ProductColor(
                    "Đỏ", "red", "#cc2222", "/art/colors/scooter-red-main.svg", List.of(), 0)),
            List.of(),
            List.of(),
            null,
            null,
            0,
            0);
    when(products.get(anyString(), anyBoolean())).thenReturn(product);
    when(storeBusiness.variants(1L))
        .thenReturn(
            List.of(
                new StoreBusinessService.VariantView(
                    11L, 1L, "BLACK", "Đen", "black", "Đen", null, product.price(), 3, 0, true),
                new StoreBusinessService.VariantView(
                    12L, 1L, "RED", "Đỏ", "red", "Đỏ", null, product.price(), 0, 0, true)));
    when(products.list(
            any(),
            any(),
            any(),
            any(),
            any(),
            any(),
            anyInt(),
            anyInt(),
            anyString(),
            anyBoolean()))
        .thenReturn(new PageResponse<>(List.of(product), 0, 12, 1, 1));
    when(products.list(
            any(),
            any(),
            any(),
            any(),
            any(),
            any(),
            anyInt(),
            anyInt(),
            anyString(),
            anyBoolean(),
            any()))
        .thenReturn(new PageResponse<>(List.of(product), 0, 12, 1, 1));
    when(references.brands(anyInt(), anyInt()))
        .thenReturn(new PageResponse<>(List.of(ref), 0, 100, 1, 1));
    when(references.categories(anyInt(), anyInt()))
        .thenReturn(new PageResponse<>(List.of(ref), 0, 100, 1, 1));
    when(reviews.canReview(anyLong())).thenReturn(true);
    when(reviews.list(anyLong(), anyInt(), anyInt()))
        .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
    when(cart.get())
        .thenReturn(
            new CartDto(
                List.of(
                    new CartDto.Item(
                        1L,
                        "red",
                        "Đỏ",
                        1,
                        "Xe thử",
                        ProductType.MOTORBIKE,
                        product.price(),
                        5,
                        true,
                        product.price())),
                product.price()));
    when(orders.mine(anyInt(), anyInt())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
    when(orders.all(anyInt(), anyInt())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
    OrderDto order =
        new OrderDto(
            1L,
            1L,
            "RETAIL",
            "NEW",
            "CASH",
            "Khách",
            "0901234567",
            "HCM",
            "",
            product.price(),
            BigDecimal.ZERO,
            Instant.now(),
            List.of(
                new OrderDto.Item(1L, "Xe thử", "red", "Đỏ", product.price(), 1, product.price())));
    when(orders.mine(1L)).thenReturn(order);
    when(orders.admin(1L)).thenReturn(order);
    when(checkout.place(any())).thenReturn(order);
    when(dashboard.get(any(), any()))
        .thenReturn(
            new SalesDashboard(
                Instant.now(),
                Instant.now(),
                List.of(new SalesDashboard.Daily("2026-11-25", BigDecimal.TEN)),
                List.of(new SalesDashboard.Status("PENDING", 2))));
    when(users.list(anyInt(), anyInt()))
        .thenReturn(
            new PageResponse<>(
                List.of(
                    new UserDto(
                        1L,
                        "customer1",
                        "test@example.com",
                        "Khách",
                        "",
                        "",
                        "ROLE_CUSTOMER",
                        true)),
                0,
                20,
                1,
                1));
    when(analytics.funnel(any(), any()))
        .thenReturn(new TrackingAnalyticsService.Funnel(10, 5, 3, 2));
    when(analytics.ctr(any(), any())).thenReturn(new TrackingAnalyticsService.Ctr(10, 1, .1));
    when(analytics.topProducts(any(), any(), anyInt())).thenReturn(List.of());
    when(analytics.topKeywords(any(), any(), anyInt())).thenReturn(List.of());
  }

  @Test
  void publicPagesRenderWithoutReact() throws Exception {
    for (String path :
        List.of(
            "/",
            "/products",
            "/motorcycles",
            "/accessories",
            "/search",
            "/products/xe-thu?mau=red",
            "/about",
            "/contact",
            "/login",
            "/register",
            "/cart",
            "/401",
            "/403")) {
      String html =
          mvc.perform(get(path))
              .andExpect(status().isOk())
              .andExpect(content().contentTypeCompatibleWith("text/html"))
              .andReturn()
              .getResponse()
              .getContentAsString();
      assertThat(html)
          .contains("MotoShop")
          .doesNotContain("/@vite", "react-refresh", "id=\"root\"");
    }
  }

  @Test
  void colorChangesImageAndEscapesContent() throws Exception {
    String html =
        mvc.perform(get("/products/xe-thu?mau=red"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(html)
        .contains(
            "scooter-red-main.svg",
            "aria-pressed=\"true\"",
            "&lt;script&gt;")
        .containsPattern("<input[^>]*name=\"colorCode\"[^>]*value=\"red\"")
        .doesNotContain("<script>alert(1)</script>");
  }

  @Test
  void reviewPhotoFormBindsFilesForCustomer() throws Exception {
    String html =
        mvc.perform(get("/products/xe-thu").with(user(customer)))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(html).contains("enctype=\"multipart/form-data\"", "name=\"files\"");
    MockMultipartFile photo =
        new MockMultipartFile("files", "review.png", "image/png", new byte[] {1, 2});
    mvc.perform(
            multipart("/products/1/reviews")
                .file(photo)
                .with(user(customer))
                .with(csrf())
                .param("rating", "5")
                .param("content", "Ảnh xe đã nhận"))
        .andExpect(redirectedUrl("/products/1#reviews"));
    verify(reviews)
        .create(
            eq(1L),
            argThat(
                form ->
                    form.getFiles() != null
                        && form.getFiles().size() == 1
                        && "review.png".equals(form.getFiles().getFirst().getOriginalFilename())));
  }

  @Test
  void selectedColorDeterminesAvailableStockAndPurchaseButton() throws Exception {
    String red =
        mvc.perform(get("/products/xe-thu?mau=red"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(red).contains("Tồn kho: 0").containsPattern("<button[^>]*disabled");
    String black =
        mvc.perform(get("/products/xe-thu?mau=black"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    assertThat(black)
        .contains("Tồn kho: 3")
        .containsPattern("<input[^>]*name=\"quantity\"[^>]*max=\"3\"");
    assertThat(black).doesNotContainPattern("<button[^>]*disabled");
  }

  @Test
  void noColorsHidesPicker() throws Exception {
    when(products.get(anyString(), anyBoolean()))
        .thenReturn(
            new ProductDto(
                product.id(),
                product.sku(),
                product.name(),
                product.slug(),
                product.type(),
                product.brand(),
                product.category(),
                product.price(),
                5,
                product.status(),
                product.thumbnailUrl(),
                0L,
                product.createdAt(),
                product.updatedAt(),
                true,
                "",
                Map.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                0,
                0));
    mvc.perform(get("/products/xe-thu"))
        .andExpect(status().isOk())
        .andExpect(
            content()
                .string(
                    org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("<legend>Màu sắc</legend>"))));
  }

  @Test
  void formLoginPersistsSessionAndLogoutNeedsCsrf() throws Exception {
    MvcResult result =
        mvc.perform(
                post("/login")
                    .with(csrf())
                    .param("username", "customer1")
                    .param("password", "password123"))
            .andExpect(status().is3xxRedirection())
            .andExpect(redirectedUrl("/cart"))
            .andReturn();
    MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
    assertThat(session.getAttribute("SPRING_SECURITY_CONTEXT")).isNotNull();
    mvc.perform(get("/orders").session(session)).andExpect(status().isOk());
    mvc.perform(post("/logout").session(session)).andExpect(status().isForbidden());
    mvc.perform(post("/logout").session(session).with(csrf()))
        .andExpect(status().is3xxRedirection());
  }

  @Test
  void customerBlockedFromAdminAndGuestRedirectedToLogin() throws Exception {
    mvc.perform(get("/admin").with(user(customer))).andExpect(status().isForbidden());
    mvc.perform(get("/checkout"))
        .andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login"));
  }

  @Test
  void adminPagesAndMenuUseOneManagementRole() throws Exception {
    for (String path : List.of("/admin", "/admin/products", "/admin/products/new",
        "/admin/products/1/edit", "/admin/orders", "/admin/orders/1", "/admin/users", "/admin/analytics")) {
      mvc.perform(get(path).with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
      mvc.perform(get(path).with(user("legacy").roles("SELLER"))).andExpect(status().isForbidden());
    }
    String html = mvc.perform(get("/admin").with(user("admin").roles("ADMIN"))).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("href=\"/admin/users\"", "href=\"/admin/analytics\"", "href=\"/admin/business/quotes\"")
        .doesNotContain("action=\"/admin/reindex\"", "href=\"/admin/business/ai-audit\"");
  }

  @Test
  void analyticsShowsProductNameAndUsesSlugLink() throws Exception {
    Product viewedProduct = new Product();
    viewedProduct.setId(440L);
    viewedProduct.setName("Xe máy điện mẫu");
    viewedProduct.setSlug("xe-may-dien-mau");
    viewedProduct.setStatus(ProductStatus.ACTIVE);
    when(analytics.topProducts(any(), any(), anyInt()))
        .thenReturn(List.of(new TrackingAnalyticsService.Count(440L, 5),
            new TrackingAnalyticsService.Count(999L, 1)));
    when(productRepository.findAllById(any()))
        .thenReturn(List.of(viewedProduct));

    String html = mvc.perform(get("/admin/analytics")
            .with(user("admin").roles("ADMIN")))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("Xe máy điện mẫu", "href=\"/products/xe-may-dien-mau\"",
        "ID 440", "Sản phẩm không còn trong danh mục", "ID 999");
    assertThat(html).doesNotContain("/products/440", "/products/999");
  }

  @Test
  void adminSeesAllPages() throws Exception {
    for (String path : List.of("/admin", "/admin/products", "/admin/users", "/admin/analytics"))
      mvc.perform(get(path).with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
  }

  @Test
  void customerFormsAndValidation() throws Exception {
    when(auth.me(any()))
        .thenReturn(
            new UserDto(
                1L,
                "customer1",
                "test@example.com",
                "Khách",
                "0901234567",
                "HCM",
                "ROLE_CUSTOMER",
                true));
    for (String path : List.of("/checkout", "/orders", "/orders/1", "/profile"))
      mvc.perform(get(path).with(user(customer))).andExpect(status().isOk());
    mvc.perform(
            post("/checkout")
                .with(user(customer))
                .with(csrf())
                .param("requestId", UUID.randomUUID().toString())
                .param("orderType", "RETAIL")
                .param("paymentMethod", "CASH")
                .param("customerName", "")
                .param("phone", "abc")
                .param("address", ""))
        .andExpect(status().isOk())
        .andExpect(view().name("order/checkout"));
    verify(checkout, never()).place(any());
  }

  @Test
  void postsRejectCsrfAndPassSelectedColor() throws Exception {
    mvc.perform(
            post("/cart/add")
                .param("productId", "1")
                .param("quantity", "1")
                .param("colorCode", "red"))
        .andExpect(status().isForbidden());
    mvc.perform(
            post("/cart/add")
                .with(csrf())
                .param("productId", "1")
                .param("quantity", "1")
                .param("colorCode", "red"))
        .andExpect(redirectedUrl("/cart"));
    verify(cart).add(new CartRequests.Item(1L, 1, "red"));
  }

  @Test
  void sessionApiRequiresCsrf() throws Exception {
    MockHttpSession session = new MockHttpSession();
    session.setAttribute(
        "SPRING_SECURITY_CONTEXT",
        new SecurityContextImpl(
            UsernamePasswordAuthenticationToken.authenticated(
                customer, null, customer.getAuthorities())));
    mvc.perform(
            post("/api/track/link")
                .session(session)
                .contentType("application/json")
                .content("{\"anonymousId\":\"" + UUID.randomUUID() + "\"}"))
        .andExpect(status().isForbidden());
    mvc.perform(
            post("/api/track/link")
                .session(session)
                .with(csrf())
                .contentType("application/json")
                .content("{\"anonymousId\":\"" + UUID.randomUUID() + "\"}"))
        .andExpect(status().isOk());
    verify(tracking).link(eq(1L), any(), isNull());
  }

  @Test
  void adminProductFormUsesValidatedServiceInsteadOfDeletedRestCrud() throws Exception {
    when(products.save(isNull(), any())).thenReturn(product);
    mvc.perform(
            post("/admin/products/save")
                .with(user("seller").roles("ADMIN"))
                .with(csrf())
                .param("thumbnailUrl", "https://res.cloudinary.com/example/image/upload/helmet.png")
                .param("description", "Mũ bảo hiểm có thông tin đầy đủ")
                .param("sku", "NEW-HELMET")
                .param("name", "Mũ mới")
                .param("slug", "mu-moi")
                .param("type", "ACCESSORY")
                .param("brandId", "1")
                .param("categoryId", "1")
                .param("price", "100000")
                .param("stockQuantity", "3")
                .param("specs", "size=M\nmaterial=ABS")
                .param("colors", "Đỏ|red|#cc2222|/art/helmet.svg||2"))
        .andExpect(redirectedUrl("/admin/products"));
    verify(products)
        .save(
            isNull(),
            argThat(
                r ->
                    r.specs().get("size").equals("M")
                        && r.colors().getFirst().code().equals("red")));
  }

  

  @Test
  void trackingProofCookieAlsoAccompaniesMvcForms() throws Exception {
    UUID anonymous = UUID.randomUUID(), session = UUID.randomUUID();
    when(tracking.consent(any(), isNull()))
        .thenReturn(
            new TrackingService.ConsentResult(anonymous.toString(), true, "proof-for-test"));
    MockHttpServletResponse response =
        mvc.perform(
                post("/api/track/consent")
                    .header("X-Requested-With", "MotoShop")
                    .contentType("application/json")
                    .content(
                        "{\"anonymousId\":\""
                            + anonymous
                            + "\",\"sessionId\":\""
                            + session
                            + "\",\"consent\":true}"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse();
    assertThat(response.getHeaders("Set-Cookie"))
        .anySatisfy(
            c -> assertThat(c).contains("MOTOSHOP_TRACKING=proof-for-test", "Path=/;", "HttpOnly"));
    assertThat(response.getHeaders("Set-Cookie"))
        .anySatisfy(c -> assertThat(c).contains("Path=/api;", "Max-Age=0"));
  }

  @Test
  void checkoutJavaBeanPreservesRequestIdAndIgnoresClientPrice() throws Exception {
    UUID requestId = UUID.randomUUID();
    mvc.perform(
            post("/checkout")
                .with(user(customer))
                .with(csrf())
                .param("requestId", requestId.toString())
                .param("orderType", "RETAIL")
                .param("paymentMethod", "CASH")
                .param("customerName", "Nguyễn Văn A")
                .param("phone", "0901234567")
                .param("address", "TP HCM")
                .param("note", "Giao buổi sáng")
                .param("price", "1")
                .param("totalAmount", "1")
                .param("userId", "999"))
        .andExpect(redirectedUrl("/orders/1"));
    verify(checkout)
        .place(
            new CheckoutForm(
                requestId,
                OrderType.RETAIL,
                "CASH",
                "Nguyễn Văn A",
                "0901234567",
                "TP HCM",
                "Giao buổi sáng"));
  }

  @Test
  void registerJavaBeanBindsOnlyPublicRegistrationFields() throws Exception {
    mvc.perform(
            post("/register")
                .with(csrf())
                .param("username", "new_customer")
                .param("email", "new@example.test")
                .param("password", "password123")
                .param("fullName", "Khách mới")
                .param("phone", "0901234567")
                .param("address", "HCM")
                .param("role", "ROLE_ADMIN")
                .param("enabled", "true"))
        .andExpect(redirectedUrl("/login"));
    verify(auth)
        .register(
            new RegisterRequest(
                "new_customer",
                "new@example.test",
                "password123",
                "Khách mới",
                "0901234567",
                "HCM"));
    clearInvocations(auth);
    mvc.perform(
            post("/register")
                .with(csrf())
                .param("username", "!")
                .param("email", "bad-email")
                .param("password", "123")
                .param("fullName", ""))
        .andExpect(view().name("account/register"));
    verify(auth, never()).register(any());
  }

  @Test
  void profileJavaBeanKeepsValidationAndAuthenticatedOwner() throws Exception {
    mvc.perform(
            post("/profile")
                .with(user(customer))
                .with(csrf())
                .param("fullName", "Tên mới")
                .param("phone", "0901234567")
                .param("address", "Địa chỉ mới")
                .param("userId", "999"))
        .andExpect(redirectedUrl("/profile"));
    verify(auth)
        .updateProfile(eq(customer), eq(new ProfileForm("Tên mới", "0901234567", "Địa chỉ mới")));
    clearInvocations(auth);
    mvc.perform(
            post("/profile")
                .with(user(customer))
                .with(csrf())
                .param("fullName", "Tên mới")
                .param("phone", "invalid"))
        .andExpect(view().name("account/profile"));
    verify(auth, never()).updateProfile(any(), any());
  }

  @Test
  void reviewJavaBeanKeepsProductAndContent() throws Exception {
    mvc.perform(
            post("/products/1/reviews")
                .with(user(customer))
                .with(csrf())
                .param("rating", "5")
                .param("content", "Sản phẩm tốt"))
        .andExpect(redirectedUrl("/products/1#reviews"));
    verify(reviews)
        .create(
            eq(1L),
            argThat(
                review -> review.getRating() == 5 && review.getContent().equals("Sản phẩm tốt")));
  }

  @Test
  void newCustomerAndStorePagesRenderWithThymeleaf() throws Exception {
    when(businessQueries.mine(anyString())).thenReturn(List.of());
    for (String path :
        List.of(
            "/account/addresses",
            "/account/returns",
            "/account/warranties",
            "/account/quotes")) {
      mvc.perform(get(path).with(user(customer)))
          .andExpect(status().isOk())
          .andExpect(content().contentTypeCompatibleWith("text/html"));
    }
    for (String path :
        List.of(
            "/admin/business/inventory",
            "/admin/business/returns",
            "/admin/business/warranties",
            "/admin/business/quotes", "/admin/business/promotions", "/admin/business/prices")) {
      mvc.perform(get(path).with(user("seller").roles("ADMIN")))
          .andExpect(status().isOk())
          .andExpect(content().contentTypeCompatibleWith("text/html"));
    }
    mvc.perform(get("/admin/references/brands").with(user("admin").roles("ADMIN")))
        .andExpect(status().isOk());
  }

  

  @Test
  void newBusinessPagesRespectRoles() throws Exception {
    mvc.perform(get("/account/addresses").with(user("seller").roles("ADMIN")))
        .andExpect(status().isForbidden());
    mvc.perform(get("/admin/business/variants").with(user(customer)))
        .andExpect(status().isForbidden());
    mvc.perform(get("/admin/business/ai-audit").with(user(customer)))
        .andExpect(status().isForbidden());
    mvc.perform(get("/admin/references/brands").with(user(customer)))
        .andExpect(status().isForbidden());
  }

  private void managementOrder(String status, String method, String received) {
    OrderDto.Item item = new OrderDto.Item(1L, "Xe quản lý", "red", "Đỏ", new BigDecimal("100"),
        1, new BigDecimal("100"), 11L, 12L, "SKU-RED", null, BigDecimal.ZERO, false, 12, ProductType.MOTORBIKE, "Đỏ");
    OrderDto order = new OrderDto(1L, 1L, "RETAIL", status, "CASH", "Người nhận", "0900000000", "Địa chỉ",
        "", new BigDecimal("100"), BigDecimal.ZERO, Instant.now(), List.of(item), method,
        BigDecimal.ZERO, null, null, null, false, null, "WEB");
    when(orders.admin(1L)).thenReturn(order);
    when(storeBusiness.adminOrderCash(1L)).thenReturn(new BigDecimal(received));
  }

  @Test
  void orderPageOffersOnlyNextStatesAndCollectsOnlyAdditionalCash() throws Exception {
    managementOrder("NEW", "DELIVERY", "20");
    when(storeBusiness.vehiclesForOrder(1L)).thenReturn(List.of(
        new StoreBusinessService.OrderVehicle(51L,12L,"FRAME-RED","ENGINE-RED","AVAILABLE",null),
        new StoreBusinessService.OrderVehicle(52L,99L,"OTHER-FRAME","OTHER-ENGINE","AVAILABLE",null)));
    String html = mvc.perform(get("/admin/orders/1").with(user("admin").roles("ADMIN")))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("value=\"CONFIRMED\"", "value=\"CANCELLED\"", "name=\"amount\"", "min=\"1\"", "max=\"80\"", "value=\"80\"", "FRAME-RED", "/admin/orders/1/assign-vehicle")
        .doesNotContain("value=\"DONE\"", "value=\"SHIPPING\"", "OTHER-FRAME", "/orders/1/failure", "/orders/1/receive-failed", "/orders/1/inspect-failed");
    mvc.perform(post("/admin/business/orders/1/cash").with(user("admin").roles("ADMIN")).with(csrf())
        .param("amount","60").param("expectedReceived","20"))
        .andExpect(redirectedUrl("/admin/orders/1")).andExpect(flash().attributeExists("message"));
    verify(storeBusiness).collectCash(1L,new BigDecimal("60"),new BigDecimal("20"));
  }

  @Test
  void pickupOrderAssignsVehicleInPlaceAndKeepsServerErrorsOnOrderPage() throws Exception {
    managementOrder("CONFIRMED", "PICKUP", "0");
    String html = mvc.perform(get("/admin/orders/1").with(user("admin").roles("ADMIN")))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("value=\"READY_FOR_PICKUP\"").doesNotContain("value=\"SHIPPING\"", "value=\"DONE\"");
    mvc.perform(post("/admin/orders/1/assign-vehicle").with(user("admin").roles("ADMIN")).with(csrf())
        .param("itemId","11").param("unitId","51"))
        .andExpect(redirectedUrl("/admin/orders/1"));
    verify(storeBusiness).assignOrderVehicle(1L,11L,51L);
    mvc.perform(post("/admin/orders/1/assign-vehicle").with(user(customer)).with(csrf())
        .param("itemId","11").param("unitId","51"))
        .andExpect(status().isForbidden());
    when(orders.transition(1L,OrderStatus.DONE)).thenThrow(vn.motoshop.exception.ApiException.conflict("Cần ghi nhận đủ tiền mặt"));
    mvc.perform(post("/admin/orders/1/status").with(user("admin").roles("ADMIN")).with(csrf()).param("status","DONE"))
        .andExpect(redirectedUrl("/admin/orders/1")).andExpect(flash().attribute("error","Cần ghi nhận đủ tiền mặt"));
  }

  @Test
  void cashValidationAndCancellationRefundUseRemainingReceivedMoney() throws Exception {
    managementOrder("CANCELLED", "DELIVERY", "100");
    when(storeBusiness.ledger(1L)).thenReturn(List.of(new StoreBusinessService.Ledger(2L,"CASH_REFUND",new BigDecimal("30"),Instant.now())));
    String html = mvc.perform(get("/admin/orders/1").with(user("admin").roles("ADMIN")))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("max=\"70\"", "/orders/1/refund", "Đơn đã kết thúc.")
        .doesNotContain("/orders/1/cash", "name=\"status\"", "/orders/1/assign-vehicle");
    mvc.perform(post("/admin/business/orders/1/cash").with(user("admin").roles("ADMIN")).with(csrf()).param("amount","-1"))
        .andExpect(redirectedUrl("/admin/orders/1")).andExpect(flash().attributeExists("error"));
    verify(storeBusiness,never()).collectCash(anyLong(),any(),any());
  }

  @Test
  void deliveryRecoveryShowsOnlyActionsForCurrentStage() throws Exception {
    managementOrder("DELIVERY_FAILED", "DELIVERY", "0");
    String html = mvc.perform(get("/admin/orders/1").with(user("admin").roles("ADMIN")))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("/orders/1/receive-failed").doesNotContain("/orders/1/failure", "/orders/1/inspect-failed");
    managementOrder("RETURN_INSPECTION", "DELIVERY", "0");
    html = mvc.perform(get("/admin/orders/1").with(user("admin").roles("ADMIN")))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("/orders/1/inspect-failed").doesNotContain("/orders/1/failure", "/orders/1/receive-failed");
  }

  @Test
  void checkoutFailureKeepsCustomerInputAndRequestId() throws Exception {
    UUID requestId = UUID.randomUUID();
    when(checkout.place(any())).thenThrow(vn.motoshop.exception.ApiException.conflict("Sản phẩm vừa hết hàng"));
    String html = mvc.perform(post("/checkout").with(user(customer)).with(csrf())
        .param("requestId", requestId.toString()).param("orderType", "RETAIL")
        .param("paymentMethod", "CASH").param("customerName", "Nguyễn Văn A")
        .param("phone", "0901234567").param("address", "TP HCM"))
        .andExpect(status().isOk()).andExpect(view().name("order/checkout"))
        .andReturn().getResponse().getContentAsString();
    assertThat(html).contains("Sản phẩm vừa hết hàng", requestId.toString(), "Nguyễn Văn A");
  }

  @Test
  void motorbikeCheckoutStartsWithPickupInsteadOfSubmittingDelivery() throws Exception {
    mvc.perform(get("/checkout").with(user(customer)))
        .andExpect(model().attribute("pickupOnly", true))
        .andExpect(model().attribute("form", org.hamcrest.Matchers.hasProperty("fulfillmentMethod", org.hamcrest.Matchers.is("PICKUP"))));
  }

  @Test
  void cancelledOrderDoesNotOfferCustomerCancellationAgain() throws Exception {
    OrderDto order = new OrderDto(1L, 1L, "RETAIL", "CANCELLED", "CASH", "Khách",
        "0901234567", "HCM", "", BigDecimal.TEN, BigDecimal.ZERO, Instant.now(), List.of());
    when(orders.mine(1L)).thenReturn(order);
    String html = mvc.perform(get("/orders/1").with(user(customer))).andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString();
    assertThat(html).doesNotContain("action=\"/orders/1/cancel\"");
  }

  @Test
  void electricTileUsesCategoryIdInsteadOfKeywordSearch() throws Exception {
    when(references.categories(anyInt(), anyInt())).thenReturn(new PageResponse<>(
        List.of(new ProductDto.ReferenceDto(77L, "Xe điện", "xe-dien")), 0, 100, 1, 1));
    String html = mvc.perform(get("/")).andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString();
    assertThat(html).contains("href=\"/motorcycles?category=77\"");
    assertThat(html).doesNotContain("/search?q=xe+");
  }

  @Test
  void adminOrderListRendersCustomerSnapshotWhenOrdersExist() throws Exception {
    User buyer = new User();
    buyer.setId(2L);
    Order order = new Order();
    order.setId(13L);
    order.setUser(buyer);
    order.setCustomerName("Nguyễn Minh Thành");
    order.setOrderType("RETAIL");
    order.setStatus("DONE");
    order.setTotalAmount(new BigDecimal("12000000"));
    order.setCreatedAt(Instant.now());
    when(orders.all(anyInt(), anyInt())).thenReturn(
        new PageResponse<>(List.of(OrderSummaryDto.from(order)), 0, 20, 1, 1));
    String html = mvc.perform(get("/admin/orders").with(user("admin").roles("ADMIN")))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("Nguyễn Minh Thành", "12.000.000", "/admin/orders/13");
  }

  @Test
  void highValueChatDraftPreselectsPickup() throws Exception {
    UUID id = UUID.randomUUID();
    ChatOrderService.View draft = new ChatOrderService.View(id, Instant.now().plusSeconds(900),
        new ChatOrderService.Quote(List.of(), new BigDecimal("30000000"), BigDecimal.ZERO, true),
        null, "Nhận tại cửa hàng");
    when(chatOrders.pending()).thenReturn(List.of(draft));
    String html = mvc.perform(get("/account/chat-orders/" + id).with(user(customer)))
        .andExpect(status().isOk())
        .andExpect(model().attribute("form", org.hamcrest.Matchers.hasProperty(
            "fulfillmentMethod", org.hamcrest.Matchers.is("PICKUP"))))
        .andReturn().getResponse().getContentAsString();
    assertThat(html).contains("Xác nhận thành đơn hàng", "highValueAcknowledged");
  }

  @Test
  void accessoryChatDraftAllowsDelivery() throws Exception {
    UUID id = UUID.randomUUID();
    ChatOrderService.View draft = new ChatOrderService.View(id, Instant.now().plusSeconds(900),
        new ChatOrderService.Quote(List.of(), BigDecimal.TEN, BigDecimal.ZERO, false), null, "Tiền mặt");
    when(chatOrders.pending()).thenReturn(List.of(draft));
    mvc.perform(get("/account/chat-orders/" + id).with(user(customer)))
        .andExpect(status().isOk())
        .andExpect(model().attribute("form", org.hamcrest.Matchers.hasProperty(
            "fulfillmentMethod", org.hamcrest.Matchers.is("DELIVERY"))));
  }

  @Test
  void removedAdminScreensAreNotExposedInNavigationOrAsPages() throws Exception {
    String html = mvc.perform(get("/admin/business/inventory").with(user("admin").roles("ADMIN")))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    for (String resource : List.of("reviews", "outbox", "media", "ai-audit")) {
      assertThat(html).doesNotContain("href=\"/admin/business/" + resource + "\"");
      mvc.perform(get("/admin/business/" + resource).with(user("admin").roles("ADMIN")))
          .andExpect(status().isNotFound());
    }
  }

  @Test
  void promotionEditUsesSavedFieldsAndNamedProductChoices() throws Exception {
    Map<String,Object> promotion = new HashMap<>();
    promotion.put("id", 7L); promotion.put("product_id", 1L);
    promotion.put("name", "Ưu đãi cuối tuần"); promotion.put("type", "PERCENTAGE");
    promotion.put("discount_value", BigDecimal.TEN); promotion.put("active", true);
    promotion.put("product_name", "Honda Vision");
    promotion.put("start_at", java.sql.Timestamp.from(Instant.parse("2026-12-01T00:00:00Z")));
    promotion.put("end_at", java.sql.Timestamp.from(Instant.parse("2026-12-10T00:00:00Z")));
    when(businessQueries.admin(eq("promotions"), anyInt())).thenReturn(List.of(promotion));
    when(commerce.choices()).thenReturn(Map.of("products", List.of(Map.of("id",1L,"name","Honda Vision")),
        "variants",List.of(),"customers",List.of()));
    String html = mvc.perform(get("/admin/business/promotions").with(user("admin").roles("ADMIN")))
        .andExpect(status().isOk()).andExpect(view().name("admin/promotions"))
        .andReturn().getResponse().getContentAsString();
    assertThat(html).contains("Chương trình khuyến mãi", "Honda Vision", "Lưu thay đổi", "2026-12-01T07:00")
        .doesNotContain("Mã cần sửa", "<h2>promotions</h2>");
  }

  @Test
  void profitUsesNamedFiguresAndSelectedDateRange() throws Exception {
    when(commerce.profit(any(),any())).thenReturn(Map.of("net_sales",new BigDecimal("1200000"),
        "known_cost",new BigDecimal("800000"),"unknown_cost_lines",0L,"complete",true,"profit",new BigDecimal("400000")));
    String html = mvc.perform(get("/admin/business/profit").param("from","2026-12-01").param("to","2026-12-03")
        .with(user("admin").roles("ADMIN"))).andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString();
    assertThat(html).contains("Lợi nhuận gộp", "400.000 ₫").doesNotContain("net_sales", "unknown_cost_lines");
    verify(commerce).profit(Instant.parse("2026-11-30T17:00:00Z"),Instant.parse("2026-12-03T17:00:00Z"));
  }

  @Test
  void invalidPromotionReturnsToFormWithReadableError() throws Exception {
    mvc.perform(post("/admin/business/promotions").with(user("admin").roles("ADMIN")).with(csrf())
        .param("productId","1").param("name","").param("discount","-1"))
        .andExpect(redirectedUrl("/admin/business/promotions"))
        .andExpect(flash().attributeExists("error"));
    verify(storeBusiness,never()).promotion(any(),any(),any(),any(),any(),any(),any(),any(),any(),anyBoolean());
  }
  @Test
  void inventoryRendersRowActionsAndTopOnlyCreateDialogs() throws Exception {
    Map<String,Object> row=new HashMap<>();
    row.put("id",1L);row.put("product_id",1L);row.put("product_name","Honda Vision");
    row.put("product_type","MOTORBIKE");row.put("name","Cao cấp");row.put("sku","VISION-RED");
    row.put("color_name","Đỏ");row.put("color_code","red");row.put("size",null);
    row.put("price",new BigDecimal("32000000.00"));row.put("average_cost",new BigDecimal("28000000"));
    row.put("stock_quantity",0);row.put("active",true);row.put("warranty_months",24);
    when(inventory.search(eq("variants"),anyString(),anyBoolean(),anyInt())).thenReturn(new InventoryPageService.Listing(List.of(row),1,0,1));
    String html=mvc.perform(get("/admin/business/inventory").with(user("admin").roles("ADMIN")))
        .andExpect(status().isOk()).andExpect(view().name("admin/inventory")).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("Hàng hóa và nhập kho","VISION-RED","32.000.000 ₫","28.000.000 ₫","data-open=\"edit-1\"","/admin/business/variants/1/visibility");
    assertThat(java.util.regex.Pattern.compile("<table\\b").matcher(html).results().count()).isEqualTo(1);
    assertThat(html).doesNotContain("href=\"/admin/business/vehicles\"","href=\"/admin/business/receipts\"");
  }

  @Test
  void customerPriceAndGiftAreShownUsingCheckoutOffer() throws Exception {
    when(promotionDisplay.products(anyList())).thenReturn(Map.of(product.id(),new PromotionDisplayService.Display(product.price(),product.price().subtract(BigDecimal.TEN),"Tặng 1 × Mũ bảo hiểm","Ưu đãi")));
    String html=mvc.perform(get("/products")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("<del","Tặng 1 × Mũ bảo hiểm");
  }

  @Test
  void quoteRequestRequiresCustomerAndValidInput() throws Exception {
    mvc.perform(post("/account/quote-requests").with(user(customer)).with(csrf()).param("variantId","1").param("message","Tôi cần báo giá phiên bản màu đỏ"))
        .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/account/quotes"));
    verify(quoteRequests).request(any(QuoteRequestForm.class));
    mvc.perform(post("/account/quote-requests").with(user("admin").roles("ADMIN")).with(csrf()).param("variantId","1").param("message","Xin báo giá"))
        .andExpect(status().isForbidden());
  }

  @Test
  void vehicleAndTransferFormsValidateOnlyFieldsUsedByTheirOperations() throws Exception {
    mvc.perform(post("/admin/business/vehicles").with(user("admin").roles("ADMIN")).with(csrf())
        .param("variantId","1").param("chassisNumber","FRAME-001").param("engineNumber","ENGINE-001"))
        .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/admin/business/inventory?section=vehicles"));
    verify(storeBusiness).receiveVehicle(1L,"FRAME-001","ENGINE-001",false);
    mvc.perform(post("/admin/business/variants/1/transfer").with(user("admin").roles("ADMIN")).with(csrf())
        .param("targetId","2").param("quantity","1"))
        .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/admin/business/inventory?section=variants"));
    verify(storeBusiness).transferStock(eq(1L),eq(2L),eq(1),anyList());
  }

  @Test
  void referenceCreateFormsIncludeCsrfForNormalBrowserSubmission() throws Exception {
    String html=mvc.perform(get("/admin/references/brands").with(user("admin").roles("ADMIN")))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    java.util.regex.Matcher forms=java.util.regex.Pattern.compile("<form[^>]*method=\"post\"[^>]*>.*?</form>",java.util.regex.Pattern.DOTALL).matcher(html);
    int count=0;while(forms.find()){assertThat(forms.group()).contains("name=\"_csrf\"");count++;}
    assertThat(count).isGreaterThanOrEqualTo(3);
  }

  @Test
  void productRowsDisplayActualEnumStatusRatherThanTreatingAllAsArchived() throws Exception {
    ProductDto active=spy(product),draft=spy(product),archived=spy(product);
    doReturn("LIVE-SKU").when(active).sku();doReturn(ProductStatus.ACTIVE).when(active).status();
    doReturn("DRAFT-SKU").when(draft).sku();doReturn(ProductStatus.DRAFT).when(draft).status();
    doReturn("HIDDEN-SKU").when(archived).sku();doReturn(ProductStatus.ARCHIVED).when(archived).status();
    when(products.list(any(),any(),any(),any(),any(),any(),anyInt(),anyInt(),anyString(),eq(true)))
        .thenReturn(new PageResponse<>(List.of(active,draft,archived),0,20,3,1));
    String html=mvc.perform(get("/admin/products").with(user("admin").roles("ADMIN")))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    java.util.regex.Matcher rows=java.util.regex.Pattern.compile("<tr>.*?</tr>",java.util.regex.Pattern.DOTALL).matcher(html);
    int checked=0;
    while(rows.find()){
      String row=rows.group();
      if(row.contains("LIVE-SKU")){assertThat(row).contains("<td>Đang bán</td>").doesNotContain("<td>Đã ẩn</td>");checked++;}
      if(row.contains("DRAFT-SKU")){assertThat(row).contains("<td>Nháp</td>");checked++;}
      if(row.contains("HIDDEN-SKU")){assertThat(row).contains("<td>Đã ẩn</td>");checked++;}
    }
    assertThat(checked).isEqualTo(3);
  }

  @Test
  void productActiveCheckboxFiltersBeforePagingAndSurvivesNextPageLinks() throws Exception {
    when(products.list(any(),any(),any(),any(),any(),any(),anyInt(),anyInt(),anyString(),eq(false)))
        .thenReturn(new PageResponse<>(List.of(product),0,20,45,3));
    String html=mvc.perform(get("/admin/products").with(user("admin").roles("ADMIN"))
        .param("q","vision").param("activeOnly","true"))
        .andExpect(status().isOk()).andExpect(model().attribute("activeOnly",true))
        .andReturn().getResponse().getContentAsString();
    verify(products).list(isNull(),isNull(),isNull(),isNull(),isNull(),eq("vision"),eq(0),eq(20),eq("newest"),eq(false));
    assertThat(html).contains("Chỉ hiện sản phẩm đang bán","checked=\"checked\"","activeOnly=true");
  }

  @Test
  void completedOrderShowsVehicleSelectorsAndVisibleAfterSaleShortcut() throws Exception {
    OrderDto.Item item=new OrderDto.Item(1L,"Xe đã mua","red","Đỏ",product.price(),1,product.price(),11L,21L,"BIKE-RED",null,BigDecimal.ZERO,false,24,ProductType.MOTORBIKE,"Tiêu chuẩn");
    OrderDto completed=new OrderDto(1L,1L,"RETAIL","DONE","CASH","Khách","0901234567","Nhận tại cửa hàng",null,product.price(),BigDecimal.ZERO,Instant.now(),List.of(item));
    when(orders.mine(1L)).thenReturn(completed);
    when(commerce.customerOrderVehicles(1L)).thenReturn(List.of(Map.of("id",44L,"order_item_id",11L,"chassis_number","FRAME-OWN","engine_number","ENGINE-OWN")));
    String html=mvc.perform(get("/orders/1").with(user(customer))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("href=\"#after-sales\"","Yêu cầu bảo hành","name=\"vehicleUnitIds\"","name=\"vehicleUnitId\"","FRAME-OWN","value=\"44\"","selected=\"selected\"")
        .doesNotContain("Mã xe trả (nếu có)","Mã xe bảo hành");
  }

  @Test
  void returnFailureKeepsRealReasonOnOwnedOrderInsteadOfBrokenItemsPage() throws Exception {
    when(storeBusiness.requestReturn(eq(11L),eq(1),anyString(),anyList())).thenThrow(vn.motoshop.exception.ApiException.conflict("Chọn đủ xe cần trả theo số khung"));
    when(storeBusiness.customerOrderForItem(11L)).thenReturn(1L);
    mvc.perform(post("/account/items/11/return").with(user(customer)).with(csrf()).param("quantity","1").param("reason","Xe cần trả"))
        .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/orders/1#after-sales"))
        .andExpect(flash().attribute("error","Chọn đủ xe cần trả theo số khung"));
  }

  @Test
  void invalidWarrantyFormReturnsToOwnedOrderAndValidFormShowsSuccess() throws Exception {
    when(storeBusiness.customerOrderForItem(11L)).thenReturn(1L);
    mvc.perform(post("/account/items/11/warranty").with(user(customer)).with(csrf()).param("vehicleUnitId","44").param("issue",""))
        .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/orders/1#after-sales"));
    verify(storeBusiness,never()).warranty(anyLong(),any(),anyString());
    mvc.perform(post("/account/items/11/warranty").with(user(customer)).with(csrf()).param("vehicleUnitId","44").param("issue","Đèn báo lỗi"))
        .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/account/warranties"))
        .andExpect(flash().attribute("message",org.hamcrest.Matchers.containsString("Đã gửi yêu cầu bảo hành")));
    verify(storeBusiness).warranty(11L,44L,"Đèn báo lỗi");
  }

  @Test
  void oldBrokenItemsLinkRecoversToCustomerOrders() throws Exception {
    mvc.perform(get("/account/items").with(user(customer))).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/orders"));
  }

  @Test
  void chatHistoryIsHiddenUntilCustomerUsesItsOwnButton() throws Exception {
    String html=mvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("id=\"chat-history-toggle\"","aria-expanded=\"false\"","aria-controls=\"chat-history\"");
    java.util.regex.Matcher history=java.util.regex.Pattern.compile("<div[^>]*id=\"chat-history\"[^>]*>").matcher(html);
    assertThat(history.find()).isTrue();assertThat(history.group()).contains("hidden");
  }

  @Test
  void inventoryVehiclesAndStockEachRenderOnlyTheirOwnTable() throws Exception {
    Map<String,Object> vehicle=new HashMap<>();
    vehicle.put("id",44L);vehicle.put("product_name","Honda Vision");vehicle.put("variant_name","Đỏ");
    vehicle.put("chassis_number","FRAME-ONLY");vehicle.put("engine_number","ENGINE-ONLY");
    vehicle.put("status","AVAILABLE");vehicle.put("acquisition_cost",new BigDecimal("28000000"));vehicle.put("order_item_id",null);
    when(inventory.search(eq("vehicles"),anyString(),anyBoolean(),anyInt())).thenReturn(new InventoryPageService.Listing(List.of(vehicle),1,0,1));
    when(inventory.search(eq("stock"),anyString(),anyBoolean(),anyInt())).thenReturn(new InventoryPageService.Listing(List.of(Map.of("id",91L,"sku","STOCK-ONLY","quantity",2,"reason","STOCK_RECEIPT")),1,0,1));
    for(String section:List.of("vehicles","stock")){
      String html=mvc.perform(get("/admin/business/inventory").param("section",section).with(user("admin").roles("ADMIN")))
          .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
      assertThat(java.util.regex.Pattern.compile("<table\\b").matcher(html).results().count()).isEqualTo(1);
      if(section.equals("vehicles"))assertThat(html).contains("FRAME-ONLY").doesNotContain("STOCK-ONLY");
      else assertThat(html).contains("STOCK-ONLY").doesNotContain("FRAME-ONLY");
    }
  }

  @Test
  void archivedProductOffersRestoreInsteadOfArchiveOrEdit() throws Exception {
    ProductDto archived=spy(product);doReturn(ProductStatus.ARCHIVED).when(archived).status();
    when(products.list(any(),any(),any(),any(),any(),any(),anyInt(),anyInt(),anyString(),eq(true))).thenReturn(new PageResponse<>(List.of(archived),0,20,1,1));
    String html=mvc.perform(get("/admin/products").with(user("admin").roles("ADMIN"))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("/admin/products/1/restore","Mở bán lại").doesNotContain("/admin/products/1/archive","/admin/products/1/edit");
    mvc.perform(post("/admin/products/1/restore").with(user("admin").roles("ADMIN")).with(csrf())).andExpect(redirectedUrl("/admin/products"));verify(products).restore(1L);
    mvc.perform(post("/admin/products/1/restore").with(user(customer)).with(csrf())).andExpect(status().isForbidden());
  }

  @Test
  void fullyRefundedReturnHasNoSecondRefundFormAndPartialRefundDefaultsToRemainder() throws Exception {
    Map<String,Object> row=new HashMap<>();row.put("id",7L);row.put("order_id",1L);row.put("product_name_snapshot","Xe đã trả");row.put("reason","Xe lỗi");row.put("quantity",1);row.put("status","REFUNDED");
    row.put("refund_amount",new BigDecimal("75000000"));row.put("refund_paid",new BigDecimal("75000000"));row.put("refund_remaining",BigDecimal.ZERO);row.put("refund_payable",BigDecimal.ZERO);
    when(businessQueries.admin(eq("returns"),anyInt())).thenReturn(List.of(row));
    String full=mvc.perform(get("/admin/business/returns").with(user("admin").roles("ADMIN"))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(full).contains("Đã hoàn đủ tiền").doesNotContain("/admin/business/returns/7/refund");
    row.put("refund_paid",new BigDecimal("25000000"));row.put("refund_remaining",new BigDecimal("50000000"));row.put("refund_payable",new BigDecimal("50000000"));
    String partial=mvc.perform(get("/admin/business/returns").with(user("admin").roles("ADMIN"))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(partial).contains("Chưa hoàn đủ tiền","/admin/business/returns/7/refund","value=\"50000000\"","max=\"50000000\"");
  }

  @Test
  void counterPreviewReturnsServerCalculatedPayableAndRequiresAdmin() throws Exception {
    when(counterSales.preview(anyList())).thenReturn(new BigDecimal("216"));
    String body="[{\"productId\":1,\"variantId\":11,\"quantity\":2}]";
    mvc.perform(post("/admin/business/counter/preview").with(user("admin").roles("ADMIN")).with(csrf()).contentType("application/json").content(body))
        .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(216));
    mvc.perform(post("/admin/business/counter/preview").with(user(customer)).with(csrf()).contentType("application/json").content(body)).andExpect(status().isForbidden());
  }


  @Test
  void existingPurchasedReviewRendersEditorAndUpdatesInsteadOfCreatingDuplicate() throws Exception {
    when(reviews.mineForProduct(1L)).thenReturn(new ManagedReviewDto(
        "2-1", 1L, 4, "Nội dung đã đánh giá", List.of(), Instant.now(), null, false, null, null, null));
    String html = mvc.perform(get("/products/1").with(user(customer)))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("/products/1/reviews/edit", "Cập nhật đánh giá", "Nội dung đã đánh giá")
        .doesNotContain("action=\"/products/1/reviews\"");
    mvc.perform(post("/products/1/reviews/edit").with(user(customer)).with(csrf())
            .param("rating", "5").param("content", "Nội dung cập nhật"))
        .andExpect(redirectedUrl("/products/1#reviews"))
        .andExpect(flash().attribute("message", "Đã cập nhật đánh giá"));
    verify(reviews).editForProduct(eq(1L), argThat(form -> form.getRating()==5
        && form.getContent().equals("Nội dung cập nhật")));
    verify(reviews, never()).create(anyLong(), any());
  }

  @Test
  void duplicateReviewShowsReadableMessageInsteadOf409Page() throws Exception {
    when(reviews.create(eq(1L), any())).thenThrow(vn.motoshop.exception.ApiException.conflict("Bạn đã đánh giá sản phẩm này"));
    mvc.perform(post("/products/1/reviews").with(user(customer)).with(csrf())
            .param("rating", "5").param("content", "Xe tốt"))
        .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/products/1#reviews"))
        .andExpect(flash().attribute("error", "Bạn đã đánh giá sản phẩm này"));
  }

  @Test
  void reviewFormRequiresCompletedPurchaseAndHiddenReviewCannotBeEdited() throws Exception {
    when(reviews.canReview(1L)).thenReturn(false);
    String unpurchased = mvc.perform(get("/products/1").with(user(customer)))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(unpurchased).contains("Bạn có thể đánh giá sau khi đơn mua sản phẩm này đã hoàn thành.")
        .doesNotContain("action=\"/products/1/reviews\"");
    when(reviews.canReview(1L)).thenReturn(true);
    when(reviews.mineForProduct(1L)).thenReturn(new ManagedReviewDto(
        "2-1", 1L, 4, "Đánh giá bị ẩn", List.of(), Instant.now(), null, true, "Lý do", null, null));
    String hidden = mvc.perform(get("/products/1").with(user(customer)))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(hidden).contains("Đánh giá của bạn đã bị ẩn.")
        .doesNotContain("action=\"/products/1/reviews/edit\"");
  }

  @Test
  void invalidReviewDoesNotReachServiceAndCustomerCannotEditWithoutCsrf() throws Exception {
    mvc.perform(post("/products/1/reviews").with(user(customer)).with(csrf())
            .param("rating", "6").param("content", ""))
        .andExpect(redirectedUrl("/products/1#reviews")).andExpect(flash().attributeExists("error"));
    mvc.perform(post("/products/1/reviews/edit").with(user(customer))
            .param("rating", "5").param("content", "Xe tốt"))
        .andExpect(status().isForbidden());
    verify(reviews, never()).create(anyLong(), any());
    verify(reviews, never()).editForProduct(anyLong(), any());
  }

  @Test
  void productEditorExposesMainGalleryAndColorUploadsAndRequiresImageAndDescription() throws Exception {
    String html = mvc.perform(get("/admin/products/new").with(user("admin").roles("ADMIN")))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("data-image-editor=\"thumbnailUrl\"", "data-image-editor=\"gallery\"",
        "id=\"product-color-editor\"", "/js/admin-product-editor.js", "name=\"specs\"", "name=\"features\"",
        "name=\"compatibleModels\"", "name=\"seoTitle\"", "name=\"seoDescription\"");
    mvc.perform(post("/admin/products/save").with(user("admin").roles("ADMIN")).with(csrf())
            .param("sku", "NO-IMAGE").param("name", "Sản phẩm thiếu ảnh").param("slug", "no-image")
            .param("type", "ACCESSORY").param("brandId", "1").param("categoryId", "1")
            .param("price", "100000").param("stockQuantity", "0"))
        .andExpect(view().name("admin/product-form"))
        .andExpect(model().attributeHasFieldErrors("form", "thumbnailUrl", "description"));
    verify(products, never()).save(any(), any());
  }

  @Test
  void catalogUploadRequiresAdminAndCsrfAndReturnsRealServiceUrl() throws Exception {
    when(currentUser.id()).thenReturn(1L);
    when(media.upload(any(), eq("CATALOG"), eq(1L))).thenReturn(Map.of("url", "https://res.cloudinary.com/test/image/upload/helmet.png"));
    MockMultipartFile image = new MockMultipartFile("file", "helmet.png", "image/png", new byte[]{1,2});
    mvc.perform(multipart("/api/admin/media").file(image).with(user("admin").roles("ADMIN")).with(csrf()))
        .andExpect(status().isOk()).andExpect(jsonPath("$.url").value("https://res.cloudinary.com/test/image/upload/helmet.png"));
    mvc.perform(multipart("/api/admin/media").file(image).with(user(customer)).with(csrf()))
        .andExpect(status().isForbidden());
    MockHttpSession session = new MockHttpSession();
    session.setAttribute("SPRING_SECURITY_CONTEXT", new SecurityContextImpl(
        new UsernamePasswordAuthenticationToken(customer, null, customer.getAuthorities())));
    mvc.perform(multipart("/api/admin/media").file(image).session(session).with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
  }
}
