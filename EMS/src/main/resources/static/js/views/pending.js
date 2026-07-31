/**
 * The approval queue.
 *
 * Oldest first, because a review queue should be served in the order people
 * joined it. Approve and decline are available inline so the common case - a
 * straightforward registration - takes one click and no navigation.
 */

import { api } from '../core/api.js';
import { el, render } from '../core/dom.js';
import { icon } from '../core/icons.js';
import { formatDate, formatRelative } from '../core/format.js';
import { setPendingCount } from '../core/store.js';
import { openApprovalFromSummary } from './approval.js';
import {
  pageHead, card, dataTable, personCell, pagination, emptyState,
  tableSkeleton, loadingRegion, inlineAlert,
} from './shared.js';

export async function pendingView({ query, navigate }) {
  const container = el('div', { class: 'view' });
  const page = Number(query.get('page') ?? 0);

  const results = el('div');

  render(container,
    pageHead({
      title: 'Pending registrations',
      subtitle: 'Approve or decline each registration. Employees cannot sign in until approved.',
    }),
    card({ body: results }));

  render(results, loadingRegion('Loading pending registrations'), tableSkeleton(4));

  await load();
  return container;

  async function load() {
    try {
      const result = await api.pendingEmployees({ page, sort: 'createdAt,asc' });
      setPendingCount(result.totalElements);
      render(results, renderQueue(result));
    } catch (error) {
      render(results, el('div', { class: 'card-body' },
        inlineAlert({ variant: 'danger', title: 'Could not load the queue', message: error.message })));
    }
  }

  function renderQueue(result) {
    if (result.totalElements === 0) {
      return el('div', { class: 'card-body' },
        emptyState({
          iconName: 'check',
          title: 'Nothing waiting',
          text: 'Every registration has been reviewed. New ones will appear here automatically.',
          action: el('a', { class: 'btn btn-secondary', href: '#/employees' }, 'View all employees'),
        }));
    }

    const rows = result.content.map((employee) => el('tr', {},
      el('td', {}, personCell({
        initials: employee.initials,
        name: employee.fullName,
        secondary: employee.email,
      })),
      el('td', {}, el('span', {
        class: 'text-sm text-secondary',
        // On a pending row this column shows what they *asked* for. The summary
        // response has no department yet, by design - it is unassigned until
        // approval - so the label says so plainly rather than showing a blank.
        text: employee.departmentName ?? 'To be assigned',
      })),
      el('td', {}, el('span', {
        class: 'text-sm text-tertiary numeric',
        title: formatDate(employee.registeredAt),
        text: formatRelative(employee.registeredAt),
      })),
      el('td', { class: 'cell-actions' },
        el('div', { class: 'row' },
          el('span', { class: 'spacer' }),
          el('a', {
            class: 'btn btn-ghost btn-sm',
            href: `#/employees/${employee.id}`,
          }, 'Details'),
          el('button', {
            type: 'button',
            class: 'btn btn-secondary btn-sm',
            onClick: () => openApprovalFromSummary(employee, 'reject', load),
          }, 'Decline'),
          el('button', {
            type: 'button',
            class: 'btn btn-primary btn-sm',
            onClick: () => openApprovalFromSummary(employee, 'approve', load),
          }, icon('check', { size: 14 }), 'Approve')))));

    return el('div', {},
      dataTable({
        columns: [
          { label: 'Applicant' },
          { label: 'Department' },
          { label: 'Registered' },
          { label: '', className: 'cell-actions' },
        ],
        rows,
        minWidth: '46rem',
      }),
      pagination({
        ...result,
        onChange: (nextPage) => navigate(`/pending${nextPage > 0 ? `?page=${nextPage}` : ''}`),
      }));
  }
}
