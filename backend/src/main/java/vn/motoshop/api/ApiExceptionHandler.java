package vn.motoshop.api;

import java.util.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.time.Instant;
import org.slf4j.*;
import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.Authentication;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.*;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import vn.motoshop.dto.ApiError;
import vn.motoshop.exception.ApiException;

@RestControllerAdvice(basePackages = "vn.motoshop.api")
public class ApiExceptionHandler {
  private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

  private ResponseEntity<ApiError> response(
      HttpStatus status,
      String message,
      HttpServletRequest request,
      List<ApiError.FieldError> fields) {
    return ResponseEntity.status(status)
        .body(
            new ApiError(
                Instant.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                request.getRequestURI(),
                fields));
  }

  @ExceptionHandler(ApiException.class)
  ResponseEntity<ApiError> api(ApiException ex, HttpServletRequest request) {
    return response(ex.status(), ex.getMessage(), request, List.of());
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ApiError> validation(
      MethodArgumentNotValidException ex, HttpServletRequest request) {
    List<ApiError.FieldError> fields = new ArrayList<>();
    for (org.springframework.validation.FieldError fieldError :
        ex.getBindingResult().getFieldErrors()) {
      fields.add(new ApiError.FieldError(fieldError.getField(), fieldError.getDefaultMessage()));
    }
    return response(HttpStatus.BAD_REQUEST, "Dữ liệu không hợp lệ", request, fields);
  }

  @ExceptionHandler({
    IllegalArgumentException.class,
    ConstraintViolationException.class,
    HandlerMethodValidationException.class,
    MethodArgumentTypeMismatchException.class,
    HttpMessageNotReadableException.class,
    org.springframework.web.bind.MissingServletRequestParameterException.class
  })
  ResponseEntity<ApiError> invalid(Exception ex, HttpServletRequest request) {
    return response(
        HttpStatus.BAD_REQUEST, "Tham số hoặc nội dung yêu cầu không hợp lệ", request, List.of());
  }

  @ExceptionHandler({
    DataIntegrityViolationException.class,
    ObjectOptimisticLockingFailureException.class
  })
  ResponseEntity<ApiError> conflict(Exception ex, HttpServletRequest request) {
    return response(
        HttpStatus.CONFLICT,
        "Dữ liệu trùng hoặc đã thay đổi, vui lòng tải lại",
        request,
        List.of());
  }

  @ExceptionHandler(NoResourceFoundException.class)
  ResponseEntity<ApiError> missing(Exception ex, HttpServletRequest request) {
    return response(HttpStatus.NOT_FOUND, "Không tìm thấy đường dẫn", request, List.of());
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  ResponseEntity<ApiError> method(Exception ex, HttpServletRequest request) {
    return response(
        HttpStatus.METHOD_NOT_ALLOWED, "Phương thức không được hỗ trợ", request, List.of());
  }

  @ExceptionHandler(DataAccessException.class)
  ResponseEntity<ApiError> database(Exception ex, HttpServletRequest request) {
    return response(
        HttpStatus.SERVICE_UNAVAILABLE, "Kho dữ liệu tạm thời không khả dụng", request, List.of());
  }

  @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
  ResponseEntity<ApiError> denied(Exception ex, HttpServletRequest request) {
    Authentication auth =
        org.springframework.security.core.context.SecurityContextHolder.getContext()
            .getAuthentication();
    boolean anonymous =
        auth == null
            || !auth.isAuthenticated()
            || auth
                instanceof org.springframework.security.authentication.AnonymousAuthenticationToken;
    return response(
        anonymous ? HttpStatus.UNAUTHORIZED : HttpStatus.FORBIDDEN,
        anonymous ? "Vui lòng đăng nhập" : "Bạn không có quyền thực hiện thao tác này",
        request,
        List.of());
  }

  @ExceptionHandler(org.springframework.security.core.AuthenticationException.class)
  ResponseEntity<ApiError> unauthenticated(Exception ex, HttpServletRequest request) {
    return response(HttpStatus.UNAUTHORIZED, "Phiên không hợp lệ", request, List.of());
  }

  @ExceptionHandler(org.springframework.web.context.request.async.AsyncRequestNotUsableException.class)
  void disconnected(org.springframework.web.context.request.async.AsyncRequestNotUsableException exception) {
    log.debug("Client disconnected from an asynchronous response");
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ApiError> unexpected(Exception ex, HttpServletRequest request) {
    // Không log message DB vì có thể kèm URI hoặc thông tin nhạy cảm.
    log.error("Lỗi xử lý {}: {}", request.getRequestURI(), ex.getClass().getSimpleName());
    return response(
        HttpStatus.INTERNAL_SERVER_ERROR, "Có lỗi hệ thống, vui lòng thử lại", request, List.of());
  }
}
