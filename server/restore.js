#!/usr/bin/env node
'use strict';

const crypto = require('node:crypto');
const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');

const { decryptBuffer } = require('./backup');

function usage() {
  console.log('Usage: BACKUP_ENCRYPTION_KEY=... node restore.js <backup.db.gz.enc> <output.db> [--force]');
}

function main() {
  const args = process.argv.slice(2);
  const force = args.includes('--force');
  const [input, output] = args.filter((arg) => arg !== '--force');

  if (!input || !output) {
    usage();
    process.exit(1);
  }
  const secret = process.env.BACKUP_ENCRYPTION_KEY;
  if (!secret) {
    console.error('BACKUP_ENCRYPTION_KEY is not set. Use the same key the server used to encrypt.');
    process.exit(1);
  }
  if (fs.existsSync(output) && !force) {
    console.error(`${output} already exists. Stop the server and move it away, or pass --force.`);
    process.exit(1);
  }

  const payload = fs.readFileSync(input);
  let decrypted;
  try {
    decrypted = decryptBuffer(payload, secret);
  } catch (err) {
    console.error(`Could not decrypt ${input}: ${err.message}`);
    console.error('The key is wrong, or the file is damaged.');
    process.exit(1);
  }

  const sqliteBytes = zlib.gunzipSync(decrypted);
  fs.mkdirSync(path.dirname(path.resolve(output)), { recursive: true });
  fs.writeFileSync(output, sqliteBytes, { mode: 0o600 });

  const sha256 = crypto.createHash('sha256').update(sqliteBytes).digest('hex');
  console.log(`Wrote ${output} (${sqliteBytes.length} bytes)`);
  console.log(`sha256 ${sha256}`);

  try {
    const { DatabaseSync } = require('node:sqlite');
    const db = new DatabaseSync(output, { readOnly: true });
    const users = db.prepare('SELECT COUNT(*) AS c FROM users').get().c;
    const codes = db.prepare('SELECT COUNT(*) AS c FROM codes').get().c;
    const lastEvent = db.prepare('SELECT MAX(created_at) AS t FROM events').get().t;
    db.close();
    console.log(`Check: ${users} users, ${codes} activation codes, last event at ${lastEvent || 'none'}`);
  } catch (err) {
    console.log(`Could not open the restored file for a check: ${err.message}`);
  }
}

main();
