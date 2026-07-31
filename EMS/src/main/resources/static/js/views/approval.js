/**
 * The approve and decline dialogs.
 *
 * Extracted because both the pending queue and the employee detail page offer the
 * same two actions, and an approval form that differs between the two screens is
 * how a required field ends up optional on one of them.
 */

import { api } from '../core/api.js';
import { el } from '../core/dom.js';
import { openModal } from '../core/modal.js';
import { notify, notifyError } from '../core/toast.js';
import { FormGroup, textField, selectField, textareaField, formAlert } from '../core/forms.js';
import { departmentOptions, refreshPendingCount } from '../core/store.js';
import { required, salary as salaryRule, validateAll } from '../core/validate.js';

/** Today in `yyyy-mm-dd`, in local time, for the joining-date default. */
function today() {
  const now = new Date();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  const day = String(now.getDate()).padStart(2, '0');
  return `${now.getFullYear()}-${month}-${day}`;
}

/**
 * Opens the approval dialog.
 *
 * Approving is where the employee's professional record is created, so all four
 * fields are required - the API refuses a partial approval, and asking here is
 * better than reporting it afterwards.
 *
 * @param {object} employee profile response for the pending employee
 * @param {() => void} onDone called after a successful approval
 */
export async function openApproveDialog(employee, onDone) {
  let departments = [];
  try {
    departments = await departmentOptions();
  } catch {
    notify.error('Could not load the department list. Try again in a moment.');
    return;
  }

  if (departments.length === 0) {
    notify.warning('Create an active department before approving registrations.');
    return;
  }

  // Pre-selects what the applicant asked for, when it still exists and is active.
  const preferred = departments.find(
    (option) => option.label === employee.professional?.requestedDepartmentName,
  );

  const department = selectField({
    name: 'departmentId', label: 'Department', options: departments, required: true,
    value: preferred?.value ?? '',
    placeholder: 'Choose a department',
  });

  const designation = textField({
    name: 'designation', label: 'Designation', required: true, maxlength: 80,
    placeholder: 'e.g. Software Engineer',
  });

  const salaryInput = textField({
    name: 'salary', label: 'Annual salary', type: 'number', required: true,
    min: 0, step: '0.01', inputmode: 'decimal', placeholder: '0.00',
  });

  const joiningDate = textField({
    name: 'joiningDate', label: 'Joining date', type: 'date', required: true, value: today(),
  });

  const form = new FormGroup([department, designation, salaryInput, joiningDate]);
  const alertBanner = formAlert();

  openModal({
    title: `Approve ${employee.personal.fullName}`,
    description:
      'Assign the professional details for this employee. An employee ID is generated automatically '
      + 'from the department and joining year, and the account becomes active immediately.',
    wide: true,
    confirmLabel: 'Approve and activate',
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
        const updated = await api.approve(employee.id, {
          departmentId: Number(values.departmentId),
          designation: values.designation,
          salary: Number(values.salary),
          joiningDate: values.joiningDate,
        });
        notify.success(
          `${updated.personal.fullName} is now active as ${updated.employeeId}.`,
          'Registration approved',
        );
        refreshPendingCount();
        onDone?.(updated);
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

/**
 * Opens the decline dialog.
 *
 * The reason is mandatory because it is shown to the applicant when they next try
 * to sign in; a declined registration with no explanation is a dead end.
 */
export function openRejectDialog(employee, onDone) {
  const reason = textareaField({
    name: 'reason',
    label: 'Reason for declining',
    required: true,
    rows: 4,
    maxlength: 500,
    hint: 'Shown to the applicant when they next try to sign in.',
  });

  const form = new FormGroup([reason]);
  const alertBanner = formAlert();

  openModal({
    title: `Decline ${employee.personal.fullName}`,
    description: 'The account stays on record but can never be activated. This cannot be undone.',
    confirmLabel: 'Decline registration',
    confirmVariant: 'btn-danger-solid',
    body: el('div', { class: 'stack' }, alertBanner.node, reason.wrapper),
    onConfirm: async () => {
      alertBanner.hide();
      const value = form.values().reason;

      const errors = validateAll({
        reason: [
          () => required(value, 'Explain why this registration is being declined.'),
          () => (value.trim().length < 5 ? 'Use at least 5 characters.' : null),
        ],
      });

      if (Object.keys(errors).length > 0) {
        form.applyErrors(errors);
        return false;
      }

      try {
        const updated = await api.reject(employee.id, { reason: value });
        notify.success(`${updated.personal.fullName}'s registration was declined.`);
        refreshPendingCount();
        onDone?.(updated);
        return true;
      } catch (error) {
        if (error.isValidation) {
          form.applyErrors(error.fieldErrors);
        } else {
          alertBanner.show(error.message);
        }
        return false;
      }
    },
  });
}

/**
 * Approve/decline straight from a list row, where only the summary is on hand.
 *
 * Fetches the full record first: the approval dialog needs the requested
 * department to pre-select it, and the summary response deliberately does not
 * carry it.
 */
export async function openApprovalFromSummary(summary, action, onDone) {
  try {
    const employee = await api.employee(summary.id);
    if (action === 'approve') {
      await openApproveDialog(employee, onDone);
    } else {
      openRejectDialog(employee, onDone);
    }
  } catch (error) {
    notifyError(error, 'Could not open this registration.');
  }
}
