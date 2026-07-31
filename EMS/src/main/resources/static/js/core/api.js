/**
 * The single HTTP client.
 *
 * Every request in the application goes through `request()`, which is what makes
 * three cross-cutting concerns impossible to forget:
 *
 *  - the CSRF token is attached to every state-changing call;
 *  - a 401 always lands the user on the sign-in screen instead of silently
 *    rendering an empty page;
 *  - failures always arrive as an {@link ApiError} with a stable `code`, so
 *    views branch on codes rather than on message text.
 */

/** Cache-busting suffix for static assets; bumped with the app version. */
export const APP_VERSION = '1.0.0';

const CSRF_COOKIE = 'XSRF-TOKEN';
const CSRF_HEADER = 'X-XSRF-TOKEN';
const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS']);

/**
 * A failed request, normalised.
 *
 * @property {number} status      HTTP status
 * @property {string} code        stable key from the server's ErrorCode set
 * @property {string} message     sentence safe to show the user
 * @property {Object<string,string>|null} fieldErrors field name to message
 */
export class ApiError extends Error {
  constructor({ status, code, message, fieldErrors = null }) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
  }

  /** True when the server rejected specific inputs, so a form can annotate them. */
  get isValidation() {
    return this.code === 'VALIDATION_FAILED' && !!this.fieldErrors;
  }
}

function readCookie(name) {
  const match = document.cookie.match(new RegExp(`(?:^|;\\s*)${name}=([^;]*)`));
  return match ? decodeURIComponent(match[1]) : null;
}

/**
 * Fetches the CSRF cookie before the first state-changing request.
 *
 * The sign-in and registration forms POST without having read anything from the
 * API first, so they have no token yet. Everywhere else the cookie is already
 * present from an earlier GET.
 */
export async function primeCsrf() {
  if (readCookie(CSRF_COOKIE)) {
    return;
  }
  try {
    await fetch('/api/public/csrf', { credentials: 'same-origin' });
  } catch {
    // Offline, or the server is down. The subsequent request will fail with a
    // message the user can act on; failing here would only duplicate it.
  }
}

/**
 * @param {string} method
 * @param {string} path
 * @param {object} [options]
 * @param {object} [options.body]        serialised as JSON when present
 * @param {object} [options.query]       appended as a query string, skipping null/''
 * @param {boolean} [options.redirectOn401=true]
 *        The sign-in call sets this to false: on the sign-in page a 401 is the
 *        expected answer to a wrong password, and redirecting would reload the
 *        page and throw the message away before the user could read it.
 * @returns {Promise<any>} parsed JSON, or null for 204
 * @throws {ApiError}
 */
export async function request(method, path, { body, query, redirectOn401 = true } = {}) {
  const url = new URL(path, window.location.origin);
  for (const [key, value] of Object.entries(query ?? {})) {
    if (value !== null && value !== undefined && value !== '') {
      url.searchParams.set(key, String(value));
    }
  }

  const headers = {
    Accept: 'application/json',
    // Makes the server's entry point answer with JSON rather than an HTML
    // redirect, even for requests outside /api/**.
    'X-Requested-With': 'fetch',
  };

  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }

  if (!SAFE_METHODS.has(method)) {
    const token = readCookie(CSRF_COOKIE);
    if (token) {
      headers[CSRF_HEADER] = token;
    }
  }

  let response;
  try {
    response = await fetch(url, {
      method,
      headers,
      // Session cookie must ride along; `same-origin` rather than `include`
      // because there is no cross-origin caller and never should be.
      credentials: 'same-origin',
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new ApiError({
      status: 0,
      code: 'NETWORK_ERROR',
      message: 'Could not reach the server. Check your connection and try again.',
    });
  }

  if (response.status === 401 && redirectOn401) {
    redirectToSignIn();
    throw new ApiError({
      status: 401, code: 'UNAUTHENTICATED', message: 'Your session has ended. Please sign in again.',
    });
  }

  if (response.status === 204 || response.status === 205) {
    return null;
  }

  const payload = await readJson(response);

  if (!response.ok) {
    throw new ApiError({
      status: response.status,
      code: payload?.code ?? 'INTERNAL_ERROR',
      message: payload?.message ?? fallbackMessage(response.status),
      fieldErrors: payload?.fieldErrors ?? null,
    });
  }

  return payload;
}

async function readJson(response) {
  const text = await response.text();
  if (!text) {
    return null;
  }
  try {
    return JSON.parse(text);
  } catch {
    // A proxy or container error page rather than our API. Never surface its
    // body - it can leak stack traces and server internals.
    return null;
  }
}

function fallbackMessage(status) {
  if (status >= 500) {
    return 'Something went wrong on the server. Please try again.';
  }
  if (status === 403) {
    return 'You do not have permission to do that.';
  }
  if (status === 404) {
    return 'That record could not be found.';
  }
  return 'The request could not be completed.';
}

/**
 * Sends the browser to the sign-in screen, remembering where the user was so
 * they can be returned there afterwards.
 */
function redirectToSignIn() {
  const here = window.location.pathname + window.location.hash;
  const target = here.startsWith('/app.html') ? here : '/app.html';
  window.location.replace(`/login.html?next=${encodeURIComponent(target)}`);
}

export const api = {
  get: (path, options) => request('GET', path, options),
  post: (path, body, options) => request('POST', path, { ...options, body }),
  put: (path, body, options) => request('PUT', path, { ...options, body }),
  delete: (path, options) => request('DELETE', path, options),

  // --- authentication -----------------------------------------------------
  async signIn(credentials) {
    await primeCsrf();
    return request('POST', '/api/auth/login', { body: credentials, redirectOn401: false });
  },
  async register(payload) {
    await primeCsrf();
    return request('POST', '/api/auth/register', { body: payload, redirectOn401: false });
  },
  signOut: () => request('POST', '/api/auth/logout', { redirectOn401: false }),
  me: (options) => request('GET', '/api/auth/me', options),

  // --- self service -------------------------------------------------------
  myProfile: () => request('GET', '/api/me'),
  updateMyPersonalDetails: (payload) => request('PUT', '/api/me/personal-details', { body: payload }),
  changeMyPassword: (payload) => request('POST', '/api/me/change-password', { body: payload }),

  // --- public lookups -----------------------------------------------------
  publicDepartments: () => request('GET', '/api/public/departments', { redirectOn401: false }),

  // --- administration -----------------------------------------------------
  stats: () => request('GET', '/api/admin/stats'),
  employees: (query) => request('GET', '/api/admin/employees', { query }),
  pendingEmployees: (query) => request('GET', '/api/admin/employees/pending', { query }),
  employee: (id) => request('GET', `/api/admin/employees/${id}`),
  employeeHistory: (id, query) => request('GET', `/api/admin/employees/${id}/history`, { query }),
  approve: (id, payload) => request('POST', `/api/admin/employees/${id}/approve`, { body: payload }),
  reject: (id, payload) => request('POST', `/api/admin/employees/${id}/reject`, { body: payload }),
  activate: (id) => request('POST', `/api/admin/employees/${id}/activate`),
  deactivate: (id) => request('POST', `/api/admin/employees/${id}/deactivate`),
  updateProfessionalDetails: (id, payload) =>
    request('PUT', `/api/admin/employees/${id}/professional-details`, { body: payload }),
  changeRole: (id, payload) => request('PUT', `/api/admin/employees/${id}/role`, { body: payload }),
  deleteEmployee: (id) => request('DELETE', `/api/admin/employees/${id}`),

  departments: () => request('GET', '/api/admin/departments'),
  createDepartment: (payload) => request('POST', '/api/admin/departments', { body: payload }),
  updateDepartment: (id, payload) => request('PUT', `/api/admin/departments/${id}`, { body: payload }),
  deleteDepartment: (id) => request('DELETE', `/api/admin/departments/${id}`),
};
