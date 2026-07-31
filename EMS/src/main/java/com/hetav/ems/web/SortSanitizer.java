package com.hetav.ems.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;

/**
 * Restricts client-supplied sorting to an allow-list of properties.
 *
 * <p>Two reasons this is not optional. A property name is interpolated into the
 * generated query, so an unknown one produces a 500 whose message names entity
 * internals - and a <em>known but private</em> one is worse: {@code
 * ?sort=passwordHash} would order rows by their password hash and leak
 * information about the hashes through the ordering alone. Only the columns a
 * table actually offers to sort by are accepted, and anything else falls back to
 * the default.
 */
public final class SortSanitizer {

    private SortSanitizer() {
    }

    /**
     * @param requested  pageable as bound from the request
     * @param allowed    property names the caller may sort by
     * @param fallback   sort applied when the request names nothing valid
     * @return a pageable whose sort contains only allowed properties
     */
    public static Pageable sanitize(Pageable requested, Set<String> allowed, Sort fallback) {
        if (requested.getSort().isUnsorted()) {
            return PageRequest.of(requested.getPageNumber(), requested.getPageSize(), fallback);
        }

        Sort filtered = Sort.by(requested.getSort().stream()
                .filter(order -> allowed.contains(order.getProperty()))
                .toList());

        return PageRequest.of(requested.getPageNumber(), requested.getPageSize(),
                filtered.isSorted() ? filtered : fallback);
    }
}
