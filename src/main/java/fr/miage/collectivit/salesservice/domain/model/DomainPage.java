package fr.miage.collectivit.salesservice.domain.model;

import java.util.List;

/** Pure domain pagination result independent of Spring Data. */
public record DomainPage<T>(
    List<T> content, int pageNumber, int pageSize, long totalElements, int totalPages) {}
