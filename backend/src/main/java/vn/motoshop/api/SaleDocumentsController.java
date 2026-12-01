package vn.motoshop.api;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.service.SaleDocumentsService;

@RestController
@RequiredArgsConstructor
public class SaleDocumentsController {
  private final SaleDocumentsService documents;

  @GetMapping("/api/orders/{id}/documents")
  public Object document(@PathVariable Long id) {
    return documents.document(id);
  }
}
