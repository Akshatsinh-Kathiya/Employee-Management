/**
 * Department administration.
 *
 * Deletion is only offered for departments with nobody assigned, because that is
 * the only case the API permits - cascading a department delete to its employees
 * would be catastrophic, and orphaning them would leave approved records in an
 * impossible state. For everything else the answer is Deactivate, which hides the
 * department from pickers while keeping historical records intact.
 */

import { api } from '../core/api.js';
import { el, render } from '../core/dom.js';
import { confirmDialog, openModal } from '../core/modal.js';
import { notify, notifyError } from '../core/toast.js';
import { FormGroup, textField, textareaField, selectField, formAlert } from '../core/forms.js';
import { formatNumber } from '../core/format.js';
import { invalidateDepartments } from '../core/store.js';
import { required, maxLength, validateAll } from '../core/validate.js';
import {
  pageHead, card, dataTable, emptyState, tableSkeleton, loadingRegion, inlineAlert, iconButton,
} from './shared.js';

export async function departmentsView() {
  const container = el('div', { class: 'view' });
  const body = el('div');

  render(container,
    pageHead({
      title: 'Departments',
      subtitle: 'Departments determine the prefix of every employee ID issued.',
      actions: [el('button', {
        type: 'button', class: 'btn btn-primary',
        onClick: () => openDepartmentDialog(null, load),
      }, 'New department')],
    }),
    card({ body }));

  render(body, loadingRegion('Loading departments'), tableSkeleton(5));
  await load();
  return container;

  async function load() {
    try {
      const departments = await api.departments();
      invalidateDepartments();
      render(body, renderTable(departments, load));
    } catch (error) {
      render(body, el('div', { class: 'card-body' },
        inlineAlert({ variant: 'danger', title: 'Could not load departments', message: error.message })));
    }
  }
}

function renderTable(departments, reload) {
  if (departments.length === 0) {
    return el('div', { class: 'card-body' },
      emptyState({
        iconName: 'building',
        title: 'No departments yet',
        text: 'Create at least one department before approving registrations — an approval has to assign one.',
        action: el('button', {
          type: 'button', class: 'btn btn-primary',
          onClick: () => openDepartmentDialog(null, reload),
        }, 'New department'),
      }));
  }

  const rows = departments.map((department) => el('tr', {},
    el('td', {},
      el('div', { class: 'stack-sm' },
        el('span', { class: 'text-medium', text: department.name }),
        department.description
          ? el('span', { class: 'text-xs text-tertiary', text: department.description })
          : null)),
    el('td', {}, el('span', { class: 'mono text-sm', text: department.code })),
    el('td', {}, el('span', {
      class: 'text-sm text-secondary numeric',
      text: formatNumber(department.employeeCount ?? 0),
    })),
    el('td', {}, department.active
      ? el('span', { class: 'badge badge-active', text: 'Active' })
      : el('span', { class: 'badge badge-inactive', text: 'Inactive' })),
    el('td', { class: 'cell-actions' },
      el('div', { class: 'row' },
        el('span', { class: 'spacer' }),
        iconButton({
          name: 'edit',
          label: `Edit ${department.name}`,
          onClick: () => openDepartmentDialog(department, reload),
        }),
        iconButton({
          name: 'trash',
          label: (department.employeeCount ?? 0) > 0
            ? `${department.name} has employees assigned and cannot be deleted`
            : `Delete ${department.name}`,
          variant: 'btn-ghost',
          disabled: (department.employeeCount ?? 0) > 0,
          onClick: () => deleteDepartment(department, reload),
        })))));

  return dataTable({
    columns: [
      { label: 'Department' },
      { label: 'Code' },
      { label: 'Employees' },
      { label: 'Status' },
      { label: '', className: 'cell-actions' },
    ],
    rows,
    minWidth: '42rem',
  });
}

/**
 * Create or edit.
 *
 * @param {object|null} department null to create
 */
function openDepartmentDialog(department, reload) {
  const isEdit = !!department;

  const name = textField({
    name: 'name', label: 'Name', required: true, maxlength: 80,
    value: department?.name ?? '', placeholder: 'e.g. Engineering',
  });

  const code = textField({
    name: 'code', label: 'Code', required: true, maxlength: 8,
    value: department?.code ?? '', placeholder: 'ENG',
    hint: isEdit
      ? 'Used as the prefix for new employee IDs. Existing IDs are not renumbered.'
      : 'Two to eight letters. Becomes the prefix of employee IDs, e.g. ENG-2026-0001.',
  });

  // Uppercased as the user types, matching how it is stored and displayed.
  code.control.addEventListener('input', () => {
    const cursor = code.control.selectionStart;
    code.control.value = code.control.value.toUpperCase();
    code.control.setSelectionRange(cursor, cursor);
  });

  const description = textareaField({
    name: 'description', label: 'Description', rows: 2, maxlength: 255,
    value: department?.description ?? '',
  });

  const active = selectField({
    name: 'active', label: 'Availability', value: String(department?.active ?? true),
    options: [
      { value: 'true', label: 'Active — offered when assigning employees' },
      { value: 'false', label: 'Inactive — hidden from pickers' },
    ],
  });

  const form = new FormGroup([name, code, description, active]);
  const alertBanner = formAlert();

  openModal({
    title: isEdit ? `Edit ${department.name}` : 'New department',
    wide: true,
    confirmLabel: isEdit ? 'Save changes' : 'Create department',
    body: el('div', { class: 'stack' },
      alertBanner.node,
      el('div', { class: 'form-grid' }, name.wrapper, code.wrapper),
      description.wrapper,
      active.wrapper),
    onConfirm: async () => {
      alertBanner.hide();
      const values = form.values();

      const errors = validateAll({
        name: [() => required(values.name, 'Enter a department name.'), () => maxLength(values.name, 80)],
        code: [
          () => required(values.code, 'Enter a short code.'),
          () => (/^[A-Za-z]{2,8}$/.test(values.code) ? null : 'Use 2 to 8 letters, no spaces or digits.'),
        ],
        description: [() => maxLength(values.description, 255)],
      });

      if (Object.keys(errors).length > 0) {
        form.applyErrors(errors);
        return false;
      }

      const payload = {
        name: values.name,
        code: values.code.toUpperCase(),
        description: values.description || null,
        active: values.active === 'true',
      };

      try {
        if (isEdit) {
          await api.updateDepartment(department.id, payload);
          notify.success(`${payload.name} updated.`);
        } else {
          await api.createDepartment(payload);
          notify.success(`${payload.name} created.`);
        }
        invalidateDepartments();
        reload();
        return true;
      } catch (error) {
        if (error.isValidation) {
          const orphans = form.applyErrors(error.fieldErrors);
          if (orphans.length) {
            alertBanner.show(orphans[0]);
          }
        } else if (error.code === 'DEPARTMENT_ALREADY_EXISTS') {
          // The message names which of the two collided, so it goes on the field.
          const field = error.message.includes('code') ? code : name;
          field.setError(error.message);
        } else {
          alertBanner.show(error.message);
        }
        return false;
      }
    },
  });
}

async function deleteDepartment(department, reload) {
  const confirmed = await confirmDialog({
    title: `Delete ${department.name}?`,
    description: 'No employees are assigned to it, so this is safe. It cannot be undone.',
    confirmLabel: 'Delete',
    danger: true,
  });

  if (!confirmed) {
    return;
  }

  try {
    await api.deleteDepartment(department.id);
    notify.success(`${department.name} was deleted.`);
    invalidateDepartments();
    reload();
  } catch (error) {
    notifyError(error, 'Could not delete this department.');
  }
}
