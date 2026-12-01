package vn.motoshop.api.admin;

import java.util.*;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import vn.motoshop.security.CurrentUser;
import vn.motoshop.service.MediaService;

@RestController
@RequestMapping("/api/admin/media")
@PreAuthorize("hasRole('ADMIN')")
public class MediaController {
  private final MediaService media;
  private final CurrentUser current;

  public MediaController(MediaService media, CurrentUser current) {
    this.media = media;
    this.current = current;
  }

  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public Map<String, Object> upload(@RequestParam MultipartFile file) throws java.io.IOException {
    return media.upload(file, "CATALOG", current.id());
  }
}
