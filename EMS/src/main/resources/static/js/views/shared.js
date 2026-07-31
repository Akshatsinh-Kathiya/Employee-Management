/**
 * Pieces reused across views: page headers, cards, badges, tables, pagination
 * and loading placeholders.
 *
 * Kept together so a table looks the same on every screen that shows one, and so
 * a change to the empty state or the pagination footer happens once.
 */

import { el } from '../core/dom.js';
import { icon } from '../core/icons.js';
import { statusLabel, statusClass, roleLabel, formatNumber } from '../core/format.js';

export function pageHead({ title, subtitle, actions = [], back }) {
  return el('header', { class: 'page-head' },
    el('div', {},
      back
        ? el('a', { class: 'breadcrumb', href: back.href }, icon('chevronLeft', { size: 15 }), back.label)
        : null,
      el('h1', { class: 'page-title', text: title }),
      subtitle ? el('p', { class: 'page-subtitle', text: subtitle }) : null),
    actions.length ? el('div', { class: 'page-head-actions' }, ...actions) : null);
}

export function card({ title, hint, headerActions = [], body, footer, padded = false, className }) {
  return el('section', { class: ['card', className] },
    title
      ? el('div', { class: 'card-header' },
        el('div', {},
          el('h2', { class: 'card-header-title', text: title }),
          hint ? el('p', { class: 'card-header-hint', text: hint }) : null),
        headerActions.length ? el('div', { class: 'row' }, ...headerActions) : null)
      : null,
    body ? el('div', { class: padded ? 'card-body' : '' }, body) : null,
    footer ? el('div', { class: 'card-footer' }, footer) : null);
}

/** Status pill. The dot plus the word means colour is never the only signal. */
export function statusBadge(status) {
  return el('span', { class: ['badge', statusClass(status)], text: statusLabel(status) });
}

export function roleBadge(role) {
  return role === 'ADMIN'
    ? el('span', { class: 'badge badge-admin', text: roleLabel(role) })
    : el('span', { class: 'badge badge-inactive badge-plain', text: roleLabel(role) });
}

export function avatar(initials, { size = '' } = {}) {
  return el('span', {
    class: ['avatar', size && `avatar-${size}`],
    'aria-hidden': 'true',
    text: initials ?? '?',
  });
}

/**
 * Name + secondary line, as shown in the first column of every employee table.
 *
 * @param {string} [secondary] employee ID or email, whichever the table is not
 *        already showing in its own column
 */
export function personCell({ initials, name, secondary }) {
  return el('div', { class: 'cell-person' },
    avatar(initials),
    el('div', { class: 'grow' },
      el('div', { class: 'cell-person-name truncate', text: name }),
      secondary ? el('div', { class: 'cell-person-meta truncate', text: secondary }) : null));
}

export function emptyState({ iconName = 'inbox', title, text, action }) {
  return el('div', { class: 'empty' },
    el('div', { class: 'empty-icon' }, icon(iconName, { size: 22 })),
    el('p', { class: 'empty-title', text: title }),
    text ? el('p', { class: 'empty-text', text }) : null,
    action ?? null);
}

export function inlineAlert({ variant = 'info', title, message }) {
  return el('div', { class: `alert alert-${variant}` },
    el('span', { class: 'alert-icon', 'aria-hidden': 'true' }, variant === 'danger' ? '!' : 'i'),
    el('div', {},
      title ? el('div', { class: 'alert-title', text: title }) : null,
      el('div', { text: message })));
}

// ------------------------------------------------------------------- loading

/**
 * Skeleton rows sized to the table they replace.
 *
 * Placeholders rather than a spinner so the page keeps its final height and
 * nothing jumps when the data lands.
 */
export function tableSkeleton(rows = 6) {
  return el('div', { class: 'card-body stack', 'aria-hidden': 'true' },
    ...Array.from({ length: rows }, () => el('div', { class: 'skeleton skeleton-row' })));
}

export function statSkeleton(count = 4) {
  return el('div', { class: 'stat-grid', 'aria-hidden': 'true' },
    ...Array.from({ length: count }, () => el('div', { class: 'skeleton skeleton-tile' })));
}

export function textSkeleton(lines = 3) {
  return el('div', { class: 'stack-sm', 'aria-hidden': 'true' },
    ...Array.from({ length: lines }, () => el('div', { class: 'skeleton skeleton-text' })));
}

/**
 * A busy announcement for assistive technology, paired with the visual skeleton
 * above - a screen reader gets no information from a shimmer.
 */
export function loadingRegion(label = 'Loading') {
  return el('p', { class: 'sr-only', role: 'status', 'aria-live': 'polite', text: label });
}

// ---------------------------------------------------------------- pagination

/**
 * Table footer: "1–20 of 74" plus previous/next.
 *
 * Numbered page links are deliberately absent. With an unbounded directory the
 * number of buttons grows without limit, and the useful navigation for a
 * searchable list is the filter box, not page 7.
 */
export function pagination({ page, size, totalElements, totalPages, first, last, onChange }) {
  if (totalElements === 0) {
    return null;
  }

  const from = page * size + 1;
  const to = Math.min(totalElements, (page + 1) * size);

  return el('div', { class: 'pagination' },
    el('p', {
      class: 'pagination-summary',
      text: `${formatNumber(from)}–${formatNumber(to)} of ${formatNumber(totalElements)}`,
    }),
    el('div', { class: 'pagination-controls' },
      el('button', {
        type: 'button',
        class: 'btn btn-secondary btn-sm',
        disabled: first,
        onClick: () => onChange(page - 1),
      }, icon('chevronLeft', { size: 14 }), 'Previous'),
      el('span', {
        class: 'text-xs text-tertiary numeric',
        text: `Page ${formatNumber(page + 1)} of ${formatNumber(Math.max(1, totalPages))}`,
      }),
      el('button', {
        type: 'button',
        class: 'btn btn-secondary btn-sm',
        disabled: last,
        onClick: () => onChange(page + 1),
      }, 'Next', icon('chevronRight', { size: 14 }))));
}

// --------------------------------------------------------------------- table

/**
 * Builds a table with sortable headers.
 *
 * @param {{key?: string, label: string, className?: string, sortable?: boolean}[]} columns
 * @param {string} [sort] active sort as `property,direction`
 * @param {(sort: string) => void} [onSort]
 */
export function dataTable({ columns, rows, sort, onSort, minWidth }) {
  const [sortKey, sortDirection] = (sort ?? '').split(',');

  const headerCells = columns.map((column) => {
    if (!column.sortable || !onSort) {
      return el('th', { scope: 'col', class: column.className }, column.label);
    }

    const isActive = column.key === sortKey;
    const nextDirection = isActive && sortDirection === 'asc' ? 'desc' : 'asc';

    return el('th', {
      scope: 'col',
      class: ['is-sortable', column.className],
      // aria-sort is what tells a screen-reader user the table is ordered, and how.
      ...(isActive ? { 'aria-sort': sortDirection === 'asc' ? 'ascending' : 'descending' } : {}),
    },
      el('button', {
        type: 'button',
        onClick: () => onSort(`${column.key},${nextDirection}`),
        'aria-label': `Sort by ${column.label}, ${nextDirection}ending`,
      },
        column.label,
        isActive ? el('span', { class: 'sort-caret', 'aria-hidden': 'true' }, sortDirection === 'asc' ? '▲' : '▼') : null));
  });

  const table = el('table', { class: 'table' },
    el('thead', {}, el('tr', {}, ...headerCells)),
    el('tbody', {}, ...rows));

  if (minWidth) {
    table.style.setProperty('min-width', minWidth);
  }

  return el('div', { class: 'table-wrap' }, table);
}

/** Right-aligned action cell. */
export function actionsCell(...buttons) {
  return el('td', { class: 'cell-actions' }, el('div', { class: 'row' }, el('span', { class: 'spacer' }), ...buttons));
}

export function iconButton({ name, label, variant = 'btn-ghost', onClick, disabled = false }) {
  return el('button', {
    type: 'button',
    class: ['btn', variant, 'btn-sm', 'btn-icon'],
    'aria-label': label,
    title: label,
    disabled,
    onClick,
  }, icon(name, { size: 15 }));
}
