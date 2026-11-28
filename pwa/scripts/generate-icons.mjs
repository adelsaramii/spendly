// Generates the required 192x192 and 512x512 PWA icons as PNGs with
// the warm-paper surface background and a centered "S" wordmark.
// Uses only zlib from Node core — no external deps — so it runs in any CI.
//
// Run once (already run during scaffold):
//   node scripts/generate-icons.mjs
//
// Output: public/icons/icon-192.png and public/icons/icon-512.png

import { writeFileSync, mkdirSync } from 'node:fs';
import { deflateSync } from 'node:zlib';
import { resolve, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = dirname(fileURLToPath(import.meta.url));

// Brand palette (RGB tuples) — matches Light-mode tokens.
const SURFACE = [0xf6, 0xf1, 0xe7]; // surface-canvas / neutral-50
const INK = [0x1e, 0x1b, 0x15]; // content-primary / neutral-900

// A compact 5x7 bitmap glyph for "S" (1 = ink pixel, 0 = background).
const GLYPH_S = [
  [0, 1, 1, 1, 1],
  [1, 0, 0, 0, 0],
  [1, 0, 0, 0, 0],
  [0, 1, 1, 1, 0],
  [0, 0, 0, 0, 1],
  [0, 0, 0, 0, 1],
  [1, 1, 1, 1, 0],
];

function crc32(buf) {
  let c;
  const table = new Uint32Array(256);
  for (let n = 0; n < 256; n++) {
    c = n;
    for (let k = 0; k < 8; k++) {
      c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    }
    table[n] = c >>> 0;
  }
  let crc = 0xffffffff;
  for (let i = 0; i < buf.length; i++) {
    crc = (crc >>> 8) ^ table[(crc ^ buf[i]) & 0xff];
  }
  return (crc ^ 0xffffffff) >>> 0;
}

function chunk(type, data) {
  const typeBuf = Buffer.from(type, 'ascii');
  const length = Buffer.alloc(4);
  length.writeUInt32BE(data.length, 0);
  const crcBuf = Buffer.alloc(4);
  const crcInput = Buffer.concat([typeBuf, data]);
  crcBuf.writeUInt32BE(crc32(crcInput), 0);
  return Buffer.concat([length, typeBuf, data, crcBuf]);
}

function buildPng(size) {
  // Build a size×size RGB raster, then scanline-prefix each row with a 0 filter byte.
  const pixelStride = 3; // RGB
  const rowStride = size * pixelStride + 1;
  const raw = Buffer.alloc(rowStride * size);

  // Glyph geometry — 60% of icon width, centered.
  const glyphW = GLYPH_S[0].length;
  const glyphH = GLYPH_S.length;
  const targetGlyphW = Math.floor(size * 0.55);
  const cell = Math.max(1, Math.floor(targetGlyphW / glyphW));
  const actualGlyphW = cell * glyphW;
  const actualGlyphH = cell * glyphH;
  const offsetX = Math.floor((size - actualGlyphW) / 2);
  const offsetY = Math.floor((size - actualGlyphH) / 2);

  for (let y = 0; y < size; y++) {
    raw[y * rowStride] = 0; // filter: none
    for (let x = 0; x < size; x++) {
      // Default: surface color.
      let r = SURFACE[0];
      let g = SURFACE[1];
      let b = SURFACE[2];

      // Within the glyph bounding box?
      if (x >= offsetX && x < offsetX + actualGlyphW && y >= offsetY && y < offsetY + actualGlyphH) {
        const gx = Math.floor((x - offsetX) / cell);
        const gy = Math.floor((y - offsetY) / cell);
        if (GLYPH_S[gy] && GLYPH_S[gy][gx] === 1) {
          r = INK[0];
          g = INK[1];
          b = INK[2];
        }
      }

      const p = y * rowStride + 1 + x * pixelStride;
      raw[p] = r;
      raw[p + 1] = g;
      raw[p + 2] = b;
    }
  }

  const signature = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);

  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(size, 0); // width
  ihdr.writeUInt32BE(size, 4); // height
  ihdr[8] = 8; // bit depth
  ihdr[9] = 2; // color type: RGB
  ihdr[10] = 0; // compression
  ihdr[11] = 0; // filter
  ihdr[12] = 0; // interlace

  const idat = deflateSync(raw);

  return Buffer.concat([
    signature,
    chunk('IHDR', ihdr),
    chunk('IDAT', idat),
    chunk('IEND', Buffer.alloc(0)),
  ]);
}

function emit(size, filename) {
  const outDir = resolve(__dirname, '..', 'public', 'icons');
  mkdirSync(outDir, { recursive: true });
  const outPath = resolve(outDir, filename);
  const png = buildPng(size);
  writeFileSync(outPath, png);
  console.log(`wrote ${outPath} (${png.length} bytes)`);
}

emit(192, 'icon-192.png');
emit(512, 'icon-512.png');
