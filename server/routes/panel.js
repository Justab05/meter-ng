'use strict';

const fs = require('node:fs');
const path = require('node:path');

const PANEL_FILE = path.join(__dirname, '..', 'panel.html');

// Inline script and style are allowed because the page is one self-contained
// file. Everything else is denied, and the page may only call this origin.
const PANEL_CSP = [
  "default-src 'none'",
  "script-src 'unsafe-inline'",
  "style-src 'unsafe-inline'",
  "connect-src 'self'",
  "img-src 'none'",
  "base-uri 'none'",
  "form-action 'none'",
  "frame-ancestors 'none'"
].join('; ');

let cached = null;

function readPanel() {
  if (cached === null) cached = fs.readFileSync(PANEL_FILE, 'utf8');
  return cached;
}

/**
 * The page itself is public: it holds no data and no secrets, and every action
 * on it still needs the admin key. It is registered before adminAuth so a
 * browser can load it, then type the key in.
 */
function createPanelHandler() {
  return (req, res, next) => {
    try {
      const html = readPanel();
      res.setHeader('Content-Type', 'text/html; charset=utf-8');
      res.setHeader('Content-Security-Policy', PANEL_CSP);
      res.setHeader('Cache-Control', 'no-store');
      res.setHeader('Referrer-Policy', 'no-referrer');
      res.setHeader('X-Robots-Tag', 'noindex, nofollow');
      res.send(html);
    } catch (err) {
      next(err);
    }
  };
}

module.exports = { createPanelHandler, PANEL_CSP, PANEL_FILE };
