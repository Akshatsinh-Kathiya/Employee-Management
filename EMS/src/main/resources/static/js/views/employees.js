/**
 * Employee directory: search, filter, sort, paginate.
 *
 * State lives in the URL query (`#/employees?search=...&status=ACTIVE&page=2`) so
 * a filtered view is linkable, survives a refresh, and the back button steps
 * through filter changes the way people expect. The view re-reads the query on
 * each navigation rather than holding its own copy.
 */

import { api } from '../core/api.js';
import { el, render } from '../core/dom.js';
import { icon } from '../core/icons.js';
import { formatDate, STATUS_OPTIONS, ROLE_OPTIONS } from '../core/format.js';
import { departmentOptions } from '../core/store.js';
import {
  pageHead, card, dataTable, personCell, statusBadge, roleBadge, pagination,
  emptyState, tableSkeleton, loadingRegion, inlineAlert, iconButton,
} from './shared.js';

/** How long to wait after the last keystroke before searching. */
const SEARCH_DEBOUNCE_MS = 300;

export async function employeesView({ query, navigate }) {
  const container = el('div', { class: 'view' });

  const filters = {
    search: query.get('search') ?? '',
    status: query.get('status') ?? '',
    role: query.get('role') ?? '',
    departmentId: query.get('departmentId') ?? '',
    page: Number(query.get('page') ?? 0),
    sort: query.get('sort') ?? 'createdAt,desc',
  };

  /** Rewrites the hash, which triggers a re-render through the router. */
  function apply(changes) {
    const next = { ...filters, ...changes };
    // Any filter change invalidates the page number: page 4 of the old result set
    // is meaningless in the new one, and often past its end.
    if (!('page' in changes)) {
      next.page = 0;
    }

    const params = new URLSearchParams();
    for (const [key, value] of Object.entries(next)) {
      if (value !== '' && value !== null && value !== undefined && !(key === 'page' && value === 0)) {
        params.set(key, String(value));
      }
    }
    const suffix = params.toString();
    navigate(`/employees${suffix ? `?${suffix}` : ''}`);
  }

  const toolbar = await buildToolbar(filters, apply);
  const results = el('div');

  render(container,
    pageHead({
      title: 'Employees',
      subtitle: 'Everyone in the organisation, whatever their status.',
    }),
    card({ body: el('div', {}, toolbar, results) }));

  render(results, loadingRegion('Loading employees'), tableSkeleton(6));

  try {
    const page = await api.employees({
      search: filters.search,
      status: filters.status,
      role: filters.role,
      departmentId: filters.departmentId,
      page: filters.page,
      sort: filters.sort,
    });
    render(results, renderResults(page, filters, apply));
  } catch (error) {
    render(results, el('div', { class: 'card-body' },
      inlineAlert({ variant: 'danger', title: 'Could not load employees', message: error.message })));
  }

  return container;
}

async function buildToolbar(filters, apply) {
  let departments = [];
  try {
    departments = await departmentOptions({ includeInactive: true });
  } catch {
    // The department filter degrades to "All departments" rather than blocking
    // the whole screen on a lookup.
  }

  const searchInput = el('input', {
    type: 'search',
    class: 'input input-search',
    id: 'employee-search',
    placeholder: 'Name, email, employee ID or designation',
    value: filters.search,
    maxlength: 80,
    autocomplete: 'off',
  });

  // Debounced so typing does not fire a request per character, and so the hash
  // history is not filled with one entry per keystroke.
  let timer = null;
  searchInput.addEventListener('input', () => {
    window.clearTimeout(timer);
    timer = window.setTimeout(() => apply({ search: searchInput.value.trim() }), SEARCH_DEBOUNCE_MS);
  });
  searchInput.addEventListener('keydown', (event) => {
    if (event.key === 'Enter') {
      event.preventDefault();
      window.clearTimeout(timer);
      apply({ search: searchInput.value.trim() });
    }
  });

  const hasFilters = filters.search || filters.status || filters.role || filters.departmentId;

  return el('div', { class: 'toolbar' },
    el('div', { class: 'field field-search' },
      el('label', { class: 'field-label', for: 'employee-search', text: 'Search' }),
      searchInput),

    filterSelect({
      id: 'filter-status', label: 'Status', value: filters.status,
      options: STATUS_OPTIONS, placeholder: 'All statuses',
      onChange: (value) => apply({ status: value }),
    }),

    filterSelect({
      id: 'filter-role', label: 'Role', value: filters.role,
      options: ROLE_OPTIONS, placeholder: 'All roles',
      onChange: (value) => apply({ role: value }),
    }),

    filterSelect({
      id: 'filter-department', label: 'Department', value: filters.departmentId,
      options: departments, placeholder: 'All departments',
      onChange: (value) => apply({ departmentId: value }),
    }),

    el('button', {
      type: 'button',
      class: 'btn btn-ghost btn-sm',
      disabled: !hasFilters,
      onClick: () => apply({ search: '', status: '', role: '', departmentId: '' }),
    }, icon('refresh', { size: 14 }), 'Clear'));
}

function filterSelect({ id, label, value, options, placeholder, onChange }) {
  const select = el('select', { class: 'select', id, onChange: (event) => onChange(event.target.value) });
  select.append(el('option', { value: '', text: placeholder, selected: !value }));
  for (const option of options) {
    select.append(el('option', {
      value: option.value,
      text: option.label,
      selected: String(option.value) === String(value),
    }));
  }

  return el('div', { class: 'field' },
    el('label', { class: 'field-label', for: id, text: label }),
    select);
}

function renderResults(page, filters, apply) {
  if (page.totalElements === 0) {
    const filtered = filters.search || filters.status || filters.role || filters.departmentId;
    return el('div', { class: 'card-body' },
      emptyState({
        iconName: filtered ? 'search' : 'people',
        title: filtered ? 'No matches' : 'No employees yet',
        text: filtered
          ? 'Try a different search term, or clear the filters to see everyone.'
          : 'Employees appear here as soon as they register.',
        action: filtered
          ? el('button', {
            type: 'button',
            class: 'btn btn-secondary',
            onClick: () => apply({ search: '', status: '', role: '', departmentId: '' }),
          }, 'Clear filters')
          : null,
      }));
  }

  const rows = page.content.map((employee) => employeeRow(employee));

  return el('div', {},
    dataTable({
      columns: [
        { key: 'lastName', label: 'Employee', sortable: true },
        { key: 'employeeId', label: 'Employee ID', sortable: true },
        { label: 'Department' },
        { key: 'designation', label: 'Designation', sortable: true },
        { key: 'status', label: 'Status', sortable: true },
        { key: 'joiningDate', label: 'Joined', sortable: true },
        { label: '', className: 'cell-actions' },
      ],
      rows,
      sort: filters.sort,
      onSort: (sort) => apply({ sort }),
      minWidth: '58rem',
    }),
    pagination({ ...page, onChange: (nextPage) => apply({ page: nextPage }) }));
}

function employeeRow(employee) {
  const href = `#/employees/${employee.id}`;

  return el('tr', {
    class: 'is-clickable',
    onClick: (event) => {
      // Lets a real link inside the row do its own thing.
      if (event.target.closest('a, button')) {
        return;
      }
      window.location.hash = href;
    },
  },
    el('td', {}, personCell({
      initials: employee.initials,
      name: employee.fullName,
      secondary: employee.email,
    })),
    el('td', {}, el('span', {
      class: 'mono text-sm',
      text: employee.employeeId ?? '—',
    })),
    el('td', {}, el('span', {
      class: 'text-sm text-secondary',
      text: employee.departmentName ?? 'Unassigned',
    })),
    el('td', {}, el('span', {
      class: 'text-sm text-secondary',
      text: employee.designation ?? '—',
    })),
    el('td', {}, el('div', { class: 'row' },
      statusBadge(employee.status),
      employee.role === 'ADMIN' ? roleBadge(employee.role) : null)),
    el('td', {}, el('span', {
      class: 'text-sm text-secondary numeric',
      text: employee.joiningDate ? formatDate(employee.joiningDate) : '—',
    })),
    el('td', { class: 'cell-actions' },
      iconButton({
        name: 'eye',
        label: `Open ${employee.fullName}`,
        onClick: () => { window.location.hash = href; },
      })));
}
