/**
 * Shared client state.
 *
 * Small and explicit: the signed-in user, the department list, and the count of
 * pending registrations shown on the sidebar badge. No framework, no reactivity -
 * views read what they need when they mount and subscribe only to the pending
 * count, which changes underneath them when an approval happens elsewhere.
 *
 * Nothing here is a security boundary. `isAdmin()` decides which navigation items
 * to draw, not what the server will allow; every admin endpoint re-checks the
 * role independently.
 */

import { api } from './api.js';

const listeners = new Set();

const state = {
  user: null,
  /** Cached because the list is small, stable, and needed by several forms. */
  departments: null,
  pendingCount: 0,
};

export function setUser(user) {
  state.user = user;
}

export function currentUser() {
  return state.user;
}

export function isAdmin() {
  return state.user?.role === 'ADMIN';
}

/**
 * Departments, fetched once per page load.
 *
 * @param {boolean} [force=false] refetch after a department has been edited
 */
export async function departments({ force = false } = {}) {
  if (!state.departments || force) {
    state.departments = isAdmin()
      ? await api.departments()
      : await api.publicDepartments();
  }
  return state.departments;
}

export function invalidateDepartments() {
  state.departments = null;
}

/** Department list shaped for a `<select>`, active entries only. */
export async function departmentOptions({ includeInactive = false } = {}) {
  const list = await departments();
  return list
    .filter((department) => includeInactive || department.active)
    .map((department) => ({ value: department.id, label: department.name }));
}

// ------------------------------------------------------- pending count badge

export function pendingCount() {
  return state.pendingCount;
}

export function setPendingCount(count) {
  const next = Number(count) || 0;
  if (next === state.pendingCount) {
    return;
  }
  state.pendingCount = next;
  for (const listener of listeners) {
    listener(next);
  }
}

/** @returns {() => void} unsubscribe */
export function onPendingCountChange(listener) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

/**
 * Refreshes the badge from the server.
 *
 * Only meaningful for admins - an employee has no pending queue - so it exits
 * early rather than issuing a request that would come back 403.
 */
export async function refreshPendingCount() {
  if (!isAdmin()) {
    return;
  }
  try {
    const stats = await api.stats();
    setPendingCount(stats.pendingCount);
  } catch {
    // A stale badge is not worth interrupting the user over.
  }
}
