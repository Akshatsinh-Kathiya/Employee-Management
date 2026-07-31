package com.hetav.ems.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SortSanitizer")
class SortSanitizerTest {

    private static final Set<String> ALLOWED = Set.of("createdAt", "lastName", "status");
    private static final Sort FALLBACK = Sort.by(Sort.Direction.DESC, "createdAt");

    @Test
    @DisplayName("an allowed property is kept, with its direction")
    void allowedPropertyIsKept() {
        Pageable requested = PageRequest.of(2, 25, Sort.by(Sort.Direction.ASC, "lastName"));

        Pageable result = SortSanitizer.sanitize(requested, ALLOWED, FALLBACK);

        assertThat(result.getSort()).isEqualTo(Sort.by(Sort.Direction.ASC, "lastName"));
        // Page and size pass through untouched.
        assertThat(result.getPageNumber()).isEqualTo(2);
        assertThat(result.getPageSize()).isEqualTo(25);
    }

    @Test
    @DisplayName("a property that is not offered is dropped in favour of the fallback")
    void disallowedPropertyFallsBack() {
        // The reason this matters: ordering by the password hash would leak
        // information about the hashes through the ordering alone.
        Pageable requested = PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, "passwordHash"));

        Pageable result = SortSanitizer.sanitize(requested, ALLOWED, FALLBACK);

        assertThat(result.getSort()).isEqualTo(FALLBACK);
    }

    @Test
    @DisplayName("an unsorted request gets the fallback")
    void unsortedGetsFallback() {
        Pageable result = SortSanitizer.sanitize(PageRequest.of(0, 20), ALLOWED, FALLBACK);

        assertThat(result.getSort()).isEqualTo(FALLBACK);
    }

    @Test
    @DisplayName("a mixed request keeps only the allowed properties")
    void mixedRequestIsFiltered() {
        Pageable requested = PageRequest.of(0, 20, Sort.by(
                Sort.Order.asc("status"),
                Sort.Order.desc("passwordHash"),
                Sort.Order.asc("salary")));

        Pageable result = SortSanitizer.sanitize(requested, ALLOWED, FALLBACK);

        assertThat(result.getSort()).isEqualTo(Sort.by(Sort.Order.asc("status")));
    }

    @Test
    @DisplayName("a request naming only disallowed properties gets the fallback, not an empty sort")
    void allDisallowedGetsFallback() {
        // An empty Sort would leave the result order undefined, so pages could
        // repeat or skip rows as the caller paginates.
        Pageable requested = PageRequest.of(1, 20, Sort.by(
                Sort.Order.asc("passwordHash"),
                Sort.Order.desc("version")));

        Pageable result = SortSanitizer.sanitize(requested, ALLOWED, FALLBACK);

        assertThat(result.getSort()).isEqualTo(FALLBACK);
        assertThat(result.getSort().isSorted()).isTrue();
    }
}
