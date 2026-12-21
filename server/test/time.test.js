'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');

const {
  lagosDayKey,
  lagosMonthKey,
  lagosStamp,
  lagosStartOfDay,
  lagosStartOfMonth,
  lagosStartOfYear,
  formatLagos,
  DAY_MS
} = require('../time');

test('Lagos midnight is 23:00 UTC on the day before', () => {
  const middayUtc = Date.UTC(2026, 5, 10, 12, 0, 0);
  assert.equal(lagosStartOfDay(middayUtc), Date.UTC(2026, 5, 9, 23, 0, 0));
});

test('day keys roll over at Lagos midnight, not UTC midnight', () => {
  const justBefore = Date.UTC(2026, 5, 10, 22, 59, 59);
  const justAfter = Date.UTC(2026, 5, 10, 23, 0, 0);

  assert.equal(lagosDayKey(justBefore), '2026-06-10');
  assert.equal(lagosDayKey(justAfter), '2026-06-11');
});

test('month keys roll over at the Lagos month start', () => {
  const lastMoment = Date.UTC(2026, 11, 31, 22, 59, 59);
  const firstMoment = Date.UTC(2026, 11, 31, 23, 0, 0);

  assert.equal(lagosMonthKey(lastMoment), '2026-12');
  assert.equal(lagosMonthKey(firstMoment), '2027-01');
  assert.equal(lagosStartOfMonth(firstMoment), Date.UTC(2026, 11, 31, 23, 0, 0));
});

test('year boundaries follow Lagos time', () => {
  const newYear = Date.UTC(2026, 11, 31, 23, 0, 0);
  assert.equal(lagosStartOfYear(newYear), Date.UTC(2026, 11, 31, 23, 0, 0));
});

test('a leap year February keeps 29 days', () => {
  const feb28 = Date.UTC(2028, 1, 28, 12, 0, 0);
  assert.equal(lagosDayKey(feb28 + DAY_MS), '2028-02-29');
  assert.equal(lagosDayKey(feb28 + 2 * DAY_MS), '2028-03-01');
  assert.equal(lagosMonthKey(feb28 + 2 * DAY_MS), '2028-03');
});

test('file stamps and log times use Lagos time', () => {
  const evening = Date.UTC(2026, 11, 21, 1, 5, 9);
  assert.equal(lagosStamp(evening), '20261221-020509');
  assert.equal(formatLagos(evening), '2026-12-21 02:05:09 WAT');
});
