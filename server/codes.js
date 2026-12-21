'use strict';

const crypto = require('node:crypto');

// No 0, O, 1, I or L: these are the characters people mistype when copying a code.
const ALPHABET = '23456789ABCDEFGHJKMNPQRSTUVWXYZ';
const REFERRAL_LENGTH = 7;

function randomChars(length, alphabet = ALPHABET) {
  const bytes = crypto.randomBytes(length * 2);
  let out = '';
  for (let i = 0; i < bytes.length && out.length < length; i += 1) {
    // Rejection sampling keeps the distribution flat.
    const limit = 256 - (256 % alphabet.length);
    if (bytes[i] < limit) out += alphabet[bytes[i] % alphabet.length];
  }
  return out.length === length ? out : out + randomChars(length - out.length, alphabet);
}

/** Canonical referral code: 7 characters, stored without the display hyphen. */
function generateReferralCode() {
  return randomChars(REFERRAL_LENGTH);
}

/** ABC7K2M -> ABC-7K2 */
function formatReferralCode(code) {
  if (!code) return null;
  return `${code.slice(0, 3)}-${code.slice(3)}`;
}

/** Accepts "abc-7k2", "ABC7K2", " abc 7k2 " and returns the canonical form. */
function normalizeCode(input) {
  if (typeof input !== 'string') return '';
  return input.toUpperCase().replace(/[^0-9A-Z]/g, '');
}

function generateActivationCode() {
  return `MNG-${randomChars(4)}-${randomChars(4)}-${randomChars(4)}`;
}

function generateRecoveryCode() {
  return `${randomChars(4)}-${randomChars(4)}-${randomChars(4)}-${randomChars(4)}`;
}

function sha256Hex(value) {
  return crypto.createHash('sha256').update(String(value)).digest('hex');
}

module.exports = {
  ALPHABET,
  REFERRAL_LENGTH,
  generateReferralCode,
  formatReferralCode,
  normalizeCode,
  generateActivationCode,
  generateRecoveryCode,
  sha256Hex,
  randomChars
};
