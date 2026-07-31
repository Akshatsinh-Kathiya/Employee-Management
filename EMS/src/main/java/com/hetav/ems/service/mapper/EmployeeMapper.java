package com.hetav.ems.service.mapper;

import com.hetav.ems.domain.Department;
import com.hetav.ems.domain.Employee;
import com.hetav.ems.support.Initials;
import com.hetav.ems.web.dto.AddressPayload;
import com.hetav.ems.web.dto.EmployeeProfileResponse;
import com.hetav.ems.web.dto.EmployeeSummaryResponse;
import org.springframework.stereotype.Component;

/**
 * Turns {@link Employee} entities into response DTOs.
 *
 * <p>The only place entities become JSON. Keeping that in one class is what makes
 * "salary is never in a list response" and "an employee never sees another
 * employee's record" checkable by reading a single file, instead of auditing
 * every controller.
 *
 * <p>Every method must be called with an open persistence context: {@code
 * department} is a lazy association, so mapping a detached entity would throw.
 * Callers are the {@code @Transactional} service methods, never controllers.
 */
@Component
public class EmployeeMapper {

    public EmployeeSummaryResponse toSummary(Employee employee) {
        return new EmployeeSummaryResponse(
                employee.getId(),
                employee.getEmployeeId(),
                employee.getFullName(),
                Initials.of(employee.getFullName()),
                employee.getEmail(),
                nameOf(employee.getDepartment()),
                employee.getDesignation(),
                employee.getRole(),
                employee.getStatus(),
                employee.getJoiningDate(),
                employee.getCreatedAt());
    }

    /**
     * @param includeSalary        false strips compensation from the response
     *                             entirely rather than nulling it, so a UI cannot
     *                             tell "you may not see this" from "not set yet"
     *                             and then leak the distinction
     * @param canEditPersonal      drives whether the UI offers the personal form
     * @param canEditProfessional  drives whether the UI offers the professional form
     */
    public EmployeeProfileResponse toProfile(Employee employee, boolean includeSalary, boolean canEditPersonal,
                                             boolean canEditProfessional) {
        AddressPayload address = AddressPayload.from(employee.getAddress());

        var personal = new EmployeeProfileResponse.Personal(
                employee.getFirstName(),
                employee.getLastName(),
                employee.getFullName(),
                Initials.of(employee.getFullName()),
                employee.getPhone(),
                employee.getDateOfBirth(),
                employee.getGender(),
                address,
                address == null ? null : address.singleLine());

        Department department = employee.getDepartment();
        var professional = new EmployeeProfileResponse.Professional(
                department == null ? null : department.getId(),
                nameOf(department),
                department == null ? null : department.getCode(),
                employee.getDesignation(),
                includeSalary ? employee.getSalary() : null,
                employee.getJoiningDate(),
                nameOf(employee.getRequestedDepartment()));

        var review = new EmployeeProfileResponse.Review(
                employee.getReviewedBy() == null ? null : employee.getReviewedBy().getFullName(),
                employee.getReviewedAt(),
                employee.getRejectionReason());

        return new EmployeeProfileResponse(
                employee.getId(),
                employee.getEmployeeId(),
                employee.getEmail(),
                employee.getRole(),
                employee.getStatus(),
                personal,
                professional,
                review,
                employee.getCreatedAt(),
                employee.getLastLoginAt(),
                employee.getPasswordChangedAt(),
                canEditPersonal,
                canEditProfessional);
    }

    private static String nameOf(Department department) {
        return department == null ? null : department.getName();
    }
}
