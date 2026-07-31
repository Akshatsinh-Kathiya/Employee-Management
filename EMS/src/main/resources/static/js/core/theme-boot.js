/**
 * Applies the saved theme before first paint.
 *
 * Loaded as a blocking module in `<head>` on every page. It exists as a separate
 * one-line file because the Content-Security-Policy forbids inline scripts, so
 * the usual "tiny inline snippet in the head" trick for avoiding a flash of the
 * wrong theme is not available - this is the CSP-safe equivalent.
 */

import { applyStoredTheme } from './theme.js';

applyStoredTheme();
