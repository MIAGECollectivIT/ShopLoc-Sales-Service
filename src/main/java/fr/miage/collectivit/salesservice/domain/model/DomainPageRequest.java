package fr.miage.collectivit.salesservice.domain.model;

/** Pure domain pagination request independent of Spring Data. */
public record DomainPageRequest(int page, int size) {

  private static final int DEFAULT_PAGE_SIZE = 20;

  public DomainPageRequest {
    page = Math.max(0, page);
    if (size <= 0) {
      size = DEFAULT_PAGE_SIZE;
    }
  }
}
