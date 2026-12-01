package vn.motoshop.security;

import vn.motoshop.entity.*;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.Objects;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.motoshop.repository.UserRepository;

public class SessionAccountFilter extends OncePerRequestFilter {
  private final UserRepository users;

  public SessionAccountFilter(UserRepository users) {
    this.users = users;
  }

  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication != null
        && authentication.getPrincipal() instanceof ShopPrincipal principal) {
      User user = users.findById(principal.getId()).orElse(null);
      boolean valid =
          user != null
              && user.isEnabled()
              && Objects.equals(
                  user.getCredentialsChangedAt(), principal.getCredentialsChangedAt());
      if (valid)
        valid =
            principal
                .getAuthorities()
                .contains(
                    new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        user.getRole()));
      if (!valid) {
        if (request.getSession(false) != null) request.getSession(false).invalidate();
        SecurityContextHolder.clearContext();
        if (request.getRequestURI().startsWith(request.getContextPath() + "/api/")) {
          response.sendError(
              HttpServletResponse.SC_UNAUTHORIZED, "Phiên đăng nhập đã hết hiệu lực");
        } else {
          response.sendRedirect(request.getContextPath() + "/login?expired");
        }
        return;
      }
    }
    chain.doFilter(request, response);
  }
}
