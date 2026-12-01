package vn.motoshop.security;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import jakarta.servlet.http.Cookie;
import java.io.Serializable;
import java.time.*;
import java.util.*;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.json.JsonMapper;
import vn.motoshop.api.AuthController;
import vn.motoshop.entity.User;
import vn.motoshop.repository.RefreshTokenRepository;
import vn.motoshop.repository.UserRepository;
import vn.motoshop.service.DemoUserSeeder;
import vn.motoshop.service.ProductFacade;
import vn.motoshop.service.RefreshTokenService;
import vn.motoshop.service.UserAdminService;

@org.springframework.test.annotation.DirtiesContext(
    classMode = org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@vn.motoshop.config.CloudDatabaseTest
class SecurityIntegrationTest {
  static final String PASSWORD = UUID.randomUUID() + "-test";
  static final String SECRET =
      Base64.getEncoder()
          .encodeToString(
              UUID.randomUUID().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));

  @DynamicPropertySource
  static void config(DynamicPropertyRegistry r) {
    vn.motoshop.config.ExternalTestDatabases.configure(r, SecurityIntegrationTest.class);
    r.add("spring.ai.model.embedding", () -> "none");
    r.add("app.vector.enabled", () -> false);
    r.add("app.security.jwt-secret", () -> SECRET);
    r.add("app.security.seed-demo-users", () -> true);
    r.add("app.security.demo-users-password", () -> PASSWORD);
    r.add("app.security.cookie-secure", () -> true);
  }

  @Autowired org.springframework.context.ApplicationContext context;
  @Autowired MockMvc mvc;
  @Autowired org.springframework.security.web.FilterChainProxy springSecurityFilterChain;
  @Autowired JwtService jwt;
  @Autowired UserRepository users;
  @Autowired RefreshTokenRepository tokens;
  @Autowired AuthRateLimiter limiter;
  @Autowired JdbcTemplate jdbc;
  @Autowired RefreshTokenService refreshService;
  @Autowired PasswordEncoder passwordEncoder;
  @Autowired DemoUserSeeder seeder;
  @Autowired ApiAccessPolicy policy;
  @Autowired RequestMappingHandlerMapping requestMappingHandlerMapping;
  @Autowired ProductFacade facade;
  @Autowired UserAdminService adminUsers;
  final JsonMapper json = JsonMapper.builder().build();

  @BeforeEach
  void resetLimitsAndFixtures() {
    limiter.clear();
    jdbc.update("update users set enabled=true,role='ROLE_CUSTOMER' where username='customer2'");
  }

  private record Session(String access, String refresh) {}

  private Session login(String username) throws Exception {
    MvcResult result =
        mvc.perform(
                post("/api/auth/login")
                    .contentType("application/json")
                    .content(
                        json.writeValueAsString(
                            Map.of("username", username, "password", PASSWORD))))
            .andExpect(status().isOk())
            .andReturn();
    String header = result.getResponse().getHeader("Set-Cookie");
    assertThat(header).isNotNull();
    return new Session(
        json.readTree(result.getResponse().getContentAsString()).get("accessToken").asText(),
        header.split(";", 2)[0].split("=", 2)[1]);
  }

  private String bearer(String username) {
    return "Bearer " + jwt.issue(users.findByUsernameIgnoreCase(username).orElseThrow().getId());
  }

  private MockHttpServletRequestBuilder refresh(String raw) {
    return post("/api/auth/refresh")
        .header("X-Requested-With", "MotoShop")
        .cookie(new Cookie(AuthController.COOKIE, raw));
  }

  private org.springframework.test.web.servlet.request.RequestPostProcessor webUser(
      String username) {
    return user(new ShopPrincipal(users.findByUsernameIgnoreCase(username).orElseThrow()));
  }

  @Test
  void acceptanceCustomerAndAdminRoles() throws Exception {
    SecurityIntegrationTest.Session customer = login("customer1");
    mvc.perform(get("/api/me"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.fieldErrors").isArray());
    mvc.perform(get("/admin").with(webUser("customer1"))).andExpect(status().isForbidden());
    mvc.perform(get("/admin").with(webUser("seller1"))).andExpect(status().isOk());
    mvc.perform(get("/admin").with(webUser("admin1"))).andExpect(status().isOk());
    mvc.perform(get("/admin/users").with(webUser("seller1"))).andExpect(status().isOk());
    mvc.perform(get("/admin/users").with(webUser("admin1")))
        .andExpect(status().isOk())
        .andExpect(
            content()
                .string(
                    org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("passwordHash"))));
    mvc.perform(get("/api/me").header("Authorization", "Bearer " + customer.access()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("customer1"));
  }

  @Test
  void registerNeverAcceptsRoleOrEnabledFromClient() throws Exception {
    Map<String, Serializable> body =
        Map.of(
            "username",
            "new_customer",
            "email",
            "new_customer@example.test",
            "password",
            PASSWORD,
            "fullName",
            "Khách mới",
            "role",
            "ROLE_ADMIN",
            "enabled",
            false);
    mvc.perform(
            post("/api/auth/register")
                .contentType("application/json")
                .content(json.writeValueAsString(body)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.role").value("ROLE_CUSTOMER"))
        .andExpect(jsonPath("$.enabled").value(true));
    User u = users.findByUsernameIgnoreCase("new_customer").orElseThrow();
    assertThat(passwordEncoder.matches(PASSWORD, u.getPasswordHash())).isTrue();
  }

  @Test
  void seedIsExplicitAndDoesNotResetExistingUsers() {
    long count = users.count();
    String hash = users.findByUsernameIgnoreCase("admin1").orElseThrow().getPasswordHash();
    seeder.run(new org.springframework.boot.DefaultApplicationArguments(new String[0]));
    assertThat(users.count()).isEqualTo(count);
    assertThat(users.findByUsernameIgnoreCase("admin1").orElseThrow().getPasswordHash())
        .isEqualTo(hash);
    assertThat(passwordEncoder.matches(PASSWORD, hash)).isTrue();
    assertThat(users.findByUsernameIgnoreCase("locked").orElseThrow().isEnabled()).isFalse();
    assertThatThrownBy(() -> new DemoUserSeeder(users, passwordEncoder, ""))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void lockedLoginAndExistingAccessAndRefreshAreRejected() throws Exception {
    mvc.perform(
            post("/api/auth/login")
                .contentType("application/json")
                .content(
                    json.writeValueAsString(Map.of("username", "locked", "password", PASSWORD))))
        .andExpect(status().isUnauthorized());
    SecurityIntegrationTest.Session customer = login("customer2");
    Long id = users.findByUsernameIgnoreCase("customer2").orElseThrow().getId();
    mvc.perform(
            post("/admin/users/" + id + "/enabled")
                .with(webUser("admin1"))
                .with(csrf())
                .param("enabled", "false"))
        .andExpect(status().is3xxRedirection());
    mvc.perform(get("/api/me").header("Authorization", "Bearer " + customer.access()))
        .andExpect(status().isUnauthorized());
    mvc.perform(refresh(customer.refresh())).andExpect(status().isUnauthorized());
    mvc.perform(
            post("/admin/users/" + id + "/enabled")
                .with(webUser("admin1"))
                .with(csrf())
                .param("enabled", "true"))
        .andExpect(status().is3xxRedirection());
    mvc.perform(get("/api/me").header("Authorization", "Bearer " + customer.access()))
        .andExpect(status().isOk());
  }

  @Test
  void changingRoleAffectsExistingAccessAndAdminCannotDisableOrDemoteSelf() throws Exception {
    SecurityIntegrationTest.Session customer = login("customer2");
    Long id = users.findByUsernameIgnoreCase("customer2").orElseThrow().getId();
    User admin = users.findByUsernameIgnoreCase("admin1").orElseThrow();
    mvc.perform(
            post("/admin/users/" + id + "/role")
                .with(webUser("admin1"))
                .with(csrf())
                .param("role", "ROLE_ADMIN"))
        .andExpect(status().is3xxRedirection());
    mvc.perform(get("/api/me").header("Authorization", "Bearer " + customer.access()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.role").value("ROLE_ADMIN"));
    mvc.perform(
            post("/admin/users/" + admin.getId() + "/enabled")
                .with(webUser("admin1"))
                .with(csrf())
                .param("enabled", "false"))
        .andExpect(status().isConflict());
    mvc.perform(
            post("/admin/users/" + admin.getId() + "/role")
                .with(webUser("admin1"))
                .with(csrf())
                .param("role", "ROLE_CUSTOMER"))
        .andExpect(status().isConflict());
  }

  @Test
  void expiredRefreshAndInvalidIssuerOrAudienceAreRejected() throws Exception {
    SecurityIntegrationTest.Session session = login("customer1");
    jdbc.update(
        "update refresh_token set created_at=current_timestamp-interval '8"
            + " days',expires_at=current_timestamp-interval '1 day' where token_hash=?",
        RefreshTokenService.hash(session.refresh()));
    mvc.perform(refresh(session.refresh())).andExpect(status().isUnauthorized());
    NimbusJwtEncoder encoder =
        NimbusJwtEncoder.withSecretKey(
                new javax.crypto.spec.SecretKeySpec(
                    Base64.getDecoder().decode(SECRET), "HmacSHA256"))
            .algorithm(MacAlgorithm.HS256)
            .build();
    for (List<String> values :
        List.of(List.of("other-issuer", "motoshop-api"), List.of("motoshop", "other-audience"))) {
      JwtClaimsSet claims =
          JwtClaimsSet.builder()
              .issuer(values.get(0))
              .subject(users.findByUsernameIgnoreCase("customer1").orElseThrow().getId().toString())
              .audience(List.of(values.get(1)))
              .issuedAt(Instant.now())
              .expiresAt(Instant.now().plusSeconds(600))
              .build();
      String token =
          encoder
              .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
              .getTokenValue();
      mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
          .andExpect(status().isUnauthorized());
    }
  }

  private String signed(String secret, Instant expiry) {
    NimbusJwtEncoder encoder =
        NimbusJwtEncoder.withSecretKey(
                new javax.crypto.spec.SecretKeySpec(
                    Base64.getDecoder().decode(secret), "HmacSHA256"))
            .algorithm(MacAlgorithm.HS256)
            .build();
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer("motoshop")
            .subject(users.findByUsernameIgnoreCase("customer1").orElseThrow().getId().toString())
            .audience(List.of("motoshop-api"))
            .issuedAt(expiry.minusSeconds(1800))
            .expiresAt(expiry)
            .build();
    return encoder
        .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
        .getTokenValue();
  }

  @Test
  void expiredWrongSignatureAndMalformedTokensFail() throws Exception {
    String wrong =
        Base64.getEncoder()
            .encodeToString(
                UUID.randomUUID().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    for (String token :
        List.of(
            signed(SECRET, Instant.now().minusSeconds(5)),
            signed(wrong, Instant.now().plusSeconds(600)),
            "invalid.jwt"))
      mvc.perform(get("/api/me").header("Authorization", "Bearer " + token))
          .andExpect(status().isUnauthorized())
          .andExpect(jsonPath("$.status").value(401));
  }

  @Test
  void refreshRotatesStoresOnlyHashAndLogoutRevokes() throws Exception {
    SecurityIntegrationTest.Session session = login("customer1");
    String hash = RefreshTokenService.hash(session.refresh());
    assertThat(
            jdbc.queryForObject(
                "select token_hash from refresh_token where token_hash=?", String.class, hash))
        .isEqualTo(hash)
        .isNotEqualTo(session.refresh());
    MvcResult rotated =
        mvc.perform(refresh(session.refresh())).andExpect(status().isOk()).andReturn();
    String cookie = rotated.getResponse().getHeader("Set-Cookie");
    assertThat(cookie)
        .contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/auth", "Max-Age=604800");
    String next = cookie.split(";", 2)[0].split("=", 2)[1];
    assertThat(next).isNotEqualTo(session.refresh());
    mvc.perform(refresh(session.refresh())).andExpect(status().isUnauthorized());
    mvc.perform(
            post("/api/auth/logout")
                .header("X-Requested-With", "MotoShop")
                .cookie(new Cookie(AuthController.COOKIE, next)))
        .andExpect(status().isNoContent())
        .andExpect(
            header().string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));
    mvc.perform(refresh(next)).andExpect(status().isUnauthorized());
  }

  @Test
  void simultaneousRefreshOnlySucceedsOnce() throws Exception {
    SecurityIntegrationTest.Session session = login("customer1");
    CyclicBarrier barrier = new CyclicBarrier(2);
    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      Callable<Boolean> task =
          () -> {
            barrier.await();
            try {
              refreshService.rotate(session.refresh());
              return true;
            } catch (vn.motoshop.exception.ApiException ex) {
              return false;
            }
          };
      Future<Boolean> a = pool.submit(task);
      Future<Boolean> b = pool.submit(task);
      assertThat(List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS)))
          .containsExactlyInAnyOrder(true, false);
    }
  }

  @Test
  void cookieEndpointsRequireHeaderAndCorsIsRestricted() throws Exception {
    SecurityIntegrationTest.Session s = login("customer1");
    for (String path : List.of("refresh", "logout"))
      mvc.perform(post("/api/auth/" + path).cookie(new Cookie(AuthController.COOKIE, s.refresh())))
          .andExpect(status().isForbidden())
          .andExpect(jsonPath("$.fieldErrors").isArray());
    mvc.perform(refresh(s.refresh()).header("Origin", "https://evil.example"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.status").value(403));
    mvc.perform(
            options("/api/auth/refresh")
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "X-Requested-With"))
        .andExpect(status().isOk())
        .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    mvc.perform(refresh(s.refresh()).header("Origin", "http://localhost:5173"))
        .andExpect(status().isOk());
  }

  @Test
  void bruteForceLimitsUsernameAndIpAndAuthEndpoint() throws Exception {
    for (int i = 0; i < 5; i++)
      mvc.perform(
              post("/api/auth/login")
                  .with(
                      r -> {
                        r.setRemoteAddr("192.0.2.5");
                        return r;
                      })
                  .contentType("application/json")
                  .content(
                      json.writeValueAsString(
                          Map.of("username", "customer1", "password", "wrong"))))
          .andExpect(status().isUnauthorized());
    mvc.perform(
            post("/api/auth/login")
                .with(
                    r -> {
                      r.setRemoteAddr("192.0.2.6");
                      return r;
                    })
                .contentType("application/json")
                .content(
                    json.writeValueAsString(Map.of("username", "customer1", "password", PASSWORD))))
        .andExpect(status().isTooManyRequests());
    mvc.perform(
            post("/api/auth/login")
                .with(
                    r -> {
                      r.setRemoteAddr("192.0.2.5");
                      return r;
                    })
                .contentType("application/json")
                .content(
                    json.writeValueAsString(Map.of("username", "customer2", "password", PASSWORD))))
        .andExpect(status().isTooManyRequests());
    for (int i = 0; i < 60; i++)
      mvc.perform(
              post("/api/auth/logout")
                  .with(
                      r -> {
                        r.setRemoteAddr("192.0.2.100");
                        return r;
                      })
                  .header("X-Requested-With", "MotoShop"))
          .andExpect(status().isNoContent());
    mvc.perform(
            post("/api/auth/logout")
                .with(
                    r -> {
                      r.setRemoteAddr("192.0.2.100");
                      return r;
                    })
                .header("X-Requested-With", "MotoShop"))
        .andExpect(status().isTooManyRequests());
  }

  @Test
  void methodSecurityCannotBeBypassedAndHierarchyWorks() {
    ShopPrincipal customer =
        new ShopPrincipal(users.findByUsernameIgnoreCase("customer1").orElseThrow());
    try {
      SecurityContextHolder.getContext()
          .setAuthentication(
              new UsernamePasswordAuthenticationToken(customer, null, customer.getAuthorities()));
      assertThatThrownBy(() -> facade.get("1", true))
          .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
      assertThatThrownBy(() -> adminUsers.list(0, 20))
          .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
      ShopPrincipal admin =
          new ShopPrincipal(users.findByUsernameIgnoreCase("admin1").orElseThrow());
      SecurityContextHolder.getContext()
          .setAuthentication(
              new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities()));
      assertThat(facade.get("1", true).id()).isEqualTo(1L);
    } finally {
      SecurityContextHolder.clearContext();
    }
  }

  record Matrix(String method, String path, Set<String> roles) {}

  static Stream<Matrix> matrix() {
    return Stream.of(
        new Matrix("GET", "/api/products", Set.of("GUEST", "CUSTOMER", "ADMIN")),
        new Matrix("GET", "/api/me", Set.of("CUSTOMER", "ADMIN")),
        new Matrix("POST", "/api/track/events", Set.of("GUEST", "CUSTOMER", "ADMIN")),
        new Matrix("GET", "/api/recommendations", Set.of("GUEST", "CUSTOMER", "ADMIN")),
        new Matrix("POST", "/api/chat", Set.of("GUEST", "CUSTOMER", "ADMIN")),
        new Matrix("POST", "/api/admin/import/products", Set.of("ADMIN")),
        new Matrix("POST", "/api/admin/ai/reindex", Set.of("ADMIN")));
  }

  @ParameterizedTest
  @MethodSource("matrix")
  void roleMatrix(Matrix row) throws Exception {
    for (String role : List.of("GUEST", "CUSTOMER", "ADMIN")) {
      MockHttpServletRequestBuilder request =
          org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request(
              org.springframework.http.HttpMethod.valueOf(row.method()), row.path());
      if (!role.equals("GUEST")) {
        request.with(user("matrix").roles(role));
        if (row.method().equals("POST"))
          request.with(
              org.springframework.security.test.web.servlet.request
                  .SecurityMockMvcRequestPostProcessors.csrf());
      }
      int expected = row.roles().contains(role) ? 200 : role.equals("GUEST") ? 401 : 403;
      int actual =
          org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(
                  new FuturePolicyProbe())
              .apply(
                  org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers
                      .springSecurity(springSecurityFilterChain))
              .build()
              .perform(request)
              .andReturn()
              .getResponse()
              .getStatus();
      assertThat(actual).as("%s %s as %s", row.method(), row.path(), role).isEqualTo(expected);
    }
  }

  @Test
  void everyApiMappingHasAnExplicitPolicyAndUnknownPathsDeny() throws Exception {
    assertThat(context.getBeansOfType(JwtAuthenticationFilter.class)).isEmpty();
    int checked = 0;
    for (Map.Entry<RequestMappingInfo, HandlerMethod> entry :
        requestMappingHandlerMapping.getHandlerMethods().entrySet()) {
      for (String pattern : entry.getKey().getPatternValues())
        if (pattern.startsWith("/api/")) {
          Set<RequestMethod> methods = entry.getKey().getMethodsCondition().getMethods();
          assertThat(methods).as(pattern).isNotEmpty();
          for (RequestMethod method : methods) {
            String concrete = pattern.replaceAll("\\{[^}]+}", "1");
            MockHttpServletRequest request =
                new org.springframework.mock.web.MockHttpServletRequest(method.name(), concrete);
            request.setServletPath(concrete);
            assertThat(policy.match(request)).as(method + " " + pattern).isPresent();
            checked++;
          }
        }
    }
    assertThat(checked).isGreaterThan(0);
    mvc.perform(get("/api/unclassified")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/unclassified").with(user("admin").roles("ADMIN")))
        .andExpect(status().isForbidden());
  }

  // Test-only probe isolates authorization from side effects of import/chat/reindex.
  @org.springframework.boot.test.context.TestComponent
  @RestController
  static class FuturePolicyProbe {
    @GetMapping({"/api/products", "/api/me", "/api/recommendations"})
    Map<String, String> read() {
      return Map.of("scope", "test-only");
    }

    @PostMapping({
      "/api/track/events",
      "/api/chat",
      "/api/admin/ai/reindex",
      "/api/admin/import/products"
    })
    Map<String, String> write() {
      return Map.of("scope", "test-only");
    }
  }
}
