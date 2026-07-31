-- ===========================================================================
-- Employee Management System - optional sample data
--
-- Load AFTER the application has started at least once, so that the departments
-- and the bootstrap administrator already exist:
--
--   mysql -u root -p ems_db < db/seed.sql
--
-- Gives you a populated dashboard: employees across several departments and
-- every lifecycle state, including two waiting in the approval queue so the
-- review flow can be exercised immediately.
--
-- WARNING - development only. Every account below shares the password
-- `DemoPass123`. Never load this into anything reachable from the internet.
-- ===========================================================================

USE ems_db;

-- BCrypt hash of `DemoPass123` at cost 12, generated with the application's own
-- encoder. Reused across all demo accounts, which is exactly the practice this
-- system's password rules exist to discourage - acceptable only because these
-- are throwaway fixtures.
SET @demo_hash = '$2a$12$/nd4X3DrR/OjVOvVl/m2D.tQnT8RBe9KTLdqcX.milNGSk.Y4N7te';

SET @now = NOW(6);

-- Resolved once so the inserts stay readable. Set before the INSERT because
-- MySQL forbids selecting from a table inside a subquery of an insert into that
-- same table.
SET @admin_id = (SELECT id FROM employees WHERE role = 'ADMIN' ORDER BY id LIMIT 1);

SET @dept_eng = (SELECT id FROM departments WHERE code = 'ENG');
SET @dept_hr  = (SELECT id FROM departments WHERE code = 'HR');
SET @dept_fin = (SELECT id FROM departments WHERE code = 'FIN');
SET @dept_mkt = (SELECT id FROM departments WHERE code = 'MKT');
SET @dept_sup = (SELECT id FROM departments WHERE code = 'SUP');

-- ---------------------------------------------------------------------------
-- Active employees
-- ---------------------------------------------------------------------------
INSERT INTO employees (
    employee_id, email, password_hash, password_changed_at,
    first_name, last_name, phone, date_of_birth, gender,
    address_line1, city, state, postal_code, country,
    department_id, designation, salary, joining_date,
    role, status, reviewed_by_id, reviewed_at, version, created_at, updated_at
) VALUES
('ENG-2026-0001', 'aditi.sharma@ems.local', @demo_hash, @now,
 'Aditi', 'Sharma', '+91 98200 11223', '1993-02-14', 'FEMALE',
 '14 Turing Lane', 'Bengaluru', 'Karnataka', '560001', 'India',
 @dept_eng, 'Senior Software Engineer', 2150000.00, '2026-01-12',
 'EMPLOYEE', 'ACTIVE', @admin_id, @now, 0, @now, @now),

('ENG-2026-0002', 'rahul.mehta@ems.local', @demo_hash, @now,
 'Rahul', 'Mehta', '+91 98200 44556', '1996-07-30', 'MALE',
 '3 Hopper Street', 'Pune', 'Maharashtra', '411001', 'India',
 @dept_eng, 'Software Engineer', 1450000.00, '2026-02-02',
 'EMPLOYEE', 'ACTIVE', @admin_id, @now, 0, @now, @now),

('ENG-2026-0003', 'sara.iqbal@ems.local', @demo_hash, @now,
 'Sara', 'Iqbal', '+91 99100 77889', '1991-11-05', 'FEMALE',
 '88 Knuth Avenue', 'Hyderabad', 'Telangana', '500081', 'India',
 @dept_eng, 'Engineering Manager', 3200000.00, '2026-01-05',
 'EMPLOYEE', 'ACTIVE', @admin_id, @now, 0, @now, @now),

('HR-2026-0001', 'priya.nair@ems.local', @demo_hash, @now,
 'Priya', 'Nair', '+91 97400 22110', '1990-05-19', 'FEMALE',
 '7 Banyan Road', 'Kochi', 'Kerala', '682001', 'India',
 @dept_hr, 'HR Business Partner', 1350000.00, '2026-01-19',
 'EMPLOYEE', 'ACTIVE', @admin_id, @now, 0, @now, @now),

('FIN-2026-0001', 'vikram.desai@ems.local', @demo_hash, @now,
 'Vikram', 'Desai', '+91 90040 33221', '1988-09-23', 'MALE',
 '21 Ledger Street', 'Ahmedabad', 'Gujarat', '380009', 'India',
 @dept_fin, 'Financial Analyst', 1280000.00, '2026-02-16',
 'EMPLOYEE', 'ACTIVE', @admin_id, @now, 0, @now, @now),

('MKT-2026-0001', 'neha.kulkarni@ems.local', @demo_hash, @now,
 'Neha', 'Kulkarni', '+91 90900 55443', '1995-03-08', 'PREFER_NOT_TO_SAY',
 '5 Beacon Lane', 'Mumbai', 'Maharashtra', '400020', 'India',
 @dept_mkt, 'Marketing Specialist', 1120000.00, '2026-03-02',
 'EMPLOYEE', 'ACTIVE', @admin_id, @now, 0, @now, @now);

-- ---------------------------------------------------------------------------
-- A deactivated employee - keeps their record and employee ID, cannot sign in
-- ---------------------------------------------------------------------------
INSERT INTO employees (
    employee_id, email, password_hash, password_changed_at,
    first_name, last_name, phone, date_of_birth, gender,
    department_id, designation, salary, joining_date,
    role, status, reviewed_by_id, reviewed_at, version, created_at, updated_at
) VALUES
('SUP-2026-0001', 'arjun.rao@ems.local', @demo_hash, @now,
 'Arjun', 'Rao', '+91 91500 66778', '1994-12-01', 'MALE',
 @dept_sup, 'Support Specialist', 890000.00, '2026-01-26',
 'EMPLOYEE', 'INACTIVE', @admin_id, @now, 0, @now, @now);

-- ---------------------------------------------------------------------------
-- A declined registration - terminal, with the reason the applicant is shown
-- ---------------------------------------------------------------------------
INSERT INTO employees (
    email, password_hash, password_changed_at,
    first_name, last_name, role, status, rejection_reason,
    reviewed_by_id, reviewed_at, version, created_at, updated_at
) VALUES
('declined.applicant@ems.local', @demo_hash, @now,
 'Rohit', 'Verma', 'EMPLOYEE', 'REJECTED',
 'Duplicate application - an account already exists under a different address.',
 @admin_id, @now, 0, @now, @now);

-- ---------------------------------------------------------------------------
-- Pending registrations - no employee ID, no department, no salary.
-- These are what the approval queue is for; approve one to see an employee ID
-- generated and the account become able to sign in.
-- ---------------------------------------------------------------------------
INSERT INTO employees (
    email, password_hash, password_changed_at,
    first_name, last_name, phone, date_of_birth, gender,
    address_line1, city, state, postal_code, country,
    requested_department_id, role, status, version, created_at, updated_at
) VALUES
('ananya.iyer@ems.local', @demo_hash, @now,
 'Ananya', 'Iyer', '+91 93400 12345', '1997-06-11', 'FEMALE',
 '12 Marine Drive', 'Chennai', 'Tamil Nadu', '600001', 'India',
 @dept_eng, 'EMPLOYEE', 'PENDING', 0,
 DATE_SUB(@now, INTERVAL 3 DAY), DATE_SUB(@now, INTERVAL 3 DAY)),

('daniel.fernandes@ems.local', @demo_hash, @now,
 'Daniel', 'Fernandes', '+91 88800 98765', '1992-10-27', 'MALE',
 '9 Hill Road', 'Panaji', 'Goa', '403001', 'India',
 @dept_fin, 'EMPLOYEE', 'PENDING', 0,
 DATE_SUB(@now, INTERVAL 1 DAY), DATE_SUB(@now, INTERVAL 1 DAY));

-- ---------------------------------------------------------------------------
-- Employee ID counters
--
-- THIS SECTION IS NOT OPTIONAL. The employee IDs above were written by hand, but
-- the application issues new ones from the employee_id_sequences table. Without
-- these rows the counters still read zero, so the very next approval would try to
-- issue ENG-2026-0001 again and fail on the unique constraint.
--
-- ON DUPLICATE KEY ensures the counter only ever moves forward, so re-running
-- this file cannot rewind a sequence that has since advanced.
-- ---------------------------------------------------------------------------
INSERT INTO employee_id_sequences (scope, last_value) VALUES
    ('ENG-2026', 3),
    ('HR-2026',  1),
    ('FIN-2026', 1),
    ('MKT-2026', 1),
    ('SUP-2026', 1)
ON DUPLICATE KEY UPDATE last_value = GREATEST(last_value, VALUES(last_value));

-- ---------------------------------------------------------------------------
-- Audit entries, so the activity timeline on a profile is not empty
-- ---------------------------------------------------------------------------
INSERT INTO audit_logs (action, actor_id, actor_email, subject_id, subject_email, detail, occurred_at)
SELECT 'REGISTERED', e.id, e.email, e.id, e.email, 'Registration submitted, awaiting review',
       DATE_SUB(@now, INTERVAL 5 DAY)
FROM employees e
WHERE e.email LIKE '%@ems.local' AND e.role = 'EMPLOYEE';

-- Resolved into a variable rather than a subquery, because employees is both the
-- source of this SELECT and referenced by the row being written.
SET @admin_email = (SELECT email FROM employees WHERE id = @admin_id);

INSERT INTO audit_logs (action, actor_id, actor_email, subject_id, subject_email, detail, occurred_at)
SELECT 'APPROVED', @admin_id, @admin_email, e.id, e.email,
       CONCAT('Approved as ', e.designation), DATE_SUB(@now, INTERVAL 4 DAY)
FROM employees e
WHERE e.status IN ('ACTIVE', 'INACTIVE') AND e.role = 'EMPLOYEE';

SELECT CONCAT('Seeded ', COUNT(*), ' demo employees. Password for all of them: DemoPass123')
FROM employees WHERE email LIKE '%@ems.local' AND role = 'EMPLOYEE';
