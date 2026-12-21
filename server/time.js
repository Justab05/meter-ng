'use strict';

// Africa/Lagos is UTC+1 all year: no daylight saving, so a fixed offset is exact.
const LAGOS_OFFSET_MS = 60 * 60 * 1000;
const DAY_MS = 24 * 60 * 60 * 1000;

function lagosDate(ms) {
  return new Date(ms + LAGOS_OFFSET_MS);
}

function pad(n, width = 2) {
  return String(n).padStart(width, '0');
}

/** YYYY-MM-DD in Lagos time. Used for daily counters and rate limits. */
function lagosDayKey(ms) {
  const d = lagosDate(ms);
  return `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())}`;
}

/** YYYY-MM in Lagos time. Used for the referral reward cap. */
function lagosMonthKey(ms) {
  const d = lagosDate(ms);
  return `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}`;
}

function lagosYear(ms) {
  return lagosDate(ms).getUTCFullYear();
}

/** Milliseconds since epoch for the most recent Lagos midnight. */
function lagosStartOfDay(ms) {
  const d = lagosDate(ms);
  return (
    Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), d.getUTCDate()) - LAGOS_OFFSET_MS
  );
}

/** Milliseconds since epoch for the first moment of the Lagos calendar month. */
function lagosStartOfMonth(ms) {
  const d = lagosDate(ms);
  return Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), 1) - LAGOS_OFFSET_MS;
}

/** Milliseconds since epoch for the first moment of the Lagos calendar year. */
function lagosStartOfYear(ms) {
  const d = lagosDate(ms);
  return Date.UTC(d.getUTCFullYear(), 0, 1) - LAGOS_OFFSET_MS;
}

function formatLagos(ms) {
  const d = lagosDate(ms);
  return (
    `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())} ` +
    `${pad(d.getUTCHours())}:${pad(d.getUTCMinutes())}:${pad(d.getUTCSeconds())} WAT`
  );
}

/** YYYYMMDD-HHmmss in Lagos time, safe for file names. */
function lagosStamp(ms) {
  const d = lagosDate(ms);
  return (
    `${d.getUTCFullYear()}${pad(d.getUTCMonth() + 1)}${pad(d.getUTCDate())}-` +
    `${pad(d.getUTCHours())}${pad(d.getUTCMinutes())}${pad(d.getUTCSeconds())}`
  );
}

module.exports = {
  LAGOS_OFFSET_MS,
  lagosStamp,
  DAY_MS,
  lagosDayKey,
  lagosMonthKey,
  lagosYear,
  lagosStartOfDay,
  lagosStartOfMonth,
  lagosStartOfYear,
  formatLagos
};
