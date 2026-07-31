/**
 * Admin view of one employee: full record, lifecycle actions, activity history.
 *
 * The personal section is read-only here even for an administrator. That is the
 * product rule - an employee owns their own name, phone, birthday and address -
 * and showing it as locked, with a reason, is clearer than hiding it or offering
 * an edit button that fails.
 */

import { api } from '../core/api.js';
import { el, render } from '../core/dom.js';
import { icon } from '../core/icons.js';
import { confirmDialog, openModal } from '../core/modal.js';
import { notify, notifyError } from '../core/toast.js';
import {
  FormGroup, textField, selectField, formAlert, detailItem,
} from '../core/forms.js';
import {
  formatDate, formatDateTime, formatRelative, formatCurrency, genderLabel,
  roleLabel, actionLabel, actionMark, ROLE_OPTIONS, orEmpty,
} from '../core/format.js';
import { currentUser, departmentOptions, refreshPendingCount } from '../core/store.js';
import { required, salary as salaryRule, validateAll } from '../core/validate.js';
import { openApproveDialog, openRejectDialog } from './approval.js';
import {
  pageHead, card, statusBadge, roleBadge, avatar, emptyState, textSkeleton,
  loadingRegion, inlineAlert,
} from './shared.js';

export async function employeeDetailView({ params }) {
  const container = el('div', { class: 'view' });
  const employeeId = params.id;

  render(container, loadingRegion('Loading employee'), card({ padded: true, body: textSkeleton(6) }));

  async function reload() {
    try {
      const employee = await api.employee(employeeId);
      render(container, ...renderProfile(employee, reload));
    } catch (error) {
      render(container,
        pageHead({ title: 'Employee', back: { href: '#/employees', label: 'All employees' } }),
        inlineAlert({
          variant: 'danger',
          title: error.status === 404 ? 'Employee not found' : 'Could not load this employee',
          message: error.message,
        }));
    }
  }

  await reload();
  return container;
}

function renderProfile(employee, reload) {
  const isSelf = currentUser()?.id === employee.id;

  return [
    pageHead({
      title: employee.personal.fullName,
      back: { href: '#/employees', label: 'All employees' },
    }),

    employee.status === 'PENDING'
      ? inlineAlert({
        variant: 'warning',
        title: 'Awaiting review',
        message: 'This person cannot sign in until their registration is approved.',
      })
      : null,

    employee.status === 'REJECTED' && employee.review?.rejectionReason
      ? inlineAlert({
        variant: 'danger',
        title: 'Registration declined',
        message: employee.review.rejectionReason,
      })
      : null,

    isSelf
      ? inlineAlert({
        variant: 'info',
        title: 'This is your own account',
        message: 'Deactivating, deleting or changing the role of your own account is not permitted. '
          + 'Use Your profile to edit your personal details.',
      })
      : null,

    hero(employee, isSelf, reload),
    professionalCard(employee, reload),
    personalCard(employee),
    historyCard(employee.id),
  ].filter(Boolean);
}

// ------------------------------------------------------------------------ hero

function hero(employee, isSelf, reload) {
  return el('section', { class: 'card' },
    el('div', { class: 'profile-hero' },
      avatar(employee.personal.initials, { size: 'lg' }),

      el('div', { class: 'profile-hero-text' },
        el('h2', { class: 'profile-hero-name', text: employee.personal.fullName }),
        el('div', { class: 'profile-hero-meta' },
          statusBadge(employee.status),
          roleBadge(employee.role),
          el('span', { class: 'meta-divider', 'aria-hidden': 'true' }),
          el('span', { class: 'mono', text: employee.employeeId ?? 'No employee ID yet' }),
          el('span', { class: 'meta-divider', 'aria-hidden': 'true' }),
          el('span', { text: employee.email }))),

      el('div', { class: 'profile-hero-actions' }, ...lifecycleActions(employee, isSelf, reload))));
}

/**
 * The actions available in this state. Only legal transitions are offered:
 * showing a Deactivate button on a pending account would invite a 409 the user
 * can do nothing about.
 */
function lifecycleActions(employee, isSelf, reload) {
  const actions = [];

  if (employee.status === 'PENDING') {
    actions.push(
      el('button', {
        type: 'button', class: 'btn btn-secondary',
        onClick: () => openRejectDialog(employee, reload),
      }, 'Decline'),
      el('button', {
        type: 'button', class: 'btn btn-primary',
        onClick: () => openApproveDialog(employee, reload),
      }, icon('check', { size: 15 }), 'Approve'));
  }

  if (employee.status === 'ACTIVE' && !isSelf) {
    actions.push(el('button', {
      type: 'button', class: 'btn btn-secondary',
      onClick: () => changeStatus(employee, 'deactivate', reload),
    }, icon('power', { size: 15 }), 'Deactivate'));
  }

  if (employee.status === 'INACTIVE') {
    actions.push(el('button', {
      type: 'button', class: 'btn btn-primary',
      onClick: () => changeStatus(employee, 'activate', reload),
    }, icon('power', { size: 15 }), 'Reactivate'));
  }

  if (!isSelf) {
    actions.push(
      el('button', {
        type: 'button', class: 'btn btn-ghost',
        onClick: () => openRoleDialog(employee, reload),
      }, 'Change role'),
      el('button', {
        type: 'button', class: 'btn btn-danger',
        onClick: () => deleteEmployee(employee),
      }, icon('trash', { size: 15 }), 'Delete'));
  }

  return actions;
}

async function changeStatus(employee, action, reload) {
  const deactivating = action === 'deactivate';

  const confirmed = await confirmDialog({
    title: deactivating
      ? `Deactivate ${employee.personal.fullName}?`
      : `Reactivate ${employee.personal.fullName}?`,
    description: deactivating
      ? 'They will be signed out and unable to sign in again until reactivated. Their record is kept.'
      : 'They will be able to sign in again immediately.',
    confirmLabel: deactivating ? 'Deactivate' : 'Reactivate',
    danger: deactivating,
  });

  if (!confirmed) {
    return;
  }

  try {
    const updated = deactivating ? await api.deactivate(employee.id) : await api.activate(employee.id);
    notify.success(
      `${updated.personal.fullName} is now ${updated.status === 'ACTIVE' ? 'active' : 'deactivated'}.`,
    );
    reload();
  } catch (error) {
    notifyError(error, 'Could not change the account status.');
  }
}

function openRoleDialog(employee, reload) {
  const role = selectField({
    name: 'role', label: 'Role', options: ROLE_OPTIONS, value: employee.role, required: true,
    hint: 'Administrators can see and manage every employee record.',
  });

  const form = new FormGroup([role]);
  const alertBanner = formAlert();

  openModal({
    title: `Change role for ${employee.personal.fullName}`,
    description: `Currently ${roleLabel(employee.role)}.`,
    confirmLabel: 'Save role',
    body: el('div', { class: 'stack' }, alertBanner.node, role.wrapper),
    onConfirm: async () => {
      alertBanner.hide();
      const value = form.values().role;
      if (value === employee.role) {
        alertBanner.show('That is already the current role.');
        return false;
      }
      try {
        const updated = await api.changeRole(employee.id, { role: value });
        notify.success(`${updated.personal.fullName} is now ${roleLabel(updated.role)}.`);
        reload();
        return true;
      } catch (error) {
        alertBanner.show(error.message);
        return false;
      }
    },
  });
}

async function deleteEmployee(employee) {
  const confirmed = await confirmDialog({
    title: `Delete ${employee.personal.fullName}?`,
    description:
      'The employee record is removed permanently and cannot be recovered. '
      + 'The audit history of this account is kept. Consider deactivating instead.',
    confirmLabel: 'Delete permanently',
    danger: true,
  });

  if (!confirmed) {
    return;
  }

  try {
    await api.deleteEmployee(employee.id);
    notify.success(`${employee.personal.fullName} was deleted.`);
    refreshPendingCount();
    // Nothing left to show on this route.
    window.location.hash = '#/employees';
  } catch (error) {
    notifyError(error, 'Could not delete this employee.');
  }
}

// -------------------------------------------------------------- professional

function professionalCard(employee, reload) {
  const canEdit = employee.canEditProfessional && employee.status !== 'PENDING';
  const professional = employee.professional;

  return card({
    title: 'Professional details',
    hint: 'Set and maintained by administrators.',
    padded: true,
    headerActions: canEdit
      ? [el('button', {
        type: 'button', class: 'btn btn-secondary btn-sm',
        onClick: () => openProfessionalDialog(employee, reload),
      }, icon('edit', { size: 14 }), 'Edit')]
      : [],
    body: el('div', { class: 'detail-grid' },
      detailItem('Employee ID', employee.employeeId ?? 'Issued on approval'),
      detailItem('Department', orEmpty(professional.departmentName)),
      detailItem('Designation', orEmpty(professional.designation)),
      detailItem('Annual salary', formatCurrency(professional.salary)),
      detailItem('Joining date', formatDate(professional.joiningDate)),
      detailItem('Role', roleLabel(employee.role)),
      professional.requestedDepartmentName
        ? detailItem('Requested department', professional.requestedDepartmentName)
        : null,
      detailItem('Registered', formatDateTime(employee.registeredAt)),
      detailItem('Last sign-in', employee.lastLoginAt ? formatDateTime(employee.lastLoginAt) : 'Never'),
      employee.review?.reviewedByName
        ? detailItem('Reviewed by', `${employee.review.reviewedByName} · ${formatDate(employee.review.reviewedAt)}`)
        : null),
  });
}

async function openProfessionalDialog(employee, reload) {
  let departments = [];
  try {
    departments = await departmentOptions({ includeInactive: true });
  } catch {
    notify.error('Could not load the department list.');
    return;
  }

  const professional = employee.professional;

  const department = selectField({
    name: 'departmentId', label: 'Department', options: departments, required: true,
    value: professional.departmentId ?? '', placeholder: 'Choose a department',
  });
  const designation = textField({
    name: 'designation', label: 'Designation', required: true, maxlength: 80,
    value: professional.designation ?? '',
  });
  const salaryInput = textField({
    name: 'salary', label: 'Annual salary', type: 'number', required: true,
    min: 0, step: '0.01', inputmode: 'decimal', value: professional.salary ?? '',
  });
  const joiningDate = textField({
    name: 'joiningDate', label: 'Joining date', type: 'date', required: true,
    value: professional.joiningDate ?? '',
  });

  const form = new FormGroup([department, designation, salaryInput, joiningDate]);
  const alertBanner = formAlert();

  openModal({
    title: `Edit professional details`,
    description: `${employee.personal.fullName} · ${employee.employeeId ?? 'no employee ID'}. `
      + 'The employee ID does not change when the department does.',
    wide: true,
    confirmLabel: 'Save changes',
    body: el('div', { class: 'stack' },
      alertBanner.node,
      el('div', { class: 'form-grid' },
        department.wrapper, designation.wrapper, salaryInput.wrapper, joiningDate.wrapper)),
    onConfirm: async () => {
      alertBanner.hide();
      const values = form.values();

      const errors = validateAll({
        departmentId: [() => required(values.departmentId, 'Choose a department.')],
        designation: [() => required(values.designation, 'Enter a designation.')],
        salary: [() => required(values.salary, 'Enter an annual salary.'), () => salaryRule(values.salary)],
        joiningDate: [() => required(values.joiningDate, 'Choose a joining date.')],
      });

      if (Object.keys(errors).length > 0) {
        form.applyErrors(errors);
        return false;
      }

      try {
        await api.updateProfessionalDetails(employee.id, {
          departmentId: Number(values.departmentId),
          designation: values.designation,
          salary: Number(values.salary),
          joiningDate: values.joiningDate,
        });
        notify.success('Professional details updated.');
        reload();
        return true;
      } catch (error) {
        if (error.isValidation) {
          const orphans = form.applyErrors(error.fieldErrors);
          if (orphans.length) {
            alertBanner.show(orphans[0]);
          }
        } else {
          alertBanner.show(error.message);
        }
        return false;
      }
    },
  });
}

// ------------------------------------------------------------------ personal

function personalCard(employee) {
  const personal = employee.personal;

  return card({
    title: 'Personal details',
    hint: 'Owned by the employee. Administrators cannot change these.',
    padded: true,
    body: el('div', { class: 'detail-grid' },
      detailItem('First name', personal.firstName, { locked: true, lockHint: 'Employee-owned' }),
      detailItem('Last name', personal.lastName, { locked: true, lockHint: 'Employee-owned' }),
      detailItem('Email', employee.email, { locked: true, lockHint: 'Immutable' }),
      detailItem('Phone', orEmpty(personal.phone), { locked: true, lockHint: 'Employee-owned' }),
      detailItem('Date of birth', formatDate(personal.dateOfBirth), { locked: true, lockHint: 'Employee-owned' }),
      detailItem('Gender', personal.gender ? genderLabel(personal.gender) : '', { locked: true, lockHint: 'Employee-owned' }),
      detailItem('Address', orEmpty(personal.addressSingleLine), { locked: true, lockHint: 'Employee-owned' })),
  });
}

// ------------------------------------------------------------------- history

function historyCard(employeeId) {
  const body = el('div', { class: 'card-body' }, textSkeleton(4));

  const section = card({
    title: 'Activity',
    hint: 'Everything recorded against this account, most recent first.',
    body,
  });

  // Loaded after the record itself: it is supporting detail, and the profile
  // should not wait on it.
  api.employeeHistory(employeeId, { size: 20 })
    .then((page) => {
      if (page.totalElements === 0) {
        render(body, emptyState({
          iconName: 'clock', title: 'No activity yet',
          text: 'Sign-ins, approvals and detail changes appear here.',
        }));
        return;
      }
      render(body, el('div', { class: 'timeline' },
        ...page.content.map((entry) => el('div', { class: 'timeline-item' },
          el('span', { class: 'timeline-marker', 'aria-hidden': 'true', text: actionMark(entry.action) }),
          el('div', { class: 'timeline-body' },
            el('div', { class: 'timeline-action', text: actionLabel(entry.action) }),
            el('div', { class: 'timeline-meta' },
              formatRelative(entry.occurredAt),
              entry.detail ? ` · ${entry.detail}` : '',
              entry.actorEmail ? ` · by ${entry.actorEmail}` : ''))))));
    })
    .catch((error) => {
      render(body, inlineAlert({ variant: 'danger', message: `Activity could not be loaded: ${error.message}` }));
    });

  return section;
}
