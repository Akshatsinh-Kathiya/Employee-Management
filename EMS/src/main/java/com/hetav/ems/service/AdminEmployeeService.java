package com.hetav.ems.service;

import com.hetav.ems.domain.Department;
import com.hetav.ems.domain.Employee;
import com.hetav.ems.domain.enums.AuditAction;
import com.hetav.ems.domain.enums.EmployeeStatus;
import com.hetav.ems.domain.enums.Role;
import com.hetav.ems.repository.DepartmentRepository;
import com.hetav.ems.repository.EmployeeRepository;
import com.hetav.ems.repository.spec.EmployeeSpecifications;
import com.hetav.ems.service.mapper.EmployeeMapper;
import com.hetav.ems.web.dto.ApproveRegistrationRequest;
import com.hetav.ems.web.dto.ChangeRoleRequest;
import com.hetav.ems.web.dto.EmployeeProfileResponse;
import com.hetav.ems.web.dto.EmployeeSummaryResponse;
import com.hetav.ems.web.dto.PageResponse;
import com.hetav.ems.web.dto.RejectRegistrationRequest;
import com.hetav.ems.web.dto.UpdateProfessionalDetailsRequest;
import com.hetav.ems.web.error.ConflictException;
import com.hetav.ems.web.error.ErrorCode;
import com.hetav.ems.web.error.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * Administrative operations over the whole employee directory.
 *
 * <p>Two guard rails recur through this class and are worth stating once.
 *
 * <p><strong>No self-administration.</strong> An admin cannot deactivate, delete
 * or demote their own account. Not because it is dangerous in itself, but because
 * the mistake is unrecoverable from inside the application: the only person who
 * could undo it has just removed their own ability to do so.
 *
 * <p><strong>Never zero active admins.</strong> Any change that would leave no
 * active {@code ADMIN} is refused. That state locks everybody out permanently and
 * can only be repaired with direct database access.
 */
@Service
public class AdminEmployeeService {

    private static final Logger log = LoggerFactory.getLogger(AdminEmployeeService.class);

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final EmployeeIdGenerator employeeIdGenerator;
    private final EmployeeMapper employeeMapper;
    private final AuditService auditService;

    public AdminEmployeeService(EmployeeRepository employeeRepository, DepartmentRepository departmentRepository,
                                EmployeeIdGenerator employeeIdGenerator, EmployeeMapper employeeMapper,
                                AuditService auditService) {
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.employeeIdGenerator = employeeIdGenerator;
        this.employeeMapper = employeeMapper;
        this.auditService = auditService;
    }

    // ------------------------------------------------------------- reading

    /**
     * Paged search across the directory. Any combination of the filters may be
     * null, in which case that filter simply does not participate.
     */
    @Transactional(readOnly = true)
    public PageResponse<EmployeeSummaryResponse> search(String search, EmployeeStatus status, Role role,
                                                       Long departmentId, Pageable pageable) {
        Specification<Employee> specification = Specification
                .allOf(EmployeeSpecifications.matchesText(search),
                        EmployeeSpecifications.hasStatus(status),
                        EmployeeSpecifications.hasRole(role),
                        EmployeeSpecifications.inDepartment(departmentId));

        Page<Employee> page = employeeRepository.findAll(specification, pageable);
        return PageResponse.of(page, employeeMapper::toSummary);
    }

    @Transactional(readOnly = true)
    public EmployeeProfileResponse detail(Long employeeId) {
        Employee employee = require(employeeId);
        // An admin sees compensation and may edit the professional half; the
        // personal half stays the employee's own to change.
        return employeeMapper.toProfile(employee, true, false, true);
    }

    // ---------------------------------------------------- approval workflow

    @Transactional
    public EmployeeProfileResponse approve(Long employeeId, ApproveRegistrationRequest request, Long actorId) {
        Employee employee = require(employeeId);
        requireAwaitingReview(employee, EmployeeStatus.ACTIVE);

        Department department = requireDepartment(request.departmentId());
        Employee actor = require(actorId);

        String issuedId = employeeIdGenerator.nextFor(department, request.joiningDate());
        employee.approve(actor, issuedId, department, request.designation().strip(), request.salary(),
                request.joiningDate());

        auditService.record(AuditAction.APPROVED, actor, employee,
                "Approved as %s in %s (employee ID %s)".formatted(
                        request.designation().strip(), department.getName(), issuedId));
        log.info("Employee {} approved by admin {} with employee ID {}", employeeId, actorId, issuedId);

        return employeeMapper.toProfile(employee, true, false, true);
    }

    @Transactional
    public EmployeeProfileResponse reject(Long employeeId, RejectRegistrationRequest request, Long actorId) {
        Employee employee = require(employeeId);
        requireAwaitingReview(employee, EmployeeStatus.REJECTED);

        Employee actor = require(actorId);
        employee.reject(actor, request.reason().strip());

        auditService.record(AuditAction.REJECTED, actor, employee, "Registration declined");
        log.info("Employee {} rejected by admin {}", employeeId, actorId);

        return employeeMapper.toProfile(employee, true, false, true);
    }

    // ------------------------------------------------------ activation

    @Transactional
    public EmployeeProfileResponse activate(Long employeeId, Long actorId) {
        Employee employee = require(employeeId);
        if (employee.getStatus() == EmployeeStatus.ACTIVE) {
            return employeeMapper.toProfile(employee, true, false, true);
        }
        if (!employee.getStatus().canTransitionTo(EmployeeStatus.ACTIVE)) {
            throw ConflictException.statusTransition(employee.getStatus(), EmployeeStatus.ACTIVE);
        }

        Employee actor = require(actorId);
        employee.activate(actor);

        auditService.record(AuditAction.ACTIVATED, actor, employee, "Account reactivated");
        log.info("Employee {} activated by admin {}", employeeId, actorId);

        return employeeMapper.toProfile(employee, true, false, true);
    }

    @Transactional
    public EmployeeProfileResponse deactivate(Long employeeId, Long actorId) {
        Employee employee = require(employeeId);
        requireNotSelf(employeeId, actorId, "deactivate");

        if (employee.getStatus() == EmployeeStatus.INACTIVE) {
            return employeeMapper.toProfile(employee, true, false, true);
        }
        if (!employee.getStatus().canTransitionTo(EmployeeStatus.INACTIVE)) {
            throw ConflictException.statusTransition(employee.getStatus(), EmployeeStatus.INACTIVE);
        }
        requireNotLastActiveAdmin(employee);

        Employee actor = require(actorId);
        employee.deactivate(actor);

        auditService.record(AuditAction.DEACTIVATED, actor, employee, "Account deactivated");
        log.info("Employee {} deactivated by admin {}", employeeId, actorId);

        return employeeMapper.toProfile(employee, true, false, true);
    }

    // --------------------------------------------------- professional edits

    @Transactional
    public EmployeeProfileResponse updateProfessionalDetails(Long employeeId,
                                                             UpdateProfessionalDetailsRequest request,
                                                             Long actorId) {
        Employee employee = require(employeeId);
        if (employee.getStatus().isAwaitingReview()) {
            // A pending applicant has no professional record yet; assigning one is
            // what approval means, and doing it here would skip the audit trail
            // and the employee ID.
            throw new ConflictException(ErrorCode.INVALID_STATUS_TRANSITION,
                    "This registration is still pending. Approve it to assign professional details.");
        }

        Department department = requireDepartment(request.departmentId());
        Employee actor = require(actorId);

        employee.updateProfessionalDetails(department, request.designation().strip(), request.salary(),
                request.joiningDate());

        // The detail line names the department and title but never the salary -
        // the audit table is read by more people than the record itself.
        auditService.record(AuditAction.PROFESSIONAL_DETAILS_UPDATED, actor, employee,
                "Professional details updated: %s in %s".formatted(
                        request.designation().strip(), department.getName()));
        log.info("Professional details of employee {} updated by admin {}", employeeId, actorId);

        return employeeMapper.toProfile(employee, true, false, true);
    }

    @Transactional
    public EmployeeProfileResponse changeRole(Long employeeId, ChangeRoleRequest request, Long actorId) {
        Employee employee = require(employeeId);
        requireNotSelf(employeeId, actorId, "change the role of");

        if (employee.getRole() == request.role()) {
            return employeeMapper.toProfile(employee, true, false, true);
        }
        if (request.role() != Role.ADMIN) {
            requireNotLastActiveAdmin(employee);
        }

        Employee actor = require(actorId);
        Role previous = employee.getRole();
        employee.changeRole(request.role());

        auditService.record(AuditAction.ROLE_CHANGED, actor, employee,
                "Role changed from %s to %s".formatted(previous, request.role()));
        log.info("Role of employee {} changed {} -> {} by admin {}", employeeId, previous, request.role(), actorId);

        return employeeMapper.toProfile(employee, true, false, true);
    }

    // ---------------------------------------------------------------- delete

    /**
     * Permanently removes an employee.
     *
     * <p>The audit entry is written <em>before</em> the delete, while the row is
     * still readable, and survives it - audit rows reference employees by plain id,
     * not by foreign key, precisely so that the record of a deletion outlives its
     * subject.
     */
    @Transactional
    public void delete(Long employeeId, Long actorId) {
        Employee employee = require(employeeId);
        requireNotSelf(employeeId, actorId, "delete");
        requireNotLastActiveAdmin(employee);

        Employee actor = require(actorId);
        auditService.record(AuditAction.DELETED, actor, employee,
                "Employee record deleted (was %s, %s)".formatted(
                        employee.getStatus(), employee.getEmployeeId() == null ? "no employee ID"
                                : employee.getEmployeeId()));

        // This employee may have approved others; those rows point back here via
        // reviewed_by_id and would block the delete.
        int detached = employeeRepository.clearReviewerReferences(employeeId);
        if (detached > 0) {
            log.info("Detached {} review reference(s) from employee {} before deletion", detached, employeeId);
        }

        employeeRepository.delete(employee);
        log.info("Employee {} deleted by admin {}", employeeId, actorId);
    }

    // ---------------------------------------------------------------- guards

    private Employee require(Long employeeId) {
        return employeeRepository.findWithDetailsById(employeeId)
                .orElseThrow(() -> NotFoundException.employee(employeeId));
    }

    private Department requireDepartment(Long departmentId) {
        return departmentRepository.findById(departmentId)
                .orElseThrow(() -> NotFoundException.department(departmentId));
    }

    private static void requireAwaitingReview(Employee employee, EmployeeStatus target) {
        if (!employee.getStatus().isAwaitingReview()) {
            throw ConflictException.statusTransition(employee.getStatus(), target);
        }
    }

    private static void requireNotSelf(Long employeeId, Long actorId, String action) {
        if (Objects.equals(employeeId, actorId)) {
            throw ConflictException.selfAction(action);
        }
    }

    /**
     * Refuses a change that would remove the last active administrator.
     *
     * <p>Defence in depth rather than the primary protection. Reached through these
     * endpoints the condition is unsatisfiable: it needs the subject to be the only
     * active admin while the caller is a <em>different</em> active admin, and two
     * active admins means the subject was never the last. Every realistic
     * lock-yourself-out path is caught first by {@link #requireNotSelf}. This stays
     * because the invariant - never zero active admins - is worth asserting close to
     * the data, for any future caller that is not an admin acting over HTTP (a
     * scheduled deprovisioning job, a bulk import, an admin CLI).
     */
    private void requireNotLastActiveAdmin(Employee employee) {
        if (employee.getRole() != Role.ADMIN || employee.getStatus() != EmployeeStatus.ACTIVE) {
            return;
        }
        if (employeeRepository.countByRoleAndStatus(Role.ADMIN, EmployeeStatus.ACTIVE) <= 1) {
            throw ConflictException.lastAdmin();
        }
    }
}
