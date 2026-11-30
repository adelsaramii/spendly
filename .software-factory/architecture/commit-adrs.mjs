import { readFileSync, writeFileSync, readdirSync } from "fs";
import { execSync } from "child_process";
import { resolve } from "path";

const SCRIPT = "node C:/Users/PcVIP/Projects/autonomous-software-factory/scripts/architecture.mjs";
const DRAFTS = resolve("C:/Users/PcVIP/.software-factory/architecture/adr-drafts");
const ADRS_DIR = resolve("C:/Users/PcVIP/.software-factory/architecture/adrs");

const ITEMS = [
  { title: "Use Spring Boot (Java) for the backend API", file: "01-backend-framework.json" },
  { title: "Use PostgreSQL with Flyway migrations as the primary store", file: "02-database.json" },
  { title: "Expose a versioned REST API (JSON over HTTPS)", file: "03-api-protocol.json" },
  { title: "Authentication: Spring Security + BCrypt + short-lived access JWT with refresh token rotation", file: "04-auth.json" },
  { title: "PWA stack: React + Vite with vite-plugin-pwa", file: "05-pwa.json" },
  { title: "Android client: Kotlin + Jetpack Compose with MVVM", file: "06-mobile.json" },
  { title: "Deploy the backend + Postgres on Railway (or Render) with Docker + GitHub Actions CI", file: "07-hosting.json" },
  { title: "Observability v1: structured stdout logs + Spring Actuator; defer metrics and tracing", file: "08-observability.json" },
];

for (const { title, file } of ITEMS) {
  const idRaw = execSync(`${SCRIPT} adr-create "${title.replace(/"/g, '\\"')}"`).toString().trim();
  const id = idRaw;
  const adrPath = `${ADRS_DIR}/${id}.json`;
  const created = JSON.parse(readFileSync(adrPath, "utf8"));
  const number = created.number;
  console.log(`Created ${id} (ADR-${number}): ${title}`);

  const draft = JSON.parse(readFileSync(`${DRAFTS}/${file}`, "utf8"));
  draft.id = id;
  draft.number = number;

  const outPath = `${DRAFTS}/_commit_${file}`;
  writeFileSync(outPath, JSON.stringify(draft, null, 2));

  execSync(`${SCRIPT} adr-set "${outPath}"`, { stdio: "inherit" });
}

console.log("---");
execSync(`${SCRIPT} adr-list`, { stdio: "inherit" });
