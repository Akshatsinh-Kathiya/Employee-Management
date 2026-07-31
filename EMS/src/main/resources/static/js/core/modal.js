/**
 * Modal dialogs.
 *
 * Implemented directly rather than with `<dialog>` because the built-in element's
 * `::backdrop` cannot be blurred consistently across browsers and its default
 * focus behaviour is awkward to override. What `<dialog>` gives for free is
 * reimplemented deliberately here: focus is trapped inside, Escape closes,
 * clicking the backdrop closes, focus returns to whatever opened the dialog, and
 * the page behind is locked from scrolling.
 */

import { el, trapFocus, focus, qs } from './dom.js';

let openCount = 0;

/**
 * Opens a dialog.
 *
 * @param {object} options
 * @param {string} options.title
 * @param {string} [options.description]
 * @param {Node|Node[]} [options.body]
 * @param {string} [options.confirmLabel='Confirm']
 * @param {string} [options.cancelLabel='Cancel']
 * @param {string} [options.confirmVariant='btn-primary']
 * @param {boolean} [options.wide=false]
 * @param {boolean} [options.dismissible=true]
 * @param {() => (boolean|Promise<boolean>)} [options.onConfirm]
 *        Return false (or throw) to keep the dialog open - which is how a form
 *        inside a dialog reports a validation failure without losing what the
 *        user typed.
 * @returns {{close: () => void, element: HTMLElement}}
 */
export function openModal({
  title,
  description,
  body,
  confirmLabel = 'Confirm',
  cancelLabel = 'Cancel',
  confirmVariant = 'btn-primary',
  wide = false,
  dismissible = true,
  onConfirm,
  onCancel,
} = {}) {
  const previouslyFocused = document.activeElement;
  const titleId = `modal-title-${openCount + 1}`;
  const descriptionId = description ? `modal-desc-${openCount + 1}` : null;

  const confirmButton = el('button', {
    type: 'button',
    class: ['btn', confirmVariant],
    onClick: () => runConfirm(),
  }, confirmLabel);

  const cancelButton = el('button', {
    type: 'button',
    class: 'btn btn-secondary',
    onClick: () => close({ cancelled: true }),
  }, cancelLabel);

  const dialog = el('div', {
    class: ['modal', wide && 'modal-wide'],
    role: 'dialog',
    'aria-modal': 'true',
    'aria-labelledby': titleId,
    ...(descriptionId ? { 'aria-describedby': descriptionId } : {}),
  },
    el('div', { class: 'modal-header' },
      el('h2', { class: 'modal-title', id: titleId, text: title }),
      description ? el('p', { class: 'modal-description', id: descriptionId, text: description }) : null),
    body ? el('div', { class: 'modal-body' }, body) : null,
    el('div', { class: 'modal-footer' }, cancelButton, onConfirm ? confirmButton : null));

  const backdrop = el('div', {
    class: 'modal-backdrop',
    onClick: (event) => {
      // Only a click on the backdrop itself, not one that started inside the
      // dialog and drifted out during a text selection.
      if (event.target === backdrop && dismissible) {
        close({ cancelled: true });
      }
    },
  }, dialog);

  function onKeydown(event) {
    if (event.key === 'Escape' && dismissible) {
      event.preventDefault();
      close({ cancelled: true });
    }
  }

  async function runConfirm() {
    if (!onConfirm) {
      close({});
      return;
    }
    confirmButton.classList.add('is-loading');
    confirmButton.disabled = true;
    cancelButton.disabled = true;
    try {
      const result = await onConfirm();
      if (result !== false) {
        close({});
      }
    } catch {
      // The handler is responsible for telling the user what failed; the dialog
      // simply stays open with their input intact.
    } finally {
      confirmButton.classList.remove('is-loading');
      confirmButton.disabled = false;
      cancelButton.disabled = false;
    }
  }

  let releaseTrap = null;

  function close({ cancelled = false } = {}) {
    if (!backdrop.isConnected) {
      return;
    }
    releaseTrap?.();
    document.removeEventListener('keydown', onKeydown);
    backdrop.remove();

    openCount -= 1;
    if (openCount === 0) {
      document.body.style.removeProperty('overflow');
    }

    // Returning focus is what keeps keyboard navigation coherent: without it,
    // focus resets to the top of the document after every dialog.
    focus(previouslyFocused);
    if (cancelled) {
      onCancel?.();
    }
  }

  document.body.append(backdrop);
  openCount += 1;
  // Locks background scroll. Set through CSSOM, which the CSP permits, rather
  // than an inline style attribute, which it does not.
  document.body.style.setProperty('overflow', 'hidden');

  document.addEventListener('keydown', onKeydown);
  releaseTrap = trapFocus(dialog);

  // Focus the first input if the dialog contains a form, otherwise the primary
  // action - so a confirmation is one Enter away and a form is ready to type in.
  const firstField = qs('input, select, textarea', dialog);
  focus(firstField ?? (onConfirm ? confirmButton : cancelButton), { select: !!firstField });

  return { close, element: dialog };
}

/**
 * Yes/no confirmation. Resolves true only if confirmed.
 *
 * Used for every destructive action; `danger: true` switches the confirm button
 * to the solid red variant reserved for irreversible operations.
 */
export function confirmDialog({
  title,
  description,
  confirmLabel = 'Confirm',
  cancelLabel = 'Cancel',
  danger = false,
} = {}) {
  return new Promise((resolve) => {
    let settled = false;
    const finish = (value) => {
      if (!settled) {
        settled = true;
        resolve(value);
      }
    };

    openModal({
      title,
      description,
      confirmLabel,
      cancelLabel,
      confirmVariant: danger ? 'btn-danger-solid' : 'btn-primary',
      onConfirm: () => {
        finish(true);
        return true;
      },
      onCancel: () => finish(false),
    });
  });
}
