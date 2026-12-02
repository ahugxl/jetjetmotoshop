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
    when(commerce.choices()).thenReturn(Map.of("variants", List.of()));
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
        .andExpect(redirectedUrl("/products/1"));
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
    assertThat(html).contains("href=\"/admin/users\"", "href=\"/admin/analytics\"", "action=\"/admin/reindex\"");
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
        .andExpect(redirectedUrl("/products/1"));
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
            "/admin/business/variants",
            "/admin/business/returns",
            "/admin/business/warranties",
            "/admin/business/outbox")) {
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
  void orderPageOffersOnlyNextStatesAndCollectsCumulativeCash() throws Exception {
    managementOrder("NEW", "DELIVERY", "20");
    when(storeBusiness.vehiclesForOrder(1L)).thenReturn(List.of(
        new StoreBusinessService.OrderVehicle(51L,12L,"FRAME-RED","ENGINE-RED","AVAILABLE",null),
        new StoreBusinessService.OrderVehicle(52L,99L,"OTHER-FRAME","OTHER-ENGINE","AVAILABLE",null)));
    String html = mvc.perform(get("/admin/orders/1").with(user("admin").roles("ADMIN")))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertThat(html).contains("value=\"CONFIRMED\"", "value=\"CANCELLED\"", "name=\"amount\"", "min=\"20.01\"", "max=\"100\"", "FRAME-RED", "/admin/orders/1/assign-vehicle")
        .doesNotContain("value=\"DONE\"", "value=\"SHIPPING\"", "OTHER-FRAME", "/orders/1/failure", "/orders/1/receive-failed", "/orders/1/inspect-failed");
    mvc.perform(post("/admin/business/orders/1/cash").with(user("admin").roles("ADMIN")).with(csrf())
        .param("amount","60").param("expectedReceived","20"))
        .andExpect(redirectedUrl("/admin/orders/1")).andExpect(flash().attributeExists("message"));
    verify(storeBusiness).confirmCash(1L,new BigDecimal("60"),new BigDecimal("20"));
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
    verify(storeBusiness,never()).confirmCash(anyLong(),any(),any());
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
}
