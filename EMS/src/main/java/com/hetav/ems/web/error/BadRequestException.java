package com.hetav.ems.web.error;

import org.springframework.http.HttpStatus;

/** A request that bean validation cannot express, e.g. a cross-field rule. */
public class BadRequestException extends EmsException {

    public BadRequestException(String code, String message) {
        super(HttpStatus.BAD_REQUEST, code, message);
    }

    public static BadRequestException wrongCurrentPassword() {
        return new BadRequestException(ErrorCode.WRONG_CURRENT_PASSWORD,
                "Your current password is not correct.");
    }

    public static BadRequestException passwordReused() {
        return new BadRequestException(ErrorCode.PASSWORD_REUSED,
                "Choose a password you have not used for this account before.");
    }
}
