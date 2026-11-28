# scripts/

Repo-level maintenance scripts. All scripts are pure Node ESM with zero npm
dependencies so they can run in CI without installing anything.

## `sync-tokens.mjs`

Regenerates the design token source files consumed by the PWA and Android
clients from the approved Figma design system
(`.software-factory/design/system.json`).

**Run:**

```bash
node scripts/sync-tokens.mjs
```

**Writes (overwrites):**

- `pwa/src/design/tokens.css` — CSS custom properties. `:root` /
  `[data-theme="light"]` defines the light palette; `[data-theme="dark"]`
  overrides the color subset for dark mode.
- `android/app/src/main/res/values/tokens.xml` — Android color resources (light).
- `android/app/src/main/res/values-night/tokens.xml` — Android color resources
  (dark; resolved automatically when the system is in dark mode).
- `android/app/src/main/java/com/spendly/android/ui/theme/Tokens.kt` — the
  Compose `SpendlyTokens` object plus `LightColorScheme` / `DarkColorScheme`.

**Properties:**

- **Deterministic.** Re-running the script against the same `system.json`
  produces byte-identical output (stable key ordering, lowercase hex, LF line
  endings, trailing newline). Safe to run in a pre-commit hook or CI check.
- **No dependencies.** Uses only Node built-ins (`fs`, `path`, `url`, `os`).

**When to run it:**

- After pulling a design update that changed `.software-factory/design/system.json`.
- Before committing a change to any of the generated files — the generated
  files are checked in so clients can load them without running the script
  first, and CI will diff them against the regenerated output.

**Source resolution order for `system.json`:**

1. `$SPENDLY_DESIGN_SYSTEM` if set and the file exists.
2. `<repo>/.software-factory/design/system.json`.
3. `$HOME/.software-factory/design/system.json`.

The script fails loudly if none of those exist.
