package com.hetav.ems.web.dto;

import com.hetav.ems.domain.enums.Role;
import jakarta.validation.constraints.NotNull;

public record ChangeRoleRequest(

        @NotNull(message = "Choose a role.")
        Role role
) {
}
