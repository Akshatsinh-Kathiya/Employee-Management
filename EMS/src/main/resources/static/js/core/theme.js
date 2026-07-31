/**
 * Light/dark theme switching.
 *
 * Three states, not two: `light`, `dark`, and *unset*. Unset is the default and
 * means "follow the operating system" - the CSS handles it with a
 * `prefers-color-scheme` block that only applies when `data-theme` is absent. So
 * a user who has never touched the toggle tracks their OS automatically, and one
 * who has chosen explicitly keeps that choice across visits.
 */

import { el } from './dom.js';
import { icon } from './icons.js';

const STORAGE_KEY = 'ems.theme';
const ROOT = document.documentElement;

/** Reads the stored preference, ignoring anything unrecognised. */
function storedTheme() {
  try {
    const value = localStorage.getItem(STORAGE_KEY);
    return value === 'light' || value === 'dark' ? value : null;
  } catch {
    // Private browsing, or storage disabled. Following the OS is a perfectly
    // good fallback, so this is not worth surfacing.
    return null;
  }
}

/** The theme actually in effect, resolving "unset" against the OS setting. */
export function effectiveTheme() {
  const stored = storedTheme();
  if (stored) {
    return stored;
  }
  return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
}

/**
 * Applies the stored preference to the document.
 *
 * Called from an inline-free module in `<head>` on every page so the correct
 * theme is set before first paint. Deferring it to after load would show a white
 * flash to dark-mode users on every navigation.
 */
export function applyStoredTheme() {
  const stored = storedTheme();
  if (stored) {
    ROOT.setAttribute('data-theme', stored);
  } else {
    ROOT.removeAttribute('data-theme');
  }
}

function setTheme(theme) {
  ROOT.setAttribute('data-theme', theme);
  try {
    localStorage.setItem(STORAGE_KEY, theme);
  } catch {
    // Preference will not persist, but the current session still switches.
  }
  window.dispatchEvent(new CustomEvent('ems:themechange', { detail: { theme } }));
}

export function toggleTheme() {
  setTheme(effectiveTheme() === 'dark' ? 'light' : 'dark');
}

/**
 * Builds the toggle button and keeps its icon and label in sync.
 *
 * The icon shows the theme you would switch *to*, which is the convention people
 * already read correctly from macOS and iOS.
 */
export function createThemeToggle() {
  const button = el('button', {
    type: 'button',
    class: 'theme-toggle',
    onClick: toggleTheme,
  });

  function paint() {
    const next = effectiveTheme() === 'dark' ? 'light' : 'dark';
    const label = next === 'dark' ? 'Switch to dark appearance' : 'Switch to light appearance';
    button.replaceChildren(icon(next === 'dark' ? 'moon' : 'sun', { size: 16 }));
    button.setAttribute('aria-label', label);
    button.setAttribute('title', label);
  }

  paint();
  window.addEventListener('ems:themechange', paint);

  // Keeps the icon correct when the OS flips while the page is open and the user
  // has not made an explicit choice.
  window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', () => {
    if (!storedTheme()) {
      paint();
    }
  });

  return button;
}
