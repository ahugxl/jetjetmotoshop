package vn.motoshop.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.filter.OncePerRequestFilter;

// Không là bean/Component: tránh được Boot đăng ký thêm thành servlet filter toàn cục.
public class JwtAuthenticationFilter extends OncePerRequestFilter {
  private final JwtService jwt;
  private final CustomUserDetailsService users;
  private final SecurityErrorHandler errors;

  public JwtAuthenticationFilter(
      JwtService jwt, CustomUserDetailsService users, SecurityErrorHandler errors) {
    this.jwt = jwt;
    this.users = users;
    this.errors = errors;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return request
        .getRequestURI()
        .substring(request.getContextPath().length())
        .startsWith("/api/auth/");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String header = request.getHeader("Authorization");
    if (header != null) {
      try {
        if (!header.startsWith("Bearer ") || header.length() > 8192)
          throw new IllegalArgumentException();
        // Nạp lại SQL mỗi request; JWT chỉ cung cấp ID, không quyết định quyền hiện tại.
        ShopPrincipal user = users.loadById(jwt.userId(header.substring(7)));
        if (!user.isEnabled()
            || !jwt.credentialsValid(header.substring(7), user.getCredentialsChangedAt()))
          throw new IllegalArgumentException();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(
            new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        SecurityContextHolder.setContext(context);
      } catch (JwtException | IllegalArgumentException | UsernameNotFoundException ex) {
        SecurityContextHolder.clearContext();
        errors.write(
            request, response, 401, "Phiên không hợp lệ, đã hết hạn hoặc tài khoản bị khóa");
        return;
      }
    }
    chain.doFilter(request, response);
  }
}
