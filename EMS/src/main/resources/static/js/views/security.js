/**
 * Password and security page.
 *
 * On success every session is invalidated server-side, so this view signs the
 * user out and returns them to the sign-in screen. That is announced *before*
 * they submit - a form that silently logs you out is alarming, one that warns you
 * first is simply doing the safe thing.
 */

import { api } from '../core/api.js';
import { el, render } from '../core/dom.js';
import { icon } from '../core/icons.js';
import { notify } from '../core/toast.js';
import { FormGroup, passwordField, formAlert, busy } from '../core/forms.js';
import { formatDateTime } from '../core/format.js';
import { PASSWORD_MIN, required, password as passwordRule, matches, validateAll } from '../core/validate.js';
import { pageHead, card, inlineAlert, textSkeleton, loadingRegion } from './shared.js';

export async function securityView() {
  const container = el('div', { class: 'view' });

  render(container,
    pageHead({ title: 'Password & security' }),
    loadingRegion('Loading'),
    card({ padded: true, body: textSkeleton(4) }));

  let profile = null;
  try {
    profile = await api.myProfile();
  } catch {
    // The form works without it; only the "last changed" line needs the profile.
  }

  render(container,
    pageHead({
      title: 'Password & security',
      subtitle: 'Change the password you use to sign in.',
      back: { href: '#/profile', label: 'Your profile' },
    }),
    passwordCard(),
    infoCard(profile));

  return container;
}

function passwordCard() {
  const currentPassword = passwordField({
    name: 'currentPassword', label: 'Current password', autocomplete: 'current-password', required: true,
  });
  const newPassword = passwordField({
    name: 'newPassword', label: 'New password', autocomplete: 'new-password', required: true,
    withStrength: true,
    hint: `At least ${PASSWORD_MIN} characters, with an uppercase letter, a lowercase letter and a number.`,
  });
  const confirmPassword = passwordField({
    name: 'confirmPassword', label: 'Confirm new password', autocomplete: 'new-password', required: true,
  });

  const form = new FormGroup([currentPassword, newPassword, confirmPassword]);
  const alertBanner = formAlert();

  const saveButton = el('button', { type: 'submit', class: 'btn btn-primary' },
    icon('lock', { size: 15 }), 'Change password');

  const formElement = el('form', { novalidate: true, onSubmit },
    el('div', { class: 'card-body stack' },
      alertBanner.node,
      inlineAlert({
        variant: 'info',
        message: 'Changing your password signs you out of this session. You will be asked to sign in again '
          + 'with the new password.',
      }),
      el('div', { class: 'form-grid form-grid-1' },
        currentPassword.wrapper, newPassword.wrapper, confirmPassword.wrapper)),
    el('div', { class: 'card-footer' }, saveButton));

  async function onSubmit(event) {
    event.preventDefault();
    alertBanner.hide();

    const values = form.values();
    const errors = validateAll({
      currentPassword: [() => required(values.currentPassword, 'Enter your current password.')],
      newPassword: [
        () => required(values.newPassword, 'Choose a new password.'),
        () => passwordRule(values.newPassword),
        () => (values.newPassword && values.newPassword === values.currentPassword
          ? 'Choose a password different from your current one.'
          : null),
      ],
      confirmPassword: [
        () => required(values.confirmPassword, 'Re-enter your new password.'),
        () => matches(values.newPassword, values.confirmPassword),
      ],
    });

    if (Object.keys(errors).length > 0) {
      form.applyErrors(errors);
      return;
    }

    busy(saveButton, true);
    form.setDisabled(true);

    try {
      await api.changeMyPassword({
        currentPassword: values.currentPassword,
        newPassword: values.newPassword,
        confirmPassword: values.confirmPassword,
      });

      notify.success('Your password has been changed. Signing you out…');

      // Ends the session deliberately rather than leaving one authenticated with
      // a credential that no longer exists.
      try {
        await api.signOut();
      } catch {
        // Even if the call fails the password is already changed; the redirect
        // below still gets the user to a clean sign-in.
      }
      window.setTimeout(() => window.location.replace('/login.html'), 900);
    } catch (error) {
      if (error.code === 'WRONG_CURRENT_PASSWORD') {
        currentPassword.setError('That is not your current password.');
        currentPassword.value = '';
        currentPassword.control.focus();
      } else if (error.code === 'PASSWORD_REUSED') {
        newPassword.setError('Choose a password you have not used for this account before.');
      } else if (error.isValidation) {
        const orphans = form.applyErrors(error.fieldErrors);
        if (orphans.length) {
          alertBanner.show(orphans[0]);
        }
      } else {
        alertBanner.show(error.message);
      }
      busy(saveButton, false);
      form.setDisabled(false);
    }
  }

  return card({
    title: 'Change password',
    body: formElement,
  });
}

function infoCard(profile) {
  return card({
    title: 'Good practice',
    padded: true,
    body: el('div', { class: 'stack' },
      profile?.passwordChangedAt
        ? el('p', { class: 'text-sm text-secondary' },
          'Your password was last changed on ',
          el('strong', { text: formatDateTime(profile.passwordChangedAt) }),
          '.')
        : null,
      el('ul', { class: 'stack-sm text-sm text-secondary' },
        el('li', { text: '• Use a long passphrase rather than a short complicated one — length is what makes a password hard to break.' }),
        el('li', { text: '• Never reuse the password from another service here.' }),
        el('li', { text: '• A password manager is the easiest way to keep a unique password per account.' }),
        el('li', { text: '• If you think someone else knows your password, change it now and tell an administrator.' }))),
  });
}
