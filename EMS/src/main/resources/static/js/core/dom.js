/**
 * Tiny DOM builder.
 *
 * Everything on screen is constructed through `el()`. That is a security
 * decision as much as an ergonomic one: text always arrives as `textContent`,
 * so a name, e-mail, designation or rejection reason containing
 * `<script>` or `<img onerror=...>` is rendered as those literal characters and
 * can never become markup. There is no `innerHTML` anywhere in this codebase
 * that receives server data - XSS is prevented structurally rather than by
 * remembering to escape.
 */

const SVG_NS = 'http://www.w3.org/2000/svg';

/**
 * Creates an element.
 *
 * @param {string} tag
 * @param {object} [props] class/text/html-attributes/`on*` handlers/`dataset`
 * @param {...(Node|string|number|null|undefined|Array)} children
 *        Strings become text nodes; null and undefined are skipped so callers
 *        can write `cond && node` inline without guarding.
 * @returns {HTMLElement}
 */
export function el(tag, props = {}, ...children) {
  const node = document.createElement(tag);
  applyProps(node, props);
  append(node, children);
  return node;
}

/** Same as {@link el} but in the SVG namespace, which `createElement` cannot do. */
export function svg(tag, props = {}, ...children) {
  const node = document.createElementNS(SVG_NS, tag);
  applyProps(node, props, true);
  append(node, children);
  return node;
}

function applyProps(node, props, isSvg = false) {
  for (const [key, value] of Object.entries(props ?? {})) {
    if (value === null || value === undefined || value === false) {
      continue;
    }

    if (key === 'class' || key === 'className') {
      // Accepts an array so callers can build conditional class lists without
      // string concatenation and stray spaces.
      const names = Array.isArray(value) ? value.filter(Boolean) : String(value).split(/\s+/);
      node.setAttribute('class', names.filter(Boolean).join(' '));
    } else if (key === 'text') {
      node.textContent = value === true ? '' : String(value);
    } else if (key === 'dataset') {
      for (const [dataKey, dataValue] of Object.entries(value)) {
        if (dataValue !== null && dataValue !== undefined) {
          node.dataset[dataKey] = String(dataValue);
        }
      }
    } else if (key.startsWith('on') && typeof value === 'function') {
      node.addEventListener(key.slice(2).toLowerCase(), value);
    } else if (!isSvg && key in node && key !== 'list' && typeof value !== 'object') {
      // Prefer the property for form state (value, checked, disabled, selected):
      // setting the attribute alone does not update a live control.
      node[key] = value;
    } else {
      node.setAttribute(key, value === true ? '' : String(value));
    }
  }
}

function append(node, children) {
  for (const child of children.flat(Infinity)) {
    if (child === null || child === undefined || child === false) {
      continue;
    }
    node.append(child instanceof Node ? child : document.createTextNode(String(child)));
  }
}

/** Document fragment, for returning several siblings from one function. */
export function fragment(...children) {
  const frag = document.createDocumentFragment();
  append(frag, children);
  return frag;
}

/** Empties a container. Faster than `innerHTML = ''` and drops listeners with the nodes. */
export function clear(node) {
  node?.replaceChildren();
  return node;
}

/** Replaces a container's contents in one operation, avoiding an intermediate empty frame. */
export function render(container, ...children) {
  const frag = document.createDocumentFragment();
  append(frag, children);
  container.replaceChildren(frag);
  return container;
}

export function qs(selector, scope = document) {
  return scope.querySelector(selector);
}

export function qsa(selector, scope = document) {
  return Array.from(scope.querySelectorAll(selector));
}

/**
 * Moves keyboard focus to an element, guarding against the common case of it
 * having been removed from the document since the caller decided to focus it.
 */
export function focus(node, { select = false } = {}) {
  if (!node || !node.isConnected) {
    return;
  }
  node.focus();
  if (select && typeof node.select === 'function') {
    node.select();
  }
}

/**
 * Traps Tab within a container and returns a function that releases the trap.
 *
 * Required for modal dialogs: without it, Tab walks out of the dialog into the
 * page behind, which is invisible to a sighted mouse user but leaves keyboard
 * and screen-reader users operating controls they cannot see.
 */
export function trapFocus(container) {
  const selector = [
    'a[href]', 'button:not([disabled])', 'input:not([disabled]):not([type="hidden"])',
    'select:not([disabled])', 'textarea:not([disabled])', '[tabindex]:not([tabindex="-1"])',
  ].join(',');

  function onKeydown(event) {
    if (event.key !== 'Tab') {
      return;
    }
    // Recomputed on every Tab rather than cached: dialog contents change as
    // fields appear, and a stale list would skip or trap on removed nodes.
    const focusable = qsa(selector, container).filter((node) => node.offsetParent !== null);
    if (focusable.length === 0) {
      return;
    }

    const first = focusable[0];
    const last = focusable[focusable.length - 1];

    if (event.shiftKey && document.activeElement === first) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    }
  }

  container.addEventListener('keydown', onKeydown);
  return () => container.removeEventListener('keydown', onKeydown);
}
