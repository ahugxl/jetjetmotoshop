package vn.motoshop.security;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.expression.method.*;
import org.springframework.security.access.hierarchicalroles.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.motoshop.dto.*;
import vn.motoshop.service.*;

class AdminStage9Test {
  AnnotationConfigApplicationContext context;

  @Configuration
  @EnableMethodSecurity
  static class Config {

    @Bean
    JdbcTemplate jdbc() {
      return mock(JdbcTemplate.class);
    }

    @Bean
    SalesDashboardService dashboard(JdbcTemplate j) {
      return new SalesDashboardService(j);
    }

    @Bean
    static MethodSecurityExpressionHandler handler() {
      DefaultMethodSecurityExpressionHandler h = new DefaultMethodSecurityExpressionHandler();
      h.setRoleHierarchy(RoleHierarchyImpl.fromHierarchy(""));
      return h;
    }
  }

  @BeforeEach
  void setup() {
    context = new AnnotationConfigApplicationContext(Config.class);
    clearInvocations(context.getBean(JdbcTemplate.class));
  }

  @AfterEach
  void cleanup() {
    SecurityContextHolder.clearContext();
    context.close();
  }

  void role(String role) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                "demo", "", List.of(new SimpleGrantedAuthority(role))));
  }

  @Test
  void customerCannotBypassControllerForSales() {
    role("ROLE_CUSTOMER");
    assertThatThrownBy(
            () ->
                context
                    .getBean(SalesDashboardService.class)
                    .get(Instant.now().minusSeconds(60), Instant.now()))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    verifyNoInteractions(context.getBean(JdbcTemplate.class));
  }

  @Test
  void salesRejectsReversedAndExcessiveWindows() {
    Instant now = Instant.now();
    assertThatThrownBy(() -> SalesDashboardService.validate(now, now))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> SalesDashboardService.validate(now.minus(Duration.ofDays(181)), now))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatCode(() -> SalesDashboardService.validate(now.minus(Duration.ofDays(180)), now))
        .doesNotThrowAnyException();
  }
}
