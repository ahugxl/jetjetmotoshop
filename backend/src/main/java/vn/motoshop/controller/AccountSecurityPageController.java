package vn.motoshop.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.motoshop.dto.PasswordForm;
import vn.motoshop.service.AccountSecurityService;

@Controller
@RequiredArgsConstructor
public class AccountSecurityPageController {
  private final AccountSecurityService accounts;

  @GetMapping("/account/password")
  @PreAuthorize("isAuthenticated()")
  public String change(Model model) {
    model.addAttribute("form", new PasswordForm());
    model.addAttribute("action", "change");
    return "account/password";
  }

  @PostMapping("/account/password")
  @PreAuthorize("isAuthenticated()")
  public String change(@Valid @ModelAttribute PasswordForm form, HttpServletRequest request) {
    accounts.changePassword(form.getOldPassword(), form.getNewPassword());
    request.getSession().invalidate();
    SecurityContextHolder.clearContext();
    return "redirect:/login?changed";
  }
}
