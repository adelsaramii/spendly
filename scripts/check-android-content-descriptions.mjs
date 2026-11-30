#!/usr/bin/env node
/**
 * check-android-content-descriptions.mjs
 *
 * Accessibility lint for Jetpack Compose sources (ticket task_whkrcpuz / ac_dd8fb76f).
 *
 * The WCAG 2.1 "Non-text Content" requirement (SC 1.1.1) says every icon
 * conveying information must have a text equivalent. In Compose that lives on
 * the `Icon(...)` / `IconButton` / icon-only `Button` `contentDescription`
 * parameter. The common slip is to omit it (Compose happily compiles) or to
 * pass `null` without thinking it through. `null` is legitimate for purely
 * decorative icons whose parent already carries the semantic label — but that
 * decision must be explicit and reviewable.
 *
 * This script enforces:
 *   1. Every call to `Icon(...)` MUST include a `contentDescription =` argument.
 *      Missing → error.
 *   2. `contentDescription = null` is allowed ONLY if a comment containing the
 *      word "decorative" appears on the same line, the preceding line, or
 *      (for Kotlin named-argument style) within the two lines immediately
 *      above the `null`. This is our `@Suppress`-equivalent justification.
 *   3. `IconButton(...)` must either (a) carry `contentDescription` through a
 *      `.semantics { contentDescription = ... }` modifier on itself (checked
 *      by scanning the IconButton's modifier chain), or (b) pass a non-null
 *      `contentDescription` to the inner Icon. We detect missing semantics by
 *      looking at the 20 lines of source starting at the `IconButton(` call
 *      — if neither `.semantics { contentDescription` nor a non-null
 *      `contentDescription` on an enclosed Icon is present, we flag it.
 *
 * The script exits with code 1 on any violation and prints each one with a
 * file:line locator so CI logs are click-navigable from GitHub.
 *
 * Usage:
 *   node scripts/check-android-content-descriptions.mjs
 *
 * Optional arg: a path to scan (defaults to `android/app/src/main`).
 */

import { readFileSync, readdirSync, statSync } from "node:fs";
import { join, resolve, relative } from "node:path";
import { argv, cwd, exit } from "node:process";

const ROOT = resolve(argv[2] ?? "android/app/src/main");
const REPO_ROOT = cwd();

function* walk(dir) {
    for (const name of readdirSync(dir)) {
        const p = join(dir, name);
        const st = statSync(p);
        if (st.isDirectory()) {
            yield* walk(p);
        } else if (name.endsWith(".kt")) {
            yield p;
        }
    }
}

// Returns true if any of the comment lines in `context` justify a null
// contentDescription. We look for the word `decorative` (case-insensitive)
// inside a `//` line comment or a `/* ... */` block comment.
function hasDecorativeJustification(lines, lineIdx) {
    // Look at the same line and up to four lines above — enough to cover a
    // 3-line `//` block that wraps the rationale across multiple lines (see
    // AppShellScreen.kt for an example).
    for (let i = Math.max(0, lineIdx - 4); i <= lineIdx; i++) {
        const line = lines[i];
        // Extract comments on this line.
        const commentMatch = line.match(/\/\/(.*)$|\/\*(.*?)\*\//);
        if (commentMatch) {
            const commentText = (commentMatch[1] ?? commentMatch[2] ?? "").toLowerCase();
            if (commentText.includes("decorative")) return true;
        }
    }
    return false;
}

/**
 * Extract the full balanced `Icon( ... )` or `IconButton( ... )` call starting
 * at (startLine, column of '('). Returns an object:
 *   { text: string, endLineIdx: number }
 * where `text` is the full call text (parens included) and `endLineIdx` is
 * the zero-based index of the line that contains the closing paren.
 *
 * We walk char-by-char tracking paren depth; skip over string literals and
 * line comments so we do not miscount parens embedded in those.
 */
function extractCall(lines, startLineIdx, openParenCol) {
    let depth = 0;
    let out = "";
    let inString = false;
    let stringDelim = null;
    let inLineComment = false;
    for (let i = startLineIdx; i < lines.length; i++) {
        const line = lines[i];
        const startCol = i === startLineIdx ? openParenCol : 0;
        inLineComment = false;
        for (let c = startCol; c < line.length; c++) {
            const ch = line[c];
            const next = line[c + 1];
            if (inLineComment) {
                out += ch;
                continue;
            }
            if (inString) {
                out += ch;
                if (ch === "\\") { out += next ?? ""; c++; continue; }
                if (ch === stringDelim) { inString = false; stringDelim = null; }
                continue;
            }
            if (ch === "/" && next === "/") { inLineComment = true; out += ch; continue; }
            if (ch === '"' || ch === "'") { inString = true; stringDelim = ch; out += ch; continue; }
            if (ch === "(") { depth++; out += ch; continue; }
            if (ch === ")") {
                depth--;
                out += ch;
                if (depth === 0) return { text: out, endLineIdx: i };
                continue;
            }
            out += ch;
        }
        out += "\n";
    }
    // Unterminated — treat as whole-file and flag later.
    return { text: out, endLineIdx: lines.length - 1 };
}

const findings = [];

function record(file, line, severity, message) {
    findings.push({ file, line, severity, message });
}

for (const file of walk(ROOT)) {
    const src = readFileSync(file, "utf8");
    const lines = src.split(/\r?\n/);

    for (let i = 0; i < lines.length; i++) {
        const line = lines[i];

        // --- Rule 1 + 2: Icon(...) must have contentDescription; null requires justification.
        // Match the call opener on its own; ignore identifiers like
        // `PasswordToggleIcon(` (the trailing `Icon` isn't `Icon`) by requiring
        // a non-identifier char immediately before `Icon(`.
        const iconMatch = line.match(/(^|[^A-Za-z0-9_.])Icon\s*\(/);
        if (iconMatch) {
            const idx = iconMatch.index + iconMatch[1].length;
            const openCol = line.indexOf("(", idx);
            if (openCol < 0) continue;
            const { text: callText } = extractCall(lines, i, openCol);

            // Does the call text contain a contentDescription argument?
            const cdMatch = callText.match(/\bcontentDescription\s*=\s*([^,)]+)/);
            if (!cdMatch) {
                record(file, i + 1, "error",
                    "Icon(...) has no contentDescription argument. Add `contentDescription = stringResource(R.string.cd_<thing>)` or `contentDescription = null` with a `// decorative — ...` justification comment on the line above.");
            } else {
                const value = cdMatch[1].trim();
                // Scan the slice of `lines` the call actually spans to find the
                // line where `contentDescription = null` lives, so our comment
                // lookup lands on the right spot.
                if (value.startsWith("null")) {
                    // Find the line within the call that contains `contentDescription = null`.
                    let nullLineIdx = i;
                    for (let k = i; k < lines.length && k - i < 50; k++) {
                        if (/contentDescription\s*=\s*null/.test(lines[k])) { nullLineIdx = k; break; }
                    }
                    if (!hasDecorativeJustification(lines, nullLineIdx)) {
                        record(file, nullLineIdx + 1, "error",
                            "`contentDescription = null` on an Icon requires a `// decorative — ...` justification comment on the same line or within four lines above. Icons that convey information to sighted users MUST announce themselves to TalkBack.");
                    }
                }
            }
        }

        // --- Rule 3: IconButton(...) must have an accessible name.
        const ibMatch = line.match(/(^|[^A-Za-z0-9_.])IconButton\s*\(/);
        if (ibMatch) {
            const idx = ibMatch.index + ibMatch[1].length;
            const openCol = line.indexOf("(", idx);
            if (openCol < 0) continue;
            const { text: callText } = extractCall(lines, i, openCol);

            // (a) Does the IconButton's own modifier chain carry a semantics
            //     contentDescription? Look for `.semantics { ... contentDescription = ...`.
            const semanticsCd = /\.semantics\s*(?:\([^)]*\))?\s*\{[^}]*\bcontentDescription\s*=/.test(callText);

            // (b) Does the enclosed Icon pass a non-null contentDescription?
            //     Walk the trailing-lambda body for Icon(...) calls and inspect each.
            let iconHasCd = false;
            const iconRe = /(^|[^A-Za-z0-9_.])Icon\s*\(/g;
            let m;
            while ((m = iconRe.exec(callText)) !== null) {
                // Find the paren span for this Icon call within callText.
                let d = 0;
                let start = m.index + m[0].indexOf("(");
                for (let p = start; p < callText.length; p++) {
                    const c = callText[p];
                    if (c === "(") d++;
                    else if (c === ")") { d--; if (d === 0) {
                        const segment = callText.slice(start, p + 1);
                        const sub = segment.match(/\bcontentDescription\s*=\s*([^,)]+)/);
                        if (sub && !sub[1].trim().startsWith("null")) {
                            iconHasCd = true;
                        }
                        break;
                    } }
                }
            }

            if (!semanticsCd && !iconHasCd) {
                record(file, i + 1, "error",
                    "IconButton(...) must carry an accessible name: either `.semantics { contentDescription = ... }` on the IconButton modifier chain, or pass a non-null `contentDescription` to the enclosed Icon.");
            }
        }
    }
}

const errors = findings.filter((f) => f.severity === "error");
if (errors.length > 0) {
    console.error(`\naccessibility: ${errors.length} Compose contentDescription violation(s) found\n`);
    for (const f of findings) {
        const rel = relative(REPO_ROOT, f.file).replace(/\\/g, "/");
        console.error(`  ${rel}:${f.line}  [${f.severity}]  ${f.message}`);
    }
    console.error("\nFix each violation above. See ac_dd8fb76f of task_whkrcpuz for policy.\n");
    exit(1);
}

console.log(`accessibility: scanned Compose sources under ${relative(REPO_ROOT, ROOT).replace(/\\/g, "/")} — no violations`);
exit(0);
