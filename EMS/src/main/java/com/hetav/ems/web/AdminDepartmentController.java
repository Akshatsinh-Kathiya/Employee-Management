package com.hetav.ems.web;

import com.hetav.ems.service.DepartmentService;
import com.hetav.ems.web.dto.DepartmentRequest;
import com.hetav.ems.web.dto.DepartmentResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/admin/departments")
@PreAuthorize("hasRole('ADMIN')")
public class AdminDepartmentController {

    private final DepartmentService departmentService;

    public AdminDepartmentController(DepartmentService departmentService) {
        this.departmentService = departmentService;
    }

    /** All departments including deactivated ones, each with its headcount. */
    @GetMapping
    public ResponseEntity<List<DepartmentResponse>> list() {
        return ResponseEntity.ok(departmentService.listAll());
    }

    @PostMapping
    public ResponseEntity<DepartmentResponse> create(@Valid @RequestBody DepartmentRequest request) {
        DepartmentResponse created = departmentService.create(request);
        return ResponseEntity.created(URI.create("/api/admin/departments/" + created.id())).body(created);
    }

    @PutMapping("/{departmentId}")
    public ResponseEntity<DepartmentResponse> update(@PathVariable Long departmentId,
                                                    @Valid @RequestBody DepartmentRequest request) {
        return ResponseEntity.ok(departmentService.update(departmentId, request));
    }

    /** Refused with 409 while any employee is still assigned; deactivate instead. */
    @DeleteMapping("/{departmentId}")
    public ResponseEntity<Void> delete(@PathVariable Long departmentId) {
        departmentService.delete(departmentId);
        return ResponseEntity.noContent().build();
    }
}
