/**
 * The employee's own profile.
 *
 * Two halves, matching the API's shape and the permission rule behind it: the
 * personal section is an editable form, the professional section is read-only
 * with each field visibly marked as admin-owned. That is a deliberate choice over
 * simply hiding the professional fields - people need to see their department,
 * designation, salary and start date; what they must not do is change them.
 */

import { api } from '../core/api.js';
import { el, render } from '../core/dom.js';
import { icon } from '../core/icons.js';
import { notify } from '../core/toast.js';
import {
  FormGroup, textField, selectField, formAlert, busy, detailItem,
} from '../core/forms.js';
import {
  formatDate, formatDateTime, formatCurrency, roleLabel, statusLabel, GENDER_OPTIONS, orEmpty,
} from '../core/format.js';
import { setUser, currentUser } from '../core/store.js';
import {
  required, phone as phoneRule, pastDate, maxLength, validateAll,
} from '../core/validate.js';
import {
  pageHead, card, statusBadge, roleBadge, avatar, textSkeleton, loadingRegion, inlineAlert,
} from './shared.js';

export async function profileView() {
  const container = el('div', { class: 'view' });

  render(container,
    pageHead({ title: 'Your profile' }),
    loadingRegion('Loading your profile'),
    card({ padded: true, body: textSkeleton(6) }));

  async function reload() {
    try {
      const profile = await api.myProfile();
      render(container, ...renderProfile(profile, reload));
    } catch (error) {
      render(container,
        pageHead({ title: 'Your profile' }),
        inlineAlert({ variant: 'danger', title: 'Could not load your profile', message: error.message }));
    }
  }

  await reload();
  return container;
}

function renderProfile(profile, reload) {
  return [
    pageHead({
      title: 'Your profile',
      subtitle: 'Keep your personal details up to date. Your professional record is maintained by an administrator.',
      actions: [el('a', { class: 'btn btn-secondary', href: '#/security' },
        icon('lock', { size: 15 }), 'Password & security')],
    }),
    hero(profile),
    personalForm(profile, reload),
    professionalSection(profile),
  ];
}

function hero(profile) {
  return el('section', { class: 'card' },
    el('div', { class: 'profile-hero' },
      avatar(profile.personal.initials, { size: 'lg' }),
      el('div', { class: 'profile-hero-text' },
        el('h2', { class: 'profile-hero-name', text: profile.personal.fullName }),
        el('div', { class: 'profile-hero-meta' },
          statusBadge(profile.status),
          roleBadge(profile.role),
          el('span', { class: 'meta-divider', 'aria-hidden': 'true' }),
          el('span', { class: 'mono', text: profile.employeeId ?? 'No employee ID yet' }),
          el('span', { class: 'meta-divider', 'aria-hidden': 'true' }),
          el('span', { text: profile.email })))));
}

// -------------------------------------------------------------- personal form

function personalForm(profile, reload) {
  const personal = profile.personal;
  const address = personal.address ?? {};

  const firstName = textField({
    name: 'firstName', label: 'First name', value: personal.firstName, required: true,
    maxlength: 60, autocomplete: 'given-name',
  });
  const lastName = textField({
    name: 'lastName', label: 'Last name', value: personal.lastName, required: true,
    maxlength: 60, autocomplete: 'family-name',
  });
  const phone = textField({
    name: 'phone', label: 'Phone', type: 'tel', value: personal.phone ?? '',
    maxlength: 30, autocomplete: 'tel', inputmode: 'tel',
  });
  const dateOfBirth = textField({
    name: 'dateOfBirth', label: 'Date of birth', type: 'date', value: personal.dateOfBirth ?? '',
    autocomplete: 'bday',
  });
  const gender = selectField({
    name: 'gender', label: 'Gender', options: GENDER_OPTIONS, value: personal.gender ?? '',
    placeholder: 'Prefer not to say',
  });

  const line1 = textField({
    name: 'line1', label: 'Address', value: address.line1 ?? '', maxlength: 120,
    placeholder: 'Street address', autocomplete: 'address-line1', fullWidth: true,
  });
  const line2 = textField({
    name: 'line2', label: 'Address line 2', value: address.line2 ?? '', maxlength: 120,
    autocomplete: 'address-line2', fullWidth: true,
  });
  const city = textField({ name: 'city', label: 'City', value: address.city ?? '', maxlength: 80, autocomplete: 'address-level2' });
  const state = textField({ name: 'state', label: 'State or region', value: address.state ?? '', maxlength: 80, autocomplete: 'address-level1' });
  const postalCode = textField({ name: 'postalCode', label: 'Postal code', value: address.postalCode ?? '', maxlength: 20, autocomplete: 'postal-code' });
  const country = textField({ name: 'country', label: 'Country', value: address.country ?? '', maxlength: 80, autocomplete: 'country-name' });

  const form = new FormGroup([
    firstName, lastName, phone, dateOfBirth, gender,
    line1, line2, city, state, postalCode, country,
  ]);
  const alertBanner = formAlert();

  const saveButton = el('button', { type: 'submit', class: 'btn btn-primary' }, 'Save changes');
  const resetButton = el('button', {
    type: 'button', class: 'btn btn-ghost',
    onClick: () => reload(),
  }, 'Discard');

  const formElement = el('form', { novalidate: true, onSubmit },
    el('div', { class: 'card-body stack' },
      alertBanner.node,
      el('div', { class: 'form-grid' },
        firstName.wrapper, lastName.wrapper, phone.wrapper, dateOfBirth.wrapper, gender.wrapper),
      el('div', { class: 'stack-sm' },
        el('p', { class: 'overline', text: 'Address' }),
        el('div', { class: 'form-grid' },
          line1.wrapper, line2.wrapper, city.wrapper, state.wrapper, postalCode.wrapper, country.wrapper))),
    el('div', { class: 'card-footer' }, resetButton, saveButton));

  async function onSubmit(event) {
    event.preventDefault();
    alertBanner.hide();

    const values = form.values();
    const errors = validateAll({
      firstName: [() => required(values.firstName, 'Enter your first name.'), () => maxLength(values.firstName, 60)],
      lastName: [() => required(values.lastName, 'Enter your last name.'), () => maxLength(values.lastName, 60)],
      phone: [() => phoneRule(values.phone)],
      dateOfBirth: [() => pastDate(values.dateOfBirth, 'Your date of birth must be in the past.')],
    });

    if (Object.keys(errors).length > 0) {
      form.applyErrors(errors);
      return;
    }

    busy(saveButton, true);
    form.setDisabled(true);

    try {
      const updated = await api.updateMyPersonalDetails({
        firstName: values.firstName,
        lastName: values.lastName,
        phone: values.phone || null,
        dateOfBirth: values.dateOfBirth || null,
        gender: values.gender || null,
        address: {
          line1: values.line1 || null,
          line2: values.line2 || null,
          city: values.city || null,
          state: values.state || null,
          postalCode: values.postalCode || null,
          country: values.country || null,
        },
      });

      // The name is shown in the sidebar and topbar, so the cached principal is
      // refreshed rather than left showing the old one until the next reload.
      const user = currentUser();
      if (user) {
        setUser({
          ...user,
          fullName: updated.personal.fullName,
          initials: updated.personal.initials,
        });
        window.dispatchEvent(new CustomEvent('ems:userchange'));
      }

      notify.success('Your details have been saved.');
      reload();
    } catch (error) {
      if (error.isValidation) {
        const orphans = form.applyErrors(mapServerFields(error.fieldErrors));
        if (orphans.length) {
          alertBanner.show(orphans[0]);
        }
      } else {
        alertBanner.show(error.message);
      }
    } finally {
      busy(saveButton, false);
      form.setDisabled(false);
    }
  }

  return card({
    title: 'Personal details',
    hint: 'These are yours to change at any time.',
    body: formElement,
  });
}

/** `address.city` from the server maps onto the `city` field in this form. */
function mapServerFields(fieldErrors) {
  const mapped = {};
  for (const [field, message] of Object.entries(fieldErrors ?? {})) {
    mapped[field.startsWith('address.') ? field.slice('address.'.length) : field] = message;
  }
  return mapped;
}

// ------------------------------------------------------------- professional

/**
 * Read-only professional record.
 *
 * Every row carries a "Set by admin" marker. Without it the section looks like a
 * form somebody forgot to make editable, and people go looking for the edit
 * button; with it, the boundary is stated rather than implied.
 */
function professionalSection(profile) {
  const professional = profile.professional;

  return card({
    title: 'Professional details',
    hint: 'Maintained by an administrator. Contact them if anything here is wrong.',
    padded: true,
    body: el('div', { class: 'stack' },
      el('div', { class: 'detail-grid' },
        detailItem('Employee ID', profile.employeeId ?? 'Issued on approval', { locked: true, lockHint: 'Immutable' }),
        detailItem('Email', profile.email, { locked: true, lockHint: 'Immutable' }),
        detailItem('Department', orEmpty(professional.departmentName), { locked: true }),
        detailItem('Designation', orEmpty(professional.designation), { locked: true }),
        detailItem('Annual salary', formatCurrency(professional.salary), { locked: true }),
        detailItem('Joining date', formatDate(professional.joiningDate), { locked: true }),
        detailItem('Role', roleLabel(profile.role), { locked: true }),
        detailItem('Status', statusLabel(profile.status), { locked: true })),

      el('div', { class: 'detail-grid' },
        detailItem('Registered', formatDateTime(profile.registeredAt)),
        detailItem('Last sign-in', profile.lastLoginAt ? formatDateTime(profile.lastLoginAt) : 'This is your first'),
        detailItem('Password last changed', formatDateTime(profile.passwordChangedAt)),
        profile.review?.reviewedByName
          ? detailItem('Approved by', `${profile.review.reviewedByName} · ${formatDate(profile.review.reviewedAt)}`)
          : null)),
  });
}
