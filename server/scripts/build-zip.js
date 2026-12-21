#!/usr/bin/env node
'use strict';

// Builds meter-ng-server.zip with package.json at the ZIP root, so a Node pod
// runs `npm start` without an app folder setting. No dependencies: the ZIP
// writer below is small and deterministic enough for this job.

const fs = require('node:fs');
const path = require('node:path');
const zlib = require('node:zlib');

const SERVER_DIR = path.resolve(__dirname, '..');
const DEFAULT_OUT = path.resolve(SERVER_DIR, '..', 'meter-ng-server.zip');

const SKIP_DIRS = new Set(['node_modules', 'backups', 'coverage', '.git', '.cache']);
const SKIP_FILES = new Set(['.env']);
const SKIP_PATTERN = /\.(db|db-wal|db-shm|sqlite|enc)$/;

const CRC_TABLE = (() => {
  const table = new Int32Array(256);
  for (let i = 0; i < 256; i += 1) {
    let c = i;
    for (let k = 0; k < 8; k += 1) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    table[i] = c;
  }
  return table;
})();

function crc32(buffer) {
  let crc = -1;
  for (let i = 0; i < buffer.length; i += 1) {
    crc = CRC_TABLE[(crc ^ buffer[i]) & 0xff] ^ (crc >>> 8);
  }
  return (crc ^ -1) >>> 0;
}

function dosDateTime(date) {
  return {
    time: (date.getHours() << 11) | (date.getMinutes() << 5) | Math.floor(date.getSeconds() / 2),
    date: ((date.getFullYear() - 1980) << 9) | ((date.getMonth() + 1) << 5) | date.getDate()
  };
}

function collect(dir, prefix = '') {
  const entries = [];
  const items = fs.readdirSync(dir, { withFileTypes: true }).sort((a, b) => a.name.localeCompare(b.name));
  for (const item of items) {
    const full = path.join(dir, item.name);
    const rel = prefix ? `${prefix}/${item.name}` : item.name;
    if (item.isDirectory()) {
      if (SKIP_DIRS.has(item.name)) continue;
      entries.push(...collect(full, rel));
    } else if (item.isFile()) {
      if (SKIP_FILES.has(item.name) || SKIP_PATTERN.test(item.name)) continue;
      entries.push({ full, rel });
    }
  }
  return entries;
}

function buildZip(outputPath) {
  const files = collect(SERVER_DIR);
  const locals = [];
  const central = [];
  let offset = 0;

  for (const file of files) {
    const raw = fs.readFileSync(file.full);
    const deflated = zlib.deflateRawSync(raw, { level: 9 });
    const useDeflate = deflated.length < raw.length;
    const body = useDeflate ? deflated : raw;
    const method = useDeflate ? 8 : 0;
    const crc = crc32(raw);
    const name = Buffer.from(file.rel, 'utf8');
    const stamp = dosDateTime(fs.statSync(file.full).mtime);

    const header = Buffer.alloc(30);
    header.writeUInt32LE(0x04034b50, 0);
    header.writeUInt16LE(20, 4);
    header.writeUInt16LE(0x0800, 6);
    header.writeUInt16LE(method, 8);
    header.writeUInt16LE(stamp.time, 10);
    header.writeUInt16LE(stamp.date, 12);
    header.writeUInt32LE(crc, 14);
    header.writeUInt32LE(body.length, 18);
    header.writeUInt32LE(raw.length, 22);
    header.writeUInt16LE(name.length, 26);
    header.writeUInt16LE(0, 28);

    locals.push(header, name, body);

    const entry = Buffer.alloc(46);
    entry.writeUInt32LE(0x02014b50, 0);
    entry.writeUInt16LE(0x031e, 4);
    entry.writeUInt16LE(20, 6);
    entry.writeUInt16LE(0x0800, 8);
    entry.writeUInt16LE(method, 10);
    entry.writeUInt16LE(stamp.time, 12);
    entry.writeUInt16LE(stamp.date, 14);
    entry.writeUInt32LE(crc, 16);
    entry.writeUInt32LE(body.length, 20);
    entry.writeUInt32LE(raw.length, 24);
    entry.writeUInt16LE(name.length, 28);
    entry.writeUInt16LE(0, 30);
    entry.writeUInt16LE(0, 32);
    entry.writeUInt16LE(0, 34);
    entry.writeUInt16LE(0, 36);
    entry.writeUInt32LE((0o100644 << 16) >>> 0, 38);
    entry.writeUInt32LE(offset, 42);
    central.push(entry, name);

    offset += header.length + name.length + body.length;
  }

  const centralBuffer = Buffer.concat(central);
  const end = Buffer.alloc(22);
  end.writeUInt32LE(0x06054b50, 0);
  end.writeUInt16LE(0, 4);
  end.writeUInt16LE(0, 6);
  end.writeUInt16LE(files.length, 8);
  end.writeUInt16LE(files.length, 10);
  end.writeUInt32LE(centralBuffer.length, 12);
  end.writeUInt32LE(offset, 16);
  end.writeUInt16LE(0, 20);

  const zip = Buffer.concat([...locals, centralBuffer, end]);
  fs.mkdirSync(path.dirname(outputPath), { recursive: true });
  fs.writeFileSync(outputPath, zip);
  return { files, bytes: zip.length };
}

function main() {
  const output = process.argv[2] ? path.resolve(process.argv[2]) : DEFAULT_OUT;
  const { files, bytes } = buildZip(output);
  console.log(`Wrote ${output}`);
  console.log(`${files.length} files, ${(bytes / 1024).toFixed(1)} KB`);
  for (const file of files) {
    const size = fs.statSync(file.full).size;
    console.log(`  ${String(size).padStart(7)}  ${file.rel}`);
  }
}

if (require.main === module) main();

module.exports = { buildZip, crc32, collect };
