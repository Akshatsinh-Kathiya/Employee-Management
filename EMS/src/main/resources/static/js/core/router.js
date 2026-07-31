/**
 * Hash-based router.
 *
 * The hash rather than the History API on purpose: with `#/employees/12` the
 * server only ever serves `/app.html`, so no catch-all forwarding rule is needed
 * and a hard refresh or a pasted deep link cannot 404. The trade-off - URLs carry
 * a `#` - is invisible inside a single-page admin tool.
 *
 * Routes are matched in declaration order, so more specific patterns must be
 * declared before broader ones.
 */

import { render, el } from './dom.js';

/**
 * @typedef {object} Route
 * @property {string} path      pattern such as `/employees/:id`
 * @property {(context: {params: object, query: URLSearchParams}) => Promise<Node>|Node} view
 * @property {string} title     document title and topbar heading
 * @property {'ADMIN'|'EMPLOYEE'} [role] restricts the route to one role
 */

export function createRouter({ routes, outlet, notFound, onBeforeNavigate, onAfterNavigate, canAccess }) {
  let currentPath = null;
  /** Guards against an out-of-order render when two navigations overlap. */
  let renderToken = 0;

  function parseHash() {
    const raw = window.location.hash.replace(/^#/, '') || '/';
    const [pathPart, queryPart] = raw.split('?');
    return {
      path: pathPart.startsWith('/') ? pathPart : `/${pathPart}`,
      query: new URLSearchParams(queryPart ?? ''),
    };
  }

  /** Turns `/employees/:id` into a regex plus the names it captures. */
  function compile(pattern) {
    const names = [];
    const source = pattern
      .split('/')
      .map((segment) => {
        if (!segment.startsWith(':')) {
          // Escape regex metacharacters in literal segments.
          return segment.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
        }
        names.push(segment.slice(1));
        return '([^/]+)';
      })
      .join('/');
    return { regex: new RegExp(`^${source}/?$`), names };
  }

  const compiled = routes.map((route) => ({ ...route, ...compile(route.path) }));

  function resolve(path) {
    for (const route of compiled) {
      const match = route.regex.exec(path);
      if (match) {
        const params = {};
        route.names.forEach((name, index) => {
          params[name] = decodeURIComponent(match[index + 1]);
        });
        return { route, params };
      }
    }
    return null;
  }

  async function navigate() {
    const { path, query } = parseHash();
    const token = ++renderToken;

    const resolved = resolve(path);

    if (!resolved) {
      currentPath = path;
      render(outlet, notFound ? notFound(path) : el('p', { text: 'Page not found.' }));
      onAfterNavigate?.({ route: null, path });
      return;
    }

    const { route, params } = resolved;

    // A route the current user may not see is treated as missing rather than
    // forbidden: telling an employee that an admin page exists here adds nothing
    // they can act on.
    if (route.role && canAccess && !canAccess(route.role)) {
      render(outlet, notFound ? notFound(path) : el('p', { text: 'Page not found.' }));
      onAfterNavigate?.({ route: null, path });
      return;
    }

    currentPath = path;
    onBeforeNavigate?.({ route, path, params });

    let content;
    try {
      content = await route.view({ params, query, navigate: go });
    } catch (error) {
      // A view that fails to load must not leave the previous page on screen
      // pretending to be the new one.
      content = el('div', { class: 'alert alert-danger' },
        el('span', { class: 'alert-icon', 'aria-hidden': 'true' }, '!'),
        el('div', {},
          el('div', { class: 'alert-title', text: 'This page could not be loaded' }),
          el('div', { text: error?.message ?? 'Please try again.' })));
    }

    // A newer navigation started while this view was loading; its render wins.
    if (token !== renderToken) {
      return;
    }

    render(outlet, content);
    // Each view starts at the top rather than inheriting the previous page's
    // scroll position.
    window.scrollTo({ top: 0, behavior: 'auto' });
    onAfterNavigate?.({ route, path, params });
  }

  function go(path, { replace = false } = {}) {
    const target = path.startsWith('#') ? path : `#${path}`;
    if (replace) {
      window.location.replace(target);
    } else {
      window.location.hash = target;
    }
  }

  function start() {
    window.addEventListener('hashchange', navigate);
    if (!window.location.hash) {
      // `replace` so the empty-hash entry does not sit in history, trapping the
      // back button on the first page.
      go(routes[0].path, { replace: true });
    }
    return navigate();
  }

  return { start, go, navigate, get currentPath() { return currentPath; } };
}
