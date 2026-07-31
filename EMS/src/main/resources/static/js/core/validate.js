/**
 * Client-side validation rules.
 *
 * These mirror the server's Bean Validation constraints so the user gets
 * immediate feedback instead of a round trip. They are a convenience, never a
 * control: the server re-validates everything and its answer is the one that
 * counts. Any rule changed here must be changed in the matching Java DTO too -
 * the pairs are noted on each rule.
 */

/** Mirrors StrongPasswordValidator.MIN_LENGTH / MAX_LENGTH. */
export const PASSWORD_MIN = 10;
export const PASSWORD_MAX = 72;

/** Mirrors the @Pattern on RegisterRequest.phone. */
const PHONE_PATTERN = /^[+0-9][0-9 ()-]{6,24}$/;

/**
 * Deliberately permissive. Matching the RFC in a regex is a fool's errand, and
 * the server's @Email plus the fact that the address is a login identifier are
 * the real checks. This only catches obvious typos like a missing @.
 */
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;

export function required(value, message = 'This field is required.') {
  return value === null || value === undefined || String(value).trim() === '' ? message : null;
}

export function maxLength(value, limit, message) {
  if (!value) {
    return null;
  }
  return String(value).length > limit ? (message ?? `Keep this under ${limit} characters.`) : null;
}

export function email(value, message = 'That does not look like a valid email address.') {
  if (!value) {
    return null;
  }
  return EMAIL_PATTERN.test(String(value).trim()) ? null : message;
}

export function phone(value, message = 'Use digits, spaces, brackets or dashes, optionally starting with +.') {
  if (!value || String(value).trim() === '') {
    return null;
  }
  return PHONE_PATTERN.test(String(value).trim()) ? null : message;
}

/** Mirrors @Past on dateOfBirth. */
export function pastDate(value, message = 'This date must be in the past.') {
  if (!value) {
    return null;
  }
  const date = new Date(`${value}T00:00:00`);
  if (Number.isNaN(date.getTime())) {
    return 'Enter a valid date.';
  }
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  return date < today ? null : message;
}

/** Mirrors @PositiveOrZero and @DecimalMax on the salary fields. */
export function salary(value, message = 'Enter a salary of zero or more.') {
  if (value === null || value === undefined || String(value).trim() === '') {
    return null;
  }
  const amount = Number(value);
  if (!Number.isFinite(amount) || amount < 0) {
    return message;
  }
  return amount > 9_999_999_999.99 ? 'That salary is out of range.' : null;
}

/**
 * Mirrors StrongPasswordValidator. Returns the first failure, matching the
 * server's behaviour of reporting one message per field.
 */
export function password(value) {
  if (!value) {
    return null;
  }
  const text = String(value);
  if (text.length < PASSWORD_MIN || text.length > PASSWORD_MAX) {
    return `Use between ${PASSWORD_MIN} and ${PASSWORD_MAX} characters.`;
  }
  if (/\s/.test(text)) {
    return 'Passwords cannot contain spaces.';
  }
  const missing = [];
  if (!/[A-Z]/.test(text)) {
    missing.push('an uppercase letter');
  }
  if (!/[a-z]/.test(text)) {
    missing.push('a lowercase letter');
  }
  if (!/[0-9]/.test(text)) {
    missing.push('a number');
  }
  return missing.length ? `Add ${missing.join(', ')}.` : null;
}

export function matches(value, other, message = 'The two passwords do not match.') {
  if (!value || !other) {
    return null;
  }
  return value === other ? null : message;
}

/**
 * Scores a password 0-4 for the strength meter.
 *
 * An indicator, not a gate - the pass/fail decision is {@link password}'s. It
 * rewards length more than character classes because length is what actually
 * resists offline cracking, and caps the score when the input is short no matter
 * how many symbol classes are crammed into it.
 */
export function passwordStrength(value) {
  const text = String(value ?? '');
  if (!text) {
    return { score: 0, label: '' };
  }

  let score = 0;
  if (text.length >= PASSWORD_MIN) {
    score += 1;
  }
  if (text.length >= 14) {
    score += 1;
  }
  if (text.length >= 20) {
    score += 1;
  }

  const classes = [/[a-z]/, /[A-Z]/, /[0-9]/, /[^A-Za-z0-9]/].filter((pattern) => pattern.test(text)).length;
  if (classes >= 3) {
    score += 1;
  }
  if (classes === 4) {
    score += 1;
  }

  // A long single-class string, or a short many-class one, is weaker than the
  // additive score suggests.
  if (text.length < PASSWORD_MIN) {
    score = Math.min(score, 1);
  }

  const capped = Math.max(0, Math.min(4, score));
  const labels = ['Too weak', 'Weak', 'Fair', 'Strong', 'Very strong'];
  return { score: capped, label: labels[capped] };
}

/**
 * Runs a set of rules and returns a field-name to message map, in the same shape
 * the server's validation errors arrive in - so a form applies both through one
 * code path.
 *
 * @param {Object<string, Array<() => (string|null)>>} rules
 */
export function validateAll(rules) {
  const errors = {};
  for (const [field, checks] of Object.entries(rules)) {
    for (const check of checks) {
      const message = check();
      if (message) {
        errors[field] = message;
        break;
      }
    }
  }
  return errors;
}
