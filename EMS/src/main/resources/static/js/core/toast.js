/**
 * Transient notifications.
 *
 * The stack is an `aria-live="polite"` region, so a screen reader announces each
 * toast at the next natural pause instead of interrupting. Errors are given a
 * longer life than successes - "saved" is confirmable at a glance, whereas a
 * failure message has to be read and understood.
 */

import { el, clear } from './dom.js';

const DURATIONS = {
  success: 3600,
  info: 4200,
  warning: 6000,
  error: 7200,
};

/** Beyond this the oldest is dropped: a wall of toasts hides the app behind it. */
const MAX_VISIBLE = 4;

let stack = null;

function container() {
  if (stack?.isConnected) {
    return stack;
  }
  stack = el('div', {
    class: 'toast-stack',
    role: 'status',
    'aria-live': 'polite',
    'aria-atomic': 'false',
  });
  document.body.append(stack);
  return stack;
}

/**
 * @param {object} options
 * @param {'success'|'error'|'warning'|'info'} [options.variant='info']
 * @param {string} [options.title]
 * @param {string} options.message
 * @param {number} [options.duration] overrides the per-variant default
 */
export function toast({ variant = 'info', title, message, duration } = {}) {
  const root = container();

  while (root.children.length >= MAX_VISIBLE) {
    root.firstElementChild.remove();
  }

  const node = el('div', { class: ['toast', `toast-${variant}`] },
    el('div', { class: 'toast-body' },
      title ? el('div', { class: 'toast-title', text: title }) : null,
      el('div', { class: 'toast-message', text: message })),
    el('button', {
      type: 'button',
      class: 'toast-close',
      'aria-label': 'Dismiss notification',
      onClick: () => dismiss(node),
    }, '×'));

  root.append(node);

  const life = duration ?? DURATIONS[variant] ?? DURATIONS.info;
  const timer = window.setTimeout(() => dismiss(node), life);

  // Hovering pauses removal, so a message cannot vanish while being read.
  node.addEventListener('mouseenter', () => window.clearTimeout(timer));
  node.addEventListener('mouseleave', () => window.setTimeout(() => dismiss(node), 1800));

  return node;
}

function dismiss(node) {
  if (!node.isConnected || node.classList.contains('is-leaving')) {
    return;
  }
  node.classList.add('is-leaving');
  // Falls back to a timer in case the animation never fires - with reduced
  // motion the duration is ~0 and the event may be missed.
  node.addEventListener('animationend', () => node.remove(), { once: true });
  window.setTimeout(() => node.remove(), 400);
}

export const notify = {
  success: (message, title) => toast({ variant: 'success', message, title }),
  error: (message, title) => toast({ variant: 'error', message, title }),
  warning: (message, title) => toast({ variant: 'warning', message, title }),
  info: (message, title) => toast({ variant: 'info', message, title }),
};

/**
 * Reports a failed request.
 *
 * Validation failures are deliberately not toasted: their messages belong beside
 * the inputs they describe, and a toast would duplicate what the form already
 * shows. Callers annotate the form and pass the error here only if they cannot.
 */
export function notifyError(error, fallback = 'Something went wrong.') {
  const message = error?.message || fallback;
  notify.error(message);
}

export function clearToasts() {
  if (stack) {
    clear(stack);
  }
}
