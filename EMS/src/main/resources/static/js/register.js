/**
 * Registration page.
 *
 * Collects personal details only. Department is offered as a *preference*, and
 * the copy says so - the applicant's professional record is assigned by an
 * administrator at approval time, and implying otherwise would set up a
 * disappointment on first sign-in.
 *
 * On success the form is replaced in place by a confirmation panel rather than
 * navigating, so the back button cannot resubmit.
 */

import { api } from './core/api.js';
import { el, render, focus, svg } from './core/dom.js';
import {
  FormGroup, textField, selectField, passwordField, formAlert, busy,
} from './core/forms.js';
import { createThemeToggle } from './core/theme.js';
import { GENDER_OPTIONS } from './core/format.js';
import {
  required, email as emailRule, phone as phoneRule, pastDate, password as passwordRule,
  matches, maxLength, validateAll,
} from './core/validate.js';

document.getElementById('theme-slot').append(createThemeToggle());

const root = document.getElementById('register-root');

// --------------------------------------------------------------------- fields

const firstName = textField({
  name: 'firstName', label: 'First name', autocomplete: 'given-name', maxlength: 60, required: true,
});
const lastName = textField({
  name: 'lastName', label: 'Last name', autocomplete: 'family-name', maxlength: 60, required: true,
});
const email = textField({
  name: 'email', label: 'Email', type: 'email', autocomplete: 'username',
  placeholder: 'you@company.com', maxlength: 160, required: true, fullWidth: true,
  hint: 'This becomes your sign-in name and cannot be changed later.',
});
const password = passwordField({
  name: 'password', label: 'Password', autocomplete: 'new-password', required: true, withStrength: true,
  hint: 'At least 10 characters, with an uppercase letter, a lowercase letter and a number.',
});
const confirmPassword = passwordField({
  name: 'confirmPassword', label: 'Confirm password', autocomplete: 'new-password', required: true,
});

const phone = textField({
  name: 'phone', label: 'Phone', type: 'tel', autocomplete: 'tel', maxlength: 30, inputmode: 'tel',
  placeholder: '+91 98765 43210',
});
const dateOfBirth = textField({
  name: 'dateOfBirth', label: 'Date of birth', type: 'date', autocomplete: 'bday',
});
const gender = selectField({
  name: 'gender', label: 'Gender', options: GENDER_OPTIONS, placeholder: 'Prefer not to say',
});
const requestedDepartment = selectField({
  name: 'requestedDepartmentId', label: 'Preferred department', options: [],
  placeholder: 'No preference',
  hint: 'A preference only — your department is assigned when your registration is approved.',
});

const line1 = textField({
  name: 'line1', label: 'Address', autocomplete: 'address-line1',
  placeholder: 'Street address', maxlength: 120, fullWidth: true,
});
const line2 = textField({
  name: 'line2', label: 'Address line 2', autocomplete: 'address-line2', maxlength: 120, fullWidth: true,
});
const city = textField({ name: 'city', label: 'City', autocomplete: 'address-level2', maxlength: 80 });
const state = textField({ name: 'state', label: 'State or region', autocomplete: 'address-level1', maxlength: 80 });
const postalCode = textField({ name: 'postalCode', label: 'Postal code', autocomplete: 'postal-code', maxlength: 20 });
const country = textField({ name: 'country', label: 'Country', autocomplete: 'country-name', maxlength: 80 });

const form = new FormGroup([
  firstName, lastName, email, password, confirmPassword,
  phone, dateOfBirth, gender, requestedDepartment,
  line1, line2, city, state, postalCode, country,
]);

const alertBanner = formAlert();
const submitButton = el('button', { type: 'submit', class: 'btn btn-primary btn-lg btn-block' }, 'Create account');

// ---------------------------------------------------------------------- markup

function group(title, ...fields) {
  return el('section', { class: 'auth-group' },
    el('h3', { class: 'auth-group-title', text: title }),
    el('div', { class: 'form-grid' }, ...fields));
}

const formElement = el('form', { class: 'auth-form', novalidate: true, onSubmit },
  alertBanner.node,
  group('Your details', firstName.wrapper, lastName.wrapper, email.wrapper),
  group('Choose a password', password.wrapper, confirmPassword.wrapper),
  group('Contact', phone.wrapper, dateOfBirth.wrapper, gender.wrapper, requestedDepartment.wrapper),
  group('Address (optional)',
    line1.wrapper, line2.wrapper, city.wrapper, state.wrapper, postalCode.wrapper, country.wrapper),
  submitButton);

render(root,
  el('h2', { class: 'auth-heading', text: 'Create your account' }),
  el('p', {
    class: 'auth-sub',
    text: 'Your registration is reviewed by an administrator before you can sign in.',
  }),
  formElement,
  el('p', { class: 'auth-alt' },
    'Already registered? ',
    el('a', { href: '/login.html', text: 'Sign in' })));

focus(firstName.control);
loadDepartments();

/**
 * Populates the department preference list.
 *
 * Failure is not fatal: the field is optional, so the form stays usable with the
 * picker disabled rather than blocking registration on a cosmetic lookup.
 */
async function loadDepartments() {
  try {
    const departments = await api.publicDepartments();
    for (const department of departments) {
      requestedDepartment.control.append(el('option', { value: department.id, text: department.name }));
    }
  } catch {
    requestedDepartment.control.disabled = true;
    requestedDepartment.control.replaceChildren(
      el('option', { value: '', text: 'Department list unavailable' }));
  }
}

// -------------------------------------------------------------------- submit

async function onSubmit(event) {
  event.preventDefault();
  alertBanner.hide();

  const values = form.values();
  const errors = validateAll({
    firstName: [() => required(values.firstName, 'Enter your first name.'), () => maxLength(values.firstName, 60)],
    lastName: [() => required(values.lastName, 'Enter your last name.'), () => maxLength(values.lastName, 60)],
    email: [() => required(values.email, 'Enter your email address.'), () => emailRule(values.email)],
    password: [() => required(values.password, 'Choose a password.'), () => passwordRule(values.password)],
    confirmPassword: [
      () => required(values.confirmPassword, 'Re-enter your password.'),
      () => matches(values.password, values.confirmPassword),
    ],
    phone: [() => phoneRule(values.phone)],
    dateOfBirth: [() => pastDate(values.dateOfBirth, 'Your date of birth must be in the past.')],
  });

  if (Object.keys(errors).length > 0) {
    form.applyErrors(errors);
    return;
  }

  busy(submitButton, true);
  form.setDisabled(true);

  try {
    const result = await api.register(buildPayload(values));
    showConfirmation(result?.email ?? values.email, result?.message);
  } catch (error) {
    if (error.isValidation) {
      const orphans = form.applyErrors(mapServerFields(error.fieldErrors));
      if (orphans.length) {
        alertBanner.show(orphans[0]);
      }
    } else if (error.code === 'EMAIL_ALREADY_REGISTERED') {
      email.setError('An account already exists for this email address.');
      focus(email.control);
    } else {
      alertBanner.show(error.message);
    }
  } finally {
    busy(submitButton, false);
    form.setDisabled(false);
  }
}

/** Flattens the address fields into the nested object the API expects. */
function buildPayload(values) {
  const address = {
    line1: values.line1 || null,
    line2: values.line2 || null,
    city: values.city || null,
    state: values.state || null,
    postalCode: values.postalCode || null,
    country: values.country || null,
  };
  const hasAddress = Object.values(address).some(Boolean);

  return {
    firstName: values.firstName,
    lastName: values.lastName,
    email: values.email,
    password: values.password,
    confirmPassword: values.confirmPassword,
    phone: values.phone || null,
    dateOfBirth: values.dateOfBirth || null,
    gender: values.gender || null,
    requestedDepartmentId: values.requestedDepartmentId ? Number(values.requestedDepartmentId) : null,
    address: hasAddress ? address : null,
  };
}

/**
 * The server reports nested address problems as `address.city`; the form's field
 * is named `city`. Without this remapping those messages would be orphaned into
 * the banner instead of appearing under the input at fault.
 */
function mapServerFields(fieldErrors) {
  const mapped = {};
  for (const [field, message] of Object.entries(fieldErrors ?? {})) {
    mapped[field.startsWith('address.') ? field.slice('address.'.length) : field] = message;
  }
  return mapped;
}

function showConfirmation(registeredEmail, message) {
  const tick = svg('svg', {
    viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor',
    'stroke-width': 2.2, 'stroke-linecap': 'round', 'stroke-linejoin': 'round', 'aria-hidden': 'true',
  }, svg('path', { d: 'M5 13l4.5 4.5L19 7' }));

  render(root,
    el('div', { class: 'auth-done' },
      el('div', { class: 'auth-done-mark' }, tick),
      el('h2', { class: 'auth-done-title', text: 'Registration submitted' }),
      el('p', {
        class: 'auth-done-text',
        text: message
          ?? 'An administrator will review your registration shortly. You will be able to sign in once it is approved.',
      }),
      el('p', { class: 'text-sm text-tertiary' }, 'Registered as ', el('strong', { text: registeredEmail })),
      el('a', { class: 'btn btn-secondary', href: '/login.html' }, 'Go to sign in')));

  window.scrollTo({ top: 0, behavior: 'smooth' });
}
