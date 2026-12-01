package vn.motoshop.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.dto.*;
import vn.motoshop.dto.ManagedReviewDto;
import vn.motoshop.dto.PageResponse;
import vn.motoshop.dto.ReviewDto;
import vn.motoshop.service.ReviewService;

@RestController
public class ReviewManagementController {
  private final ReviewService reviews;

  public ReviewManagementController(ReviewService reviews) {
    this.reviews = reviews;
  }

  public record Moderation(boolean hidden, @NotBlank @Size(max = 1000) String reason) {}

  @GetMapping("/api/me/reviews")
  public List<ManagedReviewDto> mine() {
    return reviews.mine();
  }

  @PutMapping("/api/me/reviews/{id}")
  public ReviewDto edit(@PathVariable String id, @RequestBody @Valid ReviewForm input) {
    return reviews.edit(id, input);
  }

  @DeleteMapping("/api/me/reviews/{id}")
  public void delete(@PathVariable String id) {
    reviews.delete(id);
  }

  @GetMapping("/api/admin/reviews")
  public PageResponse<ManagedReviewDto> all(@RequestParam(defaultValue = "0") @Min(0) int page) {
    return reviews.all(page);
  }

  @PatchMapping("/api/admin/reviews/{id}")
  public void moderate(@PathVariable String id, @RequestBody @Valid Moderation input) {
    reviews.moderate(id, input.hidden(), input.reason());
  }

  public record Reply(@NotBlank @Size(max = 2000) String content) {}

  @PostMapping("/api/admin/reviews/{id}/reply")
  public void reply(@PathVariable String id, @RequestBody @Valid Reply input) {
    reviews.reply(id, input.content());
  }
}
