package vn.motoshop.api;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.dto.ProfileForm;
import vn.motoshop.dto.UserDto;
import vn.motoshop.security.ShopPrincipal;
import vn.motoshop.service.AuthService;

@RestController
public class UserController {
  private final AuthService auth;

  public UserController(AuthService auth) {
    this.auth = auth;
  }

  @PatchMapping("/api/me")
  public UserDto update(
      @AuthenticationPrincipal ShopPrincipal user, @RequestBody @Valid ProfileForm request) {
    return auth.updateProfile(user, request);
  }

  @GetMapping("/api/me")
  public UserDto me(@AuthenticationPrincipal ShopPrincipal user) {
    return auth.me(user);
  }
}
