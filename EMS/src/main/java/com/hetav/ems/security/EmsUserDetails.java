package com.hetav.ems.security;

import com.hetav.ems.domain.Employee;
import com.hetav.ems.domain.enums.EmployeeStatus;
import com.hetav.ems.domain.enums.Role;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serializable;
import java.util.Collection;
import java.util.List;

/**
 * The authenticated principal stored in the HTTP session.
 *
 * <p>Deliberately a small immutable snapshot rather than the {@link Employee}
 * entity: a detached entity in the session would hold a stale object graph and
 * a lazy-loading proxy with no open persistence context.
 *
 * <p><strong>{@link #isEnabled()} always returns {@code true}, on purpose.</strong>
 * {@code DaoAuthenticationProvider} runs its pre-authentication checks - enabled,
 * locked, expired - <em>before</em> comparing the password. Reporting
 * "your registration is still pending" from there would tell an anonymous
 * caller which e-mail addresses exist and what state they are in, without ever
 * knowing a password. Instead the password is always verified first and
 * {@code AuthService} applies the status rule afterwards, so the informative
 * message is only ever shown to someone who already proved they own the
 * account. {@link #getStatus()} carries the status for that later check.
 */
public final class EmsUserDetails implements UserDetails, Serializable {

    private static final long serialVersionUID = 1L;

    private final Long id;
    private final String email;
    private final String passwordHash;
    private final String fullName;
    private final Role role;
    private final EmployeeStatus status;

    public EmsUserDetails(Employee employee) {
        this.id = employee.getId();
        this.email = employee.getEmail();
        this.passwordHash = employee.getPasswordHash();
        this.fullName = employee.getFullName();
        this.role = employee.getRole();
        this.status = employee.getStatus();
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getFullName() {
        return fullName;
    }

    public Role getRole() {
        return role;
    }

    public EmployeeStatus getStatus() {
        return status;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(role.authority()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        // See the class-level note: the status rule is enforced after the
        // password check, not here.
        return true;
    }

    @Override
    public String toString() {
        return "EmsUserDetails{id=%s, role=%s, status=%s}".formatted(id, role, status);
    }
}
