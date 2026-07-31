package com.hetav.ems.web.error;

import com.hetav.ems.domain.enums.EmployeeStatus;
import org.springframework.http.HttpStatus;

/**
 * The request was well formed but contradicts the current state of the system -
 * a duplicate e-mail, an illegal status transition, deleting the last admin.
 */
public class ConflictException extends EmsException {

    public ConflictException(String code, String message) {
        super(HttpStatus.CONFLICT, code, message);
    }

    public static ConflictException emailTaken(String email) {
        return new ConflictException(ErrorCode.EMAIL_ALREADY_REGISTERED,
                "An account already exists for " + email);
    }

    public static ConflictException statusTransition(EmployeeStatus from, EmployeeStatus to) {
        return new ConflictException(ErrorCode.INVALID_STATUS_TRANSITION,
                "An employee that is %s cannot be moved to %s".formatted(describe(from), describe(to)));
    }

    public static ConflictException lastAdmin() {
        return new ConflictException(ErrorCode.LAST_ADMIN,
                "This is the only active administrator. Promote another administrator first.");
    }

    public static ConflictException selfAction(String what) {
        return new ConflictException(ErrorCode.SELF_ACTION_FORBIDDEN,
                "You cannot " + what + " your own account.");
    }

    public static ConflictException departmentInUse(String name, long employeeCount) {
        return new ConflictException(ErrorCode.DEPARTMENT_IN_USE,
                "%s still has %d employee(s) assigned. Reassign them first, or deactivate the department instead."
                        .formatted(name, employeeCount));
    }

    public static ConflictException departmentExists(String field, String value) {
        return new ConflictException(ErrorCode.DEPARTMENT_ALREADY_EXISTS,
                "A department with %s \"%s\" already exists.".formatted(field, value));
    }

    private static String describe(EmployeeStatus status) {
        return status.name().toLowerCase();
    }
}
