'use strict';

/**
 * Clock interface. Production uses the live wall clock. Tests inject a frozen
 * clock and advance it by hand, so trial windows, referral months and the 30
 * day reward cap can be checked without sleeping.
 */
function createClock({ startAt, live = false } = {}) {
  if (live) {
    return {
      now: () => Date.now(),
      set() {
        throw new Error('A live clock cannot be set');
      },
      advance() {
        throw new Error('A live clock cannot be advanced');
      },
      isLive: () => true
    };
  }

  let current = startAt === undefined ? Date.now() : startAt;
  return {
    now: () => current,
    set(ms) {
      current = ms;
    },
    advance(ms) {
      current += ms;
    },
    isLive: () => false
  };
}

function liveClock() {
  return createClock({ live: true });
}

module.exports = { createClock, liveClock };
