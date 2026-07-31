package com.hetav.ems.web.dto;

import com.hetav.ems.domain.enums.EmployeeStatus;
import com.hetav.ems.domain.enums.Role;
import com.hetav.ems.security.EmsUserDetails;
import com.hetav.ems.support.Initials;

/**
 * The minimum the front end needs to draw the shell: who is signed in, what they
 * are allowed to see, and the initials for the avatar. Deliberately small - it is
 * fetched on every page load.
 */
public record CurrentUserResponse(
        Long id,
        String fullName,
        String initials,
        String email,
        Role role,
        EmployeeStatus status
) {

    public static CurrentUserResponse from(EmsUserDetails user) {
        return new CurrentUserResponse(
                user.getId(),
                user.getFullName(),
                Initials.of(user.getFullName()),
                user.getEmail(),
                user.getRole(),
                user.getStatus());
    }
}
