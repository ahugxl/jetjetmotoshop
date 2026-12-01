package vn.motoshop.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

public class AuthRequestFilter extends OncePerRequestFilter {
  private final AuthRateLimiter limiter;
  private final SecurityErrorHandler errors;

  public AuthRequestFilter(AuthRateLimiter limiter, SecurityErrorHandler errors) {
    this.limiter = limiter;
    this.errors = errors;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String path = request.getRequestURI().substring(request.getContextPath().length());
    if (path.startsWith("/api/auth/")) {
      // Không tin X-Forwarded-For khi chưa cấu hình proxy tin cậy.
      if (!limiter.allowRequest(request.getRemoteAddr())) {
        response.setHeader("Retry-After", "60");
        errors.write(request, response, 429, "Quá nhiều yêu cầu, vui lòng thử lại sau");
        return;
      }
      if ((path.equals("/api/auth/refresh") || path.equals("/api/auth/logout"))
          && !"MotoShop".equals(request.getHeader("X-Requested-With"))) {
        // Cookie được tự gửi nên cần header không thể thêm bằng HTML form cross-site;
        // kết hợp CORS origin cụ thể và SameSite=Strict, không coi header là bí mật.
        errors.write(request, response, 403, "Thiếu header xác nhận yêu cầu");
        return;
      }
    }
    chain.doFilter(request, response);
  }
}
