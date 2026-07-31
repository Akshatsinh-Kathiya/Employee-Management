package com.hetav.ems.domain;

import com.hetav.ems.domain.enums.EmployeeStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The status machine, tested exhaustively.
 *
 * These rules decide who can sign in, so the transition table is worth asserting
 * directly rather than only through the endpoints that consult it.
 */
@DisplayName("EmployeeStatus")
class EmployeeStatusTest {

    @Test
    @DisplayName("only ACTIVE may sign in")
    void onlyActiveCanSignIn() {
        assertThat(EmployeeStatus.ACTIVE.canSignIn()).isTrue();
        assertThat(EmployeeStatus.PENDING.canSignIn()).isFalse();
        assertThat(EmployeeStatus.INACTIVE.canSignIn()).isFalse();
        assertThat(EmployeeStatus.REJECTED.canSignIn()).isFalse();
    }

    @Test
    @DisplayName("only PENDING is awaiting review")
    void onlyPendingAwaitsReview() {
        assertThat(EmployeeStatus.PENDING.isAwaitingReview()).isTrue();
        assertThat(EmployeeStatus.ACTIVE.isAwaitingReview()).isFalse();
        assertThat(EmployeeStatus.INACTIVE.isAwaitingReview()).isFalse();
        assertThat(EmployeeStatus.REJECTED.isAwaitingReview()).isFalse();
    }

    @Test
    @DisplayName("PENDING may become ACTIVE or REJECTED, and nothing else")
    void pendingTransitions() {
        assertThat(EmployeeStatus.PENDING.allowedTransitions())
                .containsExactlyInAnyOrder(EmployeeStatus.ACTIVE, EmployeeStatus.REJECTED);
    }

    @Test
    @DisplayName("ACTIVE may only be deactivated")
    void activeTransitions() {
        assertThat(EmployeeStatus.ACTIVE.allowedTransitions())
                .containsExactly(EmployeeStatus.INACTIVE);
    }

    @Test
    @DisplayName("INACTIVE may only be reactivated")
    void inactiveTransitions() {
        assertThat(EmployeeStatus.INACTIVE.allowedTransitions())
                .containsExactly(EmployeeStatus.ACTIVE);
    }

    @Test
    @DisplayName("REJECTED is terminal")
    void rejectedIsTerminal() {
        assertThat(EmployeeStatus.REJECTED.allowedTransitions()).isEmpty();

        for (EmployeeStatus target : EmployeeStatus.values()) {
            assertThat(EmployeeStatus.REJECTED.canTransitionTo(target))
                    .as("REJECTED -> %s must be refused", target)
                    .isFalse();
        }
    }

    @ParameterizedTest
    @EnumSource(EmployeeStatus.class)
    @DisplayName("no status may transition to itself")
    void noSelfTransitions(EmployeeStatus status) {
        // A no-op transition would make "approve an already-approved employee"
        // silently succeed and reissue an employee ID.
        assertThat(status.canTransitionTo(status)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(EmployeeStatus.class)
    @DisplayName("PENDING is never reachable again once left")
    void pendingIsNotReachable(EmployeeStatus from) {
        assertThat(from.canTransitionTo(EmployeeStatus.PENDING)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = EmployeeStatus.class, names = {"ACTIVE", "INACTIVE", "REJECTED"})
    @DisplayName("REJECTED is only reachable from PENDING")
    void rejectionOnlyFromPending(EmployeeStatus from) {
        assertThat(from.canTransitionTo(EmployeeStatus.REJECTED)).isFalse();
        assertThat(EmployeeStatus.PENDING.canTransitionTo(EmployeeStatus.REJECTED)).isTrue();
    }
}
