package com.hetav.ems.web;

import com.hetav.ems.security.EmsUserDetails;
import com.hetav.ems.service.EmployeeSelfService;
import com.hetav.ems.web.dto.ChangePasswordRequest;
import com.hetav.ems.web.dto.EmployeeProfileResponse;
import com.hetav.ems.web.dto.UpdatePersonalDetailsRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Self-service endpoints, rooted at {@code /api/me}.
 *
 * <p>There is no employee identifier anywhere in these paths. The subject is
 * always the authenticated principal, so no request can nominate a different
 * employee and there is no ownership check to forget - the API surface has no way
 * to express the attack.
 */
@RestController
@RequestMapping("/api/me")
public class EmployeeSelfController {

    private final EmployeeSelfService employeeSelfService;

    public EmployeeSelfController(EmployeeSelfService employeeSelfService) {
        this.employeeSelfService = employeeSelfService;
    }

    @GetMapping
    public ResponseEntity<EmployeeProfileResponse> myProfile(@AuthenticationPrincipal EmsUserDetails principal) {
        return ResponseEntity.ok(employeeSelfService.myProfile(principal.getId()));
    }

    /**
     * Replaces the caller's personal details.
     *
     * <p>{@code PUT} rather than {@code PATCH} because the request body is the
     * complete personal section - a partial update would have to distinguish
     * "field omitted" from "field cleared", and JSON cannot express that without
     * extra machinery the form does not need.
     */
    @PutMapping("/personal-details")
    public ResponseEntity<EmployeeProfileResponse> updatePersonalDetails(
            @AuthenticationPrincipal EmsUserDetails principal,
            @Valid @RequestBody UpdatePersonalDetailsRequest request) {
        return ResponseEntity.ok(employeeSelfService.updateMyPersonalDetails(principal.getId(), request));
    }

    /** Returns 204: the new password is never echoed, not even as a confirmation. */
    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal EmsUserDetails principal,
                                               @Valid @RequestBody ChangePasswordRequest request) {
        employeeSelfService.changeMyPassword(principal.getId(), request);
        return ResponseEntity.noContent().build();
    }
}
