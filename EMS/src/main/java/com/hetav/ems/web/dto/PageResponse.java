package com.hetav.ems.web.dto;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * A stable pagination envelope.
 *
 * <p>Spring's {@code Page} serialises its internal structure - {@code pageable},
 * {@code sort}, {@code numberOfElements} and friends - which ties the JSON
 * contract to a framework class and produces a deprecation warning on every
 * serialisation since Spring Data 3.1. This exposes the six fields a table
 * actually needs and nothing else.
 *
 * @param page zero-based page index, matching the request parameter
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {

    public static <E, T> PageResponse<T> of(Page<E> source, Function<E, T> mapper) {
        return new PageResponse<>(
                source.getContent().stream().map(mapper).toList(),
                source.getNumber(),
                source.getSize(),
                source.getTotalElements(),
                source.getTotalPages(),
                source.isFirst(),
                source.isLast());
    }
}
