/**
 * Display formatting.
 *
 * All of it lives here so that "how a date looks" and "what PENDING is called in
 * the UI" each have exactly one definition. Enum labels in particular: the API
 * sends `NON_BINARY`, and turning that into "Non-binary" in six views
 * independently is how six slightly different spellings end up on screen.
 */

/**
 * Currency used for salary figures. The single place to change it - the app
 * stores a plain decimal and attaches a currency only at the point of display.
 */
const CURRENCY = 'INR';

/** Empty values render as an em dash rather than a blank gap or the text "null". */
export const EMPTY = '—';

const dateFormatter = new Intl.DateTimeFormat(undefined, {
  day: 'numeric', month: 'short', year: 'numeric',
});

const dateTimeFormatter = new Intl.DateTimeFormat(undefined, {
  day: 'numeric', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit',
});

const currencyFormatter = new Intl.NumberFormat(undefined, {
  style: 'currency', currency: CURRENCY, maximumFractionDigits: 0,
});

const numberFormatter = new Intl.NumberFormat();

/**
 * Formats an ISO date (`2026-03-12`) or instant.
 *
 * A plain `LocalDate` is split by hand instead of being handed to `new Date()`:
 * `new Date('2026-03-12')` parses as midnight *UTC*, so anyone west of Greenwich
 * sees the previous day. Joining dates and birthdays being off by one is exactly
 * the kind of bug that survives to production.
 */
export function formatDate(value) {
  if (!value) {
    return EMPTY;
  }
  const dateOnly = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
  const date = dateOnly
    ? new Date(Number(dateOnly[1]), Number(dateOnly[2]) - 1, Number(dateOnly[3]))
    : new Date(value);

  return Number.isNaN(date.getTime()) ? EMPTY : dateFormatter.format(date);
}

/** Formats an instant, in the reader's own time zone. */
export function formatDateTime(value) {
  if (!value) {
    return EMPTY;
  }
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? EMPTY : dateTimeFormatter.format(date);
}

/**
 * "3 minutes ago", "yesterday", "2 months ago". Falls back to an absolute date
 * beyond a month, where relative phrasing stops being informative.
 */
export function formatRelative(value) {
  if (!value) {
    return EMPTY;
  }
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return EMPTY;
  }

  const seconds = Math.round((Date.now() - date.getTime()) / 1000);
  if (seconds < 45) {
    return 'just now';
  }

  const relative = new Intl.RelativeTimeFormat(undefined, { numeric: 'auto' });
  const minutes = seconds / 60;
  if (minutes < 60) {
    return relative.format(-Math.round(minutes), 'minute');
  }

  const hours = minutes / 60;
  if (hours < 24) {
    return relative.format(-Math.round(hours), 'hour');
  }

  const days = hours / 24;
  if (days < 7) {
    return relative.format(-Math.round(days), 'day');
  }
  if (days < 30) {
    return relative.format(-Math.round(days / 7), 'week');
  }
  return dateFormatter.format(date);
}

/** Formats a salary. Null means "not set yet" or "not visible to you". */
export function formatCurrency(value) {
  if (value === null || value === undefined || value === '') {
    return EMPTY;
  }
  const amount = Number(value);
  return Number.isFinite(amount) ? currencyFormatter.format(amount) : EMPTY;
}

export function formatNumber(value) {
  const amount = Number(value ?? 0);
  return Number.isFinite(amount) ? numberFormatter.format(amount) : '0';
}

/** Falls back to the em dash for null, undefined and whitespace-only strings. */
export function orEmpty(value) {
  return value === null || value === undefined || String(value).trim() === '' ? EMPTY : String(value);
}

// ---------------------------------------------------------------- enum labels

const STATUS_LABELS = {
  PENDING: 'Pending review',
  ACTIVE: 'Active',
  INACTIVE: 'Deactivated',
  REJECTED: 'Declined',
};

const STATUS_CLASSES = {
  PENDING: 'badge-pending',
  ACTIVE: 'badge-active',
  INACTIVE: 'badge-inactive',
  REJECTED: 'badge-rejected',
};

const ROLE_LABELS = {
  ADMIN: 'Administrator',
  EMPLOYEE: 'Employee',
};

const GENDER_LABELS = {
  MALE: 'Male',
  FEMALE: 'Female',
  NON_BINARY: 'Non-binary',
  PREFER_NOT_TO_SAY: 'Prefer not to say',
};

const ACTION_LABELS = {
  REGISTERED: 'Registered',
  LOGIN_SUCCEEDED: 'Signed in',
  LOGIN_FAILED: 'Failed sign-in',
  LOGGED_OUT: 'Signed out',
  PERSONAL_DETAILS_UPDATED: 'Personal details updated',
  PASSWORD_CHANGED: 'Password changed',
  APPROVED: 'Registration approved',
  REJECTED: 'Registration declined',
  ACTIVATED: 'Account activated',
  DEACTIVATED: 'Account deactivated',
  PROFESSIONAL_DETAILS_UPDATED: 'Professional details updated',
  ROLE_CHANGED: 'Role changed',
  DELETED: 'Record deleted',
};

/** Two-letter marker shown in the activity timeline. */
const ACTION_MARKS = {
  REGISTERED: 'RG',
  LOGIN_SUCCEEDED: 'IN',
  LOGIN_FAILED: '!',
  LOGGED_OUT: 'OUT',
  PERSONAL_DETAILS_UPDATED: 'PD',
  PASSWORD_CHANGED: 'PW',
  APPROVED: 'OK',
  REJECTED: 'NO',
  ACTIVATED: 'ON',
  DEACTIVATED: 'OFF',
  PROFESSIONAL_DETAILS_UPDATED: 'PR',
  ROLE_CHANGED: 'RL',
  DELETED: 'DEL',
};

/**
 * Unknown keys fall back to a readable form of the raw value rather than
 * "undefined", so an enum added to the API before the UI still renders sanely.
 */
function labelFrom(map, value) {
  if (!value) {
    return EMPTY;
  }
  return map[value] ?? humanise(value);
}

function humanise(value) {
  const words = String(value).toLowerCase().replace(/_/g, ' ');
  return words.charAt(0).toUpperCase() + words.slice(1);
}

export function statusLabel(status) {
  return labelFrom(STATUS_LABELS, status);
}

export function statusClass(status) {
  return STATUS_CLASSES[status] ?? 'badge-inactive';
}

export function roleLabel(role) {
  return labelFrom(ROLE_LABELS, role);
}

export function genderLabel(gender) {
  return labelFrom(GENDER_LABELS, gender);
}

export function actionLabel(action) {
  return labelFrom(ACTION_LABELS, action);
}

export function actionMark(action) {
  return ACTION_MARKS[action] ?? '•';
}

export const STATUS_OPTIONS = Object.entries(STATUS_LABELS).map(([value, label]) => ({ value, label }));
export const ROLE_OPTIONS = Object.entries(ROLE_LABELS).map(([value, label]) => ({ value, label }));
export const GENDER_OPTIONS = Object.entries(GENDER_LABELS).map(([value, label]) => ({ value, label }));
