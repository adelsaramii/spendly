/**
 * Regenerates the typed OpenAPI client under `src/api/generated/api.d.ts` from
 * the single-source-of-truth contract at `../backend/openapi.yaml`.
 *
 * This file is the ONLY place the PWA is allowed to hand-build an auth request
 * or response shape — every call site under `src/api/` imports the generated
 * types from here. See ticket task_kkibvrbo ac_ffe63a64.
 *
 * Run via: `npm run api:gen` (from the pwa/ directory).
 *
 * Node 22+ runs this file directly via `node --experimental-strip-types`. The
 * script shells out to the `openapi-typescript` CLI bundled in node_modules
 * because the CLI's argv contract is stable across minor versions, whereas the
 * library's Node API has shifted between 6.x → 7.x.
 */
import { execFileSync } from 'node:child_process';
import { existsSync, mkdirSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename: string = fileURLToPath(import.meta.url);
const __dirname: string = dirname(__filename);

const SPEC_PATH: string = resolve(__dirname, '..', '..', 'backend', 'openapi.yaml');
const OUT_PATH: string = resolve(__dirname, '..', 'src', 'api', 'generated', 'api.d.ts');

if (!existsSync(SPEC_PATH)) {
  console.error(`[generate-api] spec not found: ${SPEC_PATH}`);
  process.exit(2);
}

mkdirSync(dirname(OUT_PATH), { recursive: true });

const bin: string = resolve(
  __dirname,
  '..',
  'node_modules',
  '.bin',
  process.platform === 'win32' ? 'openapi-typescript.cmd' : 'openapi-typescript'
);

try {
  execFileSync(bin, [SPEC_PATH, '-o', OUT_PATH], {
    stdio: 'inherit',
    // Required for `.cmd` shims on Windows (openapi-typescript ships one).
    shell: process.platform === 'win32',
  });
  console.log(`[generate-api] wrote ${OUT_PATH}`);
} catch (err) {
  console.error('[generate-api] openapi-typescript failed', err);
  process.exit(1);
}
