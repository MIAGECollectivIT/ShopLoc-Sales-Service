package fr.miage.collectivit.salesservice.infrastructure.adapter.out.persistence.mapper;

import fr.miage.collectivit.salesservice.domain.model.DomainPage;
import fr.miage.collectivit.salesservice.domain.model.DomainPageRequest;
import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

public final class PagePersistenceMapper {

  private PagePersistenceMapper() {}

  public static Pageable toPageable(DomainPageRequest pageRequest) {
    return PageRequest.of(pageRequest.page(), pageRequest.size());
  }

  public static <E, D> DomainPage<D> toDomainPage(Page<E> page, Function<E, D> mapper) {
    List<D> content = page.getContent().stream().map(mapper).toList();
    return new DomainPage<>(
        content, page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
  }
}
