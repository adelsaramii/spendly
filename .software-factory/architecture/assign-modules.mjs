import { readFileSync, writeFileSync, readdirSync } from "fs";
import { resolve, join } from "path";

const TICKETS = resolve("C:/Users/PcVIP/.software-factory/tickets");
const ARCH_PATH = resolve("C:/Users/PcVIP/.software-factory/architecture/architecture.json");

const BE = "mod_backend0";
const PWA = "mod_pwaclnt1";
const AND = "mod_androidx";
const PG = "mod_postgres";

// title → module ids it maps to. Everything not listed stays unmatched.
const MAP = {
  // epics — map to backend (data-owning) + both clients where UI exists
  "Dashboard Epic": [BE, PWA, AND],
  "Authentication Epic": [BE, PWA, AND],
  "Expense Management Epic": [BE, PWA, AND],
  "Category Management Epic": [BE, PWA, AND],
  "Settings Epic": [BE, PWA, AND],
  "Infrastructure & Launch Epic": [BE, PWA, AND, PG],

  // auth stories (full stack)
  "Register": [BE, PWA, AND],
  "Login": [BE, PWA, AND],
  "Forgot Password": [BE, PWA, AND],
  "Logout": [BE, PWA, AND],

  // expense stories (full stack)
  "Home Dashboard": [BE, PWA, AND],
  "Add Expense Form": [BE, PWA, AND],
  "Edit Expense Form": [BE, PWA, AND],
  "Delete Expense": [BE, PWA, AND],
  "Expense List": [BE, PWA, AND],
  "Quick-Add Expense FAB": [PWA, AND],

  // category stories (full stack)
  "Add Category": [BE, PWA, AND],
  "Delete Category": [BE, PWA, AND],
  "Rename Category": [BE, PWA, AND],
  "Category List": [BE, PWA, AND],

  // settings
  "Settings Screen": [BE, PWA, AND],
  "Currency Display Setting": [BE, PWA, AND],

  // presentation-only
  "Splash Screen": [PWA, AND],
  "Design System Foundation": [PWA, AND],
  "PWA Service Worker / Offline": [PWA],
  "Android App Shell": [AND],

  // tasks
  "Category CRUD API": [BE, PG],
  "Expense CRUD API": [BE, PG],
  "Settings persistence": [BE, PG],
  "Auth API integration": [PWA, AND],
  "Setup PWA project": [PWA],
  "Setup Android project": [AND],
  "Figma design tokens export": [PWA, AND],
  "CI/CD pipeline": [BE, PWA, AND, PG],
  "Accessibility audit": [PWA, AND],
};

const arch = JSON.parse(readFileSync(ARCH_PATH, "utf8"));
const modulesById = new Map(arch.modules.map((m) => [m.id, m]));
for (const m of arch.modules) if (!m.owns_tickets) m.owns_tickets = [];

let updated = 0;
let unmatched = [];

for (const typeDir of ["epics", "stories", "tasks"]) {
  const dir = join(TICKETS, typeDir);
  for (const name of readdirSync(dir)) {
    if (!name.endsWith(".json")) continue;
    const path = join(dir, name);
    const t = JSON.parse(readFileSync(path, "utf8"));
    const moduleIds = MAP[t.title];
    if (!moduleIds || moduleIds.length === 0) {
      unmatched.push(`${t.id} (${t.title})`);
      continue;
    }
    if (!t.artifact_refs) {
      t.artifact_refs = {
        design_refs: [],
        architecture_refs: [],
        implementation_refs: [],
        verification_refs: [],
      };
    }
    const existing = new Set(t.artifact_refs.architecture_refs);
    for (const mid of moduleIds) {
      existing.add(`module:${mid}`);
      const mod = modulesById.get(mid);
      if (mod && !mod.owns_tickets.includes(t.id)) {
        mod.owns_tickets.push(t.id);
      }
    }
    t.artifact_refs.architecture_refs = [...existing].sort();
    t.updated_at = new Date().toISOString();
    t.version = (t.version || 1) + 1;
    writeFileSync(path, JSON.stringify(t, null, 2));
    updated++;
  }
}

arch.architecture.updated_at = new Date().toISOString();
writeFileSync(ARCH_PATH, JSON.stringify(arch, null, 2));

console.log(`Updated ${updated} tickets.`);
if (unmatched.length) console.log(`Unmatched: ${unmatched.join(", ")}`);
