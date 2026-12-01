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

  @PostMapping("/{kind}/{id}/delete")
  public String delete(@PathVariable String kind, @PathVariable Long id) {
    references.delete(kind, id);
    return "redirect:/admin/references/" + kind;
  }
}
