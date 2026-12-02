package vn.motoshop.controller.admin;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.motoshop.dto.*;
import vn.motoshop.dto.ProductRequest;
import vn.motoshop.service.*;

@Controller
@RequestMapping("/admin/products")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class ProductPageController {
  private final ProductFacade productFacade;
  private final ReferenceService referenceService;
  private final Validator validator;

  private void references(Model model) {
    model.addAttribute("brands", referenceService.brands(0, 100).content());
    model.addAttribute("categories", referenceService.categories(0, 100).content());
  }

  @GetMapping
  public String list(@RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue="") String q,
      @RequestParam(defaultValue="false") boolean activeOnly, Model model) {
    model.addAttribute(
        "result",
        productFacade.list(
            null, null, null, null, null, q, Math.max(0, page), 20, "newest", !activeOnly));
    model.addAttribute("q",q);
    model.addAttribute("activeOnly",activeOnly);
    return "admin/products";
  }

  @GetMapping("/new")
  public String create(Model model) {
    model.addAttribute("form", new ProductForm());
    references(model);
    return "admin/product-form";
  }

  @GetMapping("/{id}/edit")
  public String edit(@PathVariable Long id, Model model) {
    model.addAttribute("form", ProductForm.from(productFacade.get(id.toString(), true)));
    references(model);
    return "admin/product-form";
  }

  @PostMapping("/save")
  public String save(
      @Valid @ModelAttribute("form") ProductForm form,
      BindingResult result,
      Model model,
      RedirectAttributes ra) {
    if (!result.hasErrors()) {
      try {
        ProductRequest request = form.toRequest();
        for (ConstraintViolation<ProductRequest> violation : validator.validate(request))
          result.reject("product", violation.getPropertyPath() + ": " + violation.getMessage());
        if (!result.hasErrors()) {
          productFacade.save(form.getId(), request);
          ra.addFlashAttribute("message", "Đã lưu sản phẩm");
          return "redirect:/admin/products";
        }
      } catch (IllegalArgumentException | vn.motoshop.exception.ApiException ex) {
        result.reject("product", ex.getMessage());
      } catch (org.springframework.dao.DataIntegrityViolationException ex) {
        result.reject("product", "Mã sản phẩm hoặc mã đường dẫn đã được sử dụng. Kiểm tra và nhập mã khác.");
      }
    }
    references(model);
    return "admin/product-form";
  }

  @PostMapping("/{id}/archive")
  public String archive(@PathVariable Long id, RedirectAttributes ra) {
    productFacade.archive(id);
    ra.addFlashAttribute("message", "Đã lưu trữ sản phẩm");
    return "redirect:/admin/products";
  }
  @PostMapping("/{id}/restore")
  public String restore(@PathVariable Long id, RedirectAttributes flash) {
    try {
      productFacade.restore(id);
      flash.addFlashAttribute("message","Đã mở bán lại sản phẩm");
    }catch(vn.motoshop.exception.ApiException exception){
      flash.addFlashAttribute("error",exception.getMessage());
    }
    return "redirect:/admin/products";
  }

}
