package vn.motoshop.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import jakarta.servlet.http.HttpServletRequestWrapper;
import java.io.*;
import java.io.ByteArrayInputStream;
import org.springframework.web.filter.OncePerRequestFilter;

public class TrackingRequestFilter extends OncePerRequestFilter {
  private final TrackingRateLimiter rate;
  private final SecurityErrorHandler errors;

  public TrackingRequestFilter(TrackingRateLimiter rate, SecurityErrorHandler errors) {
    this.rate = rate;
    this.errors = errors;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws IOException, ServletException {
    String path = request.getRequestURI().substring(request.getContextPath().length());
    if (!request.getMethod().equals("POST") || !path.startsWith("/api/track/")) {
      chain.doFilter(request, response);
      return;
    }
    if (!rate.allow(request.getRemoteAddr())) {
      response.setHeader("Retry-After", "60");
      errors.write(request, response, 429, "Quá nhiều sự kiện tracking");
      return;
    }
    if (path.equals("/api/track/consent")
        && !"MotoShop".equals(request.getHeader("X-Requested-With"))) {
      errors.write(request, response, 403, "Thiếu header xác nhận consent");
      return;
    }
    byte[] body = request.getInputStream().readNBytes(65537);
    if (body.length > 65536) {
      errors.write(request, response, 413, "Lô sự kiện vượt 64 KiB");
      return;
    }
    HttpServletRequestWrapper wrapped =
        new HttpServletRequestWrapper(request) {
          @Override
          public ServletInputStream getInputStream() {
            ByteArrayInputStream input = new ByteArrayInputStream(body);
            return new ServletInputStream() {
              public int read() {
                return input.read();
              }

              public boolean isFinished() {
                return input.available() == 0;
              }

              public boolean isReady() {
                return true;
              }

              public void setReadListener(ReadListener listener) {
                throw new UnsupportedOperationException();
              }
            };
          }

          @Override
          public BufferedReader getReader() {
            return new BufferedReader(
                new InputStreamReader(getInputStream(), java.nio.charset.StandardCharsets.UTF_8));
          }
        };
    chain.doFilter(wrapped, response);
  }
}
