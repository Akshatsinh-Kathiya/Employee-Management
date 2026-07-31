/**
 * Admin dashboard: headline counts, department breakdown, recent registrations.
 *
 * Everything comes from one `/api/admin/stats` call. The view renders its
 * skeleton immediately and swaps in real content when that call returns, so the
 * layout never jumps.
 */

import { api } from '../core/api.js';
import { el, render } from '../core/dom.js';
import { icon } from '../core/icons.js';
import { formatNumber, formatCurrency, formatRelative } from '../core/format.js';
import { setPendingCount } from '../core/store.js';
import {
  pageHead, card, statSkeleton, tableSkeleton, loadingRegion, emptyState,
  dataTable, personCell, statusBadge, inlineAlert,
} from './shared.js';

export async function dashboardView() {
  const container = el('div', { class: 'view' });

  render(container,
    pageHead({ title: 'Dashboard', subtitle: 'An overview of the organisation.' }),
    loadingRegion('Loading dashboard'),
    statSkeleton(4),
    card({ body: tableSkeleton(5) }));

  let stats;
  try {
    stats = await api.stats();
  } catch (error) {
    render(container,
      pageHead({ title: 'Dashboard' }),
      inlineAlert({ variant: 'danger', title: 'Could not load the dashboard', message: error.message }));
    return container;
  }

  // Keeps the sidebar badge honest without a second request.
  setPendingCount(stats.pendingCount);

  render(container,
    pageHead({
      title: 'Dashboard',
      subtitle: 'An overview of the organisation.',
      actions: [
        stats.pendingCount > 0
          ? el('a', { class: 'btn btn-primary', href: '#/pending' },
            icon('inbox', { size: 15 }),
            `Review ${formatNumber(stats.pendingCount)} pending`)
          : null,
      ].filter(Boolean),
    }),

    statTiles(stats),

    stats.pendingCount > 0
      ? inlineAlert({
        variant: 'warning',
        title: `${formatNumber(stats.pendingCount)} registration${stats.pendingCount === 1 ? '' : 's'} awaiting review`,
        message: 'Employees cannot sign in until their registration is approved.',
      })
      : null,

    el('div', { class: 'dashboard-split' },
      recentRegistrations(stats.recentRegistrations),
      departmentBreakdown(stats.headcountByDepartment)));

  return container;
}

function statTiles(stats) {
  const tiles = [
    { label: 'Total employees', value: formatNumber(stats.totalEmployees), dot: 'accent',
      meta: `${formatNumber(stats.departmentCount)} department${stats.departmentCount === 1 ? '' : 's'}` },
    { label: 'Active', value: formatNumber(stats.activeCount), dot: 'active',
      meta: `${formatNumber(stats.adminCount)} administrator${stats.adminCount === 1 ? '' : 's'}` },
    { label: 'Pending review', value: formatNumber(stats.pendingCount), dot: 'pending',
      meta: stats.pendingCount > 0 ? 'Waiting on an approval decision' : 'Nothing waiting' },
    { label: 'Average salary', value: formatCurrency(stats.averageActiveSalary), dot: 'accent',
      meta: 'Across active employees' },
  ];

  return el('div', { class: 'stat-grid' },
    ...tiles.map((tile) => el('article', { class: 'card' },
      el('div', { class: 'stat' },
        el('div', { class: 'stat-label' },
          el('span', { class: ['stat-dot', `stat-dot-${tile.dot}`], 'aria-hidden': 'true' }),
          tile.label),
        el('div', { class: 'stat-value', text: tile.value }),
        el('div', { class: 'stat-meta', text: tile.meta })))));
}

/**
 * Horizontal bars, widths relative to the largest department rather than to the
 * total: with eight departments every share-of-total bar would be a stub, and the
 * comparison people actually want is "which is biggest".
 */
function departmentBreakdown(headcounts) {
  if (!headcounts?.length) {
    return card({
      title: 'Headcount by department',
      body: emptyState({
        iconName: 'building',
        title: 'No active employees yet',
        text: 'Once registrations are approved, the split across departments appears here.',
      }),
    });
  }

  const max = Math.max(...headcounts.map((entry) => entry.headcount), 1);

  const rows = headcounts.map((entry) => {
    const fill = el('div', { class: 'bar-fill' });
    // Set after insertion so the CSS transition animates from zero on first paint.
    requestAnimationFrame(() => {
      fill.style.setProperty('--bar-width', `${Math.round((entry.headcount / max) * 100)}%`);
    });

    return el('div', { class: 'bar-row' },
      el('span', { class: 'bar-name', text: entry.departmentName, title: entry.departmentName }),
      el('div', { class: 'bar-track' }, fill),
      el('span', { class: 'bar-value', text: formatNumber(entry.headcount) }));
  });

  return card({
    title: 'Headcount by department',
    hint: 'Active employees only.',
    padded: true,
    body: el('div', { class: 'bars' }, ...rows),
  });
}

function recentRegistrations(recent) {
  if (!recent?.length) {
    return card({
      title: 'Recent registrations',
      body: emptyState({
        iconName: 'people',
        title: 'No registrations yet',
        text: 'New sign-ups appear here as they arrive.',
      }),
    });
  }

  const rows = recent.map((employee) => el('tr', {
    class: 'is-clickable',
    onClick: () => { window.location.hash = `#/employees/${employee.id}`; },
  },
    el('td', {}, personCell({
      initials: employee.initials,
      name: employee.fullName,
      secondary: employee.employeeId ?? employee.email,
    })),
    el('td', {}, el('span', { class: 'text-sm text-secondary', text: employee.departmentName ?? 'Unassigned' })),
    el('td', {}, statusBadge(employee.status)),
    el('td', {}, el('span', { class: 'text-sm text-tertiary', text: formatRelative(employee.registeredAt) }))));

  return card({
    title: 'Recent registrations',
    hint: 'The five most recent sign-ups.',
    headerActions: [el('a', { class: 'btn btn-ghost btn-sm', href: '#/employees' }, 'View all')],
    body: dataTable({
      columns: [
        { label: 'Employee' },
        { label: 'Department' },
        { label: 'Status' },
        { label: 'Registered' },
      ],
      rows,
      minWidth: '34rem',
    }),
  });
}
