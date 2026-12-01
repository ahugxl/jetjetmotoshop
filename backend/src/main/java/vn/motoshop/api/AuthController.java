package vn.motoshop.api;

import jakarta.servlet.http.*;
import jakarta.servlet.http.Cookie;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.dto.LoginRequest;
import vn.motoshop.dto.RegisterRequest;
import vn.motoshop.dto.TokenResponse;
import vn.motoshop.dto.UserDto;
import vn.motoshop.service.AuthService;
import vn.motoshop.service.RefreshTokenService;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
  public static final String COOKIE = "MOTOSHOP_REFRESH";
  private final vn.motoshop.service.TrackingService tracking;
  private final AuthService auth;
  private final RefreshTokenService refresh;
  private final boolean secure;
  private final Duration ttl;

  public AuthController(
      AuthService auth,
      vn.motoshop.service.TrackingService tracking,
      RefreshTokenService refresh,
      @Value("${app.security.cookie-secure:false}") boolean secure,
      @Value("${app.security.refresh-ttl}") Duration ttl) {
    this.auth = auth;
    this.tracking = tracking;
    this.refresh = refresh;
    this.secure = secure;
    this.ttl = ttl;
  }

  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  public UserDto register(@RequestBody @Valid RegisterRequest request) {
    return auth.register(request);
  }

  @PostMapping("/login")
  public TokenResponse login(
      @RequestBody @Valid LoginRequest request,
      HttpServletRequest http,
      HttpServletResponse response) {
    RefreshTokenService.Session session = auth.login(request, http.getRemoteAddr());
    String proof = null;
    if (http.getCookies() != null)
      for (Cookie cookie : http.getCookies())
        if (cookie.getName().equals(TrackingController.COOKIE))
          proof = cookie.getValue();
    try {
      tracking.link(session.response().user().id(), request.anonymousId(), proof);
    } catch (RuntimeException ex) {
      /* Analytics lỗi không làm đăng nhập thành công trở thành lỗi. */
    }
    return respond(session, response);
  }

  @PostMapping("/refresh")
  public TokenResponse refresh(
      @CookieValue(name = COOKIE, required = false) String raw, HttpServletResponse response) {
    return respond(refresh.rotate(raw), response);
  }

  @PostMapping("/logout")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void logout(
      @CookieValue(name = COOKIE, required = false) String raw, HttpServletResponse response) {
    refresh.revoke(raw);
    cookie(response, "", Duration.ZERO);
    // Ngăn lịch sử guest sau logout bị gộp vào tài khoản trước trên máy dùng chung.
    response.addHeader(
        HttpHeaders.SET_COOKIE,
        ResponseCookie.from(TrackingController.COOKIE, "")
            .httpOnly(true)
            .secure(secure)
            .sameSite("Strict")
            .path("/")
            .maxAge(Duration.ZERO)
            .build()
            .toString());
    // Clear the old SPA-scoped cookie as well, so upgrades also remove its browser proof.
    response.addHeader(
        HttpHeaders.SET_COOKIE,
        ResponseCookie.from(TrackingController.COOKIE, "")
            .httpOnly(true)
            .secure(secure)
            .sameSite("Strict")
            .path("/api")
            .maxAge(Duration.ZERO)
            .build()
            .toString());
  }

  private TokenResponse respond(RefreshTokenService.Session session, HttpServletResponse response) {
    cookie(response, session.refreshToken(), ttl);
    response.setHeader("Cache-Control", "no-store");
    response.setHeader("Pragma", "no-cache");
    return session.response();
  }

  private void cookie(HttpServletResponse response, String raw, Duration age) {
    response.addHeader(
        HttpHeaders.SET_COOKIE,
        ResponseCookie.from(COOKIE, raw)
            .httpOnly(true)
            .secure(secure)
            .sameSite("Strict")
            .path("/api/auth")
            .maxAge(age)
            .build()
            .toString());
  }
}
