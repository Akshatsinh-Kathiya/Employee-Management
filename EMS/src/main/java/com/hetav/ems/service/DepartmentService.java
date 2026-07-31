package com.hetav.ems.service;

import com.hetav.ems.domain.Department;
import com.hetav.ems.repository.DepartmentRepository;
import com.hetav.ems.repository.EmployeeRepository;
import com.hetav.ems.web.dto.DepartmentRequest;
import com.hetav.ems.web.dto.DepartmentResponse;
import com.hetav.ems.web.error.ConflictException;
import com.hetav.ems.web.error.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class DepartmentService {

    private static final Logger log = LoggerFactory.getLogger(DepartmentService.class);

    private final DepartmentRepository departmentRepository;
    private final EmployeeRepository employeeRepository;

    public DepartmentService(DepartmentRepository departmentRepository, EmployeeRepository employeeRepository) {
        this.departmentRepository = departmentRepository;
        this.employeeRepository = employeeRepository;
    }

    /**
     * Feeds the department picker on the public registration form. Only active
     * departments, and only their names - no descriptions and no headcounts, since
     * this is readable without signing in.
     */
    @Transactional(readOnly = true)
    public List<DepartmentResponse> listActiveForRegistration() {
        return departmentRepository.findByActiveTrueOrderByNameAsc().stream()
                .map(DepartmentResponse::publicView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DepartmentResponse> listAll() {
        return departmentRepository.findAllByOrderByNameAsc().stream()
                .map(department -> DepartmentResponse.adminView(department,
                        employeeRepository.countByDepartmentId(department.getId())))
                .toList();
    }

    @Transactional
    public DepartmentResponse create(DepartmentRequest request) {
        String name = request.normalisedName();
        String code = request.normalisedCode();
        requireNameFree(name);
        requireCodeFree(code);

        Department department = new Department(name, code, blankToNull(request.description()));
        department.setActive(request.active());
        Department saved = departmentRepository.save(department);

        log.info("Department {} ({}) created", saved.getId(), code);
        return DepartmentResponse.adminView(saved, 0);
    }

    @Transactional
    public DepartmentResponse update(Long departmentId, DepartmentRequest request) {
        Department department = departmentRepository.findById(departmentId)
                .orElseThrow(() -> NotFoundException.department(departmentId));

        String name = request.normalisedName();
        String code = request.normalisedCode();
        if (!department.getName().equalsIgnoreCase(name)) {
            requireNameFree(name);
        }
        if (!department.getCode().equalsIgnoreCase(code)) {
            requireCodeFree(code);
        }

        department.setName(name);
        department.setCode(code);
        department.setDescription(blankToNull(request.description()));
        department.setActive(request.active());

        log.info("Department {} updated", departmentId);
        return DepartmentResponse.adminView(department, employeeRepository.countByDepartmentId(departmentId));
    }

    /**
     * Deletes a department only while nothing references it.
     *
     * <p>Cascading the delete to its employees would be a catastrophic reading of
     * "delete department", and nulling their department would leave approved
     * employees in an impossible state. Deactivation is the operation the caller
     * almost always wants, so the error says so.
     */
    @Transactional
    public void delete(Long departmentId) {
        Department department = departmentRepository.findById(departmentId)
                .orElseThrow(() -> NotFoundException.department(departmentId));

        long assigned = employeeRepository.countByDepartmentId(departmentId);
        if (assigned > 0) {
            throw ConflictException.departmentInUse(department.getName(), assigned);
        }

        departmentRepository.delete(department);
        log.info("Department {} deleted", departmentId);
    }

    private void requireNameFree(String name) {
        if (departmentRepository.existsByNameIgnoreCase(name)) {
            throw ConflictException.departmentExists("name", name);
        }
    }

    private void requireCodeFree(String code) {
        if (departmentRepository.existsByCodeIgnoreCase(code)) {
            throw ConflictException.departmentExists("code", code);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
