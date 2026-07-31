package com.hetav.ems.domain;

import com.hetav.ems.domain.enums.EmployeeStatus;
import com.hetav.ems.domain.enums.Gender;
import com.hetav.ems.domain.enums.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/**
 * An employee account: both the person's details and their login credential.
 *
 * <p><strong>Why the setters look asymmetric.</strong> The product rule is that
 * employees may edit their own personal details but never their own
 * professional details (department, designation, salary, role, joining date,
 * status, email or employee ID). Rather than trusting every controller to
 * filter fields, this entity exposes no setter at all for the restricted
 * fields. The only ways to change them are the intention-revealing methods
 * below - {@link #approve}, {@link #reject}, {@link #activate},
 * {@link #deactivate} and {@link #updateProfessionalDetails} - which the admin
 * service alone calls. A self-service endpoint physically cannot mutate a
 * restricted field, so the rule cannot be bypassed by a crafted request body.
 */
@Entity
@Table(
        name = "employees",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_employees_email", columnNames = "email"),
                @UniqueConstraint(name = "uk_employees_employee_id", columnNames = "employee_id")
        },
        indexes = {
                @Index(name = "idx_employees_status", columnList = "status"),
                @Index(name = "idx_employees_role", columnList = "role"),
                @Index(name = "idx_employees_department", columnList = "department_id"),
                @Index(name = "idx_employees_name", columnList = "last_name, first_name"),
                @Index(name = "idx_employees_created_at", columnList = "created_at")
        }
)
public class Employee extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Human-facing business key such as {@code ENG-2026-0007}. Assigned when the
     * registration is approved, because the format embeds the department code -
     * a pending employee has no department yet, and therefore no employee ID.
     */
    @Size(max = 24)
    @Column(name = "employee_id", length = 24)
    private String employeeId;

    // ---------------------------------------------------------------- identity

    @NotBlank
    @Email
    @Size(max = 160)
    @Column(name = "email", nullable = false, length = 160)
    private String email;

    @NotBlank
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "password_changed_at", nullable = false)
    private Instant passwordChangedAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    // ------------------------------------------------------- personal details

    @NotBlank
    @Size(max = 60)
    @Column(name = "first_name", nullable = false, length = 60)
    private String firstName;

    @NotBlank
    @Size(max = 60)
    @Column(name = "last_name", nullable = false, length = 60)
    private String lastName;

    @Size(max = 30)
    @Column(name = "phone", length = 30)
    private String phone;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender", length = 20)
    private Gender gender;

    @Valid
    @Embedded
    private Address address = Address.empty();

    // --------------------------------------------------- professional details

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id", foreignKey = @jakarta.persistence.ForeignKey(name = "fk_employees_department"))
    private Department department;

    /**
     * Department the applicant asked for at registration. Advisory only - the
     * approving admin decides the real {@link #department}. Kept separate so an
     * applicant's wish can never be mistaken for an approved assignment.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requested_department_id",
            foreignKey = @jakarta.persistence.ForeignKey(name = "fk_employees_requested_department"))
    private Department requestedDepartment;

    @Size(max = 80)
    @Column(name = "designation", length = 80)
    private String designation;

    @PositiveOrZero
    @Column(name = "salary", precision = 12, scale = 2)
    private BigDecimal salary;

    @Column(name = "joining_date")
    private LocalDate joiningDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private Role role = Role.EMPLOYEE;

    // ------------------------------------------------------------- lifecycle

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private EmployeeStatus status = EmployeeStatus.PENDING;

    @Size(max = 500)
    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by_id", foreignKey = @jakarta.persistence.ForeignKey(name = "fk_employees_reviewed_by"))
    private Employee reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    /**
     * Optimistic lock. Two admins opening the same pending registration and
     * both clicking Approve would otherwise silently overwrite each other; the
     * second write now fails and the UI can reload.
     */
    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Employee() {
        // for JPA
    }

    private Employee(String email, String passwordHash, String firstName, String lastName, Role role,
                     EmployeeStatus status) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.firstName = firstName;
        this.lastName = lastName;
        this.role = role;
        this.status = status;
        this.passwordChangedAt = Instant.now();
    }

    /**
     * Creates a self-registered applicant. Always starts {@code PENDING} with
     * the {@code EMPLOYEE} role - a registration form can never mint an admin.
     */
    public static Employee register(String email, String passwordHash, String firstName, String lastName) {
        return new Employee(email, passwordHash, firstName, lastName, Role.EMPLOYEE, EmployeeStatus.PENDING);
    }

    /**
     * Creates the bootstrap administrator, which skips the approval flow
     * because there is nobody available to approve it.
     */
    public static Employee createAdmin(String email, String passwordHash, String firstName, String lastName) {
        Employee admin = new Employee(email, passwordHash, firstName, lastName, Role.ADMIN, EmployeeStatus.ACTIVE);
        admin.joiningDate = LocalDate.now();
        admin.designation = "System Administrator";
        return admin;
    }

    // ------------------------------------------------- employee-owned changes

    /**
     * The complete set of fields an employee is allowed to change about
     * themselves. Anything absent from this signature is, by construction, not
     * self-editable.
     */
    public void updatePersonalDetails(String firstName, String lastName, String phone, LocalDate dateOfBirth,
                                      Gender gender, Address address) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.phone = phone;
        this.dateOfBirth = dateOfBirth;
        this.gender = gender;
        this.address = address == null ? Address.empty() : address;
    }

    public void changePassword(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
        this.passwordChangedAt = Instant.now();
    }

    public void recordSuccessfulLogin() {
        this.lastLoginAt = Instant.now();
    }

    // ---------------------------------------------------- admin-only changes

    /**
     * Approves a pending registration, assigning the professional details that
     * the applicant was not allowed to choose.
     *
     * @throws IllegalStateException if the account is not awaiting review;
     *                               callers should check {@link #getStatus()}
     *                               first and return a 409 instead.
     */
    public void approve(Employee reviewer, String employeeId, Department department, String designation,
                        BigDecimal salary, LocalDate joiningDate) {
        requireTransitionTo(EmployeeStatus.ACTIVE);
        this.employeeId = employeeId;
        this.department = department;
        this.designation = designation;
        this.salary = salary;
        this.joiningDate = joiningDate;
        this.rejectionReason = null;
        this.status = EmployeeStatus.ACTIVE;
        recordReview(reviewer);
    }

    public void reject(Employee reviewer, String reason) {
        requireTransitionTo(EmployeeStatus.REJECTED);
        this.status = EmployeeStatus.REJECTED;
        this.rejectionReason = reason;
        recordReview(reviewer);
    }

    public void deactivate(Employee reviewer) {
        requireTransitionTo(EmployeeStatus.INACTIVE);
        this.status = EmployeeStatus.INACTIVE;
        recordReview(reviewer);
    }

    public void activate(Employee reviewer) {
        requireTransitionTo(EmployeeStatus.ACTIVE);
        this.status = EmployeeStatus.ACTIVE;
        recordReview(reviewer);
    }

    public void updateProfessionalDetails(Department department, String designation, BigDecimal salary,
                                          LocalDate joiningDate) {
        this.department = department;
        this.designation = designation;
        this.salary = salary;
        this.joiningDate = joiningDate;
    }

    /** Used only when promoting/demoting an account; see AdminEmployeeService. */
    public void changeRole(Role role) {
        this.role = role;
    }

    /**
     * Backfills the business key for records that predate a department
     * assignment (for example the bootstrap admin).
     */
    public void assignEmployeeId(String employeeId) {
        if (this.employeeId != null) {
            throw new IllegalStateException("employeeId is already assigned and is immutable");
        }
        this.employeeId = employeeId;
    }

    private void recordReview(Employee reviewer) {
        this.reviewedBy = reviewer;
        this.reviewedAt = Instant.now();
    }

    private void requireTransitionTo(EmployeeStatus target) {
        if (!this.status.canTransitionTo(target)) {
            throw new IllegalStateException(
                    "Cannot move employee %s from %s to %s".formatted(id, status, target));
        }
    }

    // ------------------------------------------------------------- accessors

    public Long getId() {
        return id;
    }

    public String getEmployeeId() {
        return employeeId;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Instant getPasswordChangedAt() {
        return passwordChangedAt;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getFullName() {
        return firstName + " " + lastName;
    }

    public String getPhone() {
        return phone;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public Gender getGender() {
        return gender;
    }

    public Address getAddress() {
        return address;
    }

    public Department getDepartment() {
        return department;
    }

    public Department getRequestedDepartment() {
        return requestedDepartment;
    }

    public void setRequestedDepartment(Department requestedDepartment) {
        this.requestedDepartment = requestedDepartment;
    }

    public String getDesignation() {
        return designation;
    }

    public BigDecimal getSalary() {
        return salary;
    }

    public LocalDate getJoiningDate() {
        return joiningDate;
    }

    public Role getRole() {
        return role;
    }

    public EmployeeStatus getStatus() {
        return status;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public Employee getReviewedBy() {
        return reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public long getVersion() {
        return version;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Employee that)) {
            return false;
        }
        return id != null && id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        // Deliberately excludes email, password hash and salary so that entity
        // logging can never leak personal data.
        return "Employee{id=%s, employeeId=%s, status=%s, role=%s}".formatted(id, employeeId, status, role);
    }
}
