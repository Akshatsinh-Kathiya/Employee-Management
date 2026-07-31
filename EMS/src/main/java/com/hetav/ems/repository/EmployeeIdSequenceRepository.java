package com.hetav.ems.repository;

import com.hetav.ems.domain.EmployeeIdSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface EmployeeIdSequenceRepository extends JpaRepository<EmployeeIdSequence, Long> {

    /**
     * Locks the counter row for the duration of the transaction so that two
     * concurrent approvals cannot be handed the same number.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EmployeeIdSequence> findByScope(String scope);
}
