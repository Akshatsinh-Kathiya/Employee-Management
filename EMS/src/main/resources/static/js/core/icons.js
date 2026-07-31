/**
 * Inline icon set.
 *
 * Icons are built as real SVG nodes from static path data held in this file, so
 * there is no sprite sheet to fetch, no icon font, and no `innerHTML`. They
 * inherit `currentColor`, which is what lets one definition work in both themes.
 *
 * All paths are drawn on a 24x24 grid with a 1.7 stroke - matched to the SF
 * Symbols weight that sits comfortably beside 13-15px text.
 */

import { svg } from './dom.js';

const PATHS = {
  dashboard: ['M4 13h6V4H4v9Z', 'M14 20h6v-9h-6v9Z', 'M4 20h6v-4H4v4Z', 'M14 8h6V4h-6v4Z'],
  people: [
    'M16 19v-1.5a3.5 3.5 0 0 0-3.5-3.5h-5A3.5 3.5 0 0 0 4 17.5V19',
    'M10 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7Z',
    'M20 19v-1.5a3.5 3.5 0 0 0-2.6-3.4',
    'M15.5 4.2a3.5 3.5 0 0 1 0 6.6',
  ],
  inbox: [
    'M20 13v5a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-5',
    'M4 13l2.2-6.4A2 2 0 0 1 8.1 5.2h7.8a2 2 0 0 1 1.9 1.4L20 13',
    'M4 13h4l1 2h6l1-2h4',
  ],
  building: [
    'M6 21V5a2 2 0 0 1 2-2h5a2 2 0 0 1 2 2v16',
    'M15 11h3a2 2 0 0 1 2 2v8',
    'M4 21h16',
    'M9 7h3', 'M9 11h3', 'M9 15h3',
  ],
  person: [
    'M19 20v-1.5a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4V20',
    'M12 11a3.6 3.6 0 1 0 0-7.2 3.6 3.6 0 0 0 0 7.2Z',
  ],
  lock: [
    'M7 11V8.5a5 5 0 0 1 10 0V11',
    'M5.8 11h12.4a1.2 1.2 0 0 1 1.2 1.2v6.6a1.2 1.2 0 0 1-1.2 1.2H5.8a1.2 1.2 0 0 1-1.2-1.2v-6.6A1.2 1.2 0 0 1 5.8 11Z',
  ],
  logout: ['M15 17l5-5-5-5', 'M20 12H9', 'M12 4H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h6'],
  menu: ['M4 7h16', 'M4 12h16', 'M4 17h16'],
  sun: [
    'M12 16.5a4.5 4.5 0 1 0 0-9 4.5 4.5 0 0 0 0 9Z',
    'M12 2.5V4', 'M12 20v1.5', 'M4.2 4.2l1.1 1.1', 'M18.7 18.7l1.1 1.1',
    'M2.5 12H4', 'M20 12h1.5', 'M4.2 19.8l1.1-1.1', 'M18.7 5.3l1.1-1.1',
  ],
  moon: ['M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5Z'],
  check: ['M5 13l4.5 4.5L19 7'],
  x: ['M6.5 6.5l11 11', 'M17.5 6.5l-11 11'],
  chevronLeft: ['M14.5 5.5 8 12l6.5 6.5'],
  chevronRight: ['M9.5 5.5 16 12l-6.5 6.5'],
  search: ['M10.5 17a6.5 6.5 0 1 0 0-13 6.5 6.5 0 0 0 0 13Z', 'M15.5 15.5 20 20'],
  edit: ['M4 20h4l10-10-4-4L4 16v4Z', 'M13.5 6.5l4 4'],
  trash: ['M4.5 7h15', 'M9 7V4.8A.8.8 0 0 1 9.8 4h4.4a.8.8 0 0 1 .8.8V7', 'M6.5 7l1 12.2a1.8 1.8 0 0 0 1.8 1.8h5.4a1.8 1.8 0 0 0 1.8-1.8L18 7'],
  power: ['M12 4v7', 'M7.1 7.1a7 7 0 1 0 9.8 0'],
  refresh: ['M20 12a8 8 0 1 1-2.6-5.9', 'M20 4v4.5h-4.5'],
  alert: ['M12 4.5 21 20H3l9-15.5Z', 'M12 10v4.2', 'M12 17.2v.1'],
  info: ['M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18Z', 'M12 11v5.5', 'M12 7.8v.1'],
  clock: ['M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18Z', 'M12 7.5V12l3.2 2'],
  wallet: ['M4 8.5A2.5 2.5 0 0 1 6.5 6H18a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H6.5A2.5 2.5 0 0 1 4 16.5v-8Z', 'M4 9.5h16', 'M16 13.5h.01'],
  briefcase: ['M4 9.5A1.5 1.5 0 0 1 5.5 8h13A1.5 1.5 0 0 1 20 9.5v8A1.5 1.5 0 0 1 18.5 19h-13A1.5 1.5 0 0 1 4 17.5v-8Z', 'M9 8V6.2A1.2 1.2 0 0 1 10.2 5h3.6A1.2 1.2 0 0 1 15 6.2V8', 'M4 13h16'],
  eye: ['M2.5 12S6 5.8 12 5.8 21.5 12 21.5 12 18 18.2 12 18.2 2.5 12 2.5 12Z', 'M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6Z'],
};

/**
 * @param {keyof typeof PATHS} name
 * @param {{size?: number, filled?: boolean, label?: string}} [options]
 *        `label` makes the icon meaningful to assistive technology; omit it for
 *        purely decorative icons, which are then hidden with `aria-hidden`.
 * @returns {SVGElement}
 */
export function icon(name, { size = 20, filled = false, label } = {}) {
  const paths = PATHS[name];
  if (!paths) {
    throw new Error(`Unknown icon: ${name}`);
  }

  const node = svg('svg', {
    viewBox: '0 0 24 24',
    width: size,
    height: size,
    fill: filled ? 'currentColor' : 'none',
    stroke: filled ? 'none' : 'currentColor',
    'stroke-width': 1.7,
    'stroke-linecap': 'round',
    'stroke-linejoin': 'round',
    ...(label ? { role: 'img', 'aria-label': label } : { 'aria-hidden': 'true', focusable: 'false' }),
  });

  for (const d of paths) {
    node.append(svg('path', { d }));
  }
  return node;
}

export const ICON_NAMES = Object.keys(PATHS);
