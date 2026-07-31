/**
 * Form field construction and error handling.
 *
 * One factory per input type, plus a {@link FormGroup} that owns the fields and
 * knows how to apply an error map to them. Because the server returns validation
 * failures keyed by field name, and {@link validateAll} produces the same shape,
 * a form applies local and remote errors through a single method - there is no
 * separate "server error" rendering path to drift out of sync.
 */

import { el, focus } from './dom.js';
import { passwordStrength } from './validate.js';

let sequence = 0;

function nextId(name) {
  sequence += 1;
  return `f-${name}-${sequence}`;
}

/**
 * Shared wrapper: label, control, hint, and a slot for the error message.
 *
 * The error element is always present but display:none until needed, so showing
 * it does not reflow the form and push the submit button away from the cursor.
 */
function wrap({ id, name, label, hint, required, control, fullWidth }) {
  const errorNode = el('p', { class: 'field-error', id: `${id}-error`, role: 'alert' });

  const wrapper = el('div', { class: ['field', fullWidth && 'field-full'], dataset: { field: name } },
    label
      ? el('label', { class: ['field-label', required && 'field-required'], for: id, text: label })
      : null,
    control,
    hint ? el('p', { class: 'field-hint', id: `${id}-hint`, text: hint }) : null,
    errorNode);

  if (hint) {
    control.setAttribute('aria-describedby', `${id}-hint`);
  }

  return { wrapper, errorNode };
}

/**
 * A control paired with its wrapper and error handling.
 *
 * `aria-invalid` and `aria-describedby` are maintained alongside the visual
 * state so the error is announced, not just displayed.
 */
class Field {
  constructor({ name, wrapper, control, errorNode, hintId, read, write }) {
    this.name = name;
    this.wrapper = wrapper;
    this.control = control;
    this.errorNode = errorNode;
    this.hintId = hintId;
    this._read = read;
    this._write = write;

    // Typing clears a stale error rather than leaving it contradicting the
    // current contents of the box.
    control.addEventListener('input', () => this.clearError());
    control.addEventListener('change', () => this.clearError());
  }

  get value() {
    return this._read ? this._read() : this.control.value;
  }

  set value(next) {
    if (this._write) {
      this._write(next);
    } else {
      this.control.value = next ?? '';
    }
  }

  setError(message) {
    this.errorNode.textContent = message;
    this.wrapper.classList.add('has-error');
    this.control.setAttribute('aria-invalid', 'true');
    this.control.setAttribute('aria-describedby', this.errorNode.id);
  }

  clearError() {
    if (!this.wrapper.classList.contains('has-error')) {
      return;
    }
    this.errorNode.textContent = '';
    this.wrapper.classList.remove('has-error');
    this.control.removeAttribute('aria-invalid');
    if (this.hintId) {
      this.control.setAttribute('aria-describedby', this.hintId);
    } else {
      this.control.removeAttribute('aria-describedby');
    }
  }

  set disabled(value) {
    this.control.disabled = value;
  }
}

/** Text, email, tel, date, number and password inputs. */
export function textField({
  name, label, type = 'text', value = '', placeholder, hint, required = false,
  autocomplete, maxlength, min, max, step, readOnly = false, fullWidth = false, inputmode,
}) {
  const id = nextId(name);
  const control = el('input', {
    id,
    name,
    type,
    class: 'input',
    value: value ?? '',
    placeholder,
    autocomplete,
    maxlength,
    min,
    max,
    step,
    inputmode,
    readOnly,
    required,
  });

  const { wrapper, errorNode } = wrap({ id, name, label, hint, required, control, fullWidth });
  return new Field({
    name, wrapper, control, errorNode,
    hintId: hint ? `${id}-hint` : null,
    read: () => control.value.trim(),
  });
}

export function textareaField({ name, label, value = '', hint, required = false, rows = 3, maxlength, fullWidth = true }) {
  const id = nextId(name);
  const control = el('textarea', { id, name, class: 'textarea', rows, maxlength, required });
  control.value = value ?? '';

  const { wrapper, errorNode } = wrap({ id, name, label, hint, required, control, fullWidth });
  return new Field({
    name, wrapper, control, errorNode,
    hintId: hint ? `${id}-hint` : null,
    read: () => control.value.trim(),
  });
}

/**
 * Select control.
 *
 * @param {{value: string, label: string}[]} options
 * @param {string} [placeholder] renders a disabled first option, for a required
 *        select that must start with nothing chosen rather than silently
 *        defaulting to whatever happens to be first
 */
export function selectField({
  name, label, options, value = '', placeholder, hint, required = false, fullWidth = false, disabled = false,
}) {
  const id = nextId(name);
  const control = el('select', { id, name, class: 'select', required, disabled });

  if (placeholder) {
    control.append(el('option', { value: '', text: placeholder, disabled: required, selected: !value }));
  }
  for (const option of options) {
    control.append(el('option', {
      value: option.value,
      text: option.label,
      selected: String(option.value) === String(value),
    }));
  }

  const { wrapper, errorNode } = wrap({ id, name, label, hint, required, control, fullWidth });
  return new Field({
    name, wrapper, control, errorNode,
    hintId: hint ? `${id}-hint` : null,
    read: () => control.value,
  });
}

/**
 * Password input with a reveal toggle and, optionally, a strength meter.
 *
 * The reveal toggle is there because a hidden field with a 10-character minimum
 * and three character-class rules is a typo trap; letting people check what they
 * typed prevents more failed sign-ins than it risks.
 */
export function passwordField({
  name, label, hint, required = true, autocomplete = 'current-password', withStrength = false,
}) {
  const id = nextId(name);
  const control = el('input', {
    id, name, type: 'password', class: 'input', autocomplete, required,
    maxlength: 200,
  });

  const toggle = el('button', {
    type: 'button',
    class: 'input-affix-action',
    'aria-label': 'Show password',
    onClick: () => {
      const revealed = control.type === 'text';
      control.type = revealed ? 'password' : 'text';
      toggle.textContent = revealed ? 'Show' : 'Hide';
      toggle.setAttribute('aria-label', revealed ? 'Show password' : 'Hide password');
      focus(control);
    },
  }, 'Show');

  const affix = el('div', { class: 'input-affix' }, control, toggle);

  let meter = null;
  if (withStrength) {
    const fill = el('div', { class: 'strength-fill' });
    const labelNode = el('span', { class: 'strength-label' });
    meter = el('div', { class: 'strength' },
      el('div', { class: 'strength-track' }, fill),
      labelNode);

    control.addEventListener('input', () => {
      const { score, label: text } = passwordStrength(control.value);
      // Width and colour are set as custom properties through CSSOM. Inline
      // style attributes are blocked by the CSP; CSSOM assignment is not.
      fill.style.setProperty('--strength-width', `${(score / 4) * 100}%`);
      fill.style.setProperty('--strength-color', strengthColour(score));
      labelNode.textContent = text;
    });
  }

  const control_group = meter
    ? el('div', { class: 'stack-sm' }, affix, meter)
    : affix;

  const { wrapper, errorNode } = wrap({
    id, name, label, hint, required, control: control_group, fullWidth: false,
  });

  // wrap() attached aria-describedby to the group wrapper; move it to the input.
  control_group.removeAttribute('aria-describedby');
  if (hint) {
    control.setAttribute('aria-describedby', `${id}-hint`);
  }

  return new Field({
    name, wrapper, control, errorNode,
    hintId: hint ? `${id}-hint` : null,
    read: () => control.value,
  });
}

function strengthColour(score) {
  if (score <= 1) {
    return 'var(--danger)';
  }
  if (score === 2) {
    return 'var(--warning)';
  }
  return 'var(--success)';
}

/**
 * Owns a set of fields and applies error maps to them.
 *
 * @param {Field[]} fields
 */
export class FormGroup {
  constructor(fields) {
    this.fields = new Map(fields.map((field) => [field.name, field]));
  }

  field(name) {
    return this.fields.get(name);
  }

  /** Current values, keyed by field name. */
  values() {
    const result = {};
    for (const [name, field] of this.fields) {
      result[name] = field.value;
    }
    return result;
  }

  /**
   * Applies an error map, focusing the first offending field.
   *
   * @param {Object<string,string>} errors field name to message
   * @returns {string[]} messages for fields not present in this form - the
   *          caller shows these as a form-level alert so a server error keyed to
   *          an unknown field is never swallowed silently
   */
  applyErrors(errors) {
    this.clearErrors();
    const orphans = [];
    let firstInvalid = null;

    for (const [name, message] of Object.entries(errors ?? {})) {
      const field = this.fields.get(name);
      if (!field) {
        orphans.push(message);
        continue;
      }
      field.setError(message);
      firstInvalid ??= field;
    }

    if (firstInvalid) {
      focus(firstInvalid.control);
    }
    return orphans;
  }

  clearErrors() {
    for (const field of this.fields.values()) {
      field.clearError();
    }
  }

  setDisabled(value) {
    for (const field of this.fields.values()) {
      field.disabled = value;
    }
  }
}

/**
 * Form-level alert banner, for failures that belong to no single field -
 * "email already registered", a conflict, a network error.
 */
export function formAlert() {
  const message = el('div');
  const node = el('div', { class: 'alert alert-danger hidden' },
    el('span', { class: 'alert-icon', 'aria-hidden': 'true' }, '!'),
    message);

  return {
    node,
    show(text) {
      message.textContent = text;
      node.classList.remove('hidden');
    },
    hide() {
      node.classList.add('hidden');
      message.textContent = '';
    },
  };
}

/** Puts a button into its loading state and back, returning a restore function. */
export function busy(button, isBusy) {
  button.classList.toggle('is-loading', isBusy);
  button.disabled = isBusy;
}

/** Small labelled row used inside read-only detail sections. */
export function detailItem(label, value, { locked = false, lockHint = 'Set by admin' } = {}) {
  const isEmpty = value === null || value === undefined || value === '' || value === '—';
  return el('div', { class: 'detail-item' },
    el('span', { class: 'detail-label', text: label }),
    el('span', { class: ['detail-value', isEmpty && 'is-empty', locked && 'is-locked'] },
      el('span', { text: isEmpty ? 'Not provided' : String(value) }),
      locked ? el('span', { class: 'lock-hint', text: lockHint }) : null));
}
