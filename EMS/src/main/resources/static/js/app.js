/**
 * Application shell.
 *
 * Boots by asking the server who is signed in. That single call is the gate: if it
 * fails with a 401 the API client has already redirected to the sign-in screen, so
 * nothing here has to reason about unauthenticated state. Only once a user is
 * known is the shell built, because the navigation depends on their role.
 *
 * The role check here decides what to *draw*. It is not a security boundary -
 * every admin endpoint enforces the role independently, so a user who forges
 * `#/employees` in the address bar gets a 403 from the server, not data.
 */

import { api } from './core/api.js';
import { el, render } from './core/dom.js';
import { icon } from './core/icons.js';
import { createRouter } from './core/router.js';
import { createThemeToggle } from './core/theme.js';
import { notifyError } from './core/toast.js';
import { confirmDialog } from './core/modal.js';
import {
  setUser, currentUser, isAdmin, onPendingCountChange, pendingCount, refreshPendingCount,
} from './core/store.js';
import { roleLabel, formatNumber } from './core/format.js';
import { avatar, emptyState } from './views/shared.js';

import { dashboardView } from './views/dashboard.js';
import { employeesView } from './views/employees.js';
import { employeeDetailView } from './views/employeeDetail.js';
import { pendingView } from './views/pending.js';
import { profileView } from './views/profile.js';
import { securityView } from './views/security.js';
import { departmentsView } from './views/departments.js';

const root = document.getElementById('app-root');

boot();

async function boot() {
  render(root, bootSkeleton());

  let user;
  try {
    user = await api.me();
  } catch {
    // Either the session has gone - in which case api.js has already navigated to
    // the sign-in page - or the server is unreachable. Show something rather than
    // leaving a skeleton shimmering forever.
    render(root, el('div', { class: 'content' },
      emptyState({
        iconName: 'alert',
        title: 'Cannot reach the server',
        text: 'Check that the application is running, then reload this page.',
        action: el('button', {
          type: 'button', class: 'btn btn-primary', onClick: () => window.location.reload(),
        }, 'Reload'),
      })));
    return;
  }

  setUser(user);
  mountShell();
}

function bootSkeleton() {
  return el('div', { class: 'content', 'aria-hidden': 'true' },
    el('div', { class: 'stack-lg' },
      el('div', { class: 'skeleton skeleton-title' }),
      el('div', { class: 'stat-grid' },
        ...Array.from({ length: 4 }, () => el('div', { class: 'skeleton skeleton-tile' }))),
      el('div', { class: 'skeleton skeleton-row' }),
      el('div', { class: 'skeleton skeleton-row' })));
}

// ------------------------------------------------------------------- routing

/**
 * Routes in declaration order; the router matches the first hit, so
 * `/employees/:id` must precede nothing broader than itself.
 *
 * `role: 'ADMIN'` marks a route an employee cannot reach. The router renders the
 * not-found view for those rather than a "forbidden" message - telling an
 * employee that an admin page exists at this address gives them nothing they can
 * act on.
 */
const ROUTES = [
  { path: '/dashboard', title: 'Dashboard', view: dashboardView, role: 'ADMIN' },
  { path: '/pending', title: 'Pending registrations', view: pendingView, role: 'ADMIN' },
  { path: '/employees', title: 'Employees', view: employeesView, role: 'ADMIN' },
  { path: '/employees/:id', title: 'Employee', view: employeeDetailView, role: 'ADMIN' },
  { path: '/departments', title: 'Departments', view: departmentsView, role: 'ADMIN' },
  { path: '/profile', title: 'Your profile', view: profileView },
  { path: '/security', title: 'Password & security', view: securityView },
];

function mountShell() {
  const outlet = el('main', { class: 'content', id: 'main-content', tabindex: '-1' });
  const topbarTitle = el('h1', { class: 'topbar-title' });

  const sidebar = buildSidebar();
  const backdrop = el('div', { class: 'sidebar-backdrop hidden' });

  function closeSidebar() {
    sidebar.classList.remove('is-open');
    backdrop.classList.add('hidden');
  }

  function openSidebar() {
    sidebar.classList.add('is-open');
    backdrop.classList.remove('hidden');
  }

  backdrop.addEventListener('click', closeSidebar);

  const trigger = el('button', {
    type: 'button',
    class: 'sidebar-trigger',
    'aria-label': 'Open navigation',
    onClick: () => (sidebar.classList.contains('is-open') ? closeSidebar() : openSidebar()),
  }, icon('menu'));

  render(root,
    el('div', { class: 'app' },
      sidebar,
      backdrop,
      el('div', { class: 'main' },
        el('header', { class: 'topbar' },
          trigger,
          topbarTitle,
          el('div', { class: 'topbar-actions' }, createThemeToggle())),
        outlet)));

  const router = createRouter({
    routes: ROUTES,
    outlet,
    canAccess: (role) => role !== 'ADMIN' || isAdmin(),
    notFound: (path) => emptyState({
      iconName: 'search',
      title: 'Page not found',
      text: `There is nothing at ${path}.`,
      action: el('a', { class: 'btn btn-primary', href: `#${landingPath()}` }, 'Go to start'),
    }),
    onBeforeNavigate: () => closeSidebar(),
    onAfterNavigate: ({ route, path }) => {
      const title = route?.title ?? 'Not found';
      topbarTitle.textContent = title;
      document.title = `${title} · Employee Management System`;
      highlightNav(sidebar, path);
    },
  });

  // Employees have no dashboard, so their default landing page is their profile.
  if (!window.location.hash || window.location.hash === '#/') {
    window.location.replace(`#${landingPath()}`);
  }

  router.start();

  if (isAdmin()) {
    refreshPendingCount();
  }

  // The sidebar shows the signed-in user's name; rebuild it when they rename
  // themselves on the profile page.
  window.addEventListener('ems:userchange', () => {
    const rebuilt = buildSidebar();
    sidebar.replaceWith(rebuilt);
    highlightNav(rebuilt, router.currentPath ?? landingPath());
  });
}

function landingPath() {
  return isAdmin() ? '/dashboard' : '/profile';
}

// ------------------------------------------------------------------- sidebar

const NAV_SECTIONS = [
  {
    label: 'Overview',
    adminOnly: true,
    items: [
      { path: '/dashboard', label: 'Dashboard', iconName: 'dashboard' },
      { path: '/pending', label: 'Pending', iconName: 'inbox', badge: 'pending' },
    ],
  },
  {
    label: 'Manage',
    adminOnly: true,
    items: [
      { path: '/employees', label: 'Employees', iconName: 'people' },
      { path: '/departments', label: 'Departments', iconName: 'building' },
    ],
  },
  {
    label: 'Account',
    items: [
      { path: '/profile', label: 'Your profile', iconName: 'person' },
      { path: '/security', label: 'Password & security', iconName: 'lock' },
    ],
  },
];

function buildSidebar() {
  const user = currentUser();
  const admin = isAdmin();

  const nav = el('nav', { class: 'sidebar-nav', 'aria-label': 'Main navigation' });

  for (const section of NAV_SECTIONS) {
    if (section.adminOnly && !admin) {
      continue;
    }
    nav.append(el('p', { class: 'sidebar-section', text: section.label }));
    for (const item of section.items) {
      nav.append(navItem(item));
    }
  }

  return el('aside', { class: 'sidebar', id: 'sidebar' },
    el('a', { class: 'sidebar-brand', href: `#${landingPath()}` },
      el('span', { class: 'brand-mark', 'aria-hidden': 'true' }, 'EM'),
      el('span', { class: 'brand-text' },
        el('span', { class: 'brand-name', text: 'Employee' }),
        el('span', { class: 'brand-sub', text: 'Management' }))),

    nav,

    el('div', { class: 'sidebar-footer' },
      el('a', { class: 'sidebar-user', href: '#/profile' },
        avatar(user?.initials, { size: 'sm' }),
        el('span', { class: 'sidebar-user-text' },
          el('span', { class: 'sidebar-user-name', text: user?.fullName ?? '' }),
          el('span', { class: 'sidebar-user-role', text: roleLabel(user?.role) }))),
      el('button', {
        type: 'button',
        class: 'nav-item',
        onClick: signOut,
      }, icon('logout'), el('span', { class: 'nav-item-label', text: 'Sign out' }))));
}

function navItem({ path, label, iconName, badge }) {
  const link = el('a', { class: 'nav-item', href: `#${path}`, dataset: { path } },
    icon(iconName),
    el('span', { class: 'nav-item-label', text: label }));

  if (badge === 'pending') {
    const count = el('span', { class: 'nav-count' });
    const paint = (value) => {
      count.textContent = formatNumber(value);
      // Hidden at zero: a badge showing "0" is noise that trains people to
      // ignore the badge when it matters.
      count.classList.toggle('hidden', value === 0);
    };
    paint(pendingCount());
    onPendingCountChange(paint);
    link.append(count);
  }

  return link;
}

/**
 * Marks the active navigation item.
 *
 * A detail route such as `/employees/12` highlights its parent `/employees`, so
 * the sidebar never goes blank while you are looking at a record.
 */
function highlightNav(sidebar, path) {
  for (const link of sidebar.querySelectorAll('.nav-item[data-path]')) {
    const itemPath = link.dataset.path;
    const active = path === itemPath || path.startsWith(`${itemPath}/`);
    if (active) {
      link.setAttribute('aria-current', 'page');
    } else {
      link.removeAttribute('aria-current');
    }
  }
}

async function signOut() {
  const confirmed = await confirmDialog({
    title: 'Sign out?',
    description: 'You will need to sign in again to get back in.',
    confirmLabel: 'Sign out',
  });

  if (!confirmed) {
    return;
  }

  try {
    await api.signOut();
  } catch (error) {
    notifyError(error, 'Could not sign out cleanly.');
  } finally {
    // Redirect regardless: if the session is already gone the outcome the user
    // asked for has happened anyway.
    window.location.replace('/login.html');
  }
}
