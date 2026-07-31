package com.hetav.ems.repository;

import com.hetav.ems.domain.Employee;
import com.hetav.ems.domain.enums.EmployeeStatus;
import com.hetav.ems.domain.enums.Role;
import com.hetav.ems.repository.projection.DepartmentHeadcount;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EmployeeRepository extends JpaRepository<Employee, Long>, JpaSpecificationExecutor<Employee> {

    /**
     * Runs on every authentication attempt, so the department is fetched in the
     * same round trip - the session principal needs it immediately.
     */
    @EntityGraph(attributePaths = "department")
    Optional<Employee> findByEmailIgnoreCase(String email);

    @EntityGraph(attributePaths = {"department", "requestedDepartment", "reviewedBy"})
    Optional<Employee> findWithDetailsById(Long id);

    /**
     * Overridden purely to attach the entity graph. Without it, rendering a page
     * of 25 employees issues 25 extra queries for their departments; with it the
     * department arrives in the same join.
     */
    @Override
    @EntityGraph(attributePaths = "department")
    Page<Employee> findAll(Specification<Employee> specification, Pageable pageable);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);

    long countByStatus(EmployeeStatus status);

    long countByRole(Role role);

    long countByRoleAndStatus(Role role, EmployeeStatus status);

    long countByDepartmentId(Long departmentId);

    @EntityGraph(attributePaths = "department")
    List<Employee> findTop5ByOrderByCreatedAtDesc();

    /**
     * Detaches an employee from every review they performed so their row can be
     * deleted without tripping {@code fk_employees_reviewed_by}. The audit log
     * retains the historical record of who approved what.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Employee e SET e.reviewedBy = NULL WHERE e.reviewedBy.id = :reviewerId")
    int clearReviewerReferences(@Param("reviewerId") Long reviewerId);

    /** Headcount per department for the admin dashboard, in a single query. */
    @Query("""
            SELECT new com.hetav.ems.repository.projection.DepartmentHeadcount(d.name, COUNT(e.id))
            FROM Employee e
            JOIN e.department d
            WHERE e.status = :status
            GROUP BY d.id, d.name
            ORDER BY COUNT(e.id) DESC, d.name ASC
            """)
    List<DepartmentHeadcount> countPerDepartment(@Param("status") EmployeeStatus status);

    /** Null when no employee in that status has a salary recorded yet. */
    @Query("SELECT AVG(e.salary) FROM Employee e WHERE e.status = :status AND e.salary IS NOT NULL")
    Double averageSalaryByStatus(@Param("status") EmployeeStatus status);
}
