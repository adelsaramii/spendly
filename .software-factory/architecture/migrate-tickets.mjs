import { readdirSync, readFileSync, writeFileSync } from "fs";
import { resolve, join } from "path";
import { randomBytes } from "crypto";

const ROOT = resolve("C:/Users/PcVIP/.software-factory/tickets");
const TYPES = ["epics", "stories", "tasks"];
const now = new Date().toISOString();

function shortId(prefix) {
  return `${prefix}_${randomBytes(4).toString("hex")}`;
}

function toCanonical(t) {
  const out = { ...t };
  if (!out.schema_version) out.schema_version = "1.0.0";
  if (!out.description) out.description = out.title || "";
  if (!out.priority) out.priority = "should";
  if (!out.status || out.status === "open") out.status = "backlog";
  if (out.parent_id === undefined) out.parent_id = null;
  if (out.epic_id === undefined) out.epic_id = null;
  if (out.feature_id === undefined) out.feature_id = null;
  if (!out.labels) out.labels = [];
  if (!out.requirement_refs) out.requirement_refs = [];
  if (!out.business_rules) out.business_rules = [];
  if (!out.scenarios) out.scenarios = [];
  if (!out.dependencies) out.dependencies = [];
  if (!out.artifact_refs) {
    out.artifact_refs = {
      design_refs: [],
      architecture_refs: [],
      implementation_refs: [],
      verification_refs: [],
    };
  }
  if (!out.provider_mapping) out.provider_mapping = [];
  if (!out.provider_metadata) out.provider_metadata = {};
  if (!out.comments) out.comments = [];
  if (!out.source_turn_ids) out.source_turn_ids = [];
  if (!out.created_at) out.created_at = now;
  if (!out.updated_at) out.updated_at = now;
  if (!out.version) out.version = 1;

  // Convert acceptance_criteria string[] -> object[]
  const ac = out.acceptance_criteria;
  if (!ac) {
    out.acceptance_criteria = [];
  } else if (Array.isArray(ac) && ac.length > 0 && typeof ac[0] === "string") {
    out.acceptance_criteria = ac.map((statement) => ({
      id: shortId("ac"),
      statement,
      format: "plain",
    }));
  }
  return out;
}

let migrated = 0;
for (const type of TYPES) {
  const dir = join(ROOT, type);
  for (const name of readdirSync(dir)) {
    if (!name.endsWith(".json")) continue;
    const path = join(dir, name);
    const raw = JSON.parse(readFileSync(path, "utf8"));
    const canonical = toCanonical(raw);
    writeFileSync(path, JSON.stringify(canonical, null, 2));
    migrated++;
  }
}
console.log(`Migrated ${migrated} tickets.`);
