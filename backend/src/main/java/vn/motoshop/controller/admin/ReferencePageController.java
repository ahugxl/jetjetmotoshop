package vn.motoshop.controller.admin;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.dto.ReferenceForm;
import vn.motoshop.service.ReferenceAdminService;

@Controller
@RequestMapping("/admin/references")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class ReferencePageController {
  private final ReferenceAdminService references;

  @GetMapping("/{kind}")
  public String list(@PathVariable String kind, Model model) {
    model.addAttribute("kind", kind);
    model.addAttribute("references", references.list(kind));
    model.addAttribute("brands",references.list("brands"));
    model.addAttribute("categories",references.list("categories"));
    return "admin/references";
  }

  @PostMapping("/{kind}")
  public String create(
      @PathVariable String kind,
      @RequestParam(required = false) Long id,
      @Valid @ModelAttribute ReferenceForm form) {
    ReferenceAdminService.Input input =
        new ReferenceAdminService.Input(form.getName(), form.getSlug());
    if (id == null) references.create(kind, input);
    else references.update(kind, id, input);
    return "redirect:/admin/references/" + kind;
  }

  @ExceptionHandler({vn.motoshop.exception.ApiException.class,org.springframework.validation.BindException.class,org.springframework.dao.DataIntegrityViolationException.class})
  public String formError(Exception exception,org.springframework.web.servlet.mvc.support.RedirectAttributes flash) {
    flash.addFlashAttribute("error",exception instanceof vn.motoshop.exception.ApiException ? exception.getMessage():"Tên hoặc mã đường dẫn không hợp lệ hoặc đã được sử dụng.");
    return "redirect:/admin/references/brands";
  }

  @PostMapping("/{kind}/{id}/delete")
  public String delete(@PathVariable String kind, @PathVariable Long id) {
    references.delete(kind, id);
    return "redirect:/admin/references/" + kind;
  }
}
