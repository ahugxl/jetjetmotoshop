package vn.motoshop.api;

import java.util.*;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.service.WishlistService;

@RestController
@RequestMapping("/api/me/wishlist")
@RequiredArgsConstructor
public class WishlistController {
  private final WishlistService wishlist;

  @GetMapping
  public List<WishlistService.Item> list(@RequestParam(defaultValue = "0") int page) {
    return wishlist.list(page);
  }

  @PutMapping
  public WishlistService.Item save(@RequestBody @Valid WishlistService.Input input) {
    return wishlist.save(input);
  }

  @DeleteMapping("/{id}")
  public void delete(@PathVariable String id) {
    wishlist.remove(id);
  }
}
