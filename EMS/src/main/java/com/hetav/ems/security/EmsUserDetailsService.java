package com.hetav.ems.security;

import com.hetav.ems.repository.EmployeeRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmsUserDetailsService implements UserDetailsService {

    private final EmployeeRepository employeeRepository;

    public EmsUserDetailsService(EmployeeRepository employeeRepository) {
        this.employeeRepository = employeeRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return employeeRepository.findByEmailIgnoreCase(email)
                .map(EmsUserDetails::new)
                // The message is intentionally generic. DaoAuthenticationProvider
                // is configured to hide it and report "Bad credentials" instead,
                // so an attacker cannot distinguish an unknown e-mail from a
                // wrong password.
                .orElseThrow(() -> new UsernameNotFoundException("No account for the supplied credentials"));
    }
}
