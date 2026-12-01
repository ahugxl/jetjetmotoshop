package vn.motoshop.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;
import vn.motoshop.exception.ApiException;

public class WebLoginRateFilter extends OncePerRequestFilter {
  private final AuthRateLimiter limiter;

  public WebLoginRateFilter(AuthRateLimiter limiter) {
    this.limiter = limiter;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !request.getMethod().equals("POST")
        || !(request.getServletPath().equals("/login")
            || request.getServletPath().equals("/register"));
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    if (!limiter.allowRequest(request.getRemoteAddr())) {
      response.sendError(429);
      return;
    }
    if (request.getServletPath().equals("/login")) {
      try {
        limiter.checkLogin(
            java.util.Objects.toString(request.getParameter("username"), "")
                .toLowerCase(java.util.Locale.ROOT),
            request.getRemoteAddr());
      } catch (ApiException ex) {
        response.sendError(429);
        return;
      }
    }
    chain.doFilter(request, response);
  }
}
