package vn.motoshop.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.motoshop.dto.*;
import vn.motoshop.dto.UserDto;
import vn.motoshop.security.ShopPrincipal;
import vn.motoshop.service.AuthService;

@Controller
@RequiredArgsConstructor
public class AccountController {
  private final AuthService authService;

  @GetMapping("/login")
  public String login() {
    return "account/login";
  }

  @GetMapping("/register")
  public String register(Model model) {
    model.addAttribute("form", new RegisterForm());
    return "account/register";
  }

  @PostMapping("/register")
  public String register(
      @Valid @ModelAttribute("form") RegisterForm form,
      BindingResult result,
      RedirectAttributes ra) {
    if (result.hasErrors()) return "account/register";
    try {
      authService.register(form.toRequest());
    } catch (vn.motoshop.exception.ApiException | IllegalArgumentException ex) {
      result.reject("register", ex.getMessage());
      return "account/register";
    }
    ra.addFlashAttribute("message", "Đăng ký thành công. Vui lòng đăng nhập.");
    return "redirect:/login";
  }

  @GetMapping("/profile")
  public String profile(@AuthenticationPrincipal ShopPrincipal user, Model model) {
    UserDto userDetails = authService.me(user);
    ProfileForm profileForm = new ProfileForm();
    profileForm.setFullName(userDetails.fullName());
    profileForm.setPhone(userDetails.phone());
    profileForm.setAddress(userDetails.address());
    model.addAttribute("form", profileForm);
    return "account/profile";
  }

  @PostMapping("/profile")
  public String profile(
      @AuthenticationPrincipal ShopPrincipal user,
      @Valid @ModelAttribute("form") ProfileForm form,
      BindingResult result,
      RedirectAttributes ra) {
    if (result.hasErrors()) return "account/profile";
    authService.updateProfile(user, form);
    ra.addFlashAttribute("message", "Đã cập nhật hồ sơ");
    return "redirect:/profile";
  }
}
