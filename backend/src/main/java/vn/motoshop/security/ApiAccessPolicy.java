package vn.motoshop.security;

import java.util.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.*;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;

@Component
public class ApiAccessPolicy {
  public enum Access {
    PUBLIC,
    AUTHENTICATED,
    CUSTOMER,
    ADMIN
  }

  public record Rule(HttpMethod method, String pattern, Access access) {
    public RequestMatcher matcher() {
      return PathPatternRequestMatcher.withDefaults().matcher(method, pattern);
    }

    public AuthorizationManager<RequestAuthorizationContext> manager() {
      if (access == Access.PUBLIC) return SingleResultAuthorizationManager.permitAll();
      if (access == Access.AUTHENTICATED) return AuthenticatedAuthorizationManager.authenticated();
      AuthorityAuthorizationManager<RequestAuthorizationContext> manager =
          AuthorityAuthorizationManager.<RequestAuthorizationContext>hasRole(access.name());
      return manager;
    }
  }

  private final List<Rule> rules;

  public ApiAccessPolicy() {
    ArrayList<ApiAccessPolicy.Rule> r = new ArrayList<Rule>();
    for (String p :
        List.of("/api/auth/register", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout"))
      r.add(new Rule(HttpMethod.POST, p, Access.PUBLIC));
    for (String p :
        List.of(
            "/api/products",
            "/api/products/*",
            "/api/products/semantic-search",
            "/api/products/*/variants",
            "/api/products/*/fitments",
            "/api/recommendations",
            "/api/media/urls")) r.add(new Rule(HttpMethod.GET, p, Access.PUBLIC));
    for (String p :
        List.of("/api/track/events", "/api/track/consent", "/api/chat"))
      r.add(new Rule(HttpMethod.POST, p, Access.PUBLIC));
    r.add(new Rule(HttpMethod.GET, "/api/chat/history", Access.PUBLIC));
    r.add(new Rule(HttpMethod.DELETE, "/api/chat/*", Access.PUBLIC));
    r.add(new Rule(HttpMethod.POST, "/api/track/link", Access.AUTHENTICATED));
    r.add(new Rule(HttpMethod.POST, "/api/me/password", Access.AUTHENTICATED));
    r.add(new Rule(HttpMethod.GET, "/api/me", Access.AUTHENTICATED));
    r.add(new Rule(HttpMethod.PATCH, "/api/me", Access.AUTHENTICATED));
    r.add(new Rule(HttpMethod.DELETE, "/api/me/tracking", Access.AUTHENTICATED));
    for (String p :
        List.of(
            "/api/me/addresses",
            "/api/me/addresses/*",
            "/api/me/wishlist",
            "/api/me/wishlist/*",
            "/api/me/reviews",
            "/api/me/reviews/*",
            "/api/me/chat-orders",
            "/api/me/chat-orders/*",
            "/api/me/media/reviews/*",
            "/api/me/chat-orders/*/confirm",
            "/api/me/commerce/*",
            "/api/me/commerce/*/**",
            "/api/me/commerce-vehicles",
            "/api/order-items/*/returns",
            "/api/order-items/*/warranty",
            "/api/me/returns",
            "/api/me/warranty")) r.add(new Rule(null, p, Access.CUSTOMER));
    for (String p :
        List.of(
            "/api/orders/*/cash-ledger",
            "/api/orders/*/documents",
            "/api/orders/*/vehicles",
            "/api/orders/*/applied-promotions"))
      r.add(new Rule(HttpMethod.GET, p, Access.AUTHENTICATED));
    r.add(new Rule(null, "/api/admin/import/**", Access.ADMIN));
    r.add(new Rule(HttpMethod.POST, "/api/admin/ai/reindex", Access.ADMIN));
    for (String p :
        List.of(
            "/api/admin/references/**",
            "/api/admin/ai/audit",
            "/api/admin/commerce-reconciliation",
            "/api/admin/commerce-reconciliation/**",
            "/api/admin/media",
            "/api/admin/media/**",
            "/api/admin/commerce/*",
            "/api/admin/commerce/*/**",
            "/api/admin/commerce-profit",
            "/api/admin/commerce-choices",
            "/api/admin/products/*/**",
            "/api/admin/orders/*/**",
            "/api/admin/variants/*/**",
            "/api/admin/vehicle-units",
            "/api/admin/vehicle-units/*/**",
            "/api/admin/warranty",
            "/api/admin/warranty/*/**",
            "/api/admin/returns",
            "/api/admin/returns/*/**",
            "/api/admin/promotions",
            "/api/admin/promotions/*",
            "/api/admin/stock-movements",
            "/api/admin/outbox",
            "/api/admin/outbox/*/retry",
            "/api/admin/reviews",
            "/api/admin/reviews/*",
            "/api/admin/reviews/*/reply")) r.add(new Rule(null, p, Access.ADMIN));
    rules = List.copyOf(r);
  }

  public List<Rule> rules() {
    return rules;
  }

  public Optional<Rule> match(jakarta.servlet.http.HttpServletRequest request) {
    return rules.stream().filter(r -> r.matcher().matches(request)).findFirst();
  }
}
