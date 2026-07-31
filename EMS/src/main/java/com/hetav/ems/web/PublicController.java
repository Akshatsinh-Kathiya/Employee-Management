package com.hetav.ems.web;

import com.hetav.ems.service.DepartmentService;
import com.hetav.ems.web.dto.DepartmentResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The only endpoints readable without signing in.
 *
 * <p>Grouped under one {@code /api/public} prefix rather than scattered as
 * individual {@code permitAll()} exceptions, so the security configuration has a
 * single line to review and nothing becomes publicly readable by accident.
 */
@RestController
@RequestMapping("/api/public")
public class PublicController {

    private final DepartmentService departmentService;

    public PublicController(DepartmentService departmentService) {
        this.departmentService = departmentService;
    }

    /**
     * Issues the CSRF cookie before the first state-changing request.
     *
     * <p>The sign-in and registration forms are the only POSTs made by a caller who
     * has not yet fetched anything from the API, so they need somewhere to pick up
     * a token. The response body is empty - the token travels as a readable cookie,
     * which the client echoes back in the {@code X-XSRF-TOKEN} header.
     */
    @GetMapping("/csrf")
    public ResponseEntity<Void> csrf() {
        return ResponseEntity.noContent().build();
    }

    /** Departments an applicant can name on the registration form. */
    @GetMapping("/departments")
    public ResponseEntity<List<DepartmentResponse>> departments() {
        return ResponseEntity.ok(departmentService.listActiveForRegistration());
    }
}
