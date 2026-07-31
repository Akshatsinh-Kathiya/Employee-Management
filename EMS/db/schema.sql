-- ===========================================================================
-- Employee Management System - MySQL schema
--
-- This is the canonical DDL. It matches the JPA entities exactly, so a database
-- created from this file passes Hibernate's `ddl-auto: validate` (the setting the
-- `prod` profile uses).
--
-- The default profile runs with `ddl-auto: update`, which builds these tables
-- automatically on first start - convenient for local work. For any deployment
-- you care about, run this file yourself and start with `--spring.profiles.active=prod`
-- so that Hibernate verifies the schema instead of altering it.
--
--   mysql -u root -p < db/schema.sql
--
-- Conventions used throughout:
--   * snake_case identifiers, plural table names
--   * every table carries created_at / updated_at
--   * indexes named idx_<table>_<columns>, constraints uk_ / fk_
--   * utf8mb4 so names, addresses and reasons accept any script and emoji
-- ===========================================================================

CREATE DATABASE IF NOT EXISTS ems_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE ems_db;

-- ---------------------------------------------------------------------------
-- departments
--
-- A separate table rather than a free-text column on employees: it lets a
-- department be renamed in one place, gives the filter an indexed foreign key,
-- and makes the set of valid departments a database constraint rather than a
-- convention.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS departments (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    name         VARCHAR(80)  NOT NULL,
    -- Short uppercase key. Becomes the prefix of every employee ID issued for
    -- this department, e.g. ENG -> ENG-2026-0001.
    code         VARCHAR(8)   NOT NULL,
    description  VARCHAR(255) NULL,
    -- Soft disable. An inactive department is hidden from pickers but stays
    -- referenced by historical employee rows, so the foreign key never dangles.
    active       BIT(1)       NOT NULL DEFAULT b'1',
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,

    PRIMARY KEY (id),
    CONSTRAINT uk_departments_name UNIQUE (name),
    CONSTRAINT uk_departments_code UNIQUE (code)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- ---------------------------------------------------------------------------
-- employees
--
-- Both the person's record and their login credential. The address is embedded
-- rather than normalised into its own table: an employee has exactly one, it is
-- never shared and never queried independently, so a join would cost more than
-- it saves.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS employees (
    id                       BIGINT       NOT NULL AUTO_INCREMENT,

    -- Human-facing business key, e.g. ENG-2026-0007. NULL until the registration
    -- is approved, because the format embeds the department code and a pending
    -- applicant has no department yet.
    employee_id              VARCHAR(24)  NULL,

    -- --- identity ---------------------------------------------------------
    email                    VARCHAR(160) NOT NULL,
    -- BCrypt output is always 60 characters; 100 leaves room to migrate to a
    -- longer algorithm without an ALTER on a large table.
    password_hash            VARCHAR(100) NOT NULL,
    password_changed_at      DATETIME(6)  NOT NULL,
    last_login_at            DATETIME(6)  NULL,

    -- --- personal details (employee-editable) -----------------------------
    first_name               VARCHAR(60)  NOT NULL,
    last_name                VARCHAR(60)  NOT NULL,
    phone                    VARCHAR(30)  NULL,
    date_of_birth            DATE         NULL,
    gender                   VARCHAR(20)  NULL,
    address_line1            VARCHAR(120) NULL,
    address_line2            VARCHAR(120) NULL,
    city                     VARCHAR(80)  NULL,
    state                    VARCHAR(80)  NULL,
    postal_code              VARCHAR(20)  NULL,
    country                  VARCHAR(80)  NULL,

    -- --- professional details (admin-only) --------------------------------
    department_id            BIGINT       NULL,
    -- What the applicant asked for at registration. Advisory only; the approving
    -- admin decides the real department. Kept separate so a wish can never be
    -- mistaken for an approved assignment.
    requested_department_id  BIGINT       NULL,
    designation              VARCHAR(80)  NULL,
    salary                   DECIMAL(12, 2) NULL,
    joining_date             DATE         NULL,
    role                     VARCHAR(20)  NOT NULL DEFAULT 'EMPLOYEE',

    -- --- lifecycle --------------------------------------------------------
    -- PENDING -> ACTIVE | REJECTED; ACTIVE <-> INACTIVE. REJECTED is terminal.
    status                   VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    rejection_reason         VARCHAR(500) NULL,
    reviewed_by_id           BIGINT       NULL,
    reviewed_at              DATETIME(6)  NULL,

    -- Optimistic lock. Two admins approving the same registration at once would
    -- otherwise silently overwrite each other; the second write now fails.
    version                  BIGINT       NOT NULL DEFAULT 0,

    created_at               DATETIME(6)  NOT NULL,
    updated_at               DATETIME(6)  NOT NULL,

    PRIMARY KEY (id),

    CONSTRAINT uk_employees_email       UNIQUE (email),
    CONSTRAINT uk_employees_employee_id UNIQUE (employee_id),

    -- RESTRICT on department: deleting a department that still has employees is
    -- refused at the database level as well as in the service, because neither
    -- cascading the delete nor orphaning the employees is an acceptable outcome.
    CONSTRAINT fk_employees_department
        FOREIGN KEY (department_id) REFERENCES departments (id)
        ON DELETE RESTRICT ON UPDATE CASCADE,

    CONSTRAINT fk_employees_requested_department
        FOREIGN KEY (requested_department_id) REFERENCES departments (id)
        ON DELETE SET NULL ON UPDATE CASCADE,

    -- SET NULL on reviewer: deleting an admin must not delete or block the
    -- employees they approved. The audit log keeps the historical record of who
    -- approved what.
    CONSTRAINT fk_employees_reviewed_by
        FOREIGN KEY (reviewed_by_id) REFERENCES employees (id)
        ON DELETE SET NULL ON UPDATE CASCADE,

    -- Supports the status filter and the pending-registrations queue.
    INDEX idx_employees_status (status),
    INDEX idx_employees_role (role),
    INDEX idx_employees_department (department_id),
    -- Supports sorting the directory by name.
    INDEX idx_employees_name (last_name, first_name),
    -- Supports the default "newest first" ordering and the dashboard's recent list.
    INDEX idx_employees_created_at (created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- ---------------------------------------------------------------------------
-- employee_id_sequences
--
-- Counter behind employee IDs, one row per department+year.
--
-- The obvious alternative - SELECT MAX(...) over the numeric tail of
-- employees.employee_id - needs vendor-specific string casting and races between
-- two concurrent approvals. A counter row read under a pessimistic write lock is
-- portable, safe under concurrency, and keeps issuing fresh numbers even after
-- old employee rows are deleted.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS employee_id_sequences (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    -- Namespace the counter belongs to, e.g. 'ENG-2026'.
    scope       VARCHAR(32) NOT NULL,
    last_value  INT         NOT NULL DEFAULT 0,

    PRIMARY KEY (id),
    CONSTRAINT uk_employee_id_sequences_scope UNIQUE (scope)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- ---------------------------------------------------------------------------
-- audit_logs
--
-- Append-only record of who did what to whom.
--
-- Actor and subject are plain values, NOT foreign keys, and that is deliberate:
-- an audit trail has to survive the deletion of the employee it describes, and
-- ON DELETE CASCADE would erase exactly the evidence that a deletion happened.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS audit_logs (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    action         VARCHAR(40)  NOT NULL,
    -- NULL for anonymous events, such as a failed sign-in on an unknown address.
    actor_id       BIGINT       NULL,
    actor_email    VARCHAR(160) NULL,
    subject_id     BIGINT       NULL,
    subject_email  VARCHAR(160) NULL,
    -- Short human-readable summary. Never contains passwords or salaries.
    detail         VARCHAR(500) NULL,
    occurred_at    DATETIME(6)  NOT NULL,

    PRIMARY KEY (id),

    INDEX idx_audit_logs_occurred_at (occurred_at),
    INDEX idx_audit_logs_subject (subject_id),
    INDEX idx_audit_logs_action (action)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci;

-- ---------------------------------------------------------------------------
-- Application database user
--
-- Uncomment and set a real password. The application never needs DDL rights when
-- running under the `prod` profile, so it is not granted any.
-- ---------------------------------------------------------------------------
-- CREATE USER IF NOT EXISTS 'ems_app'@'localhost' IDENTIFIED BY 'replace-me';
-- GRANT SELECT, INSERT, UPDATE, DELETE ON ems_db.* TO 'ems_app'@'localhost';
-- FLUSH PRIVILEGES;
