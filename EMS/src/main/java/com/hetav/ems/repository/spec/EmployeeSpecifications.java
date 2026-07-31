package com.hetav.ems.repository.spec;

import com.hetav.ems.domain.Employee;
import com.hetav.ems.domain.enums.EmployeeStatus;
import com.hetav.ems.domain.enums.Role;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Composable predicates for the admin employee search.
 *
 * <p>Everything goes through the Criteria API, so user-supplied search text
 * becomes a bound JDBC parameter and never reaches the SQL string - SQL
 * injection is structurally impossible here rather than merely unlikely.
 */
public final class EmployeeSpecifications {

    /** Guards against pathological {@code LIKE '%...%'} scans. */
    public static final int MAX_SEARCH_LENGTH = 80;

    private EmployeeSpecifications() {
    }

    /**
     * Free-text match across the fields an admin would plausibly type: name,
     * email, employee ID and designation.
     */
    public static Specification<Employee> matchesText(String rawSearch) {
        if (!StringUtils.hasText(rawSearch)) {
            return null;
        }
        String needle = "%" + escapeLikeWildcards(rawSearch.strip().toLowerCase()) + "%";
        return (root, query, cb) -> {
            List<Predicate> matches = new ArrayList<>(5);
            matches.add(cb.like(cb.lower(root.get("firstName")), needle, '\\'));
            matches.add(cb.like(cb.lower(root.get("lastName")), needle, '\\'));
            matches.add(cb.like(cb.lower(root.get("email")), needle, '\\'));
            matches.add(cb.like(cb.lower(root.get("employeeId")), needle, '\\'));
            matches.add(cb.like(cb.lower(root.get("designation")), needle, '\\'));
            // Also match "first last" typed as one phrase.
            matches.add(cb.like(
                    cb.lower(cb.concat(cb.concat(root.get("firstName"), " "), root.get("lastName"))), needle, '\\'));
            return cb.or(matches.toArray(Predicate[]::new));
        };
    }

    public static Specification<Employee> hasStatus(EmployeeStatus status) {
        if (status == null) {
            return null;
        }
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    public static Specification<Employee> hasRole(Role role) {
        if (role == null) {
            return null;
        }
        return (root, query, cb) -> cb.equal(root.get("role"), role);
    }

    public static Specification<Employee> inDepartment(Long departmentId) {
        if (departmentId == null) {
            return null;
        }
        return (root, query, cb) -> cb.equal(root.get("department").get("id"), departmentId);
    }

    public static Specification<Employee> excludingId(Long employeeId) {
        if (employeeId == null) {
            return null;
        }
        return (root, query, cb) -> cb.notEqual(root.get("id"), employeeId);
    }

    /**
     * Treats {@code %} and {@code _} typed by the user as literal characters
     * instead of wildcards, so searching for "50%" does not match everything.
     */
    private static String escapeLikeWildcards(String input) {
        String truncated = input.length() > MAX_SEARCH_LENGTH ? input.substring(0, MAX_SEARCH_LENGTH) : input;
        return truncated
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
