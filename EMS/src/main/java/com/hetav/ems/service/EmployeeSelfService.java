package com.hetav.ems.service;

import com.hetav.ems.domain.Employee;
import com.hetav.ems.domain.enums.AuditAction;
import com.hetav.ems.repository.EmployeeRepository;
import com.hetav.ems.service.mapper.EmployeeMapper;
import com.hetav.ems.web.dto.ChangePasswordRequest;
import com.hetav.ems.web.dto.EmployeeProfileResponse;
import com.hetav.ems.web.dto.UpdatePersonalDetailsRequest;
import com.hetav.ems.web.error.BadRequestException;
import com.hetav.ems.web.error.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Everything an employee may do to their own record.
 *
 * <p>Every method takes the caller's id from the authenticated principal, never
 * from the request. There is no {@code employeeId} path variable anywhere in the
 * self-service API, so there is no parameter for one employee to substitute
 * another's id into - the whole class of "change the number in the URL" flaws is
 * absent by construction rather than blocked by a check.
 */
@Service
public class EmployeeSelfService {

    private static final Logger log = LoggerFactory.getLogger(EmployeeSelfService.class);

    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmployeeMapper employeeMapper;
    private final AuditService auditService;

    public EmployeeSelfService(EmployeeRepository employeeRepository, PasswordEncoder passwordEncoder,
                               EmployeeMapper employeeMapper, AuditService auditService) {
        this.employeeRepository = employeeRepository;
        this.passwordEncoder = passwordEncoder;
        this.employeeMapper = employeeMapper;
        this.auditService = auditService;
    }

    /**
     * The caller's own profile. Salary is included - it is their own - but the
     * professional half is flagged read-only.
     */
    @Transactional(readOnly = true)
    public EmployeeProfileResponse myProfile(Long callerId) {
        return employeeMapper.toProfile(require(callerId), true, true, false);
    }

    @Transactional
    public EmployeeProfileResponse updateMyPersonalDetails(Long callerId, UpdatePersonalDetailsRequest request) {
        Employee employee = require(callerId);

        employee.updatePersonalDetails(
                request.firstName().strip(),
                request.lastName().strip(),
                blankToNull(request.phone()),
                request.dateOfBirth(),
                request.gender(),
                request.address() == null ? null : request.address().toDomain());

        auditService.recordSelf(AuditAction.PERSONAL_DETAILS_UPDATED, employee, "Personal details updated");
        log.info("Employee {} updated their personal details", callerId);

        return employeeMapper.toProfile(employee, true, true, false);
    }

    /**
     * Changes the caller's password.
     *
     * <p>Requiring the current password is what makes a stolen session unable to
     * take permanent ownership of the account. Rejecting a new password identical
     * to the old one stops the form from reporting success while changing nothing.
     */
    @Transactional
    public void changeMyPassword(Long callerId, ChangePasswordRequest request) {
        Employee employee = require(callerId);

        if (!passwordEncoder.matches(request.currentPassword(), employee.getPasswordHash())) {
            log.warn("Rejected password change for employee {}: current password incorrect", callerId);
            throw BadRequestException.wrongCurrentPassword();
        }
        if (passwordEncoder.matches(request.newPassword(), employee.getPasswordHash())) {
            throw BadRequestException.passwordReused();
        }

        employee.changePassword(passwordEncoder.encode(request.newPassword()));
        auditService.recordSelf(AuditAction.PASSWORD_CHANGED, employee, "Password changed");
        log.info("Employee {} changed their password", callerId);
    }

    /**
     * A missing row here means the session outlived the account it points at - the
     * employee was deleted while signed in.
     */
    private Employee require(Long callerId) {
        return employeeRepository.findWithDetailsById(callerId)
                .orElseThrow(() -> NotFoundException.employee(callerId));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
