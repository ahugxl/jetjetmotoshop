package vn.motoshop.api;

import java.util.*;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.service.*;
import vn.motoshop.service.CounterSalesService;
import vn.motoshop.service.NegotiatedQuoteService;

@RestController
@RequestMapping("/api")
public class CounterSalesController {
  private final CounterSalesService counter;
  private final NegotiatedQuoteService quotes;

  public CounterSalesController(CounterSalesService counter, NegotiatedQuoteService quotes) {
    this.counter = counter;
    this.quotes = quotes;
  }

  @PostMapping("/admin/commerce/counter-sales")
  @PreAuthorize("hasRole('ADMIN')")
  public Object sell(@RequestBody CounterSalesService.Sale r) {
    return counter.sell(r);
  }

  @PostMapping("/admin/commerce/quotes")
  @PreAuthorize("hasRole('ADMIN')")
  public Long quote(@RequestBody NegotiatedQuoteService.Offer r) {
    return quotes.offer(r);
  }

  @DeleteMapping({"/admin/commerce/quotes/{id}", "/me/commerce/quotes/{id}"})
  @PreAuthorize("isAuthenticated()")
  public void cancel(@PathVariable Long id) {
    quotes.cancel(id);
  }

  @PostMapping("/me/commerce/quotes/{id}/prepare")
  @PreAuthorize("hasRole('CUSTOMER')")
  public Object accept(@PathVariable Long id) {
    return Map.of("draftId", quotes.prepare(id));
  }
}
