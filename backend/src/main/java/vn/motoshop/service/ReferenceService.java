package vn.motoshop.service;


import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import vn.motoshop.dto.PageResponse;
import vn.motoshop.dto.ProductDto.ReferenceDto;
import vn.motoshop.repository.BrandRepository;
import vn.motoshop.repository.CategoryRepository;

@Service
public class ReferenceService {
  private final BrandRepository brands;
  private final CategoryRepository categories;

  public ReferenceService(BrandRepository brands, CategoryRepository categories) {
    this.brands = brands;
    this.categories = categories;
  }

  public PageResponse<ReferenceDto> brands(int page, int size) {
    return PageResponse.of(
        brands
            .findAll(PageRequest.of(page, size, Sort.by("name", "id")))
            .map(x -> new ReferenceDto(x.getId(), x.getName(), x.getSlug())));
  }

  public PageResponse<ReferenceDto> categories(int page, int size) {
    return PageResponse.of(
        categories
            .findAll(PageRequest.of(page, size, Sort.by("name", "id")))
            .map(x -> new ReferenceDto(x.getId(), x.getName(), x.getSlug())));
  }
}
