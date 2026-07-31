package com.hetav.ems.web;

import com.hetav.ems.domain.enums.EmployeeStatus;
import com.hetav.ems.domain.enums.Role;
import com.hetav.ems.security.EmsUserDetails;
import com.hetav.ems.service.AdminEmployeeService;
import com.hetav.ems.service.AuditService;
import com.hetav.ems.web.dto.ApproveRegistrationRequest;
import com.hetav.ems.web.dto.AuditEntryResponse;
import com.hetav.ems.web.dto.ChangeRoleRequest;
import com.hetav.ems.web.dto.EmployeeProfileResponse;
import com.hetav.ems.web.dto.EmployeeSummaryResponse;
import com.hetav.ems.web.dto.PageResponse;
import com.hetav.ems.web.dto.RejectRegistrationRequest;
import com.hetav.ems.web.dto.UpdateProfessionalDetailsRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

/**
 * Administration of the employee directory.
 *
 * <p>{@code /api/admin/**} is already restricted to {@code ROLE_ADMIN} by the
 * filter chain. The class-level {@link PreAuthorize} repeats that rule at the
 * method-security layer on purpose: if a future refactor of the URL rules ever
 * loosens the path pattern, these endpoints stay closed instead of quietly
 * becoming reachable. Two independent checks, one of which has to be removed
 * deliberately.
 */
@RestController
@RequestMapping("/api/admin/employees")
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class AdminEmployeeController {

    /**
     * Columns the employee table may be sorted by - the ones it actually renders.
     * See {@link SortSanitizer} for why this is not open-ended.
     */
    private static final Set<String> SORTABLE = Set.of(
            "createdAt", "firstName", "lastName", "email", "employeeId",
            "designation", "salary", "status", "role", "joiningDate");

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "createdAt");

    private final AdminEmployeeService adminEmployeeService;
    private final AuditService auditService;

    public AdminEmployeeController(AdminEmployeeService adminEmployeeService, AuditService auditService) {
        this.adminEmployeeService = adminEmployeeService;
        this.auditService = auditService;
    }

    // ------------------------------------------------------------- reading

    /**
     * Searches and filters the directory.
     *
     * @param search       free text matched against name, email, employee ID and
     *                     designation
     * @param status       exact status filter, or null for all
     * @param role         exact role filter, or null for all
     * @param departmentId exact department filter, or null for all
     */
    @GetMapping
    public ResponseEntity<PageResponse<EmployeeSummaryResponse>> search(
            @RequestParam(required = false) @Size(max = 80) String search,
            @RequestParam(required = false) EmployeeStatus status,
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) Long departmentId,
            @PageableDefault(size = 20) Pageable pageable) {

        Pageable safe = SortSanitizer.sanitize(pageable, SORTABLE, DEFAULT_SORT);
        return ResponseEntity.ok(adminEmployeeService.search(search, status, role, departmentId, safe));
    }

    /** Convenience view over the same data: everything awaiting a decision. */
    @GetMapping("/pending")
    public ResponseEntity<PageResponse<EmployeeSummaryResponse>> pending(
            @PageableDefault(size = 20) Pageable pageable) {

        // Oldest first: a review queue should be served in the order people joined
        // it, not newest-first like the main directory.
        Pageable safe = SortSanitizer.sanitize(pageable, SORTABLE, Sort.by(Sort.Direction.ASC, "createdAt"));
        return ResponseEntity.ok(
                adminEmployeeService.search(null, EmployeeStatus.PENDING, null, null, safe));
    }

    @GetMapping("/{employeeId}")
    public ResponseEntity<EmployeeProfileResponse> detail(@PathVariable Long employeeId) {
        return ResponseEntity.ok(adminEmployeeService.detail(employeeId));
    }

    @GetMapping("/{employeeId}/history")
    public ResponseEntity<PageResponse<AuditEntryResponse>> history(@PathVariable Long employeeId,
                                                                   @PageableDefault(size = 20) Pageable pageable) {
        // The repository query fixes the ordering, so only page and size are used.
        Pageable safe = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return ResponseEntity.ok(auditService.historyFor(employeeId, safe));
    }

    // ---------------------------------------------------- approval workflow

    @PostMapping("/{employeeId}/approve")
    public ResponseEntity<EmployeeProfileResponse> approve(@PathVariable Long employeeId,
                                                          @Valid @RequestBody ApproveRegistrationRequest request,
                                                          @AuthenticationPrincipal EmsUserDetails principal) {
        return ResponseEntity.ok(adminEmployeeService.approve(employeeId, request, principal.getId()));
    }

    @PostMapping("/{employeeId}/reject")
    public ResponseEntity<EmployeeProfileResponse> reject(@PathVariable Long employeeId,
                                                         @Valid @RequestBody RejectRegistrationRequest request,
                                                         @AuthenticationPrincipal EmsUserDetails principal) {
        return ResponseEntity.ok(adminEmployeeService.reject(employeeId, request, principal.getId()));
    }

    @PostMapping("/{employeeId}/activate")
    public ResponseEntity<EmployeeProfileResponse> activate(@PathVariable Long employeeId,
                                                           @AuthenticationPrincipal EmsUserDetails principal) {
        return ResponseEntity.ok(adminEmployeeService.activate(employeeId, principal.getId()));
    }

    @PostMapping("/{employeeId}/deactivate")
    public ResponseEntity<EmployeeProfileResponse> deactivate(@PathVariable Long employeeId,
                                                             @AuthenticationPrincipal EmsUserDetails principal) {
        return ResponseEntity.ok(adminEmployeeService.deactivate(employeeId, principal.getId()));
    }

    // ------------------------------------------------------------- editing

    @PutMapping("/{employeeId}/professional-details")
    public ResponseEntity<EmployeeProfileResponse> updateProfessionalDetails(
            @PathVariable Long employeeId,
            @Valid @RequestBody UpdateProfessionalDetailsRequest request,
            @AuthenticationPrincipal EmsUserDetails principal) {
        return ResponseEntity.ok(
                adminEmployeeService.updateProfessionalDetails(employeeId, request, principal.getId()));
    }

    @PutMapping("/{employeeId}/role")
    public ResponseEntity<EmployeeProfileResponse> changeRole(@PathVariable Long employeeId,
                                                             @Valid @RequestBody ChangeRoleRequest request,
                                                             @AuthenticationPrincipal EmsUserDetails principal) {
        return ResponseEntity.ok(adminEmployeeService.changeRole(employeeId, request, principal.getId()));
    }

    @DeleteMapping("/{employeeId}")
    public ResponseEntity<Void> delete(@PathVariable Long employeeId,
                                       @AuthenticationPrincipal EmsUserDetails principal) {
        adminEmployeeService.delete(employeeId, principal.getId());
        return ResponseEntity.noContent().build();
    }
}
