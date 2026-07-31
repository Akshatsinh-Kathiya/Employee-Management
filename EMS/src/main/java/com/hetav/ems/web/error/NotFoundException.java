package com.hetav.ems.web.error;

import org.springframework.http.HttpStatus;

public class NotFoundException extends EmsException {

    public NotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, message);
    }

    public static NotFoundException employee(Long id) {
        return new NotFoundException("No employee exists with id " + id);
    }

    public static NotFoundException department(Long id) {
        return new NotFoundException("No department exists with id " + id);
    }
}
