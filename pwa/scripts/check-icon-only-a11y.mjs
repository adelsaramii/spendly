/**
 * ac_dd8fb76f — static accessibility check: every icon-only interactive
 * must have an accessible name.
 *
 * Heuristic (false-positive-averse):
 *   A JSX `<button>` or `<a>` whose ONLY children are `<svg>…</svg>` or
 *   `<img …/>` must carry one of:
 *     - aria-label="…"
 *     - aria-labelledby="…"
 *     - title="…"
 *   If NONE of these is present, the element is flagged.
 *
 * Also catches the common anti-pattern of a `role="button"` on a `<div>`
 * with icon-only content lacking an accessible name.
 *
 * This is intentionally a line-based regex scan — jsx parsing would be
 * more accurate but adds dependencies. The heuristic matches the shape of
 * icon-only UI we actually ship; richer forms (buttons with trailing text,
 * tooltips, etc.) are not flagged.
 */
import { readFileSync, readdirSync, statSync } from 'node:fs';
import path from 'node:path';
import process from 'node:process';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const SRC = path.resolve(__dirname, '..', 'src');

// Whole-element regex: opening tag of <button …> or <a …> through its
// matching close </button> / </a>. Non-greedy body capture so nested
// matches don't swallow siblings.
const INTERACTIVE_REGEX = /<(button|a)\b([^>]*)>([\s\S]*?)<\/\1>/g;

// Also catch role="button" / role="link" on arbitrary tags.
const ROLE_INTERACTIVE_REGEX =
  /<([A-Za-z][A-Za-z0-9]*)\b([^>]*\brole\s*=\s*["'](?:button|link)["'][^>]*)>([\s\S]*?)<\/\1>/g;

function hasAccessibleName(openAttrs, body) {
  // Any of these in the opening attrs confers a name.
  if (/\baria-label\s*=\s*["{]/.test(openAttrs)) return true;
  if (/\baria-labelledby\s*=\s*["{]/.test(openAttrs)) return true;
  if (/\btitle\s*=\s*["{]/.test(openAttrs)) return true;
  // Remove icon-only children first — they do NOT contribute a name.
  const withoutIcons = body
    .replace(/<svg[\s\S]*?<\/svg>/g, '')
    .replace(/<img\b[^>]*\/?\s*>/g, '');

  // A quoted string literal anywhere in the remaining body (inside a JSX
  // expression) counts as visible text. e.g. `{submitting ? '…' : 'Sign in'}`.
  if (/(["'`])[^"'`\n]+\1/.test(withoutIcons)) return true;

  // Otherwise, strip JSX expressions and tags and look for raw text.
  const stripped = withoutIcons
    .replace(/<[^>]+>/g, '')
    .replace(/\{[\s\S]*?\}/g, '')
    .replace(/[{}>]+/g, '')
    .trim();
  return stripped.length > 0;
}

function lineOf(source, index) {
  return source.slice(0, index).split('\n').length;
}

function* walk(dir) {
  for (const entry of readdirSync(dir)) {
    const full = path.join(dir, entry);
    const st = statSync(full);
    if (st.isDirectory()) {
      yield* walk(full);
    } else if (entry.endsWith('.tsx')) {
      yield full;
    }
  }
}

function main() {
  const offenders = [];
  for (const file of walk(SRC)) {
    if (file.includes('__tests__') || file.endsWith('.test.tsx')) continue;
    const source = readFileSync(file, 'utf8');
    for (const regex of [INTERACTIVE_REGEX, ROLE_INTERACTIVE_REGEX]) {
      regex.lastIndex = 0;
      let match;
      while ((match = regex.exec(source)) !== null) {
        const [, , attrs, body] = match;
        if (!hasAccessibleName(attrs, body)) {
          offenders.push({
            file: path.relative(path.resolve(SRC, '..'), file),
            line: lineOf(source, match.index),
            snippet: match[0].slice(0, 160).replace(/\s+/g, ' '),
          });
        }
      }
    }
  }
  if (offenders.length > 0) {
    console.error(
      `\n[check-icon-only-a11y] ${offenders.length} icon-only interactive(s) missing an accessible name:\n`
    );
    for (const o of offenders) {
      console.error(`  ${o.file}:${o.line}`);
      console.error(`    ${o.snippet}`);
    }
    console.error(
      '\nFix: add aria-label, aria-labelledby, or visible text inside the element.\n'
    );
    process.exit(1);
  }
  console.log('[check-icon-only-a11y] OK — every icon-only interactive has an accessible name.');
}

try {
  main();
} catch (err) {
  console.error('[check-icon-only-a11y] crashed:', err);
  process.exit(2);
}
