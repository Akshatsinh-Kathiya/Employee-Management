package com.hetav.ems.web.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Turns every exception into the same {@link ApiError} JSON shape.
 *
 * <p>Two rules run through all of it. First, nothing derived from an exception's
 * own message is returned unless the exception was raised deliberately by this
 * application - framework and driver messages leak table names, SQL and
 * occasionally data. Second, anything unexpected is logged with its stack trace
 * at ERROR and answered with a generic sentence, so operators keep the detail
 * and callers do not.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Every failure this application raises on purpose. */
    @ExceptionHandler(EmsException.class)
    public ResponseEntity<ApiError> handleEms(EmsException ex, HttpServletRequest request) {
        if (ex.getStatus().is5xxServerError()) {
            log.error("Application error at {}", request.getRequestURI(), ex);
        } else {
            log.debug("Rejected {} {}: {}", request.getMethod(), request.getRequestURI(), ex.getMessage());
        }
        return build(ex.getStatus(), ex.getCode(), ex.getMessage(), request);
    }

    // ------------------------------------------------------------- validation

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleBodyValidation(MethodArgumentNotValidException ex,
                                                         HttpServletRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            // Keep the first message per field: the UI shows one line per input.
            fieldErrors.putIfAbsent(error.getField(), messageOf(error));
        }
        ex.getBindingResult().getGlobalErrors().forEach(error ->
                fieldErrors.putIfAbsent(error.getObjectName(), error.getDefaultMessage()));

        return ResponseEntity.badRequest().body(ApiError.validation(
                HttpStatus.BAD_REQUEST.value(),
                "Some of the details you entered need attention.",
                request.getRequestURI(),
                fieldErrors));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleParamValidation(ConstraintViolationException ex,
                                                          HttpServletRequest request) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            String path = violation.getPropertyPath().toString();
            String field = path.contains(".") ? path.substring(path.lastIndexOf('.') + 1) : path;
            fieldErrors.putIfAbsent(field, violation.getMessage());
        }
        return ResponseEntity.badRequest().body(ApiError.validation(
                HttpStatus.BAD_REQUEST.value(),
                "Some of the values you supplied are not valid.",
                request.getRequestURI(),
                fieldErrors));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableBody(HttpMessageNotReadableException ex,
                                                         HttpServletRequest request) {
        log.debug("Unreadable request body at {}", request.getRequestURI(), ex);
        // Jackson's message quotes the offending JSON, which can contain the
        // password the caller just submitted. It is never echoed back.
        return build(HttpStatus.BAD_REQUEST, ErrorCode.MALFORMED_REQUEST,
                "The request body could not be read as JSON.", request);
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<ApiError> handleBadParameter(Exception ex, HttpServletRequest request) {
        String detail = ex instanceof MissingServletRequestParameterException missing
                ? "Required parameter \"%s\" is missing.".formatted(missing.getParameterName())
                : "A request parameter has the wrong type.";
        return build(HttpStatus.BAD_REQUEST, ErrorCode.MALFORMED_REQUEST, detail, request);
    }

    // --------------------------------------------------------------- security

    /**
     * Raised by method security (for example {@code @PreAuthorize}) after the
     * filter chain has already let the request through.
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        log.warn("Access denied for {} {}", request.getMethod(), request.getRequestURI());
        return build(HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN,
                "You do not have permission to perform this action.", request);
    }

    // ------------------------------------------------------------ persistence

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ApiError> handleOptimisticLock(ObjectOptimisticLockingFailureException ex,
                                                         HttpServletRequest request) {
        log.info("Optimistic lock clash at {}", request.getRequestURI());
        return build(HttpStatus.CONFLICT, ErrorCode.CONCURRENT_MODIFICATION,
                "Someone else changed this record while you were editing it. Reload and try again.", request);
    }

    /**
     * A unique or foreign key the service layer did not pre-check, or lost a
     * race against a concurrent insert.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleIntegrity(DataIntegrityViolationException ex,
                                                    HttpServletRequest request) {
        log.warn("Constraint violation at {}", request.getRequestURI(), ex);
        return build(HttpStatus.CONFLICT, ErrorCode.CONFLICT,
                "That change conflicts with an existing record.", request);
    }

    // ------------------------------------------------------------ routing

    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<ApiError> handleNoHandler(Exception ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "No such endpoint or resource.", request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> handleBadMethod(HttpRequestMethodNotSupportedException ex,
                                                     HttpServletRequest request) {
        return build(HttpStatus.METHOD_NOT_ALLOWED, ErrorCode.METHOD_NOT_ALLOWED,
                "%s is not supported on this endpoint.".formatted(request.getMethod()), request);
    }

    // ------------------------------------------------------------ catch-all

    /**
     * Includes {@link IllegalStateException} from the domain model. Those signal
     * that a service skipped a guard it should have applied, which is a bug on
     * this side rather than a caller mistake - hence 500, not 4xx.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unhandled {} at {} {}", ex.getClass().getSimpleName(), request.getMethod(),
                request.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR,
                "Something went wrong on our side. Please try again.", request);
    }

    private static String messageOf(FieldError error) {
        String message = error.getDefaultMessage();
        return message == null || message.isBlank() ? "This value is not valid." : message;
    }

    private static ResponseEntity<ApiError> build(HttpStatus status, String code, String message,
                                                  HttpServletRequest request) {
        return ResponseEntity.status(status)
                .body(ApiError.of(status.value(), code, message, request.getRequestURI()));
    }
}
