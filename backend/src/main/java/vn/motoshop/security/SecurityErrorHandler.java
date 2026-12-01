package vn.motoshop.security;

import java.util.*;

import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.*;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import vn.motoshop.dto.ApiError;

@Component
public class SecurityErrorHandler implements AuthenticationEntryPoint, AccessDeniedHandler {
  private final ObjectMapper json;

  public SecurityErrorHandler(ObjectMapper json) {
    this.json = json;
  }

  public void write(
      HttpServletRequest request, HttpServletResponse response, int status, String message)
      throws IOException {
    if (response.isCommitted()) return;
    response.setStatus(status);
    response.setContentType("application/json");
    response.setCharacterEncoding("UTF-8");
    response
        .getWriter()
        .write(
            json.writeValueAsString(
                new ApiError(
                    Instant.now(),
                    status,
                    HttpStatus.valueOf(status).getReasonPhrase(),
                    message,
                    request.getRequestURI(),
                    List.of())));
  }

  @Override
  public void commence(
      HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
      throws IOException {
    write(request, response, 401, "Vui lòng đăng nhập hoặc làm mới phiên");
  }

  @Override
  public void handle(
      HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex)
      throws IOException {
    write(request, response, 403, "Bạn không có quyền thực hiện thao tác này");
  }
}
