package vn.motoshop.dto;

import java.util.*;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.web.multipart.MultipartFile;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class ReviewForm {
  @Min(1)
  @Max(5)
  private int rating;

  @NotBlank
  @Size(max = 2000)
  private String content;

  @Size(max = 5)
  private List<@NotBlank @Size(max = 1000) @Pattern(regexp = "^(https?://|/).*") String> images;

  @Size(max = 5)
  private List<MultipartFile> files;

  public ReviewForm(int rating, String content, List<String> images) {
    this.rating = rating;
    this.content = content;
    this.images = images;
  }
}
