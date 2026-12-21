'use strict';

/**
 * Telegram alerts and backup delivery. Alerts are rate-limited so a burst of
 * signups cannot hit Telegram's API limits, and identical messages are dropped
 * when repeated inside a minute.
 */
function createNotifier({ config, clock, logger = console, fetchImpl = globalThis.fetch }) {
  const enabled = Boolean(config.telegramBotToken && config.telegramChatId);
  const minIntervalMs = 1100;
  const dedupeWindowMs = 60 * 1000;
  const queue = [];
  let pumping = false;
  let lastSentAt = 0;
  let lastText = null;
  let lastTextAt = 0;

  function api(path) {
    return `https://api.telegram.org/bot${config.telegramBotToken}/${path}`;
  }

  async function call(path, body) {
    const response = await fetchImpl(api(path), body);
    if (!response.ok) {
      const text = await response.text().catch(() => '');
      throw new Error(`Telegram ${path} failed: ${response.status} ${text.slice(0, 200)}`);
    }
    return response.json().catch(() => ({}));
  }

  async function pump() {
    if (pumping) return;
    pumping = true;
    try {
      while (queue.length > 0) {
        const wait = minIntervalMs - (clock.now() - lastSentAt);
        if (wait > 0) await new Promise((resolve) => setTimeout(resolve, wait));
        const job = queue.shift();
        try {
          const result = await call('sendMessage', {
            method: 'POST',
            headers: { 'content-type': 'application/json' },
            body: JSON.stringify({
              chat_id: config.telegramChatId,
              text: job.text,
              disable_web_page_preview: true
            })
          });
          lastSentAt = clock.now();
          job.resolve(result);
        } catch (err) {
          logger.warn(`[notify] ${err.message}`);
          job.resolve({ ok: false, error: err.message });
        }
      }
    } finally {
      pumping = false;
    }
  }

  async function alert(text) {
    if (!enabled) return { skipped: true };
    if (text === lastText && clock.now() - lastTextAt < dedupeWindowMs) {
      return { deduped: true };
    }
    lastText = text;
    lastTextAt = clock.now();
    if (queue.length >= 50) {
      logger.warn('[notify] queue full, dropping alert');
      return { dropped: true };
    }
    return new Promise((resolve) => {
      queue.push({ text, resolve });
      pump();
    });
  }

  async function sendDocument(filePath, caption, filename) {
    if (!enabled) return { skipped: true };
    const fs = require('node:fs');
    const { Blob } = require('node:buffer');
    const form = new FormData();
    form.append('chat_id', config.telegramChatId);
    if (caption) form.append('caption', caption);
    const data = fs.readFileSync(filePath);
    form.append(
      'document',
      new Blob([data], { type: 'application/octet-stream' }),
      filename || filePath.split('/').pop()
    );
    return call('sendDocument', { method: 'POST', body: form });
  }

  return { enabled, alert, sendDocument, pending: () => queue.length };
}

module.exports = { createNotifier };
