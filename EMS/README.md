# Employee Management System

An employee registration, approval and administration platform.

Employees register themselves and wait. An administrator reviews each
registration, assigns the department, designation, salary and start date, and
approves it — only then can the employee sign in. From that point the employee
owns their personal details and nothing else; everything that carries authority
or money stays with the administrator.

**Spring Boot 3.3 · Java 17 · Hibernate/JPA · MySQL 8 · Vanilla HTML/CSS/JS · Maven**

---

## Contents

- [Quick start](#quick-start)
- [Configuration](#configuration)
- [How the workflow behaves](#how-the-workflow-behaves)
- [Permissions](#permissions)
- [API reference](#api-reference)
- [Architecture](#architecture)
- [Security](#security)
- [Testing](#testing)
- [Deployment notes](#deployment-notes)
- [Known limitations](#known-limitations)

---

## Quick start

### Prerequisites

| | Version | Notes |
|---|---|---|
| JDK | 17 or newer | `java -version` |
| MySQL | 8.0 or newer | running locally, or reachable over the network |
| Maven | — | not required; the bundled `mvnw` wrapper downloads it |

### 1. Create the database

```bash
mysql -u root -p < db/schema.sql
```

This creates `ems_db` with the full schema. Optionally load a handful of sample
employees for a populated dashboard:

```bash
mysql -u root -p ems_db < db/seed.sql
```

### 2. Configure

```bash
cp .env.example .env
```

Edit `.env` and set at minimum `EMS_DB_USERNAME`, `EMS_DB_PASSWORD` and
`EMS_ADMIN_PASSWORD`. Then export the values:

**PowerShell**

```powershell
Get-Content .env | ForEach-Object { if ($_ -match '^\s*([^#=]+)=(.*)$') { [Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim()) } }
```

**bash / zsh**

```bash
set -a && source .env && set +a
```

### 3. Run

```bash
./mvnw spring-boot:run
```

On Windows use `mvnw.cmd spring-boot:run`. Then open <http://localhost:8080>.

On first start the application seeds eight departments and creates the bootstrap
administrator, printing its email and employee ID to the console. Sign in with
`EMS_ADMIN_EMAIL` / `EMS_ADMIN_PASSWORD` and **change that password immediately**
via *Password & security*.

### Running from IntelliJ IDEA

Open the project directory — IntelliJ detects the Maven project automatically.
Run `EmsApplication`, and set the environment variables from `.env` in the run
configuration (*Run → Edit Configurations → Environment variables*).

### Building a deployable jar

```bash
./mvnw clean package
java -jar target/ems-1.0.0.jar --spring.profiles.active=prod
```

---

## Configuration

Everything is environment-driven; no credential is ever committed. Full list with
comments in [`.env.example`](.env.example).

| Variable | Default | Purpose |
|---|---|---|
| `EMS_SERVER_PORT` | `8080` | HTTP port |
| `EMS_DB_URL` | `jdbc:mysql://localhost:3306/ems_db?…` | JDBC URL |
| `EMS_DB_USERNAME` | `root` | database user |
| `EMS_DB_PASSWORD` | *(empty)* | database password |
| `EMS_ADMIN_EMAIL` | `admin@ems.local` | bootstrap admin, first start only |
| `EMS_ADMIN_PASSWORD` | `ChangeMe!2026` | **change this** |
| `EMS_COOKIE_SECURE` | `false` | set `true` when served over HTTPS |
| `EMS_SESSION_TIMEOUT` | `PT30M` | idle session timeout |
| `EMS_BCRYPT_STRENGTH` | `12` | BCrypt cost factor |
| `EMS_LOGIN_MAX_ATTEMPTS` | `5` | failures before throttling |
| `EMS_LOGIN_LOCKOUT` | `PT15M` | throttle window |

### Profiles

| Profile | `ddl-auto` | Use |
|---|---|---|
| *(default)* | `update` | local development — schema is created for you |
| `prod` | `validate` | deployment — schema must already match `db/schema.sql`, and the app is refused startup if it does not |

### Targeting Java 21

The build targets Java 17 because that is the most widely installed LTS. To
compile against 21 instead, change one property in `pom.xml`:

```xml
<java.version>21</java.version>
```

Nothing else needs to change — no source in the project uses an API newer than 17.

---

## How the workflow behaves

```
Employee registers
        │
        ▼
   PENDING ──────── cannot sign in; told "awaiting approval"
        │
        ├── admin approves ──▶ ACTIVE ──── can sign in
        │   (assigns department, designation,
        │    salary, joining date; an employee ID
        │    such as ENG-2026-0007 is generated)
        │                        │
        │                        ├── admin deactivates ──▶ INACTIVE
        │                        │                             │
        │                        └◀──── admin reactivates ─────┘
        │
        └── admin declines ──▶ REJECTED (terminal; reason shown to the applicant)
```

Three properties of this machine are worth stating because they are enforced, not
merely intended:

- **`REJECTED` is terminal.** It cannot be approved or reactivated afterwards.
- **No status transitions to itself**, so approving an already-approved employee
  is refused rather than silently reissuing an employee ID.
- **`PENDING` is never reachable again** once an account has left it.

The transitions live on `EmployeeStatus` and are covered exhaustively by
`EmployeeStatusTest`.

### Employee IDs

Format `CODE-YEAR-NNNN` — department code, joining year, then a counter within
that pair (`ENG-2026-0007`). Assigned at approval, because the format embeds the
department, and a pending applicant has not been assigned one yet. The counter is
a locked row in `employee_id_sequences` rather than a `MAX(...)` over existing
IDs: that is portable across databases, safe when two admins approve at the same
instant, and keeps issuing fresh numbers after old rows are deleted.

---

## Permissions

| | Employee | Admin |
|---|:---:|:---:|
| Register | ✅ | — |
| Sign in (once approved) | ✅ | ✅ |
| View own profile | ✅ | ✅ |
| Edit own **personal** details | ✅ | ✅ |
| Change own password | ✅ | ✅ |
| View own professional details | ✅ (read-only) | ✅ |
| Edit **anyone's** professional details | ❌ | ✅ |
| Edit another employee's personal details | ❌ | ❌ |
| View all employees, search, filter | ❌ | ✅ |
| Approve / decline registrations | ❌ | ✅ |
| Activate / deactivate | ❌ | ✅ |
| Change roles | ❌ | ✅ |
| Delete employees | ❌ | ✅ |
| Manage departments | ❌ | ✅ |

**Personal** (employee-owned): first name, last name, phone, date of birth,
gender, address.
**Professional** (admin-owned): email, employee ID, department, designation,
salary, role, joining date, status.

Note the one asymmetry that surprises people: an administrator *cannot* edit
another person's personal details. Your own name and address are yours. The admin
UI shows those fields marked read-only with the reason, rather than hiding them.

### How the field rule is enforced

Not by a filter that has to be remembered, but structurally, in three layers:

1. `UpdatePersonalDetailsRequest` has no field for salary, role, department or
   any other restricted value — so a crafted request body has nothing to bind to.
2. The `Employee` entity exposes no setter for those fields. The only way to
   change them is through intention-revealing methods (`approve`, `activate`,
   `updateProfessionalDetails`) that the admin service alone calls.
3. The self-service API has no employee-id path variable at all
   (`/api/me/...`, never `/api/employees/{id}/...`), so there is no parameter to
   substitute another employee's id into.

`SelfServiceTest.restrictedFieldsAreIgnored` proves this by sending every
forbidden field to the self-service endpoint and asserting nothing moved.

---

## API reference

All responses are JSON. Errors share one shape:

```json
{
  "timestamp": "2026-07-30T12:08:08.606Z",
  "status": 400,
  "code": "VALIDATION_FAILED",
  "message": "Some of the details you entered need attention.",
  "path": "/api/auth/register",
  "fieldErrors": { "email": "That does not look like a valid email address." }
}
```

`code` is a stable machine-readable key — the front end branches on it, never on
message text. The full set is in
[`ErrorCode.java`](src/main/java/com/hetav/ems/web/error/ErrorCode.java).

### Public

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/auth/register` | File a registration → `202` |
| `POST` | `/api/auth/login` | Sign in → `200` + session cookie |
| `GET` | `/api/public/departments` | Departments for the sign-up picker |
| `GET` | `/api/public/csrf` | Issue the CSRF cookie → `204` |

### Authenticated

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/auth/me` | Current principal |
| `POST` | `/api/auth/logout` | End the session → `204` |
| `GET` | `/api/me` | Own full profile |
| `PUT` | `/api/me/personal-details` | Update own personal details |
| `POST` | `/api/me/change-password` | Change own password → `204` |

### Admin (`ROLE_ADMIN`)

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/admin/stats` | Dashboard aggregates |
| `GET` | `/api/admin/employees` | Search — `search`, `status`, `role`, `departmentId`, `page`, `size`, `sort` |
| `GET` | `/api/admin/employees/pending` | Approval queue, oldest first |
| `GET` | `/api/admin/employees/{id}` | Full record |
| `GET` | `/api/admin/employees/{id}/history` | Audit trail |
| `POST` | `/api/admin/employees/{id}/approve` | Approve, assigning professional details |
| `POST` | `/api/admin/employees/{id}/reject` | Decline with a reason |
| `POST` | `/api/admin/employees/{id}/activate` | Reactivate |
| `POST` | `/api/admin/employees/{id}/deactivate` | Suspend |
| `PUT` | `/api/admin/employees/{id}/professional-details` | Edit department/designation/salary/joining date |
| `PUT` | `/api/admin/employees/{id}/role` | Promote or demote |
| `DELETE` | `/api/admin/employees/{id}` | Delete permanently → `204` |
| `GET`/`POST` | `/api/admin/departments` | List / create |
| `PUT`/`DELETE` | `/api/admin/departments/{id}` | Update / delete |

### Calling the API

Session-cookie authentication with CSRF double-submit. Fetch the token, then echo
it in `X-XSRF-TOKEN`:

```bash
curl -c jar -b jar http://localhost:8080/api/public/csrf
TOKEN=$(grep XSRF-TOKEN jar | awk '{print $7}')
curl -c jar -b jar -H "Content-Type: application/json" -H "X-XSRF-TOKEN: $TOKEN" -d '{"email":"admin@ems.local","password":"ChangeMe!2026"}' http://localhost:8080/api/auth/login
```

---

## Architecture

```
src/main/java/com/hetav/ems/
├── config/       SecurityConfig, DataInitializer, typed @ConfigurationProperties
├── domain/       Employee, Department, AuditLog, EmployeeIdSequence + enums
├── repository/   Spring Data repositories, JPA Specifications, projections
├── security/     UserDetails, JSON auth handlers, login throttling
├── service/      transaction boundaries and business rules
├── support/      small shared helpers
└── web/          controllers, DTOs, validation, error handling

src/main/resources/static/
├── css/          tokens → base → components → app/auth
└── js/
    ├── core/     api, dom, router, forms, validate, modal, toast, theme, store
    └── views/    one module per screen
```

Requests flow `Controller → Service → Repository → Entity`, with DTOs at the
boundary and a mapper in between. Controllers never touch entities; entities
never reach JSON.

A few decisions worth knowing about, each explained where it lives in the code:

- **Rich domain model.** `Employee` is not an anaemic bag of setters. The
  approval rules live on the entity, which is what makes the field-permission
  guarantee structural rather than procedural.
- **Hash-based SPA routing.** The server only ever serves `app.html`, so no
  catch-all forwarding rule is needed and a pasted deep link cannot 404.
- **No frontend build step.** ES modules served directly. There is no bundler,
  no `node_modules`, and nothing to compile before deploying.
- **One error shape, one HTTP client.** The front end has exactly one branch for
  failures because `GlobalExceptionHandler` guarantees exactly one shape.

### Database

Four tables. `employees` carries the person and their credential, with the
address embedded (one per employee, never shared, never queried alone — a join
would cost more than it saves). `departments` is normalised out so it can be
renamed in one place and filtered on an indexed foreign key.
`employee_id_sequences` is the ID counter. `audit_logs` is append-only and
references employees by plain id rather than foreign key, deliberately: an audit
trail must survive the deletion of the employee it describes.

Indexes cover the queries the UI actually issues: `status` (the approval queue),
`role`, `department_id`, `(last_name, first_name)` (name sort) and `created_at`
(default ordering).

---

## Security

| Concern | Approach |
|---|---|
| Password storage | BCrypt, cost 12 by default |
| Authentication | Server-side session, `HttpOnly` `SameSite=Lax` cookie |
| Session fixation | Session id rotated on every sign-in |
| CSRF | Double-submit cookie token, required on all state-changing requests |
| Authorization | URL rules *and* `@PreAuthorize` — two independent checks |
| SQL injection | JPA Criteria and JPQL only; user text is always a bound parameter |
| XSS | All DOM built via `textContent`; no `innerHTML` anywhere |
| Clickjacking | `X-Frame-Options: DENY`, `frame-ancestors 'none'` |
| CSP | `default-src 'self'`, no `unsafe-inline` — there is no inline script or style to permit |
| Brute force | Per email+IP throttling with a lockout window |
| Account enumeration | Identical response for unknown email and wrong password |
| Mass assignment | Restricted fields absent from DTOs and from the entity's API |
| Sensitive data | Salary never in list responses; audit details never contain salaries or secrets |
| Error leakage | Framework and driver messages never returned to callers |

Two choices deserve their reasoning:

**Sessions, not JWTs.** The client is a first-party browser app on the same
origin. An `HttpOnly` cookie cannot be read by injected script; a token in
`localStorage` can. The cost is CSRF exposure, which the double-submit token pays
for. Sessions also revoke instantly, which matters when an admin deactivates
someone.

**Status is checked *after* the password.** Spring's `isEnabled()` hook runs
*before* the password comparison, so using it would let anyone discover which
addresses are registered and whether they are pending, declined or suspended —
without knowing any password. Instead `EmsUserDetails.isEnabled()` always returns
`true` and `AuthService` applies the status rule once the password is verified.
The informative "your registration is pending" message is therefore only ever
shown to someone who has proved they own the account.
`LoginThrottlingTest.statusIsNotLeakedBeforeAuthentication` locks this in.

---

## Testing

```bash
./mvnw test
```

**110 tests, all passing.** They run against in-memory H2 — no MySQL, no Docker,
nothing to install.

| Suite | Covers |
|---|---|
| `RegistrationApprovalFlowTest` | the full lifecycle; pending/declined accounts cannot sign in; privilege escalation via registration |
| `AuthorizationRulesTest` | anonymous → 401, employee → 403 across every admin endpoint; CSRF; logout; security headers |
| `SelfServiceTest` | personal edits, password change, **restricted fields ignored** |
| `AdminGuardrailsTest` | self-action guards, deleting a reviewer, approval validation |
| `EmployeeSearchTest` | search, filters, **injection payloads treated as literal text**, sort allow-list, page-size cap |
| `LoginThrottlingTest` | throttling, counter reset, account-enumeration resistance |
| `DepartmentAdminTest` | department CRUD, in-use protection, stats coherence |
| `EmployeeIdGeneratorTest` | ID format, per-scope counters, uniqueness |
| `EmployeeStatusTest` | the transition table, exhaustively |
| `StrongPasswordValidatorTest`, `SortSanitizerTest`, `InitialsTest` | unit-level rules |

Integration tests drive the app through `MockMvc` with the real security filter
chain in place — authorization, CSRF and the JSON error contract only exist at
the HTTP boundary, and a test that calls services directly proves nothing about
them.

---

## Deployment notes

1. Serve over HTTPS and set `EMS_COOKIE_SECURE=true`. The session cookie is
   `Secure` only when this is set, and HSTS is emitted only on HTTPS requests.
2. Run with `--spring.profiles.active=prod` so Hibernate validates the schema
   rather than altering it.
3. Give the database user `SELECT, INSERT, UPDATE, DELETE` and no DDL rights —
   see the commented block at the end of `db/schema.sql`.
4. Behind a reverse proxy, set `server.forward-headers-strategy=native` (or
   `framework`). Login throttling deliberately ignores `X-Forwarded-For`
   otherwise, because a client can forge it and sidestep per-IP limits.
5. `/actuator/health` is exposed for load-balancer probes and reveals no detail.

### Scaling beyond one instance

Two pieces of state are in-process and would need externalising:

- **HTTP sessions** — add `spring-session-jdbc` or `spring-session-data-redis`.
- **Login throttling** — `LoginAttemptService` holds counters in a
  `ConcurrentHashMap`; behind a load balancer this belongs in Redis, or attackers
  get one full allowance per instance.

---

## Known limitations

Stated plainly rather than discovered later:

- **No email delivery.** There is no "forgot password" flow and no notification
  when a registration is approved — the applicant finds out by trying to sign in.
  Adding SMTP is the single highest-value next step.
- **Registration confirms that an email is already registered.** A real
  disclosure, accepted deliberately: the alternative (accept silently, notify the
  real owner) needs the email channel this system does not have. For an internal
  staff directory the clear error is the better trade.
- **Password deny-list is tiny.** `StrongPasswordValidator` blocks a dozen
  obvious choices. A production deployment should check against a breach corpus
  such as Have I Been Pwned's k-anonymity range API.
- **No 2FA**, and no password history beyond "not the current one".
- **Audit log grows without bound.** No retention or archival policy yet.
- **The UI has not been visually verified in a browser in this environment** —
  the machine it was built on blocks the loopback socket Tomcat needs, so the
  server could not be started. Behaviour is covered by the 110-test suite at the
  HTTP layer; the rendered appearance is not. Every JavaScript module was
  syntax-checked and its import graph verified, and every asset referenced from
  HTML was confirmed to exist.
- **`db/schema.sql` and `db/seed.sql` have not been executed against a live
  MySQL** for the same reason — no MySQL instance was available. The schema is
  written to match the entities exactly (start with the `prod` profile and
  Hibernate will verify that claim for you on first boot); the seed script is
  plain MySQL and is development-only.

---

## Licence

Provided as-is for use and modification.
