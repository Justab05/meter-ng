'use strict';

const HEX64 = /^[0-9a-f]{64}$/;
const USER_ID = /^[A-Za-z0-9-]{8,64}$/;
const APP_VERSION = /^[0-9A-Za-z._-]{1,32}$/;

function isHex64(value) {
  return typeof value === 'string' && HEX64.test(value);
}

function isUserId(value) {
  return typeof value === 'string' && USER_ID.test(value);
}

function isAppVersion(value) {
  return typeof value === 'string' && APP_VERSION.test(value);
}

/** Only the first 8 characters of a device hash ever reach the logs. */
function shortHash(value) {
  if (typeof value !== 'string' || value.length === 0) return 'none';
  return `${value.slice(0, 8)}...`;
}

function clientIp(req) {
  return req.ip || (req.socket && req.socket.remoteAddress) || 'unknown';
}

module.exports = { isHex64, isUserId, isAppVersion, shortHash, clientIp, HEX64, USER_ID };
