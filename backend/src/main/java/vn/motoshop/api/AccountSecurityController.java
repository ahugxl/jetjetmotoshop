package vn.motoshop.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.service.AccountSecurityService;

@RestController
public class AccountSecurityController {
  private final AccountSecurityService service;

  public AccountSecurityController(AccountSecurityService service) {
    this.service = service;
  }

  public record Change(
      @NotBlank @Size(max = 72) String oldPassword,
      @NotBlank @Size(min = 8, max = 72) String newPassword) {}

  @PostMapping("/api/me/password")
  public void change(@RequestBody @Valid Change body) {
    service.changePassword(body.oldPassword(), body.newPassword());
  }

}
