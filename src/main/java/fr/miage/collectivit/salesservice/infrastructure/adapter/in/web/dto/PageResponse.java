package fr.miage.collectivit.salesservice.infrastructure.adapter.in.web.dto;

import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import java.util.List;
import org.springframework.data.domain.Page;

/**
 * Standard paginated response envelope conforming to platform design conventions.
 *
 * @param <T> Item payload type
 */
public record PageResponse<T>(
    List<T> content,
    int page,
    int size,
    long totalElements,
    int totalPages,
    boolean first,
    boolean last) {

  public static <T> PageResponse<T> from(Page<T> page) {
    return new PageResponse<>(
        page.getContent(),
        page.getNumber(),
        page.getSize(),
        page.getTotalElements(),
        page.getTotalPages(),
        page.isFirst(),
        page.isLast());
  }

  public static <T> PageResponse<T> from(DomainPage<T> page) {
    int totalPages = page.totalPages();
    int pageNumber = page.pageNumber();
    return new PageResponse<>(
        page.content(),
        pageNumber,
        page.pageSize(),
        page.totalElements(),
        totalPages,
        pageNumber == 0,
        totalPages == 0 || pageNumber >= totalPages - 1);
  }
}
