/**
 * Sign-in page.
 *
 * The one screen where a 401 is an expected answer rather than a session
 * problem, so it opts out of the API client's automatic redirect and renders the
 * server's message instead. Status refusals (pending, declined, deactivated)
 * arrive as 403 with a distinct code and are shown as a coloured notice rather
 * than a red error - "waiting for approval" is information, not a failure.
 */

import { api } from './core/api.js';
import { el, render, focus } from './core/dom.js';
import { FormGroup, textField, passwordField, formAlert, busy } from './core/forms.js';
import { createThemeToggle } from './core/theme.js';
import { required, email as emailRule, validateAll } from './core/validate.js';

/** Codes that mean "correct password, but the account cannot sign in yet". */
const STATUS_CODES = {
  ACCOUNT_PENDING: 'alert-warning',
  ACCOUNT_REJECTED: 'alert-danger',
  ACCOUNT_INACTIVE: 'alert-warning',
};

document.getElementById('theme-slot').append(createThemeToggle());

const emailField = textField({
  name: 'email',
  label: 'Email',
  type: 'email',
  placeholder: 'you@company.com',
  autocomplete: 'username',
  maxlength: 160,
  required: true,
  fullWidth: true,
});

const passwordControl = passwordField({
  name: 'password',
  label: 'Password',
  autocomplete: 'current-password',
  required: true,
});

const form = new FormGroup([emailField, passwordControl]);
const alertBanner = formAlert();

/** Status notices use their own element so they can be styled distinctly. */
const notice = el('div', { class: 'alert hidden', role: 'status' });

function showNotice(code, message) {
  notice.className = `alert ${STATUS_CODES[code] ?? 'alert-info'}`;
  render(notice,
    el('span', { class: 'alert-icon', 'aria-hidden': 'true' }, code === 'ACCOUNT_REJECTED' ? '!' : 'i'),
    el('div', { text: message }));
}

function hideNotice() {
  notice.className = 'alert hidden';
}

const submitButton = el('button', { type: 'submit', class: 'btn btn-primary btn-lg btn-block' }, 'Sign in');

const formElement = el('form', {
  class: 'auth-form',
  novalidate: true,
  onSubmit: onSubmit,
},
  alertBanner.node,
  notice,
  emailField.wrapper,
  passwordControl.wrapper,
  submitButton);

render(document.getElementById('login-root'), formElement);
focus(emailField.control);

/**
 * Where to go after signing in.
 *
 * `?next=` is read from the URL, but only relative paths beginning with a single
 * `/` are honoured - an absolute or protocol-relative URL here would turn the
 * sign-in page into an open redirect that phishing links could point at.
 */
function nextTarget() {
  const requested = new URLSearchParams(window.location.search).get('next');
  if (requested && /^\/(?!\/)/.test(requested)) {
    return requested;
  }
  return '/app.html';
}

async function onSubmit(event) {
  event.preventDefault();
  alertBanner.hide();
  hideNotice();

  const values = form.values();
  const errors = validateAll({
    email: [() => required(values.email, 'Enter your email address.'), () => emailRule(values.email)],
    password: [() => required(values.password, 'Enter your password.')],
  });

  if (Object.keys(errors).length > 0) {
    form.applyErrors(errors);
    return;
  }

  busy(submitButton, true);
  form.setDisabled(true);

  try {
    await api.signIn({ email: values.email, password: values.password });
    window.location.replace(nextTarget());
  } catch (error) {
    if (error.isValidation) {
      const orphans = form.applyErrors(error.fieldErrors);
      if (orphans.length) {
        alertBanner.show(orphans[0]);
      }
    } else if (STATUS_CODES[error.code]) {
      showNotice(error.code, error.message);
    } else {
      alertBanner.show(error.message);
      // Clear only the password: making someone retype their address after a
      // typo in the password is needless friction.
      passwordControl.value = '';
      focus(passwordControl.control);
    }
  } finally {
    busy(submitButton, false);
    form.setDisabled(false);
  }
}
