#!/usr/bin/env node

import { spawn } from "node:child_process";
import { randomBytes, randomUUID } from "node:crypto";
import {
  access,
  mkdir,
  mkdtemp,
  readFile,
  rm,
  writeFile,
} from "node:fs/promises";
import { constants } from "node:fs";
import { createServer } from "node:net";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { deflateSync, inflateRawSync } from "node:zlib";

const FRONTEND_DIR = path.resolve(
  path.dirname(fileURLToPath(import.meta.url)),
  "..",
);
const ROOT_DIR = path.resolve(FRONTEND_DIR, "..");
const BACKEND_PORT = 8080;
const FRONTEND_PORT = 5173;
const FRONTEND_URL = `http://127.0.0.1:${FRONTEND_PORT}`;
const BACKEND_URL = `http://127.0.0.1:${BACKEND_PORT}`;
const SYNTHETIC_TILE_ORIGIN = "https://tile.openstreetmap.org";
const TILE_FAILURE_EVIDENCE_LIMIT = 12;
const STARTUP_TIMEOUT_MS = 90_000;
const POLL_INTERVAL_MS = 250;
const JAVA_INTEGER_MAX = 2_147_483_647;
const FLIGHT_EXPORT_HEADERS = [
  "key",
  "pilotKey",
  "airfieldKey",
  "modelKey",
  "batteryKeys",
  "takeoffAt",
  "durationSeconds",
  "takeoffLandingCount",
  "event",
  "eventIsNull",
  "batteryConnectionMode",
  "pilotName",
  "airfieldName",
  "modelName",
  "batteryNames",
];

const GUIDE_MASTER_KEYS = Object.freeze({
  manager: "pilot-manager",
  pilots: Object.freeze({ primary: "pilot-mara", shared: "pilot-eva" }),
  models: Object.freeze({ plane: "model-apprentice", drone: "model-mini" }),
  batteries: Object.freeze({
    primary: "battery-mara-guide",
    shared: "battery-eva-guide",
  }),
  airfields: Object.freeze({
    shared: "amstetten",
    guide: "fictional-graz-guide",
  }),
});

function requiredMasterRecord(seed, collection, key) {
  const records = seed?.[collection];
  if (!Array.isArray(records))
    throw new Error(
      `The development seed is missing the required ${collection} collection.`,
    );
  const matches = records.filter((record) => record?.key === key);
  if (matches.length !== 1) {
    throw new Error(
      `The development seed must contain exactly one ${collection} entry with key "${key}".`,
    );
  }
  return matches[0];
}

function diagnosticUrl(value) {
  if (typeof value !== "string") return null;
  try {
    const parsed = new URL(value);
    return `${parsed.origin}${parsed.pathname}`;
  } catch {
    return null;
  }
}

function requestInitiatorSummary(initiator) {
  const frames = initiator?.stack?.callFrames ?? [];
  return {
    type: initiator?.type ?? null,
    url: diagnosticUrl(initiator?.url),
    stackFrames: frames.slice(0, 6).map((frame) => ({
      functionName: frame.functionName || null,
      url: diagnosticUrl(frame.url),
      lineNumber: Number.isInteger(frame.lineNumber)
        ? frame.lineNumber
        : null,
    })),
  };
}

function redactDiagnosticText(value) {
  if (typeof value !== "string") return null;
  return value
    .replace(/\bBearer\s+[A-Za-z0-9._~-]+/giu, "Bearer [redacted]")
    .replace(
      /(["']?(?:password|token|authorization|cookie|secret)["']?\s*[:=]\s*["']?)[^"',\s}]+/giu,
      "$1[redacted]",
    )
    .replace(/([?&][^=&#\s]+)=([^&#\s]*)/gu, "$1=[redacted]")
    .slice(0, 400);
}

function requireMasterString(
  value,
  collection,
  key,
  field,
  maximumLength = 120,
) {
  if (typeof value !== "string" || value.trim() === "") {
    throw new Error(
      `The development seed ${collection} entry "${key}" has a missing or malformed ${field}.`,
    );
  }
  if (value.length > maximumLength) {
    throw new Error(
      `The development seed ${collection} entry "${key}" has a missing or malformed ${field}.`,
    );
  }
  return value;
}

function requireMasterNumber(value, collection, key, field, minimum, maximum) {
  if (
    typeof value !== "number" ||
    !Number.isFinite(value) ||
    value < minimum ||
    value > maximum
  ) {
    throw new Error(
      `The development seed ${collection} entry "${key}" has a missing or malformed ${field}.`,
    );
  }
  return value;
}

function requireMasterInteger(value, collection, key, field, minimum) {
  if (!Number.isInteger(value) || value < minimum || value > JAVA_INTEGER_MAX) {
    throw new Error(
      `The development seed ${collection} entry "${key}" has a missing or malformed ${field}.`,
    );
  }
  return value;
}

function decimalScaleAtMostTwo(value, rawNumber) {
  const numericText = rawNumber ?? String(value);
  const parts = /^-?(?:0|[1-9]\d*)(?:\.(\d+))?(?:[eE]([+-]?\d+))?$/u.exec(
    numericText,
  );
  if (!parts) return false;
  const fractionDigits = BigInt(parts[1]?.length ?? 0);
  const exponent = BigInt(parts[2] ?? 0);
  return fractionDigits - exponent <= 2n;
}

function requireMasterDecimal(
  value,
  collection,
  key,
  field,
  minimum,
  maximum,
  rawNumber,
) {
  requireMasterNumber(value, collection, key, field, minimum, maximum);
  if (!decimalScaleAtMostTwo(value, rawNumber)) {
    throw new Error(
      `The development seed ${collection} entry "${key}" has a missing or malformed ${field}.`,
    );
  }
  return value;
}

function requireMasterRelation(actual, expected, collection, key, field) {
  if (
    !Array.isArray(actual) ||
    actual.length !== expected.length ||
    new Set(actual).size !== actual.length ||
    expected.some((value) => !actual.includes(value))
  ) {
    throw new Error(
      `The development seed ${collection} entry "${key}" has missing, duplicate, or unexpected ${field}.`,
    );
  }
}

function projectPilot(seed, key) {
  const pilot = requiredMasterRecord(seed, "pilots", key);
  return {
    key,
    name: requireMasterString(pilot.name, "pilots", key, "name"),
    managerKeys: pilot.managerKeys,
  };
}

function projectModel(seed, key, type, pilotKeys) {
  const model = requiredMasterRecord(seed, "models", key);
  const name = requireMasterString(model.name, "models", key, "name");
  if (model.type !== type || model.status !== "READY") {
    throw new Error(
      `The development seed models entry "${key}" has an unexpected type or status.`,
    );
  }
  requireMasterRelation(
    model.pilotKeys,
    pilotKeys,
    "models",
    key,
    "pilot relationships",
  );
  return {
    name,
    type,
    status: model.status,
    statusLabel: "Ready",
    label: type === "PLANE" ? "Plane" : "Drone",
  };
}

function projectBattery(seed, key, pilotKey, rawNumberLexemes) {
  const battery = requiredMasterRecord(seed, "batteries", key);
  if (
    battery.pilotKey !== pilotKey ||
    battery.status !== "ACTIVE" ||
    battery.cycles !== 0
  ) {
    throw new Error(
      `The development seed batteries entry "${key}" has an unexpected owner or starting state.`,
    );
  }
  const cellCount = requireMasterInteger(
    battery.cellCount,
    "batteries",
    key,
    "cellCount",
    1,
  );
  const numberFields = rawNumberLexemes?.get(battery);
  const capacity = requireMasterDecimal(
    battery.capacity,
    "batteries",
    key,
    "capacity",
    0.01,
    99999999.99,
    numberFields?.get("capacity"),
  );
  const cRating = requireMasterDecimal(
    battery.cRating,
    "batteries",
    key,
    "cRating",
    0.01,
    999999.99,
    numberFields?.get("cRating"),
  );
  const purchaseDate = requireMasterString(
    battery.purchaseDate,
    "batteries",
    key,
    "purchaseDate",
  );
  const parsedDate = new Date(`${purchaseDate}T00:00:00Z`);
  if (
    !/^\d{4}-\d{2}-\d{2}$/u.test(purchaseDate) ||
    Number.isNaN(parsedDate.valueOf()) ||
    parsedDate.toISOString().slice(0, 10) !== purchaseDate
  ) {
    throw new Error(
      `The development seed batteries entry "${key}" has a malformed purchaseDate.`,
    );
  }
  return {
    name: requireMasterString(battery.name, "batteries", key, "name"),
    cellCount,
    capacity,
    cRating,
    purchaseDate,
  };
}

function projectGuideExamplesWithRawNumbers(seed, rawNumberLexemes) {
  if (!seed || typeof seed !== "object" || Array.isArray(seed)) {
    throw new Error(
      "The development seed root for user-guide examples is malformed.",
    );
  }
  const manager = requiredMasterRecord(
    seed,
    "users",
    GUIDE_MASTER_KEYS.manager,
  );
  if (manager.role !== "PILOT") {
    throw new Error(
      "The development seed guide manager entry has an unexpected role.",
    );
  }
  const mara = projectPilot(seed, GUIDE_MASTER_KEYS.pilots.primary);
  const eva = projectPilot(seed, GUIDE_MASTER_KEYS.pilots.shared);
  for (const pilot of [mara, eva]) {
    requireMasterRelation(
      pilot.managerKeys,
      [GUIDE_MASTER_KEYS.manager],
      "pilots",
      pilot.key,
      "manager relationships",
    );
  }
  const amstetten = requiredMasterRecord(
    seed,
    "airfields",
    GUIDE_MASTER_KEYS.airfields.shared,
  );
  const guideField = requiredMasterRecord(
    seed,
    "airfields",
    GUIDE_MASTER_KEYS.airfields.guide,
  );
  const plane = projectModel(seed, GUIDE_MASTER_KEYS.models.plane, "PLANE", [
    mara.key,
  ]);
  const drone = projectModel(seed, GUIDE_MASTER_KEYS.models.drone, "DRONE", [
    mara.key,
    eva.key,
  ]);
  const primaryBattery = projectBattery(
    seed,
    GUIDE_MASTER_KEYS.batteries.primary,
    mara.key,
    rawNumberLexemes,
  );
  const sharedBattery = projectBattery(
    seed,
    GUIDE_MASTER_KEYS.batteries.shared,
    eva.key,
    rawNumberLexemes,
  );
  const sharedCoordinates = {
    latitude: requireMasterNumber(
      amstetten.latitude,
      "airfields",
      GUIDE_MASTER_KEYS.airfields.shared,
      "latitude",
      -90,
      90,
    ),
    longitude: requireMasterNumber(
      amstetten.longitude,
      "airfields",
      GUIDE_MASTER_KEYS.airfields.shared,
      "longitude",
      -180,
      180,
    ),
  };
  const guideCoordinates = {
    latitude: requireMasterNumber(
      guideField.latitude,
      "airfields",
      GUIDE_MASTER_KEYS.airfields.guide,
      "latitude",
      -90,
      90,
    ),
    longitude: requireMasterNumber(
      guideField.longitude,
      "airfields",
      GUIDE_MASTER_KEYS.airfields.guide,
      "longitude",
      -180,
      180,
    ),
  };
  const uniqueNames = [
    mara.name,
    eva.name,
    plane.name,
    drone.name,
    "HobbyZone AeroScout S 1.1m RTF",
    "DJI Air 3S",
    primaryBattery.name,
    sharedBattery.name,
    "Sophie Brandt",
    "Martin Koller",
    "Hanna Neumann",
    "Franziska Hofer",
    "Anja Berger",
    "Paul Eichenberger",
    "Klara Linden",
    "Tobias Winter",
    "Nina Albrecht",
    "Felix Maurer",
    "Ella Steinbach",
    "Jakob Stern",
    "Sofia Kastner",
    "Leon Auer",
    "Greta Fink",
    "Elias Baumgartner",
    "Laura Holler",
    "Simon Leitner",
    "Mira Pichler",
    "David Kern",
    "Lena Gruber",
    "Noah Seidl",
    "Emma Reiter",
    "Jonas Brandl",
    "Anna Hofstetter",
    requireMasterString(
      amstetten.name,
      "airfields",
      GUIDE_MASTER_KEYS.airfields.shared,
      "name",
    ),
    requireMasterString(
      guideField.name,
      "airfields",
      GUIDE_MASTER_KEYS.airfields.guide,
      "name",
    ),
  ];
  if (new Set(uniqueNames).size !== uniqueNames.length) {
    throw new Error(
      "The development seed required guide entries contain ambiguous duplicate names.",
    );
  }
  return Object.freeze({
    pilot: Object.freeze({
      primary: mara.name,
      shared: eva.name,
      uiFirst: "Sophie Brandt",
      uiSecond: "Martin Koller",
      foreignControl: "Hanna Neumann",
      unselectedControl: "Franziska Hofer",
      guideRegistration: "SYN-GUIDE-01",
      supporting: Object.freeze([
        "Anja Berger",
        "Paul Eichenberger",
        "Klara Linden",
        "Tobias Winter",
        "Nina Albrecht",
        "Felix Maurer",
        "Ella Steinbach",
        "Jakob Stern",
        "Sofia Kastner",
        "Leon Auer",
        "Greta Fink",
        "Elias Baumgartner",
        "Laura Holler",
        "Simon Leitner",
        "Mira Pichler",
        "David Kern",
        "Lena Gruber",
        "Noah Seidl",
        "Emma Reiter",
        "Jonas Brandl",
        "Anna Hofstetter",
      ]),
    }),
    models: Object.freeze({
      plane: Object.freeze(plane),
      drone: Object.freeze(drone),
      sharedWorkflow: Object.freeze({
        name: "HobbyZone AeroScout S 1.1m RTF",
        type: "PLANE",
        label: "Plane",
      }),
      unmanaged: Object.freeze({
        name: "DJI Air 3S",
        type: "DRONE",
        label: "Drone",
      }),
    }),
    batteries: Object.freeze({
      primary: Object.freeze(primaryBattery),
      shared: Object.freeze(sharedBattery),
    }),
    airfields: Object.freeze({
      shared: Object.freeze({
        name: requireMasterString(
          amstetten.name,
          "airfields",
          GUIDE_MASTER_KEYS.airfields.shared,
          "name",
        ),
        coordinates: Object.freeze(sharedCoordinates),
      }),
      guide: Object.freeze({
        name: requireMasterString(
          guideField.name,
          "airfields",
          GUIDE_MASTER_KEYS.airfields.guide,
          "name",
        ),
        createdCoordinates: Object.freeze({
          latitude: 47.07,
          longitude: 15.44,
        }),
        editedCoordinates: Object.freeze(guideCoordinates),
      }),
    }),
  });
}

export function projectGuideExamples(seed) {
  return projectGuideExamplesWithRawNumbers(seed);
}

function containsString(value, candidate) {
  if (typeof value === "string") return value.includes(candidate);
  if (Array.isArray(value))
    return value.some((entry) => containsString(entry, candidate));
  if (value && typeof value === "object") {
    return Object.values(value).some((entry) =>
      containsString(entry, candidate),
    );
  }
  return false;
}

function parseSeedWithNumberLexemes(source) {
  const original = JSON.parse(source);
  let markerPrefix = "\u0000flightlog-raw-json-number-";
  while (containsString(original, markerPrefix)) markerPrefix += "_";

  const numericLexemes = new Map();
  const numberPattern = /-?(?:0|[1-9]\d*)(?:\.\d+)?(?:[eE][+-]?\d+)?/y;
  let transformed = "";
  let index = 0;
  while (index < source.length) {
    if (source[index] === '"') {
      const start = index++;
      while (index < source.length) {
        if (source[index] === "\\") {
          index += 2;
        } else if (source[index++] === '"') {
          break;
        }
      }
      transformed += source.slice(start, index);
    } else if (
      source[index] === "-" ||
      (source[index] >= "0" && source[index] <= "9")
    ) {
      numberPattern.lastIndex = index;
      const match = numberPattern.exec(source);
      if (!match)
        throw new Error(
          "The development seed could not be read as valid JSON for user-guide examples.",
        );
      const marker = `${markerPrefix}${numericLexemes.size}`;
      numericLexemes.set(marker, match[0]);
      transformed += JSON.stringify(marker);
      index = numberPattern.lastIndex;
    } else {
      transformed += source[index];
      index += 1;
    }
  }

  const seed = JSON.parse(transformed);
  const rawNumberLexemes = new WeakMap();
  const restore = (value) => {
    if (Array.isArray(value)) {
      for (let itemIndex = 0; itemIndex < value.length; itemIndex += 1) {
        const item = value[itemIndex];
        if (typeof item === "string" && numericLexemes.has(item))
          value[itemIndex] = Number(numericLexemes.get(item));
        else restore(item);
      }
      return;
    }
    if (!value || typeof value !== "object") return;
    let fields;
    for (const [field, item] of Object.entries(value)) {
      if (typeof item === "string" && numericLexemes.has(item)) {
        value[field] = Number(numericLexemes.get(item));
        fields ??= new Map();
        fields.set(field, numericLexemes.get(item));
      } else {
        restore(item);
      }
    }
    if (fields) rawNumberLexemes.set(value, fields);
  };
  restore(seed);
  return { seed, rawNumberLexemes };
}

export async function loadGuideExamples(
  seedPath = path.join(ROOT_DIR, "backend/src/main/resources/dev/seed.json"),
) {
  let contents;
  try {
    contents = await readFile(seedPath, "utf8");
  } catch {
    throw new Error(
      "The tracked development seed could not be read for user-guide examples.",
    );
  }
  try {
    const { seed, rawNumberLexemes } = parseSeedWithNumberLexemes(contents);
    return projectGuideExamplesWithRawNumbers(seed, rawNumberLexemes);
  } catch (error) {
    if (error instanceof SyntaxError) {
      throw new Error(
        "The tracked development seed could not be read as valid JSON for user-guide examples.",
      );
    }
    throw error;
  }
}

// Only this bounded, non-credential projection is available to the guide journey.
export const GUIDE_EXAMPLES = await loadGuideExamples();

export function guideBatteryChargeCellIndices(projection) {
  const battery = projection?.batteries?.primary;
  if (
    !battery ||
    !Number.isInteger(battery.cellCount) ||
    battery.cellCount < 1
  ) {
    throw new Error(
      "The development seed guide battery has a missing or malformed cellCount.",
    );
  }
  return Array.from({ length: battery.cellCount }, (_, index) => index + 1);
}

function crc32(buffer) {
  let crc = 0xffffffff;
  for (const byte of buffer) {
    crc ^= byte;
    for (let bit = 0; bit < 8; bit += 1)
      crc = (crc >>> 1) ^ (crc & 1 ? 0xedb88320 : 0);
  }
  return (crc ^ 0xffffffff) >>> 0;
}

function pngChunk(name, data) {
  const type = Buffer.from(name);
  const length = Buffer.alloc(4);
  length.writeUInt32BE(data.length);
  const checksum = Buffer.alloc(4);
  checksum.writeUInt32BE(crc32(Buffer.concat([type, data])));
  return Buffer.concat([length, type, data, checksum]);
}

function createSyntheticMapTile() {
  const width = 256;
  const height = 256;
  const rowLength = width * 4 + 1;
  const pixels = Buffer.alloc(rowLength * height);
  for (let y = 0; y < height; y += 1) {
    const row = y * rowLength;
    pixels[row] = 0;
    for (let x = 0; x < width; x += 1) {
      const grid = x % 32 === 0 || y % 32 === 0;
      const offset = row + 1 + x * 4;
      pixels[offset] = grid ? 177 : 214;
      pixels[offset + 1] = grid ? 198 : 226;
      pixels[offset + 2] = grid ? 182 : 203;
      pixels[offset + 3] = 255;
    }
  }
  const header = Buffer.alloc(13);
  header.writeUInt32BE(width, 0);
  header.writeUInt32BE(height, 4);
  header[8] = 8;
  header[9] = 6;
  const signature = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);
  return Buffer.concat([
    signature,
    pngChunk("IHDR", header),
    pngChunk("IDAT", deflateSync(pixels)),
    pngChunk("IEND", Buffer.alloc(0)),
  ]).toString("base64");
}

const SYNTHETIC_MAP_TILE = createSyntheticMapTile();
export const FULL_APPLICATION_CAPTURE_NAMES = Object.freeze([
  "admin-users-access-desktop",
  "admin-manager-assignments-desktop",
  "admin-airfield-record-desktop",
  "pilot-profile-record-desktop",
  "viewer-pilot-record-desktop",
  "viewer-airfield-record-desktop",
]);

export const CAPTURE_INVENTORY = [
  {
    name: "admin-users-access-desktop",
    role: "ADMIN",
    route: "/users",
    scenario: "account roles",
    scope: "application",
    target: "tbody tr",
    guides: ["admin"],
  },
  {
    name: "admin-manager-assignments-desktop",
    role: "ADMIN",
    route: "/users",
    scenario: "manager assignments",
    scope: "application",
    target: ".assignment-row",
    guides: ["admin"],
  },
  {
    name: "admin-airfields-register-desktop",
    role: "ADMIN",
    route: "/airfields",
    scenario: "shared airfield create",
    scope: "workspace",
    target: ".table-shell",
    guides: ["admin"],
  },
  {
    name: "admin-airfield-record-desktop",
    role: "ADMIN",
    route: "/airfields/:id",
    scenario: "shared airfield edit",
    scope: "application",
    target: ".detail-grid",
    guides: ["admin"],
  },
  {
    name: "admin-data-transfer-desktop",
    role: "ADMIN",
    route: "/data-transfer",
    scenario: "sensitive complete JSON backup",
    scope: "safe",
    target: ".backup-warning",
    crop: [".backup-warning"],
    guides: ["admin"],
  },
  {
    name: "admin-flight-import-desktop",
    role: "ADMIN",
    route: "/flights",
    scenario: "scoped replacement preview",
    scope: "workspace",
    target: ".flight-import",
    guides: ["admin"],
  },
  {
    name: "admin-pilot-profile-edit-form",
    role: "ADMIN",
    route: "/pilots/:id",
    scenario: "pilot profile edit form",
    scope: "workspace",
    target: ".edit-panel form",
    guides: ["admin"],
  },
  {
    name: "admin-pilot-profile-record",
    role: "ADMIN",
    route: "/pilots/:id",
    scenario: "saved pilot profile",
    scope: "workspace",
    target: ".detail-grid",
    guides: ["admin"],
  },
  {
    name: "admin-model-create-form",
    role: "ADMIN",
    route: "/models",
    scenario: "model creation form",
    scope: "workspace",
    target: "form.modal-body",
    viewportClip: true,
    scrollablePanelCapture: true,
    guides: ["admin"],
  },
  {
    name: "admin-model-edit-form",
    role: "ADMIN",
    route: "/models/:id",
    scenario: "model edit form",
    scope: "workspace",
    target: ".edit-panel form",
    guides: ["admin"],
  },
  {
    name: "admin-model-record",
    role: "ADMIN",
    route: "/models/:id",
    scenario: "saved model and status",
    scope: "safe",
    target: ".detail-grid",
    crop: [".detail-heading .status-chip", ".detail-grid"],
    guides: ["admin"],
  },
  {
    name: "admin-battery-create-form",
    role: "ADMIN",
    route: "/batteries",
    scenario: "battery creation form",
    scope: "workspace",
    target: "form.modal-body",
    guides: ["admin"],
  },
  {
    name: "admin-battery-charge-form",
    role: "ADMIN",
    route: "/batteries/:id",
    scenario: "battery charge form",
    scope: "workspace",
    target: ".charge-panel form",
    guides: ["admin"],
  },
  {
    name: "admin-battery-record",
    role: "ADMIN",
    route: "/batteries/:id",
    scenario: "saved battery charge and retirement",
    scope: "safe",
    target: ".charge-list",
    crop: [".detail-heading .status-chip", ".detail-grid", ".charge-list"],
    guides: ["admin"],
  },
  {
    name: "admin-flight-create-form",
    role: "ADMIN",
    route: "/flights",
    scenario: "flight creation form",
    scope: "workspace",
    target: "form.modal-body",
    viewportClip: true,
    scrollablePanelCapture: true,
    guides: ["admin"],
  },
  {
    name: "admin-flight-correction-form",
    role: "ADMIN",
    route: "/flights/:id",
    scenario: "flight correction form",
    scope: "row",
    target: ".edit-panel form",
    guides: ["admin"],
  },
  {
    name: "admin-flight-record",
    role: "ADMIN",
    route: "/flights/:id",
    scenario: "saved flight correction",
    scope: "safe",
    target: ".detail-grid",
    crop: [".detail-grid"],
    guides: ["admin"],
  },
  {
    name: "admin-maintenance-form",
    role: "ADMIN",
    route: "/models/:id",
    scenario: "maintenance creation form",
    scope: "workspace",
    target: ".maintenance-form",
    guides: ["admin"],
  },
  {
    name: "admin-comment-form",
    role: "ADMIN",
    route: "/models/:id",
    scenario: "model comment form",
    scope: "safe",
    target: ".comment-form",
    crop: [".comment-form"],
    guides: ["admin"],
  },
  {
    name: "admin-maintenance-record",
    role: "ADMIN",
    route: "/models/:id",
    scenario: "saved maintenance and comment",
    scope: "safe",
    target: ".maintenance-list",
    crop: [
      ".detail-heading",
      ".maintenance-list .maintenance-row",
      ".detail-lower-grid > section:first-child .activity-copy span",
    ],
    documentRegionCapture: true,
    guides: ["admin"],
  },
  {
    name: "admin-airfield-create-form",
    role: "ADMIN",
    route: "/airfields",
    scenario: "airfield creation form",
    scope: "workspace",
    target: "form.modal-body",
    guides: ["admin"],
  },
  {
    name: "admin-airfield-edit-form",
    role: "ADMIN",
    route: "/airfields/:id",
    scenario: "airfield edit form",
    scope: "workspace",
    target: ".edit-panel form",
    guides: ["admin"],
  },
  {
    name: "admin-account-role-form",
    role: "ADMIN",
    route: "/users",
    scenario: "account role change form",
    scope: "row",
    target: "tbody tr",
    guides: ["admin"],
  },
  {
    name: "admin-manager-assignment-form",
    role: "ADMIN",
    route: "/users",
    scenario: "pilot manager assignment form",
    scope: "row",
    target: ".assignment-row",
    guides: ["admin"],
  },
  {
    name: "admin-json-merge-preview",
    role: "ADMIN",
    route: "/data-transfer",
    scenario: "JSON merge preview",
    scope: "workspace",
    target: ".preview-result",
    guides: ["admin"],
  },
  {
    name: "admin-json-replace-preview",
    role: "ADMIN",
    route: "/data-transfer",
    scenario: "JSON replace preview",
    scope: "workspace",
    target: ".preview-result",
    guides: ["admin"],
  },
  {
    name: "pilot-profile-record-desktop",
    role: "PILOT",
    route: "/pilots/:id",
    scenario: "managed profile edit",
    scope: "application",
    target: ".detail-grid",
    guides: ["pilot"],
  },
  {
    name: "pilot-profile-edit-form",
    role: "PILOT",
    route: "/pilots/:id",
    scenario: "managed profile edit form",
    scope: "workspace",
    target: ".edit-panel form",
    guides: ["pilot"],
  },
  {
    name: "pilot-model-register-desktop",
    role: "PILOT",
    route: "/models",
    scenario: "model create",
    scope: "workspace",
    target: ".table-shell",
    guides: ["pilot"],
  },
  {
    name: "pilot-model-create-form",
    role: "PILOT",
    route: "/models",
    scenario: "model creation form",
    scope: "workspace",
    target: "form.modal-body",
    viewportClip: true,
    scrollablePanelCapture: true,
    guides: ["pilot"],
  },
  {
    name: "pilot-model-edit-form",
    role: "PILOT",
    route: "/models/:id",
    scenario: "model edit form",
    scope: "workspace",
    target: ".edit-panel form",
    guides: ["pilot"],
  },
  {
    name: "pilot-model-record-desktop",
    role: "PILOT",
    route: "/models/:id",
    scenario: "model edit and status",
    scope: "workspace",
    target: ".detail-grid",
    guides: ["pilot"],
  },
  {
    name: "pilot-flights-register-desktop",
    role: "PILOT",
    route: "/flights",
    scenario: "flight record",
    scope: "workspace",
    target: ".table-shell",
    guides: ["pilot"],
  },
  {
    name: "pilot-flight-create-form",
    role: "PILOT",
    route: "/flights",
    scenario: "flight creation form",
    scope: "workspace",
    target: "form.modal-body",
    viewportClip: true,
    scrollablePanelCapture: true,
    guides: ["pilot"],
  },
  {
    name: "pilot-flight-correction-form",
    role: "PILOT",
    route: "/flights/:id",
    scenario: "flight correction form",
    scope: "workspace",
    target: ".edit-panel form",
    guides: ["pilot"],
  },
  {
    name: "pilot-flight-record-desktop",
    role: "PILOT",
    route: "/flights/:id",
    scenario: "saved corrected flight",
    scope: "workspace",
    target: ".detail-grid",
    guides: ["pilot"],
  },
  {
    name: "pilot-flight-export-controls",
    role: "PILOT",
    route: "/flights",
    scenario: "flight export controls",
    scope: "workspace",
    target: ".flight-export-controls",
    guides: ["pilot"],
  },
  {
    name: "pilot-flight-import-desktop",
    role: "PILOT",
    route: "/flights",
    scenario: "managed-pilot scoped replacement preview",
    scope: "workspace",
    target: ".flight-import",
    guides: ["pilot"],
  },
  {
    name: "pilot-batteries-register-desktop",
    role: "PILOT",
    route: "/batteries",
    scenario: "battery retirement",
    scope: "workspace",
    target: ".table-shell",
    guides: ["pilot"],
  },
  {
    name: "pilot-battery-create-form",
    role: "PILOT",
    route: "/batteries",
    scenario: "battery creation form",
    scope: "workspace",
    target: "form.modal-body",
    viewportClip: true,
    guides: ["pilot"],
  },
  {
    name: "pilot-battery-charge-form",
    role: "PILOT",
    route: "/batteries/:id",
    scenario: "battery charge form",
    scope: "safe",
    target: ".charge-panel form",
    crop: [".charge-panel"],
    guides: ["pilot"],
  },
  {
    name: "pilot-battery-record-desktop",
    role: "PILOT",
    route: "/batteries/:id",
    scenario: "battery charge and retirement",
    scope: "safe",
    target: ".charge-list",
    crop: [".detail-heading", ".detail-grid", ".charge-list"],
    guides: ["pilot"],
  },
  {
    name: "pilot-maintenance-form",
    role: "PILOT",
    route: "/models/:id",
    scenario: "maintenance creation form",
    scope: "workspace",
    target: ".maintenance-form",
    guides: ["pilot"],
  },
  {
    name: "pilot-comment-form",
    role: "PILOT",
    route: "/models/:id",
    scenario: "model comment form",
    scope: "safe",
    target: ".comment-form",
    crop: [".comment-form"],
    guides: ["pilot"],
  },
  {
    name: "pilot-maintenance-note-form",
    role: "PILOT",
    route: "/models/:id",
    scenario: "maintenance note form",
    scope: "workspace",
    target: ".entry-comment",
    guides: ["pilot"],
  },
  {
    name: "pilot-maintenance-record-desktop",
    role: "PILOT",
    route: "/models/:id",
    scenario: "maintenance and comments",
    scope: "safe",
    target: ".maintenance-list",
    crop: [
      ".detail-heading",
      ".maintenance-list .maintenance-row",
      {
        selector:
          ".maintenance-list .entry-activity .entry-event:first-child span",
        pad: 6,
        scale: 2,
      },
      {
        selector: ".detail-lower-grid > section:first-child .activity-copy span",
        pad: 6,
        scale: 2,
      },
    ],
    documentRegionCapture: true,
    guides: ["pilot"],
  },
  {
    name: "pilot-airfields-register-desktop",
    role: "PILOT",
    route: "/airfields",
    scenario: "airfield register with create control",
    scope: "workspace",
    target: ".table-shell",
    guides: ["pilot"],
  },
  {
    name: "viewer-pilots-register-desktop",
    role: "VIEWER",
    route: "/pilots",
    scenario: "permitted pilot register",
    scope: "workspace",
    target: ".table-shell",
    guides: ["viewer"],
  },
  {
    name: "viewer-pilot-record-desktop",
    role: "VIEWER",
    route: "/pilots/:id",
    scenario: "permitted pilot record",
    scope: "application",
    target: ".detail-grid",
    guides: ["viewer"],
  },
  {
    name: "viewer-model-register-desktop",
    role: "VIEWER",
    route: "/models",
    scenario: "permitted model register",
    scope: "workspace",
    target: ".table-shell",
    guides: ["viewer"],
  },
  {
    name: "viewer-model-record-desktop",
    role: "VIEWER",
    route: "/models/:id",
    scenario: "permitted model record",
    scope: "workspace",
    target: ".detail-grid",
    guides: ["viewer"],
  },
  {
    name: "viewer-airfields-register-desktop",
    role: "VIEWER",
    route: "/airfields",
    scenario: "shared read-only airfields register",
    scope: "workspace",
    target: ".table-shell",
    guides: ["viewer"],
  },
  {
    name: "viewer-airfield-record-desktop",
    role: "VIEWER",
    route: "/airfields/:id",
    scenario: "permitted airfield record",
    scope: "application",
    target: ".detail-grid",
    guides: ["viewer"],
  },
  {
    name: "viewer-flights-register-desktop",
    role: "VIEWER",
    route: "/flights",
    scenario: "permitted flight register",
    scope: "workspace",
    target: ".table-shell",
    guides: ["viewer"],
  },
  {
    name: "viewer-flight-record-desktop",
    role: "VIEWER",
    route: "/flights/:id",
    scenario: "permitted flight record",
    scope: "workspace",
    target: ".detail-grid",
    guides: ["viewer"],
  },
  {
    name: "viewer-flight-export-controls",
    role: "VIEWER",
    route: "/flights",
    scenario: "flight export controls",
    scope: "workspace",
    target: ".flight-export-controls",
    guides: ["viewer"],
  },
  {
    name: "viewer-comment-form",
    role: "VIEWER",
    route: "/models/:id",
    scenario: "supported model comment form",
    scope: "safe",
    target: ".comment-form",
    crop: [".comment-form"],
    guides: ["viewer"],
  },
  {
    name: "viewer-comment-record",
    role: "VIEWER",
    route: "/models/:id",
    scenario: "saved supported model comment",
    scope: "row",
    target: ".detail-lower-grid > section:first-child .activity-item",
    guides: ["viewer"],
  },
  {
    name: "viewer-batteries-register-desktop",
    role: "VIEWER",
    route: "/batteries",
    scenario: "permitted battery register",
    scope: "workspace",
    target: ".table-shell",
    guides: ["viewer"],
  },
  {
    name: "viewer-battery-record-desktop",
    role: "VIEWER",
    route: "/batteries/:id",
    scenario: "permitted charged battery record",
    scope: "safe",
    target: ".charge-list",
    crop: [".detail-heading", ".detail-grid", ".charge-list"],
    guides: ["viewer"],
  },
];

export function createGuideCaptureMap(inventory) {
  return Object.fromEntries(
    ["admin", "pilot", "viewer"].map((guideRole) => [
      guideRole,
      inventory
        .filter((capture) => capture.guides.includes(guideRole))
        .map((capture) => capture.name),
    ]),
  );
}

export const GUIDE_CAPTURE_MAP = Object.freeze(
  createGuideCaptureMap(CAPTURE_INVENTORY),
);

const CAPTURE_BY_NAME = new Map(
  CAPTURE_INVENTORY.map((capture) => [capture.name, capture]),
);

export function captureGeometry({
  scope,
  workspace,
  target,
  sidebar,
  viewport,
}) {
  const clip =
    scope === "row"
      ? {
          x: target.left - 5,
          y: target.top - 5,
          width: target.width + 10,
          height: target.height + 10,
        }
      : scope === "safe"
        ? {
            x: workspace.left,
            y: workspace.top,
            width: workspace.right - workspace.left,
            height: workspace.bottom - workspace.top,
          }
        : scope === "application"
          ? { x: 0, y: 0, width: viewport.width, height: viewport.height }
          : {
              x: workspace.left,
              y: 0,
              width: Math.min(workspace.right, viewport.width) - workspace.left,
              height: viewport.height,
            };
  if (
    clip.width <= 0 ||
    clip.height <= 0 ||
    clip.x < 0 ||
    clip.y < 0 ||
    clip.x + clip.width > viewport.width ||
    clip.y + clip.height > viewport.height
  ) {
    throw new Error(
      "The guide screenshot area was unavailable or outside the visible application workspace.",
    );
  }
  if (
    (scope === "workspace" &&
      (clip.x < sidebar.right || clip.height !== viewport.height)) ||
    (scope === "safe" && clip.x < sidebar.right) ||
    (scope === "application" &&
      (clip.x !== 0 ||
        clip.y !== 0 ||
        clip.width !== viewport.width ||
        clip.height !== viewport.height ||
        sidebar.right <= 0 ||
        sidebar.right > viewport.width))
  ) {
    throw new Error(
      "The wide guide screenshot would include account chrome or leave the application viewport.",
    );
  }
  const pad = 5;
  const highlight = {
    x: Math.max(1, target.left - clip.x - pad),
    y: Math.max(1, target.top - clip.y - pad),
    width: Math.min(clip.width - 2, target.width + 2 * pad),
    height: Math.min(clip.height - 2, target.height + 2 * pad),
  };
  if (highlight.x + highlight.width > clip.width - 1)
    highlight.width = clip.width - highlight.x - 1;
  if (highlight.y + highlight.height > clip.height - 1)
    highlight.height = clip.height - highlight.y - 1;
  if (highlight.width <= 0 || highlight.height <= 0) {
    throw new Error(
      "The highlighted task region was outside the captured workspace.",
    );
  }
  return { clip, highlight };
}

export function inspectCaptureElementVisibility(element, viewport) {
  const describe = (rect) =>
    rect
      ? {
          left: rect.left,
          top: rect.top,
          right: rect.right,
          bottom: rect.bottom,
        }
      : null;
  const rect = element?.getBoundingClientRect?.();
  const result = {
    visible: false,
    rect: describe(rect),
    clippedBy: [],
    reason: null,
  };
  if (!element || !rect || !element.getClientRects().length) {
    result.reason = "missing-layout-box";
    return result;
  }
  const view = element.ownerDocument?.defaultView;
  if (!view) {
    result.reason = "missing-document-view";
    return result;
  }
  const elementStyle = view.getComputedStyle(element);
  if (
    elementStyle.visibility === "hidden" ||
    elementStyle.visibility === "collapse"
  ) {
    result.reason = "hidden-style";
    result.clippedBy.push(
      element.id || element.className || element.tagName,
    );
    return result;
  }
  for (let ancestor = element; ancestor; ancestor = ancestor.parentElement) {
    const style = view.getComputedStyle(ancestor);
    if (
      style.display === "none" ||
      style.contentVisibility === "hidden" ||
      (style.opacity !== "" && Number(style.opacity) <= 0)
    ) {
      result.reason = "hidden-style";
      result.clippedBy.push(
        ancestor.id || ancestor.className || ancestor.tagName,
      );
      return result;
    }
    if (ancestor === element) continue;
    const overflowX = style.overflowX || style.overflow;
    const overflowY = style.overflowY || style.overflow;
    const ancestorRect = ancestor.getBoundingClientRect();
    const clientLeft = ancestorRect.left + ancestor.clientLeft;
    const clientTop = ancestorRect.top + ancestor.clientTop;
    const clientRight = clientLeft + ancestor.clientWidth;
    const clientBottom = clientTop + ancestor.clientHeight;
    const clipsX =
      ["auto", "scroll", "hidden", "clip"].includes(overflowX) &&
      (rect.left < clientLeft || rect.right > clientRight);
    const clipsY =
      ["auto", "scroll", "hidden", "clip"].includes(overflowY) &&
      (rect.top < clientTop || rect.bottom > clientBottom);
    if (clipsX || clipsY) {
      result.clippedBy.push(
        ancestor.id || ancestor.className || ancestor.tagName,
      );
    }
  }
  if (result.clippedBy.length) {
    result.reason = "clipped-by-ancestor";
    return result;
  }
  if (
    rect.left < 0 ||
    rect.top < 0 ||
    rect.right > viewport.width ||
    rect.bottom > viewport.height
  ) {
    result.reason = "outside-viewport";
    return result;
  }
  result.visible = true;
  return result;
}

export function addCaptureHighlight(
  document,
  { clip, highlight },
  id = "flightlog-guide-highlight",
) {
  if (document.getElementById(id))
    throw new Error("A guide highlight annotation is already present.");
  const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
  svg.id = id;
  svg.setAttribute("aria-hidden", "true");
  svg.setAttribute("data-guide-annotation", "true");
  Object.assign(svg.style, {
    position: "fixed",
    left: `${clip.x}px`,
    top: `${clip.y}px`,
    width: `${clip.width}px`,
    height: `${clip.height}px`,
    overflow: "visible",
    pointerEvents: "none",
    zIndex: "2147483647",
  });
  const outline = document.createElementNS(
    "http://www.w3.org/2000/svg",
    "rect",
  );
  outline.setAttribute("x", String(highlight.x));
  outline.setAttribute("y", String(highlight.y));
  outline.setAttribute("width", String(highlight.width));
  outline.setAttribute("height", String(highlight.height));
  outline.setAttribute("fill", "none");
  outline.setAttribute("stroke", "#c94d2b");
  outline.setAttribute("stroke-width", "3");
  outline.setAttribute("stroke-dasharray", "8 4");
  svg.append(outline);
  document.body.append(svg);
  return svg;
}

function containsIdentityToken(text, identity) {
  if (!identity) return false;
  let start = text.indexOf(identity);
  while (start !== -1) {
    const before = Array.from(text.slice(0, start)).at(-1);
    const after = Array.from(text.slice(start + identity.length))[0];
    const isIdentityCharacter = (character) =>
      character !== undefined && /[\p{L}\p{N}\p{M}_]/u.test(character);
    if (!isIdentityCharacter(before) && !isIdentityCharacter(after))
      return true;
    start = text.indexOf(identity, start + identity.length);
  }
  return false;
}

export function assertSafeCaptureText(
  name,
  text,
  identity,
  forbiddenCredentials = [],
  forbiddenIdentities = [],
) {
  if (identity && !text.includes(identity)) {
    throw new Error(
      `The ${name} capture region did not contain its expected synthetic task identity.`,
    );
  }
  if (forbiddenCredentials.some((value) => value && text.includes(value))) {
    throw new Error(
      `The ${name} capture region contained a forbidden credential.`,
    );
  }
  if (forbiddenIdentities.some((value) => containsIdentityToken(text, value))) {
    throw new Error(
      `The ${name} capture region contained a forbidden account identity.`,
    );
  }
  if (
    /\bBearer\s+[A-Za-z0-9._~-]{12,}|\beyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\b/u.test(
      text,
    )
  ) {
    throw new Error(
      `The ${name} capture region contained a credential-shaped value.`,
    );
  }
}

export function createCapturePrivacyArguments(
  scope,
  bootstrapUsername,
  forbiddenCredentials,
  captureName,
) {
  return {
    forbiddenCredentials,
    forbiddenIdentities:
      scope === "application" &&
      FULL_APPLICATION_CAPTURE_NAMES.includes(captureName)
        ? []
        : !bootstrapUsername
          ? []
          : [bootstrapUsername],
  };
}

export function createForbiddenCaptureText(
  adminPassword,
  adminToken,
  syntheticAccountPasswords = [],
) {
  return [adminPassword, adminToken, ...syntheticAccountPasswords];
}

export function collectVisibleCaptureText(document, roots, clip) {
  const nodeFilter = document.defaultView.NodeFilter;
  const elementNode = document.defaultView.Node.ELEMENT_NODE;
  const inlineDisplays = new Set([
    "inline",
    "contents",
    "inline-block",
    "inline-flex",
    "inline-grid",
  ]);
  const isWithinClip = (rect) =>
    rect.right > clip.left &&
    rect.left < clip.right &&
    rect.bottom > clip.top &&
    rect.top < clip.bottom;
  const visibleRects = (rects) => [...rects].filter(isWithinClip);
  const hasVisibleStyle = (element) => {
    const style = document.defaultView.getComputedStyle(element);
    return style.display !== "none" && style.visibility !== "hidden";
  };
  const isVisibleControl = (element) =>
    hasVisibleStyle(element) &&
    visibleRects(element.getClientRects()).length > 0;
  const touchesOnSameLine = (firstRects, secondRects) => {
    const first = firstRects.at(-1);
    const second = secondRects[0];
    const verticalOverlap =
      first && second
        ? Math.min(first.bottom, second.bottom) -
          Math.max(first.top, second.top)
        : 0;
    // Baseline-aligned mixed-font runs can have different tops but a shared bottom.
    return Boolean(
      first &&
      second &&
      verticalOverlap > 0 &&
      Math.abs(first.bottom - second.bottom) <= 1 &&
      (Math.abs(first.right - second.left) <= 1 ||
        Math.abs(first.left - second.right) <= 1),
    );
  };
  const blockContext = (element, root) => {
    let current = element;
    while (current && current !== root) {
      const display = document.defaultView.getComputedStyle(current).display;
      if (display && !inlineDisplays.has(display)) return current;
      current = current.parentElement;
    }
    return root;
  };
  const inputTypesWithoutRenderedText = new Set([
    "hidden",
    "checkbox",
    "radio",
    "image",
    "file",
    "color",
    "range",
  ]);
  let text = "";
  let previousBlock = null;
  let previousRects = [];
  const appendVisibleText = (value, block, rects) => {
    if (
      previousBlock &&
      block !== previousBlock &&
      !touchesOnSameLine(previousRects, rects)
    )
      text += "\n";
    text += value;
    previousBlock = block;
    previousRects = rects;
  };
  for (const root of roots) {
    const walker = document.createTreeWalker(
      root,
      nodeFilter.SHOW_ELEMENT | nodeFilter.SHOW_TEXT,
    );
    while (walker.nextNode()) {
      const node = walker.currentNode;
      if (node.nodeType === elementNode) {
        if (node.tagName !== "INPUT" && node.tagName !== "TEXTAREA") continue;
        if (
          node.tagName === "INPUT" &&
          inputTypesWithoutRenderedText.has(node.type)
        )
          continue;
        if (!node.value || !isVisibleControl(node)) continue;
        const block = blockContext(node, root);
        appendVisibleText(
          node.value,
          block,
          visibleRects(node.getClientRects()),
        );
        continue;
      }
      if (node.parentElement?.tagName === "TEXTAREA") continue;
      if (!node.textContent) continue;
      const range = document.createRange();
      range.selectNodeContents(node);
      const rects = visibleRects(range.getClientRects());
      if (!rects.length || !hasVisibleStyle(node.parentElement)) continue;
      const block = blockContext(node.parentElement, root);
      appendVisibleText(node.textContent, block, rects);
    }
    if (previousBlock) text += "\n";
    previousBlock = null;
    previousRects = [];
  }
  return text;
}

export function assertSyntheticApplicationAccounts(
  name,
  {
    sessionUsername,
    visibleAccountNames,
    listedUsernames = [],
    assignmentUsernames = [],
  },
  expectedUsernames,
  { completeUserList = false, expectedSessionUsername, bootstrapUsername } = {},
) {
  const expected = [...new Set(expectedUsernames)];
  const allowed = new Set(expected);
  const observed = [
    sessionUsername,
    ...visibleAccountNames,
    ...listedUsernames,
    ...assignmentUsernames,
  ];
  const syntheticBootstrap =
    /^(?:admin|(?:synthetic|test|bootstrap|flightlog-check)[-_][a-z0-9][a-z0-9_-]*)$/iu;
  if (
    !bootstrapUsername ||
    !syntheticBootstrap.test(bootstrapUsername) ||
    !allowed.has(bootstrapUsername)
  ) {
    throw new Error(
      `The ${name} application viewport had an unverified bootstrap account identity.`,
    );
  }
  if (
    !sessionUsername ||
    sessionUsername !== expectedSessionUsername ||
    !allowed.has(sessionUsername) ||
    visibleAccountNames.length !== 1 ||
    visibleAccountNames[0] !== sessionUsername ||
    observed.some((username) => !username || !allowed.has(username))
  ) {
    throw new Error(
      `The ${name} application viewport contained an unexpected or non-synthetic account identity.`,
    );
  }
  if (
    completeUserList &&
    (listedUsernames.length !== expected.length ||
      JSON.stringify([...listedUsernames].sort()) !==
        JSON.stringify([...expected].sort()))
  ) {
    throw new Error(
      `The ${name} application viewport did not contain exactly the isolated synthetic accounts.`,
    );
  }
}

function abortError(signal) {
  return signal?.reason instanceof Error
    ? signal.reason
    : new Error("Browser check interrupted.");
}

function checkAborted(signal) {
  if (signal?.aborted) throw abortError(signal);
}

function parseEnvFile(source) {
  const values = {};
  for (const line of source.split(/\r?\n/u)) {
    const match =
      /^\s*(?:export\s+)?([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*?)\s*$/u.exec(line);
    if (!match || match[1].startsWith("#")) continue;
    let value = match[2];
    if (
      (value.startsWith('"') && value.endsWith('"')) ||
      (value.startsWith("'") && value.endsWith("'"))
    ) {
      value = value.slice(1, -1);
    } else {
      value = value.replace(/\s+#.*$/u, "").trim();
    }
    values[match[1]] = value;
  }
  return values;
}

export async function readLocalConfig({
  env = process.env,
  rootDir = ROOT_DIR,
} = {}) {
  let fileValues = {};
  try {
    fileValues = parseEnvFile(
      await readFile(path.join(rootDir, ".env"), "utf8"),
    );
  } catch (error) {
    if (error?.code !== "ENOENT")
      throw new Error("Could not read the local application configuration.");
  }
  const value = (name) => env[name] || fileValues[name] || "";
  return {
    adminUsername: value("FLIGHTLOG_BOOTSTRAPADMIN_USERNAME"),
    adminPassword: value("FLIGHTLOG_BOOTSTRAPADMIN_PASSWORD"),
    childEnv: { ...fileValues, ...env },
  };
}

export function createBackendLaunchConfig(
  config,
  hostEnv = process.env,
  databaseName = randomBytes(12).toString("hex"),
) {
  const runtimeEnv = {};
  for (const name of [
    "PATH",
    "JAVA_HOME",
    "HOME",
    "USERPROFILE",
    "TMPDIR",
    "TMP",
    "TEMP",
    "LANG",
    "LC_ALL",
    "SYSTEMROOT",
    "GRADLE_USER_HOME",
  ]) {
    if (hostEnv[name]) runtimeEnv[name] = hostEnv[name];
  }
  const datasourceUrl = `jdbc:h2:mem:flightlog-browser-check-${databaseName};DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE`;
  const springArgs = [
    `--spring.datasource.url=${datasourceUrl}`,
    "--spring.datasource.username=sa",
    "--spring.datasource.password=",
    "--spring.datasource.driver-class-name=org.h2.Driver",
    "--spring.config.location=classpath:/application.yml",
    "--spring.profiles.active=",
  ];
  return {
    env: {
      ...runtimeEnv,
      SERVER_PORT: String(BACKEND_PORT),
      FLIGHTLOG_BOOTSTRAPADMIN_USERNAME: config.adminUsername,
      FLIGHTLOG_BOOTSTRAPADMIN_PASSWORD: config.adminPassword,
      ...(config.childEnv?.JWT_SECRET
        ? { JWT_SECRET: config.childEnv.JWT_SECRET }
        : {}),
      SPRING_DATASOURCE_URL: datasourceUrl,
      SPRING_DATASOURCE_USERNAME: "sa",
      SPRING_DATASOURCE_PASSWORD: "",
    },
    args: springArgs,
  };
}

async function findChrome(env = process.env) {
  const candidates = [
    env.CHROME_BIN,
    "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
    "/Applications/Chromium.app/Contents/MacOS/Chromium",
    "/usr/bin/google-chrome",
    "/usr/bin/chromium",
    "/usr/bin/chromium-browser",
  ].filter(Boolean);
  for (const candidate of candidates) {
    try {
      await access(candidate, constants.X_OK);
      return candidate;
    } catch {
      // Try the next supported local browser path.
    }
  }
  return null;
}

export async function assertPortAvailable(port, host = "127.0.0.1") {
  const server = createServer();
  await new Promise((resolve, reject) => {
    server.once("error", reject);
    server.listen(port, host, resolve);
  }).catch((error) => {
    if (error?.code === "EADDRINUSE" || error?.code === "EACCES") {
      throw new Error(
        `Required local port ${port} is unavailable or occupied.`,
      );
    }
    throw new Error(`Could not check required local port ${port}.`);
  });
  await new Promise((resolve, reject) =>
    server.close((error) => (error ? reject(error) : resolve())),
  );
}

function delay(milliseconds, signal) {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) return reject(abortError(signal));
    const timer = setTimeout(() => {
      signal?.removeEventListener("abort", onAbort);
      resolve();
    }, milliseconds);
    const onAbort = () => {
      clearTimeout(timer);
      signal?.removeEventListener("abort", onAbort);
      reject(abortError(signal));
    };
    signal?.addEventListener("abort", onAbort, { once: true });
  });
}

function spawnOwned(command, args, options = {}) {
  let child;
  try {
    child = spawn(command, args, {
      cwd: options.cwd,
      env: options.env ?? process.env,
      stdio: "ignore",
      detached: true,
    });
  } catch {
    throw new Error(
      `${options.label ?? "Owned process"} could not be started.`,
    );
  }
  let spawnError = null;
  let exitInfo = null;
  child.once("error", () => {
    spawnError = true;
  });
  child.once("exit", (code, signal) => {
    exitInfo = { code, signal };
  });
  return {
    child,
    get exitInfo() {
      return exitInfo;
    },
    get spawnError() {
      return spawnError;
    },
    async cleanup() {
      if (child.pid) {
        try {
          process.kill(-child.pid, "SIGTERM");
        } catch (error) {
          if (error?.code !== "ESRCH")
            throw new Error(
              `${options.label ?? "Owned process"} could not be stopped.`,
            );
        }
        const groupExists = () => {
          try {
            process.kill(-child.pid, 0);
            return true;
          } catch (error) {
            return error?.code !== "ESRCH";
          }
        };
        const waitForGroupExit = async () => {
          const deadline = Date.now() + 2_000;
          while (groupExists() && Date.now() < deadline) await delay(50);
          return !groupExists();
        };
        if (!(await waitForGroupExit())) {
          try {
            process.kill(-child.pid, "SIGKILL");
          } catch (error) {
            if (error?.code !== "ESRCH")
              throw new Error(
                `${options.label ?? "Owned process"} could not be terminated.`,
              );
          }
          if (!(await waitForGroupExit()))
            throw new Error(
              `${options.label ?? "Owned process"} did not stop.`,
            );
        }
      }
    },
  };
}

async function waitForHttpReady(
  handle,
  url,
  expectedStatus,
  timeout = STARTUP_TIMEOUT_MS,
  signal,
  serviceName = "A required service",
) {
  const deadline = Date.now() + timeout;
  while (Date.now() < deadline) {
    checkAborted(signal);
    if (handle.spawnError || handle.exitInfo)
      throw new Error(`${serviceName} exited before becoming ready.`);
    try {
      const response = await fetch(url, { signal: AbortSignal.timeout(1_000) });
      const ready = expectedStatus(response.status);
      await response.body?.cancel();
      if (ready) return;
    } catch {
      // Keep probing until the service is ready, exits, or times out.
    }
    await delay(POLL_INTERVAL_MS, signal);
  }
  throw new Error(
    `${serviceName} did not become ready before the startup timeout.`,
  );
}

class CdpConnection {
  constructor(socket) {
    this.socket = socket;
    this.nextId = 0;
    this.pending = new Map();
    this.listeners = new Map();
    socket.addEventListener("message", (event) => {
      const message = JSON.parse(event.data);
      if (message.id !== undefined) {
        const pending = this.pending.get(message.id);
        if (!pending) return;
        this.pending.delete(message.id);
        clearTimeout(pending.timer);
        if (message.error) {
          pending.reject(
            new Error(
              `Chrome DevTools command ${pending.method} failed: ${message.error.message ?? "unknown protocol error"}.`,
            ),
          );
        } else pending.resolve(message.result ?? {});
        return;
      }
      for (const listener of this.listeners.get(message.method) ?? [])
        listener(message.params);
    });
    socket.addEventListener("close", () => {
      for (const pending of this.pending.values()) {
        clearTimeout(pending.timer);
        pending.reject(new Error("The browser session closed unexpectedly."));
      }
      this.pending.clear();
    });
  }

  static async connect(url, signal) {
    checkAborted(signal);
    const socket = new WebSocket(url);
    await new Promise((resolve, reject) => {
      const onAbort = () => {
        socket.close();
        reject(abortError(signal));
      };
      signal?.addEventListener("abort", onAbort, { once: true });
      socket.addEventListener(
        "open",
        () => {
          signal?.removeEventListener("abort", onAbort);
          resolve();
        },
        { once: true },
      );
      socket.addEventListener(
        "error",
        () => {
          signal?.removeEventListener("abort", onAbort);
          reject(new Error("Could not connect to the local browser session."));
        },
        { once: true },
      );
    });
    return new CdpConnection(socket);
  }

  on(method, callback) {
    const listeners = this.listeners.get(method) ?? [];
    listeners.push(callback);
    this.listeners.set(method, listeners);
    return () =>
      this.listeners.set(
        method,
        listeners.filter((listener) => listener !== callback),
      );
  }

  send(method, params = {}) {
    const id = ++this.nextId;
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        if (!this.pending.has(id)) return;
        this.pending.delete(id);
        reject(new Error(`Chrome DevTools command timed out: ${method}.`));
      }, 30_000);
      this.pending.set(id, { resolve, reject, timer, method });
      this.socket.send(JSON.stringify({ id, method, params }));
    });
  }

  async evaluate(expression) {
    const response = await this.send("Runtime.evaluate", {
      expression,
      awaitPromise: true,
      returnByValue: true,
      userGesture: true,
    });
    if (response.exceptionDetails)
      throw new Error("A browser UI assertion could not be evaluated.");
    return response.result?.value;
  }

  close() {
    this.socket.close();
  }
}

// Chrome always receives a fixed English language and locale, regardless of
// the host LANG, LC_ALL, or LANGUAGE values. startChrome is the single
// shared launch path for guide generation and browser checks, so both reuse
// this same argument list.
//
// Both --lang and --accept-lang are set; their effects were measured
// empirically (not assumed) on this project's actual Chrome build, because
// they are not interchangeable and neither is complete on its own:
// - --lang=en-US is the switch this project's ticket (Dev-T24) names as the
//   fix, and the mandatory Node test asserts its presence. Measured alone,
//   it had no observed effect on navigator.language in this environment.
// - --accept-lang=en-US is confirmed, by direct measurement against a
//   running Chrome process, to fix navigator.language, navigator.languages,
//   and the browser's HTTP Accept-Language header to en-US. It does NOT fix
//   Intl-based JavaScript formatting (for example
//   Intl.DateTimeFormat().resolvedOptions().locale or
//   Number.prototype.toLocaleString): measured directly, both still
//   followed the host's own regional format under this exact flag with no
//   other override present. A Chrome DevTools Protocol locale override (for
//   example Emulation.setLocaleOverride) was tried by hand during
//   investigation but is not implemented anywhere in this shared launch
//   path or the rest of this tool, so do not assume Intl is fixed by these
//   flags alone, and do not claim a CDP locale override exists unless one
//   is actually added here.
// Neither flag, alone or together, was observed to change the rendered
// appearance of native form controls (a date input's calendar subfields, a
// number input's decimal separator, a file input's button label) on this
// project's macOS Chrome build: those were measured to keep following the
// host machine's own macOS Language & Region setting through every
// in-process override that was tried, including Chrome DevTools Protocol's
// Emulation.setLocaleOverride and macOS NSUserDefaults argument-domain
// overrides (-AppleLanguages/-AppleLocale). Only writing that macOS
// preference itself (a change outside Chrome, scoped to the whole host, not
// reversible if the process is interrupted) was observed to change native
// control rendering, and this tool does not do that: it is out of
// proportion for a screenshot generator to risk leaving a developer's whole
// machine in a different display language.
//
// Dev-T24 revision 2 (human decision option (c)): instead of mutating the
// host OS locale, guide generation and browser checks can run inside the
// disposable, English-locale-pinned Linux container built from
// frontend/Dockerfile.browser-check (`make user-guide-container` and
// `make browser-check-container`). That container's own OS locale is fixed
// to en_US.UTF-8 regardless of the invoking host shell's LANG, LC_ALL, or
// LANGUAGE, and its Linux Chromium build was directly observed — both in an
// isolated prototype and in real, full `make user-guide-container` /
// `make browser-check-container` runs of this actual application, screenshots
// retained as evidence under
// harness/runs/Dev-T24-20261208-1717/evidence/revision-2/ — to render native
// date, datetime, number, and file controls in English from that OS-level
// locale alone: Linux Chromium's native-control locale resolution does not
// go through the same macOS Language & Region mechanism described above.
// Those same real-run screenshots also show Intl-formatted page text (for
// example a month abbreviation in a header clock or a flight-history row)
// rendering in English in the container, which is not a contradiction of
// the --accept-lang-alone limitation above: the container fixes this
// through the OS-level locale Chromium's own startup locale detection
// reads, a different and lower-level mechanism than the --accept-lang flag,
// not by adding a CDP locale override. The container is the supported path
// for genuinely English-rendered native controls and Intl formatting alike;
// a plain host run outside that container still cannot guarantee either on
// a non-English-configured macOS host, for the reasons above.
//
// --no-sandbox is added only when the current process is running as root
// (uid 0): Chrome refuses to start its own sandbox as root without this
// flag. Root is the normal condition inside the container image above,
// which is a short-lived, disposable process, never a long-lived or
// privileged host process; every existing non-root invocation (every local
// host run, on any OS) keeps its exact prior argument list. See
// learnings/headless-chrome-native-controls-follow-host-locale.md for the
// full measurements behind this comment.
export function createChromeLaunchArguments(profileDir) {
  const args = [
    "--headless=new",
    "--no-first-run",
    "--no-default-browser-check",
    "--disable-background-networking",
    "--disable-extensions",
    "--disable-gpu",
    "--lang=en-US",
    "--accept-lang=en-US",
    "--remote-debugging-address=127.0.0.1",
    "--remote-debugging-port=0",
    `--user-data-dir=${profileDir}`,
    "--window-size=1280,1400",
  ];
  // Chrome's own startup check refuses root without this flag; every
  // non-root (host) invocation is unaffected and never receives it.
  if (typeof process.getuid === "function" && process.getuid() === 0) {
    args.push("--no-sandbox");
  }
  args.push("about:blank");
  return args;
}

async function startChrome(chromePath, signal) {
  const profileDir = await mkdtemp(
    path.join(os.tmpdir(), "flightlog-browser-check-"),
  );
  let processHandle;
  let browserCdp;
  let cdp;
  try {
    processHandle = spawnOwned(
      chromePath,
      createChromeLaunchArguments(profileDir),
      { label: "Chrome" },
    );
    const activePortFile = path.join(profileDir, "DevToolsActivePort");
    const deadline = Date.now() + 30_000;
    let devtoolsPort;
    while (Date.now() < deadline) {
      checkAborted(signal);
      if (processHandle.exitInfo || processHandle.spawnError)
        throw new Error("Chrome exited before the browser session was ready.");
      try {
        devtoolsPort = Number(
          (await readFile(activePortFile, "utf8")).split(/\r?\n/u)[0],
        );
        if (Number.isInteger(devtoolsPort) && devtoolsPort > 0) break;
      } catch {
        // Chrome creates the DevTools port file after starting.
      }
      await delay(POLL_INTERVAL_MS, signal);
    }
    if (!devtoolsPort)
      throw new Error(
        "Chrome did not expose a browser session before the startup timeout.",
      );
    const versionResponse = await fetch(
      `http://127.0.0.1:${devtoolsPort}/json/version`,
    );
    if (!versionResponse.ok)
      throw new Error("Chrome browser readiness check failed.");
    const version = await versionResponse.json();
    if (!version.webSocketDebuggerUrl)
      throw new Error("Chrome did not provide its browser control session.");
    browserCdp = await CdpConnection.connect(
      version.webSocketDebuggerUrl,
      signal,
    );
    await browserCdp.send("Browser.setDownloadBehavior", {
      behavior: "allow",
      downloadPath: profileDir,
      eventsEnabled: true,
    });
    const targetsResponse = await fetch(
      `http://127.0.0.1:${devtoolsPort}/json/list`,
    );
    if (!targetsResponse.ok)
      throw new Error("Chrome page session could not be opened.");
    const targets = await targetsResponse.json();
    const target = targets.find((item) => item.type === "page");
    if (!target?.webSocketDebuggerUrl)
      throw new Error("Chrome did not provide a page for browser checks.");
    cdp = await CdpConnection.connect(target.webSocketDebuggerUrl, signal);
    await cdp.send("Page.enable");
    await cdp.send("Runtime.enable");
    await cdp.send("Network.enable");
    await cdp.send("Log.enable");
    const issues = [];
    const downloads = [];
    const downloadPath = profileDir;
    const apiRequests = new Map();
    const apiEvents = [];
    const pageConsoleErrors = [];
    const mapObservation = createSyntheticMapObservation();
    let mapConsolePrivacy = 0;
    const madbRequests = [];
    let apiEventSequence = 0;
    browserCdp.on("Browser.downloadWillBegin", (event) => {
      downloads.push({ type: "begin", ...event });
    });
    browserCdp.on("Browser.downloadProgress", (event) => {
      downloads.push({ type: "progress", ...event });
    });
    cdp.on("Runtime.exceptionThrown", () => issues.push("page exception"));
    cdp.on("Log.entryAdded", ({ entry }) => {
      mapObservation.consoleEntry(entry);
      if (entry?.source === "console-api" && entry.level === "error") {
        let location = null;
        const restrictDetails =
          mapConsolePrivacy > 0 ||
          [entry.url, entry.text].some(
            (value) =>
              typeof value === "string" &&
              /(?:tile|nominatim)\.openstreetmap\.org/iu.test(value),
          );
        if (!restrictDetails) {
          try {
            location = diagnosticUrl(entry.url);
          } catch {
            location = null;
          }
        }
        pageConsoleErrors.push({
          source: entry.source,
          level: entry.level,
          url: location,
          message: restrictDetails
            ? "[map console details withheld]"
            : redactDiagnosticText(entry.text),
          timestamp: Number.isFinite(entry.timestamp) ? entry.timestamp : null,
        });
        issues.push("page console error");
      }
    });
    cdp.on("Network.requestWillBeSent", ({ requestId, request, initiator }) => {
      if (request?.url) {
        if (
          mapObservation.requestWillBeSent({ requestId, request, initiator })
        )
          return;
        let pathname = "/api/[invalid path]";
        let pilotId = null;
        let modelId = null;
        let requestUrl;
        try {
          requestUrl = new URL(request.url);
          pathname = requestUrl.pathname;
          pilotId = requestUrl.searchParams.get("pilotId");
          modelId = requestUrl.searchParams.get("modelId");
        } catch {
          pathname = "/api/[invalid path]";
        }
        if (requestUrl?.hostname === "ma-db.com") {
          madbRequests.push({
            host: requestUrl.hostname,
            pathname,
            method: request.method ?? "UNKNOWN",
          });
          return;
        }
        if (pathname !== "/api" && !pathname.startsWith("/api/")) return;
        const method = request.method ?? "UNKNOWN";
        const requestState = {
          requestId,
          pathname,
          method,
          url: `${requestUrl.origin}${requestUrl.pathname}`,
          initiator: requestInitiatorSummary(initiator),
          pilotId,
          modelId,
          query: Object.fromEntries(
            new URL(request.url).searchParams.entries(),
          ),
          responseReceived: false,
          startedAtSequence: ++apiEventSequence,
        };
        apiRequests.set(requestId, requestState);
        const event = {
          type: "request",
          sequence: requestState.startedAtSequence,
          requestId,
          pathname,
          method,
          startedAtSequence: requestState.startedAtSequence,
          url: requestState.url,
          initiator: requestState.initiator,
          pilotId,
          modelId,
          query: requestState.query,
        };
        if (
          ["POST", "PUT"].includes(method) &&
          /^\/api\/flights(?:\/\d+)?$/u.test(pathname) &&
          request.postData
        ) {
          try {
            const body = JSON.parse(request.postData);
            event.flightRequestSummary = {
              pilotId: body.pilotId,
              airfieldId: body.airfieldId,
              modelId: body.modelId,
              batteryIds: Array.isArray(body.batteryIds)
                ? body.batteryIds
                : null,
              takeoffAt: body.takeoffAt,
              durationSeconds: body.durationSeconds,
              takeoffLandingCount: body.takeoffLandingCount,
              event: body.event ?? null,
              batteryConnectionMode: body.batteryConnectionMode ?? null,
            };
          } catch {
            event.flightRequestSummaryUnavailable = true;
          }
        }
        if (
          ["POST", "PUT"].includes(method) &&
          /^\/api\/airfields(?:\/\d+)?$/u.test(pathname) &&
          request.postData
        ) {
          try {
            const body = JSON.parse(request.postData);
            event.airfieldRequestSummary = {
              name: body.name,
              latitude: body.latitude,
              longitude: body.longitude,
              ownerPilotId: body.ownerPilotId ?? null,
              visibility: body.visibility ?? null,
              elevationMeters: body.elevationMeters ?? null,
              types: body.types ?? [],
              websiteUrl: body.websiteUrl ?? null,
              madbId: body.madbId ?? null,
              keys: Object.keys(body).sort(),
            };
          } catch {
            event.airfieldRequestSummaryUnavailable = true;
          }
        }
        apiEvents.push(event);
      }
    });
    cdp.on("Network.responseReceived", ({ requestId, response }) => {
      if (mapObservation.responseReceived({ requestId, response })) return;
      const request = apiRequests.get(requestId);
      if (request) {
        request.responseReceived = true;
        request.status = response?.status ?? null;
        const event = {
          type: "response",
          sequence: ++apiEventSequence,
          requestId,
          pathname: request.pathname,
          method: request.method,
          url: request.url,
          initiator: request.initiator,
          pilotId: request.pilotId,
          modelId: request.modelId,
          startedAtSequence: request.startedAtSequence,
          query: request.query,
          status: response?.status ?? null,
        };
        if (
          request.pathname === "/api/data-transfers/backup" &&
          request.method === "GET"
        ) {
          const headers = response?.headers ?? {};
          const headerValue = (name) =>
            Object.entries(headers).find(
              ([key]) => key.toLowerCase() === name.toLowerCase(),
            )?.[1] ?? null;
          event.backupResponseHeaders = {
            contentType: response?.mimeType ?? null,
            cacheControl: headerValue("cache-control"),
            contentDisposition: headerValue("content-disposition"),
          };
        }
        if (
          request.pathname === "/api/flight-transfers/export" &&
          request.method === "GET"
        ) {
          const headers = response?.headers ?? {};
          const headerValue = (name) =>
            Object.entries(headers).find(
              ([key]) => key.toLowerCase() === name.toLowerCase(),
            )?.[1] ?? null;
          event.flightExportResponseHeaders = {
            contentType:
              headerValue("content-type") ?? response?.mimeType ?? null,
            cacheControl: headerValue("cache-control"),
            contentDisposition: headerValue("content-disposition"),
            contentLength: headerValue("content-length"),
          };
        }
        if (
          /^\/api\/pilots\/\d+\/managers$/u.test(request.pathname) &&
          request.method === "POST" &&
          response?.status === 200
        ) {
          cdp.send("Network.getResponseBody", { requestId }).then(
            ({ body }) => {
              try {
                const payload = JSON.parse(body);
                event.pilotDetailSummary = {
                  id: payload.id,
                  name: payload.name,
                  managerIds: Array.isArray(payload.managerIds)
                    ? payload.managerIds
                    : null,
                };
              } catch {
                event.pilotDetailSummaryUnavailable = true;
              }
            },
            () => {
              event.pilotDetailSummaryUnavailable = true;
            },
          );
        }
        if (
          /^\/api\/pilots\/\d+$/u.test(request.pathname) &&
          request.method === "GET" &&
          response?.status === 200
        ) {
          cdp.send("Network.getResponseBody", { requestId }).then(
            ({ body }) => {
              try {
                const payload = JSON.parse(body);
                event.pilotRecord = {
                  id: payload.id,
                  name: payload.name,
                  registration: payload.registration ?? null,
                };
              } catch {
                event.pilotRecordUnavailable = true;
              }
            },
            () => {
              event.pilotRecordUnavailable = true;
            },
          );
        }
        apiEvents.push(event);
        if (
          request.pathname === "/api/batteries" &&
          request.method === "GET" &&
          response?.status === 200
        ) {
          cdp.send("Network.getResponseBody", { requestId }).then(
            ({ body }) => {
              try {
                const payload = JSON.parse(body);
                event.batterySummary = (payload.content ?? []).map(
                  (battery) => ({
                    name: battery.name,
                    pilotId: battery.pilotId,
                    status: battery.status,
                  }),
                );
              } catch {
                event.batterySummaryUnavailable = true;
              }
            },
            () => {
              event.batterySummaryUnavailable = true;
            },
          );
        }
        if (
          request.pathname === "/api/models" &&
          request.method === "GET" &&
          response?.status === 200
        ) {
          cdp.send("Network.getResponseBody", { requestId }).then(
            ({ body }) => {
              try {
                const payload = JSON.parse(body);
                event.modelSummary = (payload.content ?? []).map((model) => ({
                  name: model.name,
                  type: model.type,
                  pilotNames: (model.pilots ?? []).map((pilot) => pilot.name),
                }));
                event.pageSummary = {
                  page: payload.page,
                  size: payload.size,
                  totalElements: payload.totalElements,
                };
              } catch {
                event.modelSummaryUnavailable = true;
              }
            },
            () => {
              event.modelSummaryUnavailable = true;
            },
          );
        }
        if (
          /^\/api\/flights\/\d+$/u.test(request.pathname) &&
          request.method === "GET" &&
          response?.status === 200
        ) {
          cdp.send("Network.getResponseBody", { requestId }).then(
            ({ body }) => {
              try {
                const payload = JSON.parse(body);
                event.flightSummary = {
                  id: payload.id,
                  pilotId: payload.pilotId,
                  airfieldId: payload.airfieldId,
                  modelId: payload.modelId,
                  batteryIds: Array.isArray(payload.batteryIds)
                    ? payload.batteryIds
                    : null,
                  takeoffAt: payload.takeoffAt,
                  durationSeconds: payload.durationSeconds,
                  takeoffLandingCount: payload.takeoffLandingCount,
                  event: payload.event ?? null,
                  batteryConnectionMode: payload.batteryConnectionMode ?? null,
                };
                event.flightRecord = payload;
              } catch {
                event.flightSummaryUnavailable = true;
                event.flightRecordUnavailable = true;
              }
            },
            () => {
              event.flightSummaryUnavailable = true;
            },
          );
        }
        if (
          request.pathname === "/api/flights" &&
          request.method === "POST" &&
          response?.status === 201
        ) {
          cdp.send("Network.getResponseBody", { requestId }).then(
            ({ body }) => {
              try {
                const payload = JSON.parse(body);
                event.createdFlightSummary = {
                  id: payload.id,
                  pilotId: payload.pilotId,
                  airfieldId: payload.airfieldId,
                  modelId: payload.modelId,
                  batteryIds: Array.isArray(payload.batteryIds)
                    ? payload.batteryIds
                    : null,
                  takeoffAt: payload.takeoffAt,
                  durationSeconds: payload.durationSeconds,
                  takeoffLandingCount: payload.takeoffLandingCount,
                  event: payload.event ?? null,
                  batteryConnectionMode: payload.batteryConnectionMode ?? null,
                };
              } catch {
                event.createdFlightSummaryUnavailable = true;
              }
            },
            () => {
              event.createdFlightSummaryUnavailable = true;
            },
          );
        }
        if (
          /^\/api\/models\/\d+$/u.test(request.pathname) &&
          request.method === "GET" &&
          response?.status === 200
        ) {
          cdp.send("Network.getResponseBody", { requestId }).then(
            ({ body }) => {
              try {
                const payload = JSON.parse(body);
                event.modelRecord = {
                  id: payload.id,
                  name: payload.name,
                  buildDate: payload.buildDate ?? null,
                  status: payload.status,
                  pilotIds: (payload.pilots ?? []).map((pilot) => pilot.id),
                  batteryCompatibility: payload.batteryCompatibility ?? null,
                };
              } catch {
                event.modelRecordUnavailable = true;
              }
            },
            () => {
              event.modelRecordUnavailable = true;
            },
          );
        }
        if (
          /^\/api\/batteries\/\d+$/u.test(request.pathname) &&
          request.method === "GET" &&
          response?.status === 200
        ) {
          cdp.send("Network.getResponseBody", { requestId }).then(
            ({ body }) => {
              try {
                const payload = JSON.parse(body);
                event.batteryRecord = {
                  id: payload.id,
                  pilotId: payload.pilotId,
                  name: payload.name,
                  cellCount: payload.cellCount,
                  capacity: payload.capacity,
                  cRating: payload.cRating,
                  chargeCRating: payload.chargeCRating,
                  maxDischargeCRating: payload.maxDischargeCRating,
                  manufacturer: payload.manufacturer,
                  batteryType: payload.batteryType,
                  cycles: payload.cycles,
                  purchaseDate: payload.purchaseDate,
                  weightGrams: payload.weightGrams ?? null,
                  status: payload.status,
                };
              } catch {
                event.batteryRecordUnavailable = true;
              }
            },
            () => {
              event.batteryRecordUnavailable = true;
            },
          );
        }
        if (
          /^\/api\/flights\/\d+\/audit$/u.test(request.pathname) &&
          request.method === "GET" &&
          response?.status === 200
        ) {
          cdp.send("Network.getResponseBody", { requestId }).then(
            ({ body }) => {
              try {
                const payload = JSON.parse(body);
                event.auditSummary = (payload.content ?? []).map((entry) => ({
                  action: entry.action,
                  actorUsername: entry.actorUsername,
                  summary: entry.summary,
                }));
              } catch {
                event.auditSummaryUnavailable = true;
              }
            },
            () => {
              event.auditSummaryUnavailable = true;
            },
          );
        }
        if (
          request.pathname === "/api/pilots" &&
          request.method === "GET" &&
          response?.status === 200
        ) {
          cdp.send("Network.getResponseBody", { requestId }).then(
            ({ body }) => {
              try {
                const payload = JSON.parse(body);
                event.pilotPageSummary = {
                  page: payload.number,
                  size: payload.size,
                  totalPages: payload.totalPages,
                  totalElements: payload.totalElements,
                  pilotIds: (payload.content ?? []).map((pilot) => pilot.id),
                };
              } catch {
                event.pilotPageSummaryUnavailable = true;
              }
            },
            () => {
              event.pilotPageSummaryUnavailable = true;
            },
          );
        }
        if (
          request.pathname === "/api/flights" &&
          request.method === "GET" &&
          response?.status === 200 &&
          request.query.pilotId &&
          request.query.modelId
        ) {
          cdp.send("Network.getResponseBody", { requestId }).then(
            ({ body }) => {
              try {
                const payload = JSON.parse(body);
                event.filteredFlightPageSummary = {
                  page: payload.number,
                  size: payload.size,
                  totalPages: payload.totalPages,
                  totalElements: payload.totalElements,
                  flights: (payload.content ?? []).map((flight) => ({
                    id: flight.id,
                    pilotId: flight.pilotId,
                    modelId: flight.modelId,
                    airfieldId: flight.airfieldId,
                    durationSeconds: flight.durationSeconds,
                    takeoffLandingCount: flight.takeoffLandingCount,
                    batteryIds: flight.batteryIds,
                    event: flight.event ?? null,
                    batteryConnectionMode: flight.batteryConnectionMode ?? null,
                  })),
                };
              } catch {
                event.filteredFlightPageSummaryUnavailable = true;
              }
            },
            () => {
              event.filteredFlightPageSummaryUnavailable = true;
            },
          );
        }
        if (response?.status >= 400 && response.url.includes("/api/")) {
          cdp.send("Network.getResponseBody", { requestId }).then(
            ({ body }) => {
              try {
                const payload = JSON.parse(body);
                event.apiErrorSummary = {
                  status: payload.status,
                  message: payload.message,
                };
              } catch {
                event.apiErrorSummaryUnavailable = true;
              }
            },
            () => {
              event.apiErrorSummaryUnavailable = true;
            },
          );
        }
      }
      if (response?.status >= 400 && response.url.includes("/api/")) {
        let pathname = "/api/[unknown path]";
        try {
          pathname = new URL(response.url).pathname;
        } catch {
          // Keep the safe path-only fallback.
        }
        issues.push(`${response.status} ${pathname}`);
      }
    });
    cdp.on("Network.loadingFinished", ({ requestId }) => {
      if (mapObservation.loadingFinished({ requestId })) return;
      const request = apiRequests.get(requestId);
      if (request) {
        apiEvents.push({
          type: "complete",
          sequence: ++apiEventSequence,
          requestId,
          pathname: request.pathname,
          method: request.method,
          url: request.url,
          initiator: request.initiator,
          pilotId: request.pilotId,
          modelId: request.modelId,
          startedAtSequence: request.startedAtSequence,
          status: request.status ?? null,
        });
        apiRequests.delete(requestId);
      }
    });
    cdp.on(
      "Network.loadingFailed",
      ({ requestId, errorText, canceled, blockedReason, corsErrorStatus }) => {
        if (
          mapObservation.loadingFailed({ requestId, canceled, blockedReason })
        )
          return;
        const request = apiRequests.get(requestId);
        if (request) {
          apiRequests.delete(requestId);
          apiEvents.push({
            type: "failure",
            sequence: ++apiEventSequence,
            requestId,
            pathname: request.pathname,
            method: request.method,
            url: request.url,
            initiator: request.initiator,
            pilotId: request.pilotId,
            modelId: request.modelId,
            startedAtSequence: request.startedAtSequence,
            status: request.status ?? null,
            responseReceived: request.responseReceived,
            errorText: redactDiagnosticText(errorText),
            canceled: canceled ?? null,
            blockedReason: blockedReason ?? null,
            corsErrorCode: corsErrorStatus?.corsError ?? null,
          });
          if (!request.responseReceived) {
            issues.push(`network failure ${request.pathname}`);
          }
        }
      },
    );
    return {
      cdp,
      downloads,
      downloadPath,
      issues,
      apiEvents,
      pageConsoleErrors,
      tileRequests: mapObservation.tileRequests,
      geocodingRequests: mapObservation.geocodingRequests,
      mapConsoleFindings: mapObservation.consoleFindings,
      getTileRequestById: mapObservation.getTileRequestById,
      setMapConsolePrivacy(enabled) {
        mapConsolePrivacy = Math.max(0, mapConsolePrivacy + (enabled ? 1 : -1));
      },
      madbRequests,
      createIsolatedSession: () => startChrome(chromePath, signal),
      get apiEventSequence() {
        return apiEventSequence;
      },
      getInFlightApiRequests() {
        return [...apiRequests.values()].map(
          ({
            requestId,
            pathname,
            method,
            url,
            initiator,
            startedAtSequence,
            responseReceived,
            status,
          }) => ({
            requestId,
            pathname,
            method,
            url,
            initiator,
            startedAtSequence,
            responseReceived,
            status: status ?? null,
          }),
        );
      },
      async cleanup() {
        cdp.close();
        browserCdp.close();
        try {
          await processHandle.cleanup();
        } finally {
          await rm(profileDir, { recursive: true, force: true });
        }
      },
    };
  } catch (error) {
    try {
      cdp?.close();
      browserCdp?.close();
      if (processHandle) await processHandle.cleanup();
    } finally {
      await rm(profileDir, { recursive: true, force: true });
    }
    throw error;
  }
}

async function browserEvaluate(cdp, expression) {
  return cdp.evaluate(expression);
}

async function waitForBrowser(
  cdp,
  expression,
  signal,
  message,
  timeoutMs = 15_000,
  timeoutError = new Error(message),
) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    checkAborted(signal);
    if (await browserEvaluate(cdp, expression)) return;
    await delay(100, signal);
  }
  throw timeoutError;
}

async function waitForApiResponses(
  browser,
  startedAfterSequence,
  requiredPaths,
  signal,
  message,
  quietMs = 300,
) {
  const deadline = Date.now() + 15_000;
  const relevantPaths = new Set(requiredPaths);
  let quietSince = null;
  let lastRelevantSequence = startedAfterSequence;
  const relevantEvents = () =>
    browser.apiEvents.filter((event) => {
      return (
        event.startedAtSequence > startedAfterSequence &&
        relevantPaths.has(event.pathname)
      );
    });
  while (Date.now() < deadline) {
    checkAborted(signal);
    const events = relevantEvents();
    const requests = events.filter((event) => event.type === "request");
    const responses = events.filter((event) => event.type === "response");
    const completed = events.filter((event) => event.type === "complete");
    const failedRequests = events.filter((event) => event.type === "failure");
    const missingPaths = requiredPaths.filter(
      (pathname) =>
        !requests.some(
          (event) => event.pathname === pathname && event.method === "GET",
        ),
    );
    const pending = browser.getInFlightApiRequests().filter(
      (request) =>
        request.startedAtSequence > startedAfterSequence &&
        relevantPaths.has(request.pathname),
    );
    const latestSequence =
      events.reduce(
        (latest, event) => Math.max(latest, event.sequence),
        startedAfterSequence,
      );
    if (failedRequests.length) {
      throw new Error(
        `${message} Relevant API requests failed: ${JSON.stringify(
          failedRequests.map((event) => ({
            method: event.method,
            pathname: event.pathname,
            status: event.status,
            initiator: event.initiator ?? null,
            errorText: event.errorText ?? null,
            canceled: event.canceled ?? null,
            blockedReason: event.blockedReason ?? null,
          })),
        )}.`,
      );
    }
    if (
      missingPaths.length === 0 &&
      pending.length === 0 &&
      responses.length === requests.length &&
      completed.length === requests.length &&
      latestSequence === lastRelevantSequence
    ) {
      quietSince ??= Date.now();
      if (Date.now() - quietSince >= quietMs) return;
    } else {
      quietSince = null;
      lastRelevantSequence = latestSequence;
    }
    await delay(50, signal);
  }
  throw new Error(
    `${message} Missing paths: ${JSON.stringify(
      requiredPaths.filter(
        (pathname) =>
          !browser.apiEvents.some(
            (event) =>
              event.type === "request" &&
              event.sequence > startedAfterSequence &&
              event.pathname === pathname &&
              event.method === "GET",
          ),
      ),
    )}; in-flight: ${JSON.stringify(
      browser
        .getInFlightApiRequests()
        .filter(
          (request) =>
            request.startedAtSequence > startedAfterSequence &&
            relevantPaths.has(request.pathname),
        )
        .map((request) => ({
          method: request.method,
          pathname: request.pathname,
          status: request.status,
          initiator: request.initiator,
        })),
    )}.`,
  );
}

async function waitForApiEvent(
  browser,
  predicate,
  signal,
  message,
  timeout = 15_000,
) {
  const deadline = Date.now() + timeout;
  while (Date.now() < deadline) {
    checkAborted(signal);
    const event = browser.apiEvents.findLast(predicate);
    if (event) return event;
    await delay(50, signal);
  }
  throw new Error(message);
}

async function waitForFlightPageSummary(browser, event, signal, label) {
  const deadline = Date.now() + 15_000;
  while (
    Date.now() < deadline &&
    !event.filteredFlightPageSummary &&
    !event.filteredFlightPageSummaryUnavailable
  ) {
    checkAborted(signal);
    await delay(50, signal);
  }
  if (!event.filteredFlightPageSummary) {
    throw new Error(
      `${label} had no parseable response body (HTTP ${event.status}; query ${JSON.stringify(
        event.query,
      )}; unavailable ${Boolean(event.filteredFlightPageSummaryUnavailable)}).`,
    );
  }
  return event.filteredFlightPageSummary;
}

async function waitForNoNewApiRequests(
  browser,
  actionStartSequence,
  signal,
  message,
  quietMs = 1000,
) {
  const deadline = Date.now() + 15_000;
  let quietSince = null;
  let lastRequestSequence = actionStartSequence;
  while (Date.now() < deadline) {
    checkAborted(signal);
    const newRequests = browser.apiEvents.filter(
      (event) =>
        event.type === "request" && event.sequence > actionStartSequence,
    );
    const newestSequence = newRequests.at(-1)?.sequence ?? actionStartSequence;
    const newlyInFlight = browser
      .getInFlightApiRequests()
      .filter((request) => request.startedAtSequence > actionStartSequence);
    if (newlyInFlight.length === 0 && newestSequence === lastRequestSequence) {
      quietSince ??= Date.now();
      if (Date.now() - quietSince >= quietMs) return;
    } else {
      quietSince = null;
      lastRequestSequence = newestSequence;
    }
    await delay(50, signal);
  }
  throw new Error(
    `${message} New API requests: ${JSON.stringify(
      browser.apiEvents.filter(
        (event) =>
          event.type === "request" && event.sequence > actionStartSequence,
      ),
    )}.`,
  );
}
async function visit(cdp, url, signal) {
  const expected = new URL(url);
  const pathCondition =
    expected.pathname === "/"
      ? `(location.pathname === "/" || location.pathname === "/login")`
      : `location.pathname === ${JSON.stringify(expected.pathname)}`;
  await cdp.send("Page.navigate", { url });
  await waitForBrowser(
    cdp,
    `document.readyState === "complete" && location.origin === ${JSON.stringify(expected.origin)} && ${pathCondition}`,
    signal,
    "The FlightLog page did not finish loading.",
  );
  await cdp.send("Page.bringToFront");
  await waitForBrowser(
    cdp,
    `document.visibilityState === "visible"
    && (!document.querySelector(".page-enter")
      || Number.parseFloat(getComputedStyle(document.querySelector(".page-enter")).opacity) >= 0.99)`,
    signal,
    "The rendered FlightLog page did not become visible after navigation.",
  );
}

async function typeInto(cdp, selector, value) {
  const encoded = JSON.stringify(value);
  const found = await browserEvaluate(
    cdp,
    `(() => {
    const element = document.querySelector(${JSON.stringify(selector)});
    if (!element) return false;
    element.focus();
    element.value = ${encoded};
    element.dispatchEvent(new Event('input', { bubbles: true }));
    element.dispatchEvent(new Event('change', { bubbles: true }));
    return true;
  })()`,
  );
  if (!found) throw new Error("A required sign-in field was not found.");
}

async function click(cdp, selector) {
  const clicked = await browserEvaluate(
    cdp,
    `(() => {
    const element = document.querySelector(${JSON.stringify(selector)});
    if (!element || element.disabled) return false;
    element.click();
    return true;
  })()`,
  );
  if (!clicked)
    throw new Error(
      `A required visible control was not found or enabled: ${selector}.`,
    );
}

async function clickWithBrowserInput(cdp, selector, signal) {
  const deadline = Date.now() + 15_000;
  let target;
  while (Date.now() < deadline) {
    checkAborted(signal);
    target = await browserEvaluate(
      cdp,
      `(() => {
    const candidates = [...document.querySelectorAll(${JSON.stringify(selector)})];
    const matches = candidates.filter((element) => {
      if (element.disabled || element.getClientRects().length !== 1) return false;
      for (let current = element; current; current = current.parentElement) {
        const style = getComputedStyle(current);
        if (style.display === "none" || style.visibility === "hidden"
          || style.visibility === "collapse" || Number.parseFloat(style.opacity) <= 0) return false;
      }
      return true;
    });
    if (matches.length !== 1) return {
      count: matches.length,
      candidates: candidates.map((element) => ({
        disabled: element.disabled,
        rects: element.getClientRects().length,
        display: getComputedStyle(element).display,
        visibility: getComputedStyle(element).visibility,
        opacity: getComputedStyle(element).opacity,
        ancestors: (() => {
          const result = []
          for (let current = element.parentElement; current; current = current.parentElement) {
            const style = getComputedStyle(current)
            result.push({
              tag: current.tagName,
              className: typeof current.className === 'string' ? current.className : '',
              display: style.display,
              visibility: style.visibility,
              opacity: style.opacity,
            })
          }
          return result
        })(),
      })),
    };
    matches[0].scrollIntoView({ block: "center", inline: "center" });
    const rect = matches[0].getBoundingClientRect();
    return rect.width > 0 && rect.height > 0
      && rect.left >= 0 && rect.top >= 0 && rect.right <= innerWidth && rect.bottom <= innerHeight
      ? { x: rect.left + rect.width / 2, y: rect.top + rect.height / 2, count: 1 }
      : { count: 1, outsideViewport: true };
    })()`,
    );
    if (Number.isFinite(target?.x) && Number.isFinite(target?.y)) break;
    await delay(50, signal);
  }
  if (!Number.isFinite(target?.x) || !Number.isFinite(target?.y)) {
    throw new Error(
      `Expected one visible enabled control inside the browser viewport for input: ${selector}` +
        ` (matched ${target?.count ?? 0}${target?.outsideViewport ? ", still outside viewport after scroll" : ""}; ` +
        `candidates ${JSON.stringify(target?.candidates ?? [])}).`,
    );
  }
  await cdp.send("Input.dispatchMouseEvent", {
    type: "mouseMoved",
    x: target.x,
    y: target.y,
  });
  await cdp.send("Input.dispatchMouseEvent", {
    type: "mousePressed",
    x: target.x,
    y: target.y,
    button: "left",
    clickCount: 1,
  });
  await cdp.send("Input.dispatchMouseEvent", {
    type: "mouseReleased",
    x: target.x,
    y: target.y,
    button: "left",
    clickCount: 1,
  });
}

async function dragWithBrowserInput(cdp, selector, dx, dy, signal) {
  const target = await browserEvaluate(
    cdp,
    `(() => {
    const matches = [...document.querySelectorAll(${JSON.stringify(selector)})].filter((element) => {
      if (element.getClientRects().length !== 1) return false;
      const style = getComputedStyle(element);
      return style.display !== "none" && style.visibility !== "hidden";
    });
    if (matches.length !== 1) return { count: matches.length };
    matches[0].scrollIntoView({ block: "center", inline: "center" });
    const rect = matches[0].getBoundingClientRect();
    return rect.width > 0 && rect.height > 0
      ? { x: rect.left + rect.width / 2, y: rect.top + rect.height / 2, count: 1 }
      : { count: 1 };
  })()`,
  );
  if (!Number.isFinite(target?.x) || !Number.isFinite(target?.y)) {
    throw new Error(
      `Expected one visible browser drag target for ${selector} (matched ${target?.count ?? 0}).`,
    );
  }
  checkAborted(signal);
  await cdp.send("Input.dispatchMouseEvent", {
    type: "mouseMoved",
    x: target.x,
    y: target.y,
  });
  await cdp.send("Input.dispatchMouseEvent", {
    type: "mousePressed",
    x: target.x,
    y: target.y,
    button: "left",
    buttons: 1,
    clickCount: 1,
  });
  await cdp.send("Input.dispatchMouseEvent", {
    type: "mouseMoved",
    x: target.x + dx,
    y: target.y + dy,
    button: "left",
    buttons: 1,
  });
  await cdp.send("Input.dispatchMouseEvent", {
    type: "mouseReleased",
    x: target.x + dx,
    y: target.y + dy,
    button: "left",
    clickCount: 1,
  });
  return {
    start: { x: target.x, y: target.y },
    end: { x: target.x + dx, y: target.y + dy },
  };
}

async function tapWithBrowserTouch(cdp, selector, signal) {
  const target = await browserEvaluate(
    cdp,
    `(() => {
    const matches = [...document.querySelectorAll(${JSON.stringify(selector)})].filter((element) => {
      if (element.getClientRects().length !== 1) return false;
      const style = getComputedStyle(element);
      return style.display !== "none" && style.visibility !== "hidden";
    });
    if (matches.length !== 1) return { count: matches.length };
    matches[0].scrollIntoView({ block: "center", inline: "center" });
    const rect = matches[0].getBoundingClientRect();
    return rect.width > 0 && rect.height > 0
      ? { x: rect.left + rect.width / 2, y: rect.top + rect.height / 2, count: 1 }
      : { count: 1 };
  })()`,
  );
  if (!Number.isFinite(target?.x) || !Number.isFinite(target?.y)) {
    throw new Error(
      `Expected one visible browser touch target for ${selector} (matched ${target?.count ?? 0}).`,
    );
  }
  await browserEvaluate(
    cdp,
    `(() => {
    window.__flightlogLastMapPointerType = null;
    document.addEventListener("pointerdown", (event) => {
      if (event.target instanceof Element && event.target.closest(".map-picker-panel .map-viewport")) {
        window.__flightlogLastMapPointerType = event.pointerType;
      }
    }, { capture: true, once: true });
    return true;
  })()`,
  );
  checkAborted(signal);
  const dispatched = await browserEvaluate(
    cdp,
    `(() => {
    const target = document.elementFromPoint(${target.x}, ${target.y});
    const viewport = target?.closest(".map-picker-panel .map-viewport");
    if (!viewport) return { pointerType: null, target: target?.tagName ?? null };
    const base = {
      bubbles: true, cancelable: true, pointerId: 7, pointerType: "touch", isPrimary: true,
      button: 0, clientX: ${target.x}, clientY: ${target.y},
    };
    viewport.dispatchEvent(new PointerEvent("pointerdown", { ...base, buttons: 1 }));
    viewport.dispatchEvent(new PointerEvent("pointerup", { ...base, buttons: 0 }));
    return { pointerType: window.__flightlogLastMapPointerType, target: target.tagName };
  })()`,
  );
  const pointerType = dispatched.pointerType;
  if (pointerType !== "touch")
    throw new Error(
      `The browser map input was not a touch pointer (observed ${pointerType}).`,
    );
  return { x: target.x, y: target.y, pointerType, target: dispatched.target };
}

function parseMapDiagnosticUrl(value) {
  if (typeof value !== "string") return null;
  try {
    return new URL(value);
  } catch {
    return null;
  }
}

function urlHasQueryMarker(url) {
  const query = url.href.indexOf("?");
  const fragment = url.href.indexOf("#");
  return query !== -1 && (fragment === -1 || query < fragment);
}

function safeMapMethod(method) {
  if (typeof method !== "string") return "UNKNOWN";
  return ["GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"].includes(
    method,
  )
    ? method
    : "[other]";
}

function safeMapInitiator(initiator) {
  if (typeof initiator?.type !== "string") return null;
  return [
    "parser",
    "script",
    "preload",
    "preflight",
    "SignedExchange",
    "other",
  ].includes(initiator.type)
    ? initiator.type
    : "other";
}

function mapCredentialHeaders(headers = {}) {
  const names = Object.keys(headers).map((name) => name.toLowerCase());
  return {
    authorization: names.includes("authorization"),
    cookie: names.includes("cookie"),
  };
}

function mapReferrer(headers = {}) {
  const value = Object.entries(headers).find(
    ([name]) => name.toLowerCase() === "referer",
  )?.[1];
  const parsed = parseMapDiagnosticUrl(value);
  const frontendOrigin = new URL(FRONTEND_URL).origin;
  const safeOrigin =
    parsed &&
    [frontendOrigin, "http://localhost:5173", SYNTHETIC_TILE_ORIGIN].includes(
      parsed.origin,
    )
      ? parsed.origin
      : parsed
        ? "[redacted]"
        : null;
  const safePath =
    parsed && /^\/(?:airfields(?:\/\d{1,10})?\/?)?$/u.test(parsed.pathname)
      ? parsed.pathname
      : parsed
        ? "[redacted]"
        : null;
  return {
    present: typeof value === "string",
    origin: safeOrigin,
    path: safePath,
    originValid: Boolean(parsed && parsed.origin === frontendOrigin),
    pathValid: Boolean(parsed && parsed.pathname === "/"),
    queryPresent: parsed ? urlHasQueryMarker(parsed) : null,
    fragmentPresent: parsed ? parsed.href.includes("#") : null,
    urlCredentialsPresent: parsed
      ? Boolean(parsed.username || parsed.password)
      : null,
    originOnly: Boolean(
      parsed &&
      parsed.origin === frontendOrigin &&
      parsed.pathname === "/" &&
      !parsed.search &&
      !parsed.hash,
    ),
  };
}

export function summarizeSyntheticTileRequest(request, initiator = null) {
  const parsed = parseMapDiagnosticUrl(request?.url);
  const match = parsed
    ? /^\/(\d{1,2})\/(\d+)\/(\d+)\.png$/u.exec(parsed.pathname)
    : null;
  const zoom = match ? Number(match[1]) : -1;
  const count = 2 ** zoom;
  const zoomValid = Boolean(match && zoom >= 0 && zoom <= 19);
  const xValid = Boolean(
    match && zoomValid && Number(match[2]) >= 0 && Number(match[2]) < count,
  );
  const yValid = Boolean(
    match && zoomValid && Number(match[3]) >= 0 && Number(match[3]) < count,
  );
  const safePath =
    parsed && /^\/\d{1,2}\/\d{1,8}\/\d{1,8}\.png$/u.test(parsed.pathname)
      ? parsed.pathname
      : parsed
        ? "[redacted]"
        : null;
  const safeOrigin =
    parsed &&
    parsed.hostname === "tile.openstreetmap.org" &&
    ["http:", "https:"].includes(parsed.protocol)
      ? parsed.origin
      : null;
  const credentialHeaders = mapCredentialHeaders(request?.headers);
  return {
    url: safeOrigin && safePath !== "[redacted]" ? `${safeOrigin}${safePath}` : null,
    method: safeMapMethod(request?.method),
    host: parsed
      ? parsed.hostname === "tile.openstreetmap.org"
        ? parsed.hostname
        : "[redacted]"
      : null,
    path: safePath,
    hostValid: Boolean(parsed && parsed.origin === SYNTHETIC_TILE_ORIGIN),
    pathShapeValid: Boolean(match),
    zoomValid,
    xValid,
    yValid,
    pathValid: Boolean(match && zoomValid && xValid && yValid),
    browserUrlValid: Boolean(
      parsed &&
      parsed.href.startsWith(`${SYNTHETIC_TILE_ORIGIN}/`) &&
      /^https:\/\/tile\.openstreetmap\.org\/(?:[0-9]|1[0-9])\/\d+\/\d+\.png$/u.test(
        parsed.href,
      ) &&
      !parsed.href.includes("?"),
    ),
    queryPresent: parsed ? urlHasQueryMarker(parsed) : null,
    queryHasContents: parsed ? Boolean(parsed.search) : null,
    fragmentPresent: parsed ? parsed.href.includes("#") : null,
    fragmentHasContents: parsed ? Boolean(parsed.hash) : null,
    urlCredentialsPresent: parsed
      ? Boolean(parsed.username || parsed.password)
      : null,
    referrer: mapReferrer(request?.headers),
    credentialHeaders,
    credentialsPresent:
      credentialHeaders.authorization || credentialHeaders.cookie,
    initiatorType: safeMapInitiator(initiator),
    responseStatus: null,
    completion: "pending",
    canceled: null,
    blockedReasonPresent: null,
  };
}

function safeMapConsoleFinding(entry) {
  const parsed = parseMapDiagnosticUrl(entry?.url);
  const host =
    parsed?.hostname === "tile.openstreetmap.org" ||
    parsed?.hostname === "nominatim.openstreetmap.org"
      ? parsed.hostname
      : parsed?.origin === new URL(FRONTEND_URL).origin
        ? "frontend"
        : null;
  if (entry?.level !== "error" || (entry.source !== "console-api" && !host))
    return null;
  const statusMatch =
    typeof entry.text === "string"
      ? /status of (\d{3})\b/u.exec(entry.text)
      : null;
  const networkError =
    typeof entry.text === "string" && /\bnet::ERR_[A-Z_]+\b/u.test(entry.text);
  const source = [
    "console-api",
    "network",
    "javascript",
    "security",
    "deprecation",
    "rendering",
    "other",
  ].includes(entry.source)
    ? entry.source
    : "other";
  return {
    source,
    host,
    messageKind: statusMatch
      ? "http-error"
      : networkError
        ? "network-error"
        : typeof entry.text === "string"
          ? "other"
          : "unavailable",
    status: statusMatch ? Number(statusMatch[1]) : null,
  };
}

export function createSyntheticMapObservation() {
  const tileRequests = [];
  const geocodingRequests = [];
  const consoleFindings = [];
  const active = new Map();
  const tilesById = new Map();
  return {
    tileRequests,
    geocodingRequests,
    consoleFindings,
    getTileRequestById(requestId) {
      return tilesById.get(requestId) ?? null;
    },
    requestWillBeSent({ requestId, request, initiator }) {
      const parsed = parseMapDiagnosticUrl(request?.url);
      if (parsed?.hostname === "tile.openstreetmap.org") {
        const tile = summarizeSyntheticTileRequest(request, initiator);
        tile.requestNumber = tileRequests.length + 1;
        tileRequests.push(tile);
        active.set(requestId, tile);
        tilesById.set(requestId, tile);
        return true;
      }
      if (parsed?.hostname === "nominatim.openstreetmap.org") {
        const geocoding = {
          requestNumber: geocodingRequests.length + 1,
          host: parsed.hostname,
          path: ["/", "/search", "/reverse", "/lookup", "/details", "/status"].includes(
            parsed.pathname,
          )
            ? parsed.pathname
            : "[redacted]",
          method: safeMapMethod(request.method),
          queryPresent: urlHasQueryMarker(parsed),
          initiatorType: safeMapInitiator(initiator),
          responseStatus: null,
          completion: "pending",
          canceled: null,
          blockedReasonPresent: null,
        };
        geocodingRequests.push(geocoding);
        active.set(requestId, geocoding);
        return true;
      }
      return false;
    },
    responseReceived({ requestId, response }) {
      const request = active.get(requestId);
      if (!request) return false;
      request.responseStatus = Number.isInteger(response?.status)
        ? response.status
        : null;
      return true;
    },
    loadingFinished({ requestId }) {
      const request = active.get(requestId);
      if (!request) return false;
      request.completion = "finished";
      active.delete(requestId);
      return true;
    },
    loadingFailed({ requestId, canceled, blockedReason }) {
      const request = active.get(requestId);
      if (!request) return false;
      request.completion = "failed";
      request.canceled = typeof canceled === "boolean" ? canceled : null;
      request.blockedReasonPresent =
        typeof blockedReason === "string" ? true : null;
      active.delete(requestId);
      return true;
    },
    consoleEntry(entry) {
      const finding = safeMapConsoleFinding(entry);
      if (finding) consoleFindings.push(finding);
    },
  };
}

export async function startSyntheticTileFixture(
  cdp,
  browser,
  { failOnceUrl = null } = {},
) {
  const responses = [];
  const violations = [];
  const consoleStart = browser?.mapConsoleFindings?.length ?? 0;
  let failurePending = Boolean(failOnceUrl);
  let stopping;
  const pending = new Set();
  const networkIds = new WeakMap();
  const listener = (event) => {
    const task = (async () => {
      const request = summarizeSyntheticTileRequest(event.request);
      const entry = {
        ...request,
        status: null,
        referrerOriginOnly: request.referrer.originOnly,
        fulfillment: "pending",
        failRequest: "not-attempted",
      };
      if (typeof event.networkId === "string")
        networkIds.set(entry, event.networkId);
      let recorded = false;
      try {
        const url = new URL(event.request.url);
        const headers = event.request.headers ?? {};
        const referrer =
          Object.entries(headers).find(
            ([name]) => name.toLowerCase() === "referer",
          )?.[1] ?? null;
        if (typeof referrer === "string") new URL(referrer);
        const reasons = [];
        if (!request.hostValid) reasons.push("host");
        if (request.queryHasContents) reasons.push("query");
        if (request.fragmentHasContents) reasons.push("fragment");
        if (event.request.method !== "GET") reasons.push("method");
        if (!request.pathShapeValid) reasons.push("path-shape");
        else if (!request.zoomValid) reasons.push("zoom");
        else {
          if (!request.xValid) reasons.push("x-range");
          if (!request.yValid) reasons.push("y-range");
        }
        if (request.credentialsPresent) reasons.push("credentials");
        if (!request.referrer.originOnly) reasons.push("referrer");
        let status = 200;
        if (reasons.length) {
          violations.push({ entry, reasons });
          status = 400;
        } else if (failurePending && url.href === failOnceUrl) {
          failurePending = false;
          status = 503;
        }
        entry.status = status;
        responses.push(entry);
        recorded = true;
        await cdp.send("Fetch.fulfillRequest", {
          requestId: event.requestId,
          responseCode: status,
          responseHeaders: [
            { name: "Content-Type", value: "image/png" },
            {
              name: "Cache-Control",
              value: status === 200 ? "public, max-age=86400" : "no-store",
            },
          ],
          ...(status === 200 ? { body: SYNTHETIC_MAP_TILE } : { body: "" }),
        });
        entry.fulfillment = "fulfilled";
      } catch {
        entry.fulfillment = "failed";
        if (!recorded) responses.push(entry);
        violations.push({
          entry,
          reasons: [
            !parseMapDiagnosticUrl(event.request?.url)
              ? "invalid-url"
              : entry.referrer.present && entry.referrer.origin === null
                ? "invalid-referrer"
                : "synthetic-response-failed",
          ],
        });
        try {
          await cdp.send("Fetch.failRequest", {
            requestId: event.requestId,
            errorReason: "Failed",
          });
          entry.failRequest = "sent";
        } catch {
          entry.failRequest = "failed";
        }
      }
    })();
    pending.add(task);
    task.finally(() => pending.delete(task));
  };
  const unsubscribe = cdp.on("Fetch.requestPaused", listener);
  await cdp.send("Fetch.enable", {
    patterns: [
      {
        urlPattern: "https://tile.openstreetmap.org/*",
        requestStage: "Request",
      },
    ],
  });
  browser?.setMapConsolePrivacy?.(true);
  const fixture = {
    responses,
    violations,
    getNetwork(entry) {
      return browser?.getTileRequestById?.(networkIds.get(entry)) ?? null;
    },
    async stop() {
      if (!stopping) {
        stopping = (async () => {
          try {
            unsubscribe();
            await cdp.send("Fetch.disable");
            await Promise.all(pending);
            if (failurePending) {
              violations.push({
                entry: null,
                reasons: ["expected-failure-not-requested"],
              });
            }
          } finally {
            try {
              if (violations.length) {
                await browser?.recordSyntheticTileFixtureFailure?.(
                  fixture,
                  consoleStart,
                );
              }
            } finally {
              browser?.setMapConsolePrivacy?.(false);
            }
          }
        })();
      }
      await stopping;
    },
  };
  return fixture;
}

function browserTileViolationReasons(request) {
  const reasons = [];
  if (request.method !== "GET") reasons.push("method");
  if (request.credentialsPresent) reasons.push("credentials");
  if (!request.browserUrlValid) reasons.push("url");
  if (
    !request.referrer.present ||
    !request.referrer.originValid ||
    !request.referrer.pathValid
  )
    reasons.push("referrer");
  if (request.initiatorType === null) reasons.push("initiator");
  return reasons;
}

function tileFailureRequest(request, network = request) {
  return {
    requestNumber: network?.requestNumber ?? null,
    url: request.url,
    method: request.method,
    host: request.host,
    path: request.path,
    hostValid: request.hostValid,
    pathShapeValid: request.pathShapeValid,
    pathValid: request.pathValid,
    zoomValid: request.zoomValid,
    xValid: request.xValid,
    yValid: request.yValid,
    browserUrlValid: request.browserUrlValid,
    queryPresent: request.queryPresent,
    fragmentPresent: request.fragmentPresent,
    urlCredentialsPresent: request.urlCredentialsPresent,
    referrer: request.referrer,
    credentialHeaders: request.credentialHeaders,
    initiator: { type: network?.initiatorType ?? null },
    responseStatus: network?.responseStatus ?? null,
    completion: network?.completion ?? "unavailable",
    canceled: network?.canceled ?? null,
    blockedReasonPresent: network?.blockedReasonPresent ?? null,
  };
}

export function syntheticTilePolicyFailure({
  browser,
  fixtures,
  requireRequests = true,
  consoleStart = 0,
  geolocationCalls = null,
}) {
  const tileRequests = browser.tileRequests;
  const fixtureViolations = fixtures.flatMap((fixture) =>
    fixture.violations.map(({ entry, reasons }) => ({
      entry,
      reasons,
      network: entry ? fixture.getNetwork?.(entry) ?? null : null,
    })),
  );
  const badRequests = tileRequests
    .map((request) => ({ request, reasons: browserTileViolationReasons(request) }))
    .filter(({ reasons }) => reasons.length);
  const geocoding = browser.geocodingRequests;
  const missingRequests = requireRequests && tileRequests.length === 0;
  if (
    !missingRequests &&
    fixtureViolations.length === 0 &&
    badRequests.length === 0 &&
    geocoding.length === 0
  )
    return null;
  const consoleFindings = (browser.mapConsoleFindings ?? []).slice(consoleStart);
  return {
    evidenceVersion: 1,
    runner: "frontend/tools/browser-check.mjs",
    scope: "Synthetic OSM tile-policy failure; values and query contents are not retained.",
    observedTileRequests: tileRequests.length,
    missingTileRequests: missingRequests,
    fixtureViolationCount: fixtureViolations.length,
    fixtureViolations: fixtureViolations
      .slice(0, TILE_FAILURE_EVIDENCE_LIMIT)
      .map(({ entry, reasons, network }) => ({
        reasons,
        request: entry ? tileFailureRequest(entry, network) : null,
        fixtureResponseStatus: entry?.status ?? null,
        fulfillment: entry?.fulfillment ?? "unavailable",
        failRequest: entry?.failRequest ?? "unavailable",
      })),
    browserViolationCount: badRequests.length,
    browserViolations: badRequests
      .slice(0, TILE_FAILURE_EVIDENCE_LIMIT)
      .map(({ request, reasons }) => ({
        reasons,
        request: tileFailureRequest(request),
      })),
    geocodingRequestCount: geocoding.length,
    geocodingRequests: geocoding
      .slice(0, TILE_FAILURE_EVIDENCE_LIMIT)
      .map((request) => ({
        requestNumber: request.requestNumber,
        host: request.host,
        path: request.path,
        method: request.method,
        queryPresent: request.queryPresent,
        initiator: { type: request.initiatorType },
        responseStatus: request.responseStatus,
        completion: request.completion,
        canceled: request.canceled,
        blockedReasonPresent: request.blockedReasonPresent,
      })),
    consoleFindingCount: consoleFindings.length,
    consoleFindings: consoleFindings.slice(-TILE_FAILURE_EVIDENCE_LIMIT),
    geolocationCalls: Number.isSafeInteger(geolocationCalls)
      ? geolocationCalls
      : null,
    entryLimit: TILE_FAILURE_EVIDENCE_LIMIT,
  };
}

export function assertSyntheticTilePolicy(options) {
  if (syntheticTilePolicyFailure(options)) {
    throw new Error(
      "Observed tile requests violated the synthetic OSM host/path/referrer policy or geocoding prohibition.",
    );
  }
}

export async function recordSyntheticTilePolicyFailure({
  evidenceDir,
  report,
  filename = "feature-t9-tile-policy-failure.json",
  ...options
}) {
  const evidence = syntheticTilePolicyFailure(options);
  if (!evidence) return null;
  const serialized = JSON.stringify(evidence);
  report(`Synthetic OSM tile-policy failure evidence: ${serialized}`);
  await writeBrowserEvidenceFile(
    evidenceDir,
    filename,
    `${JSON.stringify(evidence, null, 2)}\n`,
  );
  return evidence;
}

export function createSyntheticTileFixtureFailureRecorder({
  browser,
  evidenceDir,
  report,
  signal,
  readGeolocation,
  onEvidence,
}) {
  let sequence = 0;
  return async (fixture, consoleStart) => {
    if (
      fixture.violations.some(({ entry }) => {
        const completion = entry ? fixture.getNetwork(entry)?.completion : null;
        return entry && (completion === "pending" || completion == null);
      })
    ) {
      await delay(250, signal).catch(() => {});
    }
    const geolocationCalls = await Promise.resolve()
      .then(readGeolocation)
      .catch(() => null);
    const evidence = await recordSyntheticTilePolicyFailure({
      browser,
      fixtures: [fixture],
      requireRequests: false,
      consoleStart,
      geolocationCalls,
      evidenceDir,
      report,
      filename: `feature-t9-tile-policy-failure-fixture-${++sequence}.json`,
    });
    onEvidence(evidence);
  };
}

export async function withSyntheticTilePolicyDiagnostics(
  {
    browser,
    fixtures,
    stopFixture,
    didReachPolicyCheck,
    consoleStart,
    readGeolocation,
    evidenceDir,
    report,
    signal,
    onEvidence,
  },
  run,
) {
  browser.setMapConsolePrivacy?.(true);
  let result;
  let failed = false;
  let firstError;
  const retainFirstError = (error) => {
    if (!failed) {
      failed = true;
      firstError = error;
    }
  };
  try {
    result = await run();
  } catch (error) {
    retainFirstError(error);
  }
  try {
    await stopFixture();
  } catch (error) {
    retainFirstError(error);
  }
  try {
    const options = {
      browser,
      fixtures: fixtures(),
      requireRequests: didReachPolicyCheck(),
      consoleStart,
    };
    if (syntheticTilePolicyFailure(options)) {
      try {
        assertSyntheticTilePolicy(options);
      } catch (error) {
        retainFirstError(error);
      }
      if (
        browser.tileRequests.some(
          (request) =>
            browserTileViolationReasons(request).length &&
            request.completion === "pending",
        ) ||
        options.fixtures.some((fixture) =>
          fixture.violations.some(
            ({ entry }) =>
              entry && fixture.getNetwork?.(entry)?.completion === "pending",
          ),
        )
      ) {
        await delay(250, signal).catch(() => {});
      }
      const geolocationCalls = await Promise.resolve()
        .then(readGeolocation)
        .catch(() => null);
      onEvidence(
        await recordSyntheticTilePolicyFailure({
          ...options,
          geolocationCalls,
          evidenceDir,
          report,
        }),
      );
    }
  } catch (error) {
    retainFirstError(error);
  } finally {
    try {
      browser.setMapConsolePrivacy?.(false);
    } catch (error) {
      retainFirstError(error);
    }
  }
  if (failed) throw firstError;
  return result;
}

async function clickFlightRecordById(cdp, flightId, signal, label) {
  const expression = `(() => {
    const matches = [...document.querySelectorAll(".data-table tbody tr a.table-link")].filter((anchor) => {
      try {
        if (new URL(anchor.href, location.href).pathname !== ${JSON.stringify(`/flights/${flightId}`)}
          || anchor.getClientRects().length === 0) return false;
        for (let current = anchor; current; current = current.parentElement) {
          const style = getComputedStyle(current);
          if (style.display === "none" || style.visibility === "hidden" || style.visibility === "collapse") return false;
        }
        return true;
      } catch {
        return false;
      }
    });
    return matches.length === 1;
  })()`;
  await waitForBrowser(
    cdp,
    expression,
    signal,
    `Expected one visible ${label}.`,
  );
  const clicked = await browserEvaluate(
    cdp,
    `(() => {
    const matches = [...document.querySelectorAll(".data-table tbody tr a.table-link")].filter((anchor) => {
      try {
        if (new URL(anchor.href, location.href).pathname !== ${JSON.stringify(`/flights/${flightId}`)}
          || anchor.getClientRects().length === 0) return false;
        for (let current = anchor; current; current = current.parentElement) {
          const style = getComputedStyle(current);
          if (style.display === "none" || style.visibility === "hidden" || style.visibility === "collapse") return false;
        }
        return true;
      } catch {
        return false;
      }
    });
    if (matches.length !== 1) return false;
    matches[0].click();
    return true;
  })()`,
  );
  if (!clicked) throw new Error(`The unique ${label} could not be activated.`);
}

async function pressBrowserKey(cdp, key, keyCode, codeOverride = null, modifiers = 0) {
  const keyEvent = {
    key,
    modifiers,
    code:
      codeOverride ??
      (key === " "
        ? "Space"
        : /^[a-z]$/i.test(key)
          ? `Key${key.toUpperCase()}`
          : key),
    windowsVirtualKeyCode: keyCode,
    nativeVirtualKeyCode: keyCode,
  };
  await cdp.send("Input.dispatchKeyEvent", { type: "keyDown", ...keyEvent });
  if (key === "Enter") {
    await cdp.send("Input.dispatchKeyEvent", {
      type: "char",
      ...keyEvent,
      text: "\r",
      unmodifiedText: "\r",
    });
  } else if (/^[a-z]$/i.test(key)) {
    await cdp.send("Input.dispatchKeyEvent", {
      type: "char",
      ...keyEvent,
      text: key,
      unmodifiedText: key,
    });
  }
  await cdp.send("Input.dispatchKeyEvent", { type: "keyUp", ...keyEvent });
}

export async function activateRevokeWithKeyboard(cdp, signal, timeoutMs = 2_000) {
  const clickExpression = "(window.__t22RevokeClickEvents?.length ?? 0) > 0";
  const enterTimeout = new Error("The focused revoke button did not receive an Enter-activated click.");
  await pressBrowserKey(cdp, "Enter", 13);
  try {
    await waitForBrowser(cdp, clickExpression, signal, enterTimeout.message, timeoutMs, enterTimeout);
    return "Enter";
  } catch (error) {
    if (error !== enterTimeout) throw error;
    checkAborted(signal);
    // A click can arrive during the last polling delay, before the deadline.
    if (await browserEvaluate(cdp, clickExpression)) return "Enter";
    checkAborted(signal);
    await pressBrowserKey(cdp, " ", 32);
    await waitForBrowser(
      cdp,
      clickExpression,
      signal,
      "The focused revoke button did not receive an Enter or Space-activated click.",
      timeoutMs,
    );
    return "Space";
  }
}

async function setBrowserFile(cdp, selector, filePath) {
  const { root } = await cdp.send("DOM.getDocument", { depth: -1 });
  const { nodeId } = await cdp.send("DOM.querySelector", {
    nodeId: root.nodeId,
    selector,
  });
  if (!nodeId)
    throw new Error(`The browser could not find the file input ${selector}.`);
  await cdp.send("DOM.setFileInputFiles", { files: [filePath], nodeId });
}

async function readBrowserFocus(cdp) {
  return browserEvaluate(
    cdp,
    `(() => {
    const active = document.activeElement;
    if (!active) return null;
    return {
      tagName: active.tagName,
      id: active.id || null,
      role: active.getAttribute("role"),
      ariaLabel: active.getAttribute("aria-label"),
      text: active === document.body ? "" : (active.innerText || active.value || "").trim().slice(0, 100),
      isAddControl: active === document.querySelector(".page-heading button.button-primary"),
      isCancel: active.matches('.modal-body button.button-secondary')
        && active.innerText.trim() === "Cancel",
      selectedOptions: active instanceof HTMLSelectElement
        ? [...active.selectedOptions].map((option) => option.textContent.trim()) : [],
      selection: typeof active.selectionStart === "number"
        ? { start: active.selectionStart, end: active.selectionEnd } : null,
      documentSelection: document.getSelection()?.toString() ?? "",
      documentVisibility: document.visibilityState,
    };
  })()`,
  );
}

async function focusNextByKeyboard(
  cdp,
  predicate,
  label,
  signal,
  maximumTabs = 120,
) {
  const startingFocus = await readBrowserFocus(cdp);
  for (let count = 0; count < maximumTabs; count += 1) {
    checkAborted(signal);
    await pressBrowserKey(cdp, "Tab", 9);
    const focus = await readBrowserFocus(cdp);
    if (predicate(focus)) {
      return {
        startingFocus,
        focus,
        tabs: count + 1,
        inputSequence: Array.from({ length: count + 1 }, () => "Tab"),
      };
    }
  }
  throw new Error(
    `The browser keyboard could not focus ${label} within ${maximumTabs} Tab presses.`,
  );
}

async function focusControlByKeyboard(
  cdp,
  predicate,
  label,
  signal,
  maximumTabs = 240,
) {
  await browserEvaluate(
    cdp,
    `(() => {
    if (document.activeElement instanceof HTMLElement) document.activeElement.blur();
    return true;
  })()`,
  );
  return focusNextByKeyboard(cdp, predicate, label, signal, maximumTabs);
}

function browserKeyEventFor(character) {
  const isLetter = /^[a-z]$/i.test(character);
  const isDigit = /^[0-9]$/.test(character);
  const code = isLetter
    ? `Key${character.toUpperCase()}`
    : isDigit
      ? `Digit${character}`
      : character === " "
        ? "Space"
        : character === "-"
          ? "Minus"
          : character === "."
            ? "Period"
            : character === "_"
              ? "Minus"
              : character;
  const virtualKeyCode =
    character === " "
      ? 32
      : character.toUpperCase().charCodeAt(0);
  return { key: character, code, virtualKeyCode };
}

async function typeTextWithBrowserKeyboard(cdp, selector, value) {
  const ready = await browserEvaluate(
    cdp,
    `(() => {
    const element = document.querySelector(${JSON.stringify(selector)});
    if (!element || element.disabled) return false;
    element.focus();
    if (typeof element.select === "function") element.select();
    return true;
  })()`,
  );
  if (!ready)
    throw new Error(`A required text field was not ready: ${selector}.`);
  for (const character of value) {
    const keyEvent = browserKeyEventFor(character);
    await cdp.send("Input.dispatchKeyEvent", {
      type: "keyDown",
      ...keyEvent,
      windowsVirtualKeyCode: keyEvent.virtualKeyCode,
      nativeVirtualKeyCode: keyEvent.virtualKeyCode,
    });
    await cdp.send("Input.dispatchKeyEvent", {
      type: "char",
      ...keyEvent,
      text: character,
      unmodifiedText: character,
      windowsVirtualKeyCode: keyEvent.virtualKeyCode,
      nativeVirtualKeyCode: keyEvent.virtualKeyCode,
    });
    await cdp.send("Input.dispatchKeyEvent", {
      type: "keyUp",
      ...keyEvent,
      windowsVirtualKeyCode: keyEvent.virtualKeyCode,
      nativeVirtualKeyCode: keyEvent.virtualKeyCode,
    });
  }
  const after = await browserEvaluate(
    cdp,
    `(() => {
    const element = document.querySelector(${JSON.stringify(selector)});
    return {
      value: element?.value ?? null,
      focused: document.activeElement === element,
    };
  })()`,
  );
  if (!after.focused || after.value !== value) {
    throw new Error(
      `Actual browser keyboard text input did not update ${selector}: ${JSON.stringify(after)}.`,
    );
  }
  return after;
}

function localDateTime(minutesAfterPastHour) {
  const date = new Date(
    Date.now() - 60 * 60_000 + minutesAfterPastHour * 60_000,
  );
  const localDate = new Date(
    date.getTime() - date.getTimezoneOffset() * 60_000,
  );
  return localDate.toISOString().slice(0, 16);
}

export async function createFlightThroughUi(
  browser,
  {
    pilotName,
    modelName,
    airfieldName,
    durationSeconds,
    takeoffLandingCount = 1,
    event,
    minutesAfterPastHour,
    takeoffAt,
  },
  signal,
) {
  const { cdp, apiEvents } = browser;
  const startSequence = apiEvents.at(-1)?.sequence ?? 0;
  await click(cdp, ".page-heading button.button-primary");
  await selectOption(cdp, "#flight-pilot", pilotName, signal, { exact: true });
  await selectOption(cdp, "#flight-model", modelName, signal, { pilotName });
  await selectOption(cdp, "#flight-airfield", airfieldName, signal, {
    exact: true,
  });
  const selectedIds = await browserEvaluate(
    cdp,
    `(() => ({
    pilotId: Number(document.querySelector("#flight-pilot")?.value),
    modelId: Number(document.querySelector("#flight-model")?.value),
    airfieldId: Number(document.querySelector("#flight-airfield")?.value),
    batteryIds: [...(document.querySelector("#flight-batteries")?.selectedOptions ?? [])]
      .map((option) => Number(option.value)),
  }))()`,
  );
  if (
    !Number.isInteger(selectedIds.pilotId) ||
    !Number.isInteger(selectedIds.modelId) ||
    !Number.isInteger(selectedIds.airfieldId) ||
    selectedIds.batteryIds.length !== 0
  ) {
    throw new Error(
      "The UI-selected flight resource IDs or empty battery selection were invalid.",
    );
  }
  const takeoffInput = takeoffAt
    ? new Date(
        Date.parse(takeoffAt) -
          new Date(takeoffAt).getTimezoneOffset() * 60_000,
      )
        .toISOString()
        .slice(0, 16)
    : localDateTime(minutesAfterPastHour);
  await typeInto(cdp, "#flight-takeoff", takeoffInput);
  await typeInto(cdp, "#flight-duration", String(durationSeconds));
  await typeInto(
    cdp,
    "#flight-takeoff-landing-count",
    String(takeoffLandingCount),
  );
  await typeInto(cdp, "#flight-event", event);
  await clickText(cdp, "Save flight", {
    selector: 'form.modal-body button[type="submit"]',
    exact: true,
  });
  await waitForApiResponses(
    browser,
    startSequence,
    ["/api/flights"],
    signal,
    "The UI-created synthetic flight did not finish its authoritative register refresh.",
  );
  const posts = apiEvents.filter(
    (item) =>
      item.type === "response" &&
      item.startedAtSequence > startSequence &&
      item.method === "POST" &&
      item.pathname === "/api/flights",
  );
  if (posts.length !== 1 || posts[0].status !== 201) {
    throw new Error(
      "The flight editor did not issue exactly one successful POST /api/flights.",
    );
  }
  const request = apiEvents.find(
    (item) => item.type === "request" && item.requestId === posts[0].requestId,
  );
  const summary = request?.flightRequestSummary;
  if (
    !summary ||
    summary.pilotId !== selectedIds.pilotId ||
    summary.modelId !== selectedIds.modelId ||
    summary.airfieldId !== selectedIds.airfieldId ||
    !Array.isArray(summary.batteryIds) ||
    summary.batteryIds.length !== 0 ||
    summary.durationSeconds !== durationSeconds ||
    summary.takeoffLandingCount !== takeoffLandingCount ||
    summary.event !== event
  ) {
    throw new Error(
      "The POST /api/flights payload did not preserve the exact empty-battery synthetic form values.",
    );
  }
  return {
    requestSummary: summary,
    selectedResourceIds: selectedIds,
    responseStatus: posts[0].status,
    sequence: posts[0].startedAtSequence,
  };
}

export function guideModelResponseContext(apiEvents, pilotId) {
  const response = apiEvents.findLast(
    (event) =>
      event.type === "response" &&
      event.method === "GET" &&
      event.pathname === "/api/models" &&
      String(event.pilotId) === String(pilotId),
  );
  return response
    ? {
        method: response.method,
        path: response.pathname,
        status: response.status ?? null,
        queriedPilot: response.pilotId ?? null,
        models: response.modelSummary ?? null,
        summaryUnavailable: response.modelSummaryUnavailable ?? false,
      }
    : {
        method: "GET",
        path: "/api/models",
        status: "not observed",
        queriedPilot: String(pilotId),
        models: null,
      };
}

export async function selectGuideFlightModel(
  cdp,
  apiEvents,
  { pilotId, pilotName, modelName },
  signal,
) {
  return selectOption(cdp, "#flight-model", modelName, signal, {
    pilotName,
    responseContext: () => guideModelResponseContext(apiEvents, pilotId),
  });
}

export function guideBatteryResponseContext(
  apiEvents,
  { pilotId, pilotName, batteryName },
) {
  const response = apiEvents.findLast(
    (event) =>
      event.type === "response" &&
      event.method === "GET" &&
      event.pathname === "/api/batteries",
  );
  const pilotBatteries = Array.isArray(response?.batterySummary)
    ? response.batterySummary.filter(
        (battery) => String(battery.pilotId) === String(pilotId),
      )
    : null;
  return {
    method: response?.method ?? "GET",
    path: response?.pathname ?? "/api/batteries",
    status: response?.status ?? "not observed",
    query: response?.query ?? null,
    selectedPilot: { name: pilotName, id: String(pilotId) },
    expectedPilot: { name: pilotName, id: String(pilotId) },
    expectedBattery: batteryName,
    pilotBatteries,
    matchingBatteries:
      pilotBatteries?.filter((battery) => battery.name === batteryName) ?? null,
    summaryUnavailable: response?.batterySummaryUnavailable ?? false,
  };
}

export async function selectGuideFlightBattery(
  cdp,
  apiEvents,
  { pilotId, pilotName, batteryName },
  signal,
) {
  return selectOption(cdp, "#flight-batteries", batteryName, signal, {
    multiple: true,
    pilotName,
    responseContext: () =>
      guideBatteryResponseContext(apiEvents, {
        pilotId,
        pilotName,
        batteryName,
      }),
  });
}

async function deferFlightCorrection(cdp, flightId) {
  let resolvePaused;
  const pausedRequest = new Promise((resolve) => {
    resolvePaused = resolve;
  });
  let paused = null;
  const observedPausedRequests = [];
  const removeListener = cdp.on("Fetch.requestPaused", (event) => {
    let pathname = "";
    let origin = null;
    try {
      const requestUrl = new URL(event.request.url);
      pathname = requestUrl.pathname;
      origin = requestUrl.origin;
    } catch {
      /* Non-URL requests are not the target. */
    }
    observedPausedRequests.push({
      method: event.request.method,
      origin,
      pathname,
    });
    if (
      event.request.method === "PUT" &&
      pathname === `/api/flights/${flightId}`
    ) {
      paused = event;
      resolvePaused(event);
    } else {
      cdp
        .send("Fetch.continueRequest", { requestId: event.requestId })
        .catch(() => {});
    }
  });
  await cdp.send("Fetch.enable", {
    patterns: [
      {
        urlPattern: `http://127.0.0.1:5173/api/flights/${flightId}`,
        requestStage: "Request",
      },
    ],
  });
  return {
    async wait(signal) {
      return Promise.race([
        pausedRequest,
        (async () => {
          await delay(15_000, signal);
          throw new Error(
            `The synthetic correction PUT for flight ${flightId} was not intercepted; paused requests: ${JSON.stringify(
              observedPausedRequests,
            )}.`,
          );
        })(),
      ]);
    },
    async continueRequest() {
      if (!paused)
        throw new Error(
          "No deferred flight correction request was available to continue.",
        );
      await cdp.send("Fetch.continueRequest", { requestId: paused.requestId });
      paused = null;
    },
    async stop() {
      try {
        if (paused)
          await cdp.send("Fetch.continueRequest", {
            requestId: paused.requestId,
          });
      } finally {
        paused = null;
        removeListener();
        await cdp.send("Fetch.disable");
      }
    },
  };
}

async function visibleText(cdp) {
  return browserEvaluate(cdp, 'document.body?.innerText ?? ""');
}

function isRenderedVisible(element) {
  if (!element || !element.getClientRects().length) return false;
  const elementStyle = getComputedStyle(element);
  if (
    elementStyle.visibility === "hidden" ||
    elementStyle.visibility === "collapse" ||
    elementStyle.contentVisibility === "hidden" ||
    Number.parseFloat(elementStyle.opacity) <= 0
  ) {
    return false;
  }
  for (
    let current = element.parentElement;
    current;
    current = current.parentElement
  ) {
    const style = getComputedStyle(current);
    if (
      style.display === "none" ||
      style.contentVisibility === "hidden" ||
      Number.parseFloat(style.opacity) <= 0
    ) {
      return false;
    }
  }
  return true;
}

function inspectViewportElementVisibility(element) {
  const describe = (rect) =>
    rect
      ? {
          left: rect.left,
          top: rect.top,
          right: rect.right,
          bottom: rect.bottom,
        }
      : null;
  const rect = element?.getBoundingClientRect?.();
  const result = {
    visible: false,
    rect: describe(rect),
    visibleRect: null,
    clippedBy: [],
    reason: null,
  };
  if (!element || !rect || !element.getClientRects().length) {
    result.reason = "missing-layout-box";
    return result;
  }
  const view = element.ownerDocument?.defaultView;
  if (!view) {
    result.reason = "missing-document-view";
    return result;
  }
  const elementStyle = view.getComputedStyle(element);
  if (
    elementStyle.visibility === "hidden" ||
    elementStyle.visibility === "collapse"
  ) {
    result.reason = "hidden-style";
    return result;
  }
  let visibleRect = {
    left: Math.max(rect.left, 0),
    top: Math.max(rect.top, 0),
    right: Math.min(rect.right, view.innerWidth),
    bottom: Math.min(rect.bottom, view.innerHeight),
  };
  if (
    visibleRect.right <= visibleRect.left ||
    visibleRect.bottom <= visibleRect.top
  ) {
    result.reason = "outside-viewport";
    return result;
  }
  for (
    let ancestor = element;
    ancestor;
    ancestor = ancestor.parentElement
  ) {
    const style = view.getComputedStyle(ancestor);
    if (
      style.display === "none" ||
      style.contentVisibility === "hidden" ||
      (style.opacity !== "" && Number(style.opacity) <= 0)
    ) {
      result.reason = "hidden-style";
      result.clippedBy.push(
        ancestor.id || ancestor.className || ancestor.tagName,
      );
      return result;
    }
    if (ancestor === element) continue;
    const overflowX = style.overflowX || style.overflow;
    const overflowY = style.overflowY || style.overflow;
    const ancestorRect = ancestor.getBoundingClientRect();
    const clientLeft = ancestorRect.left + ancestor.clientLeft;
    const clientTop = ancestorRect.top + ancestor.clientTop;
    const clientRight = clientLeft + ancestor.clientWidth;
    const clientBottom = clientTop + ancestor.clientHeight;
    const clipsX = ["auto", "scroll", "hidden", "clip"].includes(overflowX);
    const clipsY = ["auto", "scroll", "hidden", "clip"].includes(overflowY);
    if (clipsX) {
      visibleRect.left = Math.max(visibleRect.left, clientLeft);
      visibleRect.right = Math.min(visibleRect.right, clientRight);
    }
    if (clipsY) {
      visibleRect.top = Math.max(visibleRect.top, clientTop);
      visibleRect.bottom = Math.min(visibleRect.bottom, clientBottom);
    }
    if (clipsX || clipsY) {
      result.clippedBy.push(
        ancestor.id || ancestor.className || ancestor.tagName,
      );
    }
    if (
      visibleRect.right <= visibleRect.left ||
      visibleRect.bottom <= visibleRect.top
    ) {
      result.reason = "clipped-by-ancestor";
      return result;
    }
  }
  result.visible = true;
  result.visibleRect = visibleRect;
  return result;
}

function hasOpaqueBackgroundColor(style) {
  const color = String(style.backgroundColor ?? "")
    .trim()
    .toLowerCase();
  if (!color || color === "transparent") return false;
  const slashAlpha = color.match(/\/\s*([\d.]+)\s*(%)?\s*\)$/u);
  if (slashAlpha) {
    const alpha =
      Number(slashAlpha[1]) / (slashAlpha[2] ? 100 : 1);
    return alpha >= 0.99;
  }
  if (/^(?:rgba|hsla)\(/u.test(color)) {
    const commaAlpha = color.match(/,\s*([\d.]+)\s*(%)?\s*\)$/u);
    if (!commaAlpha) return false;
    const alpha =
      Number(commaAlpha[1]) / (commaAlpha[2] ? 100 : 1);
    return alpha >= 0.99;
  }
  return true;
}

function collectPointerEventsNoneOverlays(button) {
  const document = button.ownerDocument;
  const view = document.defaultView;
  return [...document.querySelectorAll("*")].flatMap((candidate) => {
    if (
      candidate === button ||
      candidate.contains(button) ||
      button.contains(candidate)
    ) {
      return [];
    }
    const style = view.getComputedStyle(candidate);
    const opaqueColor = hasOpaqueBackgroundColor(style);
    const hasBackgroundImage =
      Boolean(style.backgroundImage) && style.backgroundImage !== "none";
    const hasImageContent =
      view.HTMLImageElement &&
      candidate instanceof view.HTMLImageElement &&
      candidate.complete &&
      candidate.naturalWidth > 0;
    if (
      style.pointerEvents !== "none" ||
      (!opaqueColor && !hasBackgroundImage && !hasImageContent) ||
      !isRenderedVisible(candidate) ||
      !candidate.getClientRects().length
    ) {
      return [];
    }
    let opacity = 1;
    for (
      let ancestor = candidate;
      ancestor;
      ancestor = ancestor.parentElement
    ) {
      const ancestorOpacity = Number.parseFloat(
        view.getComputedStyle(ancestor).opacity,
      );
      if (Number.isFinite(ancestorOpacity)) opacity *= ancestorOpacity;
    }
    return opacity >= 0.99
      ? [{ element: candidate, opaqueColor }]
      : [];
  });
}

function hasPointerEventsNoneOverlayAt(button, overlay, x, y) {
  const document = button.ownerDocument;
  const rect = overlay.getBoundingClientRect();
  if (
    x < rect.left ||
    x > rect.right ||
    y < rect.top ||
    y > rect.bottom
  ) {
    return false;
  }
  const previousValue = overlay.style.getPropertyValue("pointer-events");
  const previousPriority = overlay.style.getPropertyPriority("pointer-events");
  let obscuresButton = false;
  try {
    overlay.style.setProperty("pointer-events", "auto", "important");
    const hit = document.elementFromPoint(x, y);
    obscuresButton = hit === overlay || overlay.contains(hit);
  } finally {
    if (previousValue) {
      overlay.style.setProperty(
        "pointer-events",
        previousValue,
        previousPriority,
      );
    } else {
      overlay.style.removeProperty("pointer-events");
    }
  }
  return obscuresButton;
}

function buttonAccessibleName(button) {
  const labelledBy = button
    .getAttribute("aria-labelledby")
    ?.split(/\s+/u)
    .map(
      (id) =>
        button.ownerDocument.getElementById(id)?.innerText?.trim() ?? "",
    )
    .filter(Boolean)
    .join(" ");
  const ariaLabel = button.getAttribute("aria-label")?.trim();
  const view = button.ownerDocument.defaultView;
  const value =
    view?.HTMLInputElement && button instanceof view.HTMLInputElement
      ? button.value.trim()
      : button.innerText?.trim() || button.textContent?.trim() || "";
  return labelledBy || ariaLabel || value;
}

function inspectNamedControlVisibility(button, captureClip, registerOverlay) {
  const view = button.ownerDocument.defaultView;
  const viewportVisibility = inspectViewportElementVisibility(button);
  if (!viewportVisibility.visible) return viewportVisibility;
  let visibility = viewportVisibility;
  const rect = button.getBoundingClientRect();
  if (rect.width <= 0 || rect.height <= 0) {
    return { ...visibility, visible: false, reason: "empty-layout" };
  }
  if (captureClip) {
    visibility = inspectCaptureElementVisibility(button, {
      width: view.innerWidth,
      height: view.innerHeight,
    });
    if (!visibility.visible) return visibility;
  }
  if (
    captureClip &&
    (rect.left < captureClip.x ||
      rect.top < captureClip.y ||
      rect.right > captureClip.x + captureClip.width ||
      rect.bottom > captureClip.y + captureClip.height)
  ) {
    return { ...visibility, visible: false, reason: "outside-capture" };
  }
  const hitRect = captureClip ? rect : viewportVisibility.visibleRect;
  const fractions = captureClip
    ? [[0.5, 0.5]]
    : [
        [0.5, 0.5],
        [0.25, 0.25],
        [0.75, 0.25],
        [0.25, 0.75],
        [0.75, 0.75],
      ];
  const points = fractions.map(([x, y]) => ({
    x: hitRect.left + (hitRect.right - hitRect.left) * x,
    y: hitRect.top + (hitRect.bottom - hitRect.top) * y,
  }));
  const overlays = collectPointerEventsNoneOverlays(button);
  const pendingPoints = [];
  for (const point of points) {
    const hit = button.ownerDocument.elementFromPoint(point.x, point.y);
    if (!hit || (hit !== button && !button.contains(hit))) continue;
    let covered = false;
    const imageOverlays = [];
    for (const overlay of overlays) {
      if (!hasPointerEventsNoneOverlayAt(button, overlay.element, point.x, point.y))
        continue;
      if (overlay.opaqueColor) {
        covered = true;
        break;
      }
      imageOverlays.push(overlay.element);
    }
    if (covered) continue;
    if (!imageOverlays.length) return visibility;
    pendingPoints.push({ ...point, overlays: imageOverlays });
  }
  if (pendingPoints.length) {
    return {
      ...visibility,
      visible: false,
      reason: "image-occlusion-pending",
      imageProbes: pendingPoints.map(({ x, y, overlays: candidates }) => ({
        x,
        y,
        overlays: candidates.map(registerOverlay),
      })),
    };
  }
  return { ...visibility, visible: false, reason: "center-obscured" };
}

function namedButtonStateExpression(name, rootSelector = "body", captureClip, probeId) {
  return `(() => {
    const root = document.querySelector(${JSON.stringify(rootSelector)});
    const isRenderedVisible = ${isRenderedVisible.toString()};
    const inspectCaptureElementVisibility = ${inspectCaptureElementVisibility.toString()};
    const inspectViewportElementVisibility = ${inspectViewportElementVisibility.toString()};
    const hasOpaqueBackgroundColor = ${hasOpaqueBackgroundColor.toString()};
    const collectPointerEventsNoneOverlays = ${collectPointerEventsNoneOverlays.toString()};
    const hasPointerEventsNoneOverlayAt = ${hasPointerEventsNoneOverlayAt.toString()};
    const inspectNamedControlVisibility = ${inspectNamedControlVisibility.toString()};
    const buttonAccessibleName = ${buttonAccessibleName.toString()};
    const captureClip = ${JSON.stringify(captureClip ?? null)};
    const expectedName = ${JSON.stringify(name)}.replace(/\\s+/gu, " ").trim().toLowerCase();
    if (!root) return { rootPresent: false, matches: [] };
    const overlays = [];
    const registerOverlay = (element) => {
      let index = overlays.indexOf(element);
      if (index < 0) index = overlays.push(element) - 1;
      return index;
    };
    const matches = [...root.querySelectorAll('button, input[type="button"], input[type="submit"], input[type="reset"], [role="button"]')]
      .filter((button) => buttonAccessibleName(button)
        .replace(/\\s+/gu, " ").trim().toLowerCase() === expectedName);
    const controls = matches.map((button) => {
      const visibility = inspectNamedControlVisibility(button, captureClip, registerOverlay);
      const view = button.ownerDocument.defaultView;
      const isInput = view?.HTMLInputElement && button instanceof view.HTMLInputElement;
      return {
        name: buttonAccessibleName(button),
        text: isInput ? button.value.trim() : button.innerText?.trim() ?? "",
        visible: visibility.visible,
        visibilityReason: visibility.reason,
        bounds: visibility.rect ?? null,
        enabled: !button.matches(":disabled")
          && button.getAttribute("aria-disabled") !== "true",
        ...(visibility.imageProbes ? { imageProbes: visibility.imageProbes } : {}),
      };
    });
    if (overlays.length) {
      window.__flightlogNamedControlOverlayProbes ??= new Map();
      window.__flightlogNamedControlOverlayProbes.set(
        ${JSON.stringify(probeId)}, overlays.map((element) => ({ element, savedStyle: null })),
      );
    }
    return {
      rootPresent: true,
      matches: controls,
      probeCount: overlays.length,
      viewport: { width: innerWidth, height: innerHeight },
    };
  })()`;
}

async function probeImageOverlayOpacity(cdp, probeId, overlayIndex, points, viewport) {
  const left = Math.max(0, Math.floor(Math.min(...points.map((point) => point.x))));
  const top = Math.max(0, Math.floor(Math.min(...points.map((point) => point.y))));
  const right = Math.min(
    viewport.width,
    Math.ceil(Math.max(...points.map((point) => point.x)) + 1),
  );
  const bottom = Math.min(
    viewport.height,
    Math.ceil(Math.max(...points.map((point) => point.y)) + 1),
  );
  const clip = { x: left, y: top, width: right - left, height: bottom - top, scale: 1 };
  if (clip.width <= 0 || clip.height <= 0)
    throw new Error("The image-overlay probe is outside the browser viewport.");
  const entryExpression =
    `window.__flightlogNamedControlOverlayProbes?.get(${JSON.stringify(probeId)})?.[${overlayIndex}]`;
  const prepared = await browserEvaluate(
    cdp,
    `(() => {
      const entry = ${entryExpression};
      if (!entry?.element?.isConnected) return false;
      entry.savedStyle = entry.element.getAttribute("style");
      return true;
    })()`,
  );
  if (!prepared)
    throw new Error("The image-overlay probe lost its rendered element.");
  const frames = [];
  try {
    // Compare the image over black and white, then repeat with its image
    // painting disabled. The second pair proves the sample is not clipped.
    for (const { color, calibration } of [
      { color: "black", calibration: false },
      { color: "white", calibration: false },
      { color: "black", calibration: true },
      { color: "white", calibration: true },
    ]) {
      const applied = await browserEvaluate(
        cdp,
        `new Promise((resolve) => {
          const entry = ${entryExpression};
          if (!entry?.element?.isConnected) { resolve(false); return; }
          const element = entry.element;
          if (entry.savedStyle === null) element.removeAttribute("style");
          else element.setAttribute("style", entry.savedStyle);
          element.style.setProperty("transition", "none", "important");
          element.style.setProperty("background-color", ${JSON.stringify(color)}, "important");
          if (${calibration}) {
            element.style.setProperty("background-size", "0px 0px", "important");
            element.style.setProperty("background-repeat", "no-repeat", "important");
            element.style.setProperty("object-fit", "none", "important");
            element.style.setProperty("object-position", "-100000px -100000px", "important");
          }
          requestAnimationFrame(() => requestAnimationFrame(() => resolve(true)));
        })`,
      );
      if (!applied)
        throw new Error("The image-overlay probe lost its rendered element.");
      const { data } = await cdp.send("Page.captureScreenshot", {
        format: "png",
        fromSurface: true,
        captureBeyondViewport: false,
        clip,
      });
      if (!data) throw new Error("Chrome did not return an image-overlay probe.");
      frames.push(data);
    }
    const samples = await browserEvaluate(
      cdp,
      `(async () => {
        const sources = ${JSON.stringify(frames.map((data) => `data:image/png;base64,${data}`))};
        const points = ${JSON.stringify(points)};
        const clip = ${JSON.stringify(clip)};
        const images = await Promise.all(sources.map((source) => new Promise((resolve, reject) => {
          const image = new Image();
          image.onload = () => resolve(image);
          image.onerror = () => reject(new Error("An image-overlay probe could not be decoded."));
          image.src = source;
        })));
        return images.map((image) => {
          const canvas = document.createElement("canvas");
          canvas.width = image.naturalWidth;
          canvas.height = image.naturalHeight;
          const context = canvas.getContext("2d");
          if (!context) throw new Error("Canvas is unavailable for the image-overlay probe.");
          context.drawImage(image, 0, 0);
          return points.map((point) => {
            const x = Math.min(canvas.width - 1, Math.max(0,
              Math.floor((point.x - clip.x) * canvas.width / clip.width)));
            const y = Math.min(canvas.height - 1, Math.max(0,
              Math.floor((point.y - clip.y) * canvas.height / clip.height)));
            return Array.from(context.getImageData(x, y, 1, 1).data.slice(0, 3));
          });
        });
      })()`,
    );
    if (
      !Array.isArray(samples) ||
      samples.length !== 4 ||
      samples.some(
        (frame) =>
          !Array.isArray(frame) ||
          frame.length !== points.length ||
          frame.some(
            (pixel) =>
              !Array.isArray(pixel) ||
              pixel.length !== 3 ||
              pixel.some((value) => !Number.isInteger(value)),
          ),
      )
    ) {
      throw new Error("The image-overlay probe returned invalid pixel samples.");
    }
    const difference = (first, second) =>
      Math.max(...first.map((value, index) => Math.abs(value - second[index])));
    return points.map((_, index) => {
      const imageDifference = difference(samples[0][index], samples[1][index]);
      const calibrationDifference = difference(samples[2][index], samples[3][index]);
      return (
        calibrationDifference >= 32 &&
        imageDifference <= Math.max(1, calibrationDifference * 0.01)
      );
    });
  } finally {
    await browserEvaluate(
      cdp,
      `new Promise((resolve) => {
        const entry = ${entryExpression};
        if (entry?.element) {
          if (entry.savedStyle === null) entry.element.removeAttribute("style");
          else entry.element.setAttribute("style", entry.savedStyle);
        }
        requestAnimationFrame(() => requestAnimationFrame(() => resolve(true)));
      })`,
    );
  }
}

export async function inspectVisibleEnabledNamedControls(
  cdp,
  name,
  rootSelector = "body",
  captureClip = null,
) {
  const probeId = randomBytes(12).toString("hex");
  const state = await browserEvaluate(
    cdp,
    namedButtonStateExpression(name, rootSelector, captureClip, probeId),
  );
  if (!state?.rootPresent) {
    throw new Error(
      `Could not inspect controls named ${JSON.stringify(name)} because ${rootSelector} was missing.`,
    );
  }
  try {
    for (const control of state.matches) {
      const points = control.imageProbes;
      if (!points?.length) continue;
      const byOverlay = new Map();
      points.forEach((point, index) => {
        for (const overlay of point.overlays) {
          const group = byOverlay.get(overlay) ?? [];
          group.push({ x: point.x, y: point.y, index });
          byOverlay.set(overlay, group);
        }
      });
      const blockedPoints = new Set();
      for (const [overlay, group] of byOverlay) {
        const remaining = group.filter((point) => !blockedPoints.has(point.index));
        if (!remaining.length) continue;
        const opaque = await probeImageOverlayOpacity(
          cdp,
          probeId,
          overlay,
          remaining,
          state.viewport,
        );
        opaque.forEach((covered, index) => {
          if (covered) blockedPoints.add(remaining[index].index);
        });
      }
      control.visible = points.some((_, index) => !blockedPoints.has(index));
      control.visibilityReason = control.visible ? null : "center-obscured";
      delete control.imageProbes;
    }
  } finally {
    if (state.probeCount) {
      await browserEvaluate(
        cdp,
        `(() => {
          const probes = window.__flightlogNamedControlOverlayProbes;
          probes?.delete(${JSON.stringify(probeId)});
          if (probes?.size === 0) delete window.__flightlogNamedControlOverlayProbes;
          return true;
        })()`,
      );
    }
  }
  delete state.probeCount;
  delete state.viewport;
  const visibleEnabled = state.matches.filter(
    (control) => control.visible && control.enabled,
  );
  return { ...state, visibleEnabled, count: visibleEnabled.length };
}

export async function assertVisibleEnabledNamedControlCount(
  cdp,
  name,
  expectedCount,
  label,
  { rootSelector = "body", captureClip = null } = {},
) {
  const state = await inspectVisibleEnabledNamedControls(
    cdp,
    name,
    rootSelector,
    captureClip,
  );
  if (state.count !== expectedCount) {
    throw new Error(
      `Expected ${expectedCount} visible, enabled ${label} named ${JSON.stringify(name)}; found ${state.count}: ${JSON.stringify(state.matches)}.`,
    );
  }
  return state;
}

function visibilityExpression(selector) {
  return `(() => {
    const element = document.querySelector(${JSON.stringify(selector)});
    const isRenderedVisible = ${isRenderedVisible.toString()};
    return isRenderedVisible(element);
  })()`;
}

async function assertVisible(cdp, selector, label) {
  const visible = await browserEvaluate(cdp, visibilityExpression(selector));
  if (!visible) throw new Error(`Expected visible ${label}.`);
}

async function renderedTargetState(cdp, selector, { scroll = false } = {}) {
  const state = await browserEvaluate(
    cdp,
    `(() => {
    const selector = ${JSON.stringify(selector)};
    const matches = [...document.querySelectorAll(selector)];
    if (matches.length !== 1) return {
      selector, count: matches.length,
      viewport: { width: innerWidth, height: innerHeight },
      candidates: matches.slice(0, 4).map((element) => ({
        tag: element.tagName, id: element.id || null, text: (element.innerText || "").trim().slice(0, 100),
      })),
    };
    const element = matches[0];
    if (${JSON.stringify(Boolean(scroll))}) element.scrollIntoView({ block: "center", inline: "nearest" });
    const rectOf = (rect) => ({
      left: Math.round(rect.left * 100) / 100, top: Math.round(rect.top * 100) / 100,
      right: Math.round(rect.right * 100) / 100, bottom: Math.round(rect.bottom * 100) / 100,
      width: Math.round(rect.width * 100) / 100, height: Math.round(rect.height * 100) / 100,
    });
    const rect = element.getBoundingClientRect();
    const computed = [];
    const clipping = [];
    let styleVisible = true;
    for (let current = element; current; current = current.parentElement) {
      const style = getComputedStyle(current);
      const opacity = Number.parseFloat(style.opacity);
      const item = {
        tag: current.tagName,
        id: current.id || null,
        className: typeof current.className === "string" ? current.className : "",
        display: style.display,
        visibility: style.visibility,
        opacity: style.opacity,
        contentVisibility: style.contentVisibility,
        pointerEvents: style.pointerEvents,
      };
      computed.push(item);
      if (style.display === "none" || style.visibility === "hidden"
          || style.visibility === "collapse" || style.contentVisibility === "hidden"
          || !Number.isFinite(opacity) || opacity <= 0) styleVisible = false;
      const clipsX = /^(auto|scroll|hidden|clip)$/u.test(style.overflowX);
      const clipsY = /^(auto|scroll|hidden|clip)$/u.test(style.overflowY);
      if ((clipsX || clipsY) && current !== element) {
        const bounds = current.getBoundingClientRect();
        const left = bounds.left + current.clientLeft;
        const top = bounds.top + current.clientTop;
        const right = left + current.clientWidth;
        const bottom = top + current.clientHeight;
        const outside = (clipsX && (rect.left < left - 0.5 || rect.right > right + 0.5))
          || (clipsY && (rect.top < top - 0.5 || rect.bottom > bottom + 0.5));
        clipping.push({
          ...item,
          overflowX: style.overflowX, overflowY: style.overflowY,
          bounds: { left, top, right, bottom }, outside,
        });
      }
    }
    const isTitle = /^H[1-6]$/u.test(element.tagName);
    const sampleRects = [];
    if (isTitle) {
      const walker = document.createTreeWalker(element, NodeFilter.SHOW_TEXT);
      while (walker.nextNode()) {
        const node = walker.currentNode;
        if (!node.textContent?.trim()) continue;
        const range = document.createRange();
        range.selectNodeContents(node);
        for (const textRect of range.getClientRects()) {
          if (textRect.width > 0 && textRect.height > 0) sampleRects.push(textRect);
        }
      }
    }
    const points = [];
    const pushPoint = (source, bounds, fractions) => {
      for (const [xFraction, yFraction] of fractions) {
        points.push({
          source,
          x: bounds.left + bounds.width * xFraction,
          y: bounds.top + bounds.height * yFraction,
        });
      }
    };
    if (isTitle && sampleRects.length) {
      for (const [index, textRect] of sampleRects.entries()) {
        pushPoint("painted-title-text", textRect, [[0.25, 0.5], [0.5, 0.5], [0.75, 0.5]]);
        if (index >= 3) break;
      }
    } else {
      pushPoint("control-interior", rect, [[0.25, 0.5], [0.5, 0.5], [0.75, 0.5], [0.5, 0.25], [0.5, 0.75]]);
    }
    const hitTests = points.map((point) => {
      const hit = document.elementFromPoint(point.x, point.y);
      const accepted = Boolean(hit && (hit === element || element.contains(hit)));
      const hitRect = hit?.getBoundingClientRect();
      return {
        ...point, accepted,
        hit: hit ? {
          tag: hit.tagName, id: hit.id || null,
          className: typeof hit.className === "string" ? hit.className : "",
          text: (hit.innerText || hit.getAttribute("aria-label") || "").trim().slice(0, 90),
          bounds: hitRect ? rectOf(hitRect) : null,
        } : null,
      };
    });
    const viewportBounds = rect.left >= -0.5 && rect.top >= -0.5
      && rect.right <= innerWidth + 0.5 && rect.bottom <= innerHeight + 0.5;
    const hasLayout = element.getClientRects().length > 0 && rect.width > 0 && rect.height > 0;
    const clippingVisible = clipping.every((ancestor) => !ancestor.outside);
    const unobscured = hitTests.length > 0 && hitTests.every((point) => point.accepted);
    return {
      selector, count: 1,
      target: {
        tag: element.tagName, id: element.id || null,
        text: (element.innerText || element.getAttribute("aria-label") || "").trim().slice(0, 120),
        disabled: Boolean(element.disabled), bounds: rectOf(rect),
      },
      viewport: { width: innerWidth, height: innerHeight },
      hasLayout, styleVisible, viewportBounds, clippingVisible, unobscured,
      clipping, computed, hitTests,
      passed: hasLayout && styleVisible && viewportBounds && clippingVisible && unobscured,
    };
  })()`,
  );
  return state;
}

async function assertRenderedTarget(cdp, selector, label, options = {}) {
  let state;
  try {
    state = await renderedTargetState(cdp, selector, options);
  } catch (error) {
    const message = error instanceof Error ? error.message : String(error);
    throw new Error(`Could not measure rendered ${label} (${selector}): ${message}`);
  }
  if (!state?.passed) {
    throw new Error(
      `Rendered ${label} failed at ${JSON.stringify(state?.viewport ?? null)}: ${JSON.stringify(state)}.`,
    );
  }
  return state;
}

async function setBrowserViewport(cdp, width, height, signal) {
  checkAborted(signal);
  await cdp.send("Page.bringToFront");
  await cdp.send("Emulation.setDeviceMetricsOverride", {
    width,
    height,
    deviceScaleFactor: 1,
    mobile: false,
  });
  await browserEvaluate(
    cdp,
    "new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(() => resolve(true))))",
  );
  await waitForBrowser(
    cdp,
    `innerWidth === ${width} && innerHeight === ${height}`,
    signal,
    `Chrome did not render the requested ${width}x${height} CSS-pixel viewport.`,
  );
}

async function waitForVisible(cdp, selector, label, signal) {
  await waitForBrowser(
    cdp,
    visibilityExpression(selector),
    signal,
    `Expected visible ${label}.`,
  );
}

async function verifyCssVisibilityRegression(cdp) {
  const opaqueImage = `data:image/png;base64,${SYNTHETIC_MAP_TILE}`;
  const transparentImage = `data:image/svg+xml,${encodeURIComponent(
    '<svg xmlns="http://www.w3.org/2000/svg" width="2" height="2"></svg>',
  )}`;
  const fixtures = [
    {
      id: "browser-check-visible-control",
      expectedVisible: true,
      expectedReason: null,
      centerHit: true,
    },
    {
      id: "browser-check-hidden-opacity",
      ancestorStyle: "opacity:0",
      expectedVisible: false,
      expectedReason: "hidden-style",
      genericHidden: true,
    },
    {
      id: "browser-check-hidden-ancestor",
      ancestorStyle: "visibility:hidden",
      expectedVisible: false,
      expectedReason: "hidden-style",
      genericHidden: true,
    },
    {
      id: "browser-check-visible-visibility-override",
      ancestorStyle: "visibility:hidden",
      controlStyle: "visibility:visible",
      expectedVisible: true,
      expectedReason: null,
      centerHit: true,
    },
    {
      id: "browser-check-hidden-control",
      controlStyle: "visibility:hidden",
      expectedVisible: false,
      expectedReason: "hidden-style",
      genericHidden: true,
    },
    {
      id: "browser-check-clipped-control",
      ancestorStyle: "width:0;height:0;overflow:hidden",
      expectedVisible: false,
      expectedReason: "clipped-by-ancestor",
      centerHit: false,
    },
    {
      id: "browser-check-partly-clipped-control",
      ancestorStyle: "width:80px;height:60px;overflow:hidden",
      captureClip: { x: 0, y: 0, width: 400, height: 200 },
      expectedVisible: true,
      expectedReason: null,
      expectedCaptureVisible: false,
      expectedCaptureReason: "clipped-by-ancestor",
      expectedViewportCount: 1,
      expectedCaptureCount: 0,
      centerHit: true,
    },
    {
      id: "browser-check-offscreen-control",
      ancestorStyle: "left:-1000px",
      expectedVisible: false,
      expectedReason: "outside-viewport",
      centerHit: false,
    },
    {
      id: "browser-check-partly-offscreen-control",
      ancestorStyle: "left:-40px",
      captureClip: { x: 0, y: 0, width: 400, height: 200 },
      expectedVisible: true,
      expectedReason: null,
      expectedCaptureVisible: false,
      expectedCaptureReason: "outside-viewport",
      expectedViewportCount: 1,
      expectedCaptureCount: 0,
      centerHit: true,
    },
    {
      id: "browser-check-outside-capture-control",
      captureClip: { x: 200, y: 0, width: 200, height: 200 },
      expectedVisible: true,
      expectedReason: null,
      expectedCaptureVisible: false,
      expectedCaptureReason: "outside-capture",
      expectedViewportCount: 1,
      expectedCaptureCount: 0,
      centerHit: true,
    },
    {
      id: "browser-check-covered-control",
      overlay: true,
      overlayCoversControl: true,
      expectedVisible: false,
      expectedReason: "center-obscured",
      centerHit: false,
    },
    {
      id: "browser-check-opaque-pointer-events-none-overlay",
      overlay: true,
      overlayCoversControl: true,
      overlayPointerEvents: "none",
      expectedVisible: false,
      expectedReason: "center-obscured",
      centerHit: true,
    },
    {
      id: "browser-check-opaque-gradient-overlay",
      overlay: true,
      overlayCoversControl: true,
      overlayPointerEvents: "none",
      overlayBackgroundImage: "linear-gradient(black, black)",
      expectedVisible: false,
      expectedReason: "center-obscured",
      centerHit: true,
    },
    {
      id: "browser-check-transparent-gradient-overlay",
      overlay: true,
      overlayCoversControl: true,
      overlayPointerEvents: "none",
      overlayBackgroundImage: "linear-gradient(transparent, transparent)",
      expectedVisible: true,
      expectedReason: null,
      centerHit: true,
    },
    {
      id: "browser-check-translucent-gradient-overlay",
      overlay: true,
      overlayCoversControl: true,
      overlayPointerEvents: "none",
      overlayBackgroundImage:
        "linear-gradient(rgba(0, 0, 0, 0.5), rgba(0, 0, 0, 0.5))",
      expectedVisible: true,
      expectedReason: null,
      centerHit: true,
    },
    {
      id: "browser-check-clipped-gradient-overlay",
      overlay: true,
      overlayCoversControl: true,
      overlayPointerEvents: "none",
      overlayBackgroundImage: "linear-gradient(black, black)",
      overlayStyle: "background-clip:content-box;padding:20px;box-sizing:border-box",
      expectedVisible: true,
      expectedReason: null,
      centerHit: true,
    },
    {
      id: "browser-check-partial-gradient-overlay",
      overlay: true,
      overlayPointerEvents: "none",
      overlayBackgroundImage: "linear-gradient(black, black)",
      expectedVisible: true,
      expectedReason: null,
      expectedCaptureVisible: false,
      expectedCaptureReason: "center-obscured",
      expectedViewportCount: 1,
      expectedCaptureCount: 0,
      centerHit: true,
    },
    {
      id: "browser-check-opaque-background-image-overlay",
      overlay: true,
      overlayCoversControl: true,
      overlayPointerEvents: "none",
      overlayBackgroundImage: `url("${opaqueImage}")`,
      expectedVisible: false,
      expectedReason: "center-obscured",
      centerHit: true,
    },
    {
      id: "browser-check-transparent-background-image-overlay",
      overlay: true,
      overlayCoversControl: true,
      overlayPointerEvents: "none",
      overlayBackgroundImage: `url("${transparentImage}")`,
      expectedVisible: true,
      expectedReason: null,
      centerHit: true,
    },
    {
      id: "browser-check-opaque-img-overlay",
      overlay: true,
      overlayCoversControl: true,
      overlayPointerEvents: "none",
      overlayImageSrc: opaqueImage,
      expectedVisible: false,
      expectedReason: "center-obscured",
      centerHit: true,
    },
    {
      id: "browser-check-transparent-img-overlay",
      overlay: true,
      overlayCoversControl: true,
      overlayPointerEvents: "none",
      overlayImageSrc: transparentImage,
      expectedVisible: true,
      expectedReason: null,
      centerHit: true,
    },
    {
      id: "browser-check-duplicate-split-clip",
      ancestorStyle: "width:400px;height:60px",
      controlStyle: "left:220px",
      additionalControls: [{ id: "outside", style: "left:8px" }],
      captureClip: { x: 200, y: 0, width: 200, height: 200 },
      expectedVisible: true,
      expectedReason: null,
      expectedMatchCount: 2,
      expectedViewportCount: 2,
      expectedCaptureCount: 1,
      centerHit: true,
    },
    {
      id: "browser-check-native-input-button",
      nativeInputButton: true,
      viewerAbsenceNegativeControl: true,
      expectedVisible: true,
      expectedReason: null,
      centerHit: true,
    },
    {
      id: "browser-check-disabled-control",
      disabled: true,
      expectedVisible: true,
      expectedReason: null,
      centerHit: true,
    },
  ];
  for (const fixture of fixtures) {
    const { id } = fixture;
    const geometry = await browserEvaluate(
      cdp,
      `(async () => {
      const { id, ancestorStyle, controlStyle, overlay, overlayCoversControl,
        overlayPointerEvents, overlayBackgroundImage, overlayImageSrc, overlayStyle,
        disabled, nativeInputButton, additionalControls = [] } = ${JSON.stringify(fixture)};
      const ancestor = document.createElement("div");
      ancestor.id = id;
      ancestor.style.cssText = "position:fixed;left:24px;top:24px;width:200px;height:60px;z-index:2147483640;" + (ancestorStyle || "");
      const makeControl = ({ controlId, style, disabled: controlDisabled, input }) => {
        const control = document.createElement(input ? "input" : "button");
        control.id = controlId;
        control.style.cssText = "position:absolute;left:8px;top:8px;width:120px;height:30px;" + (style || "");
        if (input) {
          control.type = "button";
          control.value = "Add Airfield";
        } else {
          control.textContent = "Add Airfield";
          control.setAttribute("aria-label", "Add Airfield");
        }
        control.disabled = Boolean(controlDisabled);
        return control;
      };
      const control = makeControl({
        controlId: id + "-control",
        style: controlStyle,
        disabled,
        input: nativeInputButton,
      });
      ancestor.append(control);
      for (const additional of additionalControls) {
        ancestor.append(makeControl({
          controlId: id + "-" + additional.id,
          style: additional.style,
          disabled: additional.disabled,
          input: additional.input,
        }));
      }
      if (overlay) {
        const cover = document.createElement(overlayImageSrc ? "img" : "div");
        cover.id = id + "-overlay";
        const left = overlayCoversControl ? 8 : 58;
        const width = overlayCoversControl ? 120 : 20;
        const background = overlayBackgroundImage || overlayImageSrc
          ? "background-color:transparent;" : "background:black;";
        cover.style.cssText = "position:absolute;left:" + left + "px;top:8px;width:" + width + "px;height:30px;z-index:1;" + background
          + "pointer-events:" + (overlayPointerEvents || "auto") + ";" + (overlayStyle || "");
        if (overlayBackgroundImage) cover.style.backgroundImage = overlayBackgroundImage;
        if (overlayImageSrc) {
          cover.src = overlayImageSrc;
          await cover.decode();
        }
        ancestor.append(cover);
      }
      document.body.append(ancestor);
      await new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(resolve)));
      const rect = control.getBoundingClientRect();
      const hit = document.elementFromPoint(rect.left + rect.width / 2, rect.top + rect.height / 2);
      return {
        hasLayoutBox: Boolean(control.getClientRects().length),
        centerHit: Boolean(hit && (hit === control || control.contains(hit))),
        overlayStyle: document.getElementById(id + "-overlay")?.getAttribute("style") ?? null,
      };
    })()`,
    );
    try {
      if (
        !geometry.hasLayoutBox ||
        (fixture.centerHit !== undefined &&
          geometry.centerHit !== fixture.centerHit)
      ) {
        throw new Error(
          `The ${id} visibility fixture did not establish its expected geometry: ${JSON.stringify(geometry)}.`,
        );
      }
      if (fixture.genericHidden) {
        let visibilityRejected = false;
        try {
          await assertVisible(
            cdp,
            `#${id}-control`,
            "CSS-hidden regression control",
          );
        } catch (error) {
          if (
            error instanceof Error &&
            error.message === "Expected visible CSS-hidden regression control."
          ) {
            visibilityRejected = true;
          } else {
            throw error;
          }
        }
        if (!visibilityRejected) {
          throw new Error(
            `The generic visibility assertion accepted the CSS-hidden ${id} control.`,
          );
        }
      } else {
        await assertVisible(cdp, `#${id}-control`, "regression control");
      }
      const rootSelector = `#${id}`;
      const captureClip =
        fixture.captureClip ?? { x: 0, y: 0, width: 400, height: 200 };
      const viewportState = await inspectVisibleEnabledNamedControls(
        cdp,
        "Add Airfield",
        rootSelector,
      );
      const captureState = await inspectVisibleEnabledNamedControls(
        cdp,
        "Add Airfield",
        rootSelector,
        captureClip,
      );
      const [control] = viewportState.matches;
      const expectedMatchCount = fixture.expectedMatchCount ?? 1;
      if (
        viewportState.matches.length !== expectedMatchCount ||
        control.name !== "Add Airfield" ||
        control.enabled !== !fixture.disabled
      ) {
        throw new Error(
            `The ${id} fixture did not match ${expectedMatchCount} Add Airfield control(s) with the expected enabled state: ${JSON.stringify(viewportState.matches)}.`,
        );
      }
      if (
        control.visible !== fixture.expectedVisible ||
        control.visibilityReason !== fixture.expectedReason
      ) {
        throw new Error(
          `The ${id} fixture had an unexpected named-control visibility: ${JSON.stringify(control)}.`,
        );
      }
      if (
        fixture.expectedCaptureVisible !== undefined &&
        (captureState.matches[0]?.visible !== fixture.expectedCaptureVisible ||
          captureState.matches[0]?.visibilityReason !==
            fixture.expectedCaptureReason)
      ) {
        throw new Error(
          `The ${id} fixture had an unexpected screenshot-region visibility: ${JSON.stringify(captureState.matches[0])}.`,
        );
      }
      const expectedViewportCount =
        fixture.expectedViewportCount ??
        (fixture.expectedVisible && !fixture.disabled ? 1 : 0);
      const expectedCaptureCount =
        fixture.expectedCaptureCount ??
        ((fixture.expectedCaptureVisible ?? fixture.expectedVisible) &&
        !fixture.disabled
          ? 1
          : 0);
      await assertVisibleEnabledNamedControlCount(
        cdp,
        "Add Airfield",
        expectedViewportCount,
        `${id} viewport regression control`,
        { rootSelector },
      );
      await assertVisibleEnabledNamedControlCount(
        cdp,
        "Add Airfield",
        expectedCaptureCount,
        `${id} screenshot-region regression control`,
        { rootSelector, captureClip },
      );
      if (fixture.overlay) {
        const afterProbe = await browserEvaluate(
          cdp,
          `({
            style: document.getElementById(${JSON.stringify(`${id}-overlay`)})?.getAttribute("style") ?? null,
            activeProbes: window.__flightlogNamedControlOverlayProbes?.size ?? 0,
          })`,
        );
        if (afterProbe.style !== geometry.overlayStyle || afterProbe.activeProbes !== 0) {
          throw new Error(
            `The ${id} image-overlay probe did not restore its style and state.`,
          );
        }
      }
      if (fixture.viewerAbsenceNegativeControl) {
        let absenceRejected = false;
        try {
          await assertVisibleEnabledNamedControlCount(
            cdp,
            "Add Airfield",
            0,
            `${id} VIEWER absence negative control`,
            { rootSelector },
          );
        } catch (error) {
          if (
            error instanceof Error &&
            error.message.includes("Expected 0 visible, enabled")
          ) {
            absenceRejected = true;
          } else {
            throw error;
          }
        }
        if (!absenceRejected) {
          throw new Error(
            `The ${id} fixture did not reject a visible native button in a VIEWER absence check.`,
          );
        }
      }
    } finally {
      await browserEvaluate(
        cdp,
        `document.getElementById(${JSON.stringify(id)})?.remove(); true`,
      );
    }
  }
}

async function verifyResourceDialogVisibilityControls(cdp) {
  const fixtureId = "browser-check-resource-dialog-visibility";
  await browserEvaluate(
    cdp,
    `(() => {
    document.getElementById(${JSON.stringify(fixtureId)})?.remove();
    const root = document.createElement("div");
    root.id = ${JSON.stringify(fixtureId)};
    root.style.cssText = "position:fixed;inset:0 auto auto 0;width:180px;height:110px;z-index:2147483000;";
    root.innerHTML = \`
      <button id="browser-check-rendered-positive" style="position:absolute;left:8px;top:8px;width:150px;height:32px">Visible control</button>
      <div id="browser-check-hidden-parent" style="position:absolute;left:8px;top:48px;width:150px;height:28px;opacity:0">
        <button id="browser-check-hidden-parent-control" style="width:150px;height:28px">Hidden ancestor</button>
      </div>
      <button id="browser-check-hidden-element" style="position:absolute;left:8px;top:80px;width:70px;height:24px;visibility:hidden">Hidden control</button>
      <button id="browser-check-overlay-target" style="position:fixed;left:220px;top:8px;width:150px;height:32px;z-index:2147482000">Covered target</button>
      <div style="position:fixed;left:220px;top:8px;width:150px;height:32px;z-index:2147483000;background:rgb(0 0 0 / 80%)"></div>\`;
    document.body.append(root);
    return true;
  })()`,
  );
  try {
    const positive = await renderedTargetState(
      cdp,
      "#browser-check-rendered-positive",
    );
    if (!positive?.passed) {
      throw new Error(
        `Visible positive control did not pass rendered visibility: ${JSON.stringify(positive)}.`,
      );
    }
    const hiddenAncestor = await renderedTargetState(
      cdp,
      "#browser-check-hidden-parent-control",
    );
    const hiddenElement = await renderedTargetState(
      cdp,
      "#browser-check-hidden-element",
    );
    const covered = await renderedTargetState(
      cdp,
      "#browser-check-overlay-target",
    );
    if (
      hiddenAncestor?.passed ||
      hiddenElement?.passed ||
      covered?.passed ||
      !hiddenAncestor?.hasLayout ||
      !hiddenElement?.hasLayout
    ) {
      throw new Error(
        `Rendered visibility controls failed to reject hidden CSS or occlusion: ${JSON.stringify({
          hiddenAncestor,
          hiddenElement,
          covered,
        })}.`,
      );
    }
    return { positive, hiddenAncestor, hiddenElement, covered };
  } finally {
    await browserEvaluate(
      cdp,
      `document.getElementById(${JSON.stringify(fixtureId)})?.remove(); true`,
    );
  }
}

async function assertTextEquals(cdp, selector, expected, label) {
  const actual = await browserEvaluate(
    cdp,
    `document.querySelector(${JSON.stringify(selector)})?.innerText.trim() ?? null`,
  );
  if (actual !== expected) throw new Error(`Expected ${label}.`);
}

async function assertAbsent(cdp, selector, label) {
  const present = await browserEvaluate(
    cdp,
    `Boolean(document.querySelector(${JSON.stringify(selector)}))`,
  );
  if (present) throw new Error(`Unexpected ${label}.`);
}

async function assertTextAbsent(cdp, expected, label) {
  if ((await visibleText(cdp)).includes(expected))
    throw new Error(`Unexpected ${label}.`);
}

async function assertBodyIncludes(cdp, expected, label) {
  if (!(await visibleText(cdp)).includes(expected))
    throw new Error(`Expected ${label}.`);
}

export function resolveUniqueOption(
  { enabled, options },
  expectedIdentity,
  { exact = false } = {},
) {
  if (!enabled) return null;
  const matches = options.filter(
    (option) =>
      !option.disabled &&
      (exact
        ? option.text.trim() === expectedIdentity
        : option.text.includes(expectedIdentity)),
  );
  if (matches.length !== 1) {
    throw new Error(
      matches.length === 0
        ? `No enabled selector option matched "${expectedIdentity}".`
        : `More than one enabled selector option matched "${expectedIdentity}".`,
    );
  }
  return matches[0].value;
}

export async function waitForSelector(
  cdp,
  selector,
  expectedIdentity,
  signal,
  {
    exact = false,
    timeoutMs = 15_000,
    pilotName,
    requireUnique = false,
    responseContext,
  } = {},
) {
  const deadline = Date.now() + timeoutMs;
  let state;
  do {
    checkAborted(signal);
    state = await browserEvaluate(
      cdp,
      `(() => {
      const select = document.querySelector(${JSON.stringify(selector)});
      const pilot = document.querySelector("#flight-pilot");
      return {
        present: Boolean(select), enabled: Boolean(select && !select.disabled),
        options: [...(select?.options ?? [])].map((option) => ({
          value: option.value, text: option.textContent ?? "", disabled: option.disabled,
        })),
        selectedPilot: pilot?.selectedOptions?.[0]?.textContent?.trim() ?? null,
        selectedPilotId: pilot?.value ?? null,
        pilotPresent: Boolean(pilot), pilotEnabled: Boolean(pilot && !pilot.disabled),
        modelsLoading: [...document.querySelectorAll('[role="status"]')].some((element) =>
          element.textContent.includes("Loading models for the selected pilot")),
        modelOptionsError: [...document.querySelectorAll(".modal-body [role='alert']")]
          .map((element) => element.textContent.trim()).filter(Boolean),
      };
    })()`,
    );
    const matches = state.options.filter(
      (option) =>
        !option.disabled &&
        (exact
          ? option.text.trim() === expectedIdentity
          : option.text.includes(expectedIdentity)),
    );
    const prerequisiteReady =
      pilotName === undefined || state.selectedPilot === pilotName;
    if (
      state.enabled &&
      prerequisiteReady &&
      matches.length > 0 &&
      (!requireUnique || matches.length === 1)
    ) {
      if (matches.length === 1) return state;
      break;
    }
    if (Date.now() >= deadline) break;
    await delay(100, signal);
  } while (true);
  const matchCount = state.options.filter(
    (option) =>
      !option.disabled &&
      (exact
        ? option.text.trim() === expectedIdentity
        : option.text.includes(expectedIdentity)),
  ).length;
  const prerequisite =
    pilotName === undefined
      ? ""
      : `, pilot present=${state.pilotPresent}, enabled=${state.pilotEnabled}, selected=${JSON.stringify(state.selectedPilot)}, selected id=${JSON.stringify(state.selectedPilotId)}, expected=${JSON.stringify(pilotName)}, models loading=${state.modelsLoading}, model errors=${JSON.stringify(state.modelOptionsError)}`;
  const response =
    typeof responseContext === "function" ? responseContext() : responseContext;
  const matchingOptions = state.options
    .filter(
      (option) =>
        !option.disabled &&
        (exact
          ? option.text.trim() === expectedIdentity
          : option.text.includes(expectedIdentity)),
    )
    .map((option) => option.text.trim());
  throw new Error(
    `Selector ${selector} for ${JSON.stringify(expectedIdentity)}: present=${state.present}, enabled=${state.enabled}, enabled matches=${matchCount}, matching options=${JSON.stringify(matchingOptions)}${prerequisite}, response=${JSON.stringify(response ?? null)}.`,
  );
}

// Inspect the same labeled columns and unique rows that are rendered in guide captures.
export function inspectAirfieldRegister(document, examples) {
  const table = document.querySelector(".data-table");
  const headers = [...(table?.querySelectorAll("thead th") ?? [])].map((cell) =>
    cell.textContent.trim().toUpperCase(),
  );
  const latitudeColumns = headers.flatMap((header, index) =>
    header === "LATITUDE" ? [index] : [],
  );
  const longitudeColumns = headers.flatMap((header, index) =>
    header === "LONGITUDE" ? [index] : [],
  );
  return examples.map((example) => {
    const rows = [...(table?.querySelectorAll("tbody tr") ?? [])].filter(
      (row) =>
        row.querySelector("a.table-link")?.textContent.trim() === example.name,
    );
    const cells = rows.length === 1 ? [...rows[0].querySelectorAll("td")] : [];
    const matches = (columns, expected) => {
      const text =
        columns.length === 1 ? cells[columns[0]]?.textContent.trim() : null;
      return Boolean(text) && Number(text) === expected;
    };
    return {
      name: example.name,
      unique: rows.length === 1,
      latitude: matches(latitudeColumns, example.coordinates.latitude),
      longitude: matches(longitudeColumns, example.coordinates.longitude),
    };
  });
}

async function assertAirfieldRegister(cdp, examples, label) {
  const result = await browserEvaluate(
    cdp,
    `(${inspectAirfieldRegister.toString()})(document, ${JSON.stringify(examples)})`,
  );
  if (
    result.some((field) => !field.unique || !field.latitude || !field.longitude)
  ) {
    throw new Error(
      `${label} did not show each unique airfield in its labeled coordinate columns: ${JSON.stringify(result)}.`,
    );
  }
}

async function setValue(cdp, selector, value) {
  const updated = await browserEvaluate(
    cdp,
    `(() => {
    const element = document.querySelector(${JSON.stringify(selector)});
    if (!element || element.disabled) return false;
    const setter = element instanceof HTMLTextAreaElement
      ? Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, "value").set
      : Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set;
    setter.call(element, ${JSON.stringify(String(value))});
    element.dispatchEvent(new Event("input", { bubbles: true }));
    element.dispatchEvent(new Event("change", { bubbles: true }));
    return true;
  })()`,
  );
  if (!updated)
    throw new Error(`A required form field was not ready: ${selector}.`);
}

export async function selectOption(
  cdp,
  selector,
  expectedIdentity,
  signal,
  {
    exact = false,
    multiple = false,
    timeoutMs = 15_000,
    pilotName,
    responseContext,
  } = {},
) {
  const state = await waitForSelector(cdp, selector, expectedIdentity, signal, {
    exact,
    timeoutMs,
    pilotName,
    responseContext,
  });
  const value = resolveUniqueOption(state, expectedIdentity, { exact });
  if (value === null)
    throw new Error(`The ${selector} selector was not enabled.`);
  const selected = await browserEvaluate(
    cdp,
    `(() => {
    const select = document.querySelector(${JSON.stringify(selector)});
    const option = [...select.options].find((item) => item.value === ${JSON.stringify(value)});
    if (!option || select.disabled) return false;
    if (select.multiple) {
      if (!${JSON.stringify(multiple)}) return false;
      option.selected = true;
    } else {
      select.value = ${JSON.stringify(value)};
    }
    select.dispatchEvent(new Event("input", { bubbles: true }));
    select.dispatchEvent(new Event("change", { bubbles: true }));
    return select.multiple ? option.selected : select.value === ${JSON.stringify(value)};
  })()`,
  );
  if (!selected)
    throw new Error(`The ${selector} selector rejected "${expectedIdentity}".`);
}

async function clickText(
  cdp,
  text,
  { selector = "button", exact = true, within = ".workspace-content" } = {},
) {
  const result = await browserEvaluate(
    cdp,
    `(() => {
    const root = document.querySelector(${JSON.stringify(within)});
    const matchingControls = (scope) => [...scope.querySelectorAll(${JSON.stringify(selector)})].filter((element) => {
      if (element.disabled || !element.getClientRects().length) return false;
      const actual = element.innerText.trim();
      return ${JSON.stringify(exact)} ? actual === ${JSON.stringify(text)} : actual.includes(${JSON.stringify(text)});
    });
    const matches = matchingControls(root ?? document);
    if (!matches.length && root) matches.push(...matchingControls(document));
    if (matches.length !== 1) return {
      clicked: false,
      count: matches.length,
      candidates: [...(matches.length ? document : root ?? document).querySelectorAll(${JSON.stringify(selector)})]
        .filter((element) => element.getClientRects().length)
        .map((element) => element.innerText.trim()).filter(Boolean).slice(0, 20),
    };
    matches[0].click();
    return { clicked: true, count: 1, candidates: [] };
  })()`,
  );
  if (!result?.clicked) {
    throw new Error(
      `Expected one enabled "${text}" control (matched ${result?.count ?? 0}; visible controls: ${result?.candidates?.join(" | ") ?? "unavailable"}).`,
    );
  }
}

async function clickAndAcceptDialog(cdp, text) {
  let resolveDialog;
  const opened = new Promise((resolve) => {
    resolveDialog = resolve;
  });
  const unsubscribe = cdp.on("Page.javascriptDialogOpening", () => {
    cdp
      .send("Page.handleJavaScriptDialog", { accept: true })
      .then(resolveDialog, resolveDialog);
  });
  try {
    await clickText(cdp, text);
    await opened;
  } finally {
    unsubscribe();
  }
}

async function clickRecordLink(cdp, identity, signal) {
  const href = await browserEvaluate(
    cdp,
    `(() => {
    const rows = [...document.querySelectorAll(".data-table tbody tr")]
      .filter((row) => row.innerText.includes(${JSON.stringify(identity)}));
    if (rows.length !== 1) return null;
    return rows[0].querySelector("a.table-link")?.getAttribute("href") ?? null;
  })()`,
  );
  if (!href) throw new Error(`Expected one register row for "${identity}".`);
  await cdp.send("Page.navigate", { url: new URL(href, FRONTEND_URL).href });
  await waitForBrowser(
    cdp,
    `location.pathname === ${JSON.stringify(new URL(href, FRONTEND_URL).pathname)}`,
    signal,
    `The "${identity}" record did not open.`,
  );
  return new URL(href, FRONTEND_URL).pathname;
}

async function findRecordAcrossPages(browser, identity, signal) {
  const { cdp, apiEvents } = browser;
  for (let visitedPage = 0; visitedPage < 100; visitedPage += 1) {
    const target = await browserEvaluate(
      cdp,
      `(() => {
      const rows = [...document.querySelectorAll(".data-table tbody tr")]
        .filter((row) => row.innerText.includes(${JSON.stringify(identity)}));
      if (rows.length > 1) return { count: rows.length };
      return rows.length === 1
        ? { count: 1, href: rows[0].querySelector("a.table-link")?.getAttribute("href") ?? null }
        : { count: 0 };
    })()`,
    );
    if (target.count > 1)
      throw new Error(`The register matched multiple rows for "${identity}".`);
    if (target.count === 1) {
      if (!target.href)
        throw new Error(
          `The visible "${identity}" register row had no record link.`,
        );
      const href = new URL(target.href, FRONTEND_URL);
      return { path: href.pathname, href: target.href, page: visitedPage };
    }
    const nextPage = await browserEvaluate(
      cdp,
      `(() => {
      const button = document.querySelector('button[aria-label="Next page"]');
      return button ? { exists: true, disabled: button.disabled } : { exists: false, disabled: true };
    })()`,
    );
    if (!nextPage.exists || nextPage.disabled) break;
    const resource = await browserEvaluate(
      cdp,
      'location.pathname.split("/")[1] ?? ""',
    );
    const startSequence = apiEvents.at(-1)?.sequence ?? 0;
    await clickWithBrowserInput(cdp, 'button[aria-label="Next page"]', signal);
    await waitForApiResponses(
      browser,
      startSequence,
      [`/api/${resource}`],
      signal,
      `The ${resource} register page did not refresh while locating "${identity}".`,
    );
  }
  throw new Error(
    `The visible register did not contain exactly one row for "${identity}".`,
  );
}

async function clickRecordLinkAcrossPages(browser, identity, signal) {
  const { cdp } = browser;
  const record = await findRecordAcrossPages(browser, identity, signal);
  await clickWithBrowserInput(
    cdp,
    `a.table-link[href=${JSON.stringify(record.href)}]`,
    signal,
  );
  await waitForBrowser(
    cdp,
    `location.pathname === ${JSON.stringify(record.path)}`,
    signal,
    `The "${identity}" record did not open from the visible register.`,
  );
  return { path: record.path, page: record.page };
}

async function findManagerAssignmentAcrossPages(browser, pilotName, signal) {
  const { cdp, apiEvents } = browser;
  const nextButton =
    '.admin-section:nth-of-type(2) .pager button[aria-label="Next page"]';
  for (let visitedPage = 0; visitedPage < 100; visitedPage += 1) {
    const row = await browserEvaluate(
      cdp,
      `(() => {
      const rows = [...document.querySelectorAll(".assignment-row")]
        .filter((item) => item.querySelector(".assignment-pilot strong")?.innerText.trim()
          === ${JSON.stringify(pilotName)});
      return rows.length === 1 ? rows[0].innerText.trim()
        : { count: rows.length };
    })()`,
    );
    if (typeof row === "string") return { row, page: visitedPage };
    if (row.count > 1)
      throw new Error(
        `The manager register matched multiple rows for "${pilotName}".`,
      );
    const nextPage = await browserEvaluate(
      cdp,
      `(() => {
      const button = document.querySelector(${JSON.stringify(nextButton)});
      return button ? { exists: true, disabled: button.disabled } : { exists: false, disabled: true };
    })()`,
    );
    if (!nextPage.exists || nextPage.disabled) break;
    const startSequence = apiEvents.at(-1)?.sequence ?? 0;
    await clickWithBrowserInput(cdp, nextButton, signal);
    await waitForApiResponses(
      browser,
      startSequence,
      ["/api/pilots"],
      signal,
      "The manager assignment page did not refresh while locating the synthetic pilot.",
    );
  }
  throw new Error(
    `The manager assignment register did not contain exactly one "${pilotName}" row.`,
  );
}

export function readDisplayedInteger(cells, label) {
  const field = label.toLowerCase();
  const matches = Array.isArray(cells)
    ? cells.flatMap((cell) =>
        (Array.isArray(cell?.labels) ? cell.labels : [])
          .filter((item) => item?.semanticText?.trim() === label)
          .map(() => cell),
      )
    : [];
  if (matches.length === 0) {
    throw new Error(
      `Could not read the displayed ${field}: no matching "${label}" detail label was found.`,
    );
  }
  if (matches.length !== 1) {
    throw new Error(
      `Could not read the displayed ${field}: found ${matches.length} matching "${label}" labels.`,
    );
  }

  const values = matches[0].displayedValues;
  if (!Array.isArray(values) || values.length === 0) {
    throw new Error(
      `Could not read the displayed ${field}: the "${label}" detail cell has no displayed value.`,
    );
  }
  if (values.length !== 1) {
    throw new Error(
      `Could not read the displayed ${field}: the "${label}" detail cell has ${values.length} displayed values.`,
    );
  }

  const value = values[0]?.trim();
  if (!value) {
    throw new Error(
      `Could not read the displayed ${field}: the "${label}" value is blank.`,
    );
  }
  if (!/^-?\d+$/u.test(value)) {
    throw new Error(
      `Could not read the displayed ${field}: the "${label}" value is not an integer ("${value}").`,
    );
  }
  const parsed = Number(value);
  if (!Number.isSafeInteger(parsed)) {
    throw new Error(
      `Could not read the displayed ${field}: the "${label}" value is not a safe integer ("${value}").`,
    );
  }
  return parsed;
}

export function isDisplayed(element) {
  if (!element.getClientRects().length) return false;
  for (let current = element; current; current = current.parentElement) {
    const style = element.ownerDocument.defaultView.getComputedStyle(current);
    if (
      style.display === "none" ||
      style.visibility === "hidden" ||
      style.visibility === "collapse" ||
      style.contentVisibility === "hidden" ||
      Number.parseFloat(style.opacity) <= 0
    )
      return false;
  }
  return true;
}

export function collectDetailCells(document, isVisible) {
  return [...document.querySelectorAll(".detail-cell")].map((element) => ({
    labels: [...element.querySelectorAll("span")].map((span) => ({
      semanticText: span.textContent?.trim() ?? "",
      renderedText: span.innerText?.trim() ?? "",
    })),
    displayedValues: [...element.querySelectorAll("strong")]
      .filter(isVisible)
      .map((value) => value.innerText?.trim() ?? ""),
  }));
}

async function detailCount(cdp, label) {
  const cells = await browserEvaluate(
    cdp,
    `(${collectDetailCells})(document, ${isDisplayed})`,
  );
  return readDisplayedInteger(cells, label);
}

async function detailText(cdp, label) {
  const cells = await browserEvaluate(cdp, `(${collectDetailCells})(document, ${isDisplayed})`);
  const matches = cells.filter((cell) => cell.labels.some((item) => item.semanticText === label));
  if (matches.length !== 1 || matches[0].displayedValues.length !== 1) {
    throw new Error(`Could not uniquely read the displayed "${label}" detail value.`);
  }
  return matches[0].displayedValues[0];
}

export function assertBatteryCycleSubtitle(snapshot, batteryId, expected) {
  const field = `Battery ${batteryId} cycle subtitle`;
  if (snapshot.path !== `/batteries/${batteryId}`) {
    throw new Error(`${field}: unexpected detail route ${snapshot.path}.`);
  }
  if (snapshot.subtitles.length !== 1) {
    throw new Error(
      `${field}: expected one displayed subtitle, found ${snapshot.subtitles.length}.`,
    );
  }
  const match = /^Battery pack · \d+ cells · (\d+) recorded charge (entry|entries)$/u.exec(
    snapshot.subtitles[0].trim(),
  );
  if (!match || !Number.isSafeInteger(Number(match[1]))) {
    throw new Error(
      `${field}: invalid displayed subtitle "${snapshot.subtitles[0]}".`,
    );
  }
  const actual = Number(match[1]);
  if (match[2] !== (actual === 1 ? "entry" : "entries")) {
    throw new Error(`${field}: invalid displayed subtitle "${snapshot.subtitles[0]}".`);
  }
  if (actual !== expected) {
    throw new Error(
      `${field}: displayed ${actual} charge entries, expected ${expected}.`,
    );
  }
}

async function assertDisplayedBatteryCycleSubtitle(cdp, batteryId, expected) {
  const snapshot = await browserEvaluate(
    cdp,
    `(() => ({
    path: location.pathname,
    subtitles: [...document.querySelectorAll(".detail-heading .detail-title h1 + p")]
      .filter(${isDisplayed}).map((element) => element.innerText),
  }))()`,
  );
  assertBatteryCycleSubtitle(snapshot, batteryId, expected);
}

async function waitForDisplayedInteger(cdp, label, expected, signal, message) {
  const deadline = Date.now() + 15_000;
  let observed;
  while (Date.now() < deadline) {
    checkAborted(signal);
    if (await detailText(cdp, label) === "Unknown") {
      await delay(50, signal);
      continue;
    }
    observed = await detailCount(cdp, label);
    if (observed === expected) return observed;
    await delay(50, signal);
  }
  throw new Error(
    `${message} (expected ${expected}; last displayed ${label.toLowerCase()} value was ${observed}).`,
  );
}

async function persistedBatteryCycles(cdp, batteryId) {
  const result = await browserEvaluate(
    cdp,
    `(async () => {
    let session;
    try { session = JSON.parse(localStorage.getItem("flightlog.session") ?? "null"); } catch { return null; }
    if (!session?.token) return null;
    const response = await fetch(${JSON.stringify(`/api/batteries/${batteryId}`)}, {
      headers: { Authorization: "Bearer " + session.token, Accept: "application/json" },
    });
    if (!response.ok) return null;
    const battery = await response.json();
    return Number.isInteger(battery.cycles) ? battery.cycles : null;
  })()`,
  );
  if (!Number.isInteger(result))
    throw new Error(
      "The saved battery cycle count could not be independently read.",
    );
  return result;
}

function observeBatteryDetailRequests(cdp, batteryId) {
  const expectedPath = `/api/batteries/${batteryId}`;
  const requests = new Map();
  const consumed = new Set();
  const requestListener = ({ requestId, request }) => {
    try {
      if (
        request.method === "GET" &&
        new URL(request.url).pathname === expectedPath
      ) {
        requests.set(requestId, {
          status: null,
          finished: false,
          failed: false,
          bodyPromise: null,
        });
      }
    } catch {
      // Ignore non-URL and unrelated requests.
    }
  };
  const responseListener = ({ requestId, response }) => {
    const request = requests.get(requestId);
    if (request) request.status = response.status;
  };
  const finishedListener = ({ requestId }) => {
    const request = requests.get(requestId);
    if (request) {
      request.finished = true;
      request.bodyPromise = cdp
        .send("Network.getResponseBody", { requestId })
        .catch(() => null);
    }
  };
  const failedListener = ({ requestId }) => {
    const request = requests.get(requestId);
    if (request) request.failed = true;
  };
  const unsubscribe = [
    cdp.on("Network.requestWillBeSent", requestListener),
    cdp.on("Network.responseReceived", responseListener),
    cdp.on("Network.loadingFinished", finishedListener),
    cdp.on("Network.loadingFailed", failedListener),
  ];
  return {
    async nextCompleted(signal) {
      const deadline = Date.now() + 15_000;
      while (Date.now() < deadline) {
        checkAborted(signal);
        const failedRequest = [...requests.entries()].find(
          ([requestId, item]) => !consumed.has(requestId) && item.failed,
        );
        if (failedRequest) {
          consumed.add(failedRequest[0]);
          throw new Error(
            `The UI-issued GET ${expectedPath} failed before completion.`,
          );
        }
        const completedEntry = [...requests.entries()].find(
          ([requestId, item]) =>
            !consumed.has(requestId) && item.status !== null && item.finished,
        );
        if (completedEntry) {
          const [requestId, completed] = completedEntry;
          consumed.add(requestId);
          if (completed.status !== 200) {
            throw new Error(
              `The UI-issued GET ${expectedPath} completed with HTTP ${completed.status}.`,
            );
          }
          const body = await completed.bodyPromise;
          let battery;
          try {
            const text = body.base64Encoded
              ? Buffer.from(body.body, "base64").toString("utf8")
              : body.body;
            battery = JSON.parse(text);
          } catch {
            throw new Error(
              `The completed UI-issued GET ${expectedPath} returned unreadable JSON.`,
            );
          }
          if (!Number.isInteger(battery?.cycles)) {
            throw new Error(
              `The completed UI-issued GET ${expectedPath} had no integer cycle count.`,
            );
          }
          return { status: completed.status, cycles: battery.cycles };
        }
        await delay(50, signal);
      }
      throw new Error(
        `The UI-issued GET ${expectedPath} did not complete before the browser-check timeout.`,
      );
    },
    stop() {
      for (const removeListener of unsubscribe) removeListener();
    },
  };
}

async function waitForElementTextIncludes(
  cdp,
  selector,
  expected,
  signal,
  label,
) {
  const expression = `[...document.querySelectorAll(${JSON.stringify(selector)})].some((element) => element.innerText.includes(${JSON.stringify(expected)}))`;
  await waitForBrowser(cdp, expression, signal, `Expected ${label}.`);
}

async function signIn(cdp, url, credentials, signal) {
  await visit(cdp, url, signal);
  await cdp.evaluate(
    `localStorage.removeItem("flightlog.session"); location.assign(${JSON.stringify(`${url}/login`)})`,
  );
  await waitForBrowser(
    cdp,
    'Boolean(document.querySelector("#username") && document.querySelector("#password"))',
    signal,
    "The sign-in form did not appear.",
  );
  await typeInto(cdp, "#username", credentials.username);
  await typeInto(cdp, "#password", credentials.password);
  await click(cdp, 'form.auth-form button[type="submit"]');
  await waitForBrowser(
    cdp,
    'location.pathname !== "/login" && Boolean(document.querySelector(".workspace-frame"))',
    signal,
    "Sign-in failed or the application shell did not appear.",
  );
}

async function authenticatedRequest(
  pathname,
  { token, body, method = "GET" } = {},
) {
  let response;
  try {
    response = await fetch(`${BACKEND_URL}${pathname}`, {
      method,
      headers: {
        Accept: "application/json",
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...(body ? { "Content-Type": "application/json" } : {}),
      },
      ...(body ? { body: JSON.stringify(body) } : {}),
    });
  } catch {
    throw new Error("Could not reach the isolated local backend.");
  }
  if (!response.ok)
    throw new Error(
      `Local browser-check setup ${method} ${pathname} failed (${response.status}).`,
    );
  if (response.status === 204) return undefined;
  return response.json();
}

async function authenticatedStatus(pathname, token) {
  let response;
  try {
    response = await fetch(`${BACKEND_URL}${pathname}`, {
      headers: { Accept: "application/json", Authorization: `Bearer ${token}` },
    });
  } catch {
    throw new Error("Could not reach the isolated local backend.");
  }
  await response.body?.cancel();
  return response.status;
}

async function waitForFetchPause(pathname, state, signal) {
  const deadline = Date.now() + 15_000;
  while (Date.now() < deadline) {
    checkAborted(signal);
    if (state.request) return state.request;
    await delay(50, signal);
  }
  throw new Error(
    `The browser did not pause the expected ${pathname} request.`,
  );
}

async function waitForCompletedDownload(browser, startIndex, signal) {
  const deadline = Date.now() + 15_000;
  while (Date.now() < deadline) {
    checkAborted(signal);
    const begin = browser.downloads
      .slice(startIndex)
      .find((event) => event.type === "begin");
    if (begin) {
      const progress = browser.downloads
        .slice(startIndex)
        .findLast(
          (event) => event.type === "progress" && event.guid === begin.guid,
        );
      if (progress?.state === "completed") {
        if (
          !begin.suggestedFilename ||
          begin.suggestedFilename.includes("/") ||
          begin.suggestedFilename.includes("\\")
        ) {
          throw new Error("Chrome supplied an unsafe backup filename.");
        }
        try {
          const bytes = await readFile(
            path.join(browser.downloadPath, begin.suggestedFilename),
          );
          if (bytes.length !== progress.receivedBytes) {
            throw new Error(
              "Chrome download byte count did not match the saved backup file.",
            );
          }
          return { begin, progress, bytes };
        } catch (error) {
          if (error?.code !== "ENOENT") throw error;
        }
      }
    }
    await delay(50, signal);
  }
  throw new Error(
    "The browser did not complete and save the backup download before the timeout.",
  );
}

function parseFlightExportCsv(bytes) {
  let text = new TextDecoder("utf-8", { fatal: true }).decode(bytes);
  const bom =
    bytes.length >= 3 &&
    bytes[0] === 0xef &&
    bytes[1] === 0xbb &&
    bytes[2] === 0xbf;
  if (bom && text.startsWith("\uFEFF")) text = text.slice(1);
  const rows = [];
  let row = [];
  let field = "";
  let quoted = false;
  for (let index = 0; index < text.length; index += 1) {
    const character = text[index];
    if (quoted) {
      if (character === '"' && text[index + 1] === '"') {
        field += '"';
        index += 1;
      } else if (character === '"') {
        quoted = false;
      } else {
        field += character;
      }
    } else if (character === '"' && field === "") {
      quoted = true;
    } else if (character === ",") {
      row.push(field);
      field = "";
    } else if (character === "\r" && text[index + 1] === "\n") {
      row.push(field);
      rows.push(row);
      row = [];
      field = "";
      index += 1;
    } else if (character === "\n" || character === "\r") {
      throw new Error("The saved CSV did not use CRLF record endings.");
    } else {
      field += character;
    }
  }
  if (quoted) throw new Error("The saved CSV ended inside a quoted field.");
  if (row.length || field) {
    row.push(field);
    rows.push(row);
  }
  return { bom, rows };
}

function readFlightExportZip(bytes) {
  const endSignature = Buffer.from([0x50, 0x4b, 0x05, 0x06]);
  const end = bytes.lastIndexOf(endSignature);
  if (end < 0 || end + 22 > bytes.length)
    throw new Error("The saved XLSX lacked a ZIP directory.");
  const entryCount = bytes.readUInt16LE(end + 10);
  const directoryOffset = bytes.readUInt32LE(end + 16);
  if (entryCount > 256)
    throw new Error("The saved XLSX exceeded the ZIP entry limit.");
  const parts = new Map();
  let cursor = directoryOffset;
  for (let index = 0; index < entryCount; index += 1) {
    if (bytes.readUInt32LE(cursor) !== 0x02014b50)
      throw new Error("The XLSX ZIP directory was malformed.");
    const method = bytes.readUInt16LE(cursor + 10);
    const compressedSize = bytes.readUInt32LE(cursor + 20);
    const expandedSize = bytes.readUInt32LE(cursor + 24);
    const nameLength = bytes.readUInt16LE(cursor + 28);
    const extraLength = bytes.readUInt16LE(cursor + 30);
    const commentLength = bytes.readUInt16LE(cursor + 32);
    const localOffset = bytes.readUInt32LE(cursor + 42);
    const name = bytes.toString("utf8", cursor + 46, cursor + 46 + nameLength);
    if (bytes.readUInt32LE(localOffset) !== 0x04034b50) {
      throw new Error("The XLSX ZIP local entry was malformed.");
    }
    const localNameLength = bytes.readUInt16LE(localOffset + 26);
    const localExtraLength = bytes.readUInt16LE(localOffset + 28);
    const dataStart = localOffset + 30 + localNameLength + localExtraLength;
    const compressed = bytes.subarray(dataStart, dataStart + compressedSize);
    const content =
      method === 0
        ? Buffer.from(compressed)
        : method === 8
          ? inflateRawSync(compressed)
          : null;
    if (!content || content.length !== expandedSize || parts.has(name)) {
      throw new Error(
        "The XLSX ZIP entry was unsupported, duplicated, or incomplete.",
      );
    }
    parts.set(name, content.toString("utf8"));
    cursor += 46 + nameLength + extraLength + commentLength;
  }
  return parts;
}

function decodeFlightExportXml(value) {
  return value
    .replace(/&#x([0-9a-f]+);/giu, (_match, code) =>
      String.fromCodePoint(Number.parseInt(code, 16)),
    )
    .replace(/&#(\d+);/gu, (_match, code) =>
      String.fromCodePoint(Number.parseInt(code, 10)),
    )
    .replace(/&quot;/gu, '"')
    .replace(/&apos;/gu, "'")
    .replace(/&lt;/gu, "<")
    .replace(/&gt;/gu, ">")
    .replace(/&amp;/gu, "&");
}

function parseFlightExportWorksheet(xml) {
  const rows = [];
  for (const match of xml.matchAll(
    /<row\b[^>]*r="(\d+)"[^>]*>([\s\S]*?)<\/row>/gu,
  )) {
    const row = {};
    for (const cell of match[2].matchAll(/<c\b([^>]*)>([\s\S]*?)<\/c>/gu)) {
      const reference = /\br="([A-Z]+)\d+"/u.exec(cell[1])?.[1];
      if (!reference)
        throw new Error(
          "The XLSX worksheet contained a cell without a reference.",
        );
      const type = /\bt="([^"]+)"/u.exec(cell[1])?.[1] ?? "";
      const value =
        type === "inlineStr"
          ? (/<t\b[^>]*>([\s\S]*?)<\/t>/u.exec(cell[2])?.[1] ?? "")
          : (/<v>([\s\S]*?)<\/v>/u.exec(cell[2])?.[1] ?? "");
      row[reference] = decodeFlightExportXml(value);
    }
    rows.push(row);
  }
  return rows;
}

function assertFlightExportExcludesPrivateMetadata(text) {
  if (
    /\bpasswordHash\b|\busername\b|\bAuthorization\b|\bBearer\s+[A-Za-z0-9._~-]{12,}|\beyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\b/iu.test(
      text,
    )
  ) {
    throw new Error(
      "The saved flight export included account or authentication metadata.",
    );
  }
}

function flightExportWorksheetRows(xml) {
  return parseFlightExportWorksheet(xml).map((row) =>
    Object.keys(row)
      .sort(
        (left, right) =>
          flightExportColumnIndex(left) - flightExportColumnIndex(right),
      )
      .map((column) => row[column]),
  );
}

function flightExportColumnIndex(reference) {
  let result = 0;
  for (const character of reference)
    result = result * 26 + character.charCodeAt(0) - 64;
  return result - 1;
}

function assertFlightExportContent(rows, flights, references, format) {
  if (rows.length !== flights.length + 1) {
    throw new Error(
      `The saved ${format} did not contain every matching flight and its one header row.`,
    );
  }
  const headers = rows[0];
  if (JSON.stringify(headers) !== JSON.stringify(FLIGHT_EXPORT_HEADERS)) {
    throw new Error(
      `The saved ${format} headers did not match the complete ordered contract.`,
    );
  }
  const columns = new Map(headers.map((header, index) => [header, index]));
  const records = new Map(
    rows.slice(1).map((row) => [row[columns.get("event")], row]),
  );
  if (records.size !== flights.length)
    throw new Error(`The saved ${format} repeated or omitted an event.`);
  for (const flight of flights) {
    const cells = records.get(flight.event);
    const expectedBatteryKeys = JSON.stringify(
      references.batteries.map((reference) => reference.key).sort(),
    );
    if (
      !/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/iu.test(
        cells[columns.get("key")],
      )
    ) {
      throw new Error(
        `The saved ${format} did not contain a durable stable flight key for ${flight.event}.`,
      );
    }
    const expected = {
      pilotKey: references.pilot.key,
      airfieldKey: references.airfield.key,
      modelKey: references.model.key,
      batteryKeys: expectedBatteryKeys,
      takeoffAt: flight.takeoffAt,
      durationSeconds: String(flight.durationSeconds),
      takeoffLandingCount: String(flight.takeoffLandingCount),
      event: flight.event,
      eventIsNull: format === "XLSX" ? "0" : "false",
      batteryConnectionMode: flight.batteryConnectionMode ?? "",
      pilotName: references.pilot.name,
      airfieldName: references.airfield.name,
      modelName: references.model.name,
      batteryNames: JSON.stringify(
        references.batteries.map((reference) => reference.name),
      ),
    };
    for (const [header, value] of Object.entries(expected)) {
      const actual = cells[columns.get(header)];
      const matches =
        header === "takeoffAt"
          ? new Date(actual).getTime() === new Date(value).getTime()
          : actual === value;
      if (!matches)
        throw new Error(
          `The saved ${format} field ${header} did not match ${flight.event}.`,
        );
    }
  }
}

const ADMIN_BACKUP_PREVIEW_INCOMPLETE_MESSAGE =
  "The prepared JSON preview file was not the complete synthetic ADMIN backup.";
const ADMIN_BACKUP_PREVIEW_UNAVAILABLE_MESSAGE =
  "The completed synthetic ADMIN browser backup was unavailable for JSON preview.";

function assertAdminBackupPreviewContent(bytes, adminUsername, modelName) {
  let document;
  try {
    document = JSON.parse(
      new TextDecoder("utf-8", { fatal: true }).decode(bytes),
    );
  } catch (error) {
    if (error instanceof TypeError || error instanceof SyntaxError) {
      throw new Error(ADMIN_BACKUP_PREVIEW_INCOMPLETE_MESSAGE, {
        cause: error,
      });
    }
    throw error;
  }
  if (
    document === null ||
    typeof document !== "object" ||
    document.formatVersion !== 1 ||
    !Array.isArray(document.users) ||
    !Array.isArray(document.models) ||
    typeof adminUsername !== "string" ||
    typeof modelName !== "string" ||
    !document.users.some((user) => user?.username === adminUsername) ||
    !document.models.some((model) => model?.name === modelName)
  ) {
    throw new Error(ADMIN_BACKUP_PREVIEW_INCOMPLETE_MESSAGE);
  }
}

// Records the accepted ADMIN export with the identities it contains at capture
// time, so later changes to `setup` cannot change the preview fixture check.
export function captureAdminBackupPreviewFixture(bytes, setup) {
  if (!Buffer.isBuffer(bytes) && !(bytes instanceof Uint8Array)) {
    throw new Error(ADMIN_BACKUP_PREVIEW_UNAVAILABLE_MESSAGE);
  }
  const adminUsername = setup.admin.username;
  const modelName = setup.modelName;
  const capturedBytes = Buffer.from(bytes);
  assertAdminBackupPreviewContent(capturedBytes, adminUsername, modelName);
  return Object.freeze({ bytes: capturedBytes, adminUsername, modelName });
}

// Checks a preview file against the capture, not against live `setup` state.
// Returns a copy of the file bytes, which must equal the captured export.
export function checkAdminBackupPreviewFixture(capture, fileBytes) {
  if (!Buffer.isBuffer(capture?.bytes)) {
    throw new Error(ADMIN_BACKUP_PREVIEW_UNAVAILABLE_MESSAGE);
  }
  const candidate = Buffer.from(fileBytes ?? capture.bytes);
  assertAdminBackupPreviewContent(
    candidate,
    capture.adminUsername,
    capture.modelName,
  );
  if (!candidate.equals(capture.bytes)) {
    throw new Error(ADMIN_BACKUP_PREVIEW_INCOMPLETE_MESSAGE);
  }
  return candidate;
}

function assertBackupPayload(bytes, setup) {
  if (bytes.length > 64 * 1024 * 1024)
    throw new Error("The browser saved an oversized backup.");
  let backup;
  try {
    backup = JSON.parse(
      new TextDecoder("utf-8", { fatal: true }).decode(bytes),
    );
  } catch {
    throw new Error("The saved browser download was not valid UTF-8 JSON.");
  }
  const collections = [
    "users",
    "pilots",
    "models",
    "batteries",
    "airfields",
    "flights",
    "charges",
    "maintenanceEntries",
    "modelImages",
    "comments",
    "auditEntries",
    "historicalTargets",
  ];
  if (
    backup.formatVersion !== 1 ||
    collections.some((name) => !Array.isArray(backup[name]))
  ) {
    throw new Error(
      "The saved JSON did not contain every required version-1 backup collection.",
    );
  }
  const findBy = (records, property, expected) =>
    records.filter((record) => record[property] === expected);
  const admin = findBy(backup.users, "username", setup.admin.username);
  const pilotUser = findBy(backup.users, "username", setup.pilot.username);
  const viewer = findBy(backup.users, "username", setup.viewer.username);
  const pilot = findBy(backup.pilots, "name", setup.pilotName);
  const model = findBy(backup.models, "name", setup.modelName);
  const airfield = findBy(backup.airfields, "name", setup.guideAirfieldName);
  const battery = findBy(backup.batteries, "name", setup.flightBatteryName);
  const modelImages = backup.modelImages.filter(
    (image) => image.modelKey === model[0]?.key,
  );
  if (
    [admin, pilotUser, viewer, pilot, model, airfield, battery].some(
      (records) => records.length !== 1,
    ) ||
    modelImages.length !== 1
  ) {
    throw new Error(
      "The saved backup was missing a unique UI-created synthetic record.",
    );
  }
  if (
    !["ADMIN", "PILOT", "VIEWER"].every((role) =>
      backup.users.some((user) => user.role === role),
    ) ||
    !admin[0].passwordHash ||
    !pilotUser[0].passwordHash ||
    !viewer[0].passwordHash ||
    [setup.admin.password, setup.pilot.password, setup.viewer.password].some(
      (password) => JSON.stringify(backup).includes(password),
    )
  ) {
    throw new Error(
      "The saved backup did not preserve hashes without exposing synthetic plaintext passwords.",
    );
  }
  if (
    !pilot[0].managerKeys.includes(pilotUser[0].key) ||
    !model[0].pilotKeys.includes(pilot[0].key) ||
    battery[0].pilotKey !== pilot[0].key
  ) {
    throw new Error(
      `The saved backup did not preserve the UI-created typed associations: ${JSON.stringify(
        {
          pilotUserKey: pilotUser[0].key,
          pilotManagerKeys: pilot[0].managerKeys,
          pilotKey: pilot[0].key,
          modelPilotKeys: model[0].pilotKeys,
          batteryPilotKey: battery[0].pilotKey,
          sourceManagerAssignment: setup.sourceManagerAssignment ?? null,
        },
      )}`,
    );
  }
  const forbidden = new Set([
    "password",
    "token",
    "jwt",
    "secret",
    "runtimeSettings",
    "version",
    "sequence",
    "id",
  ]);
  const inspect = (value) => {
    if (Array.isArray(value)) value.forEach(inspect);
    else if (value && typeof value === "object") {
      for (const [key, nested] of Object.entries(value)) {
        if (forbidden.has(key))
          throw new Error(
            `The saved backup contained forbidden property "${key}".`,
          );
        inspect(nested);
      }
    }
  };
  inspect(backup);
  return Object.fromEntries(
    collections.map((name) => [name, backup[name].length]),
  );
}

async function createSyntheticSetup(config, browser, signal, captureSetup) {
  const { cdp, apiEvents } = browser;
  const nonce = randomBytes(8).toString("hex");
  const password = randomBytes(32).toString("base64url");
  const pilotUsername = `flightlog-check-${nonce}-pilot`;
  const viewerUsername = `flightlog-check-${nonce}-viewer`;
  const guideAdminUsername = `flightlog-check-${nonce}-role-user`;
  const disposableUsername = `flightlog-check-${nonce}-delete-user`;
  await visit(cdp, `${FRONTEND_URL}/register`, signal);
  await waitForVisible(
    cdp,
    "#username",
    "synthetic PILOT registration username",
    signal,
  );
  await typeInto(cdp, "#name", pilotUsername);
  await typeInto(cdp, "#email", `synthetic-${pilotUsername}@example.org`);
  await typeInto(cdp, "#username", pilotUsername);
  await typeInto(cdp, "#password", password);
  await click(cdp, 'form.auth-form button[type="submit"]');
  await waitForBrowser(
    cdp,
    'Boolean(document.querySelector(".workspace-frame"))' +
      ' && location.pathname !== "/register"',
    signal,
    "The synthetic PILOT registration did not complete.",
  );
  const pilotSession = await browserEvaluate(
    cdp,
    `(() => {
    try { return JSON.parse(localStorage.getItem("flightlog.session") ?? "null"); }
    catch { return null; }
  })()`,
  );
  if (
    pilotSession?.username !== pilotUsername ||
    pilotSession.role !== "PILOT" ||
    !Number.isInteger(pilotSession.userId) ||
    typeof pilotSession.token !== "string"
  ) {
    throw new Error(
      "The /register UI did not establish the expected synthetic PILOT session.",
    );
  }
  await signIn(
    cdp,
    FRONTEND_URL,
    {
      username: config.adminUsername,
      password: config.adminPassword,
    },
    signal,
  );
  const adminSession = await browserEvaluate(
    cdp,
    `(() => {
    try { return JSON.parse(localStorage.getItem("flightlog.session") ?? "null"); }
    catch { return null; }
  })()`,
  );
  if (
    adminSession?.username !== config.adminUsername ||
    adminSession.role !== "ADMIN" ||
    typeof adminSession.token !== "string"
  ) {
    throw new Error(
      "The synthetic ADMIN sign-in did not establish an administrator session.",
    );
  }
  const captureAdminSetup = (name, identity) =>
    captureSetup?.(name, identity, {
      admin: { username: config.adminUsername },
      syntheticUsernames: [
        config.adminUsername,
        pilotUsername,
        viewerUsername,
        guideAdminUsername,
        disposableUsername,
      ],
      forbiddenCaptureText: createForbiddenCaptureText(
        config.adminPassword,
        adminSession.token,
        [password],
      ),
    });
  const admin = { token: adminSession.token };
  await visit(cdp, `${FRONTEND_URL}/pilots`, signal);
  const latePageProfileNames = [];
  for (let index = 1; index <= 21; index += 1) {
    const supportName = GUIDE_EXAMPLES.pilot.supporting[index - 1];
    if (!supportName)
      throw new Error(
        "The fictional support-pilot inventory was too small for later-page coverage.",
      );
    latePageProfileNames.push(supportName);
    const sequence = apiEvents.at(-1)?.sequence ?? 0;
    await waitForVisible(
      cdp,
      "header.page-heading button.button-primary",
      "Add Pilot action",
      signal,
    );
    await click(cdp, "header.page-heading button.button-primary");
    await waitForVisible(
      cdp,
      "#pilot-name",
      "synthetic support pilot profile form",
      signal,
    );
    await typeInto(cdp, "#pilot-name", supportName);
    await typeInto(cdp, "#pilot-registration", `BCS-${nonce}-${index}`);
    await click(cdp, 'form.modal-body button[type="submit"]');
    await waitForApiResponses(
      browser,
      sequence,
      ["/api/pilots"],
      signal,
      "The synthetic support pilot profile did not save through the ADMIN UI.",
    );
    const created = apiEvents.filter(
      (event) =>
        event.type === "response" &&
        event.startedAtSequence > sequence &&
        event.method === "POST" &&
        event.pathname === "/api/pilots" &&
        event.status === 201,
    );
    if (created.length !== 1) {
      throw new Error(
        "The ADMIN UI did not create exactly one synthetic support pilot profile.",
      );
    }
  }
  await waitForVisible(
    cdp,
    "header.page-heading button.button-primary",
    "Add Pilot action",
    signal,
  );
  await click(cdp, "header.page-heading button.button-primary");
  await waitForVisible(
    cdp,
    "#pilot-name",
    "synthetic pilot profile form",
    signal,
  );
  const pilotName = GUIDE_EXAMPLES.pilot.primary;
  await typeInto(cdp, "#pilot-name", pilotName);
  await typeInto(cdp, "#pilot-registration", `BC-${nonce}`);
  const pilotCreationStart = apiEvents.at(-1)?.sequence ?? 0;
  await click(cdp, 'form.modal-body button[type="submit"]');
  await waitForBrowser(
    cdp,
    'location.pathname === "/pilots" && !document.querySelector(".modal-backdrop")',
    signal,
    "The synthetic pilot profile did not return to the ADMIN pilot register.",
  );
  await waitForApiResponses(
    browser,
    pilotCreationStart,
    ["/api/pilots"],
    signal,
    "The synthetic pilot profile register did not refresh after creation.",
  );
  const managerSetupStart = apiEvents.at(-1)?.sequence ?? 0;
  const openedPilot = await clickRecordLinkAcrossPages(
    browser,
    pilotName,
    signal,
  );
  const pilotId = Number(openedPilot.path.split("/").at(-1));
  if (openedPilot.page === 0) {
    throw new Error(
      "The synthetic actual pilot profile did not require a later ADMIN register page.",
    );
  }
  await waitForVisible(
    cdp,
    '.manager-assignment select[aria-label="Select pilot manager"]',
    "pilot manager selector",
    signal,
  );
  const managerOption = await browserEvaluate(
    cdp,
    `(() => {
    const select = document.querySelector('.manager-assignment select[aria-label="Select pilot manager"]');
    if (!select || select.disabled) return null;
    const matches = [...select.options].filter((option) =>
      option.textContent.trim() === ${JSON.stringify(`${pilotUsername} · PILOT`)});
    return matches.length === 1 ? { value: matches[0].value, count: matches.length } : { count: matches.length };
  })()`,
  );
  if (!managerOption || managerOption.count !== 1 || !managerOption.value) {
    throw new Error(
      "The manager selector did not load exactly one matching synthetic PILOT username and role.",
    );
  }
  await browserEvaluate(
    cdp,
    `(() => {
    const select = document.querySelector('.manager-assignment select[aria-label="Select pilot manager"]');
    select.value = ${JSON.stringify(managerOption.value)};
    select.dispatchEvent(new Event('input', { bubbles: true }));
    select.dispatchEvent(new Event('change', { bubbles: true }));
  })()`,
  );
  await waitForBrowser(
    cdp,
    'Boolean(document.querySelector(".manager-controls button:not(:disabled)"))',
    signal,
    "The exact synthetic PILOT manager option was not selected.",
  );
  await click(cdp, ".manager-controls button");
  await waitForBrowser(
    cdp,
    `[...document.querySelectorAll(".manager-tag")].some((tag) => tag.innerText.includes(${JSON.stringify(pilotUsername)}))`,
    signal,
    "The synthetic PILOT manager assignment did not appear in the ADMIN UI.",
  );
  await waitForApiResponses(
    browser,
    managerSetupStart,
    [`/api/pilots/${pilotId}`, "/api/users"],
    signal,
    "The manager assignment prerequisite pilot and user reads did not finish.",
  );
  const requiredAdminReads = [`/api/pilots/${pilotId}`, "/api/users"];
  if (
    !requiredAdminReads.every((pathname) =>
      apiEvents.some(
        (event) =>
          event.type === "response" &&
          event.method === "GET" &&
          event.pathname === pathname &&
          event.status === 200,
      ),
    )
  ) {
    throw new Error(
      "ADMIN pilot-manager setup did not complete its required pilot and user reads.",
    );
  }
  const viewerAccount = await authenticatedRequest("/api/auth/register", {
    method: "POST",
    token: admin.token,
    body: {
      name: viewerUsername,
      username: viewerUsername,
      email: `synthetic-${viewerUsername}@example.org`,
      password,
    },
  });
  await authenticatedRequest(`/api/users/${viewerAccount.userId}/role`, {
    method: "PATCH",
    token: admin.token,
    body: { role: "VIEWER" },
  });
  const guideAdminAccount = await authenticatedRequest("/api/auth/register", {
    method: "POST",
    token: admin.token,
    body: {
      name: guideAdminUsername,
      username: guideAdminUsername,
      email: `synthetic-${guideAdminUsername}@example.org`,
      password,
    },
  });
  const disposableAccount = await authenticatedRequest("/api/auth/register", {
    method: "POST",
    token: admin.token,
    body: {
      name: disposableUsername,
      username: disposableUsername,
      email: `synthetic-${disposableUsername}@example.org`,
      password,
    },
  });
  await visit(cdp, `${FRONTEND_URL}/models`, signal);
  await click(cdp, ".page-heading button.button-primary");
  await waitForVisible(
    cdp,
    "#model-pilot",
    "synthetic READY model form",
    signal,
  );
  await selectOption(cdp, "#model-pilot", pilotName, signal, { exact: true });
  const modelName = GUIDE_EXAMPLES.models.plane.name;
  await typeInto(cdp, "#model-name", modelName);
  await selectOption(
    cdp,
    "#model-type",
    GUIDE_EXAMPLES.models.plane.label,
    signal,
    { exact: true },
  );
  await selectOption(
    cdp,
    "#model-status",
    GUIDE_EXAMPLES.models.plane.statusLabel,
    signal,
    { exact: true },
  );
  await waitForBrowser(
    cdp,
    `(() => {
    const page = document.querySelector(".page-enter");
    return !page || page.getAnimations().every((animation) => animation.playState === "finished");
  })()`,
    signal,
    "The model register did not finish its entrance animation.",
  );
  await browserEvaluate(
    cdp,
    'document.querySelector(".page-enter")?.getAnimations().forEach((animation) => animation.cancel()); true',
  );
  const modelFormViewport = await browserEvaluate(
    cdp,
    `(() => {
    const panel = document.querySelector(".modal-panel");
    const pilot = document.querySelector("#model-pilot");
    document.activeElement?.blur();
    panel.scrollTop = 0;
    const selectors = ["#model-pilot", "#model-name", "#model-type", "#model-status"];
    const bounds = Object.fromEntries(selectors.map((selector) => {
      const rect = document.querySelector(selector).getBoundingClientRect();
      return [selector, { top: rect.top, bottom: rect.bottom }];
    }));
    return {
      selectedPilot: pilot.selectedOptions[0]?.textContent.trim(),
      modelName: document.querySelector("#model-name").value,
      modelType: document.querySelector("#model-type").selectedOptions[0]?.textContent.trim(),
      modelStatus: document.querySelector("#model-status").selectedOptions[0]?.textContent.trim(),
      topbarBottom: document.querySelector(".topbar")?.getBoundingClientRect().bottom ?? 0,
      bounds,
      viewportHeight: window.innerHeight,
    };
  })()`,
  );
  const visibleModelFields =
    modelFormViewport &&
    Object.values(modelFormViewport.bounds).every(
      ({ top, bottom }) =>
        top >= modelFormViewport.topbarBottom &&
        bottom <= modelFormViewport.viewportHeight,
    );
  if (
    !visibleModelFields ||
    modelFormViewport.selectedPilot !== pilotName ||
    modelFormViewport.modelName !== modelName ||
    modelFormViewport.modelType !== GUIDE_EXAMPLES.models.plane.label ||
    modelFormViewport.modelStatus !== GUIDE_EXAMPLES.models.plane.statusLabel
  ) {
    throw new Error(
      `The open ADMIN model Add form did not show the expected pilot, name, type, and status: ${JSON.stringify(
        modelFormViewport,
      )}.`,
    );
  }
  await prepareModalCapture(cdp, signal, "admin-model-create-form", [
    "#model-pilot",
    "#model-name",
    "#model-type",
    "#model-status",
    'form.modal-body button[type="submit"]',
  ]);
  await captureAdminSetup("admin-model-create-form", modelName);
  const modelCreationStart = apiEvents.at(-1)?.sequence ?? 0;
  await clickText(cdp, "Save model", {
    selector: 'form.modal-body button[type="submit"]',
    exact: true,
  });
  await waitForBrowser(
    cdp,
    'location.pathname === "/models" && !document.querySelector(".modal-backdrop")',
    signal,
    "The synthetic READY model did not return to its UI register.",
  );
  await waitForApiResponses(
    browser,
    modelCreationStart,
    ["/api/models"],
    signal,
    "The synthetic READY model did not save and refresh through the ADMIN UI.",
  );
  const createdModels = apiEvents.filter(
    (event) =>
      event.type === "response" &&
      event.startedAtSequence > modelCreationStart &&
      event.method === "POST" &&
      event.pathname === "/api/models" &&
      event.status === 201,
  );
  if (createdModels.length !== 1) {
    throw new Error(
      "The ADMIN UI did not create exactly one synthetic READY model.",
    );
  }
  const openedModel = await clickRecordLinkAcrossPages(
    browser,
    modelName,
    signal,
  );
  const modelId = Number(openedModel.path.split("/").at(-1));
  await waitForElementTextIncludes(
    cdp,
    ".detail-heading .status-chip",
    "Ready",
    signal,
    "authoritative READY synthetic model",
  );
  await waitForElementTextIncludes(
    cdp,
    ".detail-grid",
    pilotName,
    signal,
    "authoritative synthetic model-to-pilot association",
  );
  const imageDirectory = await mkdtemp(
    path.join(os.tmpdir(), "flightlog-model-image-"),
  );
  const modelImagePath = path.join(imageDirectory, "synthetic-model.png");
  try {
    await writeFile(
      modelImagePath,
      Buffer.from(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/fXcAAAAASUVORK5CYII=",
        "base64",
      ),
      { flag: "wx" },
    );
    await clickText(cdp, "Edit details");
    await waitForVisible(
      cdp,
      "#edit-model-image",
      "synthetic model image upload control",
      signal,
    );
    await setBrowserFile(cdp, "#edit-model-image", modelImagePath);
    const selectedModelImage = await browserEvaluate(
      cdp,
      `(() => {
      const input = document.querySelector("#edit-model-image");
      return input ? {
        files: [...input.files].map((file) => ({ name: file.name, type: file.type, size: file.size })),
        previewVisible: Boolean(document.querySelector('[data-testid="image-preview"]')),
        errorVisible: Boolean(document.querySelector(".image-field [role=alert]")),
      } : null;
    })()`,
    );
    if (
      selectedModelImage?.files.length !== 1 ||
      !selectedModelImage.previewVisible ||
      selectedModelImage.files[0].type !== "image/png"
    ) {
      throw new Error(
        `The browser did not select the synthetic PNG image as an accepted model image (${JSON.stringify(selectedModelImage)}).`,
      );
    }
    const imageUploadStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Save changes", {
      selector: 'form.form-grid button[type="submit"]',
      exact: true,
    });
    await waitForApiResponses(
      browser,
      imageUploadStart,
      [`/api/models/${modelId}`, `/api/models/${modelId}/image`],
      signal,
      "The synthetic model detail and image upload did not finish through the ADMIN UI.",
    );
    const imageUpload = apiEvents.find(
      (event) =>
        event.type === "response" &&
        event.startedAtSequence > imageUploadStart &&
        event.method === "PUT" &&
        event.pathname === `/api/models/${modelId}/image`,
    );
    if (!imageUpload || ![200, 201].includes(imageUpload.status)) {
      const observedImageEvents = apiEvents
        .filter(
          (event) =>
            event.startedAtSequence > imageUploadStart &&
            event.pathname.includes(`/api/models/${modelId}/image`),
        )
        .map((event) => ({
          type: event.type,
          method: event.method,
          status: event.status ?? null,
        }));
      throw new Error(
        `The ADMIN UI did not persist the synthetic model image (${JSON.stringify(observedImageEvents)}).`,
      );
    }
    await waitForVisible(
      cdp,
      ".model-image img",
      "persisted synthetic model image preview",
      signal,
    );
  } finally {
    await rm(imageDirectory, { recursive: true, force: true });
  }

  await visit(cdp, `${FRONTEND_URL}/airfields`, signal);
  await click(cdp, ".page-heading button.button-primary");
  await waitForVisible(
    cdp,
    "#airfield-name",
    "synthetic airfield form",
    signal,
  );
  const airfieldName = GUIDE_EXAMPLES.airfields.shared.name;
  await typeInto(cdp, "#airfield-name", airfieldName);
  await typeInto(
    cdp,
    "#airfield-latitude",
    String(GUIDE_EXAMPLES.airfields.shared.coordinates.latitude),
  );
  await typeInto(
    cdp,
    "#airfield-longitude",
    String(GUIDE_EXAMPLES.airfields.shared.coordinates.longitude),
  );
  const airfieldCreationStart = apiEvents.at(-1)?.sequence ?? 0;
  await clickText(cdp, "Save airfield", {
    selector: 'form.modal-body button[type="submit"]',
    exact: true,
  });
  await waitForBrowser(
    cdp,
    'location.pathname === "/airfields" && !document.querySelector(".modal-backdrop")',
    signal,
    "The synthetic airfield did not return to its UI register.",
  );
  await waitForApiResponses(
    browser,
    airfieldCreationStart,
    ["/api/airfields"],
    signal,
    "The synthetic airfield did not save and refresh through the ADMIN UI.",
  );
  const createdAirfields = apiEvents.filter(
    (event) =>
      event.type === "response" &&
      event.startedAtSequence > airfieldCreationStart &&
      event.method === "POST" &&
      event.pathname === "/api/airfields" &&
      event.status === 201,
  );
  if (createdAirfields.length !== 1) {
    throw new Error(
      "The ADMIN UI did not create exactly one synthetic shared airfield.",
    );
  }
  const openedAirfield = await clickRecordLinkAcrossPages(
    browser,
    airfieldName,
    signal,
  );
  const airfieldId = Number(openedAirfield.path.split("/").at(-1));

  await visit(cdp, `${FRONTEND_URL}/batteries`, signal);
  await click(cdp, ".page-heading button.button-primary");
  await waitForVisible(cdp, "#battery-pilot", "synthetic battery form", signal);
  await selectOption(cdp, "#battery-pilot", pilotName, signal, { exact: true });
  const flightBatteryName = `Browser Check Battery ${nonce}`;
  await typeInto(cdp, "#battery-name", flightBatteryName);
  await typeInto(cdp, "#battery-cells", "3");
  await typeInto(cdp, "#battery-capacity", "2200");
  await typeInto(cdp, "#battery-c-rating", "45");
  await typeInto(cdp, "#battery-cycles", "0");
  await typeInto(cdp, "#battery-date", "2026-01-01");
  await captureAdminSetup("admin-battery-create-form", flightBatteryName);
  const batteryCreationStart = apiEvents.at(-1)?.sequence ?? 0;
  await clickText(cdp, "Save battery", {
    selector: 'form.modal-body button[type="submit"]',
    exact: true,
  });
  await waitForBrowser(
    cdp,
    'location.pathname === "/batteries" && !document.querySelector(".modal-backdrop")',
    signal,
    "The synthetic battery did not return to its UI register.",
  );
  await waitForApiResponses(
    browser,
    batteryCreationStart,
    ["/api/batteries"],
    signal,
    "The synthetic battery did not save and refresh through the ADMIN UI.",
  );
  const createdBatteries = apiEvents.filter(
    (event) =>
      event.type === "response" &&
      event.startedAtSequence > batteryCreationStart &&
      event.method === "POST" &&
      event.pathname === "/api/batteries" &&
      event.status === 201,
  );
  if (createdBatteries.length !== 1) {
    throw new Error(
      "The ADMIN UI did not create exactly one synthetic battery.",
    );
  }
  const openedBattery = await clickRecordLinkAcrossPages(
    browser,
    flightBatteryName,
    signal,
  );
  const flightBatteryId = Number(openedBattery.path.split("/").at(-1));
  return {
    admin: { username: config.adminUsername, password: config.adminPassword },
    pilot: { username: pilotUsername, password },
    viewer: {
      username: viewerUsername,
      password,
      userId: viewerAccount.userId,
    },
    guideAdmin: {
      username: guideAdminUsername,
      password,
      userId: guideAdminAccount.userId,
    },
    disposable: {
      username: disposableUsername,
      password,
      userId: disposableAccount.userId,
    },
    pilotId,
    pilotName,
    pilotCreationPage: openedPilot.page,
    latePageProfileNames,
    modelId,
    modelName,
    airfieldId,
    airfieldName,
    flightBatteryId,
    flightBatteryName,
    pilotUserId: pilotSession.userId,
    forbiddenCaptureText: createForbiddenCaptureText(
      config.adminPassword,
      adminSession.token,
      [password],
    ),
  };
}

async function assertShell(cdp, role, usersLinkExpected, signal) {
  await waitForVisible(cdp, ".workspace-frame", "application shell", signal);
  await waitForVisible(
    cdp,
    'nav[aria-label="Main navigation"]',
    "main navigation",
    signal,
  );
  const links = [
    ["Overview", "/"],
    ["Pilots", "/pilots"],
    ["Models", "/models"],
    ["Airfields", "/airfields"],
    ["Flights", "/flights"],
    ["Batteries", "/batteries"],
  ];
  for (const [label, href] of links) {
    await waitForVisible(
      cdp,
      `nav[aria-label="Main navigation"] a[href="${href}"]`,
      `${label} navigation link`,
      signal,
    );
  }
  if (usersLinkExpected) {
    await waitForVisible(
      cdp,
      'nav[aria-label="Main navigation"] a[href="/users"]',
      "administrator navigation link",
      signal,
    );
  } else
    await assertAbsent(cdp, 'nav a[href="/users"]', "administrator navigation");
  await assertTextEquals(
    cdp,
    ".account-copy span",
    role,
    `the ${role} account role`,
  );
}

function routePatternMatches(pattern, pathname) {
  const expected = pattern.split("/").filter(Boolean);
  const actual = pathname.split("/").filter(Boolean);
  return (
    expected.length === actual.length &&
    expected.every((segment, index) =>
      segment.startsWith(":")
        ? /^\d+$/u.test(actual[index])
        : segment === actual[index],
    )
  );
}

async function captureScrollablePanel(cdp, captureDir, name, signal) {
  const layout = await browserEvaluate(
    cdp,
    `(() => {
    const panel = document.querySelector(".modal-panel");
    const header = panel?.querySelector(".modal-header");
    const rect = panel?.getBoundingClientRect();
    if (!panel || !header || !rect) return null;
    panel.scrollTop = 0;
    return {
      rect: { x: rect.left, y: rect.top, width: rect.width, height: rect.height },
      clientHeight: panel.clientHeight,
      scrollHeight: panel.scrollHeight,
      maxScrollTop: Math.max(0, panel.scrollHeight - panel.clientHeight),
      headerHeight: header.getBoundingClientRect().height,
      viewport: { width: innerWidth, height: innerHeight },
      windowScroll: { x: scrollX, y: scrollY },
    };
  })()`,
  );
  if (
    !layout ||
    layout.rect.width <= 0 ||
    layout.rect.height <= 0 ||
    layout.rect.x < 0 ||
    layout.rect.y < 0 ||
    layout.rect.x + layout.rect.width > layout.viewport.width ||
    layout.rect.y + layout.rect.height > layout.viewport.height ||
    layout.scrollHeight < layout.clientHeight ||
    layout.clientHeight <= layout.headerHeight
  ) {
    throw new Error(
      `The ${name} scrollable form panel did not fit the real browser viewport: ${JSON.stringify(
        layout,
      )}.`,
    );
  }
  const step = Math.max(
    1,
    Math.floor(layout.clientHeight - layout.headerHeight - 40),
  );
  const positions = [0];
  for (
    let position = Math.min(step, layout.maxScrollTop);
    position < layout.maxScrollTop;
    position = Math.min(position + step, layout.maxScrollTop)
  ) {
    if (position > positions.at(-1)) positions.push(position);
  }
  if (layout.maxScrollTop > positions.at(-1))
    positions.push(layout.maxScrollTop);
  const tiles = [];
  for (const scrollTop of positions) {
    checkAborted(signal);
    await browserEvaluate(
      cdp,
      `new Promise((resolve) => {
      const panel = document.querySelector(".modal-panel");
      panel.scrollTop = ${scrollTop};
      requestAnimationFrame(() => requestAnimationFrame(() => resolve(panel.scrollTop)));
    })`,
    );
    const { data } = await cdp.send("Page.captureScreenshot", {
      format: "png",
      fromSurface: true,
      captureBeyondViewport: false,
      clip: { ...layout.rect, scale: 1 },
    });
    if (!data)
      throw new Error(
        `Chrome did not return the ${name} form-panel screenshot tile.`,
      );
    tiles.push({ scrollTop, data });
  }
  const screenshotData = await browserEvaluate(
    cdp,
    `new Promise((resolve, reject) => {
    const canvas = document.createElement("canvas");
    const context = canvas.getContext("2d");
    if (!context) { reject(new Error("Canvas is unavailable for the form screenshot.")); return; }
    const sources = ${JSON.stringify(tiles.map(({ data }) => `data:image/png;base64,${data}`))};
    const positions = ${JSON.stringify(tiles.map(({ scrollTop }) => scrollTop))};
    const images = sources.map((source) => new Promise((loaded, failed) => {
      const image = new Image();
      image.onload = () => loaded(image);
      image.onerror = () => failed(new Error("A real form screenshot tile could not be decoded."));
      image.src = source;
    }));
    Promise.all(images).then((decoded) => {
      const first = decoded[0];
      const pixelsPerCssPixel = first.naturalWidth / ${layout.rect.width};
      canvas.width = first.naturalWidth;
      canvas.height = Math.ceil(${layout.scrollHeight} * pixelsPerCssPixel);
      context.drawImage(first, 0, 0);
      for (let index = 1; index < decoded.length; index += 1) {
        const image = decoded[index];
        const sourceTop = Math.min(image.naturalHeight,
          Math.ceil(${layout.headerHeight} * pixelsPerCssPixel));
        const sourceHeight = image.naturalHeight - sourceTop;
        if (sourceHeight > 0) context.drawImage(image, 0, sourceTop, image.naturalWidth, sourceHeight,
          0, Math.round(positions[index] * pixelsPerCssPixel) + sourceTop,
          image.naturalWidth, sourceHeight);
      }
      context.strokeStyle = "#c94d2b";
      context.lineWidth = 3;
      context.setLineDash([8, 4]);
      context.strokeRect(2, 2, canvas.width - 4, canvas.height - 4);
      resolve(canvas.toDataURL("image/png").slice("data:image/png;base64,".length));
    }).catch(reject);
  })`,
  );
  if (typeof screenshotData !== "string" || !screenshotData) {
    throw new Error(
      `The ${name} scrollable form capture did not compose into a PNG.`,
    );
  }
  await writeFile(
    path.join(captureDir, `${name}.png`),
    Buffer.from(screenshotData, "base64"),
    { flag: "wx" },
  );
  await browserEvaluate(
    cdp,
    `(() => {
    const panel = document.querySelector(".modal-panel");
    if (panel) panel.scrollTop = 0;
    window.scrollTo(${layout.windowScroll.x}, ${layout.windowScroll.y});
    return true;
  })()`,
  );
}

async function captureDocumentRegions(
  cdp,
  captureDir,
  name,
  metadata,
  { identity, forbiddenCredentials, forbiddenIdentities, signal },
) {
  const savedScroll = await browserEvaluate(
    cdp,
    "({ x: scrollX, y: scrollY })",
  );
  const captures = [];
  let combinedText = "";
  try {
    for (const rawEntry of metadata.crop) {
      checkAborted(signal);
      // A bare selector string keeps the exact pre-existing pad:0/scale:1
      // behavior (a screenshot flush with the element's own box, and a
      // privacy scan rooted at just that element). A { selector, pad, scale }
      // object opts a single region into a larger, higher-resolution capture;
      // widening the written pixels past the element's own box means the
      // privacy scan must widen too (document.body, not just the element),
      // per the safe-capture-privacy-must-cover-written-region learning.
      const entry =
        typeof rawEntry === "string" ? { selector: rawEntry } : rawEntry;
      const selector = entry.selector;
      const pad = entry.pad ?? 0;
      const scale = entry.scale ?? 1;
      const state = await browserEvaluate(
        cdp,
        `new Promise((resolve) => {
        const element = document.querySelector(${JSON.stringify(selector)});
        if (!element) { resolve(null); return; }
        element.scrollIntoView({ block: "center", inline: "nearest" });
        requestAnimationFrame(() => requestAnimationFrame(() => {
          const rect = element.getBoundingClientRect();
          const pad = ${JSON.stringify(pad)};
          const padded = {
            left: rect.left - pad,
            top: rect.top - pad,
            right: rect.right + pad,
            bottom: rect.bottom + pad,
          };
          const inspect = ${inspectCaptureElementVisibility.toString()};
          const visible = inspect(element, { width: innerWidth, height: innerHeight });
          const collect = ${collectVisibleCaptureText.toString()};
          const collectRoots = pad > 0 ? [document.body] : [element];
          resolve({
            rect: {
              x: padded.left,
              y: padded.top,
              width: padded.right - padded.left,
              height: padded.bottom - padded.top,
            },
            viewport: { width: innerWidth, height: innerHeight },
            scroll: { x: scrollX, y: scrollY },
            visibility: visible,
            text: collect(document, collectRoots, padded),
          });
        }));
      })`,
      );
      if (
        !state ||
        !state.visibility.visible ||
        state.rect.width <= 0 ||
        state.rect.height <= 0 ||
        state.rect.x < 0 ||
        state.rect.y < 0 ||
        state.rect.x + state.rect.width > state.viewport.width ||
        state.rect.y + state.rect.height > state.viewport.height
      ) {
        throw new Error(
          `The ${name} assigned result region ${selector} was missing, clipped, or outside the viewport: ${JSON.stringify(
            state,
          )}.`,
        );
      }
      combinedText += `${state.text}\n`;
      const { data } = await cdp.send("Page.captureScreenshot", {
        format: "png",
        fromSurface: true,
        captureBeyondViewport: true,
        clip: {
          ...state.rect,
          x: state.rect.x + state.scroll.x,
          y: state.rect.y + state.scroll.y,
          scale,
        },
      });
      if (!data)
        throw new Error(
          `Chrome did not return the ${name} persisted result region ${selector}.`,
        );
      captures.push({ data, selector });
    }
    assertSafeCaptureText(
      name,
      combinedText,
      identity,
      forbiddenCredentials,
      forbiddenIdentities,
    );
    const screenshotData = await browserEvaluate(
      cdp,
      `new Promise((resolve, reject) => {
      const canvas = document.createElement("canvas");
      const context = canvas.getContext("2d");
      if (!context) { reject(new Error("Canvas is unavailable for saved result evidence.")); return; }
      const sources = ${JSON.stringify(captures.map(({ data }) => `data:image/png;base64,${data}`))};
      const images = sources.map((source) => new Promise((loaded, failed) => {
        const image = new Image();
        image.onload = () => loaded(image);
        image.onerror = () => failed(new Error("A real saved result screenshot could not be decoded."));
        image.src = source;
      }));
      Promise.all(images).then((decoded) => {
        const gap = 18;
        canvas.width = Math.max(...decoded.map((image) => image.naturalWidth));
        canvas.height = decoded.reduce((height, image) => height + image.naturalHeight, 0)
          + gap * (decoded.length - 1);
        context.fillStyle = "#f8f9f6";
        context.fillRect(0, 0, canvas.width, canvas.height);
        let top = 0;
        for (const image of decoded) {
          context.drawImage(image, 0, top);
          context.strokeStyle = "#c94d2b";
          context.lineWidth = 3;
          context.setLineDash([8, 4]);
          context.strokeRect(2, top + 2, image.naturalWidth - 4, image.naturalHeight - 4);
          top += image.naturalHeight + gap;
        }
        resolve(canvas.toDataURL("image/png").slice("data:image/png;base64,".length));
      }).catch(reject);
    })`,
    );
    if (typeof screenshotData !== "string" || !screenshotData) {
      throw new Error(
        `The ${name} persisted result regions did not compose into a PNG.`,
      );
    }
    await mkdir(captureDir, { recursive: true });
    await writeFile(
      path.join(captureDir, `${name}.png`),
      Buffer.from(screenshotData, "base64"),
      { flag: "wx" },
    );
  } finally {
    await browserEvaluate(
      cdp,
      `window.scrollTo(${savedScroll.x}, ${savedScroll.y}); true`,
    );
  }
}

// Before a guide screenshot that includes a native browser control is
// written, confirm Chrome is still running the fixed en-US locale set by
// createChromeLaunchArguments. When the caller also names a native date or
// datetime-local input that a scenario populated with a specific value,
// confirm the input's normalized value still matches it. A native date/time
// input's JavaScript `value` is always ISO-normalized by the browser
// regardless of display locale, so this only establishes the underlying
// data precondition; it is not a substitute for inspecting the generated
// screenshot, which remains the sole evidence of the control's rendered,
// locale-formatted appearance. It intentionally never reads the input's
// `placeholder` property: Chromium does not use that HTML attribute to
// render a native date/time control's own locale-formatted placeholder.
export async function assertEnglishNativeControlPreconditions(
  cdp,
  name,
  nativeDateControl,
) {
  const dateValueExpression = nativeDateControl
    ? `document.querySelector(${JSON.stringify(nativeDateControl.selector)})?.value ?? null`
    : "null";
  const state = await browserEvaluate(
    cdp,
    `(() => ({ language: navigator.language, dateValue: ${dateValueExpression} }))()`,
  );
  if (state.language !== "en-US") {
    throw new Error(
      `The ${name} screenshot would be captured with browser language "${state.language}" instead of the fixed en-US locale.`,
    );
  }
  if (
    nativeDateControl &&
    state.dateValue !== nativeDateControl.expectedValue
  ) {
    throw new Error(
      `The ${name} screenshot's native date input (${nativeDateControl.selector}) did not hold its expected ISO value ${JSON.stringify(nativeDateControl.expectedValue)} (actual ${JSON.stringify(state.dateValue)}).`,
    );
  }
}

async function captureGuideState(
  cdp,
  captureDir,
  name,
  {
    identity,
    forbiddenCredentials = [],
    forbiddenIdentities = [],
    syntheticUsernames = [],
    bootstrapUsername,
    sessionUsername,
    namedControl,
    report,
    signal,
  } = {},
) {
  if (!captureDir) {
    if (namedControl) {
      await assertVisibleEnabledNamedControlCount(
        cdp,
        namedControl.name,
        namedControl.viewportExpectedCount ?? namedControl.expectedCount,
        `${namedControl.label} in the page viewport`,
      );
    }
    return;
  }
  await waitForBrowser(
    cdp,
    `(() => {
      const page = document.querySelector(".page-enter");
      return !page || page.getAnimations().every((animation) => animation.playState === "finished");
    })()`,
    signal,
    `The ${name} application view did not finish its transition before capture.`,
  );
  const metadata = CAPTURE_BY_NAME.get(name);
  if (!metadata)
    throw new Error(
      `The guide capture "${name}" is not in the deterministic inventory.`,
    );
  const currentPath = await browserEvaluate(cdp, "location.pathname");
  if (!routePatternMatches(metadata.route, currentPath)) {
    throw new Error(
      `The ${name} capture was attempted outside its verified ${metadata.route} journey.`,
    );
  }
  await assertEnglishNativeControlPreconditions(cdp, name);
  // metadata.crop entries are either a bare selector string (pad 0, scale 1) or
  // a { selector, pad, scale } object; the probe only needs the selector text.
  const cropSelectors = (metadata.crop ?? []).map((entry) =>
    typeof entry === "string" ? entry : entry.selector,
  );
  const probeCapture = (scroll) => browserEvaluate(
    cdp,
    `(() => {
    const scope = ${JSON.stringify(metadata.scope)};
    const main = document.querySelector(".workspace-main");
    const sidebar = document.querySelector(".sidebar");
    const requestedSelector = ${JSON.stringify(metadata.target)};
    const candidates = [...document.querySelectorAll(requestedSelector)];
    const cropElements = ${JSON.stringify(cropSelectors)}
      .map((selector) => document.querySelector(selector)).filter(Boolean);
    const matches = candidates.filter((element) =>
      ${JSON.stringify(name === "admin-manager-assignments-desktop")}
        ? element.querySelector(".assignment-pilot strong")?.innerText.trim() === ${JSON.stringify(identity)}
        : ${JSON.stringify(
          metadata.scope === "row" ||
            metadata.target === "tbody tr" ||
            metadata.target === ".assignment-row"
            ? identity
            : "",
        )}
        ? element.innerText.includes(${JSON.stringify(identity)})
        : true);
    if (!main || !sidebar || matches.length !== 1
      || (scope === "safe" && cropElements.length !== ${JSON.stringify(metadata.crop?.length ?? 0)})) {
      const describe = (element, index) => {
        const rect = element.getBoundingClientRect();
        const style = getComputedStyle(element);
        const label = element.querySelector(".assignment-pilot strong")?.innerText.trim() ?? "";
        const rects = [...element.getClientRects()];
        const visible = rects.length > 0 && style.display !== "none" && style.visibility !== "hidden"
          && Number(style.opacity) > 0 && rect.right > 0 && rect.bottom > 0
          && rect.left < window.innerWidth && rect.top < window.innerHeight;
        return {
          index,
          identity: label === ${JSON.stringify(identity)} ? label : null,
          identityMatches: label.includes(${JSON.stringify(identity)}),
          visible,
          rect: { x: rect.x, y: rect.y, width: rect.width, height: rect.height,
            top: rect.top, right: rect.right, bottom: rect.bottom, left: rect.left },
          display: style.display,
          visibility: style.visibility,
          opacity: style.opacity,
          managers: label.includes(${JSON.stringify(identity)})
            ? [...element.querySelectorAll(".manager-tag")]
              .map((tag) => tag.childNodes[0]?.textContent?.trim() ?? "")
            : [],
        };
      };
      const assignmentRows = [...document.querySelectorAll(".assignment-row")];
      const assignmentSection = [...document.querySelectorAll(".admin-section")]
        .find((section) => section.querySelector(".section-band h2")?.innerText.trim() === "Manager assignments");
      const pagination = assignmentSection?.querySelector(".pager") ?? null;
      return {
        captureProbeFailure: {
          selector: requestedSelector,
          identity: ${JSON.stringify(identity ?? null)},
          candidateCount: candidates.length,
          identityMatchCount: matches.length,
          candidates: candidates.map(describe),
          assignmentRowCount: assignmentRows.length,
          mainPresent: Boolean(main),
          sidebarPresent: Boolean(sidebar),
          cropCount: cropElements.length,
          expectedCropCount: ${JSON.stringify(metadata.crop?.length ?? 0)},
          pageState: {
            pathname: location.pathname,
            heading: document.querySelector(".page-heading h1")?.innerText.trim() ?? null,
            assignmentHeading: assignmentSection?.querySelector(".section-band h2")?.innerText.trim() ?? null,
            assignmentRowsOnPage: assignmentRows.length,
            assignmentPagination: pagination?.innerText.trim() ?? null,
            assignmentPageControls: pagination ? [...pagination.querySelectorAll("button")]
              .map((button) => ({ label: button.getAttribute("aria-label"),
                text: button.innerText.trim(), disabled: button.disabled })) : [],
            loadingState: document.querySelector('.async-state[role="status"]')?.innerText.trim() ?? null,
            pageEnterAnimations: document.querySelector(".page-enter")?.getAnimations()
              .map((animation) => animation.playState) ?? [],
            bodyBusy: document.querySelector("[aria-busy='true']")?.className ?? null,
            visibleAlerts: [...document.querySelectorAll('[role="alert"]')]
              .filter((element) => element.getClientRects().length > 0)
              .map((element) => element.innerText.trim()),
            viewport: { width: window.innerWidth, height: window.innerHeight },
          },
        },
      };
    }
    const target = matches[0];
    const viewport = { width: window.innerWidth, height: window.innerHeight };
    if (${JSON.stringify(scroll)} && scope === "row") {
      target.scrollIntoView({ block: "center", inline: "nearest" });
    } else if (${JSON.stringify(scroll)} && (scope === "workspace" || scope === "application" || scope === "safe")) {
      const bounds = scope === "safe"
        ? cropElements.map((element) => element.getBoundingClientRect())
        : [target.getBoundingClientRect()];
      const before = {
        top: Math.min(...bounds.map((rect) => rect.top)),
        bottom: Math.max(...bounds.map((rect) => rect.bottom)),
      };
      const topbar = document.querySelector(".topbar");
      const headerBottom = topbar?.getBoundingClientRect().bottom ?? 0;
      if (before.bottom > viewport.height - 10) {
        window.scrollBy(0, before.bottom - (viewport.height - 10));
      } else if (before.top < headerBottom + 6) {
        window.scrollBy(0, before.top - headerBottom - 6);
      }
    }
    const workspaceBounds = main.getBoundingClientRect();
    const cropBounds = scope === "safe" ? cropElements.map((element) => element.getBoundingClientRect()) : [];
    const sidebarBounds = sidebar.getBoundingClientRect();
    const targetBounds = target.getBoundingClientRect();
    const targetStyle = getComputedStyle(target);
    let targetVisible = target.getClientRects().length > 0;
    for (let ancestor = target; ancestor; ancestor = ancestor.parentElement) {
      const style = getComputedStyle(ancestor);
      if (style.display === "none" || style.visibility === "hidden"
        || style.visibility === "collapse" || Number(style.opacity) <= 0) {
        targetVisible = false;
        break;
      }
    }
    targetVisible = targetVisible && targetBounds.right > 0 && targetBounds.bottom > 0
      && targetBounds.left < viewport.width && targetBounds.top < viewport.height;
    const regionBounds = scope === "safe" ? {
      left: Math.min(...cropBounds.map((rect) => rect.left)),
      top: Math.min(...cropBounds.map((rect) => rect.top)),
      right: Math.max(...cropBounds.map((rect) => rect.right)),
      bottom: Math.max(...cropBounds.map((rect) => rect.bottom)),
    } : workspaceBounds;
    const textClip = scope === "application"
      ? { left: 0, top: 0, right: viewport.width, bottom: viewport.height }
      : scope === "row"
        ? {
            left: targetBounds.left - 5,
            top: targetBounds.top - 5,
            right: targetBounds.right + 5,
            bottom: targetBounds.bottom + 5,
          }
        : scope === "safe"
          ? {
              left: regionBounds.left,
              top: regionBounds.top,
              right: regionBounds.right,
              bottom: regionBounds.bottom,
            }
          : {
              left: workspaceBounds.left,
              top: 0,
              right: Math.min(workspaceBounds.right, viewport.width),
              bottom: viewport.height,
            };
    // Workspace screenshots can contain teleported dialogs outside .workspace-main,
    // and safe screenshots can contain gap text between crop elements or teleported
    // overlays inside the written region. Inspect the entire document within the
    // same clip, including overlays, so the identity and privacy checks cover
    // everything the screenshot can show.
    const captureRoots = scope === "row" ? [target] : [document.body];
    const collect = ${collectVisibleCaptureText.toString()};
    const visibleText = collect(document, captureRoots, textClip);
    return {
      scope,
      text: visibleText,
      sessionUsername: sidebar.querySelector(".account-copy strong")?.innerText.trim() ?? "",
      visibleAccountNames: [...sidebar.querySelectorAll(".account-copy strong")]
        .map((element) => element.innerText.trim()),
      listedUsernames: scope === "application" && location.pathname === "/users"
        ? [...document.querySelectorAll(".admin-section .data-table tbody tr td:first-child .table-primary")]
          .map((element) => element.innerText.trim())
        : [],
      assignmentUsernames: scope === "application" && location.pathname === "/users"
        ? [
            ...[...document.querySelectorAll(".manager-tag")].map((element) => element.innerText.trim()),
            ...[...document.querySelectorAll(".assign-control option")]
              .map((element) => element.innerText.trim()).filter((value) => value !== "Add manager"),
          ]
        : [],
      workspace: {
        left: regionBounds.left,
        top: regionBounds.top,
        right: regionBounds.right,
        bottom: regionBounds.bottom,
      },
      sidebar: { right: sidebarBounds.right },
      target: {
        left: targetBounds.left,
        top: targetBounds.top,
        width: targetBounds.width,
        height: targetBounds.height,
      },
      captureTargetDiagnostics: ${JSON.stringify(name === "admin-manager-assignments-desktop")}
        ? {
            selector: requestedSelector,
            candidateCount: candidates.length,
            identityMatchCount: matches.length,
            requestedIdentity: ${JSON.stringify(identity)},
            matchedIdentity: target.querySelector(".assignment-pilot strong")?.innerText.trim() ?? null,
            exactIdentityMatch: target.querySelector(".assignment-pilot strong")?.innerText.trim()
              === ${JSON.stringify(identity)},
            visible: targetVisible,
            display: targetStyle.display,
            visibility: targetStyle.visibility,
            opacity: targetStyle.opacity,
            rect: {
              x: targetBounds.x,
              y: targetBounds.y,
              width: targetBounds.width,
              height: targetBounds.height,
              top: targetBounds.top,
              right: targetBounds.right,
              bottom: targetBounds.bottom,
              left: targetBounds.left,
            },
            pageState: {
              pathname: location.pathname,
              heading: document.querySelector(".page-heading h1")?.innerText.trim() ?? null,
              assignmentHeading: document.querySelector(".admin-section:nth-of-type(2) .section-band h2")
                ?.innerText.trim() ?? null,
              assignmentRowsOnPage: document.querySelectorAll(".assignment-row").length,
              assignmentPagination: document.querySelector(".admin-section:nth-of-type(2) .pager")
                ?.innerText.trim() ?? null,
              loadingState: document.querySelector('.async-state[role="status"]')?.innerText.trim() ?? null,
              pageEnterAnimations: document.querySelector(".page-enter")?.getAnimations()
                .map((animation) => animation.playState) ?? [],
              assignedManagers: [...target.querySelectorAll(".assigned-managers .manager-tag")]
                .map((tag) => tag.childNodes[0]?.textContent?.trim() ?? ""),
              selectedManager: target.querySelector(".assign-control select")
                ?.selectedOptions[0]?.innerText.trim() ?? null,
              visibleAlerts: [...document.querySelectorAll('[role="alert"]')]
                .filter((element) => element.getClientRects().length > 0)
                .map((element) => element.innerText.trim()),
            },
          }
        : null,
      viewport,
      scroll: { x: window.scrollX, y: window.scrollY },
      hasAccountChrome: Boolean(main.querySelector(".sidebar, .sidebar-footer, .account-copy, .account-avatar")),
    };
  })()`,
  );
  if (namedControl) {
    await probeCapture(true);
    await browserEvaluate(
      cdp,
      "new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(() => resolve(true))))",
    );
  }
  const probe = await probeCapture(!namedControl);
  if (probe?.captureProbeFailure) {
    throw new Error(
      `The ${name} screenshot target was missing or ambiguous: ${JSON.stringify(
        probe.captureProbeFailure,
      )}.`,
    );
  }
  if (!probe)
    throw new Error(
      `The ${name} screenshot target was missing or ambiguous; browser probe unavailable.`,
    );
  if (probe.captureTargetDiagnostics) {
    const target = probe.captureTargetDiagnostics;
    if (
      target.identityMatchCount !== 1 ||
      !target.exactIdentityMatch ||
      !target.visible ||
      target.rect.width <= 0 ||
      target.rect.height <= 0
    ) {
      throw new Error(
        `The ${name} screenshot target was not one visible exact-identity row: ${JSON.stringify(
          target,
        )}.`,
      );
    }
    report?.(`Capture probe ${name}: ${JSON.stringify(target)}`);
  }
  if (metadata.documentRegionCapture) {
    await captureDocumentRegions(cdp, captureDir, name, metadata, {
      identity,
      forbiddenCredentials,
      forbiddenIdentities,
      signal,
    });
    return;
  }
  if (probe.hasAccountChrome && metadata.scope !== "application") {
    throw new Error(`The ${name} screenshot region included account chrome.`);
  }
  if (metadata.scope === "application") {
    assertSyntheticApplicationAccounts(name, probe, syntheticUsernames, {
      completeUserList: metadata.route === "/users",
      expectedSessionUsername: sessionUsername,
      bootstrapUsername,
    });
  }
  const geometry = captureGeometry(probe);
  assertSafeCaptureText(
    name,
    probe.text,
    identity,
    forbiddenCredentials,
    forbiddenIdentities,
  );
  await mkdir(captureDir, { recursive: true });
  const annotationId = "flightlog-guide-highlight";
  const installAnnotation = `(() => {
    const add = ${addCaptureHighlight.toString()};
    add(document, ${JSON.stringify(geometry)}, ${JSON.stringify(annotationId)});
    return true;
  })()`;
  if (
    !metadata.scrollablePanelCapture &&
    !(await browserEvaluate(cdp, installAnnotation))
  ) {
    throw new Error(`The ${name} task highlight could not be added.`);
  }
  try {
    if (metadata.scrollablePanelCapture) {
      await captureScrollablePanel(cdp, captureDir, name, signal);
      return;
    }
    if (namedControl) {
      const viewportExpectedCount =
        namedControl.viewportExpectedCount ?? namedControl.expectedCount;
      await assertVisibleEnabledNamedControlCount(
        cdp,
        namedControl.name,
        viewportExpectedCount,
        `${namedControl.label} in the page viewport`,
      );
      report?.(
        `${name}: ${viewportExpectedCount} visible, enabled ${namedControl.label} in the page viewport: PASS`,
      );
      await assertVisibleEnabledNamedControlCount(
        cdp,
        namedControl.name,
        namedControl.expectedCount,
        `${namedControl.label} in the screenshot capture region`,
        { captureClip: geometry.clip },
      );
      report?.(
        `${name}: ${namedControl.expectedCount} visible, enabled ${namedControl.label} in the screenshot capture region: PASS`,
      );
    }
    const screenshotParams = metadata.viewportClip
      ? {
          format: "png",
          fromSurface: true,
          captureBeyondViewport: false,
          clip: { ...geometry.clip, scale: 1 },
        }
      : {
          format: "png",
          fromSurface: true,
          captureBeyondViewport: true,
          clip: {
            ...geometry.clip,
            x: geometry.clip.x + probe.scroll.x,
            y: geometry.clip.y + probe.scroll.y,
            scale: 1,
          },
        };
    const { data } = await cdp.send("Page.captureScreenshot", screenshotParams);
    if (!data) throw new Error("Chrome did not return a guide screenshot.");
    await writeFile(
      path.join(captureDir, `${name}.png`),
      Buffer.from(data, "base64"),
      { flag: "wx" },
    );
  } finally {
    await browserEvaluate(
      cdp,
      `document.getElementById(${JSON.stringify(annotationId)})?.remove(); true`,
    );
  }
}

async function captureTicketEvidence(cdp, evidenceDir, baseName) {
  if (!evidenceDir) return null;
  const viewport = await browserEvaluate(
    cdp,
    "({ width: window.innerWidth, height: window.innerHeight })",
  );
  const filename = `${baseName}-${viewport.width}x${viewport.height}.png`;
  const destination = path.resolve(evidenceDir, filename);
  await mkdir(path.dirname(destination), { recursive: true });
  const { data } = await cdp.send("Page.captureScreenshot", {
    format: "png",
    fromSurface: true,
    captureBeyondViewport: false,
  });
  if (!data)
    throw new Error("Chrome did not return a browser evidence screenshot.");
  await writeFile(destination, Buffer.from(data, "base64"), { flag: "w" });
  return { filename, viewport };
}

// Shared by every fixed-dialog (.modal-panel) guide capture across ADMIN and
// PILOT scenarios: waits out the page-entry animation, cancels its completed
// fill transform (completed-animation-fixed-dialog-captures), then checks
// each required control against both viewport bounds and scrollable-ancestor
// clipping (scrollable-ancestor-capture-clipping), including the submit
// control's enabled state (disabled-control-actionability).
async function prepareModalCapture(cdp, signal, name, selectors) {
  await waitForBrowser(
    cdp,
    `(() => {
    const page = document.querySelector(".page-enter");
    return !page || page.getAnimations().every((animation) => animation.playState === "finished");
  })()`,
    signal,
    `The ${name} page-entry animation did not finish before its fixed-dialog capture.`,
  );
  const bounds = await browserEvaluate(
    cdp,
    `(() => {
    const page = document.querySelector(".page-enter");
    page?.getAnimations().forEach((animation) => {
      if (animation.playState === "finished") animation.cancel();
    });
    const panel = document.querySelector(".modal-panel");
    if (!panel) return { panel: null, fields: [] };
    document.activeElement?.blur();
    const originalScroll = { x: scrollX, y: scrollY };
    const inspect = ${inspectCaptureElementVisibility.toString()};
    const viewport = { width: innerWidth, height: innerHeight };
    const fields = [];
    for (const selector of ${JSON.stringify(selectors)}) {
      const element = document.querySelector(selector);
      if (element) element.scrollIntoView({ block: "center", inline: "nearest" });
      const visibility = inspect(element, viewport);
      fields.push({
        selector,
        present: Boolean(element),
        label: element?.tagName === "BUTTON" ? element.innerText.trim()
          : element?.value ?? element?.textContent?.trim() ?? null,
        disabled: Boolean(element?.disabled),
        ...visibility,
      });
    }
    panel.scrollTop = 0;
    window.scrollTo(originalScroll.x, originalScroll.y);
    const rect = panel.getBoundingClientRect();
    return {
      panel: { left: rect.left, top: rect.top, right: rect.right, bottom: rect.bottom },
      fields,
      viewport,
    };
  })()`,
  );
  const expectedSubmit =
    name === "pilot-model-create-form" || name === "admin-model-create-form"
      ? "Save model"
      : name === "pilot-flight-create-form" ||
          name === "admin-flight-create-form"
        ? "Save flight"
        : name === "pilot-battery-create-form"
          ? "Save battery"
          : null;
  const inBounds =
    bounds?.panel &&
    bounds.panel.left >= 0 &&
    bounds.panel.top >= 0 &&
    bounds.panel.right <= bounds.viewport.width &&
    bounds.panel.bottom <= bounds.viewport.height &&
    bounds.fields.length === selectors.length &&
    bounds.fields.every(({ present, visible }) => present && visible) &&
    (!expectedSubmit ||
      bounds.fields.some(
        ({ selector, visible, disabled, label }) =>
          selector.includes('button[type="submit"]') &&
          visible &&
          !disabled &&
          label.includes(expectedSubmit),
      ));
  if (!inBounds) {
    throw new Error(
      `The ${name} completed-animation fixed-dialog controls were missing, outside the viewport, clipped by a scrollable ancestor, or not enabled: ${JSON.stringify(
        bounds,
      )}.`,
    );
  }
}

async function runRealScenarios(
  browser,
  config,
  signal,
  report,
  captureDir,
  evidenceDir,
) {
  const { cdp, issues, apiEvents } = browser;
  const geolocationGuard = `(() => {
    const key = "flightlog.browser-check.geolocation-call-count";
    try { window.__flightlogGeolocationCalls = Number(sessionStorage.getItem(key) || "0"); }
    catch { window.__flightlogGeolocationCalls = 0; }
    const location = navigator.geolocation;
    if (!location || location.__flightlogBrowserCheckGuard) return;
    try {
      Object.defineProperty(location, "__flightlogBrowserCheckGuard", { value: true });
      for (const method of ["getCurrentPosition", "watchPosition"]) {
        Object.defineProperty(location, method, {
          configurable: true,
          value() {
            window.__flightlogGeolocationCalls += 1;
            try { sessionStorage.setItem(key, String(window.__flightlogGeolocationCalls)); } catch {}
            return undefined;
          },
        });
      }
    } catch {}
  })()`;
  await cdp.send("Page.addScriptToEvaluateOnNewDocument", {
    source: geolocationGuard,
  });
  await browserEvaluate(cdp, geolocationGuard);
  await verifyCssVisibilityRegression(cdp);
  report("CSS visibility regression: PASS");
  let activeScenario = "synthetic setup";
  const captureRequests = new Map();
  const captureSetup = async (name, identity, context) => {
    const metadata = CAPTURE_BY_NAME.get(name);
    if (!metadata)
      throw new Error(
        `The synthetic setup capture "${name}" is not in the deterministic inventory.`,
      );
    return captureGuideState(cdp, captureDir, name, {
      identity,
      ...createCapturePrivacyArguments(
        metadata.scope,
        context.admin.username,
        context.forbiddenCaptureText,
        name,
      ),
      syntheticUsernames: context.syntheticUsernames,
      bootstrapUsername: context.admin.username,
      sessionUsername: context.admin.username,
      report,
      signal,
    });
  };
  let setup;
  try {
    setup = await createSyntheticSetup(config, browser, signal, captureSetup);
  } catch (error) {
    for (const role of ["ADMIN", "PILOT", "VIEWER"])
      report(`${role}: NOT RUN (setup failed)`);
    if (evidenceDir) {
      const location = await browserEvaluate(
        cdp,
        "({ origin: location.origin, pathname: location.pathname })",
      ).catch(() => null);
      const visibleState = await browserEvaluate(
        cdp,
        `(() => ({
        query: Object.fromEntries(new URLSearchParams(location.search)),
        heading: document.querySelector(".page-heading h1")?.innerText.trim() ?? "",
        rowCount: document.querySelectorAll(".data-table tbody tr").length,
        pager: [...document.querySelectorAll('.pager button')].map((button) => ({
          label: button.getAttribute("aria-label"),
          disabled: button.disabled,
          rect: (() => { const r = button.getBoundingClientRect(); return { left: r.left, top: r.top, right: r.right, bottom: r.bottom }; })(),
        })),
        visibleRows: [...document.querySelectorAll(".data-table tbody tr")].slice(0, 3)
          .map((row) => row.innerText.trim().slice(0, 160)),
      }))()`,
      ).catch(() => null);
      const recentApiEvents = apiEvents.slice(-40).map((event) => ({
        type: event.type,
        sequence: event.sequence,
        startedAtSequence: event.startedAtSequence,
        requestId: event.requestId ?? null,
        pathname: event.pathname,
        method: event.method,
        url: event.url ?? null,
        initiator: event.initiator ?? null,
        status: event.status ?? null,
        errorText: event.errorText ?? null,
        canceled: event.canceled ?? null,
        blockedReason: event.blockedReason ?? null,
        flightRequestSummary: event.flightRequestSummary ?? null,
        filteredFlightPageSummary: event.filteredFlightPageSummary ?? null,
        filteredFlightPageSummaryUnavailable:
          event.filteredFlightPageSummaryUnavailable ?? false,
        pilotPageSummary: event.pilotPageSummary ?? null,
      }));
      await mkdir(evidenceDir, { recursive: true });
      await writeFile(
        path.resolve(
          evidenceDir,
          "feature-t7-flight-editor-browser-failure.json",
        ),
        JSON.stringify(
          {
            stage: "synthetic browser setup",
            error:
              error instanceof Error
                ? error.message
                : "Unexpected browser setup failure.",
            location,
            visibleState,
            viewport: await browserEvaluate(
              cdp,
              "({ width: innerWidth, height: innerHeight, deviceScaleFactor: devicePixelRatio })",
            ).catch(() => null),
            pageConsoleAndRequestErrors: [...issues],
            pageConsoleErrors: browser.pageConsoleErrors,
            recentApiEvents,
          },
          null,
          2,
        ),
        "utf8",
      );
      const screenshot = await cdp
        .send("Page.captureScreenshot", {
          format: "png",
          fromSurface: true,
          captureBeyondViewport: false,
        })
        .catch(() => null);
      if (screenshot?.data) {
        await writeFile(
          path.resolve(
            evidenceDir,
            "feature-t7-flight-editor-browser-failure.png",
          ),
          Buffer.from(screenshot.data, "base64"),
        );
      }
    }
    throw error;
  }
  const failures = [];
  const featureEvidence = [];
  const scenarioFailures = [];
  const flightExportEvidence = {
    roleRuns: [],
    pendingNavigation: null,
    errorState: null,
  };
  const flightImportEvidence = {
    formatRoundTrips: [],
    pilotUpdate: null,
    pilotForeignDenial: null,
    viewerVisibility: null,
    keyboardCancel: null,
    failureHandling: null,
    sourceFiles: [],
  };
  const flightReplaceEvidence = {
    syntheticSetup: null,
    pilotPreview: null,
    keyboardCancel: null,
    foreignPilotDenial: null,
    adminReplacement: null,
    jsonRoundTrip: null,
  };
  const airfieldMapEvidence = {
    screenshots: [],
    adminCreateAndEdit: null,
    airfieldCommentPreservation: null,
    directCreateRejections: [],
    keyboardCancel: [],
    mobileTouch: null,
    roleReads: [],
    syntheticRoleTileResponses: [],
    syntheticTileResponses: [],
    tilePrivacy: null,
    tilePolicyFailure: null,
    tileFixtureFailures: [],
    tileFixtureFailureCount: 0,
    geolocationCalls: null,
  };
  browser.recordSyntheticTileFixtureFailure =
    createSyntheticTileFixtureFailureRecorder({
      browser,
      evidenceDir,
      report,
      signal,
      readGeolocation: () =>
        browserEvaluate(
          cdp,
          'Number(window.__flightlogGeolocationCalls ?? sessionStorage.getItem("flightlog.browser-check.geolocation-call-count") ?? 0)',
        ),
      onEvidence: (evidence) => {
        if (!evidence) return;
        airfieldMapEvidence.tileFixtureFailureCount += 1;
        if (
          airfieldMapEvidence.tileFixtureFailures.length <
          TILE_FAILURE_EVIDENCE_LIMIT
        )
          airfieldMapEvidence.tileFixtureFailures.push(evidence);
      },
    });
  const resourceDialogEvidence = {
    fixtures: null,
    viewport: {
      desktop: { width: 1280, height: 900 },
      narrow: { width: 390, height: 844 },
      short: { width: 640, height: 360 },
      reflow: { width: 320, height: 844 },
    },
    resourceForms: [],
    keyboardAndActions: null,
    batteryMetadata: null,
    detailDialogs: [],
    nestedMapPicker: [],
  };
  const flightImportFiles = new Map();
  const featureScenarioNames = new Set([
    "flight-editor-permission-and-refresh",
    "flight-editor-pending-navigation",
    "flight-editor-keyboard-cancel",
    "flight-correction-revocation",
    "compatibility-browser-journey",
    "backup-replace-ui",
    "backup-replace-two-isolated-instances",
    "flight-export-admin-saved-files",
    "flight-export-pilot-saved-files",
    "flight-export-viewer-saved-files",
    "flight-export-pending-navigation",
    "flight-export-error-state",
    "flight-import-admin-roundtrip",
    "flight-import-pilot-authorization",
    "flight-replace-scoped-ui",
    "flight-import-viewer-visibility",
    "airfield-map-complete-overview",
    "airfield-map-detail-and-permissions",
    "airfield-share-keyboard-grant-cancel-revoke",
    "airfield-picker-apply-and-create",
    "airfield-picker-keyboard-cancel",
    "airfield-map-pan-touch-and-overlap",
    "airfield-map-tile-errors-and-privacy",
    "edit and delete account",
  ]);
  const scenario = async (role, name, run) => {
    checkAborted(signal);
    issues.length = 0;
    const scenarioStartSequence = browser.apiEventSequence;
    const scenarioConsoleStart = browser.pageConsoleErrors.length;
    const previousScenario = activeScenario;
    activeScenario = `${role}: ${name}`;
    try {
      await run();
      if (issues.length)
        throw new Error(
          `Dependent request or page error: ${issues.join("; ")}.`,
        );
      if (featureScenarioNames.has(name)) {
        const evidence = featureEvidence.findLast((item) => item.name === name);
        if (evidence) evidence.passed = true;
      }
      report(`${role}: ${name}: PASS`);
    } catch (error) {
      const message =
        error instanceof Error
          ? error.message
          : "Unexpected browser assertion failure.";
      if (featureScenarioNames.has(name)) {
        const evidence = featureEvidence.findLast((item) => item.name === name);
        if (evidence) {
          evidence.passed = false;
          evidence.error = message;
        } else {
          featureEvidence.push({ name, passed: false, error: message });
        }
      }
      let uiFailure = "";
      try {
        uiFailure = await browserEvaluate(
          cdp,
          `document.querySelector('[role="alert"], .form-error, .inline-error')?.innerText.trim() ?? ""`,
        );
      } catch {
        uiFailure = "";
      }
      const visibleState = await browserEvaluate(
        cdp,
        `(() => ({
        pathname: location.pathname,
        query: Object.fromEntries(new URLSearchParams(location.search)),
        title: document.querySelector(".page-heading h1")?.innerText.trim() ?? "",
        detail: document.querySelector(".detail-grid")?.innerText.trim() ?? "",
        controls: [
          ".page-heading button.button-primary",
          "#model-pilot",
          "#edit-flight-event",
          ".edit-panel button",
          ".edit-panel .section-band button",
          "tbody tr:first-child a.table-link",
        ].map((selector) => ({
          selector,
          matches: [...document.querySelectorAll(selector)].map((element) => {
            const style = getComputedStyle(element);
            const rect = element.getBoundingClientRect();
            return {
              text: element.innerText.trim().slice(0, 100),
              disabled: Boolean(element.disabled),
              clientRects: element.getClientRects().length,
              display: style.display,
              visibility: style.visibility,
              opacity: style.opacity,
              rect: { left: rect.left, top: rect.top, right: rect.right, bottom: rect.bottom },
            };
          }),
        })),
        visibleText: (document.body?.innerText ?? "").slice(-2400),
      }))()`,
      ).catch(() => null);
      const requestFailure = issues.length
        ? `; requests/page errors: ${issues.join("; ")}`
        : "";
      const visibleFailure = uiFailure ? `; visible UI: ${uiFailure}` : "";
      report(
        `${role}: ${name}: FAIL — ${message}${requestFailure}${visibleFailure}`,
      );
      scenarioFailures.push({
        role,
        name,
        error: message,
        startedAfterSequence: scenarioStartSequence,
        pathname: await browserEvaluate(cdp, "location.pathname").catch(
          () => null,
        ),
        visibleState,
        visibleError: uiFailure || null,
        pageConsoleAndRequestErrors: [...issues],
        pageConsoleErrors: browser.pageConsoleErrors.slice(
          scenarioConsoleStart,
        ),
        recentApiEvents: apiEvents
          .filter((event) => event.startedAtSequence > scenarioStartSequence)
          .map((event) => ({
            type: event.type,
            sequence: event.sequence,
            startedAtSequence: event.startedAtSequence,
            requestId: event.requestId ?? null,
            pathname: event.pathname,
            method: event.method,
            url: event.url ?? null,
            initiator: event.initiator ?? null,
            status: event.status ?? null,
            responseReceived: event.responseReceived ?? null,
            errorText: event.errorText ?? null,
            canceled: event.canceled ?? null,
            blockedReason: event.blockedReason ?? null,
            flightRequestSummary: event.flightRequestSummary ?? null,
            filteredFlightPageSummary:
              event.filteredFlightPageSummary ?? null,
            filteredFlightPageSummaryUnavailable:
              event.filteredFlightPageSummaryUnavailable ?? false,
            pilotPageSummary: event.pilotPageSummary ?? null,
            pilotDetailSummary: event.pilotDetailSummary ?? null,
            pilotDetailSummaryUnavailable:
              event.pilotDetailSummaryUnavailable ?? false,
          })),
      });
      failures.push(`${role}: ${name}`);
    } finally {
      activeScenario = previousScenario;
    }
  };
  const capture = (name, identity, { namedControl } = {}) => {
    const metadata = CAPTURE_BY_NAME.get(name);
    const firstScenario = captureRequests.get(name);
    if (firstScenario) {
      throw new Error(
        `The ${name} guide screenshot was requested more than once; first during ${
          firstScenario
        }, again during ${activeScenario}.`,
      );
    }
    captureRequests.set(name, activeScenario);
    const roleAccount = setup[metadata.role.toLowerCase()];
    const privacyArguments = createCapturePrivacyArguments(
      metadata.scope,
      setup.admin.username,
      setup.forbiddenCaptureText,
      name,
    );
    return captureGuideState(cdp, captureDir, name, {
      identity,
      ...privacyArguments,
      syntheticUsernames: [
        setup.admin.username,
        setup.pilot.username,
        setup.viewer.username,
        setup.guideAdmin.username,
      ],
      bootstrapUsername: setup.admin.username,
      sessionUsername: roleAccount.username,
      namedControl,
      report,
      signal,
    });
  };
  const waitHeading = (title) =>
    waitForElementTextIncludes(
      cdp,
      ".page-heading h1",
      title,
      signal,
      `${title} page heading`,
    );
  const completedApiRead = (
    start,
    { pathname, pilotId = null, modelId = null },
  ) =>
    apiEvents
      .slice(start)
      .some(
        (event) =>
          event.type === "response" &&
          event.method === "GET" &&
          event.pathname === pathname &&
          event.pilotId === pilotId &&
          event.modelId === modelId &&
          event.status === 200,
      );
  const waitForApiReads = async (start, reads, description) => {
    const deadline = Date.now() + STARTUP_TIMEOUT_MS;
    while (
      Date.now() < deadline &&
      reads.some((read) => !completedApiRead(start, read))
    ) {
      await delay(100, signal);
    }
    const missing = reads.find((read) => !completedApiRead(start, read));
    if (missing)
      throw new Error(
        `${description} did not complete ${missing.pathname} successfully.`,
      );
  };
  const assertRoleOptions = async (selector) => {
    const values = await browserEvaluate(
      cdp,
      `(() => {
      const select = document.querySelector(${JSON.stringify(selector)});
      return select ? [...select.options].map((option) => option.text.trim()) : null;
    })()`,
    );
    if (
      !values ||
      JSON.stringify(values) !== JSON.stringify(["ADMIN", "PILOT", "VIEWER"])
    ) {
      throw new Error(
        "The account-role selector did not offer exactly ADMIN, PILOT, and VIEWER.",
      );
    }
  };
  const detailPath = (kind, id) => `${FRONTEND_URL}/${kind}/${id}`;
  const assertDetailHistory = async (expected) => {
    await waitForElementTextIncludes(
      cdp,
      ".detail-lower-grid",
      "Comments",
      signal,
      "record comments panel",
    );
    await waitForElementTextIncludes(
      cdp,
      ".detail-lower-grid",
      "Audit history",
      signal,
      "record audit history",
    );
    if (expected.includes("flights")) {
      await waitForElementTextIncludes(
        cdp,
        ".workspace-content",
        "Recorded flights",
        signal,
        "related flight history",
      );
    }
    if (expected.includes("maintenance")) {
      await waitForElementTextIncludes(
        cdp,
        ".workspace-content",
        "Maintenance history",
        signal,
        "maintenance history",
      );
    }
    if (expected.includes("charges")) {
      await waitForElementTextIncludes(
        cdp,
        ".workspace-content",
        "Charge history",
        signal,
        "charge history",
      );
    }
  };
  const assertAuditEntries = async () => {
    const count = await browserEvaluate(
      cdp,
      `document.querySelectorAll(".detail-lower-grid > .detail-section:last-child .activity-item").length`,
    );
    if (!Number.isInteger(count) || count < 1)
      throw new Error(
        "The synthetic record did not show its audit history entry.",
      );
  };
  const assertRelatedFlight = async (flightId, identity, label) => {
    const route = `/flights/${flightId}`;
    await waitForBrowser(
      cdp,
      `(() => [...document.querySelectorAll(".related-list .related-row")]
      .filter((row) => new URL(row.href, location.href).pathname === ${JSON.stringify(route)}
        && row.innerText.includes(${JSON.stringify(identity)})).length === 1)()`,
      signal,
      `The completed ${label} history did not show the expected synthetic flight and ${identity}.`,
    );
  };
  const assertViewerReadOnly = async () => {
    for (const [selector, label] of [
      [".edit-panel", "record edit panel"],
      ["#model-status-quick", "model status control"],
      [".manager-assignment", "manager control"],
      [".retire-row", "battery retirement control"],
      [".maintenance-form", "maintenance form"],
      ["#correct-date", "maintenance correction control"],
    ])
      await assertAbsent(cdp, selector, label);
    for (const text of [
      "Edit details",
      "Change status",
      "Add entry",
      "Record maintenance",
      "Record charge",
      "Correct",
    ]) {
      await assertTextAbsent(cdp, text, `${text} management control`);
    }
  };
  const verifyAirfieldMaps = async (role) => {
    const tileFixture = await startSyntheticTileFixture(cdp, browser);
    try {
      const name = setup.guideAirfieldName;
      const id = setup.guideAirfieldId;
      const overviewReadStart = apiEvents.length;
      await visit(cdp, `${FRONTEND_URL}/airfields?view=map`, signal);
      await waitHeading("Airfields");
      await waitForApiReads(
        overviewReadStart,
        [{ pathname: "/api/airfields" }],
        `${role} airfield overview`,
      );
      await waitForBrowser(
        cdp,
        'document.querySelector(".airfield-overview .map-state")?.innerText === "Map imagery loaded."',
        signal,
        `${role} airfield overview tiles did not load.`,
      );
      const overview = await browserEvaluate(
        cdp,
        `(() => {
        const marker = document.querySelector(${JSON.stringify(`.airfield-overview button.map-marker[aria-label*="record ${id}"]`)});
        const attribution = document.querySelector(".airfield-overview .map-attribution");
        return {
          marker: marker?.getAttribute("aria-label") ?? "",
          attribution: attribution?.href ?? "",
          locations: document.querySelectorAll(".airfield-map-locations li").length,
          createControl: Boolean(document.querySelector(".page-heading button.button-primary")),
          listControl: [...document.querySelectorAll(".airfield-view-controls button")]
            .some((button) => button.innerText.trim() === "List"),
        };
      })()`,
      );
      if (
        !overview.marker.includes(name) ||
        !overview.marker.includes(`record ${id}`) ||
        overview.attribution !== "https://www.openstreetmap.org/copyright" ||
        overview.createControl !== (role === "PILOT") ||
        !overview.listControl
      ) {
        throw new Error(
          `${role} did not receive the expected correctly attributed airfield overview and create permission.`,
        );
      }
      const zoomStart = browser.apiEventSequence;
      await clickWithBrowserInput(
        cdp,
        '.airfield-overview button[aria-label="Zoom in"]',
        signal,
      );
      await waitForBrowser(
        cdp,
        'document.querySelector(".airfield-overview .map-state")?.innerText === "Map imagery loaded."',
        signal,
        `${role} overview zoom tiles did not settle.`,
      );
      await waitForNoNewApiRequests(
        browser,
        zoomStart,
        signal,
        `${role} overview zoom started an airfield API request.`,
      );
      await clickWithBrowserInput(
        cdp,
        `.airfield-map-locations a[href^=${JSON.stringify(`/airfields/${id}`)}]`,
        signal,
      );
      await waitForBrowser(
        cdp,
        `location.pathname === ${JSON.stringify(`/airfields/${id}`)}`,
        signal,
        `${role} could not open the airfield from the overview marker.`,
      );
      await waitHeading(name);
      await waitForBrowser(
        cdp,
        'document.querySelector(".airfield-detail-map .map-state")?.innerText === "Map imagery loaded."',
        signal,
        `${role} airfield detail map tiles did not load.`,
      );
      await assertDetailHistory(["flights"]);
      const detail = await browserEvaluate(
        cdp,
        `(() => ({
        marker: document.querySelector(".airfield-detail-map .map-marker-static")?.getAttribute("aria-label") ?? "",
        point: (() => {
          const label = document.querySelector(".airfield-detail-map .map-marker-static")?.getAttribute("aria-label") ?? "";
          const point = / at (-?[\\d.]+), (-?[\\d.]+)$/u.exec(label);
          return point ? { latitude: Number(point[1]), longitude: Number(point[2]) } : null;
        })(),
        exactFields: [...document.querySelectorAll(".detail-grid .detail-cell")].map((cell) => ({
          label: cell.querySelector("span")?.textContent?.trim() ?? "",
          value: cell.querySelector("strong")?.innerText.trim() ?? "",
        })),
        attribution: document.querySelector(".airfield-detail-map .map-attribution")?.href ?? "",
        interactiveMarkers: document.querySelectorAll(".airfield-detail-map button.map-marker").length,
        editControl: [...document.querySelectorAll("button")].some((button) => button.innerText.trim() === "Edit details"),
      }))()`,
      );
      if (
        detail.point?.latitude !== setup.guideAirfieldCoordinates.latitude ||
        detail.point?.longitude !== setup.guideAirfieldCoordinates.longitude ||
        !detail.exactFields.some(
          (field) =>
            field.label === "Latitude" &&
            Number(field.value) === setup.guideAirfieldCoordinates.latitude,
        ) ||
        !detail.exactFields.some(
          (field) =>
            field.label === "Longitude" &&
            Number(field.value) === setup.guideAirfieldCoordinates.longitude,
        ) ||
        detail.attribution !== "https://www.openstreetmap.org/copyright" ||
        detail.interactiveMarkers ||
        detail.editControl
      ) {
        throw new Error(
          `${role} airfield detail did not preserve the read-only numeric map contract: ${JSON.stringify(detail)}; expected ${JSON.stringify({ latitude: setup.guideAirfieldCoordinates.latitude, longitude: setup.guideAirfieldCoordinates.longitude })}.`,
        );
      }
      const detailZoomStart = browser.apiEventSequence;
      await clickWithBrowserInput(
        cdp,
        '.airfield-detail-map button[aria-label="Zoom in"]',
        signal,
      );
      await waitForBrowser(
        cdp,
        'document.querySelector(".airfield-detail-map .map-state")?.innerText === "Map imagery loaded."',
        signal,
        `${role} detail zoom tiles did not settle.`,
      );
      await waitForNoNewApiRequests(
        browser,
        detailZoomStart,
        signal,
        `${role} detail zoom started an airfield API request.`,
      );
      if (
        apiEvents.some(
          (event) =>
            event.type === "request" &&
            event.sequence > overviewReadStart &&
            ["POST", "PUT", "DELETE", "PATCH"].includes(event.method) &&
            /^\/api\/airfields(?:\/|$)/u.test(event.pathname),
        )
      ) {
        throw new Error(
          `${role} map navigation or zoom introduced an airfield mutation.`,
        );
      }
      await clickText(cdp, "Back to airfields");
      await waitForBrowser(
        cdp,
        `location.pathname === "/airfields"
        && new URLSearchParams(location.search).get("view") === "map"`,
        signal,
        `${role} returning from airfield detail lost map-view route context.`,
      );
      await waitForBrowser(
        cdp,
        'document.querySelector(".airfield-overview .map-state")?.innerText === "Map imagery loaded."',
        signal,
        `${role} returning from detail did not restore the map overview.`,
      );
      const listSwitchStart = browser.apiEventSequence;
      await clickText(cdp, "List", {
        selector: "button",
        within: ".airfield-view-controls",
      });
      await waitForBrowser(
        cdp,
        'new URLSearchParams(location.search).get("view") !== "map"',
        signal,
        `${role} could not return to the paginated list view.`,
      );
      await waitForVisible(
        cdp,
        ".data-table",
        `${role} paginated airfield list`,
        signal,
      );
      await waitForNoNewApiRequests(
        browser,
        listSwitchStart,
        signal,
        `${role} map/list view controls started an airfield API request.`,
      );
      const directCreateName = `Feature-T9 denied airfield ${role} ${randomBytes(6).toString("hex")}`;
      const directCreateStart = browser.apiEventSequence;
      const directCreateResult = await browserEvaluate(
        cdp,
        `(async () => {
        const session = JSON.parse(localStorage.getItem("flightlog.session") ?? "null");
        if (typeof session?.token !== "string" || !session.token) {
          throw new Error("The authenticated role session was unavailable.");
        }
        const headers = { Accept: "application/json", Authorization: \`Bearer \${session.token}\` };
        const readAllAirfields = async () => {
          const records = [];
          let page = 0;
          let totalPages = 1;
          do {
            const response = await fetch(\`/api/airfields?page=\${page}&size=100\`, { headers });
            if (!response.ok) throw new Error(\`The direct airfield verification GET returned \${response.status}.\`);
            const result = await response.json();
            if (!Array.isArray(result.content) || !Number.isInteger(result.totalPages)) {
              throw new Error("The direct airfield verification GET returned an invalid page.");
            }
            records.push(...result.content);
            totalPages = result.totalPages;
            page += 1;
          } while (page < totalPages);
          return records;
        };
        const before = await readAllAirfields();
        const beforeMatches = before.filter((record) => record.name === ${JSON.stringify(directCreateName)}).length;
        const response = await fetch("/api/airfields", {
          method: "POST",
          headers: { ...headers, "Content-Type": "application/json" },
          body: JSON.stringify({ name: ${JSON.stringify(directCreateName)}, latitude: 12.25, longitude: -44.5 }),
        });
        await response.text();
        const after = await readAllAirfields();
        return {
          role: session.role,
          status: response.status,
          beforeMatches,
          afterMatches: after.filter((record) => record.name === ${JSON.stringify(directCreateName)}).length,
        };
      })()`,
      );
      const directCreateResponse = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.method === "POST" &&
          event.pathname === "/api/airfields" &&
          event.startedAtSequence > directCreateStart,
        signal,
        `${role} direct authenticated airfield create response was not captured.`,
      );
      const directCreateRequest = apiEvents.find(
        (event) =>
          event.type === "request" &&
          event.method === "POST" &&
          event.pathname === "/api/airfields" &&
          event.sequence > directCreateStart,
      );
      const expectedDenial = issues.indexOf("403 /api/airfields");
      if (
        directCreateResult?.role !== role ||
        directCreateResult.status !== 403 ||
        directCreateResult.beforeMatches !== 0 ||
        directCreateResult.afterMatches !== 0 ||
        directCreateResponse.status !== 403 ||
        directCreateRequest?.airfieldRequestSummary?.name !==
          directCreateName ||
        directCreateRequest.airfieldRequestSummary.latitude !== 12.25 ||
        directCreateRequest.airfieldRequestSummary.longitude !== -44.5 ||
        expectedDenial < 0
      ) {
        throw new Error(
          `${role} direct authenticated POST /api/airfields was not denied without creating a record.`,
        );
      }
      issues.splice(expectedDenial, 1);
      airfieldMapEvidence.directCreateRejections.push({
        role,
        method: "POST",
        pathname: "/api/airfields",
        status: directCreateResponse.status,
        payload: directCreateRequest.airfieldRequestSummary,
        matchingRecordsBefore: directCreateResult.beforeMatches,
        matchingRecordsAfter: directCreateResult.afterMatches,
      });
      airfieldMapEvidence.roleReads.push({
        role,
        canReadOverviewAndDetail: true,
        exactCoordinatesAndHistory: true,
        canCreateOrEdit: false,
        mapNavigationMutations: 0,
        returnedView: "map",
        listControlAvailable: true,
      });
      airfieldMapEvidence.syntheticRoleTileResponses.push(
        ...tileFixture.responses.map((response) => ({
          url: response.url,
          status: response.status,
        })),
      );
    } finally {
      await tileFixture.stop();
    }
  };

  const waitForDialogAnimation = async (dialogSelector, label) => {
    const durationMs = await browserEvaluate(
      cdp,
      `(() => {
        const dialog = document.querySelector(${JSON.stringify(dialogSelector)});
        const page = document.querySelector(".page-enter");
        if (!dialog) return null;
        const maximumAnimationMs = (element) => {
          if (!element) return 0;
          const durations = getComputedStyle(element).animationDuration.split(",");
          const delays = getComputedStyle(element).animationDelay.split(",");
          const toMilliseconds = (value) => {
            const trimmed = value.trim();
            const amount = Number.parseFloat(trimmed);
            return Number.isFinite(amount) ? amount * (trimmed.endsWith("ms") ? 1 : 1000) : 0;
          };
          return Math.max(0, ...durations.map((duration, index) =>
            toMilliseconds(duration) + toMilliseconds(delays[index % delays.length] ?? "0s")));
        };
        return Math.max(maximumAnimationMs(page), maximumAnimationMs(dialog));
      })()`,
    );
    if (!Number.isFinite(durationMs)) {
      throw new Error(`Could not resolve ${label} animation duration.`);
    }
    // Wait the computed page/dialog animation duration rather than scanning animated descendants.
    await delay(durationMs + 25, signal);
  };
  const checkDialogContent = async ({
    dialogSelector,
    titleSelector,
    closeSelector,
    firstSelector,
    controlsSelector,
    label,
    dialogAnimationsAlreadySettled = false,
  }) => {
    let stage = "wait for dialog animations";
    try {
      if (!dialogAnimationsAlreadySettled) await waitForDialogAnimation(dialogSelector, label);
      stage = "measure title";
      const title = await assertRenderedTarget(cdp, titleSelector, `${label} title`);
      stage = "measure close control";
      const close = await assertRenderedTarget(cdp, closeSelector, `${label} close control`);
      stage = "measure first field or control";
      const first = await assertRenderedTarget(cdp, firstSelector, `${label} first field or control`);
      stage = "enumerate controls";
      const targets = await browserEvaluate(
        cdp,
        `(() => {
        const dialog = document.querySelector(${JSON.stringify(dialogSelector)});
        if (!dialog) return null;
        const controls = [...dialog.querySelectorAll(${JSON.stringify(controlsSelector)})]
          .filter((element) => !(element instanceof HTMLInputElement && element.type === "hidden"));
        return controls.map((element, index) => {
          const key = \`resource-dialog-\${index}\`;
          element.setAttribute("data-bug-t10-focus", key);
          return {
            key,
            selector: \`[data-bug-t10-focus="\${key}"]\`,
            tag: element.tagName,
            id: element.id || null,
            text: (element.innerText || element.getAttribute("aria-label") || element.value || "").trim().slice(0, 100),
            disabled: Boolean(element.disabled),
            tabIndex: element.tabIndex,
          };
        });
      })()`,
      );
      if (!Array.isArray(targets) || targets.length === 0) {
        throw new Error(`${label} did not expose any rendered form controls.`);
      }
      const measured = [];
      for (const target of targets.filter((item) => !item.disabled)) {
        stage = `scroll and measure ${target.id ?? target.text ?? target.tag}`;
        measured.push(
          await assertRenderedTarget(cdp, target.selector, `${label} ${target.id ?? target.text ?? target.tag}`, {
            scroll: true,
          }),
        );
      }
      for (const target of targets.filter((item) => item.tag === "BUTTON" && !item.disabled)) {
        stage = `scroll and measure action ${target.text}`;
        measured.push(
          await assertRenderedTarget(cdp, target.selector, `${label} action ${target.text}`, {
            scroll: true,
          }),
        );
      }
      stage = "restore top scroll position";
      await browserEvaluate(
        cdp,
        `(() => {
        const dialog = document.querySelector(${JSON.stringify(dialogSelector)});
        if (dialog) dialog.scrollTop = 0;
        return true;
      })()`,
      );
      stage = "verify restored title and first field";
      const restoredTitle = await assertRenderedTarget(cdp, titleSelector, `${label} title after scroll restore`);
      const restoredFirst = await assertRenderedTarget(cdp, firstSelector, `${label} first field after scroll restore`);
      return {
        viewport: title.viewport,
        title: title.target.bounds,
        close: close.target.bounds,
        first: first.target.bounds,
        fieldAndActionTargets: targets,
        renderedMeasurements: measured.length + 2,
        titleAfterScrollRestore: restoredTitle.target.bounds,
        firstAfterScrollRestore: restoredFirst.target.bounds,
      };
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      throw new Error(`Rendered ${label} check failed during "${stage}": ${message}`);
    }
  };
  const focusDialogTarget = async (selector, label) => {
    const result = await browserEvaluate(
      cdp,
      `(() => {
        const matches = [...document.querySelectorAll(${JSON.stringify(selector)})];
        if (matches.length !== 1 || matches[0].disabled) return { count: matches.length, disabled: matches[0]?.disabled ?? null };
        matches[0].scrollIntoView({ block: "center", inline: "nearest" });
        matches[0].focus();
        return { count: matches.length, focused: document.activeElement === matches[0] };
      })()`,
    );
    if (result?.count !== 1 || !result.focused) {
      throw new Error(`Could not uniquely focus ${label}: ${JSON.stringify(result)}.`);
    }
    const visible = await assertRenderedTarget(cdp, selector, `focused ${label}`);
    return { selector, bounds: visible.target.bounds };
  };
  const tabToDialogTarget = async (selector, label, maximumTabs = 80) => {
    for (let tabs = 1; tabs <= maximumTabs; tabs += 1) {
      checkAborted(signal);
      await pressBrowserKey(cdp, "Tab", 9);
      const focused = await browserEvaluate(
        cdp,
        `(() => {
          const matches = [...document.querySelectorAll(${JSON.stringify(selector)})];
          return matches.length === 1 && document.activeElement === matches[0];
        })()`,
      );
      if (focused) {
        const visible = await assertRenderedTarget(cdp, selector, `keyboard-focused ${label}`);
        return { selector, label, tabs, bounds: visible.target.bounds };
      }
    }
    throw new Error(`Browser Tab input could not focus ${label} via ${selector}.`);
  };
  const assertNoMutationSince = async (startedAfterSequence, label) => {
    await delay(250, signal);
    const mutations = apiEvents
      .filter((event) => event.type === "request"
        && event.sequence > startedAfterSequence
        && ["POST", "PUT", "PATCH", "DELETE"].includes(event.method))
      .map((event) => ({ method: event.method, pathname: event.pathname, sequence: event.sequence }));
    if (mutations.length) {
      throw new Error(`${label} unexpectedly started mutation requests: ${JSON.stringify(mutations)}.`);
    }
  };
  const openResourceCreateForm = async (kind) => {
    await clickWithBrowserInput(cdp, ".page-heading button.button-primary", signal);
    await waitForVisible(
      cdp,
      `#editor-title-${kind}`,
      `${kind} resource-create dialog`,
      signal,
    );
  };
  const prepareResourceCreateForm = async (kind) => {
    if (kind === "models" || kind === "batteries" || kind === "flights") {
      const selector = kind === "models" ? "#model-pilot"
        : kind === "batteries" ? "#battery-pilot" : "#flight-pilot";
      await selectOption(cdp, selector, setup.pilotName, signal, { exact: true });
    }
    if (kind === "airfields") {
      await selectOption(cdp, "#airfield-owner", "No pilot owner (ADMIN only)", signal, {
        exact: true,
      });
    }
    if (kind === "flights") {
      const expectedModelOption = `${setup.modelName} · Ready`;
      await waitForBrowser(
        cdp,
        `(() => {
          const pilot = document.querySelector("#flight-pilot");
          const model = document.querySelector("#flight-model");
          const matches = [...(model?.options ?? [])].filter((option) =>
            option.value && option.textContent.trim() === ${JSON.stringify(expectedModelOption)});
          return Boolean(model && !model.disabled && pilot?.selectedOptions[0]?.textContent.trim()
            === ${JSON.stringify(setup.pilotName)} && matches.length === 1);
        })()`,
        signal,
        `The unique ${expectedModelOption} model option did not finish loading for ${setup.pilotName}.`,
      );
      await selectOption(cdp, "#flight-model", expectedModelOption, signal, {
        exact: true,
        pilotName: setup.pilotName,
      });
      await selectOption(cdp, "#flight-airfield", setup.airfieldName, signal, {
        exact: true,
      });
      for (const name of [setup.flightBatteryName, setup.dialogBatteryName]) {
        await selectOption(cdp, "#flight-batteries", `${name} · 3 cells · 2200 mAh · weight unknown`, signal, {
          exact: true, multiple: true, pilotName: setup.pilotName,
        });
      }
      await waitForBrowser(cdp,
        'document.querySelector("#flight-batteries")?.selectedOptions.length === 2 && !document.querySelector("#flight-connection-mode")?.disabled',
        signal, "Two selected batteries did not enable flight connection mode.");
      await selectOption(cdp, "#flight-connection-mode", "Series", signal, { exact: true });
    }
  };

  await scenario("ADMIN", "resource-dialog-viewport", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await visit(cdp, `${FRONTEND_URL}/batteries`, signal);
    await waitHeading("Batteries");
    await openResourceCreateForm("batteries");
    await selectOption(cdp, "#battery-pilot", setup.pilotName, signal, { exact: true });
    setup.dialogBatteryName = `Bug-T10 Battery ${randomBytes(5).toString("hex")}`;
    await setValue(cdp, "#battery-name", setup.dialogBatteryName);
    await setValue(cdp, "#battery-cells", "3");
    await setValue(cdp, "#battery-capacity", "2200");
    await setValue(cdp, "#battery-c-rating", "45");
    await setValue(cdp, "#battery-date", "2026-01-01");
    const batteryStart = browser.apiEventSequence;
    await clickWithBrowserInput(cdp, '.modal-panel button[type="submit"]', signal);
    const batteryResponse = await waitForApiEvent(browser, (event) => event.type === "response"
      && event.method === "POST" && event.pathname === "/api/batteries"
      && event.startedAtSequence > batteryStart, signal, "Synthetic second battery did not save.");
    if (batteryResponse.status !== 201) throw new Error(`Synthetic second battery returned ${batteryResponse.status}.`);
    await waitForBrowser(cdp, '!document.querySelector("#editor-title-batteries")', signal, "Battery editor did not close.");
    const kinds = [
      { kind: "pilots", heading: "Pilots", first: "#pilot-name" },
      { kind: "models", heading: "Models", first: "#model-pilot" },
      { kind: "airfields", heading: "Airfields", first: "#airfield-name" },
      { kind: "flights", heading: "Flights", first: "#flight-pilot" },
      { kind: "batteries", heading: "Batteries", first: "#battery-pilot" },
    ];
    const formCases = [
      ...kinds.flatMap((item) => [
        { ...item, viewport: "desktop", width: 1280, height: 900 },
        { ...item, viewport: "narrow", width: 390, height: 844 },
      ]),
      ...["pilots", "models", "airfields"].flatMap((kind) => {
        const item = kinds.find((candidate) => candidate.kind === kind);
        return [
          { ...item, viewport: "short", width: 640, height: 360 },
          { ...item, viewport: "reflow", width: 320, height: 844 },
        ];
      }),
    ];
    for (const testCase of formCases) {
      await setBrowserViewport(cdp, testCase.width, testCase.height, signal);
      await visit(cdp, `${FRONTEND_URL}/${testCase.kind}`, signal);
      await waitHeading(testCase.heading);
      await openResourceCreateForm(testCase.kind);
      await prepareResourceCreateForm(testCase.kind);
      const measurements = await checkDialogContent({
        dialogSelector: ".modal-panel",
        titleSelector: `#editor-title-${testCase.kind}`,
        closeSelector: 'button[aria-label="Close form"]',
        firstSelector: testCase.first,
        controlsSelector: ".modal-body input,.modal-body select,.modal-body textarea,.modal-body button",
        label: `${testCase.kind} ${testCase.viewport} create form`,
      });
      if (testCase.kind === "flights") {
        const connection = measurements.fieldAndActionTargets.find((target) => target.id === "flight-connection-mode");
        if (!connection || connection.disabled) throw new Error("Flight connection mode was not actionable.");
        await focusDialogTarget("#flight-batteries", `${testCase.viewport} flight batteries`);
        await tabToDialogTarget("#flight-connection-mode", `${testCase.viewport} flight connection mode`, 1);
      }
      if (
        measurements.viewport.width !== testCase.width ||
        measurements.viewport.height !== testCase.height
      ) {
        throw new Error(
          `The ${testCase.kind} ${testCase.viewport} form was measured at the wrong viewport: ${JSON.stringify(measurements.viewport)}.`,
        );
      }
      const cancelSequence = browser.apiEventSequence;
      await clickWithBrowserInput(
        cdp,
        ".modal-panel .form-actions button.button-secondary",
        signal,
      );
      await waitForBrowser(
        cdp,
        '!document.querySelector("#editor-title-' + testCase.kind + '")',
        signal,
        `Cancel did not close the ${testCase.kind} form.`,
      );
      const returnedFocus = await browserEvaluate(
        cdp,
        'document.activeElement === document.querySelector(".page-heading button.button-primary")',
      );
      if (!returnedFocus) {
        throw new Error(
          `Cancel did not return focus to Add for ${testCase.kind} at ${testCase.viewport}.`,
        );
      }
      await assertNoMutationSince(
        cancelSequence,
        `${testCase.kind} ${testCase.viewport} Cancel`,
      );
      resourceDialogEvidence.resourceForms.push({
        kind: testCase.kind,
        viewport: testCase.viewport,
        size: `${testCase.width}x${testCase.height}`,
        measurements,
        cancelledWithoutMutation: true,
        focusReturnedToAdd: true,
      });
    }
    await setBrowserViewport(cdp, 1280, 900, signal);
  });

  await scenario("ADMIN", "resource-dialog-keyboard-and-actions", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    const keyboardRuns = [];
    for (const viewport of [
      { name: "narrow", width: 390, height: 844 },
      { name: "short", width: 640, height: 360 },
    ]) {
      await setBrowserViewport(cdp, viewport.width, viewport.height, signal);
      await visit(cdp, `${FRONTEND_URL}/models`, signal);
      await waitHeading("Models");
      await openResourceCreateForm("models");
      await prepareResourceCreateForm("models");
      await setValue(cdp, "#model-name", `Bug-T10 discarded model ${viewport.name}`);
      const measured = await checkDialogContent({
        dialogSelector: ".modal-panel",
        titleSelector: "#editor-title-models",
        closeSelector: 'button[aria-label="Close form"]',
        firstSelector: "#model-pilot",
        controlsSelector: ".modal-body input,.modal-body select,.modal-body textarea,.modal-body button",
        label: `keyboard model form at ${viewport.name}`,
      });
      const keyboardTargets = measured.fieldAndActionTargets
        .filter((target) => !target.disabled && target.tabIndex >= 0);
      if (keyboardTargets.length < 3 || keyboardTargets[0].id !== "model-pilot") {
        throw new Error(
          `The model keyboard scenario did not expose a long actionable form in DOM order: ${JSON.stringify(keyboardTargets)}.`,
        );
      }
      const firstFocus = await focusDialogTarget(
        keyboardTargets[0].selector,
        `${viewport.name} first model field`,
      );
      const focusSequence = [firstFocus];
      for (const target of keyboardTargets.slice(1)) {
        focusSequence.push(
          await tabToDialogTarget(
            target.selector,
            `${viewport.name} model control ${target.id ?? target.text ?? target.tag}`,
          ),
        );
      }
      const cancelTarget = keyboardTargets.find(
        (target) => target.tag === "BUTTON" && target.text === "Cancel",
      );
      if (!cancelTarget) throw new Error("The model form did not expose its Cancel action.");
      await pressBrowserKey(cdp, "Tab", 9, null, 8);
      const focusedCancel = await browserEvaluate(
        cdp,
        `document.activeElement === document.querySelector(${JSON.stringify(cancelTarget.selector)})`,
      );
      if (!focusedCancel) {
        throw new Error(
          `Shift+Tab from Save did not focus Cancel at ${viewport.name}.`,
        );
      }
      const cancelVisible = await assertRenderedTarget(
        cdp,
        cancelTarget.selector,
        `${viewport.name} keyboard-focused Cancel`,
      );
      const cancelStart = browser.apiEventSequence;
      await pressBrowserKey(cdp, "Enter", 13);
      await waitForBrowser(
        cdp,
        '!document.querySelector("#editor-title-models")',
        signal,
        `Keyboard Cancel did not close the model form at ${viewport.name}.`,
      );
      const addAfterCancel = await browserEvaluate(
        cdp,
        'document.activeElement === document.querySelector(".page-heading button.button-primary")',
      );
      if (!addAfterCancel) throw new Error("Keyboard Cancel did not restore focus to Add.");
      await assertNoMutationSince(cancelStart, `keyboard Cancel at ${viewport.name}`);

      await openResourceCreateForm("models");
      await prepareResourceCreateForm("models");
      const blankAfterCancel = await browserEvaluate(
        cdp,
        'document.querySelector("#model-name")?.value === ""',
      );
      if (!blankAfterCancel) {
        throw new Error(`Reopening after Cancel retained the ${viewport.name} model draft.`);
      }
      await setValue(cdp, "#model-name", `Bug-T10 close-discard model ${viewport.name}`);
      await focusDialogTarget("#model-pilot", `${viewport.name} model first field before Close`);
      await pressBrowserKey(cdp, "Tab", 9, null, 8);
      const closeFocused = await browserEvaluate(
        cdp,
        'document.activeElement === document.querySelector(\'button[aria-label="Close form"]\')',
      );
      if (!closeFocused) throw new Error(`Shift+Tab did not reach Close at ${viewport.name}.`);
      const closeVisible = await assertRenderedTarget(
        cdp,
        'button[aria-label="Close form"]',
        `${viewport.name} keyboard-focused Close`,
      );
      const closeStart = browser.apiEventSequence;
      await pressBrowserKey(cdp, "Enter", 13);
      await waitForBrowser(
        cdp,
        '!document.querySelector("#editor-title-models")',
        signal,
        `Keyboard Close did not close the model form at ${viewport.name}.`,
      );
      const addAfterClose = await browserEvaluate(
        cdp,
        'document.activeElement === document.querySelector(".page-heading button.button-primary")',
      );
      if (!addAfterClose) throw new Error("Keyboard Close did not restore focus to Add.");
      await assertNoMutationSince(closeStart, `keyboard Close at ${viewport.name}`);

      await openResourceCreateForm("models");
      await prepareResourceCreateForm("models");
      const blankAfterClose = await browserEvaluate(
        cdp,
        'document.querySelector("#model-name")?.value === ""',
      );
      if (!blankAfterClose) {
        throw new Error(`Reopening after Close retained the ${viewport.name} model draft.`);
      }
      const cleanupStart = browser.apiEventSequence;
      await clickWithBrowserInput(
        cdp,
        ".modal-panel .form-actions button.button-secondary",
        signal,
      );
      await assertNoMutationSince(cleanupStart, `cleanup Cancel at ${viewport.name}`);
      keyboardRuns.push({
        viewport: { name: viewport.name, width: viewport.width, height: viewport.height },
        measurements: measured,
        focusedControlsInSequence: focusSequence,
        cancel: { input: ["Tab", "Shift+Tab", "Enter"], bounds: cancelVisible.target.bounds },
        close: { input: ["Shift+Tab", "Enter"], bounds: closeVisible.target.bounds },
        reopenedDraftBlankAfterCancel: true,
        reopenedDraftBlankAfterClose: true,
        focusReturnedToAddAfterBothActions: true,
        mutationRequestsAfterDismissals: 0,
      });
    }

    await setBrowserViewport(cdp, 640, 360, signal);
    await visit(cdp, `${FRONTEND_URL}/models`, signal);
    await waitHeading("Models");
    await openResourceCreateForm("models");
    await prepareResourceCreateForm("models");
    const createdModelName = `Bug-T10 synthetic model ${randomBytes(5).toString("hex")}`;
    await setValue(cdp, "#model-name", createdModelName);
    await selectOption(cdp, "#model-type", "Plane", signal, { exact: true });
    const submitTarget = await focusDialogTarget(
      '.modal-panel button[type="submit"]',
      "valid synthetic model Save",
    );
    const createStart = browser.apiEventSequence;
    await pressBrowserKey(cdp, "Enter", 13);
    const createResponse = await waitForApiEvent(
      browser,
      (event) => event.type === "response"
        && event.method === "POST"
        && event.pathname === "/api/models"
        && event.startedAtSequence > createStart,
      signal,
      "The keyboard-submitted synthetic model create did not complete.",
    );
    if (createResponse.status !== 201) {
      throw new Error(`The synthetic model create returned HTTP ${createResponse.status}.`);
    }
    await waitForBrowser(cdp, '!document.querySelector("#editor-title-models")', signal,
      "Successful keyboard model creation did not close the editor.");
    await waitForApiResponses(
      browser,
      createStart,
      ["/api/models"],
      signal,
      "The UI-created model did not refresh its authoritative register.",
    );
    await waitForBrowser(
      cdp,
      `([...document.querySelectorAll(".data-table tbody tr")].filter((row) => row.innerText.includes(${JSON.stringify(createdModelName)})).length === 1)`,
      signal,
      "The refreshed model register did not contain exactly the synthetic model created through the UI.",
    );
    const focusReturnedAfterSave = await browserEvaluate(
      cdp,
      'document.activeElement === document.querySelector(".page-heading button.button-primary")',
    );
    if (!focusReturnedAfterSave) {
      throw new Error("Successful model creation did not return focus to Add.");
    }
    resourceDialogEvidence.keyboardAndActions = {
      keyboardRuns,
      successfulCreate: {
        syntheticName: createdModelName,
        responseStatus: createResponse.status,
        editorClosed: true,
        saveInput: "Enter",
        submitControlBounds: submitTarget.bounds,
        refreshedListContainsExactlyOneRecord: true,
        focusReturnedToAdd: true,
      },
    };
  });

  await scenario("ADMIN", "nested-map-picker", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    const tileFixture = await startSyntheticTileFixture(cdp, browser);
    let nestedPickerStage = "prepare isolated synthetic airfield";
    try {
      await setBrowserViewport(cdp, 640, 360, signal);
      await visit(cdp, `${FRONTEND_URL}/airfields`, signal);
      await waitHeading("Airfields");
      await clickText(cdp, "Map", { selector: ".airfield-view-controls button" });
      await waitForVisible(cdp, ".airfield-overview .map-viewport", "overview map", signal);
      await waitForDialogAnimation(".airfield-overview .map-viewport", "overview map");
      const overviewHeight = await browserEvaluate(cdp, 'document.querySelector(".airfield-overview .map-viewport").getBoundingClientRect().height');
      await visit(cdp, `${FRONTEND_URL}/airfields/${setup.airfieldId}`, signal);
      await waitHeading(setup.airfieldName);
      await waitForVisible(cdp, ".airfield-detail-map .map-viewport", "detail map", signal);
      await waitForDialogAnimation(".airfield-detail-map .map-viewport", "detail map");
      const detailHeight = await browserEvaluate(cdp, 'document.querySelector(".airfield-detail-map .map-viewport").getBoundingClientRect().height');
      if (Math.abs(overviewHeight - 300) > 0.1 || Math.abs(detailHeight - 300) > 0.1) {
        throw new Error(`Non-picker 640x360 map baseline changed: ${JSON.stringify({ overviewHeight, detailHeight })}.`);
      }
      resourceDialogEvidence.nestedMapPicker.push({ nonPickerShortMapHeights: { overviewHeight, detailHeight } });
      const cancellations = [
        { name: "desktop-escape", width: 1280, height: 900, action: "Escape" },
        { name: "narrow-cancel", width: 390, height: 844, action: "Cancel" },
        { name: "short-close", width: 640, height: 360, action: "Close" },
      ];
      const runPicker = async (viewport, action, apply = false) => {
        nestedPickerStage = `${viewport.name}: set viewport and open airfield draft`;
        await setBrowserViewport(cdp, viewport.width, viewport.height, signal);
        await visit(cdp, `${FRONTEND_URL}/airfields`, signal);
        await waitHeading("Airfields");
        await openResourceCreateForm("airfields");
        await waitForDialogAnimation(".modal-panel", `${viewport.name} parent airfield editor`);
        await prepareResourceCreateForm("airfields");
        const draft = {
          name: `Bug-T10 unsaved airfield draft ${viewport.name}`,
          latitude: "47.25",
          longitude: "15.5",
        };
        await setValue(cdp, "#airfield-name", draft.name);
        await setValue(cdp, "#airfield-latitude", draft.latitude);
        await setValue(cdp, "#airfield-longitude", draft.longitude);
        await selectOption(cdp, "#airfield-owner", `${setup.pilotName} · profile ${setup.pilotId}`, signal, { exact: true });
        await selectOption(cdp, "#airfield-visibility", "Private", signal, { exact: true });
        await setValue(cdp, "#airfield-elevation", "1234");
        await setValue(cdp, "#airfield-website", "https://example.test/bug-t10");
        await setValue(cdp, "#airfield-madb", "T10-synthetic");
        await clickWithBrowserInput(cdp, '.airfield-type-options input[value="SLOPE_SOARING"]', signal);
        await clickWithBrowserInput(cdp, '.airfield-type-options input[value="INDOOR"]', signal);
        const draftExpression = `(() => [...document.querySelectorAll(".modal-panel .modal-body input,.modal-panel .modal-body select,.modal-panel .modal-body textarea")]
          .map((element) => ({ id: element.id, type: element.type, value: element.value,
            checked: element.type === "checkbox" ? element.checked : null })))()`;
        const initialDraft = await browserEvaluate(cdp, draftExpression);
        if (!initialDraft.some((field) => field.value === "SLOPE_SOARING" && field.checked)
            || !initialDraft.some((field) => field.value === "INDOOR" && field.checked)
            || initialDraft.find((field) => field.id === "airfield-owner")?.value !== String(setup.pilotId)
            || initialDraft.find((field) => field.id === "airfield-visibility")?.value !== "PRIVATE") {
          throw new Error(`The distinguishing airfield draft was not established: ${JSON.stringify(initialDraft)}.`);
        }
        const trigger = ".modal-body button";
        const triggerState = await browserEvaluate(
          cdp,
          `(() => [...document.querySelectorAll(${JSON.stringify(trigger)})]
            .filter((button) => button.innerText.trim() === "Choose coordinates on map")
            .map((button) => {
              button.setAttribute("data-bug-t10-picker-trigger", "active");
              return { count: 1, focused: false };
            }).length)()`,
        );
        if (triggerState !== 1) {
          throw new Error(`The ${viewport.name} airfield draft did not expose exactly one picker trigger.`);
        }
        await focusDialogTarget(
          'button[data-bug-t10-picker-trigger="active"]',
          `${viewport.name} picker trigger`,
        );
        const actionSequence = browser.apiEventSequence;
        nestedPickerStage = `${viewport.name}: open nested picker by keyboard`;
        await pressBrowserKey(cdp, "Enter", 13);
        await waitForVisible(
          cdp,
          "#airfield-map-picker-title",
          `${viewport.name} nested map picker`,
          signal,
        );
        await waitForBrowser(
          cdp,
          'document.querySelector(".map-picker-panel .map-state")?.innerText === "Map imagery loaded."',
          signal,
          `Synthetic map tiles did not load at ${viewport.name}.`,
        );
        nestedPickerStage = `${viewport.name}: measure picker title and controls`;
        const pickerMetrics = await checkDialogContent({
          dialogSelector: ".map-picker-panel",
          titleSelector: "#airfield-map-picker-title",
          closeSelector: 'button[aria-label="Close map picker"]',
          firstSelector: '.map-picker-panel button[aria-label="Zoom in"]',
          controlsSelector: ".map-picker-panel .map-toolbar button,.map-picker-panel .map-viewport,.map-picker-panel .map-picker-actions button",
          label: `nested airfield map picker ${viewport.name}`,
          // The picker has no CSS animation; its page and parent dialog settled before opening.
          dialogAnimationsAlreadySettled: true,
        });
        const focusedClose = await browserEvaluate(
          cdp,
          'document.activeElement === document.querySelector(\'button[aria-label="Close map picker"]\')',
        );
        if (!focusedClose) {
          throw new Error(`Picker opening did not establish visible focus on Close at ${viewport.name}.`);
        }
        const mapFocus = await focusDialogTarget(
          ".map-picker-panel .map-viewport",
          `${viewport.name} keyboard map viewport`,
        );
        if (viewport.name === "short-close" && Math.abs(mapFocus.bounds.height - 198) > 1) {
          throw new Error(`Short picker map height was not 55vh: ${JSON.stringify(mapFocus.bounds)}.`);
        }
        nestedPickerStage = `${viewport.name}: pan map and select candidate by keyboard`;
        await pressBrowserKey(cdp, "ArrowRight", 39);
        await pressBrowserKey(cdp, "ArrowUp", 38);
        await waitForBrowser(
          cdp,
          'document.querySelector(".map-picker-panel .map-state")?.innerText === "Map imagery loaded."',
          signal,
          `The ${viewport.name} synthetic map did not finish loading after keyboard pan.`,
        );
        await pressBrowserKey(cdp, "Enter", 13);
        const candidateText = await browserEvaluate(
          cdp,
          'document.querySelector(".map-picker-panel .map-coordinate-readout")?.innerText.trim() ?? ""',
        );
        const candidateValues = candidateText.match(/-?\d+(?:\.\d+)?/gu) ?? [];
        if (!candidateText.startsWith("Candidate:") || candidateValues.length !== 2) {
          throw new Error(
            `Keyboard map pan and Enter did not select a candidate at ${viewport.name}: ${JSON.stringify(candidateText)}.`,
          );
        }
        const candidate = {
          latitude: Number(candidateValues[0]),
          longitude: Number(candidateValues[1]),
        };
        if (!Number.isFinite(candidate.latitude) || !Number.isFinite(candidate.longitude)
            || Math.abs(candidate.latitude - Number(draft.latitude)) < 0.0001
            || Math.abs(candidate.longitude - Number(draft.longitude)) < 0.0001) {
          throw new Error(`The selected keyboard map candidate was invalid or unchanged: ${JSON.stringify({ draft, candidate })}.`);
        }
        await assertRenderedTarget(cdp, ".map-picker-actions button.button-primary",
          `${viewport.name} enabled picker Apply`, { scroll: true });
        await focusDialogTarget(".map-picker-panel .map-viewport", `${viewport.name} map before picker action`);
        nestedPickerStage = `${viewport.name}: ${action} picker action and parent draft verification`;
        if (apply) {
          const applySelector = '.map-picker-actions button.button-primary';
          await focusDialogTarget(applySelector, "Use these coordinates");
          await pressBrowserKey(cdp, "Enter", 13);
        } else if (action === "Escape") {
          await pressBrowserKey(cdp, "Escape", 27);
        } else {
          let pickerAction = 'button[aria-label="Close map picker"]';
          if (action === "Cancel") {
            const cancelActions = await browserEvaluate(
              cdp,
              `(() => {
                const matches = [...document.querySelectorAll(".map-picker-actions button")]
                  .filter((button) => button.innerText.trim() === "Cancel");
                if (matches.length === 1) {
                  matches[0].setAttribute("data-bug-t10-picker-action", "cancel");
                }
                return matches.length;
              })()`,
            );
            if (cancelActions !== 1) {
              throw new Error(`The picker exposed ${cancelActions} exact Cancel actions.`);
            }
            pickerAction = 'button[data-bug-t10-picker-action="cancel"]';
          }
          await focusDialogTarget(pickerAction, `picker ${action}`);
          await pressBrowserKey(cdp, "Enter", 13);
        }
        await waitForBrowser(
          cdp,
          '!document.querySelector("#airfield-map-picker-title") && Boolean(document.querySelector("#airfield-name"))',
          signal,
          `Picker ${action} did not close only the nested picker at ${viewport.name}.`,
        );
        await assertNoMutationSince(actionSequence, `map picker ${action} at ${viewport.name}`);
        const parentState = await browserEvaluate(
          cdp,
          `(() => ({
            name: document.querySelector("#airfield-name")?.value ?? null,
            latitude: document.querySelector("#airfield-latitude")?.value ?? null,
            longitude: document.querySelector("#airfield-longitude")?.value ?? null,
            parentOpen: Boolean(document.querySelector("#editor-title-airfields")),
            focusIsTrigger: document.activeElement === document.querySelector('button[data-bug-t10-picker-trigger="active"]'),
          }))()`,
        );
        const afterDraft = await browserEvaluate(cdp, draftExpression);
        const expectedDraft = initialDraft.map((field) => {
          if (!apply) return field;
          if (field.id === "airfield-latitude") return { ...field, value: String(candidate.latitude) };
          if (field.id === "airfield-longitude") return { ...field, value: String(candidate.longitude) };
          return field;
        });
        if (
          !parentState.parentOpen ||
          !parentState.focusIsTrigger ||
          parentState.name !== draft.name ||
          (apply
            ? Number(parentState.latitude) !== candidate.latitude || Number(parentState.longitude) !== candidate.longitude
            : parentState.latitude !== draft.latitude || parentState.longitude !== draft.longitude) ||
          JSON.stringify(afterDraft) !== JSON.stringify(expectedDraft)
        ) {
          throw new Error(
            `Picker ${action} changed the wrong layer or failed focus/draft preservation at ${viewport.name}: ${JSON.stringify({ draft, candidate, parentState })}.`,
          );
        }
        const closeParentSequence = browser.apiEventSequence;
        await clickWithBrowserInput(
          cdp,
          ".modal-panel .form-actions button.button-secondary",
          signal,
        );
        await assertNoMutationSince(closeParentSequence, `parent airfield draft dismissal after picker ${action}`);
        return {
          viewport,
          action: apply ? "apply coordinates" : action,
          measurements: pickerMetrics,
          focusedMapBounds: mapFocus.bounds,
          candidate,
          initialDraft,
          completeDraftAfterAction: afterDraft,
          parentDraftAfterAction: parentState,
          pickerClosedOnly: true,
          createOrUpdateRequests: 0,
        };
      };

      for (const viewport of cancellations) {
        resourceDialogEvidence.nestedMapPicker.push(
          await runPicker(viewport, viewport.action),
        );
      }
      const applyResult = await runPicker(
        { name: "narrow-apply", width: 390, height: 844 },
        "Apply",
        true,
      );
      resourceDialogEvidence.nestedMapPicker.push(applyResult);
      resourceDialogEvidence.nestedMapPicker.push({
        syntheticTileResponses: tileFixture.responses.map((response) => ({
          url: response.url,
          status: response.status,
        })),
      });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      throw new Error(`Nested map picker failed during ${nestedPickerStage}: ${message}`);
    } finally {
      try {
        await browserEvaluate(
          cdp,
          `(() => {
            document.querySelector('button[aria-label="Close map picker"]')?.click();
            const parent = document.querySelector("#editor-title-airfields")?.closest('[role="dialog"]');
            parent?.querySelector(".form-actions button.button-secondary")?.click();
            return true;
          })()`,
        ).catch(() => null);
        await tileFixture.stop();
      } finally {
        await setBrowserViewport(cdp, 1280, 900, signal);
      }
    }
  });


  await scenario("ADMIN", "resource-dialog-visibility-controls", async () => {
    resourceDialogEvidence.fixtures = await verifyResourceDialogVisibilityControls(cdp);
  });

  await scenario("ADMIN", "change account role", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await assertShell(cdp, "ADMIN", true, signal);
    await visit(cdp, `${FRONTEND_URL}/users`, signal);
    await waitForElementTextIncludes(
      cdp,
      ".page-heading h1",
      "Users & access",
      signal,
      "account access view",
    );
    await waitForElementTextIncludes(
      cdp,
      ".section-band",
      "Manager assignments",
      signal,
      "manager assignments section",
    );
    const guideAdminSelector = `select[aria-label="Change role for ${setup.guideAdmin.username}"]`;
    let guideAdminVisible = false;
    for (let page = 0; page < 100; page += 1) {
      guideAdminVisible = await browserEvaluate(
        cdp,
        `Boolean(document.querySelector(${JSON.stringify(guideAdminSelector)})?.getClientRects().length)`,
      );
      if (guideAdminVisible) break;
      const nextState = await browserEvaluate(
        cdp,
        `(() => {
        const button = document.querySelector('.admin-section:first-of-type .pager button[aria-label="Next page"]');
        return button ? { exists: true, disabled: button.disabled } : { exists: false, disabled: true };
      })()`,
      );
      if (!nextState.exists || nextState.disabled) break;
      const pageStart = browser.apiEventSequence;
      await clickWithBrowserInput(
        cdp,
        '.admin-section:first-of-type .pager button[aria-label="Next page"]',
        signal,
      );
      await waitForApiResponses(
        browser,
        pageStart,
        ["/api/users"],
        signal,
        "The account-role table did not refresh while locating the synthetic ADMIN account.",
      );
    }
    if (!guideAdminVisible) {
      throw new Error(
        "The ADMIN account-role UI did not expose the exact synthetic guide account on any page.",
      );
    }
    await assertRoleOptions(guideAdminSelector);
    const guideAdminFormStart = browser.apiEventSequence;
    await click(cdp, guideAdminSelector);
    await capture("admin-account-role-form", setup.guideAdmin.username);
    await pressBrowserKey(cdp, "Escape", 27);
    if (
      apiEvents.some(
        (event) =>
          event.type === "request" &&
          event.sequence > guideAdminFormStart &&
          event.pathname === `/api/users/${setup.guideAdmin.userId}/role`,
      )
    ) {
      throw new Error(
        "Opening the synthetic ADMIN role selector unexpectedly changed its account role.",
      );
    }
    const guideAdminRoleStart = browser.apiEventSequence;
    await selectOption(cdp, guideAdminSelector, "ADMIN", signal, {
      exact: true,
    });
    const guideAdminRoleChange = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "PATCH" &&
        event.pathname === `/api/users/${setup.guideAdmin.userId}/role` &&
        event.startedAtSequence > guideAdminRoleStart,
      signal,
      "The ADMIN UI did not change the synthetic guide account role.",
    );
    if (guideAdminRoleChange.status !== 200) {
      throw new Error(
        `The synthetic guide account role change returned HTTP ${guideAdminRoleChange.status}.`,
      );
    }
    await waitForApiResponses(
      browser,
      guideAdminRoleStart,
      ["/api/users"],
      signal,
      "The account-role table did not refresh after assigning the synthetic ADMIN role.",
    );
    await waitForBrowser(
      cdp,
      `document.querySelector(${JSON.stringify(guideAdminSelector)})?.closest("tr")?.querySelectorAll("td")[2]?.innerText.trim() === "ADMIN"`,
      signal,
      "The synthetic guide ADMIN role did not refresh in the account table.",
    );

    const roleSelector = `select[aria-label="Change role for ${setup.viewer.username}"]`;
    let viewerVisible = false;
    for (let page = 0; page < 100; page += 1) {
      viewerVisible = await browserEvaluate(
        cdp,
        `Boolean(document.querySelector(${JSON.stringify(roleSelector)})?.getClientRects().length)`,
      );
      if (viewerVisible) break;
      const nextState = await browserEvaluate(
        cdp,
        `(() => {
        const button = document.querySelector('.admin-section:first-of-type .pager button[aria-label="Next page"]');
        return button ? { exists: true, disabled: button.disabled } : { exists: false, disabled: true };
      })()`,
      );
      if (!nextState.exists || nextState.disabled) break;
      const pageStart = browser.apiEventSequence;
      await clickWithBrowserInput(
        cdp,
        '.admin-section:first-of-type .pager button[aria-label="Next page"]',
        signal,
      );
      await waitForApiResponses(
        browser,
        pageStart,
        ["/api/users"],
        signal,
        "The account-role table did not refresh while locating the synthetic VIEWER account.",
      );
    }
    if (!viewerVisible)
      throw new Error(
        "The ADMIN account-role UI did not expose the synthetic VIEWER account.",
      );
    await waitForVisible(
      cdp,
      roleSelector,
      "synthetic viewer role selector",
      signal,
    );
    await assertRoleOptions(roleSelector);
    const roleFormStart = browser.apiEventSequence;
    await click(cdp, roleSelector);
    await pressBrowserKey(cdp, "Escape", 27);
    if (
      apiEvents.some(
        (event) =>
          event.type === "request" &&
          event.sequence > roleFormStart &&
          event.pathname === `/api/users/${setup.viewer.userId}/role`,
      )
    ) {
      throw new Error(
        "Opening the ADMIN role selector unexpectedly changed the account role.",
      );
    }
    const roleChangeStart = browser.apiEventSequence;
    await selectOption(cdp, roleSelector, "PILOT", signal, { exact: true });
    const roleChange = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "PATCH" &&
        event.pathname === `/api/users/${setup.viewer.userId}/role` &&
        event.startedAtSequence > roleChangeStart,
      signal,
      "The ADMIN account role change did not complete.",
    );
    if (roleChange.status !== 200)
      throw new Error(
        `The ADMIN account role change returned HTTP ${roleChange.status}.`,
      );
    await waitForApiResponses(
      browser,
      roleChangeStart,
      ["/api/users"],
      signal,
      "The ADMIN account role table did not refresh after the change.",
    );
    await waitForBrowser(
      cdp,
      `document.querySelector(${JSON.stringify(roleSelector)})?.closest("tr")?.querySelectorAll("td")[2]?.innerText.trim() === "PILOT"`,
      signal,
      "The temporary synthetic VIEWER role change did not refresh.",
    );
    try {
      await capture("admin-users-access-desktop", setup.viewer.username);
    } finally {
      await selectOption(cdp, roleSelector, "VIEWER", signal, { exact: true });
      await waitForBrowser(
        cdp,
        `document.querySelector(${JSON.stringify(roleSelector)})?.closest("tr")?.querySelectorAll("td")[2]?.innerText.trim() === "VIEWER"`,
        signal,
        "The synthetic VIEWER role was not restored.",
      );
    }
    await waitForBrowser(
      cdp,
      `document.querySelector(${JSON.stringify(`select[aria-label="Change role for ${setup.pilot.username}"]`)})?.closest("tr")?.querySelectorAll("td")[2]?.innerText.trim() === "PILOT"`,
      signal,
      "The synthetic manager account did not remain PILOT.",
    );
  });

  await scenario("ADMIN", "assign pilot manager", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await visit(cdp, `${FRONTEND_URL}/users`, signal);
    await waitForElementTextIncludes(
      cdp,
      ".page-heading h1",
      "Users & access",
      signal,
      "manager assignments view",
    );
    const assignment = await findManagerAssignmentAcrossPages(
      browser,
      setup.pilotName,
      signal,
    );
    if (!assignment.row.includes(setup.pilot.username)) {
      throw new Error(
        "The synthetic manager was not initially assigned on the visible pilot page.",
      );
    }
    const assignmentSelector = ".assignment-row";
    await click(cdp, `button[aria-label="Remove ${setup.pilot.username}"]`);
    await waitForBrowser(
      cdp,
      `(() => {
      const row = [...document.querySelectorAll(${JSON.stringify(assignmentSelector)})]
        .find((element) => element.innerText.includes(${JSON.stringify(setup.pilotName)}));
      return Boolean(row?.innerText.includes("UNASSIGNED"));
    })()`,
      signal,
      "The refreshed manager row did not show the unassigned state.",
    );
    const managerSelector = `select[aria-label="Select manager for ${setup.pilotName}"]`;
    await selectOption(cdp, managerSelector, setup.pilot.username, signal);
    await capture("admin-manager-assignment-form", setup.pilotName);
    const managerAssignmentStart = apiEvents.at(-1)?.sequence ?? 0;
    await click(
      cdp,
      `button[aria-label="Assign manager to ${setup.pilotName}"]`,
    );
    const managerAssignmentResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        event.pathname === `/api/pilots/${setup.pilotId}/managers` &&
        event.startedAtSequence > managerAssignmentStart,
      signal,
      "The manager assignment POST request did not complete.",
    );
    if (managerAssignmentResponse.status !== 200) {
      throw new Error(
        `The synthetic manager assignment returned HTTP ${managerAssignmentResponse.status}.`,
      );
    }
    await waitForApiResponses(
      browser,
      managerAssignmentStart,
      ["/api/pilots", "/api/users"],
      signal,
      "The manager assignment and refreshed user/pilot register did not settle.",
    );
    await waitForBrowser(
      cdp,
      `(() => {
      const rows = [...document.querySelectorAll(${JSON.stringify(assignmentSelector)})]
        .filter((element) => element.querySelector(".assignment-pilot strong")?.innerText.trim()
          === ${JSON.stringify(setup.pilotName)});
      if (rows.length !== 1) return false;
      const row = rows[0];
      const rect = row.getBoundingClientRect();
      const style = getComputedStyle(row);
      const assignedManagers = [...row.querySelectorAll(".assigned-managers .manager-tag")]
        .map((tag) => tag.childNodes[0]?.textContent?.trim() ?? "");
      return assignedManagers.filter((username) => username === ${JSON.stringify(setup.pilot.username)}).length === 1
        && row.getClientRects().length > 0 && style.display !== "none"
        && style.visibility !== "hidden" && rect.width > 0 && rect.height > 0
        && rect.right > 0 && rect.bottom > 0
        && rect.left < innerWidth && rect.top < innerHeight;
    })()`,
      signal,
      "The manager assignment did not refresh with the synthetic PILOT.",
    );
    await capture("admin-manager-assignments-desktop", setup.pilotName);
  });

  await scenario("ADMIN", "edit and delete account", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await assertShell(cdp, "ADMIN", true, signal);
    await visit(cdp, `${FRONTEND_URL}/users`, signal);
    await waitForElementTextIncludes(
      cdp,
      ".page-heading h1",
      "Users & access",
      signal,
      "account edit and delete view",
    );
    const editSelector = `button[aria-label="Edit account ${setup.disposable.username}"]`;
    let guideAdminVisible = false;
    for (let page = 0; page < 100; page += 1) {
      guideAdminVisible = await browserEvaluate(
        cdp,
        `Boolean(document.querySelector(${JSON.stringify(editSelector)})?.getClientRects().length)`,
      );
      if (guideAdminVisible) break;
      const nextState = await browserEvaluate(
        cdp,
        `(() => {
        const button = document.querySelector('.admin-section:first-of-type .pager button[aria-label="Next page"]');
        return button ? { exists: true, disabled: button.disabled } : { exists: false, disabled: true };
      })()`,
      );
      if (!nextState.exists || nextState.disabled) break;
      const pageStart = browser.apiEventSequence;
      await clickWithBrowserInput(
        cdp,
        '.admin-section:first-of-type .pager button[aria-label="Next page"]',
        signal,
      );
      await waitForApiResponses(
        browser,
        pageStart,
        ["/api/users"],
        signal,
        "The account table did not refresh while locating the synthetic guide account.",
      );
    }
    if (!guideAdminVisible) {
      throw new Error(
        "The ADMIN account UI did not expose the synthetic guide account edit control on any page.",
      );
    }

    const deleteSelector = `button[aria-label="Delete account ${setup.disposable.username}"]`;
    const editedName = `${setup.disposable.username}-edited`;
    const editAccountPath = `/api/users/${setup.disposable.userId}`;

    const openEditKeyboard = await focusControlByKeyboard(
      cdp,
      (focus) => focus?.ariaLabel === `Edit account ${setup.disposable.username}`,
      "account edit control",
      signal,
    );
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForVisible(cdp, "#edit-name", "account edit form", signal);
    const editFocusAfterOpen = await readBrowserFocus(cdp);
    if (editFocusAfterOpen?.id !== "edit-name") {
      throw new Error(
        `Opening the account editor did not focus the name field: ${JSON.stringify(editFocusAfterOpen)}.`,
      );
    }
    await typeTextWithBrowserKeyboard(cdp, "#edit-name", editedName);
    const saveFocus = await focusNextByKeyboard(
      cdp,
      (focus) =>
        focus?.tagName === "BUTTON" && focus?.text === "Save changes",
      "account edit Save changes control",
      signal,
    );
    const saveStart = apiEvents.at(-1)?.sequence ?? 0;
    await pressBrowserKey(cdp, "Enter", 13);
    const editResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "PUT" &&
        event.pathname === editAccountPath &&
        event.startedAtSequence > saveStart,
      signal,
      "The account edit PUT request did not complete.",
    );
    if (editResponse.status !== 200) {
      throw new Error(
        `The synthetic guide account edit returned HTTP ${editResponse.status}.`,
      );
    }
    await waitForApiResponses(
      browser,
      saveStart,
      ["/api/users"],
      signal,
      "The account table did not refresh after the synthetic account edit.",
    );
    await waitForBrowser(
      cdp,
      `[...document.querySelectorAll("tbody tr")].some((row) => row.innerText.includes(${JSON.stringify(editedName)}))`,
      signal,
      "The synthetic guide account name did not refresh in the account table.",
    );
    const editSavedFocus = await readBrowserFocus(cdp);

    const reopenEditKeyboard = await focusControlByKeyboard(
      cdp,
      (focus) => focus?.ariaLabel === `Edit account ${setup.disposable.username}`,
      "account edit control for the cancel path",
      signal,
    );
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForVisible(cdp, "#edit-name", "account edit cancel form", signal);
    const editCancelDraftValue = `${editedName}-cancelled`;
    await typeTextWithBrowserKeyboard(cdp, "#edit-name", editCancelDraftValue);
    const editDraftValue = await browserEvaluate(
      cdp,
      `document.querySelector("#edit-name")?.value ?? null`,
    );
    if (editDraftValue !== editCancelDraftValue) {
      throw new Error(
        `The account edit draft did not change before Cancel: ${JSON.stringify(editDraftValue)}.`,
      );
    }
    const cancelStart = browser.apiEventSequence;
    const editCancelFocus = await focusNextByKeyboard(
      cdp,
      (focus) => focus?.isCancel === true,
      "account edit Cancel control",
      signal,
    );
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForBrowser(
      cdp,
      `!document.querySelector("#edit-name")`,
      signal,
      "The account editor did not close after keyboard Cancel.",
    );
    const cancelledEditRequests = apiEvents.filter(
      (event) =>
        event.type === "request" &&
        event.sequence > cancelStart &&
        event.pathname === editAccountPath &&
        event.method === "PUT",
    );
    if (cancelledEditRequests.length) {
      throw new Error(
        "Cancelling the synthetic account edit unexpectedly started a PUT request.",
      );
    }
    await waitForBrowser(
      cdp,
      `document.activeElement?.getAttribute("aria-label") === ${JSON.stringify(`Edit account ${setup.disposable.username}`)}`,
      signal,
      "Cancelling the account edit did not restore focus to the edit control.",
    );
    const editCancelFocusRestored = await readBrowserFocus(cdp);

    const openDeleteCancelKeyboard = await focusControlByKeyboard(
      cdp,
      (focus) => focus?.ariaLabel === `Delete account ${setup.disposable.username}`,
      "account delete control",
      signal,
    );
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForVisible(cdp, ".account-confirm", "account delete confirmation", signal);
    await waitForBrowser(
      cdp,
      `document.activeElement?.matches('.account-confirm button.button-secondary') && document.activeElement?.innerText.trim() === "Cancel"`,
      signal,
      "Opening the account delete confirmation did not focus its Cancel control.",
    );
    const deleteCancelFocus = await readBrowserFocus(cdp);
    const deleteCancelStart = browser.apiEventSequence;
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForBrowser(
      cdp,
      `!document.querySelector(".account-confirm")`,
      signal,
      "The account delete confirmation did not close after keyboard Cancel.",
    );
    const cancelledDeleteRequests = apiEvents.filter(
      (event) =>
        event.type === "request" &&
        event.sequence > deleteCancelStart &&
        event.pathname === editAccountPath &&
        event.method === "DELETE",
    );
    if (cancelledDeleteRequests.length) {
      throw new Error(
        "Cancelling the synthetic account deletion unexpectedly started a DELETE request.",
      );
    }
    await waitForBrowser(
      cdp,
      `document.activeElement?.getAttribute("aria-label") === ${JSON.stringify(`Delete account ${setup.disposable.username}`)}`,
      signal,
      "Cancelling the account deletion did not restore focus to the delete control.",
    );
    const deleteCancelFocusRestored = await readBrowserFocus(cdp);

    const openDeleteConfirmKeyboard = await focusControlByKeyboard(
      cdp,
      (focus) => focus?.ariaLabel === `Delete account ${setup.disposable.username}`,
      "account delete control for the confirmed path",
      signal,
    );
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForVisible(cdp, ".account-confirm", "account delete confirmation", signal);
    await waitForBrowser(
      cdp,
      `document.activeElement?.matches('.account-confirm button.button-secondary') && document.activeElement?.innerText.trim() === "Cancel"`,
      signal,
      "Reopening the account delete confirmation did not focus its Cancel control.",
    );
    const deleteStart = apiEvents.at(-1)?.sequence ?? 0;
    const deleteConfirmFocus = await focusNextByKeyboard(
      cdp,
      (focus) =>
        focus?.tagName === "BUTTON" && focus?.text === "Delete account",
      "account delete confirmation control",
      signal,
    );
    await pressBrowserKey(cdp, "Enter", 13);
    const deleteResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "DELETE" &&
        event.pathname === editAccountPath &&
        event.startedAtSequence > deleteStart,
      signal,
      "The account DELETE request did not complete.",
    );
    if (deleteResponse.status !== 204) {
      throw new Error(
        `The synthetic guide account deletion returned HTTP ${deleteResponse.status}.`,
      );
    }
    await waitForApiResponses(
      browser,
      deleteStart,
      ["/api/users"],
      signal,
      "The account table did not refresh after the synthetic account deletion.",
    );
    await waitForBrowser(
      cdp,
      `![...document.querySelectorAll("tbody tr")].some((row) => row.innerText.includes(${JSON.stringify(setup.disposable.username)}))`,
      signal,
      "The deleted synthetic guide account remained visible after refresh.",
    );

    featureEvidence.push({
      name: "edit and delete account",
      passed: true,
      account: {
        requestPath: editAccountPath,
        editedName,
        editResponseStatus: editResponse.status,
        deleteResponseStatus: deleteResponse.status,
      },
      keyboard: {
        openEdit: {
          inputSequence: openEditKeyboard.inputSequence,
          activation: "Enter",
          focusAfterOpen: editFocusAfterOpen,
        },
        editSave: {
          typedNameWithKeyboard: true,
          typedName: editedName,
          saveFocus: saveFocus.focus,
          saveActivation: "Enter",
          focusAfterSave: editSavedFocus,
        },
        editCancel: {
          draftChangedTo: editDraftValue,
          cancelFocus: editCancelFocus.focus,
          cancelActivation: "Enter",
          requestStartObservedAcrossCancel: cancelledEditRequests.length === 0,
          focusRestoredToEditControl:
            editCancelFocusRestored?.ariaLabel ===
            `Edit account ${setup.disposable.username}`,
        },
        openDeleteCancel: {
          inputSequence: openDeleteCancelKeyboard.inputSequence,
          activation: "Enter",
          dialogCancelFocused: Boolean(deleteCancelFocus?.isCancel),
          cancelActivation: "Enter",
          requestStartObservedAcrossCancel: cancelledDeleteRequests.length === 0,
          focusRestoredToDeleteControl:
            deleteCancelFocusRestored?.ariaLabel ===
            `Delete account ${setup.disposable.username}`,
        },
        openDeleteConfirm: {
          inputSequence: openDeleteConfirmKeyboard.inputSequence,
          activation: "Enter",
          confirmFocus: deleteConfirmFocus.focus,
          confirmActivation: "Enter",
        },
      },
    });
  });

  await scenario("ADMIN", "shared airfield create and edit", async () => {
    let tileFixture = await startSyntheticTileFixture(cdp, browser, {
      failOnceUrl: "https://tile.openstreetmap.org/1/1/0.png",
    });
    const earlierTileResponses = [];
    const earlierTileFixtures = [];
    const tileConsoleStart = browser.mapConsoleFindings.length;
    let tilePolicyReached = false;
    await withSyntheticTilePolicyDiagnostics({
      browser,
      fixtures: () =>
        earlierTileFixtures.includes(tileFixture)
          ? earlierTileFixtures
          : [...earlierTileFixtures, tileFixture],
      stopFixture: () => tileFixture.stop(),
      didReachPolicyCheck: () => tilePolicyReached,
      consoleStart: tileConsoleStart,
      readGeolocation: () =>
        browserEvaluate(
          cdp,
          'Number(window.__flightlogGeolocationCalls ?? sessionStorage.getItem("flightlog.browser-check.geolocation-call-count") ?? 0)',
        ),
      evidenceDir,
      report,
      signal,
      onEvidence: (evidence) => {
        airfieldMapEvidence.tilePolicyFailure = evidence;
      },
    }, async () => {
      const airfieldListStart = apiEvents.length;
      await visit(cdp, `${FRONTEND_URL}/airfields`, signal);
      await waitHeading("Airfields");
      await waitForApiReads(
        airfieldListStart,
        [{ pathname: "/api/airfields" }],
        "ADMIN airfield register",
      );
      await waitForVisible(
        cdp,
        ".page-heading button.button-primary",
        "Add Airfield control",
        signal,
      );
      await assertAirfieldRegister(
        cdp,
        [GUIDE_EXAMPLES.airfields.shared],
        "ADMIN airfield register",
      );

      const overviewStart = browser.apiEventSequence;
      await clickText(cdp, "Map", {
        selector: "button",
        within: ".airfield-view-controls",
      });
      await waitForApiResponses(
        browser,
        overviewStart,
        ["/api/airfields"],
        signal,
        "The complete ADMIN airfield overview did not retrieve its collection.",
      );
      await waitForBrowser(
        cdp,
        `Boolean(document.querySelector('.airfield-overview')
        && (document.querySelector('.airfield-overview .map-state')
          || document.querySelector('.airfield-overview')?.innerText.includes('No airfields are available')))`,
        signal,
        "The complete airfield overview did not reach a visible loading or empty state.",
      );
      if (
        await browserEvaluate(
          cdp,
          'Boolean(document.querySelector(".airfield-overview .map-state"))',
        )
      ) {
        await waitForBrowser(
          cdp,
          'document.querySelector(".airfield-overview .map-state")?.innerText === "Map imagery loaded."',
          signal,
          "The deterministic initial airfield overview tiles did not load.",
        );
      }

      setup.guideAirfieldName = GUIDE_EXAMPLES.airfields.guide.name;
      await click(cdp, ".page-heading button.button-primary");
      await waitForVisible(
        cdp,
        "#airfield-name",
        "airfield creation form",
        signal,
      );
      await setValue(cdp, "#airfield-name", setup.guideAirfieldName);
      const pickerOpenApiSequence = browser.apiEventSequence;
      await clickText(cdp, "Choose coordinates on map", {
        selector: "button",
        within: ".modal-body",
      });
      await waitForVisible(
        cdp,
        '[aria-labelledby="airfield-map-picker-title"]',
        "accessible map picker",
        signal,
      );
      await waitForBrowser(
        cdp,
        'document.querySelector(".map-picker-panel .map-state")?.innerText.includes("Map imagery failed")',
        signal,
        "The deterministic failed tile did not produce an explicit picker imagery state.",
      );
      if (
        (await browserEvaluate(
          cdp,
          'document.querySelector(".map-picker-panel .map-coordinate-readout")?.innerText.trim() !== "No location selected"',
        )) ||
        !(await browserEvaluate(
          cdp,
          'document.querySelector(".map-picker-panel .map-picker-actions button").disabled',
        ))
      ) {
        throw new Error(
          "The unloaded failed picker area was selectable or its world center became a candidate.",
        );
      }
      await clickWithBrowserInput(
        cdp,
        ".map-picker-panel .map-viewport",
        signal,
      );
      if (
        await browserEvaluate(
          cdp,
          'document.querySelector(".map-picker-panel .map-coordinate-readout")?.innerText.trim() !== "No location selected"',
        )
      ) {
        throw new Error(
          "Pointer input selected a location from the failed tile area.",
        );
      }
      await click(cdp, ".map-picker-panel .map-retry");
      await waitForBrowser(
        cdp,
        'document.querySelector(".map-picker-panel .map-state")?.innerText === "Map imagery loaded."',
        signal,
        "The synthetic retry did not load the picker imagery.",
      );
      await clickWithBrowserInput(
        cdp,
        ".map-picker-panel .map-viewport",
        signal,
      );
      const selectedCenter = await browserEvaluate(
        cdp,
        `(() => {
        const text = document.querySelector(".map-picker-panel .map-coordinate-readout")?.innerText ?? "";
        const match = /^Candidate: ([^,]+), (.+)$/u.exec(text);
        return match ? { latitude: Number(match[1]), longitude: Number(match[2]) } : null;
      })()`,
      );
      if (
        !selectedCenter ||
        Math.abs(selectedCenter.latitude - 20) > 0.000001 ||
        Math.abs(selectedCenter.longitude) > 0.000001
      ) {
        throw new Error(
          "A real pointer click at the known world map center did not select its expected coordinates.",
        );
      }
      await clickText(cdp, "Cancel", {
        selector: "button",
        within: ".map-picker-actions",
      });
      await setValue(
        cdp,
        "#airfield-latitude",
        GUIDE_EXAMPLES.airfields.guide.createdCoordinates.latitude,
      );
      await setValue(
        cdp,
        "#airfield-longitude",
        GUIDE_EXAMPLES.airfields.guide.createdCoordinates.longitude,
      );
      await clickText(cdp, "Choose coordinates on map", {
        selector: "button",
        within: ".modal-body",
      });
      await waitForVisible(
        cdp,
        '[aria-labelledby="airfield-map-picker-title"]',
        "accessible map picker",
        signal,
      );
      await waitForBrowser(
        cdp,
        'document.querySelector(".map-picker-panel .map-state")?.innerText === "Map imagery loaded."',
        signal,
        "The Austrian picker imagery did not load.",
      );
      await clickWithBrowserInput(
        cdp,
        ".map-picker-panel .map-viewport",
        signal,
      );
      const selectedAustria = await browserEvaluate(
        cdp,
        `(() => {
        const match = /^Candidate: ([^,]+), (.+)$/u.exec(document.querySelector(".map-picker-panel .map-coordinate-readout")?.innerText ?? "");
        return match ? { latitude: Number(match[1]), longitude: Number(match[2]) } : null;
      })()`,
      );
      if (
        !selectedAustria ||
        Math.abs(
          selectedAustria.latitude -
            GUIDE_EXAMPLES.airfields.guide.createdCoordinates.latitude,
        ) > 0.000001 ||
        Math.abs(
          selectedAustria.longitude -
            GUIDE_EXAMPLES.airfields.guide.createdCoordinates.longitude,
        ) > 0.000001
      ) {
        throw new Error(
          `The Austrian picker point did not match the guide example: ${JSON.stringify(selectedAustria)}.`,
        );
      }
      await waitForNoNewApiRequests(
        browser,
        pickerOpenApiSequence,
        signal,
        "Choosing coordinates started an airfield API request.",
      );
      const pickerScreenshot = await captureTicketEvidence(
        cdp,
        evidenceDir,
        "feature-t9-picker-pointer-selection",
      );
      if (pickerScreenshot)
        airfieldMapEvidence.screenshots.push({
          ...pickerScreenshot,
          state:
            "ADMIN pointer-selected candidate before applying; failed tile recovered by retry.",
        });
      await clickText(cdp, "Use these coordinates", {
        selector: "button",
        within: ".map-picker-actions",
      });
      const appliedForm = await browserEvaluate(
        cdp,
        `(() => ({
        name: document.querySelector("#airfield-name")?.value ?? null,
        latitude: Number(document.querySelector("#airfield-latitude")?.value),
        longitude: Number(document.querySelector("#airfield-longitude")?.value),
        focus: document.activeElement?.innerText?.trim() ?? "",
        pickerOpen: Boolean(document.querySelector('[aria-labelledby="airfield-map-picker-title"]')),
      }))()`,
      );
      if (
        appliedForm.name !== setup.guideAirfieldName ||
        appliedForm.pickerOpen ||
        appliedForm.latitude !== selectedAustria.latitude ||
        appliedForm.longitude !== selectedAustria.longitude ||
        !appliedForm.focus.includes("Choose coordinates on map")
      ) {
        throw new Error(
          "Applying the map point did not preserve the name, numeric coordinates, or invoking-control focus.",
        );
      }
      if (
        apiEvents
          .slice()
          .some(
            (event) =>
              event.type === "request" &&
              event.sequence > pickerOpenApiSequence &&
              ["POST", "PUT"].includes(event.method) &&
              /^\/api\/airfields/u.test(event.pathname),
          )
      ) {
        throw new Error(
          "The picker started an airfield mutation before the Save action.",
        );
      }
      setup.guideAirfieldCoordinates = {
        latitude: appliedForm.latitude,
        longitude: appliedForm.longitude,
      };
      await setValue(cdp, "#airfield-elevation", -42.5);
      await clickWithBrowserInput(
        cdp,
        'input[type="checkbox"][value="CONVENTIONAL"]',
        signal,
      );
      await clickWithBrowserInput(
        cdp,
        'input[type="checkbox"][value="SLOPE_SOARING"]',
        signal,
      );
      await setValue(
        cdp,
        "#airfield-website",
        "https://example.test/t20-field",
      );
      await setValue(cdp, "#airfield-madb", "AT4238");

      await capture("admin-airfield-create-form", setup.guideAirfieldName);
      const airfieldCreationStart = apiEvents.at(-1)?.sequence ?? 0;
      await clickText(cdp, "Save airfield", {
        selector: 'form.modal-body button[type="submit"]',
        exact: true,
      });
      await waitForBrowser(
        cdp,
        `location.pathname === "/airfields"
        && !document.querySelector(".modal-backdrop")`,
        signal,
        "Saving the airfield did not close the parent editor.",
      );
      await waitForApiResponses(
        browser,
        airfieldCreationStart,
        ["/api/airfields"],
        signal,
        "The UI-created airfield and its refreshed register did not complete.",
      );
      const createdAirfieldResponse = apiEvents.findLast(
        (event) =>
          event.type === "response" &&
          event.startedAtSequence > airfieldCreationStart &&
          event.method === "POST" &&
          event.pathname === "/api/airfields" &&
          event.status === 201,
      );
      const createdAirfieldRequest = apiEvents.findLast(
        (event) =>
          event.type === "request" &&
          event.method === "POST" &&
          event.pathname === "/api/airfields",
      );
      const guideCreateCoordinates = setup.guideAirfieldCoordinates;
      if (
        !createdAirfieldResponse ||
        !createdAirfieldRequest?.airfieldRequestSummary ||
        createdAirfieldRequest.airfieldRequestSummary.name !==
          setup.guideAirfieldName ||
        createdAirfieldRequest.airfieldRequestSummary.latitude !==
          guideCreateCoordinates.latitude ||
        createdAirfieldRequest.airfieldRequestSummary.longitude !==
          guideCreateCoordinates.longitude ||
        createdAirfieldRequest.airfieldRequestSummary.elevationMeters !== -42.5 ||
        JSON.stringify(createdAirfieldRequest.airfieldRequestSummary.types) !==
          JSON.stringify(["CONVENTIONAL", "SLOPE_SOARING"]) ||
        createdAirfieldRequest.airfieldRequestSummary.websiteUrl !==
          "https://example.test/t20-field" ||
        createdAirfieldRequest.airfieldRequestSummary.madbId !==
          "AT4238"
      ) {
        throw new Error(
          `The airfield was not created with the exact fictional example coordinate JSON body: ${JSON.stringify(
            {
              expectedName: setup.guideAirfieldName,
              expectedCoordinates: guideCreateCoordinates,
              observed: createdAirfieldRequest?.airfieldRequestSummary ?? null,
            },
          )}.`,
        );
      }
      const createdAirfieldRow = await browserEvaluate(
        cdp,
        `(() => {
        const rows = [...document.querySelectorAll(".data-table tbody tr")].filter((row) =>
          row.querySelector("a.table-link")?.innerText.trim() === ${JSON.stringify(setup.guideAirfieldName)});
        if (rows.length !== 1) return null;
        const href = rows[0].querySelector("a.table-link")?.getAttribute("href") ?? "";
        const cells = [...rows[0].querySelectorAll("td")].map((cell) => cell.innerText.trim());
        return { href, cells };
      })()`,
      );
      if (
        !createdAirfieldRow?.href ||
        !createdAirfieldRow.cells.some(
          (value) => Number(value) === guideCreateCoordinates.latitude,
        ) ||
        !createdAirfieldRow.cells.some(
          (value) => Number(value) === guideCreateCoordinates.longitude,
        )
      ) {
        throw new Error(
          "The refreshed airfield register did not display the saved synthetic numeric coordinates.",
        );
      }
      setup.guideAirfieldId = Number(
        new URL(createdAirfieldRow.href, FRONTEND_URL).pathname
          .split("/")
          .at(-1),
      );
      await waitForBrowser(
        cdp,
        `new URLSearchParams(location.search).get("view") === "map"
        && [...document.querySelectorAll(".airfield-map-locations li")]
          .some((item) => item.innerText.includes(${JSON.stringify(`record ${setup.guideAirfieldId}`)})
            && item.innerText.includes(${JSON.stringify(setup.guideAirfieldName)}))`,
        signal,
        "The active complete map did not refresh with the newly saved record.",
      );
      await waitForBrowser(
        cdp,
        `Boolean([...document.querySelectorAll(".map-marker")].find((marker) =>
        marker.getAttribute("aria-label")?.includes(${JSON.stringify(`record ${setup.guideAirfieldId}`)})))`,
        signal,
        "The new airfield is absent from the complete overview marker set.",
      );
      await waitForBrowser(
        cdp,
        'document.querySelector(".airfield-overview .map-state")?.innerText === "Map imagery loaded."',
        signal,
        "The refreshed overview map tiles did not load.",
      );
      const overviewScreenshot = await captureTicketEvidence(
        cdp,
        evidenceDir,
        "feature-t9-admin-complete-overview",
      );
      if (overviewScreenshot)
        airfieldMapEvidence.screenshots.push({
          ...overviewScreenshot,
          state:
            "ADMIN complete map view with saved marker and all-record chooser.",
        });
      airfieldMapEvidence.adminCreateAndEdit = {
        createdId: setup.guideAirfieldId,
        createdName: setup.guideAirfieldName,
        pickerSelectedCoordinates: selectedAustria,
        createdCoordinates: guideCreateCoordinates,
        createRequest: createdAirfieldRequest.airfieldRequestSummary,
        selectedView: "map",
        page: await browserEvaluate(
          cdp,
          'Number(new URLSearchParams(location.search).get("page") || "0")',
        ),
      };

      await clickText(cdp, "List", {
        selector: "button",
        within: ".airfield-view-controls",
      });
      await waitForElementTextIncludes(
        cdp,
        ".data-table",
        setup.guideAirfieldName,
        signal,
        "created airfield register row",
      );
      await assertAirfieldRegister(
        cdp,
        [
          GUIDE_EXAMPLES.airfields.shared,
          {
            name: setup.guideAirfieldName,
            coordinates: guideCreateCoordinates,
          },
        ],
        "ADMIN airfield capture",
      );
      await capture(
        "admin-airfields-register-desktop",
        setup.guideAirfieldName,
      );
      await clickText(cdp, "Map", {
        selector: "button",
        within: ".airfield-view-controls",
      });
      await waitForBrowser(
        cdp,
        'document.querySelector(".airfield-overview .map-state")?.innerText === "Map imagery loaded."',
        signal,
        "The complete overview did not return after switching views.",
      );
      const detailReadStart = apiEvents.length;
      await clickWithBrowserInput(
        cdp,
        `button.map-marker[aria-label^=${JSON.stringify(`Airfield ${setup.guideAirfieldName},`)}]`,
        signal,
      );
      await waitForBrowser(
        cdp,
        `location.pathname === ${JSON.stringify(`/airfields/${setup.guideAirfieldId}`)}`,
        signal,
        "The uniquely identified overview marker did not open its correct airfield record.",
      );
      await waitHeading(setup.guideAirfieldName);
      await waitForBrowser(
        cdp,
        'document.querySelector(".airfield-detail-map .map-state")?.innerText === "Map imagery loaded."',
        signal,
        "The ADMIN airfield detail map did not load its synthetic tiles.",
      );
      const detailCoordinates = await browserEvaluate(
        cdp,
        `(() => {
        const marker = document.querySelector(".map-marker-static");
        const label = marker?.getAttribute("aria-label") ?? "";
        const point = / at (-?[\\d.]+), (-?[\\d.]+)$/u.exec(label);
        const links = [...document.querySelectorAll(".airfield-metadata a")].map((link) => ({
          text: link.innerText.trim(),
          href: link.getAttribute("href"),
          target: link.getAttribute("target"),
          rel: link.getAttribute("rel"),
        }));
        return {
          marker: label,
          point: point ? { latitude: Number(point[1]), longitude: Number(point[2]) } : null,
          exactFields: [...document.querySelectorAll(".detail-grid .detail-cell")].map((cell) => ({
            label: cell.querySelector("span")?.textContent?.trim() ?? "",
            value: cell.querySelector("strong")?.innerText.trim() ?? "",
          })),
          links,
        };
      })()`,
      );
      if (
        detailCoordinates.point?.latitude !== guideCreateCoordinates.latitude ||
        detailCoordinates.point?.longitude !==
          guideCreateCoordinates.longitude ||
        !detailCoordinates.exactFields.some(
          (field) =>
            field.label === "Latitude" &&
            Number(field.value) === guideCreateCoordinates.latitude,
        ) ||
        !detailCoordinates.exactFields.some(
          (field) =>
            field.label === "Longitude" &&
            Number(field.value) === guideCreateCoordinates.longitude,
        ) ||
        !detailCoordinates.exactFields.some(
          (field) => field.label === "Elevation" && field.value.includes("-42.5"),
        ) ||
        !detailCoordinates.exactFields.some(
          (field) =>
            field.label === "Flying types" &&
            field.value.includes("Conventional") &&
            field.value.includes("Slope Soaring"),
        ) ||
        !detailCoordinates.links.some(
          (link) =>
            link.href === "https://example.test/t20-field" &&
            link.target === "_blank" &&
            link.rel.includes("noopener") &&
            link.rel.includes("noreferrer"),
        ) ||
        !detailCoordinates.links.some(
          (link) =>
            link.href ===
              "https://ma-db.com/airfield/4238" &&
            link.target === "_blank" &&
            link.rel.includes("noopener") &&
            link.rel.includes("noreferrer"),
        ) ||
        browser.madbRequests.length !== 0
      ) {
        throw new Error(
          `The read-only detail map marker disagreed with its saved fictional city-area coordinates: ${JSON.stringify(detailCoordinates)}; expected ${JSON.stringify(guideCreateCoordinates)}.`,
        );
      }
      await waitForApiReads(
        detailReadStart,
        [{ pathname: `/api/airfields/${setup.guideAirfieldId}` }],
        "ADMIN airfield detail",
      );
      const noWriteBeforeEdit = apiEvents.filter(
        (event) =>
          event.type === "request" &&
          event.sequence > airfieldCreationStart &&
          ["POST", "PUT"].includes(event.method) &&
          /^\/api\/airfields/u.test(event.pathname),
      ).length;
      if (noWriteBeforeEdit !== 1)
        throw new Error(
          "Opening and reading airfield maps introduced a mutation request.",
        );

      await clickText(cdp, "Edit details");
      await waitForVisible(
        cdp,
        "#edit-airfield-name",
        "airfield edit form",
        signal,
      );
      const metadataDraft = await browserEvaluate(
        cdp,
        `(() => ({
          elevation: document.querySelector("#edit-airfield-elevation")?.value ?? null,
          types: [...document.querySelectorAll('input[type="checkbox"]:checked')].map((input) => input.value).sort(),
          website: document.querySelector("#edit-airfield-website")?.value ?? null,
          madbId: document.querySelector("#edit-airfield-madb")?.value ?? null,
        }))()`,
      );
      if (
        metadataDraft.elevation !== "-42.5" ||
        JSON.stringify(metadataDraft.types) !==
          JSON.stringify(["CONVENTIONAL", "SLOPE_SOARING"]) ||
        metadataDraft.website !== "https://example.test/t20-field" ||
        metadataDraft.madbId !== "AT4238"
      ) {
        throw new Error(
          `The edit form did not initialize from persisted metadata: ${JSON.stringify(metadataDraft)}.`,
        );
      }
      await setValue(cdp, "#edit-airfield-elevation", 99);
      await clickWithBrowserInput(
        cdp,
        "#edit-airfield-madb",
        signal,
      );
      await pressBrowserKey(cdp, "Tab", 9);
      await waitForBrowser(
        cdp,
        'document.activeElement?.textContent?.trim() === "Cancel"',
        signal,
        "Keyboard navigation did not reach the metadata edit cancel control.",
      );
      const metadataCancelSequence = browser.apiEventSequence;
      await pressBrowserKey(cdp, "Enter", 13);
      await waitForBrowser(
        cdp,
        '!document.querySelector("#edit-airfield-name")',
        signal,
        "Keyboard-cancelling the metadata edit did not discard its draft.",
      );
      await waitForBrowser(
        cdp,
        'document.activeElement?.textContent?.trim() === "Edit details"',
        signal,
        "Keyboard-cancelling the metadata edit did not restore focus to its invoker.",
      );
      if (
        apiEvents.some(
          (event) =>
            event.type === "request" &&
            event.sequence > metadataCancelSequence &&
            ["POST", "PUT"].includes(event.method) &&
            event.pathname === `/api/airfields/${setup.guideAirfieldId}`,
        )
      ) {
        throw new Error(
          "Keyboard-cancelling the metadata draft unexpectedly mutated the airfield.",
        );
      }
      if (browser.madbRequests.length !== 0) {
        throw new Error("Viewing a MADB ID unexpectedly fetched external data.");
      }

      await clickText(cdp, "Edit details");
      await waitForVisible(
        cdp,
        "#edit-airfield-name",
        "airfield edit form after cancelling draft",
        signal,
      );
      await setValue(
        cdp,
        "#edit-airfield-latitude",
        GUIDE_EXAMPLES.airfields.guide.editedCoordinates.latitude,
      );
      await setValue(
        cdp,
        "#edit-airfield-longitude",
        GUIDE_EXAMPLES.airfields.guide.editedCoordinates.longitude,
      );
      await capture("admin-airfield-edit-form", setup.guideAirfieldName);
      const updateStart = apiEvents.at(-1)?.sequence ?? 0;
      const updateReadStart = apiEvents.length;
      await clickText(cdp, "Save changes");
      await waitForApiResponses(
        browser,
        updateStart,
        [`/api/airfields/${setup.guideAirfieldId}`],
        signal,
        "The numeric airfield update and authoritative refresh did not complete.",
      );
      await waitForApiReads(
        updateReadStart,
        [{ pathname: `/api/airfields/${setup.guideAirfieldId}` }],
        "Updated ADMIN airfield detail refresh",
      );
      await waitForElementTextIncludes(
        cdp,
        ".page-heading h1",
        setup.guideAirfieldName,
        signal,
        "saved airfield name",
      );
      await waitForElementTextIncludes(
        cdp,
        ".detail-grid",
        String(GUIDE_EXAMPLES.airfields.guide.editedCoordinates.latitude),
        signal,
        "saved fictional Austrian airfield latitude",
      );
      await waitForElementTextIncludes(
        cdp,
        ".detail-grid",
        String(GUIDE_EXAMPLES.airfields.guide.editedCoordinates.longitude),
        signal,
        "saved fictional Austrian airfield longitude",
      );
      await waitForBrowser(
        cdp,
        `document.querySelector(".map-marker-static")?.getAttribute("aria-label")
        ?.includes(${JSON.stringify(`${GUIDE_EXAMPLES.airfields.guide.editedCoordinates.latitude}, ${GUIDE_EXAMPLES.airfields.guide.editedCoordinates.longitude}`)})`,
        signal,
        "The detail map marker did not refresh from the authoritative updated airfield record.",
      );
      setup.guideAirfieldCoordinates = {
        ...GUIDE_EXAMPLES.airfields.guide.editedCoordinates,
      };
      await waitForBrowser(
        cdp,
        'document.querySelector(".airfield-detail-map .map-state")?.innerText === "Map imagery loaded."',
        signal,
        "The updated detail map tile view did not settle.",
      );

      await tileFixture.stop();
      earlierTileResponses.push(...tileFixture.responses);
      earlierTileFixtures.push(tileFixture);
      await cdp.send("Network.clearBrowserCache");
      await visit(cdp, detailPath("airfields", setup.guideAirfieldId), signal);
      await waitHeading(setup.guideAirfieldName);
      await waitForBrowser(
        cdp,
        'document.querySelector(".airfield-detail-map .map-state")?.innerText === "Map imagery loaded."',
        signal,
        "The public map tiles did not settle for the ADMIN airfield guide capture.",
      );
      await capture("admin-airfield-record-desktop", setup.guideAirfieldName);

      await scenario(
        "PILOT",
        "capture the permitted Airfields register",
        async () => {
          await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
          await assertShell(cdp, "PILOT", false, signal);
          const pilotAirfieldsStart = apiEvents.length;
          await visit(cdp, `${FRONTEND_URL}/airfields`, signal);
          await waitHeading("Airfields");
          await waitForApiReads(
            pilotAirfieldsStart,
            [{ pathname: "/api/airfields" }],
            "PILOT Airfields register",
          );
          await waitForElementTextIncludes(
            cdp,
            ".data-table",
            setup.guideAirfieldName,
            signal,
            "PILOT guide airfield register row",
          );
          await assertAirfieldRegister(
            cdp,
            [
              GUIDE_EXAMPLES.airfields.shared,
              {
                name: setup.guideAirfieldName,
                coordinates: setup.guideAirfieldCoordinates,
              },
            ],
            "PILOT airfield capture",
          );
          await capture(
            "pilot-airfields-register-desktop",
            setup.guideAirfieldName,
            {
              namedControl: {
                name: "Add Airfield",
                expectedCount: 1,
                viewportExpectedCount: 1,
                label: "PILOT airfield create control",
              },
            },
          );
        },
      );

      await scenario(
        "VIEWER",
        "capture the read-only real and fictional Austrian airfields",
        async () => {
          await signIn(cdp, FRONTEND_URL, setup.viewer, signal);
          await assertShell(cdp, "VIEWER", false, signal);
          await cdp.send("Network.clearBrowserCache");
          const viewerAirfieldsStart = apiEvents.length;
          await visit(cdp, `${FRONTEND_URL}/airfields`, signal);
          await waitHeading("Airfields");
          await waitForApiReads(
            viewerAirfieldsStart,
            [{ pathname: "/api/airfields" }],
            "VIEWER Airfields register",
          );
          await waitForElementTextIncludes(
            cdp,
            ".data-table",
            setup.guideAirfieldName,
            signal,
            "VIEWER guide airfield register row",
          );
          await assertAirfieldRegister(
            cdp,
            [
              GUIDE_EXAMPLES.airfields.shared,
              {
                name: GUIDE_EXAMPLES.airfields.guide.name,
                coordinates: GUIDE_EXAMPLES.airfields.guide.editedCoordinates,
              },
            ],
            "VIEWER airfield capture",
          );
          await capture(
            "viewer-airfields-register-desktop",
            setup.guideAirfieldName,
            {
              namedControl: {
                name: "Add Airfield",
                expectedCount: 0,
                viewportExpectedCount: 0,
                label: "VIEWER airfield create control",
              },
            },
          );
          await clickRecordLinkAcrossPages(
            browser,
            setup.guideAirfieldName,
            signal,
          );
          await waitHeading(setup.guideAirfieldName);
          await waitForElementTextIncludes(
            cdp,
            ".detail-grid",
            String(GUIDE_EXAMPLES.airfields.guide.editedCoordinates.latitude),
            signal,
            "VIEWER fictional Graz-area latitude",
          );
          await waitForElementTextIncludes(
            cdp,
            ".detail-grid",
            String(GUIDE_EXAMPLES.airfields.guide.editedCoordinates.longitude),
            signal,
            "VIEWER fictional Graz-area longitude",
          );
          await waitForBrowser(
            cdp,
            'document.querySelector(".airfield-detail-map .map-state")?.innerText === "Map imagery loaded."',
            signal,
            "The public map tiles did not settle for the VIEWER airfield guide capture.",
          );
          await assertViewerReadOnly();
          await capture(
            "viewer-airfield-record-desktop",
            setup.guideAirfieldName,
          );
        },
      );

      tileFixture = await startSyntheticTileFixture(cdp, browser);
      await signIn(cdp, FRONTEND_URL, setup.admin, signal);
      await visit(cdp, `${FRONTEND_URL}/airfields?view=map`, signal);
      await waitHeading("Airfields");
      await waitForBrowser(
        cdp,
        'document.querySelector(".airfield-overview .map-state")?.innerText === "Map imagery loaded."',
        signal,
        "The map overview did not settle before restoring the guide airfield detail context.",
      );
      await clickWithBrowserInput(
        cdp,
        `button.map-marker[aria-label^=${JSON.stringify(`Airfield ${setup.guideAirfieldName},`)}]`,
        signal,
      );
      await waitForBrowser(
        cdp,
        `location.pathname === ${JSON.stringify(`/airfields/${setup.guideAirfieldId}`)}`,
        signal,
        "The guide airfield detail did not reopen from its map marker.",
      );
      await waitHeading(setup.guideAirfieldName);
      setup.guideAirfieldComment = `Feature-T9 preserved airfield comment ${randomBytes(6).toString("hex")}`;
      const commentStart = browser.apiEventSequence;
      await setValue(cdp, "#comment-text", setup.guideAirfieldComment);
      await clickText(cdp, "Add comment", {
        selector: '.comment-form button[type="submit"]',
        exact: true,
      });
      const commentResponse = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.method === "POST" &&
          event.pathname ===
            `/api/airfields/${setup.guideAirfieldId}/comments` &&
          event.startedAtSequence > commentStart,
        signal,
        "The synthetic airfield comment POST did not complete.",
      );
      if (commentResponse.status !== 201) {
        throw new Error(
          `The synthetic airfield comment was not created (HTTP ${commentResponse.status}).`,
        );
      }
      await waitForBrowser(
        cdp,
        `(() => [...document.querySelectorAll(".detail-lower-grid .activity-item .activity-copy span")]
        .filter((element) => element.innerText.trim() === ${JSON.stringify(setup.guideAirfieldComment)}).length === 1)()`,
        signal,
        "The exact synthetic airfield comment was not rendered after creation.",
      );

      await clickText(cdp, "Back to airfields");
      await waitForBrowser(
        cdp,
        `location.pathname === "/airfields"
        && new URLSearchParams(location.search).get("view") === "map"`,
        signal,
        "Returning from detail did not preserve Map view and its route context.",
      );
      await waitForBrowser(
        cdp,
        'document.querySelector(".airfield-overview .map-state")?.innerText === "Map imagery loaded."',
        signal,
        "The preserved complete overview did not reload after detail navigation.",
      );
      const commentReturnReadStart = apiEvents.length;
      await clickWithBrowserInput(
        cdp,
        `button.map-marker[aria-label^=${JSON.stringify(`Airfield ${setup.guideAirfieldName},`)}]`,
        signal,
      );
      await waitForBrowser(
        cdp,
        `location.pathname === ${JSON.stringify(`/airfields/${setup.guideAirfieldId}`)}`,
        signal,
        "Map navigation did not reopen the commented airfield detail.",
      );
      await waitForApiReads(
        commentReturnReadStart,
        [{ pathname: `/api/airfields/${setup.guideAirfieldId}/comments` }],
        "Commented airfield detail refresh",
      );
      await waitForBrowser(
        cdp,
        `(() => [...document.querySelectorAll(".detail-lower-grid .activity-item .activity-copy span")]
        .filter((element) => element.innerText.trim() === ${JSON.stringify(setup.guideAirfieldComment)}).length === 1)()`,
        signal,
        "The exact existing airfield comment was not visible after map/detail navigation.",
      );
      airfieldMapEvidence.airfieldCommentPreservation = {
        airfieldId: setup.guideAirfieldId,
        comment: setup.guideAirfieldComment,
        creationStatus: commentResponse.status,
        listRefreshedAfterMapNavigation: true,
        exactCommentVisibleAfterNavigation: true,
      };
      await clickText(cdp, "Back to airfields");
      await waitForBrowser(
        cdp,
        `location.pathname === "/airfields"
        && new URLSearchParams(location.search).get("view") === "map"`,
        signal,
        "Returning from the commented detail did not preserve the map overview.",
      );
      await waitForBrowser(
        cdp,
        'document.querySelector(".airfield-overview .map-state")?.innerText === "Map imagery loaded."',
        signal,
        "The map overview did not settle after the commented detail navigation.",
      );

      const cancelDraft = {
        name: "Airfield draft survives picker cancel",
        latitude: "0",
        longitude: "0",
      };
      await click(cdp, ".page-heading button.button-primary");
      await waitForVisible(
        cdp,
        "#airfield-name",
        "second airfield draft form",
        signal,
      );
      await setValue(cdp, "#airfield-name", cancelDraft.name);
      await setValue(cdp, "#airfield-latitude", cancelDraft.latitude);
      await setValue(cdp, "#airfield-longitude", cancelDraft.longitude);
      const chooser = await browserEvaluate(
        cdp,
        `(() => {
        const buttons = [...document.querySelectorAll(".modal-body button")]
          .filter((button) => button.innerText.trim() === "Choose coordinates on map");
        if (buttons.length !== 1) return false;
        buttons[0].focus();
        return document.activeElement === buttons[0];
      })()`,
      );
      if (!chooser)
        throw new Error(
          "The picker invoking control did not have unique focus for keyboard activation.",
        );
      await pressBrowserKey(cdp, "Enter", 13);
      await waitForVisible(
        cdp,
        '[aria-labelledby="airfield-map-picker-title"]',
        "keyboard-opened map picker",
        signal,
      );
      await waitForBrowser(
        cdp,
        'document.querySelector(".map-picker-panel .map-state")?.innerText === "Map imagery loaded."',
        signal,
        "The keyboard-opened picker imagery did not load.",
      );
      const originalCandidate = await browserEvaluate(
        cdp,
        'document.querySelector(".map-picker-panel .map-coordinate-readout")?.innerText.trim() ?? ""',
      );
      await dragWithBrowserInput(
        cdp,
        ".map-picker-panel .map-viewport",
        42,
        24,
        signal,
      );
      if (
        (await browserEvaluate(
          cdp,
          'document.querySelector(".map-picker-panel .map-coordinate-readout")?.innerText.trim() ?? ""',
        )) !== originalCandidate
      ) {
        throw new Error(
          "Dragging the map accidentally changed the existing coordinate candidate.",
        );
      }
      const focusedMap = await browserEvaluate(
        cdp,
        `(() => {
        const map = document.querySelector(".map-picker-panel .map-viewport");
        map?.focus();
        return document.activeElement === map;
      })()`,
      );
      if (!focusedMap)
        throw new Error(
          "The keyboard map pan target did not receive browser focus.",
        );
      const zoomBeforeKey = await browserEvaluate(
        cdp,
        'Number(document.querySelector(".map-picker-panel .map-tile")?.getAttribute("src")?.split("/").at(-3) ?? -1)',
      );
      await pressBrowserKey(cdp, "=", 187, "Equal");
      await waitForBrowser(
        cdp,
        `Number(document.querySelector(".map-picker-panel .map-tile")?.getAttribute("src")?.split("/").at(-3) ?? -1)
        === ${zoomBeforeKey + 1}`,
        signal,
        "The map plus key did not zoom the focused picker.",
      );
      await waitForBrowser(
        cdp,
        'document.querySelector(".map-picker-panel .map-state")?.innerText === "Map imagery loaded."',
        signal,
        "The keyboard-zoomed picker imagery did not load.",
      );
      await pressBrowserKey(cdp, "ArrowRight", 39);
      await waitForBrowser(
        cdp,
        'document.querySelector(".map-picker-panel .map-state")?.innerText === "Map imagery loaded."',
        signal,
        "The keyboard-panned picker imagery did not load.",
      );
      await pressBrowserKey(cdp, "Enter", 13);
      const keyboardCandidate = await browserEvaluate(
        cdp,
        'document.querySelector(".map-picker-panel .map-coordinate-readout")?.innerText.trim() ?? ""',
      );
      if (
        !keyboardCandidate.startsWith("Candidate:") ||
        keyboardCandidate === originalCandidate
      ) {
        throw new Error(
          "Actual browser ArrowRight and Enter input did not pan and select the new map center.",
        );
      }
      const cancelApiStart = browser.apiEventSequence;
      await pressBrowserKey(cdp, "Escape", 27);
      await waitForBrowser(
        cdp,
        `!document.querySelector('[aria-labelledby="airfield-map-picker-title"]')
        && Boolean(document.querySelector("#airfield-name"))`,
        signal,
        "Escape did not close only the nested picker.",
      );
      await waitForNoNewApiRequests(
        browser,
        cancelApiStart,
        signal,
        "The keyboard-cancelled picker started a new airfield API request.",
      );
      const cancelledDraft = await browserEvaluate(
        cdp,
        `(() => ({
        name: document.querySelector("#airfield-name")?.value ?? null,
        latitude: document.querySelector("#airfield-latitude")?.value ?? null,
        longitude: document.querySelector("#airfield-longitude")?.value ?? null,
        focus: document.activeElement?.innerText?.trim() ?? "",
        parentOpen: Boolean(document.querySelector('[aria-labelledby="editor-title-airfields"]')),
      }))()`,
      );
      if (
        cancelledDraft.name !== cancelDraft.name ||
        cancelledDraft.latitude !== cancelDraft.latitude ||
        cancelledDraft.longitude !== cancelDraft.longitude ||
        !cancelledDraft.parentOpen ||
        !cancelledDraft.focus.includes("Choose coordinates on map")
      ) {
        throw new Error(
          "Escape did not preserve the parent draft and restore focus to the picker trigger.",
        );
      }
      airfieldMapEvidence.keyboardCancel.push({
        inputSequence: [
          "focus Choose coordinates on map",
          "Enter",
          "ArrowRight",
          "Enter",
          "Escape",
        ],
        viewport: await browserEvaluate(
          cdp,
          "({ width: innerWidth, height: innerHeight, deviceScaleFactor: devicePixelRatio })",
        ),
        focusAfterCancel: cancelledDraft.focus,
        parentDraftPreserved: true,
        newApiRequests: 0,
      });

      await clickText(cdp, "Choose coordinates on map", {
        selector: "button",
        within: ".modal-body",
      });
      await waitForBrowser(
        cdp,
        'document.querySelector(".map-picker-panel .map-state")?.innerText === "Map imagery loaded."',
        signal,
        "The reopened map picker imagery did not load.",
      );
      await clickWithBrowserInput(
        cdp,
        ".map-picker-panel .map-viewport",
        signal,
      );
      await clickText(cdp, "Cancel", {
        selector: "button",
        within: ".map-picker-actions",
      });
      await waitForBrowser(
        cdp,
        '!document.querySelector("[aria-labelledby=\\"airfield-map-picker-title\\"]")',
        signal,
        "The map picker Cancel action did not close the nested dialog.",
      );
      if (
        !(await browserEvaluate(
          cdp,
          'document.activeElement?.innerText?.includes("Choose coordinates on map") ?? false',
        ))
      ) {
        throw new Error(
          "The picker Cancel button did not restore focus to its invoking control.",
        );
      }
      const afterCancelButton = await browserEvaluate(
        cdp,
        `(() => ({
        name: document.querySelector("#airfield-name")?.value ?? null,
        latitude: document.querySelector("#airfield-latitude")?.value ?? null,
        longitude: document.querySelector("#airfield-longitude")?.value ?? null,
      }))()`,
      );
      if (
        afterCancelButton.name !== cancelDraft.name ||
        afterCancelButton.latitude !== cancelDraft.latitude ||
        afterCancelButton.longitude !== cancelDraft.longitude
      ) {
        throw new Error(
          "The map picker Cancel button changed the pre-picker airfield draft.",
        );
      }
      await clickText(cdp, "Choose coordinates on map", {
        selector: "button",
        within: ".modal-body",
      });
      await waitForBrowser(
        cdp,
        'document.querySelector(".map-picker-panel .map-state")?.innerText === "Map imagery loaded."',
        signal,
        "The map picker did not reopen before Close cancellation.",
      );
      await clickText(cdp, "Select map center", {
        selector: "button",
        within: ".map-picker-panel .map-picker-actions",
      });
      if (
        !(await browserEvaluate(
          cdp,
          'document.querySelector(".map-picker-panel .map-coordinate-readout")?.innerText.startsWith("Candidate:") ?? false',
        ))
      ) {
        throw new Error(
          "The keyboard-reachable Select map center action did not produce a candidate.",
        );
      }
      const closeApiStart = browser.apiEventSequence;
      await click(cdp, 'button[aria-label="Close map picker"]');
      await waitForBrowser(
        cdp,
        '!document.querySelector("[aria-labelledby=\\"airfield-map-picker-title\\"]")',
        signal,
        "The map picker close control did not close the picker.",
      );
      if (
        !(await browserEvaluate(
          cdp,
          'document.activeElement?.innerText?.includes("Choose coordinates on map") ?? false',
        ))
      ) {
        throw new Error(
          "The picker close control did not restore focus to its invoking control.",
        );
      }
      await waitForNoNewApiRequests(
        browser,
        closeApiStart,
        signal,
        "The picker close control started an airfield API request.",
      );
      await clickText(cdp, "Cancel", {
        selector: ".modal-body .form-actions button",
        exact: true,
      });
      await waitForBrowser(
        cdp,
        '!document.querySelector(".modal-backdrop")',
        signal,
        "The parent airfield editor did not cancel independently after picker cancellation.",
      );
      if (
        apiEvents.some(
          (event) =>
            event.type === "request" &&
            event.method === "POST" &&
            event.pathname === "/api/airfields" &&
            event.airfieldRequestSummary?.name === cancelDraft.name,
        )
      ) {
        throw new Error(
          "Cancelling the picker or parent creation form created an airfield.",
        );
      }
      await waitForNoNewApiRequests(
        browser,
        cancelApiStart,
        signal,
        "Cancelling the parent form started an airfield API request.",
      );
      airfieldMapEvidence.adminCreateAndEdit.cancelledDraft = afterCancelButton;
      airfieldMapEvidence.adminCreateAndEdit.authoritativeEdit = {
        latitude: 42.5,
        longitude: -73.25,
      };

      const dprChecks = [];
      try {
        for (const [dpr, width] of [
          [1, 1100],
          [2, 900],
          [3, 700],
        ]) {
          await cdp.send("Emulation.setDeviceMetricsOverride", {
            width,
            height: 900,
            deviceScaleFactor: dpr,
            mobile: false,
          });
          await click(cdp, ".page-heading button.button-primary");
          await waitForVisible(
            cdp,
            "#airfield-name",
            "DPR keyboard draft",
            signal,
          );
          const name = `Synthetic keyboard DPR ${dpr}`;
          await setValue(cdp, "#airfield-name", name);
          await clickText(cdp, "Choose coordinates on map", {
            selector: "button",
            within: ".modal-body",
          });
          await waitForBrowser(
            cdp,
            'document.querySelector(".map-picker-panel .map-state")?.innerText === "Map imagery loaded."',
            signal,
            "DPR picker tiles did not load.",
          );
          if (
            !(await browserEvaluate(
              cdp,
              `(() => {
            const element = document.querySelector(".map-picker-panel .map-viewport");
            element?.focus(); return document.activeElement === element;
          })()`,
            ))
          )
            throw new Error("DPR map did not receive keyboard focus.");
          await pressBrowserKey(cdp, "ArrowRight", 39);
          await pressBrowserKey(cdp, "=", 187, "Equal");
          await waitForBrowser(
            cdp,
            'document.querySelector(".map-picker-panel .map-state")?.innerText === "Map imagery loaded."',
            signal,
            "DPR transformed map tiles did not load.",
          );
          await pressBrowserKey(cdp, "Enter", 13);
          const candidate = await browserEvaluate(
            cdp,
            `(() => {
            const text = document.querySelector(".map-coordinate-readout")?.innerText ?? "";
            const match = /^Candidate: ([^,]+), (.+)$/u.exec(text);
            return match ? { latitude: Number(match[1]), longitude: Number(match[2]) } : null;
          })()`,
          );
          // At zoom 1, an 80 CSS-pixel pan is 80/512 of a full longitude revolution.
          if (
            !candidate ||
            Math.abs(candidate.latitude - 20) > 0.000001 ||
            Math.abs(candidate.longitude - -56.25) > 0.000001
          ) {
            throw new Error(
              `Unexpected DPR ${dpr} keyboard candidate: ${JSON.stringify(candidate)}`,
            );
          }
          await pressBrowserKey(cdp, "ArrowLeft", 37);
          await waitForBrowser(
            cdp,
            'document.querySelector(".map-picker-panel .map-state")?.innerText === "Map imagery loaded."',
            signal,
            "DPR second pan tiles did not load.",
          );
          const beforeResize = await browserEvaluate(
            cdp,
            `(() => {
            const v = document.querySelector(".map-picker-panel .map-viewport")?.getBoundingClientRect();
            const m = document.querySelector(".map-picker-panel .map-candidate");
            return { width: v?.width, markerLeft: m?.style.left };
          })()`,
          );
          await cdp.send("Page.bringToFront");
          await cdp.send("Emulation.setDeviceMetricsOverride", {
            width: width + 20,
            height: 900,
            deviceScaleFactor: dpr,
            mobile: false,
          });
          await browserEvaluate(
            cdp,
            "new Promise((resolve) => requestAnimationFrame(() => resolve(true)))",
          );
          const resizedReady = `(() => {
            const viewport = document.querySelector(".map-picker-panel .map-viewport")?.getBoundingClientRect();
            const marker = document.querySelector(".map-picker-panel .map-candidate")?.getBoundingClientRect();
            return innerWidth === ${width + 20} && viewport && marker
              && Math.abs((marker.left + marker.right - viewport.left - viewport.right) / 2 + 80) <= 1
              && document.querySelector(".map-picker-panel .map-state")?.innerText === "Map imagery loaded.";
          })()`;
          try {
            await waitForBrowser(
              cdp,
              resizedReady,
              signal,
              "Resized DPR map did not settle.",
            );
          } catch (error) {
            const diagnostic = await browserEvaluate(
              cdp,
              `(() => {
              const v = document.querySelector(".map-picker-panel .map-viewport")?.getBoundingClientRect();
              const m = document.querySelector(".map-picker-panel .map-candidate")?.getBoundingClientRect();
              return { width: innerWidth, dpr: devicePixelRatio, visibility: document.visibilityState, viewportWidth: v?.width,
                markerLeft: document.querySelector(".map-picker-panel .map-candidate")?.style.left,
                dx: v && m ? (m.left + m.right - v.left - v.right) / 2 : null,
                state: document.querySelector(".map-picker-panel .map-state")?.innerText };
            })()`,
            );
            throw new Error(
              `Resized DPR ${dpr} map did not settle: before ${JSON.stringify(beforeResize)}, after ${JSON.stringify(diagnostic)}; ${error.message}`,
            );
          }
          const geometry = await browserEvaluate(
            cdp,
            `(() => {
            const viewport = document.querySelector(".map-picker-panel .map-viewport")?.getBoundingClientRect();
            const marker = document.querySelector(".map-picker-panel .map-candidate")?.getBoundingClientRect();
            return viewport && marker ? { dpr: devicePixelRatio, width: innerWidth,
              dx: (marker.left + marker.right) / 2 - (viewport.left + viewport.right) / 2,
              dy: (marker.top + marker.bottom) / 2 - (viewport.top + viewport.bottom) / 2 } : null;
          })()`,
          );
          if (
            !geometry ||
            geometry.dpr !== dpr ||
            geometry.width !== width + 20 ||
            Math.abs(geometry.dx + 80) > 1 ||
            Math.abs(geometry.dy) > 1
          ) {
            throw new Error(
              `DPR ${dpr} marker center disagreed with independent CSS-pixel projection: ${JSON.stringify(geometry)}`,
            );
          }
          dprChecks.push({
            candidate,
            geometry,
            input: ["ArrowRight", "=", "Enter", "ArrowLeft"],
          });
          if (dpr === 1) {
            const focusApply = await browserEvaluate(
              cdp,
              `(() => {
              const button = document.querySelector(".map-picker-actions button.button-primary");
              button?.focus(); return document.activeElement === button && !button.disabled;
            })()`,
            );
            if (!focusApply)
              throw new Error("Keyboard apply control was not focusable.");
            await pressBrowserKey(cdp, "Enter", 13);
            await waitForBrowser(
              cdp,
              '!document.querySelector("[aria-labelledby=\\"airfield-map-picker-title\\"]")',
              signal,
              "Keyboard apply did not close the picker.",
            );
            const draft = await browserEvaluate(
              cdp,
              `(() => ({
              name: document.querySelector("#airfield-name")?.value,
              latitude: Number(document.querySelector("#airfield-latitude")?.value),
              longitude: Number(document.querySelector("#airfield-longitude")?.value),
              focus: document.activeElement?.innerText?.trim(),
            }))()`,
            );
            if (
              draft.name !== name ||
              draft.latitude !== candidate.latitude ||
              draft.longitude !== candidate.longitude ||
              !draft.focus?.includes("Choose coordinates on map")
            )
              throw new Error("Keyboard apply changed the draft or focus.");
            const requestStart = browser.apiEventSequence;
            if (
              !(await browserEvaluate(
                cdp,
                `(() => {
              const button = document.querySelector("form.modal-body button[type=submit]");
              button?.focus(); return document.activeElement === button && !button.disabled;
            })()`,
              ))
            )
              throw new Error("Keyboard save control was not focusable.");
            await pressBrowserKey(cdp, "Enter", 13);
            await waitForBrowser(
              cdp,
              '!document.querySelector(".modal-backdrop")',
              signal,
              "Keyboard save did not close the form.",
            );
            await waitForApiResponses(
              browser,
              requestStart,
              ["/api/airfields"],
              signal,
              "Keyboard save did not complete.",
            );
            const request = apiEvents.findLast(
              (event) =>
                event.type === "request" &&
                event.sequence > requestStart &&
                event.method === "POST" &&
                event.pathname === "/api/airfields",
            );
            if (
              !request?.airfieldRequestSummary ||
              request.airfieldRequestSummary.name !== name ||
              request.airfieldRequestSummary.latitude !== candidate.latitude ||
              request.airfieldRequestSummary.longitude !==
                candidate.longitude ||
              JSON.stringify(request.airfieldRequestSummary.keys) !==
                JSON.stringify([
                  "elevationMeters",
                  "latitude",
                  "longitude",
                  "madbId",
                  "name",
                  "types",
                  "websiteUrl",
                ]) ||
              request.airfieldRequestSummary.elevationMeters !== null ||
              JSON.stringify(request.airfieldRequestSummary.types) !== "[]" ||
              request.airfieldRequestSummary.websiteUrl !== null ||
              request.airfieldRequestSummary.madbId !== null
            )
              throw new Error(
                "Keyboard save JSON did not match the candidate.",
              );
            dprChecks.at(-1).keyboardSave = {
              draft,
              request: request.airfieldRequestSummary,
              input: [
                "focus Use these coordinates",
                "Enter",
                "focus Save airfield",
                "Enter",
              ],
            };
          } else {
            await click(cdp, 'button[aria-label="Close map picker"]');
            await clickText(cdp, "Cancel", {
              selector: ".modal-body .form-actions button",
              exact: true,
            });
          }
        }
      } finally {
        await cdp.send("Emulation.clearDeviceMetricsOverride").catch(() => {});
      }
      airfieldMapEvidence.dprKeyboardProjection = dprChecks;

      const mobileApiStart = browser.apiEventSequence;
      try {
        await cdp.send("Emulation.setDeviceMetricsOverride", {
          width: 390,
          height: 844,
          deviceScaleFactor: 3,
          mobile: false,
        });
        await cdp.send("Emulation.setTouchEmulationEnabled", {
          enabled: true,
          maxTouchPoints: 1,
        });
        await click(cdp, ".page-heading button.button-primary");
        await waitForVisible(
          cdp,
          "#airfield-name",
          "mobile airfield draft form",
          signal,
        );
        await setValue(cdp, "#airfield-name", "Mobile touch picker draft");
        await clickText(cdp, "Choose coordinates on map", {
          selector: "button",
          within: ".modal-body",
        });
        await waitForBrowser(
          cdp,
          'document.querySelector(".map-picker-panel .map-state")?.innerText === "Map imagery loaded."',
          signal,
          "The mobile touch picker map did not load.",
        );
        const mobileViewport = await browserEvaluate(
          cdp,
          `(() => {
          const selectors = [".map-zoom-controls", ".map-privacy-notice", ".map-attribution",
            ".map-coordinate-readout", ".map-picker-actions"];
          return {
            viewport: { width: innerWidth, height: innerHeight, deviceScaleFactor: devicePixelRatio },
            controls: selectors.map((selector) => {
              const element = document.querySelector(selector);
              const rect = element?.getBoundingClientRect();
              const style = element ? getComputedStyle(element) : null;
              return Boolean(element && rect && rect.width > 0 && rect.height > 0
                && rect.left >= 0 && rect.top >= 0 && rect.right <= innerWidth && rect.bottom <= innerHeight
                && style?.display !== "none" && style?.visibility !== "hidden");
            }),
            documentScrollLock: getComputedStyle(document.documentElement).overflow === "hidden"
              || getComputedStyle(document.body).overflow === "hidden",
            panelScrollable: (() => {
              const panel = document.querySelector(".map-picker-panel");
              return Boolean(panel && getComputedStyle(panel).overflowY !== "visible"
                && panel.scrollHeight > panel.clientHeight);
            })(),
            panelGeometry: (() => {
              const panel = document.querySelector(".map-picker-panel");
              const rect = panel?.getBoundingClientRect();
              return panel && rect ? {
                top: rect.top, bottom: rect.bottom, height: rect.height,
                clientHeight: panel.clientHeight, scrollHeight: panel.scrollHeight,
                overflowY: getComputedStyle(panel).overflowY,
              } : null;
            })(),
            actionsRect: (() => {
              const rect = document.querySelector(".map-picker-actions")?.getBoundingClientRect();
              return rect ? { top: rect.top, bottom: rect.bottom, height: rect.height } : null;
            })(),
          };
        })()`,
        );
        const mobileScreenshot = await captureTicketEvidence(
          cdp,
          evidenceDir,
          "feature-t9-picker-mobile-controls",
        );
        if (mobileScreenshot)
          airfieldMapEvidence.screenshots.push({
            ...mobileScreenshot,
            state:
              "ADMIN mobile viewport before a touch selection, with visible picker controls.",
          });
        if (
          mobileViewport.viewport.width > 560 ||
          mobileViewport.viewport.deviceScaleFactor !== 3 ||
          mobileViewport.controls.slice(0, 4).some((visible) => !visible) ||
          mobileViewport.documentScrollLock
        ) {
          throw new Error(
            `The mobile map picker controls, attribution, readout, or actions were clipped or locked: ${JSON.stringify(mobileViewport)}.`,
          );
        }
        const touch = await tapWithBrowserTouch(
          cdp,
          ".map-picker-panel .map-viewport",
          signal,
        );
        const touchCandidate = await browserEvaluate(
          cdp,
          'document.querySelector(".map-picker-panel .map-coordinate-readout")?.innerText.trim() ?? ""',
        );
        if (!touchCandidate.startsWith("Candidate:")) {
          throw new Error(
            "A real browser touch did not select the loaded map location.",
          );
        }
        await browserEvaluate(
          cdp,
          `(() => {
          const panel = document.querySelector(".map-picker-panel");
          if (panel) panel.scrollTop = panel.scrollHeight;
          return true;
        })()`,
        );
        await waitForBrowser(
          cdp,
          `(() => {
          const actions = document.querySelector(".map-picker-panel .map-picker-actions");
          const rect = actions?.getBoundingClientRect();
          return Boolean(actions && rect && rect.top >= 0 && rect.bottom <= innerHeight);
        })()`,
          signal,
          "The mobile picker could not scroll its actions into view.",
        );
        const touchScreenshot = await captureTicketEvidence(
          cdp,
          evidenceDir,
          "feature-t9-picker-mobile-touch-selection",
        );
        if (touchScreenshot)
          airfieldMapEvidence.screenshots.push({
            ...touchScreenshot,
            state:
              "ADMIN mobile viewport after a touch-pointer selection and scrolling the picker actions into view.",
          });
        await clickWithBrowserInput(
          cdp,
          ".map-picker-panel .map-picker-actions button:nth-of-type(2)",
          signal,
        );
        await waitForBrowser(
          cdp,
          '!document.querySelector("[aria-labelledby=\\"airfield-map-picker-title\\"]")',
          signal,
          "The mobile picker Cancel action did not close the picker.",
        );
        if (
          await browserEvaluate(
            cdp,
            `document.querySelector("#airfield-latitude")?.value !== ""
          || document.querySelector("#airfield-longitude")?.value !== ""`,
          )
        ) {
          throw new Error(
            "The mobile picker Cancel action wrote its candidate into the form.",
          );
        }
        await clickText(cdp, "Cancel", {
          selector: ".modal-body .form-actions button",
          exact: true,
        });
        await waitForBrowser(
          cdp,
          '!document.querySelector(".modal-backdrop")',
          signal,
          "The mobile parent airfield draft did not close after picker cancellation.",
        );
        await waitForNoNewApiRequests(
          browser,
          mobileApiStart,
          signal,
          "The mobile picker and draft cancellation started an airfield API request.",
        );
        airfieldMapEvidence.mobileTouch = {
          viewport: mobileViewport.viewport,
          touch: {
            input: "Browser PointerEvent(pointerType=touch)",
            x: touch.x,
            y: touch.y,
          },
          candidateReadout: touchCandidate,
          controlsVisible: mobileViewport.controls.slice(0, 4).every(Boolean),
          actionsVisibleAfterDialogScroll: true,
          pageScrollLock: mobileViewport.documentScrollLock,
          cancelledWithoutMutation: true,
        };
      } finally {
        await cdp
          .send("Emulation.setTouchEmulationEnabled", { enabled: false })
          .catch(() => {});
        await cdp.send("Emulation.clearDeviceMetricsOverride").catch(() => {});
      }

      const polarAirfieldName = "Synthetic Manual Polar Field";
      const polarCreateStart = browser.apiEventSequence;
      await click(cdp, ".page-heading button.button-primary");
      await waitForVisible(
        cdp,
        "#airfield-name",
        "polar airfield draft form",
        signal,
      );
      await setValue(cdp, "#airfield-name", polarAirfieldName);
      await setValue(cdp, "#airfield-latitude", "90");
      await setValue(cdp, "#airfield-longitude", "-180");
      await waitForElementTextIncludes(
        cdp,
        ".map-coverage-message",
        "outside Web Mercator imagery coverage",
        signal,
        "manual polar coordinate coverage notice",
      );
      const polarDraft = await browserEvaluate(
        cdp,
        `({
        name: document.querySelector("#airfield-name")?.value ?? "",
        latitude: Number(document.querySelector("#airfield-latitude")?.value),
        longitude: Number(document.querySelector("#airfield-longitude")?.value),
        coverage: document.querySelector(".map-coverage-message")?.innerText ?? "",
      })`,
      );
      if (
        polarDraft.name !== polarAirfieldName ||
        polarDraft.latitude !== 90 ||
        polarDraft.longitude !== -180 ||
        !polarDraft.coverage.includes("can be saved")
      ) {
        throw new Error(
          "The manual polar draft did not preserve its exact numeric values and coverage explanation.",
        );
      }
      if (
        apiEvents.some(
          (event) =>
            event.type === "request" &&
            event.sequence > polarCreateStart &&
            ["POST", "PUT"].includes(event.method) &&
            /^\/api\/airfields/u.test(event.pathname),
        )
      ) {
        throw new Error(
          "Entering manual polar coordinates started an airfield mutation before Save.",
        );
      }
      await clickText(cdp, "Save airfield", {
        selector: 'form.modal-body button[type="submit"]',
        exact: true,
      });
      await waitForBrowser(
        cdp,
        `location.pathname === "/airfields"
        && !document.querySelector(".modal-backdrop")`,
        signal,
        "The manually entered polar airfield did not save through the normal form.",
      );
      await waitForApiResponses(
        browser,
        polarCreateStart,
        ["/api/airfields"],
        signal,
        "The manually entered polar airfield and refreshed complete map did not complete.",
      );
      const polarFallback = await browserEvaluate(
        cdp,
        `(() => {
        const item = [...document.querySelectorAll(".airfield-map-fallback li")]
          .find((entry) => entry.innerText.includes(${JSON.stringify(polarAirfieldName)}));
        const link = item?.querySelector("a[href^='/airfields/']");
        return {
          text: item?.innerText ?? "",
          href: link?.getAttribute("href") ?? "",
          markerCount: [...document.querySelectorAll(".airfield-overview .map-marker")]
            .filter((marker) => marker.getAttribute("aria-label")?.includes(${JSON.stringify(polarAirfieldName)})).length,
        };
      })()`,
      );
      const polarId = Number(
        new URL(polarFallback.href, FRONTEND_URL).pathname.split("/").at(-1),
      );
      if (
        !polarFallback.href ||
        !polarFallback.text.includes("90, -180") ||
        !polarFallback.text.includes(polarAirfieldName) ||
        polarFallback.markerCount !== 0 ||
        !/^\/airfields\/\d+$/u.test(
          new URL(polarFallback.href, FRONTEND_URL).pathname,
        )
      ) {
        throw new Error(
          "The saved polar record was omitted, moved/clamped, or not linked in the complete coverage fallback.",
        );
      }
      await clickWithBrowserInput(
        cdp,
        `.airfield-map-fallback a[href^=${JSON.stringify(`/airfields/${polarId}`)}]`,
        signal,
      );
      await waitHeading(polarAirfieldName);
      await waitForElementTextIncludes(
        cdp,
        ".airfield-detail-map .map-coverage-message",
        "outside Web Mercator imagery coverage",
        signal,
        "stored polar detail coverage notice",
      );
      const polarDetail = await browserEvaluate(
        cdp,
        `({
        exactValues: [...document.querySelectorAll(".detail-grid .detail-cell")].map((cell) => ({
          label: cell.querySelector("span")?.textContent?.trim() ?? "",
          value: cell.querySelector("strong")?.textContent?.trim() ?? "",
        })),
        markerCount: document.querySelectorAll(".airfield-detail-map .map-marker-static").length,
      })`,
      );
      if (
        !polarDetail.exactValues.some(
          (field) => field.label === "Latitude" && field.value === "90",
        ) ||
        !polarDetail.exactValues.some(
          (field) => field.label === "Longitude" && field.value === "-180",
        ) ||
        polarDetail.markerCount !== 0
      ) {
        throw new Error(
          "The stored polar detail did not retain exact coordinates without a false map marker.",
        );
      }
      await clickText(cdp, "Back to airfields");
      await waitForBrowser(
        cdp,
        `location.pathname === "/airfields"
        && new URLSearchParams(location.search).get("view") === "map"`,
        signal,
        "Returning from the polar detail lost map overview mode.",
      );
      airfieldMapEvidence.manualPolar = {
        draft: {
          latitude: polarDraft.latitude,
          longitude: polarDraft.longitude,
        },
        savedRecord: polarFallback.text,
        linkedRecord: polarFallback.href,
        detailCoordinates: { latitude: 90, longitude: -180 },
        omittedFromMercatorMarkers: true,
        coverageMessages: true,
      };

      const browserTileRequests = browser.tileRequests;
      const allTileResponses = [
        ...earlierTileResponses,
        ...tileFixture.responses,
      ];
      tilePolicyReached = true;
      assertSyntheticTilePolicy({
        browser,
        fixtures: [...earlierTileFixtures, tileFixture],
        consoleStart: tileConsoleStart,
      });
      const failedRequests = allTileResponses.filter(
        (response) => response.status === 503,
      );
      if (
        failedRequests.length !== 1 ||
        failedRequests[0].url !== "https://tile.openstreetmap.org/1/1/0.png" ||
        !allTileResponses.some(
          (response) =>
            response.status === 200 && response.url === failedRequests[0].url,
        )
      ) {
        throw new Error(
          "The deterministic tile failure and same-URL retry did not both occur.",
        );
      }
      const geolocationCalls = await browserEvaluate(
        cdp,
        'Number(window.__flightlogGeolocationCalls ?? sessionStorage.getItem("flightlog.browser-check.geolocation-call-count") ?? 0)',
      );
      if (geolocationCalls !== 0)
        throw new Error(
          "The airfield map called the browser device-location API.",
        );
      airfieldMapEvidence.syntheticTileResponses = allTileResponses.map(
        (response) => ({
          url: response.url,
          status: response.status,
          referrerOriginOnly: response.referrerOriginOnly,
          credentialsPresent: response.credentialsPresent,
        }),
      );
      airfieldMapEvidence.tilePrivacy = {
        observedRequests: browserTileRequests.length,
        hostPathZoomAndOriginReferrerValid: true,
        credentialsAndPointOrNameParametersAbsent: true,
        geocodingRequests: 0,
      };
      airfieldMapEvidence.geolocationCalls = geolocationCalls;
      airfieldMapEvidence.roleReads.push({
        role: "ADMIN",
        canReadOverviewAndDetail: true,
        canCreateAndEdit: true,
        mapWritesBeyondSave: 0,
      });
    });
  });

  await scenario("ADMIN", "airfield-share-keyboard-grant-cancel-revoke", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await visit(cdp, `${FRONTEND_URL}/airfields`, signal);
    await waitHeading("Airfields");
    const keyboardViewport = await browserEvaluate(
      cdp,
      "({ width: innerWidth, height: innerHeight, devicePixelRatio })",
    );
    const name = `Feature T22 private share ${setup.pilot.username}`;
    await click(cdp, ".page-heading button.button-primary");
    await waitForVisible(cdp, "#airfield-name", "T22 private airfield form", signal);
    await setValue(cdp, "#airfield-name", name);
    await setValue(cdp, "#airfield-latitude", "45.25");
    await setValue(cdp, "#airfield-longitude", "13.75");
    await browserEvaluate(
      cdp,
      `(() => {
        const select = document.querySelector("#airfield-visibility");
        select.value = "PRIVATE";
        select.dispatchEvent(new Event("input", { bubbles: true }));
        select.dispatchEvent(new Event("change", { bubbles: true }));
      })()`,
    );
    if (
      !(await browserEvaluate(
        cdp,
        'document.querySelector("#airfield-visibility")?.value === "PRIVATE"',
      ))
    ) {
      throw new Error("The T22 browser fixture did not select a private airfield.");
    }
    const createStart = browser.apiEventSequence;
    await clickText(cdp, "Save airfield", {
      selector: 'form.modal-body button[type="submit"]',
      exact: true,
    });
    await waitForApiResponses(
      browser,
      createStart,
      ["/api/airfields"],
      signal,
      "The synthetic private T22 airfield did not save.",
    );
    const createResponse = apiEvents.find(
      (event) =>
        event.type === "response" &&
        event.startedAtSequence > createStart &&
        event.method === "POST" &&
        event.pathname === "/api/airfields" &&
        event.status === 201,
    );
    if (!createResponse)
      throw new Error("The T22 private airfield creation did not return 201.");
    const opened = await clickRecordLinkAcrossPages(browser, name, signal);
    const airfieldId = Number(opened.path.split("/").at(-1));
    const shareSelector = "#airfield-share-pilot";
    await waitForVisible(cdp, shareSelector, "T22 share recipient selector", signal);
    await waitForBrowser(
      cdp,
      `(() => {
        const select = document.querySelector(${JSON.stringify(shareSelector)});
        return [...(select?.options ?? [])].some((option) =>
          option.value === ${JSON.stringify(String(setup.pilotId))}
          && option.textContent.trim() === ${JSON.stringify(`${setup.pilotName} · profile ${setup.pilotId}`)});
      })()`,
      signal,
      "The synthetic recipient was not loaded across the share selector pages.",
    );
    const selectRecipientWithKeyboard = async () => {
      const option = await browserEvaluate(
        cdp,
        `(() => {
          const select = document.querySelector(${JSON.stringify(shareSelector)});
          const matches = [...(select?.options ?? [])].map((item, index) => ({ item, index }))
            .filter(({ item }) => item.value === ${JSON.stringify(String(setup.pilotId))});
          return matches.length === 1 ? {
            index: matches[0].index,
            label: matches[0].item.textContent.trim(),
            disabled: select.disabled,
          } : { count: matches.length };
        })()`,
      );
      if (!option || option.count || option.disabled || option.index < 1)
        throw new Error("The unique enabled synthetic share recipient was unavailable.");
      const keyboardFocus = await focusNextByKeyboard(
        cdp,
        (focus) => focus.tagName === "SELECT" && focus.id === shareSelector.slice(1),
        "T22 share recipient selector",
        signal,
      );
      for (const character of setup.pilotName)
        await pressBrowserKey(cdp, character, character.toUpperCase().charCodeAt(0));
      const observed = await browserEvaluate(
        cdp,
        `(() => {
          const select = document.querySelector(${JSON.stringify(shareSelector)});
          return {
            focused: document.activeElement === select,
            value: select.value,
            label: select.selectedOptions[0]?.textContent.trim(),
            optionCount: select.options.length,
          };
        })()`,
      );
      if (
        !observed.focused ||
        observed.value !== String(setup.pilotId) ||
        observed.label !== option.label
      ) {
        throw new Error(
          `Actual browser keyboard input did not select the synthetic recipient: ${JSON.stringify({ observed, keyboardFocus })}; expected ${JSON.stringify({ id: String(setup.pilotId), label: option.label, typedName: setup.pilotName })}.`,
        );
      }
      return {
        ...observed,
        focusTraversal: keyboardFocus,
        typeaheadInputSequence: [...setup.pilotName].map((character) =>
          character === " " ? "Space" : character,
        ),
      };
    };
    const moveToFocusedButton = async (label) => {
      await pressBrowserKey(cdp, "Tab", 9);
      const focused = await readBrowserFocus(cdp);
      if (!focused?.text?.includes(label))
        throw new Error(`Keyboard Tab did not focus the ${label} control.`);
      return { ...focused, inputSequence: ["Tab"] };
    };

    const cancelSelection = await selectRecipientWithKeyboard();
    const cancelStart = browser.apiEventSequence;
    const cancelGrantFocus = await moveToFocusedButton("Grant view access");
    const cancelButtonFocus = await moveToFocusedButton("Cancel");
    await pressBrowserKey(cdp, " ", 32);
    try {
      await waitForBrowser(
        cdp,
        `document.activeElement?.id === ${JSON.stringify(shareSelector.slice(1))}
        && document.querySelector(${JSON.stringify(shareSelector)})?.value === "0"`,
        signal,
        "Keyboard Cancel did not clear the draft and restore focus to the selector.",
      );
    } catch (error) {
      const afterCancel = await browserEvaluate(
        cdp,
        `(() => ({
          activeId: document.activeElement?.id ?? null,
          activeText: document.activeElement?.innerText?.trim() ?? "",
          selectedValue: document.querySelector(${JSON.stringify(shareSelector)})?.value ?? null,
          cancelButtonPresent: [...document.querySelectorAll("button")].some((button) => button.innerText.trim() === "Cancel"),
        }))()`,
      );
      throw new Error(
        `${error instanceof Error ? error.message : String(error)} ${JSON.stringify(afterCancel)}`,
      );
    }
    const cancelAfter = await browserEvaluate(
      cdp,
      `(() => ({
        focusedId: document.activeElement?.id ?? null,
        selectedValue: document.querySelector(${JSON.stringify(shareSelector)})?.value ?? null,
      }))()`,
    );
    if (
      cancelAfter.focusedId !== shareSelector.slice(1) ||
      cancelAfter.selectedValue !== "0"
    )
      throw new Error(`Keyboard Cancel left the wrong focus or selection: ${JSON.stringify(cancelAfter)}.`);
    await waitForNoNewApiRequests(
      browser,
      cancelStart,
      signal,
      "Keyboard Cancel started a request.",
    );
    const cancelledRequests = apiEvents.filter(
      (event) =>
        event.type === "request" &&
        event.sequence > cancelStart &&
        event.pathname === `/api/airfields/${airfieldId}/shares`,
    );
    if (cancelledRequests.length !== 0)
      throw new Error("Keyboard Cancel started a share request.");

    const grantSelection = await selectRecipientWithKeyboard();
    const grantStart = browser.apiEventSequence;
    const grantFocus = await moveToFocusedButton("Grant view access");
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForApiResponses(
      browser,
      grantStart,
      [`/api/airfields/${airfieldId}/shares`],
      signal,
      "Keyboard grant did not complete its share request.",
    );
    const grantResponse = apiEvents.find(
      (event) =>
        event.type === "response" &&
        event.startedAtSequence > grantStart &&
        event.method === "POST" &&
        event.pathname === `/api/airfields/${airfieldId}/shares`,
    );
    if (!grantResponse || grantResponse.status !== 200)
      throw new Error("Keyboard grant did not return the required 200 response.");
    await waitForElementTextIncludes(
      cdp,
      '[aria-label="Shared pilot profiles"]',
      setup.pilotName,
      signal,
      "authoritative T22 shared recipient",
    );

    await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
    const sharedReadStart = browser.apiEventSequence;
    await visit(cdp, `${FRONTEND_URL}/airfields/${airfieldId}`, signal);
    await waitForElementTextIncludes(
      cdp,
      ".detail-heading",
      name,
      signal,
      "shared recipient private airfield detail",
    );
    await waitForApiResponses(
      browser,
      sharedReadStart,
      [`/api/airfields/${airfieldId}`],
      signal,
      "The shared recipient's airfield read did not finish.",
    );
    const permissionState = await browserEvaluate(
      cdp,
      `(() => ({
        title: document.querySelector(".detail-heading")?.innerText ?? "",
        editControls: [...document.querySelectorAll("button")].filter((button) =>
          button.innerText.includes("Edit details") || button.innerText.includes("Edit airfield")),
        shareSelector: Boolean(document.querySelector("#airfield-share-pilot")),
        shareHeading: Boolean(document.querySelector("#airfield-shares-title")),
        editButtonCount: [...document.querySelectorAll("button")].filter((button) =>
          /edit details|edit airfield|grant view access|revoke access/i.test(button.innerText)).length,
      }))()`,
    );
    const sharedGet = apiEvents.find(
      (event) =>
        event.type === "response" &&
        event.startedAtSequence > sharedReadStart &&
        event.method === "GET" &&
        event.pathname === `/api/airfields/${airfieldId}`,
    );
    if (
      sharedGet?.status !== 200 ||
      !permissionState.title.includes(name) ||
      permissionState.editControls.length !== 0 ||
      permissionState.editButtonCount !== 0 ||
      permissionState.shareSelector ||
      permissionState.shareHeading
    ) {
      throw new Error(`The shared recipient had incorrect read-only controls: ${JSON.stringify(permissionState)}.`);
    }

    let sharedMapStatus = null;
    let viewerMapStatus = null;
    const tileFixture = await startSyntheticTileFixture(cdp, browser);
    try {
      const sharedMapStart = browser.apiEventSequence;
      await visit(cdp, `${FRONTEND_URL}/airfields?view=map`, signal);
      await waitForBrowser(
        cdp,
        `document.querySelector(".airfield-map-locations")?.innerText.includes(${JSON.stringify(name)})`,
        signal,
        "The shared recipient's complete map omitted the explicitly shared private field.",
      );
      await waitForApiResponses(
        browser,
        sharedMapStart,
        ["/api/airfields"],
        signal,
        "The shared recipient's map airfield read did not complete.",
      );
      const sharedMapText = await browserEvaluate(
        cdp,
        'document.querySelector(".airfield-map-locations")?.innerText ?? ""',
      );
      if (!sharedMapText.includes(name))
        throw new Error("The shared recipient's map did not render the field in its location list.");
      const sharedMapResponse = apiEvents.find(
        (event) =>
          event.type === "response" &&
          event.startedAtSequence > sharedMapStart &&
          event.method === "GET" &&
          event.pathname === "/api/airfields",
      );
      if (sharedMapResponse?.status !== 200)
        throw new Error("The shared recipient's map airfield list did not return 200.");
      sharedMapStatus = sharedMapResponse.status;

      await signIn(cdp, FRONTEND_URL, setup.viewer, signal);
      const viewerMapStart = browser.apiEventSequence;
      await visit(cdp, `${FRONTEND_URL}/airfields?view=map`, signal);
      await waitForApiResponses(
        browser,
        viewerMapStart,
        ["/api/airfields"],
        signal,
        "The unrelated viewer's map airfield read did not complete.",
      );
      await waitForBrowser(
        cdp,
        `!document.querySelector(".airfield-map-locations")?.innerText.includes(${JSON.stringify(name)})`,
        signal,
        "An unrelated VIEWER's complete map leaked the private shared field.",
      );
      const viewerMap = await browserEvaluate(
        cdp,
        `(() => ({
          locations: document.querySelector(".airfield-map-locations")?.innerText ?? "",
          markers: [...document.querySelectorAll(".airfield-overview .map-marker")].length,
        }))()`,
      );
      const viewerMapResponse = apiEvents.find(
        (event) =>
          event.type === "response" &&
          event.startedAtSequence > viewerMapStart &&
          event.method === "GET" &&
          event.pathname === "/api/airfields",
      );
      if (viewerMapResponse?.status !== 200 || viewerMap.locations.includes(name))
        throw new Error("The unrelated viewer's map locations leaked the private field.");
      viewerMapStatus = viewerMapResponse.status;
      featureEvidence.push({
        name: "airfield-share-map-visibility",
        passed: true,
        sharedPilot: {
          listStatus: sharedMapResponse.status,
          sharedPrivateAirfieldVisible: true,
        },
        unrelatedViewer: {
          listStatus: viewerMapResponse.status,
          sharedPrivateAirfieldAbsent: true,
        },
      });
    } finally {
      await tileFixture.stop();
    }

    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await visit(cdp, `${FRONTEND_URL}/airfields/${airfieldId}`, signal);
    await waitForVisible(
      cdp,
      `[aria-label="Revoke access for ${setup.pilotName}"]`,
      "T22 recipient revoke control",
      signal,
    );
    const revokeSelector = `[aria-label="Revoke access for ${setup.pilotName}"]`;
    await browserEvaluate(cdp, `document.querySelector(${JSON.stringify(shareSelector)})?.focus(); true`);
    await pressBrowserKey(cdp, "Tab", 9);
    const revokeFocus = await readBrowserFocus(cdp);
    if (revokeFocus?.ariaLabel !== `Revoke access for ${setup.pilotName}`)
      throw new Error("Keyboard revoke could not focus the accessible recipient control.");
    const revokeButtonState = await browserEvaluate(
      cdp,
      `(() => {
        const button = document.querySelector(${JSON.stringify(revokeSelector)});
        return {
          focused: document.activeElement === button,
          disabled: button?.disabled ?? null,
          tagName: button?.tagName ?? null,
        };
      })()`,
    );
    if (!revokeButtonState.focused || revokeButtonState.disabled || revokeButtonState.tagName !== "BUTTON")
      throw new Error(`The enabled revoke button was not the actual keyboard focus: ${JSON.stringify(revokeButtonState)}.`);
    await browserEvaluate(
      cdp,
      `(() => {
        window.__t22RevokeClickEvents = [];
        document.querySelector(${JSON.stringify(revokeSelector)}).addEventListener("click", (event) => {
          window.__t22RevokeClickEvents.push({ trusted: event.isTrusted, activeElement: document.activeElement?.getAttribute("aria-label") ?? document.activeElement?.tagName ?? null });
        });
        return true;
      })()`,
    );
    const revokeStart = browser.apiEventSequence;
    const revokeActivationKey = await activateRevokeWithKeyboard(cdp, signal);
    const revokeInputState = await browserEvaluate(
      cdp,
      `(() => ({
        activeLabel: document.activeElement?.getAttribute("aria-label") ?? null,
        clickEvents: window.__t22RevokeClickEvents ?? [],
      }))()`,
    );
    if (!revokeInputState.clickEvents.some((event) => event.trusted
      && event.activeElement === `Revoke access for ${setup.pilotName}`))
      throw new Error(`Keyboard input did not produce a trusted click on the focused revoke button: ${JSON.stringify({ revokeFocus, revokeButtonState, revokeInputState, revokeActivationKey })}.`);
    const revokePath = `/api/airfields/${airfieldId}/shares/${setup.pilotId}`;
    const revokeRequest = await waitForApiEvent(
      browser,
      (event) => event.type === "request" && event.sequence > revokeStart
        && event.method === "DELETE" && event.pathname === revokePath,
      signal,
      "Keyboard revoke did not start its DELETE request.",
    );
    const revokeResponseEvent = await waitForApiEvent(
      browser,
      (event) => event.type === "response"
        && event.startedAtSequence === revokeRequest.sequence
        && event.pathname === revokePath,
      signal,
      "Keyboard revoke did not receive its DELETE response.",
    );
    const revokeResponse = revokeResponseEvent;
    if (!revokeResponse || revokeResponse.status !== 204)
      throw new Error("Keyboard revoke did not return the required 204 response.");
    await waitForBrowser(
      cdp,
      `!document.querySelector(${JSON.stringify(`[aria-label="Revoke access for ${setup.pilotName}"]`)})`,
      signal,
      "The authoritative share list did not remove the revoked recipient.",
    );
    featureEvidence.push({
      name: "airfield-share-keyboard-grant-cancel-revoke",
      passed: true,
      fixture: { recipient: grantSelection.label, airfieldName: name },
      keyboard: {
        recipientSelection: grantSelection,
        viewport: keyboardViewport,
        cancelInputSequence: [
          ...cancelSelection.focusTraversal.inputSequence,
          ...cancelSelection.typeaheadInputSequence,
          ...cancelGrantFocus.inputSequence,
          ...cancelButtonFocus.inputSequence,
          "Space",
        ],
        cancelFocusRestoredToSelector: cancelAfter.focusedId === shareSelector.slice(1),
        cancelSelectionResetToPlaceholder: cancelAfter.selectedValue === "0",
        cancelAfter,
        requestStartObservedAcrossCancel: cancelledRequests.length === 0,
        grantInputSequence: [
          ...grantSelection.focusTraversal.inputSequence,
          ...grantSelection.typeaheadInputSequence,
          ...grantFocus.inputSequence,
          "Enter",
        ],
        grantFocusedByTabAndActivatedByEnter: grantFocus.tagName === "BUTTON",
        grantResponseStatus: grantResponse.status,
        revokeFocusedByTabAndActivatedByKeyboard: true,
        revokeActivationKey,
        revokeClickTrusted: true,
        revokeFocusedControl: revokeFocus,
      },
      sharedRecipient: {
        readStatus: sharedGet.status,
        canRead: true,
        noEditOrShareControls: true,
      },
      mapVisibility: {
        sharedPilotListStatus: sharedMapStatus,
        sharedPrivateAirfieldVisible: true,
        unrelatedViewerListStatus: viewerMapStatus,
        sharedPrivateAirfieldAbsent: true,
      },
      responses: { grant: grantResponse.status, revoke: revokeResponse.status },
    });
  });

  await scenario("PILOT", "managed profile edit", async () => {
    await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
    await assertShell(cdp, "PILOT", false, signal);
    await visit(cdp, detailPath("pilots", setup.pilotId), signal);
    await waitHeading(setup.pilotName);
    await clickText(cdp, "Edit details");
    await waitForVisible(
      cdp,
      "#edit-pilot-name",
      "managed pilot edit form",
      signal,
    );
    await setValue(
      cdp,
      "#edit-pilot-registration",
      GUIDE_EXAMPLES.pilot.guideRegistration,
    );
    const pilotEditForm = await browserEvaluate(
      cdp,
      `(() => ({
      route: location.pathname,
      name: document.querySelector("#edit-pilot-name")?.value ?? null,
      registration: document.querySelector("#edit-pilot-registration")?.value ?? null,
    }))()`,
    );
    if (
      pilotEditForm.route !== `/pilots/${setup.pilotId}` ||
      pilotEditForm.name !== setup.pilotName ||
      pilotEditForm.registration !== GUIDE_EXAMPLES.pilot.guideRegistration
    ) {
      throw new Error(
        `The PILOT profile edit form did not show the expected route and values: ${JSON.stringify(
          pilotEditForm,
        )}.`,
      );
    }
    await capture("pilot-profile-edit-form", setup.pilotName);
    const pilotEditStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Save changes");
    const pilotEditResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "PUT" &&
        event.pathname === `/api/pilots/${setup.pilotId}` &&
        event.startedAtSequence > pilotEditStart,
      signal,
      "The managed pilot profile edit request did not complete.",
    );
    await waitForApiResponses(
      browser,
      pilotEditStart,
      [`/api/pilots/${setup.pilotId}`],
      signal,
      "The fictional pilot profile registration did not save and refresh.",
    );
    if (pilotEditResponse.status !== 200) {
      throw new Error(
        `The managed pilot profile edit returned HTTP ${pilotEditResponse.status}.`,
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      GUIDE_EXAMPLES.pilot.guideRegistration,
      signal,
      "saved synthetic pilot registration",
    );
    await capture("pilot-profile-record-desktop", setup.pilotName);
  });

  await scenario("PILOT", "model create, edit, and status", async () => {
    await visit(cdp, `${FRONTEND_URL}/models`, signal);
    await waitHeading("Models");
    await click(cdp, ".page-heading button.button-primary");
    await waitForVisible(
      cdp,
      "#model-pilot",
      "assigned-pilot model form",
      signal,
    );
    await selectOption(cdp, "#model-pilot", setup.pilotName, signal, {
      exact: true,
    });
    setup.guideModelName = GUIDE_EXAMPLES.models.drone.name;
    await setValue(cdp, "#model-name", setup.guideModelName);
    await selectOption(
      cdp,
      "#model-type",
      GUIDE_EXAMPLES.models.drone.label,
      signal,
      { exact: true },
    );
    const modelCreateForm = await browserEvaluate(
      cdp,
      `(() => ({
      route: location.pathname,
      pilot: document.querySelector("#model-pilot")?.selectedOptions[0]?.textContent.trim() ?? null,
      name: document.querySelector("#model-name")?.value ?? null,
      type: document.querySelector("#model-type")?.selectedOptions[0]?.textContent.trim() ?? null,
    }))()`,
    );
    if (
      modelCreateForm.route !== "/models" ||
      modelCreateForm.pilot !== setup.pilotName ||
      modelCreateForm.name !== setup.guideModelName ||
      modelCreateForm.type !== GUIDE_EXAMPLES.models.drone.label
    ) {
      throw new Error(
        `The PILOT model create form did not show the expected route and synthetic selections: ${JSON.stringify(
          modelCreateForm,
        )}.`,
      );
    }
    await prepareModalCapture(cdp, signal, "pilot-model-create-form", [
      "#model-pilot",
      "#model-name",
      "#model-build-date",
      "#model-type",
      "#model-status",
      "#model-guide-min-cells",
      "#model-guide-max-cells",
      "#model-guide-min-capacity",
      "#model-guide-max-capacity",
      "#model-guide-min-weight",
      "#model-guide-max-weight",
      "#model-image",
      'form.modal-body button[type="submit"]',
    ]);
    await capture("pilot-model-create-form", setup.guideModelName);
    const modelCreateStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Save model", {
      selector: 'form.modal-body button[type="submit"]',
      exact: true,
    });
    const modelCreateResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        event.pathname === "/api/models" &&
        event.startedAtSequence > modelCreateStart,
      signal,
      "The PILOT model creation request did not complete.",
    );
    if (modelCreateResponse.status !== 201) {
      throw new Error(
        `The PILOT model create returned HTTP ${modelCreateResponse.status}.`,
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".data-table",
      setup.guideModelName,
      signal,
      "created model row",
    );
    const guideModelRows = await browserEvaluate(
      cdp,
      `(() => {
      const rows = [...document.querySelectorAll(".data-table tbody tr")];
      return Object.fromEntries(${JSON.stringify([
        GUIDE_EXAMPLES.models.plane,
        GUIDE_EXAMPLES.models.drone,
      ])}.map((example) => {
        const matches = rows.filter((row) =>
          row.querySelector("a.table-link .cell-with-image-text")?.childNodes[0]?.textContent?.trim()
            === example.name);
        return [example.name, matches.length === 1 && matches[0].innerText.includes(example.label)];
      }));
    })()`,
    );
    if (Object.values(guideModelRows).some((visible) => !visible)) {
      throw new Error(
        `The PILOT model register did not show each distinct guide aircraft with its supported type: ${JSON.stringify(guideModelRows)}.`,
      );
    }
    await clickRecordLink(cdp, setup.guideModelName, signal);
    await waitHeading(setup.guideModelName);
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      GUIDE_EXAMPLES.models.drone.label,
      signal,
      "the saved DJI Mini 4 Pro Drone type",
    );
    await clickText(cdp, "Edit details");
    await waitForVisible(cdp, "#edit-model-name", "model edit form", signal);
    await setValue(cdp, "#edit-model-date", "2024-05-01");
    const modelEditForm = await browserEvaluate(
      cdp,
      `(() => ({
      route: location.pathname,
      heading: document.querySelector(".page-heading h1")?.innerText.trim() ?? null,
      name: document.querySelector("#edit-model-name")?.value ?? null,
      date: document.querySelector("#edit-model-date")?.value ?? null,
    }))()`,
    );
    if (
      !/^\/models\/\d+$/u.test(modelEditForm.route) ||
      modelEditForm.heading !== setup.guideModelName ||
      modelEditForm.name !== setup.guideModelName ||
      modelEditForm.date !== "2024-05-01"
    ) {
      throw new Error(
        `The PILOT model edit form did not show the expected route and synthetic values: ${JSON.stringify(
          modelEditForm,
        )}.`,
      );
    }
    const editedModelId = Number(modelEditForm.route.split("/").at(-1));
    if (!Number.isInteger(editedModelId) || editedModelId <= 0) {
      throw new Error(
        "The PILOT model edit route did not identify one persisted model record.",
      );
    }
    await capture("pilot-model-edit-form", setup.guideModelName);
    const modelEditStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Save changes");
    const modelEditResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "PUT" &&
        event.pathname === `/api/models/${editedModelId}` &&
        event.startedAtSequence > modelEditStart,
      signal,
      "The PILOT model edit PUT did not complete for its routed record.",
    );
    if (modelEditResponse.status !== 200) {
      throw new Error(
        `The PILOT model edit for ${editedModelId} returned HTTP ${modelEditResponse.status}.`,
      );
    }
    const modelReloadStart = apiEvents.at(-1)?.sequence ?? 0;
    await visit(cdp, detailPath("models", editedModelId), signal);
    const modelReload = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "GET" &&
        event.pathname === `/api/models/${editedModelId}` &&
        event.startedAtSequence > modelReloadStart &&
        event.modelRecord,
      signal,
      "The PILOT model detail did not refresh authoritatively after the successful PUT.",
    );
    if (
      modelReload.status !== 200 ||
      modelReload.modelRecord.id !== editedModelId ||
      modelReload.modelRecord.name !== setup.guideModelName ||
      modelReload.modelRecord.buildDate !== "2024-05-01"
    ) {
      throw new Error(
        `The refreshed PILOT model record ${editedModelId} did not retain the changed date: ${JSON.stringify(
          { status: modelReload.status, model: modelReload.modelRecord },
        )}.`,
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".page-heading h1",
      setup.guideModelName,
      signal,
      "refreshed model name",
    );
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      "2024-05-01",
      signal,
      "the changed build date in the refreshed model record",
    );
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      GUIDE_EXAMPLES.models.drone.label,
      signal,
      "the preserved DJI Mini 4 Pro Drone type after edit",
    );
    await selectOption(
      cdp,
      "#model-status-quick",
      GUIDE_EXAMPLES.models.drone.statusLabel,
      signal,
      { exact: true },
    );
    await waitForElementTextIncludes(
      cdp,
      ".detail-heading .status-chip",
      "Ready",
      signal,
      "updated model status",
    );
    const modelPath = await browserEvaluate(cdp, "location.pathname");
    setup.guideModelId = Number(modelPath.split("/").at(-1));
    if (!Number.isInteger(setup.guideModelId))
      throw new Error(
        "The created model detail route did not identify its record.",
      );
    await assertAbsent(
      cdp,
      'button[aria-label="Edit pilot associations"]',
      "pilot association editor control",
    );
    await visit(cdp, `${FRONTEND_URL}/models`, signal);
    await waitHeading("Models");
    await waitForElementTextIncludes(
      cdp,
      ".data-table",
      setup.guideModelName,
      signal,
      "ready shared guide model register row",
    );
    const readyGuideModel = await browserEvaluate(
      cdp,
      `(() => {
      const rows = [...document.querySelectorAll(".data-table tbody tr")].filter((row) =>
        row.querySelector("a.table-link .cell-with-image-text")?.childNodes[0]?.textContent?.trim()
          === ${JSON.stringify(setup.guideModelName)});
      return rows.length === 1 && rows[0].innerText.includes(${JSON.stringify(GUIDE_EXAMPLES.models.drone.statusLabel)});
    })()`,
    );
    if (!readyGuideModel)
      throw new Error(
        "The UI-created shared guide model did not reach the master READY status.",
      );
  });

  const compatibilityBrowserJourney = async () => {
    await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
    const modelPath = detailPath("models", setup.guideModelId);
    const guide = {
      minCells: 6,
      maxCells: 6,
      minCapacity: 2200,
      maxCapacity: 4400,
      minWeightGrams: 300,
      maxWeightGrams: 400,
    };

    let start = apiEvents.at(-1)?.sequence ?? 0;
    await visit(cdp, modelPath, signal);
    await waitForApiResponses(
      browser,
      start,
      [`/api/models/${setup.guideModelId}`],
      signal,
      "The compatibility model detail did not load.",
    );
    await clickText(cdp, "Edit details");
    await waitForVisible(
      cdp,
      "#edit-model-guide-min-cells",
      "model compatibility guide fields",
      signal,
    );
    for (const [selector, value] of [
      ["#edit-model-guide-min-cells", guide.minCells],
      ["#edit-model-guide-max-cells", guide.maxCells],
      ["#edit-model-guide-min-capacity", guide.minCapacity],
      ["#edit-model-guide-max-capacity", guide.maxCapacity],
      ["#edit-model-guide-min-weight", guide.minWeightGrams],
      ["#edit-model-guide-max-weight", guide.maxWeightGrams],
    ])
      await setValue(cdp, selector, value);
    start = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Save changes");
    const guideSave = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === `/api/models/${setup.guideModelId}` &&
        event.method === "PUT" &&
        event.startedAtSequence > start,
      signal,
      "The model compatibility guide did not save.",
    );
    if (guideSave.status !== 200)
      throw new Error("The model compatibility guide save was not successful.");
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      "BATTERY GUIDE",
      signal,
      "the persisted model guide summary",
    );
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      "6–6 cells",
      signal,
      "the persisted inclusive cell guide",
    );

    start = apiEvents.at(-1)?.sequence ?? 0;
    await visit(cdp, modelPath, signal);
    const persistedModelEvent = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === `/api/models/${setup.guideModelId}` &&
        event.method === "GET" &&
        event.startedAtSequence > start &&
        event.modelRecord,
      signal,
      "The saved model guide was not available from its detail response.",
    );
    const persistedGuide = persistedModelEvent.modelRecord.batteryCompatibility;
    if (
      JSON.stringify(persistedGuide) !== JSON.stringify(guide) ||
      !persistedModelEvent.modelRecord.pilotIds.includes(setup.sharedPilotId)
    ) {
      throw new Error(
        "The shared model detail did not preserve the six guide bounds and pilot association.",
      );
    }

    await clickText(cdp, "Edit details");
    await waitForVisible(
      cdp,
      "#edit-model-guide-max-cells",
      "model edit draft for Cancel",
      signal,
    );
    await setValue(cdp, "#edit-model-guide-max-cells", 7);
    const changedGuideSave = await browserEvaluate(
      cdp,
      `(() => {
      const button = [...document.querySelectorAll(".edit-panel .form-actions button")]
        .find((item) => item.innerText.includes("Save changes"));
      return Boolean(button && !button.disabled);
    })()`,
    );
    if (!changedGuideSave)
      throw new Error("Changing the model guide did not enable Save changes.");
    const modelCancelFocus = await focusNextByKeyboard(
      cdp,
      (focus) => focus.tagName === "BUTTON" && focus.text === "Cancel",
      "model edit Cancel",
      signal,
    );
    const modelCancelStart = apiEvents.at(-1)?.sequence ?? 0;
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForNoNewApiRequests(
      browser,
      modelCancelStart,
      signal,
      "Model edit Cancel after completed reads must not start a mutation request.",
    );
    await cdp.send("Page.bringToFront");
    await waitForBrowser(
      cdp,
      'document.visibilityState === "visible"',
      signal,
      "The browser did not return to the foreground after model edit Cancel.",
    );
    const modelFocusAfterCancel = await readBrowserFocus(cdp);
    const modelCancelRequests = apiEvents.filter(
      (event) => event.type === "request" && event.sequence > modelCancelStart,
    );
    if (
      modelCancelRequests.length ||
      modelFocusAfterCancel.tagName !== "BUTTON" ||
      !modelFocusAfterCancel.text.includes("Edit details")
    ) {
      throw new Error(
        "Model edit Cancel started a request or failed to restore focus.",
      );
    }

    async function createCompatibilityBattery(name, weightGrams) {
      await visit(cdp, `${FRONTEND_URL}/batteries`, signal);
      await waitForVisible(
        cdp,
        ".page-heading button.button-primary",
        "Add Battery control",
        signal,
      );
      await click(cdp, ".page-heading button.button-primary");
      await waitForVisible(
        cdp,
        "#battery-pilot",
        "synthetic compatibility battery form",
        signal,
      );
      await selectOption(cdp, "#battery-pilot", setup.sharedPilotName, signal, {
        exact: true,
      });
      await setValue(cdp, "#battery-name", name);
      await setValue(cdp, "#battery-cells", 3);
      await setValue(cdp, "#battery-capacity", 2200);
      await setValue(cdp, "#battery-c-rating", 45);
      await setValue(cdp, "#battery-date", "2026-01-01");
      if (weightGrams !== null)
        await setValue(cdp, "#battery-weight", weightGrams);
      const creationStart = apiEvents.at(-1)?.sequence ?? 0;
      await clickText(cdp, "Save battery", {
        selector: 'form.modal-body button[type="submit"]',
        exact: true,
      });
      await waitForApiResponses(
        browser,
        creationStart,
        ["/api/batteries"],
        signal,
        "The synthetic compatibility battery register did not refresh.",
      );
      await waitForElementTextIncludes(
        cdp,
        ".data-table",
        name,
        signal,
        "the created compatibility battery",
      );
      await clickRecordLink(cdp, name, signal);
      const id = Number(
        (await browserEvaluate(cdp, "location.pathname")).split("/").at(-1),
      );
      if (!Number.isInteger(id))
        throw new Error(
          "The synthetic compatibility battery ID was not available.",
        );
      return id;
    }

    const nonce = setup.pilotName.split(" ").at(-1);
    const firstName = `Feature T6 Known Pack ${nonce}`;
    const secondName = `Feature T6 Second Pack ${nonce}`;
    const unknownName = `Feature T6 Unknown Pack ${nonce}`;
    const firstBatteryId = await createCompatibilityBattery(firstName, 180);
    start = apiEvents.at(-1)?.sequence ?? 0;
    await visit(cdp, detailPath("batteries", firstBatteryId), signal);
    const initialBatteryEvent = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === `/api/batteries/${firstBatteryId}` &&
        event.method === "GET" &&
        event.startedAtSequence > start &&
        event.batteryRecord,
      signal,
      "The synthetic battery detail did not load.",
    );
    await clickText(cdp, "Edit details");
    await waitForVisible(
      cdp,
      "#edit-battery-weight",
      "battery edit draft for Cancel",
      signal,
    );
    await setValue(cdp, "#edit-battery-weight", 999);
    const changedBatterySave = await browserEvaluate(
      cdp,
      `(() => {
      const button = [...document.querySelectorAll(".edit-panel .form-actions button")]
        .find((item) => item.innerText.includes("Save changes"));
      return Boolean(button && !button.disabled);
    })()`,
    );
    if (!changedBatterySave)
      throw new Error(
        "Changing the battery weight did not enable Save changes.",
      );
    const batteryCancelFocus = await focusNextByKeyboard(
      cdp,
      (focus) => focus.tagName === "BUTTON" && focus.text === "Cancel",
      "battery edit Cancel",
      signal,
    );
    const batteryCancelStart = apiEvents.at(-1)?.sequence ?? 0;
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForNoNewApiRequests(
      browser,
      batteryCancelStart,
      signal,
      "Battery edit Cancel after completed reads must not start a mutation request.",
    );
    await cdp.send("Page.bringToFront");
    await waitForBrowser(
      cdp,
      'document.visibilityState === "visible"',
      signal,
      "The browser did not return to the foreground after battery edit Cancel.",
    );
    const batteryFocusAfterCancel = await readBrowserFocus(cdp);
    const batteryCancelRequests = apiEvents.filter(
      (event) =>
        event.type === "request" && event.sequence > batteryCancelStart,
    );
    if (
      batteryCancelRequests.length ||
      batteryFocusAfterCancel.tagName !== "BUTTON" ||
      !batteryFocusAfterCancel.text.includes("Edit details")
    ) {
      throw new Error(
        "Battery edit Cancel started a request or failed to restore focus.",
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      "180 g",
      signal,
      "the unchanged battery weight after Cancel",
    );

    const secondBatteryId = await createCompatibilityBattery(secondName, 190);
    const unknownBatteryId = await createCompatibilityBattery(
      unknownName,
      null,
    );
    setup.compatibilityBatteryIds = [
      firstBatteryId,
      secondBatteryId,
      unknownBatteryId,
    ];
    setup.compatibilityBatteryNames = [firstName, secondName, unknownName];
    const batteryRecords = [];
    for (const id of setup.compatibilityBatteryIds) {
      const detailStart = apiEvents.at(-1)?.sequence ?? 0;
      await visit(cdp, detailPath("batteries", id), signal);
      const event = await waitForApiEvent(
        browser,
        (item) =>
          item.type === "response" &&
          item.pathname === `/api/batteries/${id}` &&
          item.method === "GET" &&
          item.startedAtSequence > detailStart &&
          item.batteryRecord,
        signal,
        "A saved compatibility battery did not return its persisted detail.",
      );
      batteryRecords.push(event.batteryRecord);
    }
    if (
      batteryRecords[0].weightGrams !== 180 ||
      batteryRecords[0].pilotId !== setup.sharedPilotId ||
      batteryRecords[1].weightGrams !== 190 ||
      batteryRecords[1].pilotId !== setup.sharedPilotId ||
      batteryRecords[2].weightGrams !== null ||
      batteryRecords[2].pilotId !== setup.sharedPilotId ||
      batteryRecords.some((item) => item.status !== "ACTIVE") ||
      initialBatteryEvent.batteryRecord.weightGrams !== 180
    ) {
      throw new Error(
        "Known and unknown battery weights or active status did not round-trip.",
      );
    }

    async function chooseFlightMode(mode) {
      const focused = await focusNextByKeyboard(
        cdp,
        (focus) =>
          focus.tagName === "SELECT" && focus.id === "flight-connection-mode",
        "flight connection mode",
        signal,
      );
      const optionIndexes = await browserEvaluate(
        cdp,
        `(() => {
        const select = document.querySelector("#flight-connection-mode");
        return {
          currentIndex: select.selectedIndex,
          targetIndex: [...select.options].findIndex((option) => option.value === ${JSON.stringify(mode)}),
        };
      })()`,
      );
      if (optionIndexes.targetIndex < 0)
        throw new Error(
          `The ${mode} option was not present in the flight selector.`,
        );
      const typeAheadKey = mode === "SERIES" ? "s" : "p";
      await pressBrowserKey(cdp, typeAheadKey, typeAheadKey === "s" ? 83 : 80);
      try {
        await waitForBrowser(
          cdp,
          `document.querySelector("#flight-connection-mode")?.value === ${JSON.stringify(mode)}`,
          signal,
          `The keyboard could not select ${mode}.`,
        );
      } catch (error) {
        const state = await browserEvaluate(
          cdp,
          `(() => {
          const select = document.querySelector("#flight-connection-mode");
          return {
            value: select?.value ?? null,
            selectedIndex: select?.selectedIndex ?? null,
            options: select ? [...select.options].map((option) => ({ value: option.value, text: option.text })) : [],
            activeElement: document.activeElement?.id ?? document.activeElement?.tagName ?? null,
          };
        })()`,
        );
        throw new Error(
          `${error instanceof Error ? error.message : `The keyboard could not select ${mode}.`} ${JSON.stringify(
            { focused, state },
          )}`,
        );
      }
      return {
        focused,
        inputSequence: [typeAheadKey],
        selectedMode: mode,
        focusAfter: await readBrowserFocus(cdp),
      };
    }

    async function createCombinationFlight({
      batteryNames,
      mode,
      eventName,
      expectedSummary,
      showAll,
    }) {
      await visit(cdp, `${FRONTEND_URL}/flights`, signal);
      await waitForVisible(
        cdp,
        ".page-heading button.button-primary",
        "Add Flight control",
        signal,
      );
      const creationStart = apiEvents.at(-1)?.sequence ?? 0;
      await click(cdp, ".page-heading button.button-primary");
      await selectOption(cdp, "#flight-pilot", setup.sharedPilotName, signal, {
        exact: true,
      });
      await selectGuideFlightModel(
        cdp,
        apiEvents,
        {
          pilotId: setup.sharedPilotId,
          pilotName: setup.sharedPilotName,
          modelName: setup.guideModelName,
        },
        signal,
      );
      await selectOption(
        cdp,
        "#flight-airfield",
        setup.guideAirfieldName,
        signal,
        { exact: true },
      );
      let firstPackSummary = null;
      for (const [index, name] of batteryNames.entries()) {
        await selectOption(cdp, "#flight-batteries", name, signal, {
          multiple: true,
        });
        if (index === 0) {
          firstPackSummary = await browserEvaluate(
            cdp,
            `(() => {
            const summaries = [...document.querySelectorAll(".combination-summary")]
              .filter((element) => element.getClientRects().length > 0
                && getComputedStyle(element).visibility !== "hidden"
                && Number(getComputedStyle(element).opacity) > 0);
            return { count: summaries.length, text: summaries[0]?.innerText.trim() ?? "" };
          })()`,
          );
          if (
            firstPackSummary.count !== 1 ||
            !firstPackSummary.text.includes("Combination: incomplete") ||
            !firstPackSummary.text.includes("Effective cells: 3") ||
            !firstPackSummary.text.includes("Capacity: 2200 mAh")
          ) {
            throw new Error(
              "The first 3-cell pack was not visibly incomplete and selectable under the 6-cell guide.",
            );
          }
        }
      }
      const startMinute = eventName.includes("Series")
        ? "00"
        : eventName.includes("Parallel")
          ? "06"
          : "12";
      await setValue(cdp, "#flight-takeoff", `2037-01-01T10:${startMinute}`);
      await setValue(cdp, "#flight-event", eventName);
      const currentSummary = await browserEvaluate(
        cdp,
        `(() => {
        const elements = [...document.querySelectorAll(".combination-summary")];
        const visible = elements.filter((element) => {
          const style = getComputedStyle(element);
          return element.getClientRects().length > 0 && style.display !== "none"
            && style.visibility !== "hidden" && Number(style.opacity) > 0;
        });
        return { count: visible.length, text: visible[0]?.innerText.trim() ?? "" };
      })()`,
      );
      if (
        currentSummary.count !== 1 ||
        !currentSummary.text.includes("Combination: incomplete")
      ) {
        throw new Error(
          "The multi-battery selection did not begin as an incomplete assembly.",
        );
      }
      const modeInput = await chooseFlightMode(mode);
      const renderedSummary = await browserEvaluate(
        cdp,
        `(() => {
        const elements = [...document.querySelectorAll(".combination-summary")];
        const visible = elements.filter((element) => {
          const style = getComputedStyle(element);
          return element.getClientRects().length > 0 && style.display !== "none"
            && style.visibility !== "hidden" && Number(style.opacity) > 0;
        });
        return { count: visible.length, text: visible[0]?.innerText.trim() ?? "" };
      })()`,
      );
      if (renderedSummary.count !== 1)
        throw new Error(
          "The rendered combination summary was not unique and visible.",
        );
      for (const summary of expectedSummary) {
        if (!renderedSummary.text.includes(summary)) {
          throw new Error(
            `The rendered combination summary omitted "${summary}".`,
          );
        }
      }
      for (const summary of expectedSummary)
        await assertBodyIncludes(
          cdp,
          summary,
          "the expected combination summary",
        );
      let showAllInput = null;
      let showAllActivation = null;
      let showAllWarningText = null;
      if (showAll) {
        showAllInput = await focusNextByKeyboard(
          cdp,
          (focus) =>
            focus.tagName === "INPUT" && focus.id === "flight-show-all",
          "Show all incompatible batteries",
          signal,
        );
        await pressBrowserKey(cdp, " ", 32);
        await waitForBrowser(
          cdp,
          'document.querySelector("#flight-show-all")?.checked === true',
          signal,
          "The keyboard did not activate Show all.",
        );
        showAllActivation = await browserEvaluate(
          cdp,
          `(() => {
          const checkbox = document.querySelector("#flight-show-all");
          const active = document.activeElement;
          const warningMatches = [...document.querySelectorAll(".form-field > p.form-error[role='status']")]
            .filter((element) => {
              const style = getComputedStyle(element);
              return element.getClientRects().length > 0 && style.display !== "none"
                && style.visibility !== "hidden" && Number(style.opacity) > 0;
            });
          return {
            checked: checkbox?.checked ?? false,
            focus: active ? { tagName: active.tagName, id: active.id || null,
              ariaLabel: active.getAttribute("aria-label") } : null,
            warningCount: warningMatches.length,
            warningText: warningMatches[0]?.innerText.trim() ?? "",
          };
        })()`,
        );
        if (
          !showAllActivation.checked ||
          showAllActivation.focus?.id !== "flight-show-all" ||
          showAllActivation.warningCount !== 1
        ) {
          throw new Error(
            "Show all activation did not retain its checked state, warning, and immediate focus.",
          );
        }
        showAllWarningText = showAllActivation.warningText;
        await assertBodyIncludes(
          cdp,
          "This combination conflicts with a model guide or parallel cell-count requirement.",
          "the visible Show all warning",
        );
      }
      const requestStart = apiEvents.at(-1)?.sequence ?? 0;
      await clickText(cdp, "Save flight", {
        selector: 'form.modal-body button[type="submit"]',
        exact: true,
      });
      await waitForApiResponses(
        browser,
        requestStart,
        ["/api/flights"],
        signal,
        "The saved compatibility flight register did not refresh.",
      );
      await waitForBrowser(
        cdp,
        '!document.querySelector(".modal-backdrop")',
        signal,
        "The compatibility flight editor did not close after save.",
      );
      const postRequest = apiEvents.find(
        (item) =>
          item.type === "request" &&
          item.sequence > requestStart &&
          item.method === "POST" &&
          item.pathname === "/api/flights",
      );
      const postResponse = await waitForApiEvent(
        browser,
        (item) =>
          item.type === "response" &&
          item.startedAtSequence > requestStart &&
          item.method === "POST" &&
          item.pathname === "/api/flights" &&
          item.createdFlightSummary,
        signal,
        "The persisted compatibility flight response body was unavailable.",
      );
      if (
        !postRequest ||
        postResponse?.status !== 201 ||
        postRequest.flightRequestSummary?.batteryConnectionMode !== mode ||
        postRequest.flightRequestSummary?.event !== eventName ||
        postResponse.createdFlightSummary.pilotId !== setup.sharedPilotId ||
        postResponse.createdFlightSummary.modelId !== setup.guideModelId ||
        postResponse.createdFlightSummary.airfieldId !== setup.guideAirfieldId
      ) {
        throw new Error(
          "The UI flight request did not persist its explicit connection mode.",
        );
      }
      const flightId = postResponse.createdFlightSummary.id;
      const detailStart = apiEvents.at(-1)?.sequence ?? 0;
      await clickFlightRecordById(
        cdp,
        flightId,
        signal,
        "saved compatibility flight row",
      );
      await waitForApiResponses(
        browser,
        detailStart,
        [`/api/flights/${flightId}`, `/api/flights/${flightId}/audit`],
        signal,
        "The saved compatibility flight details did not load.",
      );
      const detail = await waitForApiEvent(
        browser,
        (item) =>
          item.type === "response" &&
          item.pathname === `/api/flights/${flightId}` &&
          item.method === "GET" &&
          item.startedAtSequence > detailStart &&
          item.flightRecord,
        signal,
        "The authoritative saved compatibility flight response was unavailable.",
      );
      const saved = detail.flightRecord;
      const expectedIds = batteryNames.map(
        (name) =>
          setup.compatibilityBatteryIds[
            setup.compatibilityBatteryNames.indexOf(name)
          ],
      );
      if (
        saved.batteryConnectionMode !== mode ||
        saved.pilotId !== setup.sharedPilotId ||
        saved.modelId !== setup.guideModelId ||
        saved.airfieldId !== setup.guideAirfieldId ||
        JSON.stringify([...saved.batteryIds].sort((a, b) => a - b)) !==
          JSON.stringify([...expectedIds].sort((a, b) => a - b))
      ) {
        throw new Error(
          "The persisted flight response did not preserve its battery IDs and connection mode.",
        );
      }
      await assertBodyIncludes(
        cdp,
        mode,
        "the saved flight connection mode in detail",
      );
      return {
        id: flightId,
        pilotId: saved.pilotId,
        modelId: saved.modelId,
        airfieldId: saved.airfieldId,
        batteryIds: saved.batteryIds,
        batteryConnectionMode: saved.batteryConnectionMode,
        requestSummary: postRequest.flightRequestSummary,
        responseStatus: postResponse.status,
        detail: {
          id: saved.id,
          batteryIds: saved.batteryIds,
          batteryConnectionMode: saved.batteryConnectionMode,
        },
        rendered: {
          firstPackAssemblySummaryText: firstPackSummary?.text,
          initialAssemblySummaryText: currentSummary.text,
          summaryText: renderedSummary.text,
          showAllWarningText,
        },
        keyboard: {
          modeInput,
          showAll: showAll
            ? {
                inputBeforeActivation: showAllInput,
                keySequence: ["Space"],
                checkedImmediatelyAfterActivation: showAllActivation.checked,
                focusImmediatelyAfterActivation: showAllActivation.focus,
              }
            : null,
        },
        viewport: await browserEvaluate(
          cdp,
          "({ width: innerWidth, height: innerHeight, deviceScaleFactor: devicePixelRatio })",
        ),
      };
    }

    const knownPair = [
      setup.compatibilityBatteryNames[0],
      setup.compatibilityBatteryNames[1],
    ];
    const seriesFlight = await createCombinationFlight({
      batteryNames: knownPair,
      mode: "SERIES",
      eventName: `Feature T6 Series ${nonce}`,
      expectedSummary: [
        "Effective cells: 6",
        "Capacity: 2200 mAh",
        "Combined weight: 370 g",
      ],
      showAll: false,
    });
    const parallelFlight = await createCombinationFlight({
      batteryNames: knownPair,
      mode: "PARALLEL",
      eventName: `Feature T6 Parallel ${nonce}`,
      expectedSummary: [
        "Combination: incomplete",
        "Effective cells: 3",
        "Capacity: 4400 mAh",
        "Combined weight: 370 g",
        "At least 6 cells are recommended.",
      ],
      showAll: true,
    });
    const unknownFlight = await createCombinationFlight({
      batteryNames: [
        setup.compatibilityBatteryNames[0],
        setup.compatibilityBatteryNames[2],
      ],
      mode: "SERIES",
      eventName: `Feature T6 Unknown ${nonce}`,
      expectedSummary: [
        "Effective cells: 6",
        "Capacity: 2200 mAh",
        "Combined weight: unknown",
        "weight is unknown because at least one selected battery has no recorded weight",
      ],
      showAll: false,
    });
    featureEvidence.push({
      name: "compatibility-browser-journey",
      syntheticSetup: {
        pilotId: setup.sharedPilotId,
        modelId: setup.guideModelId,
        airfieldId: setup.guideAirfieldId,
        batteries: batteryRecords,
        modelGuide: persistedGuide,
      },
      persistedFlights: {
        series: seriesFlight,
        parallel: parallelFlight,
        unknownWeight: unknownFlight,
      },
      cancel: {
        model: {
          changedDraftEnabledSave: changedGuideSave,
          input: {
            ...modelCancelFocus,
            inputSequence: [...modelCancelFocus.inputSequence, "Enter"],
          },
          requestsStartedAfterCancel: modelCancelRequests.length,
          focusAfterCancel: modelFocusAfterCancel,
        },
        battery: {
          changedDraftEnabledSave: changedBatterySave,
          input: {
            ...batteryCancelFocus,
            inputSequence: [...batteryCancelFocus.inputSequence, "Enter"],
          },
          requestsStartedAfterCancel: batteryCancelRequests.length,
          focusAfterCancel: batteryFocusAfterCancel,
        },
      },
      pageConsoleAndRequestErrors: [...issues],
    });
  };

  await scenario(
    "ADMIN",
    "create shared pilot, associate model, and verify cancel",
    async () => {
      await signIn(cdp, FRONTEND_URL, setup.admin, signal);
      await visit(cdp, `${FRONTEND_URL}/pilots`, signal);
      await waitHeading("Pilots");
      await click(cdp, ".page-heading button.button-primary");
      await waitForVisible(
        cdp,
        "#pilot-name",
        "shared pilot creation form",
        signal,
      );
      setup.sharedPilotName = GUIDE_EXAMPLES.pilot.shared;
      await setValue(cdp, "#pilot-name", setup.sharedPilotName);
      await setValue(
        cdp,
        "#pilot-description",
        "Synthetic shared-aircraft profile created through the pilot workflow.",
      );
      await setValue(
        cdp,
        "#pilot-registration",
        `GSP-${setup.pilotName.split(" ").at(-1)}`,
      );
      const sharedPilotCreateStart = apiEvents.at(-1)?.sequence ?? 0;
      await clickText(cdp, "Save pilot", {
        selector: 'form.modal-body button[type="submit"]',
        exact: true,
      });
      await waitForApiResponses(
        browser,
        sharedPilotCreateStart,
        ["/api/pilots"],
        signal,
        "The newly created shared pilot register did not refresh.",
      );
      const sharedPilotCreates = apiEvents.filter(
        (event) =>
          event.type === "response" &&
          event.startedAtSequence > sharedPilotCreateStart &&
          event.method === "POST" &&
          event.pathname === "/api/pilots",
      );
      if (
        sharedPilotCreates.length !== 1 ||
        sharedPilotCreates[0].status !== 201
      ) {
        throw new Error(
          "The shared pilot was not created by exactly one successful UI request.",
        );
      }
      await findRecordAcrossPages(browser, setup.sharedPilotName, signal);

      const managerListStart = apiEvents.at(-1)?.sequence ?? 0;
      await visit(cdp, `${FRONTEND_URL}/users`, signal);
      await waitHeading("Users & access");
      await waitForApiResponses(
        browser,
        managerListStart,
        ["/api/users", "/api/pilots"],
        signal,
        "The shared pilot manager assignment register did not load.",
      );
      await findManagerAssignmentAcrossPages(
        browser,
        setup.sharedPilotName,
        signal,
      );
      const managerSelector = `select[aria-label="Select manager for ${setup.sharedPilotName}"]`;
      await waitForVisible(
        cdp,
        managerSelector,
        "shared pilot manager selector",
        signal,
      );
      await selectOption(cdp, managerSelector, setup.pilot.username, signal, {
        exact: true,
      });
      const assignButton = `button[aria-label="Assign manager to ${setup.sharedPilotName}"]`;
      await waitForVisible(
        cdp,
        assignButton,
        "shared pilot manager assignment button",
        signal,
      );
      await click(cdp, assignButton);
      await waitForBrowser(
        cdp,
        `(() => {
      const row = [...document.querySelectorAll(".assignment-row")]
        .find((element) => element.innerText.includes(${JSON.stringify(setup.sharedPilotName)}));
      return Boolean(row?.innerText.includes(${JSON.stringify(setup.pilot.username)}));
    })()`,
        signal,
        "The synthetic PILOT account was not assigned to the shared pilot through the UI.",
      );

      await visit(cdp, detailPath("models", setup.guideModelId), signal);
      await waitHeading(setup.guideModelName);
      const associationButton = 'button[aria-label="Edit pilot associations"]';
      await assertVisible(
        cdp,
        associationButton,
        "administrator association editor control",
      );
      const editorEnabled = await browserEvaluate(
        cdp,
        `(() => {
      const button = document.querySelector(${JSON.stringify(associationButton)});
      return Boolean(button && !button.disabled);
    })()`,
      );
      if (!editorEnabled)
        throw new Error(
          "The administrator association editor control was disabled.",
        );
      await clickText(cdp, "Edit pilot associations");
      await waitForVisible(
        cdp,
        ".association-options",
        "pilot association editor",
        signal,
      );
      await clickText(cdp, setup.sharedPilotName, {
        selector: "label.association-option",
        exact: true,
      });
      await clickText(cdp, "Save associations", {
        selector: ".modal-body button.button-primary",
        exact: true,
      });
      await waitForElementTextIncludes(
        cdp,
        ".detail-grid",
        setup.sharedPilotName,
        signal,
        "saved shared pilot association",
      );
      await waitForElementTextIncludes(
        cdp,
        ".detail-grid",
        setup.pilotName,
        signal,
        "preserved initial pilot association",
      );
      const associationPath = `/api/models/${setup.guideModelId}/pilots`;
      await waitForBrowser(
        cdp,
        `document.body.innerText.includes(${JSON.stringify(setup.sharedPilotName)})`,
        signal,
        "The refreshed shared model detail did not include both pilot names.",
      );
      if (
        !apiEvents.some(
          (event) =>
            event.type === "request" &&
            event.method === "POST" &&
            event.pathname === associationPath,
        )
      ) {
        throw new Error(
          "The browser did not issue the expected model-pilot association request.",
        );
      }

      await clickText(cdp, "Edit pilot associations");
      await waitForVisible(
        cdp,
        ".association-options",
        "association editor for cancel check",
        signal,
      );
      const mutationCount = () =>
        apiEvents.filter(
          (event) =>
            event.type === "request" &&
            ["POST", "DELETE"].includes(event.method) &&
            (event.pathname === associationPath ||
              event.pathname.startsWith(`${associationPath}/`)),
        ).length;
      const mutationsBeforeCancel = mutationCount();
      await clickText(cdp, setup.sharedPilotName, {
        selector: "label.association-option",
        exact: true,
      });
      await clickText(cdp, "Cancel", {
        selector: ".modal-body button.button-secondary",
        exact: true,
      });
      await waitForBrowser(
        cdp,
        `!document.querySelector('[role="dialog"]')`,
        signal,
        "The cancelled association editor did not close.",
      );
      const focusedControl = await browserEvaluate(
        cdp,
        'document.activeElement?.innerText.trim() ?? ""',
      );
      if (focusedControl !== "Edit pilot associations") {
        throw new Error(
          "Cancelling association edits did not restore focus to the invoking control.",
        );
      }
      if (mutationCount() !== mutationsBeforeCancel) {
        throw new Error(
          "Cancelling staged association removal sent an association mutation request.",
        );
      }
      await waitForElementTextIncludes(
        cdp,
        ".detail-grid",
        setup.sharedPilotName,
        signal,
        "unchanged association after cancel",
      );

      let sharedModelPath;
      for (const pilotName of [setup.pilotName, setup.sharedPilotName]) {
        const eventStart = apiEvents.length;
        await visit(cdp, `${FRONTEND_URL}/pilots`, signal);
        await waitHeading("Pilots");
        await clickRecordLinkAcrossPages(browser, pilotName, signal);
        await waitHeading(pilotName);
        await waitForElementTextIncludes(
          cdp,
          ".related-list",
          setup.guideModelName,
          signal,
          `shared model on ${pilotName} detail`,
        );
        const pilotPath = await browserEvaluate(cdp, "location.pathname");
        const pilotId = pilotPath.match(/^\/pilots\/(\d+)$/)?.[1];
        if (!pilotId)
          throw new Error(
            `The visible ${pilotName} link did not open a pilot detail route.`,
          );
        if (pilotName === setup.sharedPilotName)
          setup.sharedPilotId = Number(pilotId);
        const visibleModelLinks = await browserEvaluate(
          cdp,
          `(() => [...document.querySelectorAll(".related-list .related-row")]
        .filter((link) => link.innerText.includes(${JSON.stringify(setup.guideModelName)}))
        .map((link) => new URL(link.href, location.origin).pathname))()`,
        );
        const expectedModelPath = new URL(
          detailPath("models", setup.guideModelId),
        ).pathname;
        if (
          visibleModelLinks.length !== 1 ||
          visibleModelLinks[0] !== expectedModelPath
        ) {
          throw new Error(
            `${pilotName} did not expose exactly one visible link to the same shared model.`,
          );
        }
        if (sharedModelPath && visibleModelLinks[0] !== sharedModelPath) {
          throw new Error(
            "The two pilot details linked to different shared model records.",
          );
        }
        sharedModelPath = visibleModelLinks[0];
        const requiredReads = [
          { pathname: `/api/pilots/${pilotId}`, pilotId: null },
          { pathname: "/api/flights", pilotId },
          { pathname: "/api/models", pilotId },
          { pathname: `/api/pilots/${pilotId}/comments`, pilotId: null },
          { pathname: `/api/pilots/${pilotId}/audit`, pilotId: null },
        ];
        const readCompleted = (required) =>
          apiEvents
            .slice(eventStart)
            .some(
              (event) =>
                event.type === "response" &&
                event.method === "GET" &&
                event.pathname === required.pathname &&
                event.pilotId === required.pilotId &&
                event.status === 200,
            );
        const deadline = Date.now() + STARTUP_TIMEOUT_MS;
        while (
          Date.now() < deadline &&
          requiredReads.some((required) => !readCompleted(required))
        ) {
          await delay(100, signal);
        }
        const missingRead = requiredReads.find(
          (required) => !readCompleted(required),
        );
        if (missingRead)
          throw new Error(
            `${pilotName} detail did not complete ${missingRead.pathname} successfully.`,
          );

        await clickText(cdp, setup.guideModelName, {
          selector: ".related-list .related-row",
          exact: false,
        });
        await waitHeading(setup.guideModelName);
        await waitForElementTextIncludes(
          cdp,
          ".detail-grid",
          setup.pilotName,
          signal,
          "shared model detail initial pilot",
        );
        await waitForElementTextIncludes(
          cdp,
          ".detail-grid",
          setup.sharedPilotName,
          signal,
          "shared model detail associated pilot",
        );
      }
    },
  );

  const pilotFlightAndRelatedHistories = async () => {
    await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
    await visit(cdp, `${FRONTEND_URL}/models`, signal);
    await waitHeading("Models");
    await waitForElementTextIncludes(
      cdp,
      ".data-table",
      setup.guideModelName,
      signal,
      "shared master-derived model register",
    );
    const sharedModelRow = await browserEvaluate(
      cdp,
      `(() => {
      const rows = [...document.querySelectorAll(".data-table tbody tr")].filter((row) =>
        row.querySelector("a.table-link .cell-with-image-text")?.childNodes[0]?.textContent?.trim()
          === ${JSON.stringify(setup.guideModelName)});
      return rows.length === 1 ? rows[0].innerText : null;
    })()`,
    );
    if (
      !sharedModelRow?.includes(GUIDE_EXAMPLES.pilot.primary) ||
      !sharedModelRow.includes(GUIDE_EXAMPLES.pilot.shared) ||
      !sharedModelRow.includes(GUIDE_EXAMPLES.models.drone.label) ||
      !sharedModelRow.includes(GUIDE_EXAMPLES.models.drone.statusLabel)
    ) {
      throw new Error(
        "The shared guide model register did not show both managed pilots, the master type, and READY status.",
      );
    }
    await capture("pilot-model-register-desktop", setup.guideModelName);
    await visit(cdp, detailPath("batteries", setup.guideBatteryId), signal);
    await waitHeading(setup.guideBatteryName);
    const cyclesBeforeFlight = await detailCount(cdp, "Lifetime cycles");
    await visit(cdp, `${FRONTEND_URL}/flights`, signal);
    await waitHeading("Flights");
    await click(cdp, ".page-heading button.button-primary");
    await waitForVisible(cdp, "#flight-pilot", "flight creation form", signal);
    await selectOption(cdp, "#flight-pilot", setup.pilotName, signal, {
      exact: true,
    });
    await selectGuideFlightModel(
      cdp,
      apiEvents,
      {
        pilotId: setup.pilotId,
        pilotName: setup.pilotName,
        modelName: setup.guideModelName,
      },
      signal,
    );
    await selectOption(
      cdp,
      "#flight-airfield",
      setup.guideAirfieldName,
      signal,
      { exact: true },
    );
    await selectGuideFlightBattery(
      cdp,
      apiEvents,
      {
        pilotId: setup.pilotId,
        pilotName: setup.pilotName,
        batteryName: setup.guideBatteryName,
      },
      signal,
    );
    await setValue(cdp, "#flight-takeoff", "2036-01-01T10:00");
    await setValue(cdp, "#flight-duration", "180");
    setup.guideFlightEvent = `Guide flight ${setup.pilotName.split(" ").at(-1)}`;
    await setValue(cdp, "#flight-event", setup.guideFlightEvent);
    const flightCreateForm = await browserEvaluate(
      cdp,
      `(() => ({
      route: location.pathname,
      pilot: document.querySelector("#flight-pilot")?.selectedOptions[0]?.textContent.trim() ?? null,
      model: document.querySelector("#flight-model")?.selectedOptions[0]?.textContent.trim() ?? null,
      airfield: document.querySelector("#flight-airfield")?.selectedOptions[0]?.textContent.trim() ?? null,
      batteries: [...(document.querySelector("#flight-batteries")?.selectedOptions ?? [])]
        .map((option) => option.textContent.trim()),
      takeoffLandingCount: document.querySelector("#flight-takeoff-landing-count")?.value ?? null,
      event: document.querySelector("#flight-event")?.value ?? null,
    }))()`,
    );
    if (
      flightCreateForm.route !== "/flights" ||
      flightCreateForm.pilot !== setup.pilotName ||
      flightCreateForm.model !==
        `${setup.guideModelName} · ${GUIDE_EXAMPLES.models.drone.statusLabel}` ||
      flightCreateForm.airfield !== setup.guideAirfieldName ||
      JSON.stringify(flightCreateForm.batteries) !==
        JSON.stringify([
          `${setup.guideBatteryName} · ${GUIDE_EXAMPLES.batteries.primary.cellCount} cells · ${GUIDE_EXAMPLES.batteries.primary.capacity} mAh · weight unknown`,
        ]) ||
      flightCreateForm.takeoffLandingCount !== "1" ||
      flightCreateForm.event !== setup.guideFlightEvent
    ) {
      throw new Error(
        `The PILOT flight create form did not show the expected route, selected records, and default count: ${JSON.stringify(
          flightCreateForm,
        )}.`,
      );
    }
    await prepareModalCapture(cdp, signal, "pilot-flight-create-form", [
      "#flight-pilot",
      "#flight-model",
      "#flight-airfield",
      "#flight-batteries",
      "#flight-connection-mode",
      "#flight-show-all",
      "#flight-takeoff",
      "#flight-duration",
      "#flight-takeoff-landing-count",
      "#flight-event",
      'form.modal-body button[type="submit"]',
    ]);
    await assertEnglishNativeControlPreconditions(
      cdp,
      "pilot-flight-create-form",
      { selector: "#flight-takeoff", expectedValue: "2036-01-01T10:00" },
    );
    await capture("pilot-flight-create-form", setup.guideFlightEvent);
    const guideFlightCreateStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Save flight", {
      selector: 'form.modal-body button[type="submit"]',
      exact: true,
    });
    const guideFlightCreateResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        event.pathname === "/api/flights" &&
        event.startedAtSequence > guideFlightCreateStart,
      signal,
      "The PILOT guide flight creation request did not complete.",
    );
    if (guideFlightCreateResponse.status !== 201) {
      throw new Error(
        `The PILOT guide flight create returned HTTP ${guideFlightCreateResponse.status}.`,
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".data-table",
      setup.guideFlightEvent,
      signal,
      "saved flight register row",
    );
    const guideFlightReloadStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickRecordLink(cdp, setup.guideFlightEvent, signal);
    const flightPath = await browserEvaluate(cdp, "location.pathname");
    setup.guideFlightId = Number(flightPath.split("/").at(-1));
    const guideFlightRead = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "GET" &&
        event.pathname === `/api/flights/${setup.guideFlightId}` &&
        event.startedAtSequence > guideFlightReloadStart &&
        event.flightSummary,
      signal,
      "The created PILOT guide flight did not reload from its detail route.",
    );
    if (
      guideFlightRead.status !== 200 ||
      guideFlightRead.flightSummary.id !== setup.guideFlightId ||
      guideFlightRead.flightSummary.takeoffLandingCount !== 1
    ) {
      throw new Error(
        `The reloaded guide flight did not return HTTP 200 with default count 1: ${JSON.stringify(
          {
            status: guideFlightRead.status,
            flight: guideFlightRead.flightSummary,
          },
        )}.`,
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      "1 each",
      signal,
      "default saved shared flight count",
    );
    await clickText(cdp, "Edit details");
    await waitForVisible(
      cdp,
      "#edit-flight-takeoff-landing-count",
      "PILOT flight correction form",
      signal,
    );
    const guideCorrectionRoute = await browserEvaluate(
      cdp,
      "location.pathname",
    );
    const guideCorrectionInitialCount = await browserEvaluate(
      cdp,
      'document.querySelector("#edit-flight-takeoff-landing-count")?.value ?? null',
    );
    if (
      guideCorrectionRoute !== `/flights/${setup.guideFlightId}` ||
      guideCorrectionInitialCount !== "1"
    ) {
      throw new Error(
        `The PILOT flight correction form did not load the saved route/count: ${JSON.stringify(
          { route: guideCorrectionRoute, count: guideCorrectionInitialCount },
        )}.`,
      );
    }
    await setValue(cdp, "#edit-flight-takeoff-landing-count", "4");
    await capture("pilot-flight-correction-form", setup.guideFlightEvent);
    const guideCorrectionStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Save changes", {
      selector: ".edit-panel button",
      exact: true,
    });
    const guideCorrectionResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "PUT" &&
        event.pathname === `/api/flights/${setup.guideFlightId}` &&
        event.startedAtSequence > guideCorrectionStart,
      signal,
      "The PILOT guide flight correction request did not complete.",
    );
    if (guideCorrectionResponse.status !== 200) {
      throw new Error(
        `The PILOT guide flight correction returned HTTP ${guideCorrectionResponse.status}.`,
      );
    }
    const correctedFlightReloadStart = apiEvents.at(-1)?.sequence ?? 0;
    await visit(cdp, detailPath("flights", setup.guideFlightId), signal);
    const correctedGuideFlightRead = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "GET" &&
        event.pathname === `/api/flights/${setup.guideFlightId}` &&
        event.startedAtSequence > correctedFlightReloadStart &&
        event.flightSummary,
      signal,
      "The corrected PILOT guide flight did not reload authoritatively.",
    );
    if (
      correctedGuideFlightRead.status !== 200 ||
      correctedGuideFlightRead.flightSummary.takeoffLandingCount !== 4
    ) {
      throw new Error(
        `The corrected guide flight did not reload with count 4: ${JSON.stringify(
          {
            status: correctedGuideFlightRead.status,
            flight: correctedGuideFlightRead.flightSummary,
          },
        )}.`,
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      "4 each",
      signal,
      "refreshed corrected shared flight count",
    );
    await capture("pilot-flight-record-desktop", setup.guideFlightEvent);
    await visit(cdp, detailPath("batteries", setup.guideBatteryId), signal);
    await waitHeading(setup.guideBatteryName);
    const cyclesAfterFlight = await detailCount(cdp, "Lifetime cycles");
    if (cyclesAfterFlight !== cyclesBeforeFlight) {
      throw new Error(
        "Recording the flight changed its selected battery cycle count.",
      );
    }
    for (const [kind, id, heading] of [
      ["pilots", setup.pilotId, setup.pilotName],
      ["models", setup.guideModelId, setup.guideModelName],
      ["airfields", setup.guideAirfieldId, setup.guideAirfieldName],
      ["batteries", setup.guideBatteryId, setup.guideBatteryName],
    ]) {
      await visit(cdp, detailPath(kind, id), signal);
      await waitHeading(heading);
      await waitForElementTextIncludes(
        cdp,
        ".related-list",
        kind === "models" ? setup.pilotName : setup.guideModelName,
        signal,
        `${kind} flight history for the saved flight`,
      );
    }

    await visit(cdp, `${FRONTEND_URL}/flights`, signal);
    await waitHeading("Flights");
    await click(cdp, ".page-heading button.button-primary");
    await waitForVisible(
      cdp,
      "#flight-pilot",
      "optional-battery flight creation form",
      signal,
    );
    await selectOption(cdp, "#flight-pilot", setup.pilotName, signal, {
      exact: true,
    });
    await selectGuideFlightModel(
      cdp,
      apiEvents,
      {
        pilotId: setup.pilotId,
        pilotName: setup.pilotName,
        modelName: setup.guideModelName,
      },
      signal,
    );
    await selectOption(
      cdp,
      "#flight-airfield",
      setup.guideAirfieldName,
      signal,
      { exact: true },
    );
    const emptyFlightSelection = await browserEvaluate(
      cdp,
      `(() => {
      const select = document.querySelector("#flight-batteries");
      return { enabled: Boolean(select && !select.disabled), selected: [...(select?.selectedOptions ?? [])]
        .map((option) => option.value) };
    })()`,
    );
    if (
      !emptyFlightSelection.enabled ||
      emptyFlightSelection.selected.length !== 0
    ) {
      throw new Error(
        "The optional-battery journey did not reach an enabled battery selector with no selection.",
      );
    }
    const emptyTakeoff = new Date(Date.now() - 1_800_000);
    await setValue(
      cdp,
      "#flight-takeoff",
      new Date(
        emptyTakeoff.getTime() - emptyTakeoff.getTimezoneOffset() * 60_000,
      )
        .toISOString()
        .slice(0, 16),
    );
    await setValue(cdp, "#flight-duration", "120");
    setup.guideEmptyFlightEvent = `Guide flight without packs ${setup.pilotName.split(" ").at(-1)}`;
    await setValue(cdp, "#flight-event", setup.guideEmptyFlightEvent);
    const emptyFlightRequestStart = apiEvents.length;
    await clickText(cdp, "Save flight", {
      selector: 'form.modal-body button[type="submit"]',
      exact: true,
    });
    await waitForBrowser(
      cdp,
      'document.querySelector(".modal-panel") === null',
      signal,
      "The optional-battery flight form did not close after saving.",
    );
    await waitForElementTextIncludes(
      cdp,
      ".data-table",
      setup.guideEmptyFlightEvent,
      signal,
      "saved optional-battery flight register row",
    );
    await waitForBrowser(
      cdp,
      `(() => {
      const rows = [...document.querySelectorAll(".data-table tbody tr")]
        .filter((row) => row.innerText.includes(${JSON.stringify(setup.guideEmptyFlightEvent)}));
      return rows.length === 1 && rows[0].innerText.includes("0 packs");
    })()`,
      signal,
      "The saved optional-battery flight row did not show 0 packs.",
    );
    const emptyFlightCreate = apiEvents
      .slice(emptyFlightRequestStart)
      .find(
        (event) =>
          event.type === "response" &&
          event.method === "POST" &&
          event.pathname === "/api/flights",
      );
    if (emptyFlightCreate?.status !== 201) {
      throw new Error(
        "The empty-battery flight submission did not complete with HTTP 201.",
      );
    }
    await capture(
      "pilot-flights-register-desktop",
      setup.guideEmptyFlightEvent,
    );
    await clickRecordLink(cdp, setup.guideEmptyFlightEvent, signal);
    setup.guideEmptyFlightId = Number(
      (await browserEvaluate(cdp, "location.pathname")).split("/").at(-1),
    );
    const detailResponseDeadline = Date.now() + STARTUP_TIMEOUT_MS;
    let emptyFlightDetailResponse;
    while (Date.now() < detailResponseDeadline) {
      checkAborted(signal);
      emptyFlightDetailResponse = apiEvents.findLast(
        (event) =>
          event.type === "response" &&
          event.method === "GET" &&
          event.pathname === `/api/flights/${setup.guideEmptyFlightId}`,
      );
      if (
        emptyFlightDetailResponse?.flightSummary ||
        emptyFlightDetailResponse?.flightSummaryUnavailable
      )
        break;
      await delay(POLL_INTERVAL_MS, signal);
    }
    if (
      emptyFlightDetailResponse?.status !== 200 ||
      !emptyFlightDetailResponse.flightSummary ||
      emptyFlightDetailResponse.flightSummary.id !== setup.guideEmptyFlightId ||
      JSON.stringify(emptyFlightDetailResponse.flightSummary.batteryIds) !==
        "[]"
    ) {
      throw new Error(
        `The empty-flight detail API response was not the expected HTTP 200 identity and empty array: ${JSON.stringify(
          {
            status: emptyFlightDetailResponse?.status ?? null,
            summary: emptyFlightDetailResponse?.flightSummary ?? null,
            summaryUnavailable:
              emptyFlightDetailResponse?.flightSummaryUnavailable ?? false,
          },
        )}.`,
      );
    }
    const hasZeroBatteryDetail = () =>
      browserEvaluate(
        cdp,
        `(() => [...document.querySelectorAll(".detail-cell")]
      .some((cell) => cell.querySelector("span")?.textContent.trim().toLowerCase() === "batteries"
        && cell.querySelector("strong")?.innerText.trim() === "0 packs"))()`,
      );
    const detailUiDeadline = Date.now() + 15_000;
    while (Date.now() < detailUiDeadline && !(await hasZeroBatteryDetail())) {
      checkAborted(signal);
      await delay(POLL_INTERVAL_MS, signal);
    }
    if (!(await hasZeroBatteryDetail())) {
      const renderedState = await browserEvaluate(
        cdp,
        `(() => ({
        path: location.pathname,
        heading: document.querySelector(".page-heading h1")?.innerText.trim() ?? null,
        detailGridPresent: Boolean(document.querySelector(".detail-grid")),
        detailFields: [...document.querySelectorAll(".detail-cell")].map((cell) => ({
          label: cell.querySelector("span")?.innerText.trim() ?? null,
          value: cell.querySelector("strong")?.innerText.trim() ?? null,
        })),
        pageError: document.querySelector('[role="alert"]')?.innerText.trim() ?? null,
        asyncState: document.querySelector(".async-state")?.innerText.trim() ?? null,
      }))()`,
      );
      throw new Error(
        `The optional-battery flight detail did not show 0 packs after its API returned batteryIds []; ${JSON.stringify(
          { renderedState, pageErrors: issues },
        )}`,
      );
    }
    for (const [kind, id, heading] of [
      ["pilots", setup.pilotId, setup.pilotName],
      ["models", setup.guideModelId, setup.guideModelName],
      ["airfields", setup.guideAirfieldId, setup.guideAirfieldName],
    ]) {
      await visit(cdp, detailPath(kind, id), signal);
      await waitHeading(heading);
      await waitForElementTextIncludes(
        cdp,
        ".related-list",
        "0 battery packs",
        signal,
        `${kind} related-flight summary for the optional-battery flight`,
      );
      if (kind === "models") {
        await capture("pilot-model-record-desktop", setup.guideModelName);
      }
    }

    const flightRegisterStartSequence = browser.apiEventSequence;
    await visit(cdp, `${FRONTEND_URL}/flights`, signal);
    await waitHeading("Flights");
    await waitForApiResponses(
      browser,
      flightRegisterStartSequence,
      ["/api/flights"],
      signal,
      "The flight register API requests did not settle before opening the cancel check.",
    );
    const flightFormStartSequence = browser.apiEventSequence;
    await clickWithBrowserInput(
      cdp,
      ".page-heading button.button-primary",
      signal,
    );
    await waitForVisible(
      cdp,
      "#flight-pilot",
      "flight form cancel check",
      signal,
    );
    await waitForBrowser(
      cdp,
      `(() => {
      const pilot = document.querySelector("#flight-pilot");
      const airfield = document.querySelector("#flight-airfield");
      const batteries = document.querySelector("#flight-batteries");
      const loading = [...document.querySelectorAll(".modal-body [role='status']")]
        .some((status) => status.innerText.includes("Loading selection options"));
      return Boolean(pilot && !pilot.disabled && airfield && airfield.disabled && !Number(pilot.value)
        && batteries && !batteries.disabled && !loading);
    })()`,
      signal,
      "The flight form prerequisite loads did not settle.",
    );
    const flightFormPrerequisitePaths = [
      "/api/pilots",
      "/api/airfields",
      "/api/batteries",
    ];
    await waitForApiResponses(
      browser,
      flightFormStartSequence,
      flightFormPrerequisitePaths,
      signal,
      "The flight form prerequisite API requests did not settle.",
    );
    const focusAfterOpen = await readBrowserFocus(cdp);
    const pilotKeyboardFocus = await focusNextByKeyboard(
      cdp,
      (focus) => focus.tagName === "SELECT" && focus.id === "flight-pilot",
      "flight Pilot selector",
      signal,
    );
    const focusAtKeyboardStart = pilotKeyboardFocus.focus;
    if (focusAtKeyboardStart?.id !== "flight-pilot") {
      throw new Error(
        `Actual browser Tab input did not focus the first flight selector: ${JSON.stringify(focusAtKeyboardStart)}.`,
      );
    }
    const unchangedFlightDraft = await browserEvaluate(
      cdp,
      `(() => {
      const pilot = document.querySelector("#flight-pilot");
      return { pilotId: Number(pilot.value), pilotName: pilot.selectedOptions[0]?.textContent.trim() ?? null };
    })()`,
    );
    await waitForNoNewApiRequests(
      browser,
      flightFormStartSequence,
      signal,
      "Flight option requests did not settle before keyboard cancellation.",
    );
    const tabFocusPath = [];
    let focusOnCancel = focusAtKeyboardStart?.isCancel === true;
    for (let tabCount = 0; tabCount < 80 && !focusOnCancel; tabCount++) {
      await pressBrowserKey(cdp, "Tab", 9);
      const focus = await readBrowserFocus(cdp);
      tabFocusPath.push(focus);
      focusOnCancel = focus?.isCancel === true;
    }
    if (!focusOnCancel) {
      throw new Error(
        `Actual browser Tab input did not reach the flight form Cancel control; observed ${JSON.stringify(tabFocusPath.slice(-8))}.`,
      );
    }
    await waitForApiResponses(
      browser,
      flightFormStartSequence,
      flightFormPrerequisitePaths,
      signal,
      "The flight form API requests did not settle immediately before Cancel.",
    );
    const focusImmediatelyBeforeCancel = await readBrowserFocus(cdp);
    if (!focusImmediatelyBeforeCancel?.isCancel) {
      throw new Error(
        "The flight form Cancel control lost keyboard focus before activation.",
      );
    }
    const requestStateImmediatelyBeforeCancel = {
      eventSequence: browser.apiEventSequence,
      inFlight: browser.getInFlightApiRequests(),
    };
    const rowsBeforeCancel = await browserEvaluate(
      cdp,
      'document.querySelectorAll(".data-table tbody tr").length',
    );
    const flightCreatesBeforeCancel = apiEvents.filter(
      (event) =>
        event.type === "request" &&
        event.method === "POST" &&
        event.pathname === "/api/flights",
    ).length;
    const actionStartSequence = browser.apiEventSequence;
    const actionStartEventIndex = apiEvents.length;
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForBrowser(
      cdp,
      'document.querySelector(".modal-panel") === null',
      signal,
      "Cancelling the flight form did not close it.",
    );
    const focusAfterCancel = await readBrowserFocus(cdp);
    await waitForNoNewApiRequests(
      browser,
      actionStartSequence,
      signal,
      "API requests did not settle after keyboard cancellation.",
    );
    await cdp.send("Page.bringToFront");
    await waitForBrowser(
      cdp,
      'document.visibilityState === "visible"',
      signal,
      "The Chrome page did not return to the foreground after keyboard cancellation.",
    );
    const focusAfterForegroundRestore = await readBrowserFocus(cdp);
    const rowsAfterCancel = await browserEvaluate(
      cdp,
      'document.querySelectorAll(".data-table tbody tr").length',
    );
    const flightCreatesAfterCancel = apiEvents.filter(
      (event) =>
        event.type === "request" &&
        event.method === "POST" &&
        event.pathname === "/api/flights",
    ).length;
    const requestsBegunBeforeCancel = apiEvents
      .filter(
        (event) =>
          event.type === "request" &&
          event.sequence > flightRegisterStartSequence &&
          event.sequence <= actionStartSequence,
      )
      .map(({ sequence, method, pathname }) => ({
        sequence,
        method,
        pathname,
      }));
    const requestsStartedDuringCancel = apiEvents
      .slice(actionStartEventIndex)
      .filter(
        (event) =>
          event.type === "request" && event.sequence > actionStartSequence,
      )
      .map(({ sequence, method, pathname }) => ({
        sequence,
        method,
        pathname,
      }));
    const prerequisiteResponses = apiEvents
      .filter(
        (event) =>
          event.type === "response" &&
          event.startedAtSequence > flightFormStartSequence &&
          flightFormPrerequisitePaths.includes(event.pathname),
      )
      .map(({ sequence, startedAtSequence, method, pathname, status }) => ({
        sequence,
        startedAtSequence,
        method,
        pathname,
        status,
      }));
    const apiEventsAfterCancelAction = apiEvents
      .filter((event) => event.sequence > actionStartSequence)
      .map(
        ({ sequence, type, method, pathname, status, startedAtSequence }) => ({
          sequence,
          type,
          method,
          pathname,
          ...(status === undefined ? {} : { status }),
          ...(startedAtSequence === undefined ? {} : { startedAtSequence }),
        }),
      );
    const cancelEvidence = {
      viewport: await browserEvaluate(
        cdp,
        "({ width: innerWidth, height: innerHeight })",
      ),
      inputSequence: [
        "Open Add Flight using CDP browser mouse input.",
        `Press Tab ${pilotKeyboardFocus.tabs} time(s) to focus the Pilot select without changing it.`,
        `Press Tab ${tabFocusPath.length} time(s) through the flight form until the visible Cancel button is focused.`,
        "Observe API event sequence and all in-flight API requests immediately before activation.",
        "Press Enter using CDP browser keyboard input.",
      ],
      focusAfterOpen,
      pilotKeyboardFocus,
      focusAtKeyboardStart,
      unchangedFlightDraft,
      tabFocusPath,
      focusImmediatelyBeforeCancel,
      focusAfterCancel,
      focusAfterForegroundRestore,
      browserForegroundRestoredForRemainingJourneys: true,
      requestStateImmediatelyBeforeCancel,
      requestsBegunBeforeCancel,
      prerequisiteResponses,
      cancelActionStartSequence: actionStartSequence,
      requestsStartedDuringCancel,
      apiEventsAfterCancelAction,
      rowsBeforeCancel,
      rowsAfterCancel,
      flightCreatesBeforeCancel,
      flightCreatesAfterCancel,
      pageErrors: [...issues],
    };
    if (captureDir) {
      await mkdir(captureDir, { recursive: true });
      await writeFile(
        path.join(captureDir, "feature-t4-cancel-keyboard-desktop.json"),
        `${JSON.stringify(cancelEvidence, null, 2)}\n`,
        { flag: "wx" },
      );
    }
    if (requestsStartedDuringCancel.length) {
      throw new Error(
        `Keyboard Cancel caused API requests after action sequence ${actionStartSequence}: ${JSON.stringify(
          {
            requestsStartedDuringCancel,
            requestStateImmediatelyBeforeCancel,
          },
        )}.`,
      );
    }
    if (
      rowsAfterCancel !== rowsBeforeCancel ||
      flightCreatesAfterCancel !== flightCreatesBeforeCancel
    ) {
      throw new Error(
        "Keyboard Cancel changed the register or sent a flight-creation request.",
      );
    }
    if (!focusAfterCancel?.isAddControl || focusAfterCancel.documentSelection !== "") {
      throw new Error(
        `Keyboard Cancel did not return focus to Add: ${JSON.stringify(focusAfterCancel)}.`,
      );
    }
    if (
      !focusAfterForegroundRestore?.isAddControl ||
      focusAfterForegroundRestore.documentVisibility !== "visible"
    ) {
      throw new Error(
        `Restoring the Chrome target foreground changed Add focus or failed to restore page visibility: ${JSON.stringify(focusAfterForegroundRestore)}.`,
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".data-table",
      setup.guideEmptyFlightEvent,
      signal,
      "unchanged optional-battery flight after cancelling another form",
    );
  };

  const pilotSharedModelSelectionAndFlight = async () => {
    await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
    await visit(cdp, `${FRONTEND_URL}/batteries`, signal);
    await waitHeading("Batteries");
    await click(cdp, ".page-heading button.button-primary");
    await waitForVisible(
      cdp,
      "#battery-pilot",
      "shared pilot battery selector",
      signal,
    );
    await selectOption(cdp, "#battery-pilot", setup.sharedPilotName, signal, {
      exact: true,
    });
    const sharedBattery = GUIDE_EXAMPLES.batteries.shared;
    setup.sharedBatteryName = sharedBattery.name;
    await setValue(cdp, "#battery-name", setup.sharedBatteryName);
    await setValue(cdp, "#battery-cells", sharedBattery.cellCount);
    await setValue(cdp, "#battery-capacity", sharedBattery.capacity);
    await setValue(cdp, "#battery-c-rating", sharedBattery.cRating);
    const sharedBatteryCreationStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Save battery", {
      selector: 'form.modal-body button[type="submit"]',
      exact: true,
    });
    await waitForElementTextIncludes(
      cdp,
      ".data-table",
      setup.sharedBatteryName,
      signal,
      "active battery owned by shared pilot",
    );
    const sharedBatteryLink = await clickRecordLinkAcrossPages(
      browser,
      setup.sharedBatteryName,
      signal,
    );
    setup.sharedBatteryId = Number(sharedBatteryLink.path.split("/").at(-1));
    const sharedBatteryRead = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.startedAtSequence > sharedBatteryCreationStart &&
        event.method === "GET" &&
        event.pathname === `/api/batteries/${setup.sharedBatteryId}` &&
        event.status === 200 &&
        event.batteryRecord,
      signal,
      "The guide-created shared battery detail did not return a readable record.",
    );
    const sharedRecord = sharedBatteryRead.batteryRecord;
    if (
      sharedRecord.name !== sharedBattery.name ||
      sharedRecord.pilotId !== setup.sharedPilotId ||
      sharedRecord.cellCount !== sharedBattery.cellCount ||
      sharedRecord.capacity !== sharedBattery.capacity ||
      sharedRecord.cRating !== sharedBattery.cRating ||
      sharedRecord.cycles !== null ||
      sharedRecord.purchaseDate !== null ||
      sharedRecord.status !== "ACTIVE"
    ) {
      throw new Error(
        "The guide-created shared battery did not preserve the shared master public fields.",
      );
    }
    await waitForBrowser(cdp, 'document.querySelector(".detail-grid")?.textContent.includes("Lifetime cycles")',
      signal, "The unknown battery detail did not render.");
    const unknownCells = await browserEvaluate(cdp, `(${collectDetailCells})(document, ${isDisplayed})`);
    await waitForDisplayedInteger(cdp, "Recorded charge entries", 0, signal,
      "The unknown-count battery's initial charge count did not load.");
    const lifetimeCells = unknownCells.filter((cell) =>
      cell.labels.some((label) => label.semanticText === "Lifetime cycles"));
    if (lifetimeCells.length !== 1 || lifetimeCells[0].displayedValues.join("") !== "Unknown" ||
        await detailCount(cdp, "Recorded charge entries") !== 0) {
      throw new Error("The new unknown lifetime count was not distinct from zero recorded charges.");
    }
    await clickText(cdp, "Record charge");
    await waitForVisible(cdp, "#charge-capacity", "unknown-count battery charge form", signal);
    await setValue(cdp, "#charge-capacity", "100");
    for (let cell = 1; cell <= sharedBattery.cellCount; cell += 1) {
      await setValue(cdp, `#cell-voltage-${cell}`, "3.8");
    }
    const unknownChargeStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Save charge");
    const unknownChargeResponse = await waitForApiEvent(browser, (event) =>
      event.type === "response" && event.method === "POST" &&
      event.pathname === `/api/batteries/${setup.sharedBatteryId}/charges` &&
      event.startedAtSequence > unknownChargeStart, signal, "The unknown-count charge did not complete.");
    if (unknownChargeResponse.status !== 201) throw new Error("Unknown-count charge was not accepted.");
    await waitForBrowser(cdp, '!document.querySelector(".charge-panel")', signal,
      "The unknown-count charge form did not close.");
    await visit(cdp, detailPath("batteries", setup.sharedBatteryId), signal);
    await waitHeading(setup.sharedBatteryName);
    await waitForDisplayedInteger(cdp, "Recorded charge entries", 1, signal,
      "The unknown-count battery did not reload its charge.");
    const reloadedUnknown = await browserEvaluate(cdp, `(${collectDetailCells})(document, ${isDisplayed})`);
    const reloadedLifetime = reloadedUnknown.filter((cell) =>
      cell.labels.some((label) => label.semanticText === "Lifetime cycles"));
    if (reloadedLifetime.length !== 1 || reloadedLifetime[0].displayedValues.join("") !== "Unknown") {
      throw new Error("Charging changed the unknown lifetime count.");
    }

    await visit(cdp, `${FRONTEND_URL}/flights`, signal);
    await waitHeading("Flights");
    await click(cdp, ".page-heading button.button-primary");
    await waitForVisible(
      cdp,
      "#flight-pilot",
      "shared-pilot flight selector",
      signal,
    );
    await selectOption(cdp, "#flight-pilot", setup.sharedPilotName, signal, {
      exact: true,
    });
    await waitForSelector(cdp, "#flight-model", setup.guideModelName, signal, {
      pilotName: setup.sharedPilotName,
      requireUnique: true,
    });
    const selectorState = await browserEvaluate(
      cdp,
      `(() => {
      const select = document.querySelector("#flight-model");
      return { enabled: Boolean(select && !select.disabled),
        options: [...(select?.options ?? [])].map((option) => ({
          text: option.text.trim(), value: option.value, disabled: option.disabled,
        })), selectedPilot: document.querySelector("#flight-pilot")?.selectedOptions?.[0]?.textContent?.trim(),
        selectedPilotValue: document.querySelector("#flight-pilot")?.value };
    })()`,
    );
    if (
      selectorState.selectedPilot !== setup.sharedPilotName ||
      !apiEvents.some(
        (event) =>
          event.type === "response" &&
          event.method === "GET" &&
          event.pathname === "/api/models" &&
          event.pilotId === selectorState.selectedPilotValue &&
          event.status === 200,
      )
    ) {
      throw new Error(
        "The model selector was not populated by a successful GET filtered for the visible selected pilot.",
      );
    }
    const responseDeadline = Date.now() + 15_000;
    let filteredModelResponse;
    while (Date.now() < responseDeadline) {
      checkAborted(signal);
      filteredModelResponse = apiEvents.findLast(
        (event) =>
          event.type === "response" &&
          event.method === "GET" &&
          event.pathname === "/api/models" &&
          event.pilotId === selectorState.selectedPilotValue &&
          event.status === 200,
      );
      if (
        filteredModelResponse?.modelSummary ||
        filteredModelResponse?.modelSummaryUnavailable
      )
        break;
      await delay(100, signal);
    }
    if (
      !filteredModelResponse?.modelSummary?.some(
        (model) =>
          model.name === setup.guideModelName &&
          model.pilotNames.includes(setup.sharedPilotName),
      )
    ) {
      const observedNames =
        filteredModelResponse?.modelSummary
          ?.map((model) => model.name)
          .join(", ") ?? "response body unavailable";
      throw new Error(
        `The filtered response did not contain the shared model associated with the selected pilot; observed: ${observedNames}.`,
      );
    }
    const expectedModel = resolveUniqueOption(
      selectorState,
      setup.guideModelName,
    );
    if (expectedModel === null)
      throw new Error(
        "The shared model selector was not enabled after loading.",
      );
    await selectOption(cdp, "#flight-model", setup.guideModelName, signal);
    await selectOption(
      cdp,
      "#flight-airfield",
      setup.guideAirfieldName,
      signal,
      { exact: true },
    );
    await selectOption(
      cdp,
      "#flight-batteries",
      setup.sharedBatteryName,
      signal,
      { multiple: true },
    );
    const takeoff = new Date(Date.now() - 3_600_000);
    await setValue(
      cdp,
      "#flight-takeoff",
      new Date(takeoff.getTime() - takeoff.getTimezoneOffset() * 60_000)
        .toISOString()
        .slice(0, 16),
    );
    await setValue(cdp, "#flight-duration", "120");
    setup.sharedFlightEvent = `Guide shared flight ${setup.sharedPilotName.split(" ").at(-1)}`;
    await setValue(cdp, "#flight-event", setup.sharedFlightEvent);
    await clickText(cdp, "Save flight", {
      selector: 'form.modal-body button[type="submit"]',
      exact: true,
    });
    await waitForElementTextIncludes(
      cdp,
      ".data-table",
      setup.sharedFlightEvent,
      signal,
      "flight using shared model",
    );
    await clickRecordLink(cdp, setup.sharedFlightEvent, signal);
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      setup.sharedPilotName,
      signal,
      "actual pilot for shared-model flight",
    );
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      setup.guideModelName,
      signal,
      "associated shared model for flight",
    );
  };

  await scenario("PILOT", "battery charge and retirement", async () => {
    await visit(cdp, `${FRONTEND_URL}/batteries`, signal);
    await waitHeading("Batteries");
    await cdp.send("Page.bringToFront");
    await waitForBrowser(cdp, 'document.visibilityState === "visible"', signal,
      "The battery page did not become visible before keyboard input.");
    const batteryAddKeys = await focusNextByKeyboard(cdp, (focus) => focus?.isAddControl, "Add Battery", signal);
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForVisible(
      cdp,
      "#battery-pilot",
      "guide battery creation form",
      signal,
    );
    await setValue(cdp, "#battery-name", "Discarded synthetic draft");
    const cancelStart = apiEvents.at(-1)?.sequence ?? 0;
    await cdp.send("Page.bringToFront");
    await waitForBrowser(cdp, 'document.visibilityState === "visible"', signal,
      "The battery form did not become visible before keyboard Cancel.");
    const batteryCancelKeys = await focusNextByKeyboard(cdp, (focus) => focus?.isCancel, "battery form Cancel", signal);
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForBrowser(cdp, '!document.querySelector(".modal-backdrop")', signal,
      "Cancelling battery creation did not close the form.");
    await waitForBrowser(cdp, 'document.activeElement === document.querySelector(".page-heading button.button-primary")',
      signal, "Cancelling battery creation did not restore focus.");
    await cdp.send("Page.bringToFront");
    await waitForBrowser(cdp, 'document.visibilityState === "visible" && document.activeElement === document.querySelector(".page-heading button.button-primary")',
      signal, "Battery cancel focus did not persist when the page returned to the foreground.");
    const batteryCancelFocus = await readBrowserFocus(cdp);
    await waitForNoNewApiRequests(browser, cancelStart, signal, "Battery cancel requests did not settle.");
    if (apiEvents.some((event) => event.type === "request" && event.sequence > cancelStart &&
        event.method === "POST" && event.pathname === "/api/batteries")) {
      throw new Error("Cancelling the battery form started a create request.");
    }
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForVisible(cdp, "#battery-pilot", "reopened battery creation form", signal);
    await selectOption(cdp, "#battery-pilot", setup.pilotName, signal, {
      exact: true,
    });
    const guideBattery = GUIDE_EXAMPLES.batteries.primary;
    setup.guideBatteryName = guideBattery.name;
    await setValue(cdp, "#battery-name", guideBattery.name);
    await setValue(cdp, "#battery-cells", guideBattery.cellCount);
    await setValue(cdp, "#battery-capacity", guideBattery.capacity);
    await setValue(cdp, "#battery-c-rating", guideBattery.cRating);
    await setValue(cdp, "#battery-charge-rating", 2);
    await setValue(cdp, "#battery-cycles", 7);
    await setValue(cdp, "#battery-manufacturer", "Synthetic Maker");
    await setValue(cdp, "#battery-type", "Synthetic chemistry");
    await setValue(cdp, "#battery-date", guideBattery.purchaseDate);
    const batteryCreateForm = await browserEvaluate(
      cdp,
      `(() => ({
      route: location.pathname,
      pilot: document.querySelector("#battery-pilot")?.selectedOptions[0]?.textContent.trim() ?? null,
      name: document.querySelector("#battery-name")?.value ?? null,
      cells: document.querySelector("#battery-cells")?.value ?? null,
      capacity: document.querySelector("#battery-capacity")?.value ?? null,
      cRating: document.querySelector("#battery-c-rating")?.value ?? null,
      purchaseDate: document.querySelector("#battery-date")?.value ?? null,
    }))()`,
    );
    if (
      batteryCreateForm.route !== "/batteries" ||
      batteryCreateForm.pilot !== setup.pilotName ||
      batteryCreateForm.name !== guideBattery.name ||
      batteryCreateForm.cells !== String(guideBattery.cellCount) ||
      batteryCreateForm.capacity !== String(guideBattery.capacity) ||
      batteryCreateForm.cRating !== String(guideBattery.cRating) ||
      batteryCreateForm.purchaseDate !== guideBattery.purchaseDate
    ) {
      throw new Error(
        `The PILOT battery create form did not show the expected route and values: ${JSON.stringify(
          batteryCreateForm,
        )}.`,
      );
    }
    await prepareModalCapture(cdp, signal, "pilot-battery-create-form", [
      "#battery-pilot",
      "#battery-name",
      "#battery-cells",
      "#battery-capacity",
      "#battery-c-rating",
      "#battery-date",
      'form.modal-body button[type="submit"]',
    ]);
    await capture("pilot-battery-create-form", guideBattery.name);
    const guideBatteryCreateStart = apiEvents.at(-1)?.sequence ?? 0;
    await cdp.send("Page.bringToFront");
    await waitForBrowser(cdp, 'document.visibilityState === "visible"', signal,
      "The battery form did not become visible before keyboard Save.");
    const batterySaveKeys = await focusNextByKeyboard(cdp, (focus) => focus?.text === "Save battery",
      "battery form Save", signal);
    await pressBrowserKey(cdp, "Enter", 13);
    const guideBatteryCreateResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.startedAtSequence > guideBatteryCreateStart &&
        event.method === "POST" &&
        event.pathname === "/api/batteries",
      signal,
      "The PILOT battery create request did not complete.",
    );
    if (guideBatteryCreateResponse.status !== 201) {
      throw new Error(
        `The PILOT battery create returned HTTP ${guideBatteryCreateResponse.status}.`,
      );
    }
    await waitForBrowser(cdp, 'document.activeElement === document.querySelector(".page-heading button.button-primary")',
      signal, "Saving battery creation did not restore focus.");
    if (batteryAddKeys.focus.documentVisibility !== "visible" ||
        batteryCancelKeys.focus.documentVisibility !== "visible" ||
        batteryCancelFocus.documentVisibility !== "visible" ||
        batterySaveKeys.focus.documentVisibility !== "visible") {
      throw new Error(`Battery keyboard visibility: ${JSON.stringify({
        open: batteryAddKeys.focus.documentVisibility, cancel: batteryCancelKeys.focus.documentVisibility,
        cancelRestored: batteryCancelFocus.documentVisibility, save: batterySaveKeys.focus.documentVisibility,
      })}.`);
    }
    resourceDialogEvidence.batteryMetadata = {
      viewport: await browserEvaluate(cdp, "({width: innerWidth, height: innerHeight})"),
      open: { ...batteryAddKeys, activation: "Enter" },
      cancel: { ...batteryCancelKeys, activation: "Enter", restoredFocus: batteryCancelFocus,
        createRequestStarted: false },
      save: { ...batterySaveKeys, activation: "Enter", restoredFocus: await readBrowserFocus(cdp),
        status: guideBatteryCreateResponse.status },
    };
    await waitForApiResponses(
      browser,
      guideBatteryCreateStart,
      ["/api/batteries"],
      signal,
      "The master-derived guide battery was not created through the browser UI.",
    );
    await waitForElementTextIncludes(
      cdp,
      ".data-table",
      setup.guideBatteryName,
      signal,
      "master-derived guide battery register row",
    );
    const guideRows = await browserEvaluate(cdp, `(() => [...document.querySelectorAll(".data-table tbody tr")]
      .filter((row) => row.textContent.includes(${JSON.stringify(setup.guideBatteryName)}))
      .map((row) => row.textContent))()`);
    if (guideRows.length !== 1 || !guideRows[0].includes("Continuous discharge (C): 35") ||
        !guideRows[0].includes("Charge (C): 2") ||
        !guideRows[0].includes("Maximum discharge (C): Unknown") ||
        !guideRows[0].includes("Synthetic Maker")) {
      throw new Error("The new battery register row did not display the independent metadata.");
    }
    const guideBatteryLink = await clickRecordLinkAcrossPages(
      browser,
      setup.guideBatteryName,
      signal,
    );
    setup.guideBatteryId = Number(guideBatteryLink.path.split("/").at(-1));
    const guideBatteryRead = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.startedAtSequence > guideBatteryCreateStart &&
        event.method === "GET" &&
        event.pathname === `/api/batteries/${setup.guideBatteryId}` &&
        event.status === 200 &&
        event.batteryRecord,
      signal,
      "The master-derived guide battery detail did not return a readable record.",
    );
    const primaryRecord = guideBatteryRead.batteryRecord;
    if (
      primaryRecord.name !== guideBattery.name ||
      primaryRecord.pilotId !== setup.pilotId ||
      primaryRecord.cellCount !== guideBattery.cellCount ||
      primaryRecord.capacity !== guideBattery.capacity ||
      primaryRecord.cRating !== guideBattery.cRating ||
      primaryRecord.chargeCRating !== 2 ||
      primaryRecord.maxDischargeCRating !== null ||
      primaryRecord.manufacturer !== "Synthetic Maker" ||
      primaryRecord.batteryType !== "Synthetic chemistry" ||
      primaryRecord.cycles !== 7 ||
      primaryRecord.purchaseDate !== guideBattery.purchaseDate ||
      primaryRecord.status !== "ACTIVE"
    ) {
      throw new Error(
        "The guide-created primary battery did not preserve the shared master public fields.",
      );
    }
    await waitHeading(setup.guideBatteryName);
    for (const [label, expected] of [["Continuous discharge (C)", "35"], ["Charge (C)", "2"],
      ["Maximum discharge (C)", "Unknown"], ["Manufacturer", "Synthetic Maker"],
      ["Battery type", "Synthetic chemistry"]]) {
      if (await detailText(cdp, label) !== expected) {
        throw new Error(`The battery detail did not display ${label} as ${expected}.`);
      }
    }
    const cyclesBeforeCharge = await detailCount(cdp, "Lifetime cycles");
    const recordedBeforeCharge = await waitForDisplayedInteger(cdp, "Recorded charge entries", 0, signal,
      "The primary battery's initial charge count did not load.");
    if (cyclesBeforeCharge !== 7 || recordedBeforeCharge !== 0) {
      throw new Error("The earlier lifetime count and recorded-entry count were not distinct.");
    }
    await assertDisplayedBatteryCycleSubtitle(
      cdp,
      setup.guideBatteryId,
      recordedBeforeCharge,
    );
    await clickText(cdp, "Record charge");
    await waitForVisible(
      cdp,
      "#charge-capacity",
      "battery charge form",
      signal,
    );
    const guideChargeCells = guideBatteryChargeCellIndices(GUIDE_EXAMPLES);
    for (const cell of guideChargeCells) {
      await waitForVisible(
        cdp,
        `#cell-resistance-${cell}`,
        `cell ${cell} resistance input`,
        signal,
      );
    }
    const chargePostCountBeforeCancel = apiEvents.filter(
      (event) =>
        event.type === "request" &&
        event.method === "POST" &&
        event.pathname === `/api/batteries/${setup.guideBatteryId}/charges`,
    ).length;
    const requestsBeforeCancel = apiEvents.filter(
      (event) => event.type === "request",
    );
    const requestSequenceBeforeCancel =
      requestsBeforeCancel.at(-1)?.sequence ?? 0;
    const historyRowsBeforeCancel = await browserEvaluate(
      cdp,
      'document.querySelectorAll(".charge-row").length',
    );
    await focusNextByKeyboard(cdp, (focus) => focus?.text === "Cancel",
      "charge Cancel", signal);
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForBrowser(
      cdp,
      '!document.querySelector(".charge-panel")',
      signal,
      "Cancelling charge entry did not close the form.",
    );
    await waitForBrowser(
      cdp,
      'document.activeElement?.innerText.trim() === "Record charge"',
      signal,
      "Cancelling charge entry did not restore focus to Record charge.",
    );
    await waitForNoNewApiRequests(
      browser,
      requestSequenceBeforeCancel,
      signal,
      "API requests did not settle after cancelling charge entry.",
    );
    const focusAfterChargeCancel = await readBrowserFocus(cdp);
    const chargePostCountAfterCancel = apiEvents.filter(
      (event) =>
        event.type === "request" &&
        event.method === "POST" &&
        event.pathname === `/api/batteries/${setup.guideBatteryId}/charges`,
    ).length;
    const historyRowsAfterCancel = await browserEvaluate(
      cdp,
      'document.querySelectorAll(".charge-row").length',
    );
    if (
      chargePostCountAfterCancel !== chargePostCountBeforeCancel ||
      historyRowsAfterCancel !== historyRowsBeforeCancel
    ) {
      throw new Error(
        "Cancelling charge entry sent a charge request or changed charge history.",
      );
    }
    if (focusAfterChargeCancel?.text !== "Record charge") {
      throw new Error(
        `Cancelling charge entry did not restore focus to Record charge: ${JSON.stringify(focusAfterChargeCancel)}.`,
      );
    }
    await clickText(cdp, "Record charge");
    await waitForVisible(
      cdp,
      "#charge-capacity",
      "battery charge form after cancellation",
      signal,
    );
    await setValue(cdp, "#charge-capacity", "1250");
    for (const cell of guideChargeCells) {
      await waitForVisible(
        cdp,
        `#cell-voltage-${cell}`,
        `cell ${cell} pre-charge voltage input`,
        signal,
      );
      await setValue(cdp, `#cell-voltage-${cell}`, `${3.7 + cell / 100}`);
      await waitForVisible(
        cdp,
        `#cell-resistance-${cell}`,
        `cell ${cell} resistance input`,
        signal,
      );
      await setValue(
        cdp,
        `#cell-resistance-${cell}`,
        (8.25 + (cell - 1) * 1.25).toFixed(2),
      );
    }
    const chargeFormState = await browserEvaluate(
      cdp,
      `(() => ({
      route: location.pathname,
      capacity: document.querySelector("#charge-capacity")?.value ?? null,
      cells: Array.from({ length: ${guideChargeCells.length} }, (_, index) => {
        const cell = index + 1;
        return {
          voltage: document.querySelector("#cell-voltage-" + cell)?.value ?? null,
          resistance: document.querySelector("#cell-resistance-" + cell)?.value ?? null,
        };
      }),
    }))()`,
    );
    if (
      chargeFormState.route !== `/batteries/${setup.guideBatteryId}` ||
      chargeFormState.capacity !== "1250" ||
      chargeFormState.cells.some(
        (cell, index) =>
          cell.voltage !== String(3.7 + (index + 1) / 100) ||
          Number(cell.resistance) !== Number((8.25 + index * 1.25).toFixed(2)),
      )
    ) {
      throw new Error(
        `The PILOT charge form did not show the expected route and cell values: ${JSON.stringify(
          chargeFormState,
        )}.`,
      );
    }
    await capture("pilot-battery-charge-form", "Capacity charged (mAh)");
    const persistedCyclesBeforeCharge = await persistedBatteryCycles(
      cdp,
      setup.guideBatteryId,
    );
    if (cyclesBeforeCharge !== persistedCyclesBeforeCharge) {
      throw new Error(
        `Before charging battery ${setup.guideBatteryId}, rendered cycles ${cyclesBeforeCharge} differed from authenticated persisted cycles ${persistedCyclesBeforeCharge}.`,
      );
    }
    const batteryDetailObserver = observeBatteryDetailRequests(
      cdp,
      setup.guideBatteryId,
    );
    let cyclesAfterCharge;
    try {
      const chargeRequestStart = apiEvents.at(-1)?.sequence ?? 0;
      await focusNextByKeyboard(cdp, (focus) => focus?.text === "Save charge",
        "charge Save", signal);
      await pressBrowserKey(cdp, "Enter", 13);
      const chargeResponse = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.method === "POST" &&
          event.pathname === `/api/batteries/${setup.guideBatteryId}/charges` &&
          event.startedAtSequence > chargeRequestStart,
        signal,
        "The PILOT battery charge request did not complete.",
      );
      if (chargeResponse.status !== 201) {
        throw new Error(
          `The PILOT battery charge returned HTTP ${chargeResponse.status}.`,
        );
      }
      await waitForBrowser(
        cdp,
        '!document.querySelector(".charge-panel")',
        signal,
        "Saving the charge did not close the form.",
      );
      await waitForBrowser(
        cdp,
        'document.activeElement?.innerText.trim() === "Record charge"',
        signal,
        "Saving the charge did not restore focus to Record charge.",
      );
      const focusAfterChargeSave = await readBrowserFocus(cdp);
      if (focusAfterChargeSave?.text !== "Record charge") {
        throw new Error(
          `Saving the charge did not restore focus to Record charge: ${JSON.stringify(focusAfterChargeSave)}.`,
        );
      }
      await waitForBrowser(
        cdp,
        'Boolean(document.querySelector(".charge-row"))',
        signal,
        "The successful charge did not appear in the battery charge history.",
      );
      const uiBatteryResponse =
        await batteryDetailObserver.nextCompleted(signal);
      const persistedCyclesAfterCharge = await persistedBatteryCycles(
        cdp,
        setup.guideBatteryId,
      );
      cyclesAfterCharge = await waitForDisplayedInteger(
        cdp,
        "Lifetime cycles",
        uiBatteryResponse.cycles,
        signal,
        `For battery ${setup.guideBatteryId}, the rendered cycle count did not settle to the completed UI GET (HTTP ${uiBatteryResponse.status}); the authenticated persisted read returned ${persistedCyclesAfterCharge}`,
      );
      const recordedAfterCharge = await waitForDisplayedInteger(cdp, "Recorded charge entries",
        recordedBeforeCharge + 1, signal, "The recorded charge count did not refresh.");
      if (recordedAfterCharge !== recordedBeforeCharge + 1) {
        throw new Error("The recorded charge-entry count did not advance exactly once.");
      }
      await assertDisplayedBatteryCycleSubtitle(
        cdp,
        setup.guideBatteryId,
        recordedAfterCharge,
      );
      if (uiBatteryResponse.cycles !== persistedCyclesAfterCharge) {
        throw new Error(
          `For battery ${setup.guideBatteryId}, the completed UI GET returned cycles ${uiBatteryResponse.cycles} but the authenticated persisted read returned ${persistedCyclesAfterCharge}.`,
        );
      }
      if (cyclesAfterCharge !== cyclesBeforeCharge + 1) {
        throw new Error(
          `One successful charge did not increment displayed cycles for battery ${setup.guideBatteryId} exactly once (${cyclesBeforeCharge} to ${cyclesAfterCharge}; completed UI GET ${uiBatteryResponse.status} returned ${uiBatteryResponse.cycles}; authenticated persisted read ${persistedCyclesAfterCharge}).`,
        );
      }
      await visit(cdp, detailPath("batteries", setup.guideBatteryId), signal);
      const reloadedUiResponse =
        await batteryDetailObserver.nextCompleted(signal);
      const persistedCyclesAfterReload = await persistedBatteryCycles(
        cdp,
        setup.guideBatteryId,
      );
      const reloadedDisplayedCycles = await waitForDisplayedInteger(
        cdp,
        "Lifetime cycles",
        reloadedUiResponse.cycles,
        signal,
        "The reloaded battery display did not settle to the completed UI detail response.",
      );
      await waitForDisplayedInteger(cdp, "Recorded charge entries", recordedAfterCharge, signal,
        "The reloaded battery charge count did not load.");
      await assertDisplayedBatteryCycleSubtitle(
        cdp,
        setup.guideBatteryId,
        recordedAfterCharge,
      );
      if (
        reloadedUiResponse.cycles !== persistedCyclesAfterReload ||
        reloadedDisplayedCycles !== cyclesAfterCharge
      ) {
        throw new Error(
          `For battery ${setup.guideBatteryId}, the completed reloaded UI GET returned cycles ${reloadedUiResponse.cycles}, authenticated persisted read returned ${persistedCyclesAfterReload}, and rendered cycles did not retain ${cyclesAfterCharge}.`,
        );
      }
      await waitHeading(setup.guideBatteryName);
      await waitForBrowser(
        cdp,
        'Boolean(document.querySelector(".charge-row"))',
        signal,
        "The saved charge did not persist after reloading the battery record.",
      );
      const chargeRows = await browserEvaluate(
        cdp,
        `document.querySelectorAll(".charge-row").length`,
      );
      const expectedChargeShown = await browserEvaluate(
        cdp,
        `(() => {
        const rows = [...document.querySelectorAll(".charge-row")];
        return rows.length === 1 && rows[0].innerText.includes("1250 mAh added")
          && Array.from({ length: ${guideChargeCells.length} }, (_, index) => {
            const cell = index + 1;
            const voltage = (3.7 + cell / 100).toFixed(3);
            const resistance = String(Number((8.25 + (cell - 1) * 1.25).toFixed(2)));
            return rows[0].innerText.includes("C" + cell + " " + voltage + "V · " + resistance + " mΩ");
          }).every(Boolean);
      })()`,
      );
      if (chargeRows !== 1 || !expectedChargeShown) {
        throw new Error(
          "The newly created synthetic battery did not show exactly its expected saved charge entry and cell voltages.",
        );
      }
    } finally {
      batteryDetailObserver.stop();
    }
    for (const cell of guideChargeCells) {
      await assertBodyIncludes(
        cdp,
        `C${cell} ${(3.7 + cell / 100).toFixed(3)}V`,
        `saved cell ${cell} voltage`,
      );
      await assertBodyIncludes(
        cdp,
        `${String(Number((8.25 + (cell - 1) * 1.25).toFixed(2)))} mΩ`,
        `saved cell ${cell} resistance`,
      );
    }
  });

  await scenario(
    "PILOT",
    "flight and related histories",
    pilotFlightAndRelatedHistories,
  );
  await scenario(
    "PILOT",
    "shared model selection and flight for associated pilot",
    pilotSharedModelSelectionAndFlight,
  );

  await scenario("PILOT", "maintenance and comments", async () => {
    await visit(cdp, detailPath("models", setup.guideModelId), signal);
    await waitHeading(setup.guideModelName);
    await clickText(cdp, "Add entry");
    await waitForVisible(
      cdp,
      "#maintenance-date",
      "maintenance entry form",
      signal,
    );
    setup.maintenanceNote = `Synthetic maintenance note ${setup.pilotName.split(" ").at(-1)}`;
    await setValue(cdp, "#maintenance-date", "2026-03-01");
    const maintenanceForm = await browserEvaluate(
      cdp,
      `(() => ({
      route: location.pathname,
      date: document.querySelector("#maintenance-date")?.value ?? null,
      visible: Boolean(document.querySelector(".maintenance-form")?.getClientRects().length),
    }))()`,
    );
    if (
      maintenanceForm.route !== `/models/${setup.guideModelId}` ||
      maintenanceForm.date !== "2026-03-01" ||
      !maintenanceForm.visible
    ) {
      throw new Error(
        `The PILOT maintenance form did not show the expected route and service date: ${JSON.stringify(
          maintenanceForm,
        )}.`,
      );
    }
    await capture("pilot-maintenance-form", setup.guideModelName);
    const maintenanceStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Record maintenance");
    const maintenanceResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        event.pathname === `/api/models/${setup.guideModelId}/maintenance` &&
        event.startedAtSequence > maintenanceStart,
      signal,
      "The PILOT maintenance creation request did not complete.",
    );
    if (maintenanceResponse.status !== 201) {
      throw new Error(
        `The PILOT maintenance create returned HTTP ${maintenanceResponse.status}.`,
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".maintenance-list",
      "Service record",
      signal,
      "saved maintenance entry",
    );
    await waitForVisible(cdp, "#comment-text", "model comment form", signal);
    setup.pilotComment = "Synthetic PILOT guide comment";
    await setValue(cdp, "#comment-text", setup.pilotComment);
    const pilotCommentForm = await browserEvaluate(
      cdp,
      `(() => ({
      route: location.pathname,
      text: document.querySelector("#comment-text")?.value ?? null,
      button: [...document.querySelectorAll(".comment-form button")]
        .some((button) => button.innerText.includes("Add comment")),
    }))()`,
    );
    if (
      pilotCommentForm.route !== `/models/${setup.guideModelId}` ||
      pilotCommentForm.text !== setup.pilotComment ||
      !pilotCommentForm.button
    ) {
      throw new Error(
        `The PILOT comment form did not show the expected route and synthetic note: ${JSON.stringify(
          pilotCommentForm,
        )}.`,
      );
    }
    await capture("pilot-comment-form", setup.pilotComment);
    const pilotCommentStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Add comment");
    const pilotCommentResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        event.pathname === `/api/models/${setup.guideModelId}/comments` &&
        event.startedAtSequence > pilotCommentStart,
      signal,
      "The PILOT supported comment request did not complete.",
    );
    if (pilotCommentResponse.status !== 201) {
      throw new Error(
        `The PILOT supported comment returned HTTP ${pilotCommentResponse.status}.`,
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".activity-list",
      setup.pilotComment,
      signal,
      "saved model comment",
    );
    const pilotCommentReloadStart = apiEvents.at(-1)?.sequence ?? 0;
    await visit(cdp, detailPath("models", setup.guideModelId), signal);
    await waitForApiResponses(
      browser,
      pilotCommentReloadStart,
      [
        `/api/models/${setup.guideModelId}`,
        `/api/models/${setup.guideModelId}/comments`,
      ],
      signal,
      "The PILOT model comment detail did not reload successfully.",
    );
    await waitForElementTextIncludes(
      cdp,
      ".activity-list",
      setup.pilotComment,
      signal,
      "model comment after reload",
    );
    const commentControls = await browserEvaluate(
      cdp,
      `(() => {
      const item = [...document.querySelectorAll(".activity-item")]
        .find((element) => element.innerText.includes(${JSON.stringify(setup.pilotComment)}));
      return Boolean(item?.querySelector("button, a[aria-label*=edit i], a[aria-label*=delete i]"));
    })()`,
    );
    if (commentControls)
      throw new Error(
        "The append-only model comment exposed an edit or delete control.",
      );
    await clickText(cdp, "Notes & audit");
    await waitForVisible(
      cdp,
      ".entry-comment input",
      "maintenance entry note field",
      signal,
    );
    await setValue(cdp, ".entry-comment input", setup.maintenanceNote);
    const maintenanceNoteForm = await browserEvaluate(
      cdp,
      `(() => ({
      route: location.pathname,
      note: document.querySelector(".entry-comment input")?.value ?? null,
      visible: Boolean(document.querySelector(".entry-comment")?.getClientRects().length),
    }))()`,
    );
    if (
      maintenanceNoteForm.route !== `/models/${setup.guideModelId}` ||
      maintenanceNoteForm.note !== setup.maintenanceNote ||
      !maintenanceNoteForm.visible
    ) {
      throw new Error(
        `The PILOT maintenance-note form did not show the expected route and text: ${JSON.stringify(
          maintenanceNoteForm,
        )}.`,
      );
    }
    await capture("pilot-maintenance-note-form", setup.maintenanceNote);
    const maintenanceNoteStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Add", {
      selector: ".entry-comment button",
      exact: true,
    });
    const maintenanceNoteResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        /^\/api\/maintenance\/\d+\/comments$/u.test(event.pathname) &&
        event.startedAtSequence > maintenanceNoteStart,
      signal,
      "The PILOT maintenance-note request did not complete.",
    );
    if (maintenanceNoteResponse.status !== 201) {
      throw new Error(
        `The PILOT maintenance note returned HTTP ${maintenanceNoteResponse.status} at ${maintenanceNoteResponse.pathname}.`,
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".history-details",
      setup.maintenanceNote,
      signal,
      "saved maintenance-entry note",
    );
    const noteReloadStart = apiEvents.at(-1)?.sequence ?? 0;
    await visit(cdp, detailPath("models", setup.guideModelId), signal);
    await waitForApiResponses(
      browser,
      noteReloadStart,
      [
        `/api/models/${setup.guideModelId}`,
        `/api/models/${setup.guideModelId}/maintenance`,
      ],
      signal,
      "The PILOT maintenance history did not reload successfully.",
    );
    await clickText(cdp, "Notes & audit");
    await waitForElementTextIncludes(
      cdp,
      ".history-details",
      setup.maintenanceNote,
      signal,
      "maintenance note persisted after reloading the model history",
    );
    await waitForElementTextIncludes(
      cdp,
      ".maintenance-list",
      "Service record",
      signal,
      "maintenance entry retained in the saved result",
    );
    await waitForElementTextIncludes(
      cdp,
      ".activity-list",
      setup.pilotComment,
      signal,
      "persisted PILOT comment retained in the saved result",
    );
    // The two text crop entries are padded/scaled so the composed capture's
    // dashed highlight border stays clear of the glyphs rather than crossing
    // them (CAPTURE_INVENTORY is the single source of truth for pad/scale;
    // captureDocumentRegions applies the exact same values at capture time).
    // The border sits ~3.5 canvas-pixels inside each padded tile's own edge
    // (a 3px stroke centered 2px in); converting to page pixels (/scale) and
    // keeping that inside edge outside the un-padded element needs
    // pad > ~3.5/scale, so pad * scale >= 8 leaves a visible margin.
    const maintenanceNoteSelector =
      ".maintenance-list .entry-activity .entry-event:first-child span";
    const maintenanceCommentSelector =
      ".detail-lower-grid > section:first-child .activity-copy span";
    const maintenanceCropEntries = CAPTURE_BY_NAME.get(
      "pilot-maintenance-record-desktop",
    ).crop.map((entry) =>
      typeof entry === "string" ? { selector: entry, pad: 0, scale: 1 } : entry,
    );
    for (const { selector, pad = 0, scale = 1 } of maintenanceCropEntries) {
      if (pad > 0 && pad * scale < 8) {
        throw new Error(
          `The pilot-maintenance-record-desktop crop entry ${selector} does not pad (${pad}) and scale (${scale}) enough to keep its capture highlight border clear of the padded text.`,
        );
      }
    }
    const maintenanceCaptureReadiness = await browserEvaluate(
      cdp,
      `(async () => {
      // Each discontiguous region is scrolled individually (matching
      // captureDocumentRegions's own per-tile scroll just before it screenshots
      // each one), since the comment region can sit below the fold and would
      // otherwise read as "outside-viewport" only because of scroll position,
      // not because it is actually missing.
      const inspect = ${inspectCaptureElementVisibility.toString()};
      const viewport = { width: innerWidth, height: innerHeight };
      const nextFrame = () =>
        new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(resolve)));
      const regions = [];
      for (const selector of ${JSON.stringify(maintenanceCropEntries.map((entry) => entry.selector))}) {
        const element = document.querySelector(selector);
        if (element) {
          element.scrollIntoView({ block: "center", inline: "nearest" });
          await nextFrame();
        }
        const visibility = element ? inspect(element, viewport) : { visible: false };
        regions.push({
          selector,
          present: Boolean(element),
          text: element?.innerText?.trim() ?? null,
          visible: visibility.visible,
        });
      }
      const row = document.querySelector(".maintenance-list .maintenance-row");
      return {
        regions,
        rowDate: row?.querySelector("strong")?.innerText.trim() ?? null,
        rowLabel: row?.querySelector("span")?.innerText.trim() ?? null,
      };
    })()`,
    );
    const maintenanceNoteRegion = maintenanceCaptureReadiness.regions.find(
      (region) => region.selector === maintenanceNoteSelector,
    );
    const maintenanceCommentRegion = maintenanceCaptureReadiness.regions.find(
      (region) => region.selector === maintenanceCommentSelector,
    );
    if (
      maintenanceCaptureReadiness.regions.some(
        (region) => !region.present || !region.visible,
      ) ||
      !maintenanceCaptureReadiness.rowDate ||
      maintenanceCaptureReadiness.rowLabel !== "Service record" ||
      maintenanceNoteRegion?.text !== setup.maintenanceNote ||
      maintenanceCommentRegion?.text !== setup.pilotComment
    ) {
      throw new Error(
        `The PILOT maintenance saved-result regions did not show the expected date, note, and comment: ${JSON.stringify(
          maintenanceCaptureReadiness,
        )}.`,
      );
    }
    await capture("pilot-maintenance-record-desktop", setup.guideModelName);
  });

  await scenario("PILOT", "retire a charged guide battery", async () => {
    await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
    const retirementStart = browser.apiEventSequence;
    await visit(cdp, detailPath("batteries", setup.guideBatteryId), signal);
    await waitHeading(setup.guideBatteryName);
    await clickAndAcceptDialog(cdp, "Retire");
    const retirement = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        event.pathname === `/api/batteries/${setup.guideBatteryId}/retire` &&
        event.startedAtSequence > retirementStart,
      signal,
      "The PILOT guide battery retirement did not complete.",
    );
    if (retirement.status !== 204) {
      throw new Error(
        `The PILOT battery retirement returned HTTP ${retirement.status}.`,
      );
    }
    const retiredReloadStart = browser.apiEventSequence;
    await visit(cdp, detailPath("batteries", setup.guideBatteryId), signal);
    const retiredRead = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "GET" &&
        event.pathname === `/api/batteries/${setup.guideBatteryId}` &&
        event.startedAtSequence > retiredReloadStart &&
        event.batteryRecord &&
        event.status === 200,
      signal,
      "The retired PILOT guide battery did not reload authoritatively.",
    );
    if (
      retiredRead.batteryRecord.status !== "RETIRED" ||
      retiredRead.batteryRecord.cycles !== 8
    ) {
      throw new Error(
        `The reloaded PILOT battery did not retain its retired state and one successful charge: ${JSON.stringify(
          retiredRead.batteryRecord,
        )}.`,
      );
    }
    await assertTextAbsent(
      cdp,
      "Record charge",
      "retired PILOT battery charge control",
    );
    await waitForElementTextIncludes(
      cdp,
      ".charge-list",
      "1250 mAh added",
      signal,
      "saved battery charge after retirement",
    );
    await visit(cdp, `${FRONTEND_URL}/batteries`, signal);
    await waitHeading("Batteries");
    await waitForElementTextIncludes(
      cdp,
      ".data-table",
      setup.guideBatteryName,
      signal,
      "retired synthetic battery register row",
    );
    await waitForElementTextIncludes(
      cdp,
      ".data-table",
      "Retired",
      signal,
      "retired status in battery register",
    );
    await capture("pilot-batteries-register-desktop", setup.guideBatteryName);
    await clickRecordLink(cdp, setup.guideBatteryName, signal);
    await waitHeading(setup.guideBatteryName);
    await assertTextAbsent(
      cdp,
      "Record charge",
      "retired PILOT battery charge control",
    );
    await capture("pilot-battery-record-desktop", setup.guideBatteryName);
    await visit(cdp, `${FRONTEND_URL}/flights`, signal);
    await waitHeading("Flights");
    await click(cdp, ".page-heading button.button-primary");
    await waitForVisible(
      cdp,
      "#flight-pilot",
      "flight selector for retired-battery check",
      signal,
    );
    await selectOption(cdp, "#flight-pilot", setup.pilotName, signal);
    await waitForBrowser(
      cdp,
      `(() => [...(document.querySelector("#flight-batteries")?.options ?? [])]
      .some((option) => option.textContent.includes(${JSON.stringify(setup.flightBatteryName)})))()`,
      signal,
      "Active battery options did not load for the retired-battery check.",
    );
    const retiredChoicePresent = await browserEvaluate(
      cdp,
      `(() => {
      const select = document.querySelector("#flight-batteries");
      return [...(select?.options ?? [])].some((option) => option.textContent.includes(${JSON.stringify(setup.guideBatteryName)}));
    })()`,
    );
    if (retiredChoicePresent)
      throw new Error("The retired battery remained in active flight choices.");
  });

  await scenario("PILOT", "browse all resource details", async () => {
    await verifyAirfieldMaps("PILOT");
    for (const [kind, id, heading, histories] of [
      ["pilots", setup.pilotId, setup.pilotName, ["flights"]],
      [
        "models",
        setup.guideModelId,
        setup.guideModelName,
        ["flights", "maintenance"],
      ],
      ["airfields", setup.airfieldId, setup.airfieldName, ["flights"]],
      [
        "airfields",
        setup.guideAirfieldId,
        setup.guideAirfieldName,
        ["flights"],
      ],
      ["flights", setup.guideFlightId, setup.guideFlightEvent, []],
      [
        "batteries",
        setup.flightBatteryId,
        setup.flightBatteryName,
        ["flights"],
      ],
      [
        "batteries",
        setup.guideBatteryId,
        setup.guideBatteryName,
        ["flights", "charges"],
      ],
    ]) {
      await visit(cdp, detailPath(kind, id), signal);
      await waitForElementTextIncludes(
        cdp,
        ".workspace-content h1",
        kind === "flights" ? "Flight" : heading,
        signal,
        `${kind} detail`,
      );
      if (kind === "flights")
        await assertBodyIncludes(
          cdp,
          heading,
          "saved flight event on its detail record",
        );
      await assertDetailHistory(histories);
      await assertVisible(cdp, ".detail-grid", `${kind} detail values`);
    }
    for (const [kind, identity] of [
      ["pilots", setup.pilotName],
      ["models", setup.guideModelName],
      ["airfields", setup.guideAirfieldName],
      ["flights", setup.guideFlightEvent],
      ["batteries", setup.guideBatteryName],
    ]) {
      await visit(cdp, `${FRONTEND_URL}/${kind}`, signal);
      await waitHeading(
        {
          pilots: "Pilots",
          models: "Models",
          airfields: "Airfields",
          flights: "Flights",
          batteries: "Batteries",
        }[kind],
      );
      if (kind === "pilots")
        await findRecordAcrossPages(browser, identity, signal);
      else
        await waitForElementTextIncludes(
          cdp,
          ".data-table",
          identity,
          signal,
          `${kind} register data`,
        );
      if (kind === "airfields") {
        await assertVisibleEnabledNamedControlCount(
          cdp,
          "Add Airfield",
          1,
          "PILOT airfield create control",
        );
      }
    }
  });

  await scenario(
    "ADMIN",
    "UI-only shared model end-to-end workflow",
    async () => {
      const suffix = randomBytes(5).toString("hex");
      const pilotAName = GUIDE_EXAMPLES.pilot.uiFirst;
      const pilotBName = GUIDE_EXAMPLES.pilot.uiSecond;
      let airfieldName;
      const modelName = GUIDE_EXAMPLES.models.sharedWorkflow.name;
      const batteryName = "Shared workflow LiPo battery";
      const flightEvent = "Shared-aircraft practice flight";

      await signIn(cdp, FRONTEND_URL, setup.admin, signal);
      const pilotListStart = apiEvents.length;
      await visit(cdp, `${FRONTEND_URL}/pilots`, signal);
      await waitHeading("Pilots");
      await waitForApiReads(
        pilotListStart,
        [{ pathname: "/api/pilots" }],
        "Pilot register",
      );
      const createPilotInUi = async (name) => {
        await click(cdp, ".page-heading button.button-primary");
        await waitForVisible(cdp, "#pilot-name", "pilot creation form", signal);
        await setValue(cdp, "#pilot-name", name);
        await setValue(
          cdp,
          "#pilot-description",
          "Synthetic pilot created through the browser UI.",
        );
        await setValue(
          cdp,
          "#pilot-registration",
          `UI-${suffix}-${name === pilotAName ? "A" : "B"}`,
        );
        const createStart = apiEvents.at(-1)?.sequence ?? 0;
        await clickText(cdp, "Save pilot", {
          selector: 'form.modal-body button[type="submit"]',
          exact: true,
        });
        await waitForApiResponses(
          browser,
          createStart,
          ["/api/pilots"],
          signal,
          "The UI-created pilot register did not refresh.",
        );
        const created = apiEvents.filter(
          (event) =>
            event.type === "response" &&
            event.startedAtSequence > createStart &&
            event.method === "POST" &&
            event.pathname === "/api/pilots",
        );
        if (created.length !== 1 || created[0].status !== 201) {
          throw new Error(
            "The pilot was not created by exactly one successful UI request.",
          );
        }
        await findRecordAcrossPages(browser, name, signal);
      };
      await createPilotInUi(pilotAName);
      await createPilotInUi(pilotBName);

      const usersStart = apiEvents.length;
      await visit(cdp, `${FRONTEND_URL}/users`, signal);
      await waitHeading("Users & access");
      await waitForApiReads(
        usersStart,
        [{ pathname: "/api/users" }, { pathname: "/api/pilots" }],
        "User manager assignment view",
      );
      await findManagerAssignmentAcrossPages(browser, pilotBName, signal);
      const managerSelector = `select[aria-label="Select manager for ${pilotBName}"]`;
      await waitForVisible(
        cdp,
        managerSelector,
        "Pilot B manager selector",
        signal,
      );
      await selectOption(cdp, managerSelector, setup.pilot.username, signal, {
        exact: true,
      });
      await click(cdp, `button[aria-label="Assign manager to ${pilotBName}"]`);
      await waitForBrowser(
        cdp,
        `(() => {
      const row = [...document.querySelectorAll(".assignment-row")]
        .find((element) => element.innerText.includes(${JSON.stringify(pilotBName)}));
      return Boolean(row?.innerText.includes(${JSON.stringify(setup.pilot.username)}));
    })()`,
        signal,
        "The synthetic PILOT account was not assigned to UI-created Pilot B.",
      );

      const airfieldsStart = apiEvents.length;
      await visit(cdp, `${FRONTEND_URL}/airfields`, signal);
      await waitHeading("Airfields");
      await waitForApiReads(
        airfieldsStart,
        [{ pathname: "/api/airfields" }],
        "Airfield register",
      );
      const visibleAirfields = await browserEvaluate(
        cdp,
        `(() => [...document.querySelectorAll(".data-table tbody tr")]
      .map((row) => row.querySelector("td:first-child a")?.innerText.trim()).filter(Boolean))()`,
      );
      const existingAirfield =
        visibleAirfields.find((name) => name === setup.guideAirfieldName) ??
        visibleAirfields[0];
      if (existingAirfield) {
        airfieldName = existingAirfield;
      } else {
        airfieldName = GUIDE_EXAMPLES.airfields.guide.name;
        await click(cdp, ".page-heading button.button-primary");
        await waitForVisible(
          cdp,
          "#airfield-name",
          "UI airfield creation form",
          signal,
        );
        await setValue(cdp, "#airfield-name", airfieldName);
        await setValue(
          cdp,
          "#airfield-latitude",
          GUIDE_EXAMPLES.airfields.guide.editedCoordinates.latitude,
        );
        await setValue(
          cdp,
          "#airfield-longitude",
          GUIDE_EXAMPLES.airfields.guide.editedCoordinates.longitude,
        );
        await clickText(cdp, "Save airfield", {
          selector: 'form.modal-body button[type="submit"]',
          exact: true,
        });
        await waitForElementTextIncludes(
          cdp,
          ".data-table",
          airfieldName,
          signal,
          "UI-created airfield row",
        );
      }

      const modelListStart = apiEvents.length;
      await visit(cdp, `${FRONTEND_URL}/models`, signal);
      await waitHeading("Models");
      await waitForApiReads(
        modelListStart,
        [{ pathname: "/api/models" }, { pathname: "/api/pilots" }],
        "Model register and pilot references",
      );
      await click(cdp, ".page-heading button.button-primary");
      await waitForVisible(
        cdp,
        "#model-pilot",
        "UI model initial pilot selector",
        signal,
      );
      await selectOption(cdp, "#model-pilot", pilotAName, signal, {
        exact: true,
      });
      await setValue(cdp, "#model-name", modelName);
      await selectOption(
        cdp,
        "#model-type",
        GUIDE_EXAMPLES.models.sharedWorkflow.label,
        signal,
        { exact: true },
      );
      await clickText(cdp, "Save model", {
        selector: 'form.modal-body button[type="submit"]',
        exact: true,
      });
      await waitForElementTextIncludes(
        cdp,
        ".data-table",
        modelName,
        signal,
        "UI-created model row",
      );
      const modelReadsStart = apiEvents.length;
      await clickRecordLink(cdp, modelName, signal);
      await waitHeading(modelName);
      const modelPath = await browserEvaluate(cdp, "location.pathname");
      const modelMatch = modelPath.match(/^\/models\/(\d+)$/);
      if (!modelMatch)
        throw new Error(
          "The visible model link did not open its model detail.",
        );
      const modelId = modelMatch[1];
      await waitForApiReads(
        modelReadsStart,
        [
          { pathname: `/api/models/${modelId}` },
          { pathname: "/api/flights", modelId },
          { pathname: `/api/models/${modelId}/maintenance` },
          { pathname: `/api/models/${modelId}/comments` },
          { pathname: `/api/models/${modelId}/audit` },
        ],
        "Model detail",
      );
      await assertVisible(
        cdp,
        'button[aria-label="Edit pilot associations"]',
        "admin association editor",
      );
      await clickText(cdp, "Edit pilot associations");
      await waitForVisible(
        cdp,
        ".association-options",
        "UI model association editor",
        signal,
      );
      await clickText(cdp, pilotBName, {
        selector: "label.association-option",
        exact: true,
      });
      await clickText(cdp, "Save associations", {
        selector: ".modal-body button.button-primary",
        exact: true,
      });
      await waitForElementTextIncludes(
        cdp,
        ".detail-grid",
        pilotAName,
        signal,
        "initial model pilot",
      );
      await waitForElementTextIncludes(
        cdp,
        ".detail-grid",
        pilotBName,
        signal,
        "added shared pilot",
      );

      await clickText(cdp, "Edit pilot associations");
      await waitForVisible(
        cdp,
        ".association-options",
        "association editor for staged-removal cancel",
        signal,
      );
      const readStagedPilotMembership = async () =>
        browserEvaluate(
          cdp,
          `(() => {
      const membership = {};
      for (const name of [${JSON.stringify(pilotAName)}, ${JSON.stringify(pilotBName)}]) {
        const label = [...document.querySelectorAll("label.association-option")]
          .find((option) => option.innerText.trim() === name);
        membership[name] = label?.querySelector("input[type=checkbox]")?.checked ?? null;
      }
      return membership;
    })()`,
        );
      const initialMembership = await readStagedPilotMembership();
      if (
        initialMembership[pilotAName] !== true ||
        initialMembership[pilotBName] !== true
      ) {
        throw new Error(
          "Pilot A and Pilot B were not both checked in the initial association editor state.",
        );
      }
      await clickText(cdp, pilotAName, {
        selector: "label.association-option",
        exact: true,
      });
      await clickText(cdp, pilotBName, {
        selector: "label.association-option",
        exact: true,
      });
      const allUnchecked = await readStagedPilotMembership();
      const saveDisabledWithEmptyDraft = await browserEvaluate(
        cdp,
        'document.querySelector(".modal-body button.button-primary")?.disabled ?? null',
      );
      if (
        allUnchecked[pilotAName] !== false ||
        allUnchecked[pilotBName] !== false ||
        saveDisabledWithEmptyDraft !== true
      ) {
        throw new Error(
          "Removing both checked pilots did not change the application draft to its disabled empty state.",
        );
      }
      await clickText(cdp, pilotAName, {
        selector: "label.association-option",
        exact: true,
      });
      const associationPath = `/api/models/${modelId}/pilots`;
      const mutationsBeforeCancel = apiEvents.filter(
        (event) =>
          event.type === "request" &&
          ["POST", "DELETE"].includes(event.method) &&
          (event.pathname === associationPath ||
            event.pathname.startsWith(`${associationPath}/`)),
      ).length;
      const stagedRemoval = await browserEvaluate(
        cdp,
        `(() => {
      const label = [...document.querySelectorAll("label.association-option")]
        .find((option) => option.innerText.trim() === ${JSON.stringify(pilotBName)});
      return label?.querySelector("input[type=checkbox]")?.checked === false;
    })()`,
      );
      const stagedMembership = await readStagedPilotMembership();
      const saveEnabledWithRemovalDraft = await browserEvaluate(
        cdp,
        'document.querySelector(".modal-body button.button-primary")?.disabled === false',
      );
      if (
        !stagedRemoval ||
        stagedMembership[pilotAName] !== true ||
        stagedMembership[pilotBName] !== false ||
        !saveEnabledWithRemovalDraft
      ) {
        throw new Error(
          "The application did not show the intended Pilot B removal draft before cancellation.",
        );
      }
      await clickText(cdp, "Cancel", {
        selector: ".modal-body button.button-secondary",
        exact: true,
      });
      await waitForBrowser(
        cdp,
        "!document.querySelector('[role=\"dialog\"]')",
        signal,
        "The cancelled pilot-removal editor did not close.",
      );
      const focusText = await browserEvaluate(
        cdp,
        'document.activeElement?.innerText.trim() ?? ""',
      );
      if (focusText !== "Edit pilot associations") {
        throw new Error(
          "Cancelling staged removal did not restore focus to the association editor trigger.",
        );
      }
      const mutationsAfterCancel = apiEvents.filter(
        (event) =>
          event.type === "request" &&
          ["POST", "DELETE"].includes(event.method) &&
          (event.pathname === associationPath ||
            event.pathname.startsWith(`${associationPath}/`)),
      ).length;
      if (mutationsAfterCancel !== mutationsBeforeCancel) {
        throw new Error(
          "Cancelling staged pilot removal sent an association request.",
        );
      }
      const membershipAfterCancel = await browserEvaluate(
        cdp,
        `(() => {
      const details = document.querySelector(".detail-grid")?.innerText ?? "";
      return {
        pilotA: details.includes(${JSON.stringify(pilotAName)}),
        pilotB: details.includes(${JSON.stringify(pilotBName)}),
      };
    })()`,
      );
      if (!membershipAfterCancel.pilotA || !membershipAfterCancel.pilotB) {
        throw new Error(
          "Cancelling the application-owned removal draft changed persisted model memberships.",
        );
      }
      await waitForElementTextIncludes(
        cdp,
        ".detail-grid",
        pilotBName,
        signal,
        "retained association after cancel",
      );

      let sharedModelPath;
      const pilotDetailPaths = [];
      for (const pilotName of [pilotAName, pilotBName]) {
        await visit(cdp, `${FRONTEND_URL}/pilots`, signal);
        await waitHeading("Pilots");
        const pilotReadsStart = apiEvents.length;
        await clickRecordLinkAcrossPages(browser, pilotName, signal);
        await waitHeading(pilotName);
        await waitForElementTextIncludes(
          cdp,
          ".related-list",
          modelName,
          signal,
          `shared model on ${pilotName} detail`,
        );
        const pilotPath = await browserEvaluate(cdp, "location.pathname");
        const pilotMatch = pilotPath.match(/^\/pilots\/(\d+)$/);
        if (!pilotMatch)
          throw new Error(
            `The visible pilot link did not open ${pilotName} detail.`,
          );
        const pilotId = pilotMatch[1];
        pilotDetailPaths.push({ name: pilotName, pilotId });
        await waitForApiReads(
          pilotReadsStart,
          [
            { pathname: `/api/pilots/${pilotId}` },
            { pathname: "/api/flights", pilotId },
            { pathname: "/api/models", pilotId },
            { pathname: `/api/pilots/${pilotId}/comments` },
            { pathname: `/api/pilots/${pilotId}/audit` },
          ],
          `${pilotName} detail`,
        );
        const visibleModelPaths = await browserEvaluate(
          cdp,
          `(() => [...document.querySelectorAll(".related-list .related-row")]
        .filter((link) => link.innerText.includes(${JSON.stringify(modelName)}))
        .map((link) => new URL(link.href, location.origin).pathname))()`,
        );
        const expectedPath = new URL(detailPath("models", modelId)).pathname;
        if (
          visibleModelPaths.length !== 1 ||
          visibleModelPaths[0] !== expectedPath
        ) {
          throw new Error(
            `${pilotName} did not expose one visible link to the same shared model.`,
          );
        }
        if (sharedModelPath && visibleModelPaths[0] !== sharedModelPath) {
          throw new Error(
            "Pilot A and Pilot B linked to different model records.",
          );
        }
        sharedModelPath = visibleModelPaths[0];
        await clickText(cdp, modelName, {
          selector: ".related-list .related-row",
          exact: false,
        });
        await waitHeading(modelName);
        await waitForElementTextIncludes(
          cdp,
          ".detail-grid",
          pilotAName,
          signal,
          "Pilot A on shared model detail",
        );
        await waitForElementTextIncludes(
          cdp,
          ".detail-grid",
          pilotBName,
          signal,
          "Pilot B on shared model detail",
        );
      }

      await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
      const batteryPageStart = apiEvents.length;
      await visit(cdp, `${FRONTEND_URL}/batteries`, signal);
      await waitHeading("Batteries");
      await waitForApiReads(
        batteryPageStart,
        [{ pathname: "/api/pilots" }, { pathname: "/api/batteries" }],
        "Pilot B battery register",
      );
      await click(cdp, ".page-heading button.button-primary");
      await waitForVisible(
        cdp,
        "#battery-pilot",
        "Pilot B battery pilot selector",
        signal,
      );
      await selectOption(cdp, "#battery-pilot", pilotBName, signal, {
        exact: true,
      });
      await setValue(cdp, "#battery-name", batteryName);
      await setValue(cdp, "#battery-cells", "3");
      await setValue(cdp, "#battery-capacity", "2100");
      await setValue(cdp, "#battery-c-rating", "40");
      await setValue(cdp, "#battery-date", "2026-02-01");
      await clickText(cdp, "Save battery", {
        selector: 'form.modal-body button[type="submit"]',
        exact: true,
      });
      await waitForElementTextIncludes(
        cdp,
        ".data-table",
        batteryName,
        signal,
        "UI-created Pilot B battery",
      );

      const flightPageStart = apiEvents.length;
      await visit(cdp, `${FRONTEND_URL}/flights`, signal);
      await waitHeading("Flights");
      await click(cdp, ".page-heading button.button-primary");
      await waitForVisible(
        cdp,
        "#flight-pilot",
        "Pilot B flight pilot selector",
        signal,
      );
      await selectOption(cdp, "#flight-pilot", pilotBName, signal, {
        exact: true,
      });
      const selectedPilotId = await browserEvaluate(
        cdp,
        'document.querySelector("#flight-pilot")?.value ?? ""',
      );
      await waitForApiReads(
        flightPageStart,
        [
          { pathname: "/api/pilots" },
          { pathname: "/api/airfields" },
          { pathname: "/api/batteries" },
          { pathname: "/api/models", pilotId: selectedPilotId },
        ],
        "Pilot B flight selector",
      );
      const batteryResponseDeadline = Date.now() + 15_000;
      let batteryResponse;
      while (Date.now() < batteryResponseDeadline) {
        batteryResponse = apiEvents.findLast(
          (event) =>
            event.type === "response" &&
            event.method === "GET" &&
            event.pathname === "/api/batteries" &&
            event.status === 200 &&
            (event.batterySummary || event.batterySummaryUnavailable),
        );
        if (batteryResponse) break;
        await delay(100, signal);
      }
      if (
        !batteryResponse?.batterySummary?.some(
          (battery) =>
            battery.name === batteryName &&
            String(battery.pilotId) === String(selectedPilotId) &&
            battery.status === "ACTIVE",
        )
      ) {
        const observed =
          batteryResponse?.batterySummary
            ?.map(
              (battery) =>
                `${battery.name} (${battery.pilotId}, ${battery.status})`,
            )
            .join(", ") ?? "response body unavailable";
        throw new Error(
          `Pilot B battery read did not contain the UI-created active battery; observed: ${observed}.`,
        );
      }
      const filterDeadline = Date.now() + 15_000;
      let filteredModels;
      while (Date.now() < filterDeadline) {
        filteredModels = apiEvents.findLast(
          (event) =>
            event.type === "response" &&
            event.method === "GET" &&
            event.pathname === "/api/models" &&
            event.pilotId === selectedPilotId &&
            event.status === 200,
        );
        if (
          filteredModels?.modelSummary ||
          filteredModels?.modelSummaryUnavailable
        )
          break;
        await delay(100, signal);
      }
      if (
        !filteredModels?.modelSummary?.some(
          (model) =>
            model.name === modelName && model.pilotNames.includes(pilotBName),
        )
      ) {
        const observed =
          filteredModels?.modelSummary?.map((model) => model.name).join(", ") ??
          "filtered response body unavailable";
        throw new Error(
          `Pilot B filtered model API response omitted the shared model; observed: ${observed}.`,
        );
      }
      await waitForSelector(cdp, "#flight-model", modelName, signal, {
        pilotName: pilotBName,
        requireUnique: true,
      });
      const modelSelector = await browserEvaluate(
        cdp,
        `(() => {
      const select = document.querySelector("#flight-model");
      return { enabled: Boolean(select && !select.disabled), options: [...(select?.options ?? [])]
        .map((option) => ({ text: option.textContent.trim(), value: option.value, disabled: option.disabled })) };
    })()`,
      );
      if (!resolveUniqueOption(modelSelector, modelName)) {
        throw new Error(
          "The visible Pilot B flight selector did not uniquely resolve the shared model by name.",
        );
      }
      await selectOption(cdp, "#flight-model", modelName, signal);
      await selectOption(cdp, "#flight-airfield", airfieldName, signal, {
        exact: true,
      });
      await selectOption(cdp, "#flight-batteries", batteryName, signal, {
        multiple: true,
      });
      const takeoff = new Date(Date.now() - 3_600_000);
      await setValue(
        cdp,
        "#flight-takeoff",
        new Date(takeoff.getTime() - takeoff.getTimezoneOffset() * 60_000)
          .toISOString()
          .slice(0, 16),
      );
      await setValue(cdp, "#flight-duration", "120");
      await setValue(cdp, "#flight-event", flightEvent);
      await clickText(cdp, "Save flight", {
        selector: 'form.modal-body button[type="submit"]',
        exact: true,
      });
      await waitForElementTextIncludes(
        cdp,
        ".data-table",
        flightEvent,
        signal,
        "UI-created Pilot B flight",
      );
      const flightDetailStart = apiEvents.length;
      await clickRecordLink(cdp, flightEvent, signal);
      await waitForElementTextIncludes(
        cdp,
        ".detail-grid",
        pilotBName,
        signal,
        "Pilot B as actual flight pilot",
      );
      await waitForElementTextIncludes(
        cdp,
        ".detail-grid",
        modelName,
        signal,
        "same shared model on Pilot B flight",
      );
      const flightRoute = await browserEvaluate(cdp, "location.pathname");
      const flightMatch = flightRoute.match(/^\/flights\/(\d+)$/);
      if (!flightMatch)
        throw new Error(
          "The visible flight link did not open the saved flight record.",
        );
      await waitForApiReads(
        flightDetailStart,
        [{ pathname: `/api/flights/${flightMatch[1]}` }],
        "Saved Pilot B flight detail",
      );
      if (
        pilotDetailPaths.length !== 2 ||
        pilotDetailPaths[0].name !== pilotAName ||
        pilotDetailPaths[1].name !== pilotBName
      ) {
        throw new Error(
          "The workflow did not follow visible links to both pilot detail views.",
        );
      }
    },
  );

  await scenario(
    "VIEWER",
    "browse, back navigation, and read-only controls",
    async () => {
      await signIn(cdp, FRONTEND_URL, setup.viewer, signal);
      await assertShell(cdp, "VIEWER", false, signal);
      await verifyAirfieldMaps("VIEWER");
      const viewerRecords = [
        {
          kind: "pilots",
          id: setup.pilotId,
          label: "Pilots",
          identity: setup.pilotName,
          list: "viewer-pilots-register-desktop",
          detail: "viewer-pilot-record-desktop",
          history: ["flights"],
        },
        {
          kind: "models",
          id: setup.guideModelId,
          label: "Models",
          identity: setup.guideModelName,
          list: "viewer-model-register-desktop",
          detail: "viewer-model-record-desktop",
          history: ["flights", "maintenance"],
          flightIdentity: setup.pilotName,
        },
        {
          kind: "airfields",
          id: setup.guideAirfieldId,
          label: "Airfields",
          identity: setup.guideAirfieldName,
          list: "viewer-airfields-register-desktop",
          detail: "viewer-airfield-record-desktop",
          history: ["flights"],
        },
        {
          kind: "flights",
          id: setup.guideEmptyFlightId,
          label: "Flights",
          identity: setup.guideEmptyFlightEvent,
          list: "viewer-flights-register-desktop",
          detail: "viewer-flight-record-desktop",
          history: [],
        },
        {
          kind: "batteries",
          id: setup.guideBatteryId,
          label: "Batteries",
          identity: setup.guideBatteryName,
          list: "viewer-batteries-register-desktop",
          detail: "viewer-battery-record-desktop",
          history: ["flights"],
        },
      ];
      viewerRecords[0].flightIdentity = setup.guideModelName;
      viewerRecords[2].flightIdentity = setup.guideModelName;
      viewerRecords[4].flightIdentity = setup.guideModelName;
      for (const item of viewerRecords) {
        await visit(cdp, `${FRONTEND_URL}/${item.kind}`, signal);
        await waitHeading(item.label);
        if (item.kind === "pilots")
          await findRecordAcrossPages(browser, item.identity, signal);
        else
          await waitForElementTextIncludes(
            cdp,
            ".data-table",
            item.identity,
            signal,
            `${item.label} synthetic register record`,
          );
        if (item.kind === "models") {
          const visibleModels = await browserEvaluate(
            cdp,
            `(() => {
          const rows = [...document.querySelectorAll(".data-table tbody tr")];
          return Object.fromEntries(${JSON.stringify([
            GUIDE_EXAMPLES.models.plane,
            GUIDE_EXAMPLES.models.drone,
            GUIDE_EXAMPLES.models.sharedWorkflow,
          ])}.map((example) => {
            const matches = rows.filter((row) =>
              row.querySelector("a.table-link .cell-with-image-text")?.childNodes[0]?.textContent?.trim()
                === example.name);
            return [example.name, matches.length === 1 && matches[0].innerText.includes(example.label)];
          }));
        })()`,
          );
          if (Object.values(visibleModels).some((visible) => !visible)) {
            throw new Error(
              `The VIEWER model register did not preserve both exact example identities and types: ${JSON.stringify(visibleModels)}.`,
            );
          }
        }
        if (item.kind === "airfields") {
          await assertAirfieldRegister(
            cdp,
            [
              GUIDE_EXAMPLES.airfields.shared,
              {
                name: GUIDE_EXAMPLES.airfields.guide.name,
                coordinates: GUIDE_EXAMPLES.airfields.guide.editedCoordinates,
              },
            ],
            "VIEWER airfield register",
          );
        }
        await assertAbsent(
          cdp,
          ".page-heading button.button-primary",
          `${item.label} create control`,
        );
        if (item.kind !== "airfields") await capture(item.list, item.identity);
        await clickRecordLinkAcrossPages(browser, item.identity, signal);
        await waitForElementTextIncludes(
          cdp,
          ".workspace-content h1",
          item.kind === "flights" ? "Flight" : item.identity,
          signal,
          `${item.label} detail`,
        );
        if (item.kind === "flights")
          await assertBodyIncludes(
            cdp,
            item.identity,
            "viewer flight detail event",
          );
        if (item.kind === "flights") {
          await assertBodyIncludes(
            cdp,
            "1 each",
            "viewer-visible shared takeoff/landing count",
          );
          await assertAbsent(
            cdp,
            "#edit-flight-takeoff-landing-count",
            "VIEWER flight count correction control",
          );
        }
        await assertDetailHistory(item.history);
        if (item.flightIdentity)
          await assertRelatedFlight(
            setup.guideFlightId,
            item.flightIdentity,
            `${item.label.toLowerCase()} flight`,
          );
        await assertAuditEntries();
        if (item.kind === "models") {
          await assertAbsent(
            cdp,
            'button[aria-label="Edit pilot associations"]',
            "VIEWER pilot association editor control",
          );
          await assertBodyIncludes(
            cdp,
            setup.pilotComment,
            "pilot-authored synthetic model comment",
          );
          await waitForBrowser(
            cdp,
            `(() => [...document.querySelectorAll(".maintenance-entry")]
          .filter((entry) => entry.innerText.includes("Service record")).length === 1)()`,
            signal,
            "The viewer model detail did not show its expected saved maintenance entry.",
          );
          await clickText(cdp, "Notes & audit", { exact: false });
          await waitForElementTextIncludes(
            cdp,
            ".history-details",
            setup.maintenanceNote,
            signal,
            "viewer-visible synthetic maintenance note in the saved entry audit",
          );
        }
        if (item.kind === "batteries")
          await assertRelatedFlight(
            setup.guideFlightId,
            setup.guideModelName,
            "battery flight",
          );
        await assertViewerReadOnly();
        if (item.kind !== "batteries" && item.kind !== "airfields")
          await capture(item.detail, item.identity);
        await clickText(cdp, `Back to ${item.label.toLowerCase()}`, {
          exact: false,
        });
        await waitForBrowser(
          cdp,
          `location.pathname === ${JSON.stringify(`/${item.kind}`)}`,
          signal,
          `${item.label} Back to register control did not return to the register.`,
        );
        await waitHeading(item.label);
        await waitForElementTextIncludes(
          cdp,
          ".data-table",
          item.identity,
          signal,
          `${item.label} register after back navigation`,
        );
      }
      await visit(cdp, `${FRONTEND_URL}/batteries`, signal);
      await waitHeading("Batteries");
      await waitForElementTextIncludes(
        cdp,
        ".data-table",
        setup.guideBatteryName,
        signal,
        "charged synthetic battery register row",
      );
      await clickRecordLink(cdp, setup.guideBatteryName, signal);
      await waitHeading(setup.guideBatteryName);
      await assertDetailHistory(["charges"]);
      const viewerChargeEntry = await browserEvaluate(
        cdp,
        `(() => {
      const rows = [...document.querySelectorAll(".charge-row")];
      return rows.length === 1 && rows[0].innerText.includes("1250 mAh added")
        && ["C1 3.710V", "C2 3.720V", "C3 3.730V"].every((value) => rows[0].innerText.includes(value));
    })()`,
      );
      if (!viewerChargeEntry)
        throw new Error(
          "The viewer charged-battery detail did not show its expected synthetic charge entry and cell voltages.",
        );
      await assertAuditEntries();
      await assertViewerReadOnly();
      await capture("viewer-battery-record-desktop", setup.guideBatteryName);
      await clickText(cdp, "Back to batteries", { exact: false });
      await waitForBrowser(
        cdp,
        'location.pathname === "/batteries"',
        signal,
        "The charged battery Back to register control did not return to the register.",
      );
      await waitHeading("Batteries");
      await waitForElementTextIncludes(
        cdp,
        ".data-table",
        setup.guideBatteryName,
        signal,
        "The charged synthetic battery register after back navigation",
      );
      await cdp.send("Page.navigate", { url: `${FRONTEND_URL}/users` });
      await waitForBrowser(
        cdp,
        'location.pathname === "/" && Boolean(document.querySelector(".workspace-frame"))',
        signal,
        "Viewer direct /users navigation did not return to the non-admin view.",
      );
      await assertShell(cdp, "VIEWER", false, signal);
    },
  );

  await scenario("VIEWER", "supported comment", async () => {
    await visit(cdp, detailPath("models", setup.guideModelId), signal);
    await waitHeading(setup.guideModelName);
    await assertViewerReadOnly();
    await waitForVisible(
      cdp,
      "#comment-text",
      "viewer supported comment form",
      signal,
    );
    setup.viewerComment = "Synthetic VIEWER guide comment";
    await setValue(cdp, "#comment-text", setup.viewerComment);
    const viewerCommentForm = await browserEvaluate(
      cdp,
      `(() => ({
      route: location.pathname,
      text: document.querySelector("#comment-text")?.value ?? null,
      addButton: [...document.querySelectorAll(".comment-form button")]
        .some((button) => button.innerText.includes("Add comment")),
    }))()`,
    );
    if (
      viewerCommentForm.route !== `/models/${setup.guideModelId}` ||
      viewerCommentForm.text !== setup.viewerComment ||
      !viewerCommentForm.addButton
    ) {
      throw new Error(
        `The VIEWER comment form did not show the expected route and synthetic note: ${JSON.stringify(
          viewerCommentForm,
        )}.`,
      );
    }
    await capture("viewer-comment-form", setup.viewerComment);
    const viewerCommentStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Add comment");
    const viewerCommentResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        event.pathname === `/api/models/${setup.guideModelId}/comments` &&
        event.startedAtSequence > viewerCommentStart,
      signal,
      "The VIEWER supported comment request did not complete.",
    );
    if (viewerCommentResponse.status !== 201) {
      throw new Error(
        `The VIEWER supported comment returned HTTP ${viewerCommentResponse.status}.`,
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".activity-list",
      setup.viewerComment,
      signal,
      "viewer comment persistence",
    );
    const viewerCommentReloadStart = apiEvents.at(-1)?.sequence ?? 0;
    await visit(cdp, detailPath("models", setup.guideModelId), signal);
    await waitForApiResponses(
      browser,
      viewerCommentReloadStart,
      [
        `/api/models/${setup.guideModelId}`,
        `/api/models/${setup.guideModelId}/comments`,
      ],
      signal,
      "The VIEWER model comment did not reload successfully.",
    );
    await waitForElementTextIncludes(
      cdp,
      ".activity-list",
      setup.viewerComment,
      signal,
      "viewer comment after reload",
    );
    await assertViewerReadOnly();
    const commentControls = await browserEvaluate(
      cdp,
      `(() => {
      const item = [...document.querySelectorAll(".activity-item")]
        .find((element) => element.innerText.includes(${JSON.stringify(setup.viewerComment)}));
      return Boolean(item?.querySelector("button, a[aria-label*=edit i], a[aria-label*=delete i]"));
    })()`,
    );
    if (commentControls)
      throw new Error("The viewer comment exposed an edit or delete control.");
    // viewer-comment-record now targets the whole activity row (not just the
    // text span), so confirm the author/text/time it promises in viewer.md
    // are all present on the matched row and the row itself is unclipped
    // before spending the capture.
    const viewerCommentRowReadiness = await browserEvaluate(
      cdp,
      `(async () => {
      const inspect = ${inspectCaptureElementVisibility.toString()};
      const viewport = { width: innerWidth, height: innerHeight };
      const item = [...document.querySelectorAll(".detail-lower-grid > section:first-child .activity-item")]
        .find((element) => element.innerText.includes(${JSON.stringify(setup.viewerComment)}));
      if (!item) return { present: false };
      // Scroll the matched row into view first: its on-screen position
      // (not just its existence) depends on scroll, and a below-the-fold row
      // would otherwise read as "outside-viewport" for a reason unrelated to
      // whether the row itself is actually intact.
      item.scrollIntoView({ block: "center", inline: "nearest" });
      await new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(resolve)));
      const visibility = inspect(item, viewport);
      return {
        present: true,
        visible: visibility.visible,
        author: item.querySelector("strong")?.innerText.trim() ?? null,
        text: item.querySelector(".activity-copy span")?.innerText.trim() ?? null,
        time: item.querySelector("time")?.innerText.trim() ?? null,
      };
    })()`,
    );
    if (
      !viewerCommentRowReadiness.present ||
      !viewerCommentRowReadiness.visible ||
      !viewerCommentRowReadiness.author ||
      viewerCommentRowReadiness.text !== setup.viewerComment ||
      !viewerCommentRowReadiness.time
    ) {
      throw new Error(
        `The VIEWER comment row did not show its author, text, and time ready for capture: ${JSON.stringify(
          viewerCommentRowReadiness,
        )}.`,
      );
    }
    await capture("viewer-comment-record", setup.viewerComment);
  });

  const backupBrowserEvidence = {};
  const backupRequestPattern = "*://127.0.0.1:5173/api/data-transfers/backup*";
  await scenario("ADMIN", "complete JSON backup export", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await assertShell(cdp, "ADMIN", true, signal);
    await visit(cdp, `${FRONTEND_URL}/data-transfer`, signal);
    await waitHeading("Data transfer");
    await waitForElementTextIncludes(
      cdp,
      ".backup-warning",
      "stored password hashes and private history",
      signal,
      "sensitive backup warning",
    );
    await waitForVisible(
      cdp,
      ".backup-warning button.button-primary",
      "JSON backup download action",
      signal,
    );
    await capture("admin-data-transfer-desktop", "Sensitive backup file");

    const downloadsBeforePending = browser.downloads.length;
    const pendingStart = browser.apiEventSequence;
    const pendingState = {};
    const removePendingListener = cdp.on("Fetch.requestPaused", (request) => {
      if (
        new URL(request.request.url).pathname === "/api/data-transfers/backup"
      ) {
        pendingState.request = request;
      }
    });
    await cdp.send("Fetch.enable", {
      patterns: [{ urlPattern: backupRequestPattern, requestStage: "Request" }],
    });
    try {
      await click(cdp, ".backup-warning button.button-primary");
      await waitForBrowser(
        cdp,
        'document.querySelector(".data-transfer-view [role=status]")?.innerText.includes("Preparing")',
        signal,
        "The backup request did not expose its loading state.",
      );
      const paused = await waitForFetchPause(
        "/api/data-transfers/backup",
        pendingState,
        signal,
      );
      await click(cdp, '.primary-nav a[href="/flights"]');
      await waitHeading("Flights");
      await cdp.send("Fetch.continueRequest", { requestId: paused.requestId });
      const resumedResponse = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/data-transfers/backup" &&
          event.method === "GET" &&
          event.startedAtSequence > pendingStart,
        signal,
        "The deferred browser backup request did not finish after SPA navigation.",
      );
      if (
        resumedResponse.status !== 200 ||
        browser.downloads.length !== downloadsBeforePending
      ) {
        throw new Error(
          "A pending response after navigation activated a stale backup download.",
        );
      }
      await visit(cdp, `${FRONTEND_URL}/data-transfer`, signal);
      await waitHeading("Data transfer");
      await assertTextAbsent(
        cdp,
        "Backup download started",
        "stale backup success state after revisiting",
      );
      backupBrowserEvidence.pendingNavigation = {
        requestPaused: true,
        responseStatus: resumedResponse.status,
        routeAfterResponse: "/data-transfer",
        downloadActivated: false,
        staleSuccessShown: false,
      };
    } finally {
      removePendingListener();
      await cdp.send("Fetch.disable").catch(() => {});
    }

    const failureState = {};
    const removeFailureListener = cdp.on("Fetch.requestPaused", (request) => {
      if (
        new URL(request.request.url).pathname === "/api/data-transfers/backup"
      ) {
        failureState.request = request;
      }
    });
    await cdp.send("Fetch.enable", {
      patterns: [{ urlPattern: backupRequestPattern, requestStage: "Request" }],
    });
    const errorStart = browser.apiEventSequence;
    try {
      await click(cdp, ".backup-warning button.button-primary");
      const paused = await waitForFetchPause(
        "/api/data-transfers/backup",
        failureState,
        signal,
      );
      const failureBody = Buffer.from(
        JSON.stringify({
          timestamp: new Date().toISOString(),
          status: 503,
          error: "Service Unavailable",
          message: "Synthetic export failure.",
          fieldErrors: {},
        }),
      ).toString("base64");
      await cdp.send("Fetch.fulfillRequest", {
        requestId: paused.requestId,
        responseCode: 503,
        responseHeaders: [{ name: "Content-Type", value: "application/json" }],
        body: failureBody,
      });
      await waitForBrowser(
        cdp,
        'document.querySelector(".data-transfer-view [role=alert]")?.innerText.includes("Synthetic export failure.")',
        signal,
        "The UI did not show the synthetic backup failure or retry action.",
      );
      const failedResponse = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/data-transfers/backup" &&
          event.method === "GET" &&
          event.startedAtSequence > errorStart,
        signal,
        "The expected synthetic backup error response was not observed.",
      );
      if (failedResponse.status !== 503)
        throw new Error(
          "The synthetic failure fixture did not return HTTP 503.",
        );
      await waitForVisible(
        cdp,
        ".data-transfer-view button.button-secondary",
        "backup retry action",
        signal,
      );
      const expectedIssue = "503 /api/data-transfers/backup";
      const expectedIssueIndex = issues.indexOf(expectedIssue);
      if (expectedIssueIndex < 0)
        throw new Error(
          "The synthetic backup error response was not recorded.",
        );
      issues.splice(expectedIssueIndex, 1);
      backupBrowserEvidence.errorState = {
        injectedResponseStatus: failedResponse.status,
        renderedMessage: true,
        retryAvailable: true,
      };
    } finally {
      removeFailureListener();
      await cdp.send("Fetch.disable").catch(() => {});
    }

    const downloadStart = browser.apiEventSequence;
    const downloadIndex = browser.downloads.length;
    await click(cdp, ".backup-warning button.button-primary");
    const downloadResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === "/api/data-transfers/backup" &&
        event.method === "GET" &&
        event.startedAtSequence > downloadStart,
      signal,
      "The authenticated ADMIN JSON backup request did not complete.",
    );
    if (
      downloadResponse.status !== 200 ||
      !downloadResponse.backupResponseHeaders
    ) {
      throw new Error(
        "The ADMIN download did not retrieve a complete JSON backup response.",
      );
    }
    const download = await waitForCompletedDownload(
      browser,
      downloadIndex,
      signal,
    );
    const filename = download.begin.suggestedFilename;
    if (
      !/^flightlog-backup-\d{8}T\d{6}Z\.json$/u.test(filename) ||
      !downloadResponse.backupResponseHeaders.contentType?.includes("json") ||
      !downloadResponse.backupResponseHeaders.cacheControl?.includes(
        "no-store",
      ) ||
      !downloadResponse.backupResponseHeaders.contentDisposition?.includes(
        filename,
      )
    ) {
      throw new Error(
        "The saved browser download did not match the safe JSON/no-store response contract.",
      );
    }
    const collectionCounts = assertBackupPayload(download.bytes, setup);
    setup.syntheticBackupCapture = captureAdminBackupPreviewFixture(
      download.bytes,
      setup,
    );
    await waitForElementTextIncludes(
      cdp,
      ".data-transfer-view [role=status]",
      filename,
      signal,
      "download-started state with the actual suggested filename",
    );
    backupBrowserEvidence.download = {
      dataRetrieved: downloadResponse.status === 200,
      contentType: downloadResponse.backupResponseHeaders.contentType,
      cacheControl: downloadResponse.backupResponseHeaders.cacheControl,
      contentDispositionMatched: true,
      suggestedFilename: filename,
      downloadActivated: true,
      browserState: download.progress.state,
      completedBytes: download.progress.receivedBytes,
      savedFileBytes: download.bytes.length,
      savedFileValidated: true,
      collectionCounts,
    };

    const backupDirectory = await mkdtemp(
      path.join(os.tmpdir(), "flightlog-versioned-merge-"),
    );
    const backupKey = `t12-guide-${randomBytes(3).toString("hex")}`;
    const staleBackupName = `Feature-T12 stale ${backupKey}`;
    const importedBackupName = `Feature-T12 merged ${backupKey}`;
    const snapshotKey = `t13-guide-${randomBytes(3).toString("hex")}`;
    const snapshotName = `Feature-T13 merged ${snapshotKey}`;
    const firstBackupPath = path.join(backupDirectory, "versioned-stale.json");
    const secondBackupPath = path.join(backupDirectory, "versioned-valid.json");
    const invalidBackupPath = path.join(
      backupDirectory,
      "versioned-invalid-extra.json",
    );
    const versionedBackupPath = path.join(
      backupDirectory,
      "complete-versioned-backup.json",
    );
    const changedAdminPath = path.join(
      backupDirectory,
      "versioned-changed-current-admin.json",
    );
    const baseBackup = JSON.parse(download.bytes.toString("utf8"));
    const backupFile = (name) => {
      const document = JSON.parse(JSON.stringify(baseBackup));
      document.airfields.push({
        key: backupKey,
        name,
        latitude: 47.31,
        longitude: 8.52,
      });
      return JSON.stringify(document);
    };
    await writeFile(firstBackupPath, backupFile(staleBackupName), { flag: "wx" });
    await writeFile(secondBackupPath, backupFile(importedBackupName), { flag: "wx" });
    const invalidBackup = JSON.parse(backupFile("Invalid versioned backup"));
    invalidBackup.extra = [];
    await writeFile(invalidBackupPath, JSON.stringify(invalidBackup), { flag: "wx" });
    const versionedBackup = JSON.parse(download.bytes.toString("utf8"));
    const versionedPilot = versionedBackup.users.filter(
      (user) => user.username === setup.pilot.username,
    );
    if (versionedPilot.length !== 1)
      throw new Error(
        "The versioned snapshot lacked the synthetic PILOT account.",
      );
    const restoredPilotUsername = `${setup.pilot.username}-restored`;
    const originalPilotHash = versionedPilot[0].passwordHash;
    versionedPilot[0].username = restoredPilotUsername;
    versionedBackup.airfields.push({
      key: snapshotKey,
      name: snapshotName,
      latitude: 46.83,
      longitude: 8.19,
    });
    await writeFile(versionedBackupPath, JSON.stringify(versionedBackup), {
      flag: "wx",
    });
    const changedAdminBackup = JSON.parse(JSON.stringify(versionedBackup));
    const exportedAdmin = changedAdminBackup.users.find(
      (user) => user.username === setup.admin.username,
    );
    if (!exportedAdmin?.key)
      throw new Error(
        "The synthetic ADMIN stable transfer key was unavailable.",
      );
    const restoredAdminUsername = `${setup.admin.username}-restored`;
    exportedAdmin.username = restoredAdminUsername;
    await writeFile(changedAdminPath, JSON.stringify(changedAdminBackup), { flag: "wx" });
    try {
      await visit(cdp, `${FRONTEND_URL}/data-transfer`, signal);
      await waitHeading("Data transfer");
      await setBrowserFile(cdp, "#backup-file", firstBackupPath);

      const staleFileStart = browser.apiEventSequence;
      const staleFilePause = {};
      const removeStaleFileListener = cdp.on(
        "Fetch.requestPaused",
        (request) => {
          if (
            new URL(request.request.url).pathname ===
            "/api/data-transfers/backup/preview"
          ) {
            staleFilePause.request = request;
          }
        },
      );
      await cdp.send("Fetch.enable", {
        patterns: [
          {
            urlPattern: "*://127.0.0.1:5173/api/data-transfers/backup/preview*",
            requestStage: "Request",
          },
        ],
      });
      let staleFileResponse;
      try {
        const previewFocus = await focusNextByKeyboard(
          cdp,
          (focus) =>
            focus.tagName === "BUTTON" && focus.text === "Preview merge",
          "version-1 backup Preview merge action",
          signal,
        );
        await pressBrowserKey(cdp, "Enter", 13);
        await waitForBrowser(
          cdp,
          'document.querySelector(".backup-import [role=status]")?.innerText.includes("Validating")',
          signal,
          "The version-1 backup preview did not expose its in-progress state.",
        );
        const paused = await waitForFetchPause(
          "/api/data-transfers/backup/preview",
          staleFilePause,
          signal,
        );
        await setBrowserFile(cdp, "#backup-file", secondBackupPath);
        await cdp.send("Fetch.continueRequest", {
          requestId: paused.requestId,
        });
        staleFileResponse = await waitForApiEvent(
          browser,
          (event) =>
            event.type === "response" &&
            event.pathname === "/api/data-transfers/backup/preview" &&
            event.method === "POST" &&
            event.startedAtSequence > staleFileStart,
          signal,
          "The stale-file preview response was not observed.",
        );
        await waitForNoNewApiRequests(
          browser,
          staleFileStart,
          signal,
          "The stale-file preview request did not settle.",
        );
        const selectedName = await browserEvaluate(
          cdp,
          'document.querySelector("#backup-file")?.files?.[0]?.name ?? null',
        );
        const stalePreviewVisible = await browserEvaluate(
          cdp,
          'Boolean(document.querySelector(".preview-result"))',
        );
        const staleErrorVisible = await browserEvaluate(
          cdp,
          'Boolean(document.querySelector(".backup-import [role=alert]"))',
        );
        if (
          staleFileResponse.status !== 200 ||
          selectedName !== "versioned-valid.json" ||
          stalePreviewVisible ||
          staleErrorVisible
        ) {
          throw new Error(
            "A preview response for a replaced file changed the current merge UI.",
          );
        }
        backupBrowserEvidence.versionedFileChange = {
          keyboardFocusBeforePreview: previewFocus.focus,
          staleResponseStatus: staleFileResponse.status,
          selectedFileAfterChange: selectedName,
          stalePreviewIgnored: !stalePreviewVisible,
          staleErrorIgnored: !staleErrorVisible,
        };
      } finally {
        removeStaleFileListener();
        await cdp.send("Fetch.disable").catch(() => {});
      }

      const previewStart = browser.apiEventSequence;
      const previewKeyboard = await focusNextByKeyboard(
        cdp,
        (focus) => focus.tagName === "BUTTON" && focus.text === "Preview merge",
        "version-1 backup Preview merge action after file replacement",
        signal,
      );
      await pressBrowserKey(cdp, "Enter", 13);
      const previewResponse = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/data-transfers/backup/preview" &&
          event.method === "POST" &&
          event.startedAtSequence > previewStart,
        signal,
        "The selected version-1 backup preview did not finish.",
      );
      if (previewResponse.status !== 200)
        throw new Error(
          "The valid version-1 backup did not produce HTTP 200 preview.",
        );
      await waitForBrowser(
        cdp,
        'document.querySelector(".preview-result")?.innerText.includes("Validated merge preview")',
        signal,
        "The read-only version-1 Merge counts were not rendered.",
      );
      const previewText = await browserEvaluate(
        cdp,
        'document.querySelector(".preview-result")?.innerText ?? ""',
      );
      if (!previewText.includes("airfields") || !previewText.includes("1")) {
        throw new Error(
          "The exact synthetic airfield create count was not visible in the preview.",
        );
      }

      const cancelFocusBefore = await focusNextByKeyboard(
        cdp,
        (focus) => focus.tagName === "BUTTON" && focus.text === "Cancel",
        "version-1 Merge Cancel action",
        signal,
      );
      const cancelStart = browser.apiEventSequence;
      await pressBrowserKey(cdp, "Enter", 13);
      await waitForBrowser(
        cdp,
        `document.activeElement?.textContent?.trim() === "Preview merge"
        && !document.querySelector(".preview-result")`,
        signal,
        "Cancel did not clear the version-1 preview and restore Preview merge focus.",
      );
      await waitForNoNewApiRequests(
        browser,
        cancelStart,
        signal,
        "Cancel after completed version-1 preview must not start another API request.",
      );
      const cancelFocusAfter = await readBrowserFocus(cdp);
      const cancelRequests = browser.apiEvents.filter(
        (event) =>
          event.type === "request" &&
          event.sequence > cancelStart &&
          event.pathname.startsWith("/api/data-transfers/backup/"),
      );
      if (
        cancelRequests.length !== 0 ||
        cancelFocusAfter.text !== "Preview merge"
      ) {
        throw new Error(
          "Version-1 Merge Cancel started a request or failed to restore keyboard focus.",
        );
      }

      const previewAgainStart = browser.apiEventSequence;
      await focusNextByKeyboard(
        cdp,
        (focus) => focus.tagName === "BUTTON" && focus.text === "Preview merge",
        "version-1 backup Preview merge action before import",
        signal,
      );
      await pressBrowserKey(cdp, "Enter", 13);
      const previewAgain = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/data-transfers/backup/preview" &&
          event.method === "POST" &&
          event.startedAtSequence > previewAgainStart,
        signal,
        "The second version-1 preview did not finish.",
      );
      if (previewAgain.status !== 200)
        throw new Error("The second version-1 preview did not succeed.");
      await waitForBrowser(
        cdp,
        'Boolean(document.querySelector(".preview-result"))',
        signal,
        "The second validated preview was not shown before keyboard import.",
      );
      const importStart = browser.apiEventSequence;
      const importFocus = await focusNextByKeyboard(
        cdp,
        (focus) => focus.tagName === "BUTTON" && focus.text === "Import merge",
        "version-1 backup Import merge action",
        signal,
      );
      await pressBrowserKey(cdp, "Enter", 13);
      const importResponse = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/data-transfers/backup/import" &&
          event.method === "POST" &&
          event.startedAtSequence > importStart,
        signal,
        "The keyboard-submitted version-1 Merge did not finish.",
      );
      if (importResponse.status !== 200)
        throw new Error("The valid version-1 Merge did not return HTTP 200.");
      await waitForBrowser(
        cdp,
        'document.activeElement?.matches(".backup-import [role=status][tabindex=\\"-1\\"]")' +
          ' && document.activeElement.innerText.includes("Merge completed")',
        signal,
        "The successful merge summary was not visible.",
      );
      const successFocus = await readBrowserFocus(cdp);
      if (
        successFocus.role !== "status" ||
        !successFocus.text.includes("Merge completed")
      ) {
        throw new Error(
          "Successful version-1 Merge did not move focus to its authoritative summary.",
        );
      }

      const restoredAirfieldName = setup.guideAirfieldName;
      await visit(cdp, detailPath("airfields", setup.guideAirfieldId), signal);
      await waitHeading(restoredAirfieldName);
      await clickText(cdp, "Edit details");
      await waitForVisible(
        cdp,
        "#edit-airfield-name",
        "synthetic airfield edit form before backup merge",
        signal,
      );
      const changedAirfieldName = `Feature-T13 changed ${snapshotKey}`;
      await setValue(cdp, "#edit-airfield-name", changedAirfieldName);
      await clickText(cdp, "Save changes");
      await waitForElementTextIncludes(
        cdp,
        ".page-heading h1",
        changedAirfieldName,
        signal,
        "changed synthetic airfield name before backup merge",
      );
      await signIn(
        cdp,
        FRONTEND_URL,
        { username: setup.pilot.username, password: setup.pilot.password },
        signal,
      );
      const stalePilotToken = await browserEvaluate(
        cdp,
        `(() => {
        try { return JSON.parse(localStorage.getItem("flightlog.session") ?? "null")?.token ?? null; }
        catch { return null; }
      })()`,
      );
      if (typeof stalePilotToken !== "string" || stalePilotToken.length === 0) {
        throw new Error(
          "The synthetic PILOT login did not establish a token before versioned account restoration.",
        );
      }
      await signIn(
        cdp,
        FRONTEND_URL,
        { username: setup.admin.username, password: setup.admin.password },
        signal,
      );
      await visit(cdp, `${FRONTEND_URL}/data-transfer`, signal);
      await waitHeading("Data transfer");
      await setBrowserFile(cdp, "#backup-file", versionedBackupPath);
      const versionedPreviewStart = browser.apiEventSequence;
      await focusNextByKeyboard(
        cdp,
        (focus) => focus.tagName === "BUTTON" && focus.text === "Preview merge",
        "versioned backup Preview merge action",
        signal,
      );
      await pressBrowserKey(cdp, "Enter", 13);
      const versionedPreview = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/data-transfers/backup/preview" &&
          event.method === "POST" &&
          event.startedAtSequence > versionedPreviewStart,
        signal,
        "The versioned backup preview did not finish.",
      );
      if (versionedPreview.status !== 200) {
        throw new Error(
          "The complete versioned backup did not produce HTTP 200 preview.",
        );
      }
      await waitForBrowser(
        cdp,
        'Boolean(document.querySelector(".preview-result"))',
        signal,
        "The versioned backup preview counts were not shown.",
      );
      const versionedPreviewText = await browserEvaluate(
        cdp,
        'document.querySelector(".preview-result")?.innerText ?? ""',
      );
      if (
        !versionedPreviewText.includes("airfields") ||
        !versionedPreviewText.includes("1")
      ) {
        throw new Error(
          "The complete versioned backup preview did not show its synthetic airfield count.",
        );
      }
      const versionedImportStart = browser.apiEventSequence;
      await focusNextByKeyboard(
        cdp,
        (focus) => focus.tagName === "BUTTON" && focus.text === "Import merge",
        "versioned backup Import merge action",
        signal,
      );
      await pressBrowserKey(cdp, "Enter", 13);
      const versionedImport = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/data-transfers/backup/import" &&
          event.method === "POST" &&
          event.startedAtSequence > versionedImportStart,
        signal,
        "The versioned backup merge did not finish.",
      );
      if (versionedImport.status !== 200) {
        throw new Error(
          "The complete versioned backup merge did not return HTTP 200.",
        );
      }
      await waitForElementTextIncludes(
        cdp,
        ".backup-import [role=status]",
        "Merge completed",
        signal,
        "versioned backup merge summary",
      );
      await visit(cdp, detailPath("airfields", setup.guideAirfieldId), signal);
      await waitHeading(restoredAirfieldName);
      await waitForElementTextIncludes(
        cdp,
        ".detail-grid",
        String(GUIDE_EXAMPLES.airfields.guide.editedCoordinates.latitude),
        signal,
        "restored airfield latitude from complete backup",
      );
      await waitForElementTextIncludes(
        cdp,
        ".detail-grid",
        String(GUIDE_EXAMPLES.airfields.guide.editedCoordinates.longitude),
        signal,
        "restored airfield longitude from complete backup",
      );
      const restoredAirfieldScreenshot = await captureTicketEvidence(
        cdp,
        evidenceDir,
        "feature-t13-versioned-merge-restored-airfield",
      );
      const stalePilotStatus = await authenticatedStatus(
        "/api/data-transfers/backup",
        stalePilotToken,
      );
      if (stalePilotStatus !== 401) {
        throw new Error(
          `The old synthetic PILOT token remained usable after versioned identity restoration (${stalePilotStatus}).`,
        );
      }
      const adminSessionToken = await browserEvaluate(
        cdp,
        `(() => {
        try { return JSON.parse(localStorage.getItem("flightlog.session") ?? "null")?.token ?? null; }
        catch { return null; }
      })()`,
      );
      const restoredAccountSnapshot = await authenticatedRequest(
        "/api/data-transfers/backup",
        { token: adminSessionToken },
      );
      const restoredPilotRecord = restoredAccountSnapshot.users.filter(
        (user) => user.username === restoredPilotUsername,
      );
      if (
        restoredPilotRecord.length !== 1 ||
        restoredPilotRecord[0].passwordHash !== originalPilotHash
      ) {
        throw new Error(
          "The versioned merge did not restore the synthetic account identity with its exact source hash.",
        );
      }
      await signIn(
        cdp,
        FRONTEND_URL,
        { username: restoredPilotUsername, password: setup.pilot.password },
        signal,
      );
      const restoredPilotSession = await browserEvaluate(
        cdp,
        `(() => {
        try { const session = JSON.parse(localStorage.getItem("flightlog.session") ?? "null");
          return session ? { username: session.username, role: session.role } : null; }
        catch { return null; }
      })()`,
      );
      if (
        restoredPilotSession?.username !== restoredPilotUsername ||
        restoredPilotSession.role !== "PILOT"
      ) {
        throw new Error(
          "The restored synthetic PILOT account did not establish a browser session.",
        );
      }
      setup.pilot.username = restoredPilotUsername;
      await signIn(
        cdp,
        FRONTEND_URL,
        { username: setup.admin.username, password: setup.admin.password },
        signal,
      );
      backupBrowserEvidence.versionedMerge = {
        previewStatus: versionedPreview.status,
        importStatus: versionedImport.status,
        syntheticAirfield: snapshotName,
        changedThenRestoredAirfield: restoredAirfieldName,
        syntheticPilotIdentityRestored: true,
        exactPasswordHashRestored: true,
        oldPilotTokenStatus: stalePilotStatus,
        restoredPilotBrowserLogin: true,
        restoredAirfieldScreenshot,
        countVisible: true,
        replaceOffered: true,
      };

      await visit(cdp, `${FRONTEND_URL}/data-transfer`, signal);
      await waitHeading("Data transfer");
      await setBrowserFile(cdp, "#backup-file", invalidBackupPath);
      const invalidStart = browser.apiEventSequence;
      await focusNextByKeyboard(
        cdp,
        (focus) => focus.tagName === "BUTTON" && focus.text === "Preview merge",
        "version-1 Preview merge action for an invalid backup",
        signal,
      );
      await pressBrowserKey(cdp, "Enter", 13);
      const invalidResponse = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/data-transfers/backup/preview" &&
          event.method === "POST" &&
          event.startedAtSequence > invalidStart,
        signal,
        "The invalid backup response was not observed.",
      );
      await waitForElementTextIncludes(
        cdp,
        ".backup-import [role=alert]",
        "Versioned backup must contain exactly the supported collections",
        signal,
        "The sanitized invalid-file response was not rendered.",
      );
      const invalidUi = await browserEvaluate(
        cdp,
        `({
        selected: document.querySelector("#backup-file")?.files?.[0]?.name ?? null,
        error: document.querySelector(".backup-import [role=alert]")?.innerText.trim() ?? null,
      })`,
      );
      if (
        invalidResponse.status !== 400 ||
        invalidUi.selected !== "versioned-invalid-extra.json" ||
        invalidUi.error !==
          "Versioned backup must contain exactly the supported collections"
      ) {
        throw new Error(
          "The invalid backup did not retain selection and render the sanitized HTTP 400.",
        );
      }
      const expectedInvalidIssue = "400 /api/data-transfers/backup/preview";
      const expectedInvalidIssueIndex = issues.indexOf(expectedInvalidIssue);
      if (expectedInvalidIssueIndex < 0) {
        throw new Error(
          "The expected invalid-file HTTP 400 was not recorded as a browser request issue.",
        );
      }
      issues.splice(expectedInvalidIssueIndex, 1);

      const navigationPreviewStart = browser.apiEventSequence;
      const navigationPreviewPause = {};
      const removeNavigationListener = cdp.on(
        "Fetch.requestPaused",
        (request) => {
          if (
            new URL(request.request.url).pathname ===
            "/api/data-transfers/backup/preview"
          ) {
            navigationPreviewPause.request = request;
          }
        },
      );
      await cdp.send("Fetch.enable", {
        patterns: [
          {
            urlPattern: "*://127.0.0.1:5173/api/data-transfers/backup/preview*",
            requestStage: "Request",
          },
        ],
      });
      let navigationPreviewResponse;
      try {
        await setBrowserFile(cdp, "#backup-file", secondBackupPath);
        await focusNextByKeyboard(
          cdp,
          (focus) =>
            focus.tagName === "BUTTON" && focus.text === "Preview merge",
          "version-1 Preview merge action before navigation",
          signal,
        );
        await pressBrowserKey(cdp, "Enter", 13);
        const paused = await waitForFetchPause(
          "/api/data-transfers/backup/preview",
          navigationPreviewPause,
          signal,
        );
        await click(cdp, '.primary-nav a[href="/flights"]');
        await waitHeading("Flights");
        await cdp.send("Fetch.continueRequest", {
          requestId: paused.requestId,
        });
        navigationPreviewResponse = await waitForApiEvent(
          browser,
          (event) =>
            event.type === "response" &&
            event.pathname === "/api/data-transfers/backup/preview" &&
            event.method === "POST" &&
            event.startedAtSequence > navigationPreviewStart,
          signal,
          "The preview response after navigation was not observed.",
        );
        await waitForNoNewApiRequests(
          browser,
          navigationPreviewStart,
          signal,
          "A stale version-1 preview response after navigation started extra requests.",
        );
        const staleNavigationUi = await browserEvaluate(
          cdp,
          `({
          path: location.pathname,
          preview: Boolean(document.querySelector(".preview-result")),
          alert: Boolean(document.querySelector("[role=alert]")),
        })`,
        );
        if (
          navigationPreviewResponse.status !== 200 ||
          staleNavigationUi.path !== "/flights" ||
          staleNavigationUi.preview ||
          staleNavigationUi.alert
        ) {
          throw new Error(
            "A stale version-1 preview response overwrote the newly visited route.",
          );
        }
      } finally {
        removeNavigationListener();
        await cdp.send("Fetch.disable").catch(() => {});
      }

      const revisitStart = browser.apiEventSequence;
      await visit(cdp, `${FRONTEND_URL}/airfields`, signal);
      await waitHeading("Airfields");
      await waitForApiResponses(
        browser,
        revisitStart,
        ["/api/airfields"],
        signal,
        "The authoritative airfield list did not reload after version-1 Merge.",
      );
      await waitForBrowser(
        cdp,
        `document.body.innerText.includes(${JSON.stringify(importedBackupName)})`,
        signal,
        "The imported version-1 airfield was not visible in the authoritative register.",
      );

      await visit(cdp, `${FRONTEND_URL}/data-transfer`, signal);
      await waitHeading("Data transfer");
      await setBrowserFile(cdp, "#backup-file", changedAdminPath);
      const oldAdminToken = await browserEvaluate(
        cdp,
        `(() => {
        try { return JSON.parse(localStorage.getItem("flightlog.session") ?? "null")?.token ?? null; }
        catch { return null; }
      })()`,
      );
      if (!oldAdminToken)
        throw new Error(
          "The current synthetic ADMIN session token was unavailable.",
        );
      const reauthenticationStart = browser.apiEventSequence;
      await focusNextByKeyboard(
        cdp,
        (focus) => focus.tagName === "BUTTON" && focus.text === "Preview merge",
        "version-1 Preview merge action for changed current ADMIN",
        signal,
      );
      await pressBrowserKey(cdp, "Enter", 13);
      const reauthenticationPreview = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/data-transfers/backup/preview" &&
          event.method === "POST" &&
          event.startedAtSequence > reauthenticationStart,
        signal,
        "The changed-current-ADMIN preview was not observed.",
      );
      if (reauthenticationPreview.status !== 200) {
        throw new Error(
          "The current ADMIN account change did not produce a valid preview.",
        );
      }
      await waitForBrowser(
        cdp,
        'Boolean(document.querySelector(".preview-result"))',
        signal,
        "The changed-current-ADMIN preview was not rendered.",
      );
      const reauthenticationImportStart = browser.apiEventSequence;
      await focusNextByKeyboard(
        cdp,
        (focus) => focus.tagName === "BUTTON" && focus.text === "Import merge",
        "version-1 Import merge action for changed current ADMIN",
        signal,
      );
      await pressBrowserKey(cdp, "Enter", 13);
      const reauthenticationImport = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/data-transfers/backup/import" &&
          event.method === "POST" &&
          event.startedAtSequence > reauthenticationImportStart,
        signal,
        "The changed-current-ADMIN import was not observed.",
      );
      if (reauthenticationImport.status !== 200) {
        throw new Error(
          "The current ADMIN credential update did not return HTTP 200.",
        );
      }
      await waitForBrowser(
        cdp,
        'location.pathname === "/login"',
        signal,
        "The changed current ADMIN was not prompted to reauthenticate.",
      );
      const oldAdminTokenStatus = await authenticatedStatus(
        "/api/pilots",
        oldAdminToken,
      );
      if (oldAdminTokenStatus !== 401) {
        throw new Error(
          "The pre-change current ADMIN token retained access after credential reauthentication.",
        );
      }
      await signIn(
        cdp,
        FRONTEND_URL,
        {
          username: restoredAdminUsername,
          password: setup.admin.password,
        },
        signal,
      );
      setup.admin.username = restoredAdminUsername;
      await waitForElementTextIncludes(
        cdp,
        ".dashboard-banner h1",
        "Good flying,",
        signal,
        "the reauthenticated ADMIN dashboard heading",
      );

      backupBrowserEvidence.versionedMergeJourney = {
        supportedFormat: "complete version-1 backup",
        versionedMergeCoveredSeparately: true,
        destructiveReplaceOffered: true,
        staleFilePreview: backupBrowserEvidence.versionedFileChange,
        previewStatus: previewResponse.status,
        previewCountsVisible: previewText,
        cancelKeyboardInput: [...cancelFocusBefore.inputSequence, "Enter"],
        cancelFocusBefore: cancelFocusBefore.focus,
        cancelFocusAfter,
        cancelRequestsStarted: cancelRequests.length,
        importKeyboardInput: [...importFocus.inputSequence, "Enter"],
        importStatus: importResponse.status,
        successfulMergeSummaryVisible: true,
        successFocus: { role: successFocus.role, text: successFocus.text },
        staleNavigationResponseStatus: navigationPreviewResponse.status,
        staleNavigationIgnored: true,
        authoritativeImportedAirfieldVisible: importedBackupName,
        invalidBackup: {
          responseStatus: invalidResponse.status,
          renderedError: invalidUi.error,
          selectionRetained: invalidUi.selected,
        },
        changedCurrentAdminReauthentication: {
          previewStatus: reauthenticationPreview.status,
          importStatus: reauthenticationImport.status,
          oldTokenStatus: oldAdminTokenStatus,
          changedIdentityAccepted: true,
        },
      };
    } finally {
      await rm(backupDirectory, { recursive: true, force: true });
    }
  });

  for (const [role, credentials] of [
    ["PILOT", setup.pilot],
    ["VIEWER", setup.viewer],
  ]) {
    await scenario(
      role,
      "data-transfer controls and route are admin-only",
      async () => {
        await signIn(cdp, FRONTEND_URL, credentials, signal);
        await assertShell(cdp, role, false, signal);
        await assertAbsent(
          cdp,
          '.primary-nav a[href="/data-transfer"]',
          `${role} data-transfer navigation`,
        );
        await cdp.send("Page.navigate", {
          url: `${FRONTEND_URL}/data-transfer`,
        });
        await waitForBrowser(
          cdp,
          'location.pathname === "/"',
          signal,
          `${role} direct data-transfer route was not redirected from the protected view.`,
        );
        await waitForElementTextIncludes(
          cdp,
          ".dashboard-banner h1",
          "Good flying,",
          signal,
          `${role} protected route redirect did not render the dashboard.`,
        );
        await assertAbsent(
          cdp,
          ".data-transfer-view",
          `${role} direct data-transfer view`,
        );
        const session = await browserEvaluate(
          cdp,
          `(() => {
        try { return JSON.parse(localStorage.getItem("flightlog.session") ?? "null"); }
        catch { return null; }
      })()`,
        );
        if (!session?.token || session.role !== role) {
          throw new Error(
            `${role} direct API check did not use the active synthetic role session.`,
          );
        }
        const directStatus = await authenticatedStatus(
          "/api/data-transfers/backup",
          session.token,
        );
        if (directStatus !== 403)
          throw new Error(
            `${role} direct API request returned ${directStatus}, not 403.`,
          );
        backupBrowserEvidence[role.toLowerCase()] = {
          navigationHidden: true,
          routeRedirected: true,
          directApiStatus: directStatus,
        };
      },
    );
  }

  await scenario(
    "PILOT",
    "compatibility-browser-journey",
    compatibilityBrowserJourney,
  );

  await scenario("PILOT", "flight-editor-permission-and-refresh", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await visit(cdp, `${FRONTEND_URL}/flights`, signal);
    await waitHeading("Flights");
    const creationStart = apiEvents.at(-1)?.sequence ?? 0;
    const createdFlights = [];
    for (let index = 1; index <= 21; index += 1) {
      createdFlights.push(
        await createFlightThroughUi(
          browser,
          {
            pilotName: setup.pilotName,
            modelName: setup.modelName,
            airfieldName: setup.airfieldName,
            durationSeconds: 100 + index,
            takeoffLandingCount: index === 21 ? 4 : 1,
            event: `Feature-T7 page flight ${String(index).padStart(2, "0")}`,
            minutesAfterPastHour: index * 3,
          },
          signal,
        ),
      );
    }
    if (
      createdFlights.some(
        (flight) =>
          flight.responseStatus !== 201 ||
          flight.requestSummary.pilotId !== setup.pilotId ||
          flight.requestSummary.modelId !== setup.modelId ||
          flight.requestSummary.airfieldId !== setup.airfieldId ||
          flight.requestSummary.batteryIds.length !== 0,
      )
    ) {
      throw new Error(
        "The ADMIN UI did not create 21 exact, empty-battery flights for the managed pilot.",
      );
    }
    setup.featureFlightEvents = createdFlights.map(
      (flight) => flight.requestSummary.event,
    );

    await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
    await visit(cdp, `${FRONTEND_URL}/flights`, signal);
    await waitHeading("Flights");
    await selectOption(
      cdp,
      'select[aria-label="Filter by pilot"]',
      setup.pilotName,
      signal,
      { exact: true },
    );
    await selectOption(
      cdp,
      'select[aria-label="Filter by model"]',
      setup.modelName,
      signal,
    );
    await selectOption(
      cdp,
      'select[aria-label="Filter by airfield"]',
      setup.airfieldName,
      signal,
      { exact: true },
    );
    const filterStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Apply", { selector: ".filter-apply" });
    await waitForApiResponses(
      browser,
      filterStart,
      ["/api/flights"],
      signal,
      "The filtered synthetic flight register did not refresh.",
    );
    const filteredPageZeroResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === "/api/flights" &&
        event.query.pilotId === String(setup.pilotId) &&
        event.query.modelId === String(setup.modelId) &&
        event.query.airfieldId === String(setup.airfieldId) &&
        event.query.page === "0",
      signal,
      "The filtered first flight page did not return its authoritative result summary.",
    );
    const filteredPageZeroSummary = await waitForFlightPageSummary(
      browser,
      filteredPageZeroResponse,
      signal,
      "The filtered first flight page",
    );
    if (
      filteredPageZeroSummary.totalElements !== 21 ||
      filteredPageZeroSummary.totalPages !== 2
    ) {
      throw new Error(
        "The exact pilot/model/airfield filter did not contain 21 records across two pages.",
      );
    }
    const pageOneStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickWithBrowserInput(cdp, 'button[aria-label="Next page"]', signal);
    await waitForBrowser(
      cdp,
      'new URLSearchParams(location.search).get("page") === "1"',
      signal,
      "The filtered flight register did not navigate to page 1.",
    );
    await waitForApiResponses(
      browser,
      pageOneStart,
      ["/api/flights"],
      signal,
      "The filtered second flight page did not load.",
    );
    const filteredPageOneResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === "/api/flights" &&
        event.query.page === "1" &&
        event.query.pilotId === String(setup.pilotId) &&
        event.query.modelId === String(setup.modelId) &&
        event.query.airfieldId === String(setup.airfieldId),
      signal,
      "The filtered second flight page did not return its authoritative result summary.",
    );
    const filteredPageOneSummary = await waitForFlightPageSummary(
      browser,
      filteredPageOneResponse,
      signal,
      "The filtered second flight page",
    );
    if (
      filteredPageOneSummary.flights.length !== 1 ||
      filteredPageOneSummary.flights[0].batteryIds.length !== 0
    ) {
      throw new Error(
        "The second filtered flight page did not contain the expected empty-battery correction target.",
      );
    }
    const correctionTargetId = filteredPageOneSummary.flights[0].id;
    if (!Number.isInteger(correctionTargetId)) {
      throw new Error(
        "The second filtered flight page did not identify its exact correction target.",
      );
    }
    const detailStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickWithBrowserInput(
      cdp,
      `tbody tr a.table-link[href^="/flights/${correctionTargetId}?"]`,
      signal,
    );
    await waitForBrowser(
      cdp,
      'document.querySelector(".detail-grid") && /^\\/flights\\/\\d+$/.test(location.pathname)',
      signal,
      "The UI did not open the second-page synthetic flight record.",
    );
    const correctionFlightId = Number(
      (await browserEvaluate(cdp, "location.pathname")).split("/").at(-1),
    );
    setup.correctedFlightId = correctionFlightId;
    const preservedQuery = await browserEvaluate(
      cdp,
      "Object.fromEntries(new URLSearchParams(location.search))",
    );
    if (
      preservedQuery.page !== "1" ||
      preservedQuery.pilotId !== String(setup.pilotId) ||
      preservedQuery.modelId !== String(setup.modelId) ||
      preservedQuery.airfieldId !== String(setup.airfieldId)
    ) {
      throw new Error(
        "The flight detail route did not retain the register filter and page query.",
      );
    }
    await waitForApiResponses(
      browser,
      detailStart,
      [
        `/api/flights/${correctionFlightId}`,
        `/api/flights/${correctionFlightId}/audit`,
      ],
      signal,
      "The managed flight detail and audit prerequisite reads did not finish.",
    );
    const detailResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === `/api/flights/${correctionFlightId}` &&
        event.flightSummary &&
        event.flightRecord,
      signal,
      "The authoritative synthetic flight detail response was not captured.",
    );
    const originalFlight = detailResponse.flightSummary;
    if (
      originalFlight.pilotId !== setup.pilotId ||
      originalFlight.modelId !== setup.modelId ||
      originalFlight.airfieldId !== setup.airfieldId ||
      originalFlight.batteryIds.length !== 0 ||
      originalFlight.takeoffLandingCount !== 4 ||
      !setup.featureFlightEvents.includes(originalFlight.event)
    ) {
      throw new Error(
        "The correction target was not the exact UI-created empty-battery flight.",
      );
    }

    const pilotPageProofStart = detailStart;
    const laterPilotPageResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === "/api/pilots" &&
        event.method === "GET" &&
        event.startedAtSequence > pilotPageProofStart &&
        event.query.page === "1",
      signal,
      "No later-page pilot authorization response followed the managed flight detail load.",
    );
    const pilotSummaryDeadline = Date.now() + 15_000;
    while (
      Date.now() < pilotSummaryDeadline &&
      !laterPilotPageResponse.pilotPageSummary &&
      !laterPilotPageResponse.pilotPageSummaryUnavailable
    ) {
      await delay(50, signal);
    }
    const laterPilotPage = laterPilotPageResponse.pilotPageSummary;
    if (!laterPilotPage) {
      throw new Error(
        `The later pilot authorization response body was unavailable (HTTP ${
          laterPilotPageResponse.status
        }; query ${JSON.stringify(laterPilotPageResponse.query)}).`,
      );
    }
    if (!laterPilotPage.pilotIds.includes(setup.pilotId)) {
      throw new Error(
        `The actual pilot ID ${setup.pilotId} was not on the later page ${
          laterPilotPage.page
        }; observed IDs: ${JSON.stringify(laterPilotPage.pilotIds)}.`,
      );
    }
    const firstPilotPageResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === "/api/pilots" &&
        event.method === "GET" &&
        event.startedAtSequence > pilotPageProofStart &&
        event.query.page === "0",
      signal,
      "No first-page pilot authorization response followed the managed flight detail load.",
    );
    const firstPilotSummaryDeadline = Date.now() + 15_000;
    while (
      Date.now() < firstPilotSummaryDeadline &&
      !firstPilotPageResponse.pilotPageSummary &&
      !firstPilotPageResponse.pilotPageSummaryUnavailable
    ) {
      await delay(50, signal);
    }
    const firstPilotSummary = firstPilotPageResponse.pilotPageSummary;
    if (!firstPilotSummary) {
      throw new Error(
        `The first pilot authorization response body was unavailable (HTTP ${
          firstPilotPageResponse.status
        }; query ${JSON.stringify(firstPilotPageResponse.query)}).`,
      );
    }
    if (firstPilotSummary.pilotIds.includes(setup.pilotId)) {
      throw new Error(
        "The synthetic actual pilot profile was not beyond the first pilot page.",
      );
    }
    setup.pilotPageIndex = laterPilotPage.page;
    const keyboardOpen = await focusNextByKeyboard(
      cdp,
      (focus) =>
        focus.tagName === "BUTTON" && focus.text.includes("Edit details"),
      "the managed flight Edit details action",
      signal,
    );
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForBrowser(
      cdp,
      'Boolean(document.querySelector("#edit-flight-event"))',
      signal,
      "The managed flight correction editor did not open.",
    );
    const cancelledDuration = originalFlight.durationSeconds + 1;
    await typeInto(cdp, "#edit-flight-duration", String(cancelledDuration));
    await typeInto(cdp, "#edit-flight-event", "Feature-T7 cancelled draft");
    const cancelFocus = await focusNextByKeyboard(
      cdp,
      (focus) => focus.tagName === "BUTTON" && focus.text === "Cancel",
      "the flight correction Cancel action",
      signal,
    );
    const cancelSequence = apiEvents.at(-1)?.sequence ?? 0;
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForNoNewApiRequests(
      browser,
      cancelSequence,
      signal,
      "The completed flight correction Cancel action must not issue an API request.",
    );
    const cancelFocusRestoredState = await readBrowserFocus(cdp);
    const cancelFocusRestored = await browserEvaluate(
      cdp,
      'document.activeElement?.tagName === "BUTTON" && document.activeElement.innerText.includes("Edit details")',
    );
    const afterCancelText = await visibleText(cdp);
    if (
      !cancelFocusRestored ||
      !afterCancelText.includes(originalFlight.event) ||
      afterCancelText.includes("Feature-T7 cancelled draft")
    ) {
      throw new Error(
        "Keyboard Cancel did not restore focus and retain only authoritative flight details.",
      );
    }

    await pressBrowserKey(cdp, "Enter", 13);
    await waitForBrowser(
      cdp,
      'Boolean(document.querySelector("#edit-flight-event"))',
      signal,
      "The flight correction form did not reopen after keyboard activation.",
    );
    const correctedDuration = originalFlight.durationSeconds + 61;
    const correctedTakeoffLandingCount = 8;
    const correctedEvent = `Feature-T7 corrected ${setup.pilot.username}`;
    const correctedTakeoffInput = "2026-04-05T06:07";
    const correctedTakeoffAt = await browserEvaluate(
      cdp,
      `new Date(${JSON.stringify(correctedTakeoffInput)}).toISOString()`,
    );
    await typeInto(cdp, "#edit-flight-takeoff", correctedTakeoffInput);
    await typeInto(cdp, "#edit-flight-duration", String(correctedDuration));
    await typeInto(
      cdp,
      "#edit-flight-takeoff-landing-count",
      String(correctedTakeoffLandingCount),
    );
    await typeInto(cdp, "#edit-flight-event", correctedEvent);
    const saveFocus = await focusNextByKeyboard(
      cdp,
      (focus) =>
        focus.tagName === "BUTTON" && focus.text.includes("Save changes"),
      "the enabled flight correction Save changes action",
      signal,
    );
    const saveEnabled = await browserEvaluate(
      cdp,
      `(() => {
      const button = [...document.querySelectorAll(".edit-panel .form-actions button")]
        .find((item) => item.innerText.includes("Save changes"));
      return Boolean(button && !button.disabled);
    })()`,
    );
    if (!saveEnabled)
      throw new Error(
        "A changed, valid flight draft did not enable Save changes.",
      );
    const saveStart = apiEvents.at(-1)?.sequence ?? 0;
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForApiResponses(
      browser,
      saveStart,
      [
        `/api/flights/${correctionFlightId}`,
        `/api/flights/${correctionFlightId}/audit`,
      ],
      signal,
      "The manager flight correction and authoritative detail/audit refresh did not complete.",
    );
    const saveResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === `/api/flights/${correctionFlightId}` &&
        event.method === "PUT" &&
        event.startedAtSequence > saveStart,
      signal,
      "The manager correction PUT response was not observed.",
    );
    const saveRequest = apiEvents.find(
      (event) =>
        event.type === "request" && event.requestId === saveResponse.requestId,
    );
    const correctionRequest = saveRequest?.flightRequestSummary;
    if (
      saveResponse.status !== 200 ||
      correctionRequest?.pilotId !== setup.pilotId ||
      correctionRequest?.modelId !== originalFlight.modelId ||
      correctionRequest?.airfieldId !== originalFlight.airfieldId ||
      JSON.stringify(correctionRequest?.batteryIds) !==
        JSON.stringify(originalFlight.batteryIds) ||
      correctionRequest?.takeoffAt !== correctedTakeoffAt ||
      correctionRequest?.durationSeconds !== correctedDuration ||
      correctionRequest?.takeoffLandingCount !== correctedTakeoffLandingCount ||
      correctionRequest?.event !== correctedEvent
    ) {
      throw new Error(
        "The manager PUT did not preserve the exact resource IDs and corrected flight fields.",
      );
    }
    const refreshedDetail = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === `/api/flights/${correctionFlightId}` &&
        event.method === "GET" &&
        event.startedAtSequence > saveResponse.startedAtSequence &&
        event.flightSummary,
      signal,
      "The manager correction did not reload authoritative flight details.",
    );
    if (
      refreshedDetail.flightSummary.id !== correctionFlightId ||
      refreshedDetail.flightSummary.durationSeconds !== correctedDuration ||
      refreshedDetail.flightSummary.takeoffLandingCount !==
        correctedTakeoffLandingCount ||
      new Date(refreshedDetail.flightSummary.takeoffAt).valueOf() !==
        new Date(correctedTakeoffAt).valueOf() ||
      refreshedDetail.flightSummary.event !== correctedEvent ||
      refreshedDetail.flightSummary.pilotId !== originalFlight.pilotId ||
      refreshedDetail.flightSummary.modelId !== originalFlight.modelId ||
      refreshedDetail.flightSummary.airfieldId !== originalFlight.airfieldId ||
      JSON.stringify(refreshedDetail.flightSummary.batteryIds) !==
        JSON.stringify(originalFlight.batteryIds)
    ) {
      throw new Error(
        "The post-save detail response did not contain the authoritative correction with retained IDs.",
      );
    }
    const refreshedAuditResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === `/api/flights/${correctionFlightId}/audit` &&
        event.method === "GET" &&
        event.startedAtSequence > saveResponse.startedAtSequence,
      signal,
      "The authoritative flight audit was not requested after the manager correction.",
    );
    const auditSummaryDeadline = Date.now() + 15_000;
    while (
      Date.now() < auditSummaryDeadline &&
      !refreshedAuditResponse.auditSummary &&
      !refreshedAuditResponse.auditSummaryUnavailable
    ) {
      await delay(50, signal);
    }
    const refreshedAudit = refreshedAuditResponse.auditSummary;
    if (!refreshedAudit) {
      throw new Error(
        `The authoritative flight audit response body was unavailable (HTTP ${
          refreshedAuditResponse.status
        }; query ${JSON.stringify(refreshedAuditResponse.query)}).`,
      );
    }
    const correctionAudit = refreshedAudit.find(
      (entry) =>
        entry.action === "FLIGHT_CORRECTED" &&
        entry.actorUsername === setup.pilot.username,
    );
    if (!correctionAudit) {
      throw new Error(
        `The refreshed flight audit did not identify the authenticated PILOT correction actor; observed ${JSON.stringify(
          refreshedAudit.map(({ action, actorUsername }) => ({
            action,
            actorUsername,
          })),
        )}.`,
      );
    }
    const focusAfterSave = await browserEvaluate(
      cdp,
      'document.activeElement?.tagName === "BUTTON" && document.activeElement.innerText.includes("Edit details")',
    );
    const focusAfterSaveState = await readBrowserFocus(cdp);
    const savedDetailText = await visibleText(cdp);
    const correctedDurationLabel = `${Math.floor(correctedDuration / 60)}m ${String(
      correctedDuration % 60,
    ).padStart(2, "0")}s`;
    const correctedTakeoffLabel = await browserEvaluate(
      cdp,
      `new Intl.DateTimeFormat("en", { dateStyle: "medium", timeStyle: "short" })` +
        `.format(new Date(${JSON.stringify(correctedTakeoffAt)}))`,
    );
    if (
      !focusAfterSave ||
      !savedDetailText.includes(correctedEvent) ||
      !savedDetailText.includes(correctedDurationLabel) ||
      !savedDetailText.includes(`${correctedTakeoffLandingCount} each`) ||
      !savedDetailText.includes(correctedTakeoffLabel)
    ) {
      throw new Error(
        "The successful correction did not refresh visible detail and restore Edit details focus.",
      );
    }
    setup.correctedDuration = correctedDuration;
    setup.correctedTakeoffLandingCount = correctedTakeoffLandingCount;
    setup.correctedEvent = correctedEvent;
    setup.correctedTakeoffAt = correctedTakeoffAt;

    await click(cdp, ".detail-back-row button");
    await waitForBrowser(
      cdp,
      'location.pathname === "/flights"',
      signal,
      "Back to flights did not return to the filtered register.",
    );
    await waitForApiResponses(
      browser,
      saveStart,
      ["/api/flights"],
      signal,
      "The filtered register did not refresh after correction.",
    );
    const returnedRoute = await browserEvaluate(
      cdp,
      `({
      pathname: location.pathname,
      query: Object.fromEntries(new URLSearchParams(location.search)),
      pageText: document.querySelector("tbody tr")?.innerText ?? "",
    })`,
    );
    if (
      returnedRoute.pathname !== "/flights" ||
      returnedRoute.query.page !== "1" ||
      returnedRoute.query.pilotId !== String(setup.pilotId) ||
      returnedRoute.query.modelId !== String(setup.modelId) ||
      returnedRoute.query.airfieldId !== String(setup.airfieldId) ||
      !returnedRoute.pageText.includes(correctedDurationLabel) ||
      !returnedRoute.pageText.includes(
        `${correctedTakeoffLandingCount} takeoffs and ${correctedTakeoffLandingCount} landings`,
      ) ||
      !returnedRoute.pageText.includes(correctedEvent)
    ) {
      throw new Error(
        `The corrected flight register did not preserve filters/page and show authoritative updated data: ${JSON.stringify(
          returnedRoute,
        )}.`,
      );
    }

    await visit(cdp, `${FRONTEND_URL}/batteries`, signal);
    await click(cdp, ".page-heading button.button-primary");
    await waitForVisible(
      cdp,
      "#battery-pilot",
      "second overlap battery form",
      signal,
    );
    await selectOption(cdp, "#battery-pilot", setup.pilotName, signal, {
      exact: true,
    });
    const secondOverlapBatteryName = `Feature T18 Second Battery ${setup.pilot.username}`;
    await setValue(cdp, "#battery-name", secondOverlapBatteryName);
    await setValue(cdp, "#battery-cells", "3");
    await setValue(cdp, "#battery-capacity", "2200");
    await setValue(cdp, "#battery-c-rating", "45");
    await setValue(cdp, "#battery-date", "2026-01-01");
    const secondBatteryStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Save battery", {
      selector: 'form.modal-body button[type="submit"]',
      exact: true,
    });
    await waitForBrowser(
      cdp,
      'location.pathname === "/batteries" && !document.querySelector(".modal-backdrop")',
      signal,
      "The second overlap battery did not save.",
    );
    await waitForApiResponses(
      browser,
      secondBatteryStart,
      ["/api/batteries"],
      signal,
      "The second overlap battery register did not refresh.",
    );
    const openedSecondBattery = await clickRecordLinkAcrossPages(
      browser,
      secondOverlapBatteryName,
      signal,
    );
    const secondOverlapBatteryId = Number(
      openedSecondBattery.path.split("/").at(-1),
    );
    if (!Number.isInteger(secondOverlapBatteryId))
      throw new Error("Second overlap battery ID is unavailable.");
    const overlapBatteryIds = [setup.flightBatteryId, secondOverlapBatteryId];

    const overlapStart = "2039-01-01T10:00";
    const overlapTakeoffAt = await browserEvaluate(
      cdp,
      `new Date(${JSON.stringify(overlapStart)}).toISOString()`,
    );
    const baselineEvent = `Feature-T18 overlap baseline ${setup.pilot.username}`;
    await visit(cdp, `${FRONTEND_URL}/flights`, signal);
    await click(cdp, ".page-heading button.button-primary");
    await waitForVisible(
      cdp,
      "#flight-pilot",
      "same-model overlap recorder form",
      signal,
    );
    await selectOption(cdp, "#flight-pilot", setup.pilotName, signal, {
      exact: true,
    });
    await selectOption(cdp, "#flight-model", setup.modelName, signal);
    await selectOption(cdp, "#flight-airfield", setup.airfieldName, signal, {
      exact: true,
    });
    await selectOption(
      cdp,
      "#flight-batteries",
      setup.flightBatteryName,
      signal,
      { multiple: true },
    );
    await setValue(cdp, "#flight-takeoff", overlapStart);
    await setValue(cdp, "#flight-duration", "120");
    await setValue(cdp, "#flight-takeoff-landing-count", "4");
    await setValue(cdp, "#flight-event", baselineEvent);
    const baselineSequence = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Save flight", {
      selector: 'form.modal-body button[type="submit"]',
      exact: true,
    });
    const baselineResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        event.pathname === "/api/flights" &&
        event.startedAtSequence > baselineSequence &&
        event.createdFlightSummary,
      signal,
      "The same-model overlap baseline was not recorded.",
    );
    if (
      baselineResponse.status !== 201 ||
      !baselineResponse.createdFlightSummary?.id
    ) {
      throw new Error(
        `The same-model overlap baseline did not save: ${JSON.stringify(baselineResponse)}.`,
      );
    }
    setup.featureOverlapFlightId = baselineResponse.createdFlightSummary.id;
    setup.featureOverlapBaselineEvent = baselineEvent;

    await click(cdp, ".page-heading button.button-primary");
    await waitForVisible(
      cdp,
      "#flight-pilot",
      "overlap-conflicting recorder form",
      signal,
    );
    await selectOption(cdp, "#flight-pilot", setup.pilotName, signal, {
      exact: true,
    });
    await selectOption(cdp, "#flight-model", setup.modelName, signal);
    await selectOption(cdp, "#flight-airfield", setup.airfieldName, signal, {
      exact: true,
    });
    await selectOption(
      cdp,
      "#flight-batteries",
      setup.flightBatteryName,
      signal,
      { multiple: true },
    );
    await selectOption(
      cdp,
      "#flight-batteries",
      secondOverlapBatteryName,
      signal,
      { multiple: true },
    );
    await selectOption(cdp, "#flight-connection-mode", "Series", signal, {
      exact: true,
    });
    await click(cdp, "#flight-show-all");
    const recorderDraftEvent = `Feature-T18 recorder retained draft ${setup.pilot.username}`;
    await setValue(cdp, "#flight-takeoff", overlapStart);
    await setValue(cdp, "#flight-duration", "111");
    await setValue(cdp, "#flight-takeoff-landing-count", "9");
    await setValue(cdp, "#flight-event", recorderDraftEvent);
    const recorderConflictSequence = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Save flight", {
      selector: 'form.modal-body button[type="submit"]',
      exact: true,
    });
    const recorderConflict = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        event.pathname === "/api/flights" &&
        event.startedAtSequence > recorderConflictSequence,
      signal,
      "The overlapping recorder request was not observed.",
    );
    if (recorderConflict.status !== 409) {
      throw new Error(
        `The overlapping recorder request returned ${recorderConflict.status}, not 409.`,
      );
    }
    const recorderConflictRequest = apiEvents.find(
      (event) =>
        event.type === "request" &&
        event.requestId === recorderConflict.requestId,
    )?.flightRequestSummary;
    if (
      recorderConflictRequest?.pilotId !== setup.pilotId ||
      recorderConflictRequest?.modelId !== setup.modelId ||
      recorderConflictRequest?.airfieldId !== setup.airfieldId ||
      JSON.stringify(recorderConflictRequest?.batteryIds) !==
        JSON.stringify(overlapBatteryIds) ||
      recorderConflictRequest?.batteryConnectionMode !== "SERIES" ||
      recorderConflictRequest?.takeoffAt !== overlapTakeoffAt ||
      recorderConflictRequest?.durationSeconds !== 111 ||
      recorderConflictRequest?.takeoffLandingCount !== 9 ||
      recorderConflictRequest?.event !== recorderDraftEvent
    ) {
      throw new Error(
        `The recorder conflict was not submitted with the distinguishable draft: ${JSON.stringify(
          recorderConflictRequest,
        )}.`,
      );
    }
    const recorderConflictIssue = issues.indexOf("409 /api/flights");
    if (recorderConflictIssue < 0)
      throw new Error(
        "The browser monitor did not capture the expected recorder conflict.",
      );
    issues.splice(recorderConflictIssue, 1);
    await waitForVisible(
      cdp,
      'form.modal-body [role="alert"]',
      "accessible recorder conflict error",
      signal,
    );
    const recorderErrorAndDraft = await browserEvaluate(
      cdp,
      `(() => {
      const alert = document.querySelector('form.modal-body [role="alert"]');
      return { alertText: alert?.innerText.trim() ?? '',
        event: document.querySelector('#flight-event')?.value ?? null,
        takeoff: document.querySelector('#flight-takeoff')?.value ?? null,
        duration: document.querySelector('#flight-duration')?.value ?? null,
        count: document.querySelector('#flight-takeoff-landing-count')?.value ?? null,
        pilotId: Number(document.querySelector('#flight-pilot')?.value),
        pilotLabel: document.querySelector('#flight-pilot')?.selectedOptions?.[0]?.textContent?.trim() ?? null,
        modelId: Number(document.querySelector('#flight-model')?.value),
        modelLabel: document.querySelector('#flight-model')?.selectedOptions?.[0]?.textContent?.trim() ?? null,
        airfieldId: Number(document.querySelector('#flight-airfield')?.value),
        airfieldLabel: document.querySelector('#flight-airfield')?.selectedOptions?.[0]?.textContent?.trim() ?? null,
        batteryIds: [...(document.querySelector('#flight-batteries')?.selectedOptions ?? [])]
          .map((option) => Number(option.value)),
        batteryLabels: [...(document.querySelector('#flight-batteries')?.selectedOptions ?? [])]
          .map((option) => option.textContent?.trim() ?? ''),
        connectionMode: document.querySelector('#flight-connection-mode')?.value ?? null,
        showAll: document.querySelector('#flight-show-all')?.checked ?? null,
        formOpen: Boolean(document.querySelector('#flight-pilot')) };
    })()`,
    );
    if (
      !recorderErrorAndDraft.alertText.includes("already flying") ||
      recorderErrorAndDraft.event !== recorderDraftEvent ||
      recorderErrorAndDraft.takeoff !== overlapStart ||
      recorderErrorAndDraft.duration !== "111" ||
      recorderErrorAndDraft.count !== "9" ||
      recorderErrorAndDraft.pilotId !== setup.pilotId ||
      recorderErrorAndDraft.pilotLabel !== setup.pilotName ||
      recorderErrorAndDraft.modelId !== setup.modelId ||
      !recorderErrorAndDraft.modelLabel?.includes(setup.modelName) ||
      recorderErrorAndDraft.airfieldId !== setup.airfieldId ||
      recorderErrorAndDraft.airfieldLabel !== setup.airfieldName ||
      JSON.stringify(recorderErrorAndDraft.batteryIds) !==
        JSON.stringify(overlapBatteryIds) ||
      !recorderErrorAndDraft.batteryLabels[0]?.includes(
        setup.flightBatteryName,
      ) ||
      !recorderErrorAndDraft.batteryLabels[1]?.includes(
        secondOverlapBatteryName,
      ) ||
      recorderErrorAndDraft.connectionMode !== "SERIES" ||
      recorderErrorAndDraft.showAll !== true ||
      !recorderErrorAndDraft.formOpen
    ) {
      throw new Error(
        `The recorder did not expose its server conflict accessibly and retain the draft: ${JSON.stringify(
          recorderErrorAndDraft,
        )}.`,
      );
    }

    const adjacentRecorderEvent = `Feature-T18 adjacent recorder ${setup.pilot.username}`;
    const adjacentRecorderTakeoffInput = "2039-01-01T10:02";
    const adjacentRecorderTakeoffAt = await browserEvaluate(
      cdp,
      `new Date(${JSON.stringify(adjacentRecorderTakeoffInput)}).toISOString()`,
    );
    await setValue(cdp, "#flight-takeoff", adjacentRecorderTakeoffInput);
    await setValue(cdp, "#flight-event", adjacentRecorderEvent);
    const adjacentRecorderSequence = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Save flight", {
      selector: 'form.modal-body button[type="submit"]',
      exact: true,
    });
    const adjacentRecorderRequestEvent = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "request" &&
        event.method === "POST" &&
        event.pathname === "/api/flights" &&
        event.sequence > adjacentRecorderSequence &&
        event.flightRequestSummary,
      signal,
      "The adjacent recorder request body was not observed.",
    );
    const adjacentRecorderResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        event.pathname === "/api/flights" &&
        event.startedAtSequence > adjacentRecorderSequence &&
        event.createdFlightSummary,
      signal,
      "The adjacent recorder request was not observed.",
    );
    const adjacentRecorderRequest =
      adjacentRecorderRequestEvent.flightRequestSummary;
    if (
      adjacentRecorderResponse.status !== 201 ||
      !adjacentRecorderResponse.createdFlightSummary?.id ||
      adjacentRecorderRequestEvent.requestId !==
        adjacentRecorderResponse.requestId ||
      adjacentRecorderRequest?.pilotId !== setup.pilotId ||
      adjacentRecorderRequest?.modelId !== setup.modelId ||
      adjacentRecorderRequest?.airfieldId !== setup.airfieldId ||
      JSON.stringify(adjacentRecorderRequest?.batteryIds) !==
        JSON.stringify(overlapBatteryIds) ||
      adjacentRecorderRequest?.batteryConnectionMode !== "SERIES" ||
      adjacentRecorderRequest?.takeoffAt !== adjacentRecorderTakeoffAt ||
      adjacentRecorderRequest?.durationSeconds !== 111 ||
      adjacentRecorderRequest?.takeoffLandingCount !== 9 ||
      adjacentRecorderRequest?.event !== adjacentRecorderEvent
    ) {
      throw new Error(
        `The endpoint-adjacent recorder request did not save: ${JSON.stringify(
          adjacentRecorderResponse,
        )}.`,
      );
    }

    const correctedOverlapFlightId =
      adjacentRecorderResponse.createdFlightSummary.id;
    await visit(
      cdp,
      `${FRONTEND_URL}/flights/${correctedOverlapFlightId}`,
      signal,
    );
    await waitForVisible(
      cdp,
      ".edit-panel button",
      "same-model overlap correction editor action",
      signal,
    );
    await click(cdp, ".edit-panel button");
    await waitForVisible(
      cdp,
      "#edit-flight-event",
      "same-model overlap correction form",
      signal,
    );
    const correctionDraftEvent = `Feature-T18 correction retained draft ${setup.pilot.username}`;
    const correctionConflictTakeoffInput = "2039-01-01T10:01";
    const correctionConflictTakeoffAt = await browserEvaluate(
      cdp,
      `new Date(${JSON.stringify(correctionConflictTakeoffInput)}).toISOString()`,
    );
    await setValue(cdp, "#edit-flight-takeoff", correctionConflictTakeoffInput);
    await setValue(cdp, "#edit-flight-duration", "97");
    await setValue(cdp, "#edit-flight-takeoff-landing-count", "7");
    await setValue(cdp, "#edit-flight-event", correctionDraftEvent);
    const correctionConflictSequence = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Save changes", {
      selector: ".edit-panel button",
      exact: true,
    });
    const correctionConflict = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "PUT" &&
        event.pathname === `/api/flights/${correctedOverlapFlightId}` &&
        event.startedAtSequence > correctionConflictSequence,
      signal,
      "The overlapping correction request was not observed.",
    );
    if (correctionConflict.status !== 409) {
      throw new Error(
        `The overlapping correction returned ${correctionConflict.status}, not 409.`,
      );
    }
    const correctionConflictRequest = apiEvents.find(
      (event) =>
        event.type === "request" &&
        event.requestId === correctionConflict.requestId,
    )?.flightRequestSummary;
    if (
      correctionConflictRequest?.pilotId !== setup.pilotId ||
      correctionConflictRequest?.modelId !== setup.modelId ||
      correctionConflictRequest?.airfieldId !== setup.airfieldId ||
      JSON.stringify(correctionConflictRequest?.batteryIds) !==
        JSON.stringify(overlapBatteryIds) ||
      correctionConflictRequest?.takeoffAt !== correctionConflictTakeoffAt ||
      correctionConflictRequest?.durationSeconds !== 97 ||
      correctionConflictRequest?.takeoffLandingCount !== 7 ||
      correctionConflictRequest?.event !== correctionDraftEvent
    ) {
      throw new Error(
        `The correction conflict was not submitted with the distinguishable draft: ${JSON.stringify(
          correctionConflictRequest,
        )}.`,
      );
    }
    const correctionConflictIssue = issues.indexOf(
      `409 /api/flights/${correctedOverlapFlightId}`,
    );
    if (correctionConflictIssue < 0)
      throw new Error(
        "The browser monitor did not capture the expected correction conflict.",
      );
    issues.splice(correctionConflictIssue, 1);
    await waitForVisible(
      cdp,
      '.edit-panel [role="alert"]',
      "accessible correction conflict error",
      signal,
    );
    const correctionErrorAndDraft = await browserEvaluate(
      cdp,
      `(() => ({
      alertText: document.querySelector('.edit-panel [role="alert"]')?.innerText.trim() ?? '',
      event: document.querySelector('#edit-flight-event')?.value ?? null,
      takeoff: document.querySelector('#edit-flight-takeoff')?.value ?? null,
      duration: document.querySelector('#edit-flight-duration')?.value ?? null,
      count: document.querySelector('#edit-flight-takeoff-landing-count')?.value ?? null,
      editorOpen: Boolean(document.querySelector('#edit-flight-event')),
    }))()`,
    );
    if (
      !correctionErrorAndDraft.alertText.includes("already flying") ||
      correctionErrorAndDraft.event !== correctionDraftEvent ||
      correctionErrorAndDraft.takeoff !== correctionConflictTakeoffInput ||
      correctionErrorAndDraft.duration !== "97" ||
      correctionErrorAndDraft.count !== "7" ||
      !correctionErrorAndDraft.editorOpen
    ) {
      throw new Error(
        `The correction editor did not expose its server conflict and retain the draft: ${JSON.stringify(
          correctionErrorAndDraft,
        )}.`,
      );
    }
    const adjacentCorrectionEvent = `Feature-T18 adjacent correction ${setup.pilot.username}`;
    const adjacentCorrectionTakeoffInput = "2039-01-01T10:02";
    const adjacentCorrectionTakeoffAt = await browserEvaluate(
      cdp,
      `new Date(${JSON.stringify(adjacentCorrectionTakeoffInput)}).toISOString()`,
    );
    await setValue(cdp, "#edit-flight-takeoff", adjacentCorrectionTakeoffInput);
    await setValue(cdp, "#edit-flight-event", adjacentCorrectionEvent);
    const adjacentCorrectionSequence = apiEvents.at(-1)?.sequence ?? 0;
    await clickText(cdp, "Save changes", {
      selector: ".edit-panel button",
      exact: true,
    });
    const adjacentCorrectionRequestEvent = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "request" &&
        event.method === "PUT" &&
        event.pathname === `/api/flights/${correctedOverlapFlightId}` &&
        event.sequence > adjacentCorrectionSequence &&
        event.flightRequestSummary,
      signal,
      "The adjacent correction request body was not observed.",
    );
    const adjacentCorrection = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "PUT" &&
        event.pathname === `/api/flights/${correctedOverlapFlightId}` &&
        event.startedAtSequence > adjacentCorrectionSequence,
      signal,
      "The adjacent correction request was not observed.",
    );
    const adjacentCorrectionRequest =
      adjacentCorrectionRequestEvent.flightRequestSummary;
    if (
      adjacentCorrection.status !== 200 ||
      adjacentCorrectionRequestEvent.requestId !==
        adjacentCorrection.requestId ||
      adjacentCorrectionRequest?.takeoffAt !== adjacentCorrectionTakeoffAt ||
      adjacentCorrectionRequest?.durationSeconds !== 97 ||
      adjacentCorrectionRequest?.takeoffLandingCount !== 7 ||
      adjacentCorrectionRequest?.event !== adjacentCorrectionEvent ||
      adjacentCorrectionRequest?.pilotId !== setup.pilotId ||
      adjacentCorrectionRequest?.modelId !== setup.modelId ||
      adjacentCorrectionRequest?.airfieldId !== setup.airfieldId ||
      JSON.stringify(adjacentCorrectionRequest?.batteryIds) !==
        JSON.stringify(overlapBatteryIds)
    ) {
      throw new Error(
        `The endpoint-adjacent correction returned ${adjacentCorrection.status}, not 200.`,
      );
    }
    const overlapEvidence = {
      recorderConflictStatus: recorderConflict.status,
      recorderErrorAndDraft,
      adjacentRecorderStatus: adjacentRecorderResponse.status,
      correctionConflictStatus: correctionConflict.status,
      correctionErrorAndDraft,
      adjacentCorrectionStatus: adjacentCorrection.status,
    };
    setup.overlapEvidence = overlapEvidence;

    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    const unmanagedPilotName = setup.latePageProfileNames[0];
    const unmanagedModelName = GUIDE_EXAMPLES.models.unmanaged.name;
    await visit(cdp, `${FRONTEND_URL}/models`, signal);
    await click(cdp, ".page-heading button.button-primary");
    await selectOption(cdp, "#model-pilot", unmanagedPilotName, signal, {
      exact: true,
    });
    await typeInto(cdp, "#model-name", unmanagedModelName);
    await selectOption(
      cdp,
      "#model-type",
      GUIDE_EXAMPLES.models.unmanaged.label,
      signal,
      { exact: true },
    );
    await selectOption(cdp, "#model-status", "Ready", signal, { exact: true });
    await clickText(cdp, "Save model", {
      selector: 'form.modal-body button[type="submit"]',
      exact: true,
    });
    await waitForElementTextIncludes(
      cdp,
      ".data-table",
      unmanagedModelName,
      signal,
      "unmanaged pilot model register row",
    );
    await clickRecordLink(cdp, unmanagedModelName, signal);
    const unmanagedModelId = Number(
      (await browserEvaluate(cdp, "location.pathname")).split("/").at(-1),
    );
    await waitForElementTextIncludes(
      cdp,
      ".detail-heading .status-chip",
      "Ready",
      signal,
      "authoritative unmanaged model readiness",
    );
    await visit(cdp, `${FRONTEND_URL}/flights`, signal);
    const unmanagedFlight = await createFlightThroughUi(
      browser,
      {
        pilotName: unmanagedPilotName,
        modelName: unmanagedModelName,
        airfieldName: setup.airfieldName,
        durationSeconds: 155,
        event: `Feature-T7 unmanaged flight ${unmanagedModelId}`,
        minutesAfterPastHour: 30,
      },
      signal,
    );
    await selectOption(
      cdp,
      'select[aria-label="Filter by pilot"]',
      unmanagedPilotName,
      signal,
      { exact: true },
    );
    await selectOption(
      cdp,
      'select[aria-label="Filter by model"]',
      unmanagedModelName,
      signal,
      { exact: true },
    );
    await selectOption(
      cdp,
      'select[aria-label="Filter by airfield"]',
      setup.airfieldName,
      signal,
      { exact: true },
    );
    await clickText(cdp, "Apply", { selector: ".filter-apply" });
    await waitForApiResponses(
      browser,
      unmanagedFlight.sequence,
      ["/api/flights"],
      signal,
      "The unmanaged synthetic flight filter did not refresh.",
    );
    await click(cdp, "tbody tr:first-child a.table-link");
    await waitForBrowser(
      cdp,
      'document.querySelector(".detail-grid") && /^\\/flights\\/\\d+$/.test(location.pathname)',
      signal,
      "The ADMIN UI did not open the unmanaged synthetic flight.",
    );
    const unmanagedFlightId = Number(
      (await browserEvaluate(cdp, "location.pathname")).split("/").at(-1),
    );
    await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
    const unmanagedDetailStart = apiEvents.at(-1)?.sequence ?? 0;
    await visit(cdp, `${FRONTEND_URL}/flights/${unmanagedFlightId}`, signal);
    await waitForApiResponses(
      browser,
      unmanagedDetailStart,
      [
        `/api/flights/${unmanagedFlightId}`,
        `/api/flights/${unmanagedFlightId}/audit`,
      ],
      signal,
      "The unmanaged flight read-only detail did not load.",
    );
    const unmanagedText = await visibleText(cdp);
    const unmanagedEditable = await browserEvaluate(
      cdp,
      'Boolean(document.querySelector(".edit-panel button") || document.querySelector("#edit-flight-event"))',
    );
    if (
      !unmanagedText.includes(
        `Feature-T7 unmanaged flight ${unmanagedModelId}`,
      ) ||
      unmanagedEditable
    ) {
      throw new Error(
        "The unmanaged actual-pilot flight was not readable without an edit action.",
      );
    }
    featureEvidence.push({
      name: "flight-editor-permission-and-refresh",
      profileRegistration: "/register",
      managerAssignment:
        "ADMIN UI; exact synthetic username and PILOT option; Users and pilot reads completed",
      latePilotPage: {
        supportProfilesCreatedThroughAdminUi: setup.latePageProfileNames.length,
        targetPilotId: setup.pilotId,
        page: laterPilotPage.page,
        firstPageOmittedTarget: true,
      },
      emptyBatteryFlightsCreated: createdFlights.length,
      creationResourceIds: createdFlights[0].selectedResourceIds,
      correction: {
        flightId: correctionFlightId,
        responseStatus: saveResponse.status,
        request: correctionRequest,
        authoritativeDetail: refreshedDetail.flightSummary,
        auditActor: setup.pilot.username,
        auditAction: "FLIGHT_CORRECTED",
        keyboardOpen: {
          ...keyboardOpen,
          inputSequence: [...keyboardOpen.inputSequence, "Enter"],
        },
        cancelInput: {
          ...cancelFocus,
          inputSequence: [...cancelFocus.inputSequence, "Enter"],
        },
        cancelFocusRestoredState,
        cancelRequests: 0,
        cancelFocusRestored: cancelFocusRestored,
        saveInput: {
          ...saveFocus,
          inputSequence: [...saveFocus.inputSequence, "Enter"],
        },
        saveFocusRestoredState: focusAfterSaveState,
        saveFocusRestored: focusAfterSave,
        returnedRegister: returnedRoute,
      },
      unmanagedFlight: {
        flightId: unmanagedFlightId,
        pilotId: unmanagedFlight.selectedResourceIds.pilotId,
        modelId: unmanagedFlight.selectedResourceIds.modelId,
        readable: true,
        editable: false,
      },
      pageConsoleAndRequestErrors: [...issues],
      initialFlightCreateRequests: createdFlights.length,
      creationSequenceStart: creationStart,
    });
  });

  await scenario("PILOT", "flight-editor-keyboard-cancel", async () => {
    await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
    const detailStart = apiEvents.at(-1)?.sequence ?? 0;
    await visit(
      cdp,
      `${FRONTEND_URL}/flights/${setup.correctedFlightId}` +
        `?page=1&pilotId=${setup.pilotId}&modelId=${setup.modelId}&airfieldId=${setup.airfieldId}`,
      signal,
    );
    await waitForApiResponses(
      browser,
      detailStart,
      [
        `/api/flights/${setup.correctedFlightId}`,
        `/api/flights/${setup.correctedFlightId}/audit`,
      ],
      signal,
      "The keyboard-cancel flight detail prerequisite reads did not finish.",
    );
    const authoritativeBeforeCancelResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === `/api/flights/${setup.correctedFlightId}` &&
        event.method === "GET" &&
        event.flightRecord,
      signal,
      "The complete authoritative flight response was unavailable before keyboard Cancel.",
    );
    const authoritativeBeforeCancel =
      authoritativeBeforeCancelResponse.flightRecord;
    const open = await focusNextByKeyboard(
      cdp,
      (focus) =>
        focus.tagName === "BUTTON" && focus.text.includes("Edit details"),
      "the managed flight Edit details action for keyboard cancellation",
      signal,
    );
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForBrowser(
      cdp,
      'Boolean(document.querySelector("#edit-flight-event"))',
      signal,
      "The keyboard-cancel correction form did not open.",
    );
    await typeInto(
      cdp,
      "#edit-flight-duration",
      String(setup.correctedDuration + 1),
    );
    await typeInto(
      cdp,
      "#edit-flight-event",
      "Feature-T7 keyboard cancel draft",
    );
    const changedSaveEnabled = await browserEvaluate(
      cdp,
      `(() => {
      const button = [...document.querySelectorAll(".edit-panel .form-actions button")]
        .find((item) => item.innerText.includes("Save changes"));
      return Boolean(button && !button.disabled);
    })()`,
    );
    if (!changedSaveEnabled)
      throw new Error(
        "The changed keyboard-cancel draft did not enable Save changes.",
      );
    const cancel = await focusNextByKeyboard(
      cdp,
      (focus) => focus.tagName === "BUTTON" && focus.text === "Cancel",
      "the flight correction Cancel action for keyboard cancellation",
      signal,
    );
    const cancelStart = apiEvents.at(-1)?.sequence ?? 0;
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForNoNewApiRequests(
      browser,
      cancelStart,
      signal,
      "Keyboard Cancel after completed prerequisite reads must not issue an API request.",
    );
    const focusAfterCancel = await readBrowserFocus(cdp);
    const restored =
      focusAfterCancel.tagName === "BUTTON" &&
      focusAfterCancel.text.includes("Edit details");
    const detailText = await visibleText(cdp);
    if (
      !restored ||
      !detailText.includes(setup.correctedEvent) ||
      detailText.includes("Feature-T7 keyboard cancel draft")
    ) {
      throw new Error(
        `Keyboard Cancel did not discard the changed draft, preserve authoritative data, and restore focus: ${JSON.stringify(
          {
            restored,
            focusAfterCancel,
            eventVisible: detailText.includes(setup.correctedEvent),
            draftVisible: detailText.includes(
              "Feature-T7 keyboard cancel draft",
            ),
          },
        )}.`,
      );
    }
    const requestsStartedByCancel = apiEvents.filter(
      (event) => event.type === "request" && event.sequence > cancelStart,
    );
    if (requestsStartedByCancel.length !== 0) {
      throw new Error(
        `Keyboard Cancel started API requests during its no-request observation window: ${JSON.stringify(
          requestsStartedByCancel,
        )}.`,
      );
    }

    const postWindowReadStart = apiEvents.at(-1)?.sequence ?? 0;
    await visit(
      cdp,
      `${FRONTEND_URL}/flights/${setup.correctedFlightId}` +
        `?page=1&pilotId=${setup.pilotId}&modelId=${setup.modelId}&airfieldId=${setup.airfieldId}`,
      signal,
    );
    await waitForApiResponses(
      browser,
      postWindowReadStart,
      [
        `/api/flights/${setup.correctedFlightId}`,
        `/api/flights/${setup.correctedFlightId}/audit`,
      ],
      signal,
      "The separate post-window authoritative verification read did not finish.",
    );
    const authoritativeAfterCancelResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === `/api/flights/${setup.correctedFlightId}` &&
        event.method === "GET" &&
        event.startedAtSequence > postWindowReadStart &&
        event.flightRecord,
      signal,
      "The separate post-window authoritative flight response was unavailable.",
    );
    const authoritativeAfterCancel =
      authoritativeAfterCancelResponse.flightRecord;
    if (
      JSON.stringify(authoritativeAfterCancel) !==
      JSON.stringify(authoritativeBeforeCancel)
    ) {
      throw new Error(
        "The complete authoritative flight response changed across keyboard Cancel.",
      );
    }
    featureEvidence.push({
      name: "flight-editor-keyboard-cancel",
      flightId: setup.correctedFlightId,
      originalEvent: setup.correctedEvent,
      authoritativeFlightBeforeCancel: authoritativeBeforeCancel,
      changedDraftHadEnabledSave: changedSaveEnabled,
      input: {
        open: { ...open, inputSequence: [...open.inputSequence, "Enter"] },
        cancel: {
          ...cancel,
          inputSequence: [...cancel.inputSequence, "Enter"],
        },
      },
      cancelApiRequestsDuringObservationWindow: requestsStartedByCancel.length,
      postWindowVerificationRead: {
        method: "GET",
        status: authoritativeAfterCancelResponse.status,
        authoritativeFlight: authoritativeAfterCancel,
        completeFlightEqualToBeforeCancel: true,
      },
      focusAfterCancel,
      pageConsoleAndRequestErrors: [...issues],
      viewport: await browserEvaluate(
        cdp,
        "({ width: innerWidth, height: innerHeight, deviceScaleFactor: devicePixelRatio })",
      ),
    });
  });

  await scenario("PILOT", "flight-editor-pending-navigation", async () => {
    await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
    const filterUrl =
      `${FRONTEND_URL}/flights?pilotId=${setup.pilotId}&modelId=${setup.modelId}` +
      `&airfieldId=${setup.airfieldId}&page=0`;
    const registerStart = apiEvents.at(-1)?.sequence ?? 0;
    await visit(cdp, filterUrl, signal);
    await waitForApiResponses(
      browser,
      registerStart,
      ["/api/flights"],
      signal,
      "The filtered managed register did not load for the pending-save scenario.",
    );
    const managedRegisterResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === "/api/flights" &&
        event.method === "GET" &&
        event.startedAtSequence > registerStart &&
        event.query.pilotId === String(setup.pilotId) &&
        event.query.modelId === String(setup.modelId) &&
        event.query.airfieldId === String(setup.airfieldId) &&
        event.query.page === "0",
      signal,
      "The pending-save filtered register did not return the exact managed flight page.",
    );
    const managedRegister = await waitForFlightPageSummary(
      browser,
      managedRegisterResponse,
      signal,
      "The pending-save managed register",
    );
    if (
      !managedRegister.flights.some(
        (flight) =>
          flight.id !== setup.correctedFlightId &&
          flight.pilotId === setup.pilotId &&
          flight.modelId === setup.modelId &&
          flight.airfieldId === setup.airfieldId,
      )
    ) {
      throw new Error(
        "The pending-save register had no different managed flight as a navigation target.",
      );
    }
    const oldFlightSummary = managedRegister.flights.find(
      (flight) =>
        flight.id !== setup.correctedFlightId &&
        flight.pilotId === setup.pilotId &&
        flight.modelId === setup.modelId &&
        flight.airfieldId === setup.airfieldId,
    );
    if (!oldFlightSummary)
      throw new Error(
        "No managed navigation target was available in the filtered page.",
      );
    const oldDetailStart = apiEvents.at(-1)?.sequence ?? 0;
    await clickFlightRecordById(
      cdp,
      oldFlightSummary.id,
      signal,
      "managed flight register detail link for pending navigation",
    );
    await waitForBrowser(
      cdp,
      'document.querySelector(".detail-grid") && /^\\/flights\\/\\d+$/.test(location.pathname)',
      signal,
      "The pending-save scenario did not open its first managed flight.",
    );
    const oldFlightId = Number(
      (await browserEvaluate(cdp, "location.pathname")).split("/").at(-1),
    );
    if (oldFlightId === setup.correctedFlightId) {
      throw new Error(
        "The pending-navigation source flight must differ from the corrected page-one flight.",
      );
    }
    await waitForApiResponses(
      browser,
      oldDetailStart,
      [`/api/flights/${oldFlightId}`, `/api/flights/${oldFlightId}/audit`],
      signal,
      "The pending-save source flight prerequisite reads did not finish.",
    );
    const oldDetail = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === `/api/flights/${oldFlightId}` &&
        event.flightSummary,
      signal,
      "The pending-save source flight detail was not captured.",
    );
    await click(cdp, ".edit-panel button");
    await waitForBrowser(
      cdp,
      'Boolean(document.querySelector("#edit-flight-event"))',
      signal,
      "The pending-save flight editor did not open.",
    );
    const pendingEvent = `Feature-T7 deferred ${setup.pilot.username}`;
    await typeInto(
      cdp,
      "#edit-flight-duration",
      String(oldDetail.flightSummary.durationSeconds + 7),
    );
    await typeInto(cdp, "#edit-flight-event", pendingEvent);
    await focusNextByKeyboard(
      cdp,
      (focus) =>
        focus.tagName === "BUTTON" && focus.text.includes("Save changes"),
      "pending correction Save changes",
      signal,
    );
    const deferred = await deferFlightCorrection(cdp, oldFlightId);
    try {
      const pendingStart = apiEvents.at(-1)?.sequence ?? 0;
      await pressBrowserKey(cdp, "Enter", 13);
      const pausedPut = await deferred.wait(signal);
      let pausedPutSummary = null;
      try {
        const requestBody = JSON.parse(pausedPut.request.postData);
        pausedPutSummary = {
          pilotId: requestBody.pilotId,
          airfieldId: requestBody.airfieldId,
          modelId: requestBody.modelId,
          batteryIds: Array.isArray(requestBody.batteryIds)
            ? requestBody.batteryIds
            : null,
          takeoffAt: requestBody.takeoffAt,
          durationSeconds: requestBody.durationSeconds,
          event: requestBody.event ?? null,
        };
      } catch {
        throw new Error(
          "The deferred flight correction did not expose its JSON request body.",
        );
      }
      if (
        new URL(pausedPut.request.url).pathname !==
          `/api/flights/${oldFlightId}` ||
        pausedPut.request.method !== "PUT"
      ) {
        throw new Error(
          "The deferred request was not the selected flight PUT.",
        );
      }
      const saveDisabledWhilePending = await browserEvaluate(
        cdp,
        `(() => {
        const button = [...document.querySelectorAll(".edit-panel .form-actions button")]
          .find((item) => item.innerText.includes("Save changes"));
        return Boolean(button?.disabled);
      })()`,
      );
      const navigationEnabledWhilePending = await browserEvaluate(
        cdp,
        'Boolean(document.querySelector(".detail-back-row button") && !document.querySelector(".detail-back-row button").disabled)',
      );
      if (
        !saveDisabledWhilePending ||
        !navigationEnabledWhilePending ||
        pausedPutSummary.event !== pendingEvent ||
        pausedPutSummary.durationSeconds !==
          oldDetail.flightSummary.durationSeconds + 7 ||
        pausedPutSummary.pilotId !== setup.pilotId ||
        pausedPutSummary.modelId !== setup.modelId ||
        pausedPutSummary.airfieldId !== setup.airfieldId ||
        pausedPutSummary.batteryIds?.length !== 0
      ) {
        throw new Error(
          "A pending save did not disable duplicate Save while keeping Back navigation enabled.",
        );
      }
      await click(cdp, ".detail-back-row button");
      await waitForBrowser(
        cdp,
        'location.pathname === "/flights"',
        signal,
        "Back navigation was blocked by the pending flight save.",
      );
      const registerWhilePending = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/flights" &&
          event.method === "GET" &&
          event.startedAtSequence > pendingStart &&
          event.query.pilotId === String(setup.pilotId) &&
          event.query.modelId === String(setup.modelId) &&
          event.query.airfieldId === String(setup.airfieldId) &&
          event.query.page === "0",
        signal,
        "The managed register did not refresh while the old save remained deferred.",
      );
      const registerWhilePendingSummary = await waitForFlightPageSummary(
        browser,
        registerWhilePending,
        signal,
        "The managed register while the old save remained deferred",
      );
      const newDetailStart = apiEvents.at(-1)?.sequence ?? 0;
      const newFlightSummary = registerWhilePendingSummary.flights.find(
        (flight) =>
          flight.id !== oldFlightId && flight.id !== setup.correctedFlightId,
      );
      if (!newFlightSummary)
        throw new Error(
          "No second managed flight was available for deferred navigation.",
        );
      await clickFlightRecordById(
        cdp,
        newFlightSummary.id,
        signal,
        "different managed flight detail link during deferred save",
      );
      await waitForBrowser(
        cdp,
        'document.querySelector(".detail-grid") && /^\\/flights\\/\\d+$/.test(location.pathname)',
        signal,
        "The browser did not navigate to a different flight while the old save was deferred.",
      );
      const newFlightId = Number(
        (await browserEvaluate(cdp, "location.pathname")).split("/").at(-1),
      );
      if (newFlightId === oldFlightId)
        throw new Error(
          "The deferred navigation selected the original flight again.",
        );
      const newDetailBeforeRelease = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === `/api/flights/${newFlightId}` &&
          event.method === "GET" &&
          event.startedAtSequence > newDetailStart &&
          event.flightSummary,
        signal,
        "The newly selected flight authoritative details were not captured.",
      );
      const newAuditBeforeRelease = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === `/api/flights/${newFlightId}/audit` &&
          event.method === "GET" &&
          event.startedAtSequence > newDetailStart &&
          event.auditSummary,
        signal,
        "The newly selected flight audit did not finish loading before the old response.",
      );
      const selectedAuditBeforeRelease = await browserEvaluate(
        cdp,
        '[...document.querySelectorAll(".activity-item")].map((row) => row.innerText)',
      );
      await deferred.continueRequest();
      const pendingRequest = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "request" &&
          event.pathname === `/api/flights/${oldFlightId}` &&
          event.method === "PUT" &&
          event.sequence > pendingStart,
        signal,
        "The deferred flight PUT was not issued.",
      );
      const oldResponse = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === `/api/flights/${oldFlightId}` &&
          event.method === "PUT" &&
          event.status === 200,
        signal,
        "The deferred old flight correction did not complete successfully.",
      );
      await waitForNoNewApiRequests(
        browser,
        oldResponse.sequence,
        signal,
        "The completed old flight save unexpectedly started another request after navigation.",
        500,
      );
      const currentPath = await browserEvaluate(cdp, "location.pathname");
      const currentText = await visibleText(cdp);
      const selectedAuditAfterRelease = await browserEvaluate(
        cdp,
        '[...document.querySelectorAll(".activity-item")].map((row) => row.innerText)',
      );
      const staleError = await browserEvaluate(
        cdp,
        'Boolean(document.querySelector("[role=alert]"))',
      );
      if (
        currentPath !== `/flights/${newFlightId}` ||
        !currentText.includes(newDetailBeforeRelease.flightSummary.event) ||
        currentText.includes(pendingEvent) ||
        staleError ||
        JSON.stringify(selectedAuditAfterRelease) !==
          JSON.stringify(selectedAuditBeforeRelease) ||
        !(await browserEvaluate(
          cdp,
          'Boolean(document.querySelector(".edit-panel button"))',
        ))
      ) {
        throw new Error(
          "The stale deferred save overwrote the newly selected flight, audit, error, or editor state.",
        );
      }
      setup.pendingFlightId = oldFlightId;
      setup.pendingNewFlightId = newFlightId;
      setup.pendingEvent = pendingEvent;
      const returnRegisterStart = apiEvents.at(-1)?.sequence ?? 0;
      await click(cdp, ".detail-back-row button");
      await waitForBrowser(
        cdp,
        'location.pathname === "/flights"',
        signal,
        "The current flight detail did not return to the register after the deferred save.",
      );
      await waitForApiResponses(
        browser,
        returnRegisterStart,
        ["/api/flights"],
        signal,
        "The filtered flight register did not refresh after the deferred save completed.",
      );
      await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/flights" &&
          event.method === "GET" &&
          event.startedAtSequence > returnRegisterStart &&
          event.query.pilotId === String(setup.pilotId) &&
          event.query.modelId === String(setup.modelId) &&
          event.query.airfieldId === String(setup.airfieldId) &&
          event.query.page === "0",
        signal,
        "The filtered first flight page did not return after deferred navigation.",
      );
      const returnedFlightDetailStart = apiEvents.at(-1)?.sequence ?? 0;
      await clickFlightRecordById(
        cdp,
        oldFlightId,
        signal,
        "the deferred flight correction target after it was saved",
      );
      await waitForBrowser(
        cdp,
        `location.pathname === "/flights/${oldFlightId}"`,
        signal,
        "The browser did not return to the actual flight corrected while away.",
      );
      await waitForApiResponses(
        browser,
        returnedFlightDetailStart,
        [`/api/flights/${oldFlightId}`, `/api/flights/${oldFlightId}/audit`],
        signal,
        "The deferred flight authoritative detail/audit did not reload on return.",
      );
      const returnedCorrectedFlight = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === `/api/flights/${oldFlightId}` &&
          event.method === "GET" &&
          event.startedAtSequence > returnedFlightDetailStart &&
          event.flightRecord,
        signal,
        "The authoritative details for the deferred flight were not captured after returning.",
      );
      const returnedCorrectedAudit = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === `/api/flights/${oldFlightId}/audit` &&
          event.method === "GET" &&
          event.startedAtSequence > returnedFlightDetailStart &&
          event.auditSummary,
        signal,
        "The authoritative audit for the deferred flight was not captured after returning.",
      );
      const returnedRecord = returnedCorrectedFlight.flightRecord;
      const returnedCorrectionAudit = returnedCorrectedAudit.auditSummary.find(
        (entry) =>
          entry.action === "FLIGHT_CORRECTED" &&
          entry.actorUsername === setup.pilot.username,
      );
      const returnedEditPermission = await browserEvaluate(
        cdp,
        'Boolean(document.querySelector(".edit-panel button"))',
      );
      const returnedError = await browserEvaluate(
        cdp,
        'Boolean(document.querySelector("[role=alert]"))',
      );
      const returnedText = await visibleText(cdp);
      const returnedMatchesRequest =
        returnedRecord.id === oldFlightId &&
        returnedRecord.event === pausedPutSummary.event &&
        returnedRecord.durationSeconds === pausedPutSummary.durationSeconds &&
        new Date(returnedRecord.takeoffAt).valueOf() ===
          new Date(pausedPutSummary.takeoffAt).valueOf() &&
        returnedRecord.pilotId === pausedPutSummary.pilotId &&
        returnedRecord.modelId === pausedPutSummary.modelId &&
        returnedRecord.airfieldId === pausedPutSummary.airfieldId &&
        JSON.stringify(returnedRecord.batteryIds) ===
          JSON.stringify(pausedPutSummary.batteryIds);
      const returnedAuditProvesActor = Boolean(returnedCorrectionAudit);
      const returnedEventVisible = returnedText.includes(pendingEvent);
      if (
        returnedRecord.id !== oldFlightId ||
        returnedRecord.event !== pausedPutSummary.event ||
        returnedRecord.durationSeconds !== pausedPutSummary.durationSeconds ||
        new Date(returnedRecord.takeoffAt).valueOf() !==
          new Date(pausedPutSummary.takeoffAt).valueOf() ||
        returnedRecord.pilotId !== pausedPutSummary.pilotId ||
        returnedRecord.modelId !== pausedPutSummary.modelId ||
        returnedRecord.airfieldId !== pausedPutSummary.airfieldId ||
        JSON.stringify(returnedRecord.batteryIds) !==
          JSON.stringify(pausedPutSummary.batteryIds) ||
        !returnedCorrectionAudit ||
        !returnedEditPermission ||
        returnedError ||
        !returnedEventVisible
      ) {
        throw new Error(
          `Returning to the actual deferred flight did not show its authoritative saved values, audit actor, and current edit permission: ${JSON.stringify(
            {
              returnedMatchesRequest,
              returnedAuditProvesActor,
              returnedEditPermission,
              returnedError,
              returnedEventVisible,
              returnedRecord,
              request: pausedPutSummary,
              audit: returnedCorrectedAudit.auditSummary,
            },
          )}.`,
        );
      }
      setup.pendingReturnedFlightId = oldFlightId;
      setup.pendingReturnedEvent = pendingEvent;
      featureEvidence.push({
        name: "flight-editor-pending-navigation",
        oldFlightId,
        newFlightId,
        requestSummary: pendingRequest.flightRequestSummary,
        saveDisabledWhilePending,
        navigationEnabledWhilePending,
        deferredResponseStatus: oldResponse.status,
        newlySelectedFlightUnchanged: true,
        newlySelectedAuditCount: newAuditBeforeRelease.auditSummary.length,
        newlySelectedAuditUnchanged: true,
        selectedAuditRowsBeforeAndAfterRelease: selectedAuditBeforeRelease,
        returnedFlightId: oldFlightId,
        returnedFlightAuthoritative: returnedRecord,
        returnedFlightAudit: returnedCorrectedAudit.auditSummary,
        correctionPermissionAfterReturn: true,
        pageConsoleAndRequestErrors: [...issues],
      });
    } finally {
      await deferred.stop();
    }
  });

  await scenario("PILOT", "flight-correction-revocation", async () => {
    await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
    const currentDetailStart = apiEvents.at(-1)?.sequence ?? 0;
    await visit(
      cdp,
      `${FRONTEND_URL}/flights/${setup.correctedFlightId}` +
        `?page=1&pilotId=${setup.pilotId}&modelId=${setup.modelId}&airfieldId=${setup.airfieldId}`,
      signal,
    );
    await waitForApiResponses(
      browser,
      currentDetailStart,
      [
        `/api/flights/${setup.correctedFlightId}`,
        `/api/flights/${setup.correctedFlightId}/audit`,
      ],
      signal,
      "The managed flight did not load before the revocation flow.",
    );
    await click(cdp, ".edit-panel button");
    await waitForBrowser(
      cdp,
      'Boolean(document.querySelector("#edit-flight-event"))',
      signal,
      "The manager correction editor did not open before revocation.",
    );
    const rejectedDuration = setup.correctedDuration + 25;
    const rejectedEvent = `Feature-T7 retained draft after revocation ${setup.pilot.username}`;
    await typeInto(cdp, "#edit-flight-duration", String(rejectedDuration));
    await typeInto(cdp, "#edit-flight-event", rejectedEvent);
    await focusNextByKeyboard(
      cdp,
      (focus) =>
        focus.tagName === "BUTTON" && focus.text.includes("Save changes"),
      "revocation draft Save changes",
      signal,
    );
    const adminBrowser = await browser.createIsolatedSession();
    let adminRevocation;
    try {
      await signIn(adminBrowser.cdp, FRONTEND_URL, setup.admin, signal);
      await visit(
        adminBrowser.cdp,
        `${FRONTEND_URL}/pilots/${setup.pilotId}`,
        signal,
      );
      await waitForVisible(
        adminBrowser.cdp,
        `button[aria-label="Remove manager ${setup.pilotUserId}"]`,
        "separate ADMIN session manager revocation control",
        signal,
      );
      const assignmentBefore = await browserEvaluate(
        adminBrowser.cdp,
        `(() => {
        const buttons = [...document.querySelectorAll(".manager-list button[aria-label]")];
        return buttons.filter((button) => button.getAttribute("aria-label") ===
          ${JSON.stringify(`Remove manager ${setup.pilotUserId}`)}).length;
      })()`,
      );
      if (assignmentBefore !== 1) {
        throw new Error(
          "The separate ADMIN session did not find exactly one manager assignment to revoke.",
        );
      }
      const revokeStart = adminBrowser.apiEvents.at(-1)?.sequence ?? 0;
      await click(
        adminBrowser.cdp,
        `button[aria-label="Remove manager ${setup.pilotUserId}"]`,
      );
      await waitForBrowser(
        adminBrowser.cdp,
        `!document.querySelector(
        'button[aria-label="Remove manager ${setup.pilotUserId}"]')`,
        signal,
        "The ADMIN UI did not remove the synthetic manager assignment.",
      );
      const managerDelete = await waitForApiEvent(
        adminBrowser,
        (event) =>
          event.type === "response" &&
          event.method === "DELETE" &&
          event.pathname ===
            `/api/pilots/${setup.pilotId}/managers/${setup.pilotUserId}` &&
          event.startedAtSequence > revokeStart,
        signal,
        "The separate ADMIN session did not issue the manager revocation request.",
      );
      if (managerDelete.status !== 204)
        throw new Error(
          "The ADMIN manager revocation did not return HTTP 204.",
        );

      const rejectedSaveStart = apiEvents.at(-1)?.sequence ?? 0;
      await pressBrowserKey(cdp, "Enter", 13);
      const deniedResponse = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === `/api/flights/${setup.correctedFlightId}` &&
          event.method === "PUT" &&
          event.startedAtSequence > rejectedSaveStart,
        signal,
        "The revoked PILOT correction PUT response was not captured.",
      );
      const errorSummaryDeadline = Date.now() + 15_000;
      while (
        Date.now() < errorSummaryDeadline &&
        !deniedResponse.apiErrorSummary &&
        !deniedResponse.apiErrorSummaryUnavailable
      ) {
        await delay(50, signal);
      }
      if (!deniedResponse.apiErrorSummary) {
        throw new Error(
          `The standard HTTP 403 response body was unavailable (status ${
            deniedResponse.status
          }; unavailable ${Boolean(deniedResponse.apiErrorSummaryUnavailable)}).`,
        );
      }
      const deniedRequest = apiEvents.find(
        (event) =>
          event.type === "request" &&
          event.requestId === deniedResponse.requestId,
      );
      if (
        deniedResponse.status !== 403 ||
        deniedRequest?.flightRequestSummary?.event !== rejectedEvent ||
        deniedRequest.flightRequestSummary.durationSeconds !==
          rejectedDuration ||
        deniedRequest.flightRequestSummary.pilotId !== setup.pilotId ||
        deniedRequest.flightRequestSummary.modelId !== setup.modelId ||
        deniedRequest.flightRequestSummary.airfieldId !== setup.airfieldId ||
        deniedRequest.flightRequestSummary.batteryIds.length !== 0
      ) {
        throw new Error(
          "The current manager revocation did not reject the exact valid draft with HTTP 403.",
        );
      }
      await waitForBrowser(
        cdp,
        `document.querySelector('[role="alert"]')?.innerText.trim()
        === ${JSON.stringify(deniedResponse.apiErrorSummary.message)}
        && document.body.innerText.includes(${JSON.stringify(deniedResponse.apiErrorSummary.message)})`,
        signal,
        "The explicit current authorization failure message was not rendered.",
      );
      await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === `/api/flights/${setup.correctedFlightId}/audit` &&
          event.method === "GET" &&
          event.startedAtSequence > deniedResponse.startedAtSequence,
        signal,
        "The denied correction did not refresh authoritative audit state.",
      );
      const errorText = await browserEvaluate(
        cdp,
        'document.querySelector("[role=alert]")?.innerText.trim() ?? ""',
      );
      const editControlsRemain = await browserEvaluate(
        cdp,
        'Boolean(document.querySelector(".edit-panel button") || document.querySelector("#edit-flight-event"))',
      );
      const deniedDetail = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === `/api/flights/${setup.correctedFlightId}` &&
          event.method === "GET" &&
          event.startedAtSequence > deniedResponse.startedAtSequence &&
          event.flightSummary,
        signal,
        "The denied correction did not retain the authoritative flight detail.",
      );
      if (
        deniedResponse.apiErrorSummary.status !== deniedResponse.status ||
        !deniedResponse.apiErrorSummary.message ||
        errorText !== deniedResponse.apiErrorSummary.message ||
        editControlsRemain ||
        deniedDetail.flightSummary.event !== setup.correctedEvent ||
        deniedDetail.flightSummary.durationSeconds !== setup.correctedDuration
      ) {
        throw new Error(
          "The revocation response did not surface explicitly while removing stale edit permission.",
        );
      }
      const expectedIssue = `403 /api/flights/${setup.correctedFlightId}`;
      const expectedIssueIndex = issues.indexOf(expectedIssue);
      if (expectedIssueIndex < 0)
        throw new Error(
          "The expected public HTTP 403 denial was not recorded.",
        );
      issues.splice(expectedIssueIndex, 1);
      adminRevocation = {
        managerDeleteStatus: managerDelete.status,
        deniedCorrectionStatus: deniedResponse.status,
        serverErrorMessage: deniedResponse.apiErrorSummary.message,
        requestSummary: deniedRequest.flightRequestSummary,
        errorText,
        staleEditControlsRemain: editControlsRemain,
        authoritativeFlight: deniedDetail.flightSummary,
        separateChromeProfile: true,
        pageConsoleAndRequestErrors: [...issues],
      };
    } finally {
      await adminBrowser.cleanup();
    }
    featureEvidence.push({
      name: "flight-correction-revocation",
      ...adminRevocation,
    });
  });

  await scenario("ADMIN", "common flight-log tasks", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await assertShell(cdp, "ADMIN", true, signal);

    await visit(cdp, detailPath("pilots", setup.pilotId), signal);
    await waitHeading(setup.pilotName);
    await clickText(cdp, "Edit details");
    await waitForVisible(
      cdp,
      "#edit-pilot-name",
      "ADMIN pilot profile edit form",
      signal,
    );
    setup.adminPilotRegistration = `ADMIN-${randomBytes(4).toString("hex")}`;
    await setValue(
      cdp,
      "#edit-pilot-registration",
      setup.adminPilotRegistration,
    );
    await capture("admin-pilot-profile-edit-form", setup.pilotName);
    const pilotUpdateStart = browser.apiEventSequence;
    await clickText(cdp, "Save changes", {
      selector: '.edit-panel form button[type="submit"]',
      exact: true,
    });
    const pilotUpdate = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "PUT" &&
        event.pathname === `/api/pilots/${setup.pilotId}` &&
        event.startedAtSequence > pilotUpdateStart,
      signal,
      "The ADMIN pilot profile update did not complete.",
    );
    if (pilotUpdate.status !== 200)
      throw new Error(
        `The ADMIN pilot profile update returned HTTP ${pilotUpdate.status}.`,
      );
    const pilotReloadStart = browser.apiEventSequence;
    await visit(cdp, detailPath("pilots", setup.pilotId), signal);
    const pilotReload = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "GET" &&
        event.pathname === `/api/pilots/${setup.pilotId}` &&
        event.startedAtSequence > pilotReloadStart &&
        event.status === 200,
      signal,
      "The updated ADMIN pilot profile did not reload successfully.",
    );
    if (
      pilotReload.pilotRecord?.registration !== setup.adminPilotRegistration
    ) {
      throw new Error(
        "The reloaded ADMIN pilot profile response did not contain the saved registration.",
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      setup.adminPilotRegistration,
      signal,
      "reloaded ADMIN pilot profile registration",
    );
    await capture("admin-pilot-profile-record", setup.pilotName);
  });

  await scenario("ADMIN", "model create and edit", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await visit(cdp, detailPath("models", setup.modelId), signal);
    await waitHeading(setup.modelName);
    await clickText(cdp, "Edit details");
    await waitForVisible(
      cdp,
      "#edit-model-name",
      "ADMIN model edit form",
      signal,
    );
    await setValue(cdp, "#edit-model-date", "2025-03-01");
    await capture("admin-model-edit-form", setup.modelName);
    const modelUpdateStart = browser.apiEventSequence;
    await clickText(cdp, "Save changes", {
      selector: '.edit-panel form button[type="submit"]',
      exact: true,
    });
    const modelUpdate = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "PUT" &&
        event.pathname === `/api/models/${setup.modelId}` &&
        event.startedAtSequence > modelUpdateStart,
      signal,
      "The ADMIN model update did not complete.",
    );
    if (modelUpdate.status !== 200)
      throw new Error(
        `The ADMIN model update returned HTTP ${modelUpdate.status}.`,
      );
    const modelReloadStart = browser.apiEventSequence;
    await visit(cdp, detailPath("models", setup.modelId), signal);
    const modelReload = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "GET" &&
        event.pathname === `/api/models/${setup.modelId}` &&
        event.startedAtSequence > modelReloadStart &&
        event.status === 200,
      signal,
      "The ADMIN model did not reload successfully after editing.",
    );
    if (modelReload.modelRecord?.buildDate !== "2025-03-01") {
      throw new Error(
        "The reloaded ADMIN model response did not contain the saved build date.",
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      "2025-03-01",
      signal,
      "reloaded ADMIN model build date",
    );
  });

  await scenario("ADMIN", "battery create and charge", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await visit(cdp, detailPath("batteries", setup.flightBatteryId), signal);
    await waitHeading(setup.flightBatteryName);
    await clickText(cdp, "Record charge");
    await waitForVisible(
      cdp,
      "#charge-capacity",
      "ADMIN battery charge form",
      signal,
    );
    await setValue(cdp, "#charge-date", "2026-11-20T08:00");
    setup.adminBatteryChargeCapacity = 1300;
    await setValue(
      cdp,
      "#charge-capacity",
      String(setup.adminBatteryChargeCapacity),
    );
    for (const [cell, voltage, resistance] of [
      [1, "3.700", "8.25"],
      [2, "3.710", "9.25"],
      [3, "3.720", "10.25"],
    ]) {
      await setValue(cdp, `#cell-voltage-${cell}`, voltage);
      await setValue(cdp, `#cell-resistance-${cell}`, resistance);
    }
    setup.adminBatteryCyclesBeforeCharge = await detailCount(cdp, "Lifetime cycles");
    const chargeFormState = await browserEvaluate(
      cdp,
      `(() => ({
      route: location.pathname,
      chargedAt: document.querySelector("#charge-date")?.value ?? null,
      capacity: document.querySelector("#charge-capacity")?.value ?? null,
      voltages: [1, 2, 3].map((cell) => document.querySelector("#cell-voltage-" + cell)?.value ?? null),
    }))()`,
    );
    if (
      chargeFormState.route !== `/batteries/${setup.flightBatteryId}` ||
      chargeFormState.chargedAt !== "2026-11-20T08:00" ||
      chargeFormState.capacity !== String(setup.adminBatteryChargeCapacity) ||
      JSON.stringify(chargeFormState.voltages.map(Number)) !==
        JSON.stringify([3.7, 3.71, 3.72])
    ) {
      throw new Error(
        `The ADMIN battery charge form did not show the expected date, capacity, and cell voltages: ${JSON.stringify(chargeFormState)}.`,
      );
    }
    await assertEnglishNativeControlPreconditions(
      cdp,
      "admin-battery-charge-form",
      { selector: "#charge-date", expectedValue: "2026-11-20T08:00" },
    );
    await capture("admin-battery-charge-form", "Capacity charged (mAh)");
    const chargeStart = browser.apiEventSequence;
    await clickText(cdp, "Save charge");
    const chargeResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        event.pathname === `/api/batteries/${setup.flightBatteryId}/charges` &&
        event.startedAtSequence > chargeStart,
      signal,
      "The ADMIN battery charge request did not complete.",
    );
    if (chargeResponse.status !== 201)
      throw new Error(
        `The ADMIN battery charge returned HTTP ${chargeResponse.status}.`,
      );
    await waitForApiResponses(
      browser,
      chargeStart,
      [`/api/batteries/${setup.flightBatteryId}`],
      signal,
      "The charged ADMIN battery record did not refresh.",
    );
    await visit(cdp, detailPath("batteries", setup.flightBatteryId), signal);
    const chargedBatteryRead = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "GET" &&
        event.pathname === `/api/batteries/${setup.flightBatteryId}` &&
        event.startedAtSequence > chargeStart &&
        event.batteryRecord &&
        event.status === 200,
      signal,
      "The authoritative ADMIN battery detail did not reload after charging.",
    );
    if (
      chargedBatteryRead.batteryRecord.cycles !==
        setup.adminBatteryCyclesBeforeCharge + 1 ||
      (await detailCount(cdp, "Lifetime cycles")) !==
        setup.adminBatteryCyclesBeforeCharge + 1
    ) {
      throw new Error(
        "The saved ADMIN battery charge did not advance the authoritative and rendered cycle count once.",
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".charge-list",
      `${setup.adminBatteryChargeCapacity} mAh added`,
      signal,
      "reloaded ADMIN battery charge entry",
    );
  });

  await scenario("ADMIN", "record a flight", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await visit(cdp, `${FRONTEND_URL}/flights`, signal);
    await waitHeading("Flights");
    await click(cdp, ".page-heading button.button-primary");
    await waitForVisible(
      cdp,
      "#flight-pilot",
      "ADMIN flight creation form",
      signal,
    );
    await selectOption(cdp, "#flight-pilot", setup.pilotName, signal, {
      exact: true,
    });
    await waitForSelector(
      cdp,
      "#flight-model",
      `${setup.modelName} · Ready`,
      signal,
      { pilotName: setup.pilotName, requireUnique: true },
    );
    await selectOption(
      cdp,
      "#flight-model",
      `${setup.modelName} · Ready`,
      signal,
      { exact: true },
    );
    await selectOption(
      cdp,
      "#flight-airfield",
      setup.guideAirfieldName,
      signal,
      { exact: true },
    );
    await selectOption(
      cdp,
      "#flight-batteries",
      setup.flightBatteryName,
      signal,
      { multiple: true },
    );
    setup.adminFlightTakeoff = "2039-01-02T10:05";
    setup.adminFlightEvent = `ADMIN guide flight ${randomBytes(4).toString("hex")}`;
    await setValue(cdp, "#flight-takeoff", setup.adminFlightTakeoff);
    await setValue(cdp, "#flight-duration", "120");
    await setValue(cdp, "#flight-takeoff-landing-count", "3");
    await setValue(cdp, "#flight-event", setup.adminFlightEvent);
    const flightFormState = await browserEvaluate(
      cdp,
      `(() => ({
      route: location.pathname,
      pilot: document.querySelector("#flight-pilot")?.selectedOptions?.[0]?.textContent?.trim() ?? null,
      model: document.querySelector("#flight-model")?.selectedOptions?.[0]?.textContent?.trim() ?? null,
      airfield: document.querySelector("#flight-airfield")?.selectedOptions?.[0]?.textContent?.trim() ?? null,
      takeoff: document.querySelector("#flight-takeoff")?.value ?? null,
      duration: document.querySelector("#flight-duration")?.value ?? null,
      count: document.querySelector("#flight-takeoff-landing-count")?.value ?? null,
      event: document.querySelector("#flight-event")?.value ?? null,
    }))()`,
    );
    if (
      flightFormState.route !== "/flights" ||
      flightFormState.pilot !== setup.pilotName ||
      !flightFormState.model?.includes(setup.modelName) ||
      flightFormState.airfield !== setup.guideAirfieldName ||
      flightFormState.takeoff !== setup.adminFlightTakeoff ||
      flightFormState.duration !== "120" ||
      flightFormState.count !== "3" ||
      flightFormState.event !== setup.adminFlightEvent
    ) {
      throw new Error(
        `The ADMIN flight Add form did not show the expected synthetic values: ${JSON.stringify(flightFormState)}.`,
      );
    }
    await prepareModalCapture(cdp, signal, "admin-flight-create-form", [
      "#flight-pilot",
      "#flight-model",
      "#flight-airfield",
      "#flight-takeoff-landing-count",
      "#flight-event",
      'form.modal-body button[type="submit"]',
    ]);
    await assertEnglishNativeControlPreconditions(
      cdp,
      "admin-flight-create-form",
      { selector: "#flight-takeoff", expectedValue: setup.adminFlightTakeoff },
    );
    await capture("admin-flight-create-form", setup.adminFlightEvent);
    const flightCreateStart = browser.apiEventSequence;
    await clickText(cdp, "Save flight", {
      selector: 'form.modal-body button[type="submit"]',
      exact: true,
    });
    const flightCreate = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        event.pathname === "/api/flights" &&
        event.startedAtSequence > flightCreateStart &&
        event.createdFlightSummary,
      signal,
      "The ADMIN flight create request did not complete.",
    );
    if (
      flightCreate.status !== 201 ||
      flightCreate.createdFlightSummary?.event !== setup.adminFlightEvent ||
      flightCreate.createdFlightSummary.takeoffLandingCount !== 3 ||
      flightCreate.createdFlightSummary.modelId !== setup.modelId ||
      flightCreate.createdFlightSummary.pilotId !== setup.pilotId ||
      flightCreate.createdFlightSummary.airfieldId !== setup.guideAirfieldId
    ) {
      throw new Error(
        "The ADMIN flight create response did not preserve the synthetic model, event, and takeoff/landing count.",
      );
    }
    await waitForApiResponses(
      browser,
      flightCreateStart,
      ["/api/flights"],
      signal,
      "The ADMIN flight register did not refresh after creation.",
    );
    setup.adminFlightId = flightCreate.createdFlightSummary.id;
    const flightReloadStart = browser.apiEventSequence;
    await visit(cdp, `${FRONTEND_URL}/flights/${setup.adminFlightId}`, signal);
    const flightReload = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "GET" &&
        event.pathname === `/api/flights/${setup.adminFlightId}` &&
        event.startedAtSequence > flightReloadStart &&
        event.flightSummary &&
        event.status === 200,
      signal,
      "The saved ADMIN flight did not reload authoritatively.",
    );
    const expectedTakeoffAt = await browserEvaluate(
      cdp,
      `new Date(${JSON.stringify(setup.adminFlightTakeoff)}).toISOString()`,
    );
    if (
      flightReload.flightSummary.event !== setup.adminFlightEvent ||
      flightReload.flightSummary.takeoffLandingCount !== 3 ||
      flightReload.flightSummary.modelId !== setup.modelId ||
      flightReload.flightSummary.pilotId !== setup.pilotId ||
      flightReload.flightSummary.airfieldId !== setup.guideAirfieldId ||
      new Date(flightReload.flightSummary.takeoffAt).valueOf() !==
        new Date(expectedTakeoffAt).valueOf()
    ) {
      throw new Error(
        "The reloaded ADMIN flight did not preserve its event, model, route, time, and takeoff/landing count.",
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      setup.adminFlightEvent,
      signal,
      "reloaded ADMIN flight event",
    );

    setup.adminOverlapBlockerTakeoff = "2039-01-02T13:00";
    setup.adminOverlapBlockerEvent = `ADMIN guide overlap blocker ${randomBytes(4).toString("hex")}`;
    await visit(cdp, `${FRONTEND_URL}/flights`, signal);
    await click(cdp, ".page-heading button.button-primary");
    await waitForVisible(
      cdp,
      "#flight-pilot",
      "ADMIN same-model overlap blocker form",
      signal,
    );
    await selectOption(cdp, "#flight-pilot", setup.pilotName, signal, {
      exact: true,
    });
    await selectOption(
      cdp,
      "#flight-model",
      `${setup.modelName} · Ready`,
      signal,
      { exact: true, pilotName: setup.pilotName },
    );
    await selectOption(
      cdp,
      "#flight-airfield",
      setup.guideAirfieldName,
      signal,
      { exact: true },
    );
    await setValue(cdp, "#flight-takeoff", setup.adminOverlapBlockerTakeoff);
    await setValue(cdp, "#flight-duration", "120");
    await setValue(cdp, "#flight-takeoff-landing-count", "4");
    await setValue(cdp, "#flight-event", setup.adminOverlapBlockerEvent);
    const blockerStart = browser.apiEventSequence;
    await clickText(cdp, "Save flight", {
      selector: 'form.modal-body button[type="submit"]',
      exact: true,
    });
    const blockerResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        event.pathname === "/api/flights" &&
        event.startedAtSequence > blockerStart &&
        event.createdFlightSummary,
      signal,
      "The ADMIN synthetic overlap blocker did not complete through the flight form.",
    );
    if (
      blockerResponse.status !== 201 ||
      blockerResponse.createdFlightSummary.modelId !== setup.modelId ||
      blockerResponse.createdFlightSummary.event !==
        setup.adminOverlapBlockerEvent
    ) {
      throw new Error(
        "The ADMIN UI-created overlap blocker did not save for the expected model and event.",
      );
    }
    setup.adminOverlapBlockerId = blockerResponse.createdFlightSummary.id;
    await waitForApiResponses(
      browser,
      blockerStart,
      ["/api/flights"],
      signal,
      "The ADMIN flight register did not refresh after creating the overlap blocker.",
    );
  });

  await scenario("ADMIN", "record maintenance and comments", async () => {
    await signIn(cdp, FRONTEND_URL, setup.guideAdmin, signal);
    await visit(cdp, detailPath("models", setup.modelId), signal);
    await waitHeading(setup.modelName);
    await clickText(cdp, "Add entry");
    await waitForVisible(
      cdp,
      "#maintenance-date",
      "ADMIN maintenance form",
      signal,
    );
    setup.adminMaintenanceDate = "2026-11-20";
    await setValue(cdp, "#maintenance-date", setup.adminMaintenanceDate);
    const maintenanceFormState = await browserEvaluate(
      cdp,
      `(() => ({
      route: location.pathname,
      date: document.querySelector("#maintenance-date")?.value ?? null,
      testEntry: document.querySelector(".maintenance-form input[type=checkbox]")?.checked ?? null,
    }))()`,
    );
    if (
      maintenanceFormState.route !== `/models/${setup.modelId}` ||
      maintenanceFormState.date !== setup.adminMaintenanceDate
    ) {
      throw new Error(
        `The ADMIN maintenance form did not show the expected service date: ${JSON.stringify(maintenanceFormState)}.`,
      );
    }
    await capture("admin-maintenance-form", "Service date");
    const maintenanceStart = browser.apiEventSequence;
    await clickText(cdp, "Record maintenance");
    const maintenanceResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        event.pathname === `/api/models/${setup.modelId}/maintenance` &&
        event.startedAtSequence > maintenanceStart,
      signal,
      "The ADMIN maintenance request did not complete.",
    );
    if (maintenanceResponse.status !== 201) {
      throw new Error(
        `The ADMIN maintenance request returned HTTP ${maintenanceResponse.status}.`,
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".maintenance-list",
      "Service record",
      signal,
      "saved ADMIN maintenance entry",
    );
    await waitForVisible(
      cdp,
      "#comment-text",
      "ADMIN model comment form",
      signal,
    );
    setup.adminModelComment = `ADMIN guide comment ${setup.pilotName.split(" ").at(-1)}`;
    await setValue(cdp, "#comment-text", setup.adminModelComment);
    await capture("admin-comment-form", "Add comment");
    const commentStart = browser.apiEventSequence;
    await clickText(cdp, "Add comment");
    const commentResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        event.pathname === `/api/models/${setup.modelId}/comments` &&
        event.startedAtSequence > commentStart,
      signal,
      "The ADMIN model comment request did not complete.",
    );
    if (commentResponse.status !== 201)
      throw new Error(
        `The ADMIN model comment returned HTTP ${commentResponse.status}.`,
      );
    const modelHistoryReloadStart = browser.apiEventSequence;
    await visit(cdp, detailPath("models", setup.modelId), signal);
    await waitForApiResponses(
      browser,
      modelHistoryReloadStart,
      [
        `/api/models/${setup.modelId}`,
        `/api/models/${setup.modelId}/maintenance`,
        `/api/models/${setup.modelId}/comments`,
      ],
      signal,
      "The ADMIN model maintenance, comment, and record did not reload.",
    );
    await waitForElementTextIncludes(
      cdp,
      ".maintenance-list",
      "Service record",
      signal,
      "reloaded ADMIN maintenance entry",
    );
    await waitForElementTextIncludes(
      cdp,
      ".activity-list",
      setup.adminModelComment,
      signal,
      "reloaded ADMIN model comment",
    );
    await capture("admin-maintenance-record", setup.adminModelComment);
  });

  await scenario("ADMIN", "resource-detail-dialogs", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await visit(cdp, `${FRONTEND_URL}/models/${setup.modelId}`, signal);
    await waitHeading(setup.modelName);
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      setup.pilotName,
      signal,
      "the synthetic model's original pilot association summary",
    );
    const originalAssociationSummary = await browserEvaluate(
      cdp,
      'document.querySelector(".detail-grid")?.innerText.trim() ?? ""',
    );
    const detailMeasurements = [];
    for (const viewport of [
      { name: "desktop", width: 1280, height: 900 },
      { name: "narrow", width: 390, height: 844 },
      { name: "short", width: 640, height: 360 },
    ]) {
      await setBrowserViewport(cdp, viewport.width, viewport.height, signal);
      await clickWithBrowserInput(
        cdp,
        'button[aria-label="Edit pilot associations"]',
        signal,
      );
      await waitForVisible(
        cdp,
        ".association-options input[type=checkbox]",
        "model pilot association checkbox",
        signal,
      );
      await waitForBrowser(
        cdp,
        '!document.querySelector(".modal-panel [role=status]") && !document.querySelector(".association-loading")',
        signal,
        "The model association options did not finish loading.",
      );
      const associationMetrics = await checkDialogContent({
        dialogSelector: ".modal-panel",
        titleSelector: "#association-title",
        closeSelector: 'button[aria-label="Close association editor"]',
        firstSelector: ".association-options label:first-of-type input",
        controlsSelector: ".modal-body input,.modal-body button",
        label: `model associations ${viewport.name}`,
      });
      let stagedCancellation = null;
      if (viewport.name === "short") {
        const lastCheckbox = await browserEvaluate(
          cdp,
          `(() => {
            const checkboxes = [...document.querySelectorAll(".association-options input[type=checkbox]")];
            const matches = checkboxes.filter((candidate) => candidate.closest("label")?.innerText.trim() === ${JSON.stringify(setup.pilotName)});
            const checkbox = matches[0];
            if (matches.length !== 1 || !checkbox.checked || checkboxes.filter((item) => item.checked).length !== 1
                || document.querySelector(".modal-panel .form-actions .button-primary")?.disabled) return null;
            checkbox.setAttribute("data-bug-t10-focus", "association-last-checkbox");
            return { selector: '[data-bug-t10-focus="association-last-checkbox"]', checked: checkbox.checked, label: checkbox.closest("label")?.innerText.trim() ?? "" };
          })()`,
        );
        if (!lastCheckbox) throw new Error("Expected exactly the original pilot selected and Save enabled.");
        const cancelStart = browser.apiEventSequence;
        await clickWithBrowserInput(cdp, lastCheckbox.selector, signal);
        await waitForBrowser(cdp, 'document.querySelector(".modal-panel .form-actions .button-primary")?.disabled === true',
          signal, "Unchecking the sole associated pilot did not disable Save.");
        const staged = await browserEvaluate(
          cdp,
          `document.querySelector(${JSON.stringify(lastCheckbox.selector)})?.checked ?? null`,
        );
        if (staged === null || staged === lastCheckbox.checked) {
          throw new Error(
            `Space did not stage a distinguishable model pilot association edit: ${JSON.stringify({
              label: lastCheckbox.label,
              before: lastCheckbox.checked,
              after: staged,
            })}.`,
          );
        }
        const cancelTarget = associationMetrics.fieldAndActionTargets.find(
          (target) => target.tag === "BUTTON" && target.text === "Cancel",
        );
        if (!cancelTarget) throw new Error("The association dialog did not expose Cancel.");
        await tabToDialogTarget(cancelTarget.selector, "association Cancel");
        await pressBrowserKey(cdp, "Enter", 13);
        await waitForBrowser(
          cdp,
          '!document.querySelector("#association-title")',
          signal,
          "Keyboard Cancel did not dismiss the model association dialog.",
        );
        await assertNoMutationSince(cancelStart, "staged association Cancel");
        const focusReturned = await browserEvaluate(
          cdp,
          'document.activeElement === document.querySelector(\'button[aria-label="Edit pilot associations"]\')',
        );
        if (!focusReturned) throw new Error("Association Cancel did not restore focus to its invoker.");
        const currentAssociationSummary = await browserEvaluate(
          cdp,
          'document.querySelector(".detail-grid")?.innerText.trim() ?? ""',
        );
        if (currentAssociationSummary !== originalAssociationSummary
            || !currentAssociationSummary.includes(setup.pilotName)) {
          throw new Error(
            `The model's pilot association summary changed or disappeared after Cancel: ${JSON.stringify({
              before: originalAssociationSummary,
              after: currentAssociationSummary,
            })}.`,
          );
        }
        await clickWithBrowserInput(cdp, 'button[aria-label="Edit pilot associations"]', signal);
        await waitForBrowser(cdp, `(() => {
          const boxes = [...document.querySelectorAll(".association-options input[type=checkbox]")];
          const selected = boxes.filter((box) => box.checked);
          return selected.length === 1 && selected[0].closest("label")?.innerText.trim() === ${JSON.stringify(setup.pilotName)}
            && !document.querySelector(".modal-panel .form-actions .button-primary")?.disabled;
        })()`, signal, "Reopened associations did not restore the original sole selection.");
        await clickWithBrowserInput(cdp, 'button[aria-label="Close association editor"]', signal);
        await waitForBrowser(cdp, '!document.querySelector("#association-title")', signal, "Reopened association editor did not close.");
        await assertNoMutationSince(cancelStart, "staged association edit, Cancel and reopen");
        stagedCancellation = {
          inputSequence: ["click original pilot", "Tab to Cancel", "Enter", "reopen"],
          stagedCheckbox: lastCheckbox.label,
          beforeChecked: lastCheckbox.checked,
          stagedChecked: staged,
          saveDisabledAfterStaging: true,
          originalSelectionRestoredOnReopen: true,
          noAssociationMutation: true,
          focusReturnedToInvoker: true,
          associationSummary: currentAssociationSummary,
        };
      } else {
        await clickWithBrowserInput(
          cdp,
          'button[aria-label="Close association editor"]',
          signal,
        );
        await waitForBrowser(
          cdp,
          '!document.querySelector("#association-title")',
          signal,
          `Close did not dismiss model associations at ${viewport.name}.`,
        );
      }
      detailMeasurements.push({
        dialog: "model pilot associations",
        viewport,
        measurements: associationMetrics,
        stagedCancellation,
      });

      const maintenanceEntryState = await browserEvaluate(
        cdp,
        `(() => {
          const entries = [...document.querySelectorAll(".maintenance-entry")];
          const selected = entries.find((entry) => [...entry.querySelectorAll("button")]
            .some((button) => button.innerText.trim() === "Correct"));
          if (!selected) return null;
          const button = [...selected.querySelectorAll("button")]
            .find((candidate) => candidate.innerText.trim() === "Correct");
          button.setAttribute("data-bug-t10-correction-trigger", "selected");
          return { date: selected.querySelector(".maintenance-row strong")?.innerText.trim() ?? "", text: selected.innerText.trim() };
        })()`,
      );
      if (!maintenanceEntryState) {
        throw new Error("No synthetic maintenance correction entry was available on the model detail.");
      }
      await clickWithBrowserInput(
        cdp,
        'button[data-bug-t10-correction-trigger="selected"]',
        signal,
      );
      await waitForVisible(cdp, "#correct-date", "maintenance correction dialog", signal);
      const correctionMetrics = await checkDialogContent({
        dialogSelector: ".modal-panel",
        titleSelector: "#correction-title",
        closeSelector: 'button[aria-label="Close"]',
        firstSelector: "#correct-date",
        controlsSelector: ".modal-body input,.modal-body button",
        label: `maintenance correction ${viewport.name}`,
      });
      const correctionSequence = browser.apiEventSequence;
      await clickWithBrowserInput(
        cdp,
        viewport.name === "narrow"
          ? ".modal-panel .form-actions button.button-secondary"
          : 'button[aria-label="Close"]',
        signal,
      );
      await waitForBrowser(
        cdp,
        '!document.querySelector("#correction-title")',
        signal,
        `Correction Cancel/Close did not dismiss at ${viewport.name}.`,
      );
      await assertNoMutationSince(correctionSequence, `maintenance correction dismissal at ${viewport.name}`);
      const unchangedMaintenanceDate = await browserEvaluate(
        cdp,
        `(() => [...document.querySelectorAll(".maintenance-entry")]
          .map((entry) => entry.querySelector(".maintenance-row strong")?.innerText.trim() ?? "")
          .includes(${JSON.stringify(maintenanceEntryState.date)}))()`,
      );
      if (!unchangedMaintenanceDate) {
        throw new Error(`Maintenance correction dismissal changed the ${viewport.name} synthetic record.`);
      }
      detailMeasurements.push({
        dialog: "maintenance correction",
        viewport,
        maintenanceDate: maintenanceEntryState.date,
        dismissal: viewport.name === "narrow" ? "keyboard-independent Cancel control" : "Close control",
        measurements: correctionMetrics,
        noCorrectionMutation: true,
        originalEntryUnchanged: true,
      });
    }
    resourceDialogEvidence.detailDialogs = detailMeasurements;
    await setBrowserViewport(cdp, 1280, 900, signal);
  });

  await scenario("ADMIN", "correct a flight and handle overlap", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    const overlapTargetReadStart = browser.apiEventSequence;
    await visit(cdp, `${FRONTEND_URL}/flights/${setup.adminFlightId}`, signal);
    await waitHeading("Flight");
    const overlapTarget = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "GET" &&
        event.pathname === `/api/flights/${setup.adminFlightId}` &&
        event.startedAtSequence > overlapTargetReadStart &&
        event.flightRecord &&
        event.status === 200,
      signal,
      "The ADMIN-created guide flight did not load for correction.",
    );
    if (
      overlapTarget.flightRecord.modelId !== setup.modelId ||
      overlapTarget.flightRecord.event !== setup.adminFlightEvent
    ) {
      throw new Error(
        "The ADMIN correction target was not the expected UI-created guide flight.",
      );
    }
    await clickText(cdp, "Edit details");
    await waitForVisible(
      cdp,
      "#edit-flight-event",
      "ADMIN flight correction form",
      signal,
    );
    setup.adminCorrectedFlightEvent = `ADMIN corrected flight ${setup.pilotName.split(" ").at(-1)}`;
    await setValue(
      cdp,
      "#edit-flight-takeoff",
      setup.adminOverlapBlockerTakeoff,
    );
    await setValue(cdp, "#edit-flight-duration", "120");
    await setValue(cdp, "#edit-flight-takeoff-landing-count", "5");
    await setValue(cdp, "#edit-flight-event", setup.adminCorrectedFlightEvent);
    const overlapCorrectionStart = browser.apiEventSequence;
    await clickText(cdp, "Save changes", {
      selector: '.edit-panel form button[type="submit"]',
      exact: true,
    });
    const overlapCorrection = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "PUT" &&
        event.pathname === `/api/flights/${setup.adminFlightId}` &&
        event.startedAtSequence > overlapCorrectionStart,
      signal,
      "The ADMIN overlapping correction response was not observed.",
    );
    if (overlapCorrection.status !== 409) {
      throw new Error(
        `The ADMIN overlapping correction returned HTTP ${overlapCorrection.status}, not 409.`,
      );
    }
    const overlapIssue = issues.indexOf(
      `409 /api/flights/${setup.adminFlightId}`,
    );
    if (overlapIssue < 0)
      throw new Error(
        "The ADMIN overlapping correction conflict was not recorded.",
      );
    issues.splice(overlapIssue, 1);
    await waitForVisible(
      cdp,
      '.edit-panel [role="alert"]',
      "ADMIN overlap conflict explanation",
      signal,
    );
    const retainedCorrection = await browserEvaluate(
      cdp,
      `(() => ({
      alert: document.querySelector('.edit-panel [role="alert"]')?.innerText.trim() ?? '',
      event: document.querySelector('#edit-flight-event')?.value ?? null,
      takeoff: document.querySelector('#edit-flight-takeoff')?.value ?? null,
      count: document.querySelector('#edit-flight-takeoff-landing-count')?.value ?? null,
    }))()`,
    );
    if (
      !retainedCorrection.alert.includes("already flying") ||
      retainedCorrection.event !== setup.adminCorrectedFlightEvent ||
      retainedCorrection.takeoff !== setup.adminOverlapBlockerTakeoff ||
      retainedCorrection.count !== "5"
    ) {
      throw new Error(
        "The ADMIN correction did not retain the overlapping draft and explain the conflict.",
      );
    }
    await clickText(cdp, "Cancel", {
      selector: '.edit-panel form button[type="button"]',
      exact: true,
    });
    await waitForBrowser(
      cdp,
      '!document.querySelector(".edit-panel form")',
      signal,
      "The ADMIN correction editor did not close after cancelling the rejected draft.",
    );
    await clickText(cdp, "Edit details");
    await waitForVisible(
      cdp,
      "#edit-flight-event",
      "ADMIN flight correction form after conflict recovery",
      signal,
    );
    await setValue(cdp, "#edit-flight-takeoff", "2039-01-02T13:02");
    await setValue(cdp, "#edit-flight-duration", "120");
    await setValue(cdp, "#edit-flight-takeoff-landing-count", "5");
    await setValue(cdp, "#edit-flight-event", setup.adminCorrectedFlightEvent);
    const correctionFormState = await browserEvaluate(
      cdp,
      `(() => ({
      route: location.pathname,
      event: document.querySelector("#edit-flight-event")?.value ?? null,
      takeoff: document.querySelector("#edit-flight-takeoff")?.value ?? null,
      duration: document.querySelector("#edit-flight-duration")?.value ?? null,
      count: document.querySelector("#edit-flight-takeoff-landing-count")?.value ?? null,
      alert: document.querySelector(".edit-panel [role=alert]")?.innerText.trim() ?? null,
    }))()`,
    );
    if (
      correctionFormState.route !== `/flights/${setup.adminFlightId}` ||
      correctionFormState.event !== setup.adminCorrectedFlightEvent ||
      correctionFormState.takeoff !== "2039-01-02T13:02" ||
      correctionFormState.duration !== "120" ||
      correctionFormState.count !== "5" ||
      correctionFormState.alert
    ) {
      throw new Error(
        `The ADMIN correction form did not show the expected synthetic draft: ${JSON.stringify(correctionFormState)}.`,
      );
    }
    await capture("admin-flight-correction-form", "Incident / event");
    const correctionStart = browser.apiEventSequence;
    await clickText(cdp, "Save changes", {
      selector: '.edit-panel form button[type="submit"]',
      exact: true,
    });
    const correctionResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "PUT" &&
        event.pathname === `/api/flights/${setup.adminFlightId}` &&
        event.startedAtSequence > correctionStart,
      signal,
      "The ADMIN endpoint-adjacent correction did not complete.",
    );
    if (correctionResponse.status !== 200) {
      throw new Error(
        `The ADMIN endpoint-adjacent correction returned HTTP ${correctionResponse.status}.`,
      );
    }
    const correctionReloadStart = browser.apiEventSequence;
    await visit(cdp, `${FRONTEND_URL}/flights/${setup.adminFlightId}`, signal);
    const correctedFlightRead = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "GET" &&
        event.pathname === `/api/flights/${setup.adminFlightId}` &&
        event.startedAtSequence > correctionReloadStart &&
        event.flightRecord &&
        event.status === 200,
      signal,
      "The corrected ADMIN flight did not reload authoritatively.",
    );
    if (
      correctedFlightRead.flightRecord.event !==
        setup.adminCorrectedFlightEvent ||
      correctedFlightRead.flightRecord.takeoffLandingCount !== 5 ||
      correctedFlightRead.flightRecord.modelId !== setup.modelId
    ) {
      throw new Error(
        "The reloaded ADMIN flight did not retain its corrected event, shared count, or model.",
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      setup.adminCorrectedFlightEvent,
      signal,
      "reloaded ADMIN correction event",
    );
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      "5 each",
      signal,
      "reloaded shared takeoff-and-landing count",
    );
    await capture("admin-flight-record", setup.adminCorrectedFlightEvent);
  });

  await scenario("ADMIN", "change model status", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await visit(cdp, detailPath("models", setup.modelId), signal);
    await waitHeading(setup.modelName);
    const statusChangeStart = browser.apiEventSequence;
    await selectOption(
      cdp,
      "#model-status-quick",
      "Maintenance Needed",
      signal,
      { exact: true },
    );
    const statusChange = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "PATCH" &&
        event.pathname === `/api/models/${setup.modelId}/status` &&
        event.startedAtSequence > statusChangeStart,
      signal,
      "The ADMIN model status change did not complete.",
    );
    if (statusChange.status !== 200)
      throw new Error(
        `The ADMIN model status change returned HTTP ${statusChange.status}.`,
      );
    const statusReloadStart = browser.apiEventSequence;
    await visit(cdp, detailPath("models", setup.modelId), signal);
    const statusReload = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "GET" &&
        event.pathname === `/api/models/${setup.modelId}` &&
        event.startedAtSequence > statusReloadStart &&
        event.modelRecord &&
        event.status === 200,
      signal,
      "The ADMIN model status did not reload.",
    );
    if (statusReload.modelRecord.status !== "MAINTENANCE_NEEDED") {
      throw new Error(
        "The reloaded ADMIN model status did not match the saved selection.",
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".detail-heading .status-chip",
      "Maintenance Needed",
      signal,
      "reloaded ADMIN model status",
    );
    await capture("admin-model-record", "Maintenance Needed");
  });

  await scenario("ADMIN", "retire a charged battery", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    const retirementStart = browser.apiEventSequence;
    await visit(cdp, detailPath("batteries", setup.flightBatteryId), signal);
    await waitHeading(setup.flightBatteryName);
    await clickAndAcceptDialog(cdp, "Retire");
    const retirement = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "POST" &&
        event.pathname === `/api/batteries/${setup.flightBatteryId}/retire` &&
        event.startedAtSequence > retirementStart,
      signal,
      "The ADMIN battery retirement did not complete.",
    );
    if (retirement.status !== 204)
      throw new Error(
        `The ADMIN battery retirement returned HTTP ${retirement.status}.`,
      );
    const retiredReloadStart = browser.apiEventSequence;
    await visit(cdp, detailPath("batteries", setup.flightBatteryId), signal);
    const retiredRead = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.method === "GET" &&
        event.pathname === `/api/batteries/${setup.flightBatteryId}` &&
        event.startedAtSequence > retiredReloadStart &&
        event.batteryRecord &&
        event.status === 200,
      signal,
      "The retired ADMIN battery did not reload authoritatively.",
    );
    if (
      retiredRead.batteryRecord.status !== "RETIRED" ||
      retiredRead.batteryRecord.cycles !==
        setup.adminBatteryCyclesBeforeCharge + 1
    ) {
      throw new Error(
        "The reloaded ADMIN battery did not preserve its retired state and successful charge count.",
      );
    }
    await waitForElementTextIncludes(
      cdp,
      ".charge-list",
      `${setup.adminBatteryChargeCapacity} mAh added`,
      signal,
      "retained ADMIN battery charge history after retirement",
    );
    try {
      await setBrowserViewport(cdp, 1280, 1400, signal);
      await browserEvaluate(cdp, "window.scrollTo(0, 0)");
      await capture("admin-battery-record", "Retired");
    } finally {
      await setBrowserViewport(cdp, 1280, 900, signal);
    }
  });

  await scenario("ADMIN", "preview JSON Merge and Replace", async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    const backupCapture = setup.syntheticBackupCapture;
    const backupFileBytes = checkAdminBackupPreviewFixture(backupCapture);
    const previewDirectory = await mkdtemp(
      path.join(os.tmpdir(), "flightlog-admin-guide-json-"),
    );
    try {
      const backupPath = path.join(
        previewDirectory,
        "synthetic-admin-guide-backup.json",
      );
      await writeFile(backupPath, backupFileBytes, { flag: "wx" });
      checkAdminBackupPreviewFixture(backupCapture, await readFile(backupPath));
      await visit(cdp, `${FRONTEND_URL}/data-transfer`, signal);
      await waitHeading("Data transfer");
      await setBrowserFile(cdp, "#backup-file", backupPath);
      const mergePreviewStart = browser.apiEventSequence;
      await clickText(cdp, "Preview merge", {
        selector: ".backup-import button.button-primary",
        exact: true,
      });
      const mergePreview = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.method === "POST" &&
          event.pathname === "/api/data-transfers/backup/preview" &&
          event.startedAtSequence > mergePreviewStart,
        signal,
        "The ADMIN JSON Merge preview did not complete.",
      );
      if (mergePreview.status !== 200)
        throw new Error(
          `The ADMIN JSON Merge preview returned HTTP ${mergePreview.status}.`,
        );
      await waitForBrowser(
        cdp,
        'document.querySelector(".preview-result")?.innerText.includes("Validated merge preview")',
        signal,
        "The ADMIN JSON Merge preview result was not rendered.",
      );
      await capture("admin-json-merge-preview", "Validated merge preview");
      if (
        apiEvents.some(
          (event) =>
            event.type === "request" &&
            event.sequence > mergePreviewStart &&
            event.method === "POST" &&
            event.pathname === "/api/data-transfers/backup/import",
        )
      ) {
        throw new Error(
          "The ADMIN Merge preview unexpectedly committed an import.",
        );
      }
      await clickText(cdp, "Cancel", {
        selector: ".preview-result button.button-secondary",
        exact: true,
      });
      await waitForBrowser(
        cdp,
        '!document.querySelector(".preview-result")',
        signal,
        "The ADMIN JSON Merge preview did not close on Cancel.",
      );

      await selectOption(
        cdp,
        "#backup-mode",
        "Replace all application data",
        signal,
        { exact: true },
      );
      await waitForVisible(
        cdp,
        '.backup-import [role="note"]',
        "ADMIN destructive Replace warning",
        signal,
      );
      const replacePreviewStart = browser.apiEventSequence;
      await clickText(cdp, "Preview replace", {
        selector: ".backup-import button.button-primary",
        exact: true,
      });
      const replacePreview = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.method === "POST" &&
          event.pathname === "/api/data-transfers/backup/preview" &&
          event.startedAtSequence > replacePreviewStart,
        signal,
        "The ADMIN JSON Replace preview did not complete.",
      );
      if (replacePreview.status !== 200) {
        throw new Error(
          `The ADMIN JSON Replace preview returned HTTP ${replacePreview.status}.`,
        );
      }
      await waitForBrowser(
        cdp,
        'document.querySelector(".preview-result")?.innerText.includes("Validated replace preview")',
        signal,
        "The ADMIN JSON Replace preview result was not rendered.",
      );
      if (
        await browserEvaluate(
          cdp,
          'document.querySelector(".preview-result button.button-primary")?.disabled !== true',
        )
      ) {
        throw new Error(
          "The ADMIN JSON Replace preview did not keep commit disabled before separate confirmation.",
        );
      }
      await capture("admin-json-replace-preview", "Validated replace preview");
      if (
        apiEvents.some(
          (event) =>
            event.type === "request" &&
            event.sequence > replacePreviewStart &&
            event.method === "POST" &&
            event.pathname === "/api/data-transfers/backup/import",
        )
      ) {
        throw new Error(
          "The ADMIN Replace preview unexpectedly committed an import.",
        );
      }
      await clickText(cdp, "Cancel", {
        selector: ".preview-result button.button-secondary",
        exact: true,
      });
      await waitForBrowser(
        cdp,
        '!document.querySelector(".preview-result")',
        signal,
        "The ADMIN JSON Replace preview did not close on Cancel.",
      );
    } finally {
      await rm(previewDirectory, { recursive: true, force: true });
    }
  });

  await scenario("ADMIN", "backup-replace-ui", async () => {
    const fixtureDirectory = await mkdtemp(
      path.join(os.tmpdir(), "flightlog-backup-replace-"),
    );
    try {
      await signIn(cdp, FRONTEND_URL, setup.admin, signal);
      const currentToken = await browserEvaluate(
        cdp,
        `(() => {
        try { return JSON.parse(localStorage.getItem("flightlog.session") ?? "null")?.token ?? null; }
        catch { return null; }
      })()`,
      );
      if (typeof currentToken !== "string" || currentToken.length === 0) {
        throw new Error(
          "The synthetic ADMIN session was unavailable before replacement.",
        );
      }

      await visit(cdp, `${FRONTEND_URL}/users`, signal);
      await waitHeading("Users & access");
      await findManagerAssignmentAcrossPages(browser, setup.pilotName, signal);
      const currentManagerCount = await browserEvaluate(
        cdp,
        `(() => {
        const rows = [...document.querySelectorAll(".assignment-row")]
          .filter((element) => element.querySelector(".assignment-pilot strong")?.innerText.trim()
            === ${JSON.stringify(setup.pilotName)});
        if (rows.length !== 1) return { rowCount: rows.length, managerCount: 0 };
        const managers = [...rows[0].querySelectorAll(".assigned-managers .manager-tag")]
          .filter((tag) => tag.childNodes[0]?.textContent?.trim() === ${JSON.stringify(setup.pilot.username)});
        return { rowCount: rows.length, managerCount: managers.length };
      })()`,
      );
      if (
        currentManagerCount.rowCount !== 1 ||
        currentManagerCount.managerCount > 1
      ) {
        throw new Error(
          "The ADMIN view did not identify one exact existing manager assignment row.",
        );
      }
      if (currentManagerCount.managerCount === 0) {
        const managerSelector = `select[aria-label="Select manager for ${setup.pilotName}"]`;
        await selectOption(cdp, managerSelector, setup.pilot.username, signal, {
          exact: true,
        });
        const managerAssignmentSequence = browser.apiEventSequence;
        await click(
          cdp,
          `button[aria-label="Assign manager to ${setup.pilotName}"]`,
        );
        await waitForBrowser(
          cdp,
          `(() => {
          const row = [...document.querySelectorAll(".assignment-row")]
            .find((element) => element.querySelector(".assignment-pilot strong")?.innerText.trim()
              === ${JSON.stringify(setup.pilotName)});
          return Boolean(row?.innerText.includes(${JSON.stringify(setup.pilot.username)}));
        })()`,
          signal,
          "The replacement source manager assignment did not refresh in the ADMIN UI.",
        );
        const managerAssignment = await waitForApiEvent(
          browser,
          (event) =>
            event.type === "response" &&
            event.method === "POST" &&
            event.pathname === `/api/pilots/${setup.pilotId}/managers` &&
            event.startedAtSequence > managerAssignmentSequence,
          signal,
          "The replacement source manager assignment request did not complete.",
        );
        if (managerAssignment.status !== 200) {
          throw new Error(
            `The replacement source manager assignment returned HTTP ${managerAssignment.status}.`,
          );
        }
        const managerSummaryDeadline = Date.now() + 15_000;
        while (
          Date.now() < managerSummaryDeadline &&
          !managerAssignment.pilotDetailSummary &&
          !managerAssignment.pilotDetailSummaryUnavailable
        ) {
          await delay(50, signal);
        }
        setup.sourceManagerAssignment =
          managerAssignment.pilotDetailSummary ?? null;
        if (!setup.sourceManagerAssignment) {
          throw new Error(
            `The UI manager assignment response body was unavailable (HTTP ${managerAssignment.status}).`,
          );
        }
        if (
          !setup.sourceManagerAssignment.managerIds?.includes(setup.pilotUserId)
        ) {
          throw new Error(
            `The UI manager assignment response did not contain the selected synthetic user: ${JSON.stringify(
              setup.sourceManagerAssignment,
            )}.`,
          );
        }
      }

      await visit(cdp, `${FRONTEND_URL}/data-transfer`, signal);
      await waitHeading("Data transfer");
      const downloadIndex = browser.downloads.length;
      const downloadSequence = browser.apiEventSequence;
      await click(cdp, ".backup-warning button.button-primary");
      const downloadResponse = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/data-transfers/backup" &&
          event.method === "GET" &&
          event.startedAtSequence > downloadSequence,
        signal,
        "The source snapshot download for synthetic Replace did not complete.",
      );
      if (downloadResponse.status !== 200)
        throw new Error(
          "The source snapshot download did not return HTTP 200.",
        );
      const sourceDownload = await waitForCompletedDownload(
        browser,
        downloadIndex,
        signal,
      );
      const source = JSON.parse(sourceDownload.bytes.toString("utf8"));
      const sourceCollections = assertBackupPayload(
        sourceDownload.bytes,
        setup,
      );
      if (
        !source.users.some(
          (user) =>
            user.username === setup.admin.username && user.role === "ADMIN",
        )
      ) {
        throw new Error(
          "The downloaded replacement snapshot lacked the synthetic ADMIN account.",
        );
      }
      const sourcePath = path.join(fixtureDirectory, "complete-source.json");
      await writeFile(sourcePath, sourceDownload.bytes, { flag: "wx" });

      const destinationOnlyName = `Feature-T14 destination-only ${randomBytes(4).toString("hex")}`;
      await authenticatedRequest("/api/airfields", {
        token: currentToken,
        method: "POST",
        body: { name: destinationOnlyName, latitude: 46.12, longitude: 8.31 },
      });
      await setBrowserFile(cdp, "#backup-file", sourcePath);
      await selectOption(
        cdp,
        "#backup-mode",
        "Replace all application data",
        signal,
        { exact: true },
      );
      const visibleWarning = await browserEvaluate(
        cdp,
        'document.querySelector(".backup-import [role=note]")?.innerText ?? ""',
      );
      if (
        !visibleWarning.includes(
          "accounts, credentials, records, associations, images, comments, audits, and histories",
        ) ||
        !visibleWarning.includes("including yours")
      ) {
        throw new Error(
          "The Replace warning did not explain complete destructive scope and reauthentication.",
        );
      }

      const previewSequence = browser.apiEventSequence;
      const previewFocus = await focusNextByKeyboard(
        cdp,
        (focus) =>
          focus.tagName === "BUTTON" && focus.text === "Preview replace",
        "Replace preview action",
        signal,
      );
      await pressBrowserKey(cdp, "Enter", 13);
      const previewResponse = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/data-transfers/backup/preview" &&
          event.method === "POST" &&
          event.startedAtSequence > previewSequence,
        signal,
        "The synthetic Replace preview did not complete.",
      );
      if (previewResponse.status !== 200)
        throw new Error(
          "The synthetic Replace preview did not return HTTP 200.",
        );
      await waitForBrowser(
        cdp,
        'document.querySelector(".preview-result")?.innerText.includes("Validated replace preview")',
        signal,
        "The Replace preview counts were not rendered.",
      );
      const counts = await browserEvaluate(
        cdp,
        `(() => {
        const row = [...(document.querySelectorAll(".preview-result tbody tr"))]
          .filter((item) => item.querySelector("th")?.innerText.trim() === "airfields");
        if (row.length !== 1) return null;
        return { existing: Number(row[0].querySelectorAll("td")[0]?.innerText),
          incoming: Number(row[0].querySelectorAll("td")[1]?.innerText) };
      })()`,
      );
      if (
        counts?.existing !== source.airfields.length + 1 ||
        counts.incoming !== source.airfields.length
      ) {
        throw new Error(
          "The Replace preview did not show the exact existing and incoming airfield counts.",
        );
      }
      const confirmationButton = await browserEvaluate(
        cdp,
        `(() => {
        const button = [...document.querySelectorAll(".preview-result button")]
          .find((item) => item.innerText.trim() === "Confirm replacement");
        return button ? { disabled: button.disabled } : null;
      })()`,
      );
      if (!confirmationButton?.disabled) {
        throw new Error(
          "Replace was not gated by a separate destructive confirmation.",
        );
      }
      const noCommitSequence = browser.apiEventSequence;
      await waitForNoNewApiRequests(
        browser,
        noCommitSequence,
        signal,
        "Viewing Replace preview must not start a commit request.",
      );
      const cancelFocus = await focusNextByKeyboard(
        cdp,
        (focus) => focus.tagName === "BUTTON" && focus.text === "Cancel",
        "Replace preview Cancel action",
        signal,
      );
      await pressBrowserKey(cdp, "Enter", 13);
      await waitForBrowser(
        cdp,
        `!document.querySelector(".preview-result")
        && document.activeElement?.textContent?.trim() === "Preview replace"`,
        signal,
        "Keyboard Cancel did not dismiss the preview and restore focus.",
      );
      await waitForNoNewApiRequests(
        browser,
        noCommitSequence,
        signal,
        "Keyboard Cancel must dismiss Replace preview without starting a request.",
      );
      const cancelRestoredFocus = await browserEvaluate(
        cdp,
        'document.activeElement?.textContent?.trim() === "Preview replace"',
      );
      if (!cancelRestoredFocus)
        throw new Error(
          "Keyboard Cancel did not restore focus to Replace preview.",
        );

      const retryPreviewSequence = browser.apiEventSequence;
      await clickText(cdp, "Preview replace", {
        selector: ".backup-import button.button-primary",
        exact: true,
      });
      const retryPreviewResponse = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/data-transfers/backup/preview" &&
          event.method === "POST" &&
          event.startedAtSequence > retryPreviewSequence,
        signal,
        "The retained Replace choices could not preview again after keyboard Cancel.",
      );
      if (retryPreviewResponse.status !== 200) {
        throw new Error(
          "The retained Replace choices did not return HTTP 200 after keyboard Cancel.",
        );
      }
      await waitForBrowser(
        cdp,
        'document.querySelector(".preview-result")?.innerText.includes("Validated replace preview")',
        signal,
        "The retained Replace preview was not rendered after keyboard Cancel.",
      );
      const retryCounts = await browserEvaluate(
        cdp,
        `(() => {
        const row = [...(document.querySelectorAll(".preview-result tbody tr"))]
          .filter((item) => item.querySelector("th")?.innerText.trim() === "airfields");
        if (row.length !== 1) return null;
        return { existing: Number(row[0].querySelectorAll("td")[0]?.innerText),
          incoming: Number(row[0].querySelectorAll("td")[1]?.innerText) };
      })()`,
      );
      if (
        retryCounts?.existing !== source.airfields.length + 1 ||
        retryCounts.incoming !== source.airfields.length
      ) {
        throw new Error(
          "The retained Replace choices did not preserve the exact affected counts.",
        );
      }

      const confirmationFocus = await focusNextByKeyboard(
        cdp,
        (focus) => focus.tagName === "INPUT" && focus.text === "on",
        "destructive confirmation checkbox",
        signal,
      );
      const checkboxFocus = await browserEvaluate(
        cdp,
        'document.activeElement?.type === "checkbox" && document.activeElement?.closest(".destructive-confirmation") !== null',
      );
      if (!checkboxFocus)
        throw new Error(
          "Keyboard focus did not reach the destructive confirmation checkbox.",
        );
      await pressBrowserKey(cdp, " ", 32);
      const confirmed = await browserEvaluate(
        cdp,
        'document.querySelector(".destructive-confirmation input")?.checked === true',
      );
      if (!confirmed)
        throw new Error(
          "Keyboard confirmation did not enable the destructive Replace action.",
        );
      const commitSequence = browser.apiEventSequence;
      const commitFocus = await focusNextByKeyboard(
        cdp,
        (focus) =>
          focus.tagName === "BUTTON" && focus.text === "Confirm replacement",
        "Confirm replacement action",
        signal,
      );
      await pressBrowserKey(cdp, "Enter", 13);
      const commitResponse = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/data-transfers/backup/import" &&
          event.method === "POST" &&
          event.startedAtSequence > commitSequence,
        signal,
        "The separately confirmed Replace request did not complete.",
      );
      if (commitResponse.status !== 200)
        throw new Error(
          "The confirmed synthetic Replace did not return HTTP 200.",
        );
      await waitForBrowser(
        cdp,
        'location.pathname === "/login"',
        signal,
        "A successful Replace did not direct the current browser to sign in again.",
      );
      const staleStatus = await authenticatedStatus(
        "/api/data-transfers/backup",
        currentToken,
      );
      if (staleStatus !== 401)
        throw new Error(
          `The pre-replacement browser session remained valid (${staleStatus}).`,
        );

      await signIn(cdp, FRONTEND_URL, setup.admin, signal);
      const restoredToken = await browserEvaluate(
        cdp,
        `(() => {
        try { return JSON.parse(localStorage.getItem("flightlog.session") ?? "null")?.token ?? null; }
        catch { return null; }
      })()`,
      );
      const restored = await authenticatedRequest(
        "/api/data-transfers/backup",
        { token: restoredToken },
      );
      if (
        restored.airfields.some(
          (field) => field.name === destinationOnlyName,
        ) ||
        !restored.airfields.some(
          (field) => field.name === setup.guideAirfieldName,
        )
      ) {
        throw new Error(
          "The restored visible data did not remove the destination-only record or preserve the source field.",
        );
      }
      const guideField = await authenticatedRequest(
        "/api/airfields?page=0&size=100",
        { token: restoredToken },
      );
      const visibleField = guideField.content?.find(
        (field) => field.name === setup.guideAirfieldName,
      );
      if (!visibleField?.id)
        throw new Error(
          "The restored synthetic source field was unavailable to the ADMIN view.",
        );
      await visit(cdp, detailPath("airfields", visibleField.id), signal);
      await waitHeading(setup.guideAirfieldName);
      backupBrowserEvidence.replace = {
        sourceFile: "browser-completed synthetic JSON backup",
        sourceDownloadFilename: sourceDownload.begin.suggestedFilename,
        sourceDownloadStatus: downloadResponse.status,
        sourceDownloadBytes: sourceDownload.progress.receivedBytes,
        sourceCollections,
        previewStatus: previewResponse.status,
        previewKeyboardInput: [...previewFocus.inputSequence, "Enter"],
        warningVisible: true,
        exactAirfieldCounts: counts,
        cancelKeyboardInput: [...cancelFocus.inputSequence, "Enter"],
        cancelStartedNoRequest: true,
        cancelRestoredFocus,
        retryPreviewStatus: retryPreviewResponse.status,
        retryCountsPreserved: true,
        confirmationRequired: true,
        confirmationKeyboardInput: [
          ...confirmationFocus.inputSequence,
          "Space",
        ],
        commitKeyboardInput: [...commitFocus.inputSequence, "Enter"],
        commitStatus: commitResponse.status,
        currentSessionStatus: staleStatus,
        restoredAdminLogin: true,
        destinationOnlyRemoved: true,
        sourceFieldVisibleAfterReauthentication: true,
      };
      featureEvidence.push({
        name: "backup-replace-ui",
        ...backupBrowserEvidence.replace,
      });
    } finally {
      await rm(fixtureDirectory, { recursive: true, force: true });
    }
  });

  let flightExportFixture;
  const prepareFlightExportFixture = async () => {
    if (flightExportFixture) return flightExportFixture;
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    const adminSession = await browserEvaluate(
      cdp,
      `JSON.parse(localStorage.getItem("flightlog.session") ?? "null")`,
    );
    if (
      adminSession?.role !== "ADMIN" ||
      typeof adminSession.token !== "string"
    ) {
      throw new Error(
        "The flight-export fixture requires the authenticated synthetic ADMIN session.",
      );
    }
    const findNamedResource = async (path, name) => {
      const matches = [];
      for (let page = 0; ; page += 1) {
        const result = await authenticatedRequest(
          `${path}?page=${page}&size=100`,
          { token: adminSession.token },
        );
        matches.push(
          ...result.content.filter((resource) => resource.name === name),
        );
        if (page + 1 >= result.totalPages) break;
      }
      if (matches.length !== 1)
        throw new Error(
          `The synthetic resource "${name}" was not uniquely discoverable.`,
        );
      return matches[0];
    };
    const [pilotResource, modelResource, airfieldResource] = await Promise.all([
      findNamedResource("/api/pilots", setup.pilotName),
      findNamedResource("/api/models", setup.guideModelName),
      findNamedResource("/api/airfields", setup.guideAirfieldName),
    ]);
    setup.pilotId = pilotResource.id;
    setup.guideModelId = modelResource.id;
    setup.guideAirfieldId = airfieldResource.id;
    const pilotFlights = await authenticatedRequest(
      `/api/flights?pilotId=${setup.pilotId}&page=0&size=100`,
      { token: adminSession.token },
    );
    const sourceFlights = pilotFlights.content.filter(
      (flight) => flight.event === setup.guideFlightEvent,
    );
    if (sourceFlights.length !== 1) {
      throw new Error(
        "The UI-created guide flight was not uniquely discoverable after fixture replacement.",
      );
    }
    const baseFlight = sourceFlights[0];
    setup.guideFlightId = baseFlight.id;
    const exportBatteryName = `Feature-T15 export battery ${randomBytes(5).toString("hex")}`;
    const exportBattery = await authenticatedRequest("/api/batteries", {
      method: "POST",
      token: adminSession.token,
      body: {
        pilotId: setup.pilotId,
        name: exportBatteryName,
        cellCount: 3,
        capacity: 2200,
        cRating: 45,
        purchaseDate: "2026-01-01",
      },
    });
    const fixtureEvents = [];
    for (let index = 1; index <= 21; index += 1) {
      const event =
        index === 1
          ? "Feature-T15 export browser 01 — Café 雪"
          : `Feature-T15 export browser ${String(index).padStart(2, "0")}`;
      fixtureEvents.push(event);
      const response = await authenticatedRequest("/api/flights", {
        method: "POST",
        token: adminSession.token,
        body: {
          pilotId: setup.pilotId,
          airfieldId: setup.guideAirfieldId,
          modelId: setup.guideModelId,
          batteryIds: [exportBattery.id],
          takeoffAt: new Date(
            new Date(baseFlight.takeoffAt).valueOf() + index * 360_000,
          ).toISOString(),
          durationSeconds: 300 + index,
          event,
        },
      });
      if (!response?.id)
        throw new Error(
          "A synthetic paginated flight-export fixture did not save.",
        );
    }
    const referencePage = async (kind, page) =>
      authenticatedRequest(
        `/api/flight-transfers/references?kind=${kind}&page=${page}&size=20`,
        { token: adminSession.token },
      );
    const findReference = async (kind, name) => {
      const first = await referencePage(kind, 0);
      const matches = [];
      for (let page = 0; page < first.totalPages; page += 1) {
        const result = page === 0 ? first : await referencePage(kind, page);
        matches.push(
          ...result.content.filter((reference) => reference.name === name),
        );
      }
      if (matches.length !== 1) {
        throw new Error(
          `The synthetic ${kind} stable-key reference was not uniquely discoverable.`,
        );
      }
      return matches[0];
    };
    const [pilot, model, airfield, battery] = await Promise.all([
      findReference("pilot", setup.pilotName),
      findReference("model", setup.guideModelName),
      findReference("airfield", setup.guideAirfieldName),
      findReference("battery", exportBatteryName),
    ]);
    const references = { pilot, model, airfield, batteries: [battery] };
    const date = new Date(baseFlight.takeoffAt).toISOString().slice(0, 10);
    const filters = {
      pilotId: setup.pilotId,
      modelId: setup.guideModelId,
      airfieldId: setup.guideAirfieldId,
      batteryId: exportBattery.id,
      fromDate: date,
      toDate: date,
    };
    const query = new URLSearchParams({ ...filters, size: "100" }).toString();
    const matchingFlights = await authenticatedRequest(
      `/api/flights?${query}`,
      { token: adminSession.token },
    );
    const expectedEvents = new Set(fixtureEvents);
    const flights = matchingFlights.content.filter((flight) =>
      expectedEvents.has(flight.event),
    );
    if (
      matchingFlights.totalElements !== 21 ||
      flights.length !== 21 ||
      fixtureEvents.some(
        (event) => !flights.some((flight) => flight.event === event),
      )
    ) {
      throw new Error(
        "The independent flight-list fixture did not contain exactly 21 filtered browser records.",
      );
    }
    flightExportFixture = {
      filters,
      flights,
      references,
      batteryId: exportBattery.id,
      batteryName: exportBatteryName,
      pilotName: setup.pilotName,
      modelName: setup.guideModelName,
      airfieldName: setup.guideAirfieldName,
      fixtureEvents,
      flightPage: 1,
    };
    return flightExportFixture;
  };
  const flightExportFilterUrl = (fixture) => {
    const query = new URLSearchParams({
      ...fixture.filters,
      page: String(fixture.flightPage),
    });
    return `${FRONTEND_URL}/flights?${query}`;
  };
  const assertFlightExportViewState = async (fixture) => {
    const state = await browserEvaluate(
      cdp,
      `(() => ({
      pathname: location.pathname,
      query: Object.fromEntries(new URLSearchParams(location.search)),
      pilot: document.querySelector('[aria-label="Filter by pilot"]')?.value ?? null,
      model: document.querySelector('[aria-label="Filter by model"]')?.value ?? null,
      airfield: document.querySelector('[aria-label="Filter by airfield"]')?.value ?? null,
      battery: document.querySelector('[aria-label="Filter by battery"]')?.value ?? null,
      fromDate: document.querySelector('[aria-label="Takeoff on or after"]')?.value ?? null,
      toDate: document.querySelector('[aria-label="Takeoff on or before"]')?.value ?? null,
      pager: document.querySelector('.pager')?.innerText.trim() ?? '',
      rowCount: document.querySelectorAll('.data-table tbody tr').length,
    }))()`,
    );
    const expected = fixture.filters;
    if (
      state.pathname !== "/flights" ||
      state.pilot !== String(expected.pilotId) ||
      state.model !== String(expected.modelId) ||
      state.airfield !== String(expected.airfieldId) ||
      state.battery !== String(expected.batteryId) ||
      state.fromDate !== expected.fromDate ||
      state.toDate !== expected.toDate ||
      state.query.page !== String(fixture.flightPage) ||
      state.pager !== "PAGE 2 OF 2 · 21 RECORDS" ||
      state.rowCount !== 1
    ) {
      throw new Error(
        `The flight export changed its filtered page state: ${JSON.stringify(state)}.`,
      );
    }
    return state;
  };
  const captureFlightExportControls = async (role) => {
    if (!evidenceDir) return null;
    const probe = await browserEvaluate(
      cdp,
      `(() => {
      const candidates = [...document.querySelectorAll('.flight-export-controls')];
      if (candidates.length !== 1) return null;
      const rect = candidates[0].getBoundingClientRect();
      if (rect.width <= 0 || rect.height <= 0 || rect.left < 0 || rect.top < 0
        || rect.right > innerWidth || rect.bottom > innerHeight) return null;
      return { rect: { x: rect.left, y: rect.top, width: rect.width, height: rect.height },
        viewport: { width: innerWidth, height: innerHeight } };
    })()`,
    );
    if (!probe)
      throw new Error(
        "The flight-export controls were not uniquely visible for evidence capture.",
      );
    const image = await cdp.send("Page.captureScreenshot", {
      format: "png",
      fromSurface: true,
      captureBeyondViewport: false,
      clip: { ...probe.rect, scale: 1 },
    });
    if (!image?.data)
      throw new Error(
        "Chrome did not return the flight-export controls screenshot.",
      );
    const filename = `flight-export-${role.toLowerCase()}-xlsx-selected-controls-${probe.viewport.width}x${probe.viewport.height}.png`;
    await mkdir(evidenceDir, { recursive: true });
    await writeFile(
      path.resolve(evidenceDir, filename),
      Buffer.from(image.data, "base64"),
      { flag: "w" },
    );
    return {
      filename,
      viewport: probe.viewport,
      state: "XLSX selected in the export controls.",
    };
  };
  const downloadFlightExport = async (role, fixture, format, bom) => {
    await selectOption(
      cdp,
      "#flight-export-format",
      format.toUpperCase(),
      signal,
      { exact: true },
    );
    const bomChecked = await browserEvaluate(
      cdp,
      'Boolean(document.querySelector(".export-bom input[type=checkbox]")?.checked)',
    );
    if (format === "csv" && bomChecked !== bom)
      await click(cdp, '.export-bom input[type="checkbox"]');
    const before = await assertFlightExportViewState(fixture);
    const requestStart = browser.apiEventSequence;
    const downloadStart = browser.downloads.length;
    await click(cdp, ".flight-export-controls button");
    const response = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === "/api/flight-transfers/export" &&
        event.method === "GET" &&
        event.startedAtSequence > requestStart,
      signal,
      `The ${role} ${format}${bom ? " BOM" : ""} export response did not complete.`,
    );
    if (response.status !== 200 || !response.flightExportResponseHeaders) {
      throw new Error(
        `The ${role} ${format} export returned HTTP ${response.status}.`,
      );
    }
    const download = await waitForCompletedDownload(
      browser,
      downloadStart,
      signal,
    );
    if (role === "ADMIN" || role === "PILOT") {
      const sourceName = `feature-t16-flight-import-source-${role.toLowerCase()}-${format}${bom ? "-bom" : ""}.${format}`;
      const sourcePath = path.join(browser.downloadPath, sourceName);
      await writeFile(sourcePath, download.bytes, { flag: "w" });
      if (evidenceDir) {
        await mkdir(evidenceDir, { recursive: true });
        await writeFile(path.resolve(evidenceDir, sourceName), download.bytes, {
          flag: "w",
        });
      }
      flightImportFiles.set(
        `${role === "PILOT" ? "pilot-" : ""}${format}-${bom ? "bom" : "plain"}`,
        {
          path: sourcePath,
          evidencePath: evidenceDir
            ? path.resolve(evidenceDir, sourceName)
            : null,
          filename: sourceName,
          bytes: download.bytes.length,
        },
      );
    }
    await waitForBrowser(
      cdp,
      `document.querySelector('.flight-export-controls [role=status]')?.innerText
        .includes(${JSON.stringify(`Saved flight-history.${format}`)})`,
      signal,
      `The ${role} export UI did not report its saved ${format} filename.`,
    );
    const headers = response.flightExportResponseHeaders;
    const expectedType =
      format === "csv"
        ? /^text\/csv(?:;|$)/iu
        : /^application\/vnd\.openxmlformats-officedocument\.spreadsheetml\.sheet$/iu;
    if (
      !expectedType.test(headers.contentType ?? "") ||
      headers.cacheControl !== "no-store" ||
      !headers.contentDisposition?.includes(`flight-history.${format}`) ||
      Number(headers.contentLength) !== download.bytes.length ||
      download.progress.receivedBytes !== download.bytes.length
    ) {
      throw new Error(
        `The ${role} ${format} response or completed saved file violated attachment metadata.`,
      );
    }
    const serverFilename = /filename="([^"]+)"/iu.exec(
      headers.contentDisposition,
    )?.[1];
    if (serverFilename !== `flight-history.${format}`) {
      throw new Error(
        `The ${role} ${format} download lacked its exact safe attachment filename.`,
      );
    }
    let rows;
    let payloadText;
    if (format === "csv") {
      payloadText = new TextDecoder("utf-8", { fatal: true }).decode(
        download.bytes,
      );
      const parsed = parseFlightExportCsv(download.bytes);
      if (parsed.bom !== bom)
        throw new Error(
          `The saved ${role} CSV had the wrong exact BOM variant.`,
        );
      rows = parsed.rows;
    } else {
      const entries = readFlightExportZip(download.bytes);
      const expectedEntries = [
        "[Content_Types].xml",
        "_rels/.rels",
        "xl/workbook.xml",
        "xl/_rels/workbook.xml.rels",
        "xl/worksheets/sheet1.xml",
      ];
      if (
        JSON.stringify([...entries.keys()]) !== JSON.stringify(expectedEntries)
      ) {
        throw new Error(
          "The saved XLSX did not contain exactly the required macro-free workbook parts.",
        );
      }
      const contentTypes = entries.get("[Content_Types].xml");
      const relationships = entries.get("_rels/.rels");
      const workbook = entries.get("xl/workbook.xml");
      const workbookRelationships = entries.get("xl/_rels/workbook.xml.rels");
      const worksheet = entries.get("xl/worksheets/sheet1.xml");
      if (
        !contentTypes?.includes(
          "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml",
        ) ||
        !relationships?.includes('Target="xl/workbook.xml"') ||
        !workbook?.includes('name="Flights"') ||
        !workbookRelationships?.includes('Target="worksheets/sheet1.xml"') ||
        !worksheet ||
        /<f(?:\s|>)/iu.test(worksheet) ||
        /<c r="H2"(?: [^>]*)?><v>\d+<\/v><\/c>/u.test(worksheet) === false ||
        !/<c r="J2" t="b"><v>0<\/v><\/c>/u.test(worksheet)
      ) {
        throw new Error(
          "The saved XLSX relationships, worksheet, typed cells, or formula safety were invalid.",
        );
      }
      payloadText = [...entries.values()].join("\n");
      rows = flightExportWorksheetRows(worksheet);
    }
    assertFlightExportExcludesPrivateMetadata(payloadText);
    assertFlightExportContent(
      rows,
      fixture.flights,
      fixture.references,
      format.toUpperCase(),
    );
    const after = await assertFlightExportViewState(fixture);
    const result = {
      role,
      format,
      bom: format === "csv" ? bom : false,
      filterAndPagePreserved: JSON.stringify(before) === JSON.stringify(after),
      visiblePageRecords: after.rowCount,
      exportedRows: rows.length - 1,
      savedFilename: download.begin.suggestedFilename,
      serverFilename,
      browserState: download.progress.state,
      completedBytes: download.progress.receivedBytes,
      savedBytes: download.bytes.length,
      savedContentValidated: true,
      contentType: headers.contentType,
      cacheControl: headers.cacheControl,
    };
    flightExportEvidence.roleRuns.push(result);
    return result;
  };
  const runRoleFlightExports = async (role, account) => {
    const fixture = await prepareFlightExportFixture();
    await signIn(cdp, FRONTEND_URL, account, signal);
    await assertShell(cdp, role, role === "ADMIN", signal);
    await visit(cdp, flightExportFilterUrl(fixture), signal);
    await waitHeading("Flights");
    await waitForBrowser(
      cdp,
      `(() => {
      const pager = document.querySelector('.pager')?.innerText ?? '';
      return pager.includes('PAGE 2 OF 2') && pager.includes('21 RECORDS')
        && document.querySelectorAll('.data-table tbody tr').length === 1;
    })()`,
      signal,
      `${role} did not retain the synthetic filtered second page.`,
    );
    await assertFlightExportViewState(fixture);
    if (role === "VIEWER") {
      const importButtonCount = await browserEvaluate(
        cdp,
        `([...document.querySelectorAll('button')]
        .filter((button) => button.innerText.trim() === 'Import flights')).length`,
      );
      if (importButtonCount !== 0)
        throw new Error("VIEWER can see an Import flights control.");
      flightImportEvidence.viewerVisibility = {
        importButtonCount,
        exportAvailable: true,
      };
    }
    await downloadFlightExport(role, fixture, "csv", false);
    await downloadFlightExport(role, fixture, "csv", true);
    await selectOption(cdp, "#flight-export-format", "XLSX", signal, {
      exact: true,
    });
    const exportCaptureState = await assertFlightExportViewState(fixture);
    if (exportCaptureState.query.page !== String(fixture.flightPage)) {
      throw new Error(
        `${role} export-control capture did not retain the selected filtered page.`,
      );
    }
    if (role === "PILOT") {
      await capture("pilot-flight-export-controls", "Flights");
    } else if (role === "VIEWER") {
      await capture("viewer-flight-export-controls", "Flights");
    }
    await downloadFlightExport(role, fixture, "xlsx", false);
    return captureFlightExportControls(role);
  };

  const encodeFlightImportCsv = (rows, bom = false) => {
    const encoded =
      rows
        .map((row) =>
          row
            .map((value) => {
              let text = value;
              if (text.startsWith("'")) text = `'${text}`;
              else if (/^[=+\-@\t\r]/u.test(text)) text = `'${text}`;
              return `"${text.replaceAll('"', '""')}"`;
            })
            .join(","),
        )
        .join("\r\n") + "\r\n";
    return Buffer.from(`${bom ? "\uFEFF" : ""}${encoded}`, "utf8");
  };
  const exportRowsForPilot = async (token, pilotId) => {
    const response = await fetch(
      `${BACKEND_URL}/api/flight-transfers/export?format=csv&pilotId=${pilotId}`,
      {
        headers: {
          Authorization: `Bearer ${token}`,
          Accept: "text/csv; charset=UTF-8",
        },
      },
    );
    if (!response.ok)
      throw new Error(
        `Synthetic reference export failed with HTTP ${response.status}.`,
      );
    return parseFlightExportCsv(Buffer.from(await response.arrayBuffer())).rows;
  };
  const flightAuditSummary = async (token, flightId) => {
    const page = await authenticatedRequest(
      `/api/flights/${flightId}/audit?page=0&size=100`,
      { token },
    );
    return page.content.map(
      (entry) => `${entry.action}:${entry.actorUsername}:${entry.summary}`,
    );
  };
  const uploadFlightImport = async ({
    token,
    filePath,
    format,
    signal: runSignal = signal,
  }) => {
    await clickText(cdp, "Import flights", { exact: true });
    await selectOption(
      cdp,
      "#flight-import-format",
      format.toUpperCase(),
      runSignal,
      { exact: true },
    );
    await setBrowserFile(cdp, "#flight-import-file", filePath);
    const inputState = await browserEvaluate(
      cdp,
      `(() => {
      const input = document.querySelector('#flight-import-file');
      return input?.files?.length === 1 ? { name: input.files[0].name, size: input.files[0].size } : null;
    })()`,
    );
    if (!inputState?.name || inputState.size <= 0)
      throw new Error("The synthetic import file was not attached.");
    const start = browser.apiEventSequence;
    await clickText(cdp, "Preview merge", {
      selector: ".flight-import button",
      exact: true,
    });
    const previewResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === "/api/flight-transfers/preview" &&
        event.method === "POST" &&
        event.startedAtSequence > start,
      runSignal,
      "The browser flight-import preview request did not complete.",
    );
    return { start, previewResponse, inputState };
  };
  const assertFlightImportPreview = async (
    expectedCounts,
    runSignal = signal,
  ) => {
    const expectedSummary = `create ${expectedCounts.create}, update ${expectedCounts.update}, remove ${expectedCounts.remove ?? 0}, and leave ${expectedCounts.noOp}`;
    await waitForBrowser(
      cdp,
      `(() => {
      const result = document.querySelector('.flight-import .preview-result')?.innerText ?? '';
      return result.includes(${JSON.stringify(expectedSummary)});
    })()`,
      runSignal,
      "The browser did not render exact flight-import preview counts.",
    );
    const text = await browserEvaluate(
      cdp,
      'document.querySelector(".flight-import .preview-result")?.innerText.trim() ?? ""',
    );
    if (!text.includes(expectedSummary)) {
      throw new Error(`The rendered import counts differed: ${text}.`);
    }
    return text;
  };
  const assertFlightRowsUnchanged = async (
    fixture,
    token,
    expectedRows,
    baseline,
    batteryBaseline,
  ) => {
    const currentRows = await Promise.all(
      fixture.flights.map((flight) =>
        authenticatedRequest(`/api/flights/${flight.id}`, { token }),
      ),
    );
    for (const before of fixture.flights) {
      const after = currentRows.find((flight) => flight.id === before.id);
      if (
        !after ||
        after.event !== before.event ||
        after.durationSeconds !== before.durationSeconds ||
        after.takeoffAt !== before.takeoffAt ||
        after.pilotId !== before.pilotId ||
        after.modelId !== before.modelId ||
        after.airfieldId !== before.airfieldId ||
        JSON.stringify([...(after.batteryIds ?? [])].sort()) !==
          JSON.stringify([...(before.batteryIds ?? [])].sort()) ||
        after.batteryConnectionMode !== before.batteryConnectionMode
      ) {
        throw new Error(
          "A flight record changed during a no-op import round trip.",
        );
      }
    }
    const currentAudit = await Promise.all(
      fixture.flights.map((flight) => flightAuditSummary(token, flight.id)),
    );
    if (JSON.stringify(currentAudit) !== JSON.stringify(baseline.audit)) {
      throw new Error("A no-op import changed flight audit history.");
    }
    const currentComments = await authenticatedRequest(
      `/api/flights/${baseline.commentFlightId}/comments?page=0&size=100`,
      { token },
    );
    if (
      JSON.stringify(currentComments.content) !==
      JSON.stringify(baseline.comments)
    ) {
      throw new Error("A no-op import changed flight comments.");
    }
    const battery = await authenticatedRequest(
      `/api/batteries/${fixture.batteryId}`,
      { token },
    );
    if (battery.cycles !== batteryBaseline)
      throw new Error("A no-op import changed battery cycles.");
    const currentKeys = expectedRows.slice(1).map((row) => row[0]);
    if (
      currentKeys.length !== fixture.flights.length ||
      new Set(currentKeys).size !== currentKeys.length
    ) {
      throw new Error(
        "The import fixture did not contain unique stable flight keys for every expected row.",
      );
    }
    return {
      flightRows: currentRows.length,
      stableKeys: currentKeys.length,
      auditsUnchanged: true,
      commentsUnchanged: true,
      batteryCyclesUnchanged: true,
    };
  };
  const runAdminFlightImportRoundTrips = async () => {
    const fixture = await prepareFlightExportFixture();
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await visit(cdp, flightExportFilterUrl(fixture), signal);
    await waitHeading("Flights");
    await assertFlightExportViewState(fixture);
    const adminSession = await browserEvaluate(
      cdp,
      `JSON.parse(localStorage.getItem("flightlog.session") ?? "null")`,
    );
    if (!adminSession?.token || adminSession.role !== "ADMIN") {
      throw new Error(
        "The ADMIN flight-import journey lacks its synthetic administrator session.",
      );
    }
    const commentFlight = fixture.flights[0];
    await authenticatedRequest(`/api/flights/${commentFlight.id}/comments`, {
      method: "POST",
      token: adminSession.token,
      body: { text: "Feature-T16 synthetic retained comment" },
    });
    const baseline = {
      audit: await Promise.all(
        fixture.flights.map((flight) =>
          flightAuditSummary(adminSession.token, flight.id),
        ),
      ),
      commentFlightId: commentFlight.id,
      comments: (
        await authenticatedRequest(
          `/api/flights/${commentFlight.id}/comments?page=0&size=100`,
          { token: adminSession.token },
        )
      ).content,
    };
    const batteryBefore = (
      await authenticatedRequest(`/api/batteries/${fixture.batteryId}`, {
        token: adminSession.token,
      })
    ).cycles;
    let keyboardCancel = null;
    let failureHandling = null;
    for (const [label, format, bom] of [
      ["csv-plain", "csv", false],
      ["csv-bom", "csv", true],
      ["xlsx", "xlsx", false],
    ]) {
      const saved = flightImportFiles.get(`${format}-${bom ? "bom" : "plain"}`);
      if (!saved)
        throw new Error(
          `The browser did not retain the completed ADMIN ${label} export.`,
        );
      const parsed =
        format === "csv"
          ? parseFlightExportCsv(await readFile(saved.path))
          : {
              rows: flightExportWorksheetRows(
                readFlightExportZip(await readFile(saved.path)).get(
                  "xl/worksheets/sheet1.xml",
                ) ?? "",
              ),
              bom: false,
            };
      if (parsed.rows.length !== 22 || parsed.bom !== bom) {
        throw new Error(
          `The ADMIN ${label} saved file did not contain the expected header and 21 flights.`,
        );
      }
      const uploaded = await uploadFlightImport({
        token: adminSession.token,
        filePath: saved.path,
        format,
      });
      if (uploaded.previewResponse.status !== 200) {
        throw new Error(
          `The ADMIN ${label} preview returned HTTP ${uploaded.previewResponse.status}.`,
        );
      }
      await assertFlightImportPreview({ create: 0, update: 0, noOp: 21 });
      if (label === "csv-plain") {
        const cancelFocus = await browserEvaluate(
          cdp,
          `(() => {
          const candidates = [...document.querySelectorAll('.flight-import button')]
            .filter((button) => button.innerText.trim() === 'Cancel'
              && button.getClientRects().length > 0 && !button.disabled);
          if (candidates.length !== 1) return { count: candidates.length };
          candidates[0].focus();
          return { count: candidates.length, focused: document.activeElement === candidates[0],
            label: document.activeElement.innerText.trim() };
        })()`,
        );
        if (
          cancelFocus.count !== 1 ||
          !cancelFocus.focused ||
          cancelFocus.label !== "Cancel"
        ) {
          throw new Error(
            "The unique flight-import Cancel control did not receive observed browser focus.",
          );
        }
        const cancelSequence = browser.apiEventSequence;
        await pressBrowserKey(cdp, "Enter", 13);
        await waitForBrowser(
          cdp,
          '!document.querySelector(".flight-import")',
          signal,
          "Keyboard Cancel did not close the flight-import preview.",
        );
        await waitForNoNewApiRequests(
          browser,
          cancelSequence,
          signal,
          "Keyboard Cancel started a flight-import request.",
        );
        const restoredFocus = await readBrowserFocus(cdp);
        if (restoredFocus?.text !== "Import flights") {
          throw new Error(
            "Keyboard Cancel did not restore focus to the Import flights invoker.",
          );
        }
        keyboardCancel = {
          previewStatus: uploaded.previewResponse.status,
          inputSequence: ["Enter"],
          observedFocusBefore: cancelFocus.label,
          focusAfter: restoredFocus.text,
          importRequestStarted: false,
        };
        const retry = await uploadFlightImport({
          token: adminSession.token,
          filePath: saved.path,
          format,
        });
        if (retry.previewResponse.status !== 200) {
          throw new Error(
            "The ADMIN CSV preview could not be repeated after keyboard Cancel.",
          );
        }
        await assertFlightImportPreview({ create: 0, update: 0, noOp: 21 });
        await clickText(cdp, "Import merge", {
          selector: ".flight-import button",
          exact: true,
        });
        const retryImport = await waitForApiEvent(
          browser,
          (event) =>
            event.type === "response" &&
            event.pathname === "/api/flight-transfers/import" &&
            event.method === "POST" &&
            event.startedAtSequence > retry.start,
          signal,
          "The ADMIN CSV merge after keyboard Cancel did not complete.",
        );
        if (retryImport.status !== 200) {
          throw new Error(
            `The ADMIN CSV merge after keyboard Cancel returned HTTP ${retryImport.status}.`,
          );
        }
        await waitForBrowser(
          cdp,
          'document.querySelector(".inline-state.state-success")?.innerText.includes("Merge complete")',
          signal,
          "The ADMIN CSV merge after keyboard Cancel did not report success.",
        );
        await waitForApiResponses(
          browser,
          retry.start,
          ["/api/flights"],
          signal,
          "The ADMIN CSV import did not refresh the flights register.",
        );
        await assertFlightExportViewState(fixture);
        const invariantResult = await assertFlightRowsUnchanged(
          fixture,
          adminSession.token,
          parsed.rows,
          baseline,
          batteryBefore,
        );
        flightImportEvidence.formatRoundTrips.push({
          role: "ADMIN",
          format,
          bom,
          file: saved.evidencePath ?? saved.filename,
          fileBytes: saved.bytes,
          previewStatus: retry.previewResponse.status,
          importStatus: retryImport.status,
          previewCounts: { create: 0, update: 0, noOp: 21 },
          ...invariantResult,
        });
      } else {
        await clickText(cdp, "Import merge", {
          selector: ".flight-import button",
          exact: true,
        });
        const importResponse = await waitForApiEvent(
          browser,
          (event) =>
            event.type === "response" &&
            event.pathname === "/api/flight-transfers/import" &&
            event.method === "POST" &&
            event.startedAtSequence > uploaded.start,
          signal,
          `The ADMIN ${label} merge request did not complete.`,
        );
        if (importResponse.status !== 200) {
          throw new Error(
            `The ADMIN ${label} merge returned HTTP ${importResponse.status}.`,
          );
        }
        await waitForBrowser(
          cdp,
          'document.querySelector(".inline-state.state-success")?.innerText.includes("Merge complete")',
          signal,
          `The ADMIN ${label} merge did not report success.`,
        );
        await waitForApiResponses(
          browser,
          uploaded.start,
          ["/api/flights"],
          signal,
          `The ADMIN ${label} success did not refresh the flights register.`,
        );
        await assertFlightExportViewState(fixture);
        const invariantResult = await assertFlightRowsUnchanged(
          fixture,
          adminSession.token,
          parsed.rows,
          baseline,
          batteryBefore,
        );
        flightImportEvidence.formatRoundTrips.push({
          role: "ADMIN",
          format,
          bom,
          file: saved.evidencePath ?? saved.filename,
          fileBytes: saved.bytes,
          previewStatus: uploaded.previewResponse.status,
          importStatus: importResponse.status,
          previewCounts: { create: 0, update: 0, noOp: 21 },
          ...invariantResult,
        });
      }
      if (label === "csv-plain") {
        const badPath = path.join(
          browser.downloadPath,
          "feature-t16-invalid-flight-import.csv",
        );
        await writeFile(badPath, Buffer.from('"wrong","headers"\r\n', "utf8"), {
          flag: "w",
        });
        await clickText(cdp, "Import flights", { exact: true });
        await selectOption(cdp, "#flight-import-format", "CSV", signal, {
          exact: true,
        });
        await setBrowserFile(cdp, "#flight-import-file", badPath);
        const invalidStart = browser.apiEventSequence;
        await clickText(cdp, "Preview merge", {
          selector: ".flight-import button",
          exact: true,
        });
        const invalidResponse = await waitForApiEvent(
          browser,
          (event) =>
            event.type === "response" &&
            event.pathname === "/api/flight-transfers/preview" &&
            event.method === "POST" &&
            event.startedAtSequence > invalidStart,
          signal,
          "The invalid browser preview did not complete.",
        );
        await waitForBrowser(
          cdp,
          'Boolean(document.querySelector(".flight-import [role=alert]")?.innerText)',
          signal,
          "The invalid flight-import file did not show an accessible error.",
        );
        const errorText = await browserEvaluate(
          cdp,
          'document.querySelector(".flight-import [role=alert]")?.innerText.trim() ?? ""',
        );
        if (
          invalidResponse.status !== 400 ||
          !(await browserEvaluate(
            cdp,
            'document.querySelector("#flight-import-file")?.files?.[0]?.name === "feature-t16-invalid-flight-import.csv"',
          )) ||
          !errorText
        ) {
          throw new Error(
            "The failed flight-import preview did not preserve its file and visible error.",
          );
        }
        failureHandling = {
          previewStatus: invalidResponse.status,
          fileRetained: true,
          errorVisible: true,
          importRequestStarted: false,
        };
        const expectedImportError = issues.indexOf(
          "400 /api/flight-transfers/preview",
        );
        if (expectedImportError >= 0) issues.splice(expectedImportError, 1);
        await clickText(cdp, "Cancel", {
          selector: ".flight-import button",
          exact: true,
        });
      }
    }
    if (
      !keyboardCancel ||
      !failureHandling ||
      flightImportEvidence.formatRoundTrips.length !== 3
    ) {
      throw new Error(
        "The ADMIN import round-trip matrix did not cover both CSV variants and XLSX.",
      );
    }
    flightImportEvidence.keyboardCancel = keyboardCancel;
    flightImportEvidence.failureHandling = failureHandling;
  };
  const makeBrowserFile = async (filename, bytes) => {
    const sourcePath = path.join(browser.downloadPath, filename);
    await writeFile(sourcePath, bytes, { flag: "w" });
    if (evidenceDir) {
      await mkdir(evidenceDir, { recursive: true });
      await writeFile(path.resolve(evidenceDir, filename), bytes, {
        flag: "w",
      });
    }
    return {
      sourcePath,
      evidencePath: evidenceDir
        ? path.resolve(evidenceDir, filename)
        : filename,
    };
  };
  const runPilotFlightImportAuthorization = async () => {
    const fixture = await prepareFlightExportFixture();
    const source = flightImportFiles.get("csv-plain");
    if (!source)
      throw new Error(
        "The ADMIN synthetic CSV source file was not available to the PILOT journey.",
      );
    const originalRows = parseFlightExportCsv(await readFile(source.path)).rows;
    const modifiedRows = originalRows.map((row) => [...row]);
    const eventIndex = FLIGHT_EXPORT_HEADERS.indexOf("event");
    const durationIndex = FLIGHT_EXPORT_HEADERS.indexOf("durationSeconds");
    const sourceEvent = modifiedRows[1][eventIndex];
    const updatedEvent = "Feature-T16 PILOT managed-flight correction";
    modifiedRows[1][eventIndex] = updatedEvent;
    modifiedRows[1][durationIndex] = "330";
    const pilotFile = await makeBrowserFile(
      "feature-t16-pilot-flight-update.csv",
      encodeFlightImportCsv(modifiedRows),
    );
    const changedFlight = fixture.flights.find(
      (flight) => flight.event === sourceEvent,
    );
    if (!changedFlight)
      throw new Error(
        "The pilot source file did not map to a persisted managed flight.",
      );
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    const ownerAdminSession = await browserEvaluate(
      cdp,
      `JSON.parse(localStorage.getItem("flightlog.session") ?? "null")`,
    );
    const userPage = await authenticatedRequest("/api/users?page=0&size=100", {
      token: ownerAdminSession.token,
    });
    const matchingUsers = userPage.content.filter(
      (user) => user.username === setup.pilot.username,
    );
    if (matchingUsers.length !== 1) {
      throw new Error(
        "The restored synthetic PILOT account was not uniquely discoverable for manager setup.",
      );
    }
    const currentPilotUserId = matchingUsers[0].id;
    const managedPilot = await authenticatedRequest(
      `/api/pilots/${fixture.filters.pilotId}`,
      { token: ownerAdminSession.token },
    );
    if (!managedPilot.managerIds.includes(currentPilotUserId)) {
      await authenticatedRequest(
        `/api/pilots/${fixture.filters.pilotId}/managers`,
        {
          method: "POST",
          token: ownerAdminSession.token,
          body: { userId: currentPilotUserId },
        },
      );
    }
    await authenticatedRequest(`/api/flights/${changedFlight.id}/comments`, {
      method: "POST",
      token: ownerAdminSession.token,
      body: { text: "Feature-T16 pilot update preserves this comment" },
    });
    const auditBeforePilot = await flightAuditSummary(
      ownerAdminSession.token,
      changedFlight.id,
    );
    const commentsBeforePilot = (
      await authenticatedRequest(
        `/api/flights/${changedFlight.id}/comments?page=0&size=100`,
        { token: ownerAdminSession.token },
      )
    ).content;
    const batteryCyclesBeforePilot = (
      await authenticatedRequest(`/api/batteries/${fixture.batteryId}`, {
        token: ownerAdminSession.token,
      })
    ).cycles;
    await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
    await visit(cdp, flightExportFilterUrl(fixture), signal);
    await waitHeading("Flights");
    const pilotSession = await browserEvaluate(
      cdp,
      `JSON.parse(localStorage.getItem("flightlog.session") ?? "null")`,
    );
    const roundTripBaseline = {
      audit: await Promise.all(
        fixture.flights.map((flight) =>
          flightAuditSummary(pilotSession.token, flight.id),
        ),
      ),
      commentFlightId: changedFlight.id,
      comments: commentsBeforePilot,
    };
    flightImportEvidence.pilotFormatRoundTrips = [];
    for (const [format, bom] of [
      ["csv", false],
      ["csv", true],
      ["xlsx", false],
    ]) {
      const saved = flightImportFiles.get(
        `pilot-${format}-${bom ? "bom" : "plain"}`,
      );
      if (!saved)
        throw new Error(
          `The PILOT ${format} completed browser export is missing.`,
        );
      const uploaded = await uploadFlightImport({
        token: pilotSession.token,
        filePath: saved.path,
        format,
      });
      if (uploaded.previewResponse.status !== 200) {
        throw new Error(
          `The PILOT ${format} no-op preview returned HTTP ${uploaded.previewResponse.status}.`,
        );
      }
      await assertFlightImportPreview({ create: 0, update: 0, noOp: 21 });
      await clickText(cdp, "Import merge", {
        selector: ".flight-import button",
        exact: true,
      });
      const committed = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/flight-transfers/import" &&
          event.method === "POST" &&
          event.startedAtSequence > uploaded.start,
        signal,
        "The PILOT format round trip did not complete.",
      );
      if (committed.status !== 200)
        throw new Error(
          `The PILOT ${format} merge returned HTTP ${committed.status}.`,
        );
      await waitForBrowser(
        cdp,
        'document.querySelector(".inline-state.state-success")?.innerText.includes("Merge complete")',
        signal,
        "The PILOT format round trip did not report success.",
      );
      await waitForApiResponses(
        browser,
        uploaded.start,
        ["/api/flights"],
        signal,
        "The PILOT format round trip did not refresh the flights register.",
      );
      await assertFlightExportViewState(fixture);
      const invariants = await assertFlightRowsUnchanged(
        fixture,
        pilotSession.token,
        originalRows,
        roundTripBaseline,
        batteryCyclesBeforePilot,
      );
      flightImportEvidence.pilotFormatRoundTrips.push({
        role: "PILOT",
        format,
        bom,
        file: saved.evidencePath ?? saved.filename,
        fileBytes: saved.bytes,
        previewStatus: uploaded.previewResponse.status,
        importStatus: committed.status,
        ...invariants,
      });
    }
    const pilotPreview = await uploadFlightImport({
      token: pilotSession.token,
      filePath: pilotFile.sourcePath,
      format: "csv",
    });
    if (pilotPreview.previewResponse.status !== 200) {
      throw new Error(
        `The managed PILOT preview returned HTTP ${pilotPreview.previewResponse.status}.`,
      );
    }
    await assertFlightImportPreview({ create: 0, update: 1, noOp: 20 });
    await clickText(cdp, "Import merge", {
      selector: ".flight-import button",
      exact: true,
    });
    const pilotCommit = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === "/api/flight-transfers/import" &&
        event.method === "POST" &&
        event.startedAtSequence > pilotPreview.start,
      signal,
      "The managed PILOT commit did not complete.",
    );
    if (pilotCommit.status !== 200)
      throw new Error(
        `The managed PILOT commit returned HTTP ${pilotCommit.status}.`,
      );
    const persisted = await authenticatedRequest(
      `/api/flights/${changedFlight.id}`,
      { token: pilotSession.token },
    );
    if (persisted.event !== updatedEvent || persisted.durationSeconds !== 330) {
      throw new Error(
        "The authorized PILOT import did not update its managed actual-pilot flight.",
      );
    }
    const auditAfterPilot = await flightAuditSummary(
      pilotSession.token,
      changedFlight.id,
    );
    const commentsAfterPilot = (
      await authenticatedRequest(
        `/api/flights/${changedFlight.id}/comments?page=0&size=100`,
        { token: pilotSession.token },
      )
    ).content;
    const batteryCyclesAfterPilot = (
      await authenticatedRequest(`/api/batteries/${fixture.batteryId}`, {
        token: pilotSession.token,
      })
    ).cycles;
    if (
      auditAfterPilot.length !== auditBeforePilot.length + 1 ||
      JSON.stringify(auditAfterPilot.slice(0, -1)) !==
        JSON.stringify(auditBeforePilot) ||
      !auditAfterPilot.at(-1)?.includes("FLIGHT_CORRECTED") ||
      !auditAfterPilot.at(-1)?.includes(pilotSession.username) ||
      JSON.stringify(commentsAfterPilot) !==
        JSON.stringify(commentsBeforePilot) ||
      batteryCyclesAfterPilot !== batteryCyclesBeforePilot
    ) {
      throw new Error(
        "The managed PILOT update did not persist audit evidence for the authenticated actor.",
      );
    }

    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    const foreignAdminSession = await browserEvaluate(
      cdp,
      `JSON.parse(localStorage.getItem("flightlog.session") ?? "null")`,
    );
    const foreignPilot = await authenticatedRequest("/api/pilots", {
      method: "POST",
      token: foreignAdminSession.token,
      body: { name: GUIDE_EXAMPLES.pilot.foreignControl },
    });
    const foreignModel = await authenticatedRequest("/api/models", {
      method: "POST",
      token: foreignAdminSession.token,
      body: {
        pilotId: foreignPilot.id,
        name: `Feature-T16 foreign model ${setup.pilotName}`,
        buildDate: "2026-01-01",
        status: "READY",
        type: "PLANE",
      },
    });
    const foreignFlight = await authenticatedRequest("/api/flights", {
      method: "POST",
      token: foreignAdminSession.token,
      body: {
        pilotId: foreignPilot.id,
        airfieldId: fixture.filters.airfieldId,
        modelId: foreignModel.id,
        batteryIds: [],
        takeoffAt: "2026-03-01T10:00:00Z",
        durationSeconds: 480,
        event: "Feature-T16 foreign-pilot denial control",
      },
    });
    const foreignRows = await exportRowsForPilot(
      foreignAdminSession.token,
      foreignPilot.id,
    );
    if (foreignRows.length !== 2)
      throw new Error(
        "The foreign-pilot source was not exactly one exported flight.",
      );
    const attemptedRows = originalRows.map((row) => [...row]);
    attemptedRows[1][eventIndex] = "Feature-T16 must-not-apply-before-denial";
    const mixedFile = await makeBrowserFile(
      "feature-t16-pilot-foreign-atomic-denial.csv",
      encodeFlightImportCsv([
        attemptedRows[0],
        attemptedRows[1],
        foreignRows[1],
      ]),
    );
    await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
    const activePilot = await browserEvaluate(
      cdp,
      `JSON.parse(localStorage.getItem("flightlog.session") ?? "null")`,
    );
    await visit(cdp, flightExportFilterUrl(fixture), signal);
    await waitHeading("Flights");
    const allowedBefore = await authenticatedRequest(
      `/api/flights/${changedFlight.id}`,
      { token: activePilot.token },
    );
    const foreignBefore = await authenticatedRequest(
      `/api/flights/${foreignFlight.id}`,
      { token: activePilot.token },
    );
    const allowedAuditBefore = await flightAuditSummary(
      activePilot.token,
      changedFlight.id,
    );
    const foreignAuditBefore = await flightAuditSummary(
      activePilot.token,
      foreignFlight.id,
    );
    const deniedPreview = await uploadFlightImport({
      token: activePilot.token,
      filePath: mixedFile.sourcePath,
      format: "csv",
    });
    if (deniedPreview.previewResponse.status !== 403) {
      throw new Error(
        `A PILOT foreign-actual-pilot file returned HTTP ${deniedPreview.previewResponse.status}.`,
      );
    }
    const allowedAfter = await authenticatedRequest(
      `/api/flights/${changedFlight.id}`,
      { token: activePilot.token },
    );
    const foreignAfter = await authenticatedRequest(
      `/api/flights/${foreignFlight.id}`,
      { token: activePilot.token },
    );
    const allowedAuditAfter = await flightAuditSummary(
      activePilot.token,
      changedFlight.id,
    );
    const foreignAuditAfter = await flightAuditSummary(
      activePilot.token,
      foreignFlight.id,
    );
    if (
      allowedAfter.event !== allowedBefore.event ||
      foreignAfter.event !== foreignBefore.event ||
      JSON.stringify(allowedAuditAfter) !==
        JSON.stringify(allowedAuditBefore) ||
      JSON.stringify(foreignAuditAfter) !== JSON.stringify(foreignAuditBefore)
    ) {
      throw new Error(
        "A denied mixed permitted/foreign-pilot import partially changed flight or audit state.",
      );
    }
    const expectedDenial = issues.indexOf("403 /api/flight-transfers/preview");
    if (expectedDenial >= 0) issues.splice(expectedDenial, 1);
    flightImportEvidence.pilotUpdate = {
      previewStatus: pilotPreview.previewResponse.status,
      importStatus: pilotCommit.status,
      stableKeyMatchedExistingRow: true,
      changedEvent: updatedEvent,
      persisted: true,
      correctionAuditActorMatched: true,
      commentsPreserved: true,
      cyclesPreserved: true,
    };
    flightImportEvidence.pilotForeignDenial = {
      previewStatus: deniedPreview.previewResponse.status,
      permittedRowWasNotApplied: true,
      foreignRowUnchanged: true,
      auditsUnchanged: true,
    };
  };

  const runScopedFlightReplacement = async () => {
    const startDate = "2041-07-15";
    const endDate = "2041-07-16";
    const unselectedPilotName = GUIDE_EXAMPLES.pilot.unselectedControl;
    const unselectedModelName = `Feature-T17 Unselected Model ${setup.pilotName.split(" ").at(-1)}`;
    const events = {
      before: "Feature-T17 selected A before range",
      matchedUpdate: "Feature-T17 selected A matched row",
      missing: "Feature-T17 selected A missing row",
      after: "Feature-T17 selected A after range",
      matchedNoOp: "Feature-T17 selected B matched row",
      unselected: "Feature-T17 unselected pilot control",
      corrected: "Feature-T17 selected A corrected row",
      created: "Feature-T17 selected B new row",
      comment: "Feature-T17 comment retained after scoped removal",
    };

    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await visit(cdp, `${FRONTEND_URL}/pilots`, signal);
    await waitHeading("Pilots");
    await click(cdp, ".page-heading button.button-primary");
    await waitForVisible(
      cdp,
      "#pilot-name",
      "unselected pilot UI setup form",
      signal,
    );
    await setValue(cdp, "#pilot-name", unselectedPilotName);
    await setValue(
      cdp,
      "#pilot-registration",
      `T17-${unselectedPilotName.split(" ").at(-1)}`,
    );
    const pilotCreationStart = browser.apiEventSequence;
    await clickText(cdp, "Save pilot", {
      selector: 'form.modal-body button[type="submit"]',
      exact: true,
    });
    await waitForBrowser(
      cdp,
      '!document.querySelector(".modal-backdrop")',
      signal,
      "The unselected pilot profile form did not close after saving.",
    );
    await waitForApiResponses(
      browser,
      pilotCreationStart,
      ["/api/pilots"],
      signal,
      "The unselected pilot profile did not save through the UI.",
    );
    const unselectedProfile = await findRecordAcrossPages(
      browser,
      unselectedPilotName,
      signal,
    );
    const unselectedPilotId = Number(unselectedProfile.path.split("/").at(-1));
    if (!Number.isInteger(unselectedPilotId))
      throw new Error("The UI-created unselected pilot had no record ID.");

    await visit(cdp, `${FRONTEND_URL}/models`, signal);
    await waitHeading("Models");
    await click(cdp, ".page-heading button.button-primary");
    await waitForVisible(
      cdp,
      "#model-pilot",
      "unselected pilot model UI setup form",
      signal,
    );
    await selectOption(cdp, "#model-pilot", unselectedPilotName, signal, {
      exact: true,
    });
    await setValue(cdp, "#model-name", unselectedModelName);
    await selectOption(cdp, "#model-type", "Plane", signal, { exact: true });
    await selectOption(cdp, "#model-status", "Ready", signal, { exact: true });
    const modelCreationStart = browser.apiEventSequence;
    await clickText(cdp, "Save model", {
      selector: 'form.modal-body button[type="submit"]',
      exact: true,
    });
    await waitForBrowser(
      cdp,
      '!document.querySelector(".modal-backdrop")',
      signal,
      "The unselected pilot model form did not close after saving.",
    );
    await waitForApiResponses(
      browser,
      modelCreationStart,
      ["/api/models"],
      signal,
      "The unselected pilot model did not save through the UI.",
    );
    const unselectedModel = await findRecordAcrossPages(
      browser,
      unselectedModelName,
      signal,
    );
    const unselectedModelId = Number(unselectedModel.path.split("/").at(-1));
    if (!Number.isInteger(unselectedModelId))
      throw new Error("The UI-created unselected model had no record ID.");

    const flightSetup = [
      {
        pilotName: setup.pilotName,
        modelName: setup.guideModelName,
        event: events.before,
        takeoffAt: "2041-07-14T12:00:00Z",
      },
      {
        pilotName: setup.pilotName,
        modelName: setup.guideModelName,
        event: events.matchedUpdate,
        takeoffAt: `${startDate}T00:00:00Z`,
      },
      {
        pilotName: setup.pilotName,
        modelName: setup.guideModelName,
        event: events.missing,
        takeoffAt: `${startDate}T12:00:00Z`,
      },
      {
        pilotName: setup.pilotName,
        modelName: setup.guideModelName,
        event: events.after,
        takeoffAt: "2041-07-17T00:10:00Z",
      },
      {
        pilotName: setup.sharedPilotName,
        modelName: setup.guideModelName,
        event: events.matchedNoOp,
        takeoffAt: `${endDate}T23:59:59Z`,
      },
    ];
    await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
    await visit(cdp, `${FRONTEND_URL}/flights`, signal);
    await waitHeading("Flights");
    const managedFlightSelections = [];
    for (const flight of flightSetup) {
      managedFlightSelections.push(
        await createFlightThroughUi(
          browser,
          {
            ...flight,
            airfieldName: setup.guideAirfieldName,
            durationSeconds: 300,
            minutesAfterPastHour: 10,
          },
          signal,
        ),
      );
    }
    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await visit(cdp, `${FRONTEND_URL}/flights`, signal);
    await waitHeading("Flights");
    const unselectedFlightSelection = await createFlightThroughUi(
      browser,
      {
        pilotName: unselectedPilotName,
        modelName: unselectedModelName,
        airfieldName: setup.guideAirfieldName,
        durationSeconds: 300,
        event: events.unselected,
        minutesAfterPastHour: 10,
        takeoffAt: `${startDate}T12:00:00Z`,
      },
      signal,
    );

    const adminSession = await browserEvaluate(
      cdp,
      'JSON.parse(localStorage.getItem("flightlog.session") ?? "null")',
    );
    const allFlights = async (token) => {
      const first = await authenticatedRequest("/api/flights?page=0&size=100", {
        token,
      });
      const content = [...first.content];
      for (let page = 1; page < first.totalPages; page += 1) {
        content.push(
          ...(
            await authenticatedRequest(`/api/flights?page=${page}&size=100`, {
              token,
            })
          ).content,
        );
      }
      return content;
    };
    const beforeFlights = await allFlights(adminSession.token);
    const flightByEvent = (event) => {
      const matches = beforeFlights.filter((flight) => flight.event === event);
      if (matches.length !== 1)
        throw new Error(
          `The synthetic flight "${event}" was not uniquely persisted.`,
        );
      return matches[0];
    };
    const pilotAId = managedFlightSelections[0].selectedResourceIds.pilotId;
    const pilotBId = managedFlightSelections.at(-1).selectedResourceIds.pilotId;
    const unselectedPilotIdFromForm =
      unselectedFlightSelection.selectedResourceIds.pilotId;
    const missingFlight = flightByEvent(events.missing);
    const beforeFlight = flightByEvent(events.before);
    const matchedFlight = flightByEvent(events.matchedUpdate);
    const afterFlight = flightByEvent(events.after);
    const noOpFlight = flightByEvent(events.matchedNoOp);
    const unselectedFlight = flightByEvent(events.unselected);
    if (
      missingFlight.pilotId !== pilotAId ||
      beforeFlight.pilotId !== pilotAId ||
      matchedFlight.pilotId !== pilotAId ||
      afterFlight.pilotId !== pilotAId ||
      noOpFlight.pilotId !== pilotBId ||
      unselectedFlight.pilotId !== unselectedPilotIdFromForm ||
      unselectedPilotIdFromForm !== unselectedPilotId
    ) {
      throw new Error(
        "The UI-created boundary and control flights did not retain their selected actual pilots.",
      );
    }

    await visit(cdp, detailPath("flights", missingFlight.id), signal);
    await waitForElementTextIncludes(
      cdp,
      ".detail-grid",
      events.missing,
      signal,
      "the flight detail record selected for removal",
    );
    await waitForVisible(
      cdp,
      "#comment-text",
      "linked comment on the flight to be removed",
      signal,
    );
    await setValue(cdp, "#comment-text", events.comment);
    const commentRequestStart = browser.apiEventSequence;
    await clickText(cdp, "Add comment", { exact: true });
    await waitForApiResponses(
      browser,
      commentRequestStart,
      [`/api/flights/${missingFlight.id}/comments`],
      signal,
      "The linked comment did not save through the UI.",
    );
    await waitForElementTextIncludes(
      cdp,
      ".activity-list",
      events.comment,
      signal,
      "the linked comment on the flight to be removed",
    );

    const findPilotReference = async (name) => {
      const first = await authenticatedRequest(
        "/api/flight-transfers/references?kind=pilot&page=0&size=20",
        { token: adminSession.token },
      );
      const matches = [
        ...first.content.filter((reference) => reference.name === name),
      ];
      for (let page = 1; page < first.totalPages; page += 1) {
        const result = await authenticatedRequest(
          `/api/flight-transfers/references?kind=pilot&page=${page}&size=20`,
          { token: adminSession.token },
        );
        matches.push(
          ...result.content.filter((reference) => reference.name === name),
        );
      }
      if (matches.length !== 1)
        throw new Error(
          `The pilot "${name}" had no unique stable-key selector reference.`,
        );
      return matches[0];
    };
    const [pilotAReference, pilotBReference] = await Promise.all([
      findPilotReference(setup.pilotName),
      findPilotReference(setup.sharedPilotName),
    ]);
    const selectedPilotKeys = [pilotAReference.key, pilotBReference.key];
    const csvRowsA = await exportRowsForPilot(adminSession.token, pilotAId);
    const csvRowsB = await exportRowsForPilot(adminSession.token, pilotBId);
    const eventIndex = FLIGHT_EXPORT_HEADERS.indexOf("event");
    const durationIndex = FLIGHT_EXPORT_HEADERS.indexOf("durationSeconds");
    const keyIndex = FLIGHT_EXPORT_HEADERS.indexOf("key");
    const takeoffIndex = FLIGHT_EXPORT_HEADERS.indexOf("takeoffAt");
    const rowForEvent = (rows, event) => {
      const matches = rows.slice(1).filter((row) => row[eventIndex] === event);
      if (matches.length !== 1)
        throw new Error(`The CSV source row "${event}" was not unique.`);
      return [...matches[0]];
    };
    const updateRow = rowForEvent(csvRowsA, events.matchedUpdate);
    updateRow[eventIndex] = events.corrected;
    updateRow[durationIndex] = "777";
    const noOpRow = rowForEvent(csvRowsB, events.matchedNoOp);
    const newRow = [...noOpRow];
    newRow[keyIndex] = randomUUID();
    newRow[eventIndex] = events.created;
    newRow[takeoffIndex] = `${endDate}T23:50:00Z`;
    const replacementBytes = encodeFlightImportCsv([
      csvRowsA[0],
      updateRow,
      noOpRow,
      newRow,
    ]);
    const replacementFile = await makeBrowserFile(
      "feature-t17-flight-replace-selected-pilots.csv",
      replacementBytes,
    );
    const foreignRows = await exportRowsForPilot(
      adminSession.token,
      unselectedPilotIdFromForm,
    );
    const foreignFile = await makeBrowserFile(
      "feature-t17-flight-replace-foreign-pilot.csv",
      encodeFlightImportCsv([
        foreignRows[0],
        rowForEvent(foreignRows, events.unselected),
      ]),
    );
    const beforeBackup = await authenticatedRequest(
      "/api/data-transfers/backup",
      { token: adminSession.token },
    );
    const unchangedBackupCollections = (backup) =>
      Object.keys(beforeBackup)
        .filter(
          (name) =>
            !["flights", "auditEntries", "historicalTargets"].includes(name),
        )
        .every(
          (name) =>
            JSON.stringify(backup[name]) === JSON.stringify(beforeBackup[name]),
        );
    flightReplaceEvidence.syntheticSetup = {
      provenance:
        "Two managed pilots, an unselected pilot, associated models, five selected-scope boundary/match flights, and one unselected control were created through the browser UI; a linked comment was added in the flight detail UI.",
      sourceFiles: {
        replacement: path.basename(
          replacementFile.evidencePath ?? replacementFile.sourcePath,
        ),
        foreignPilotDenial: path.basename(
          foreignFile.evidencePath ?? foreignFile.sourcePath,
        ),
        provenance:
          "The replacement rows were derived from authenticated browser-exported CSV rows; the denial row was exported for the unselected pilot.",
      },
      selectedPilotCount: selectedPilotKeys.length,
      unselectedPilotControlCreated: true,
      utcDates: { from: startDate, to: endDate, boundsInclusive: true },
      flightRows: {
        before: true,
        startBoundary: true,
        insideMissing: true,
        endBoundary: true,
        after: true,
        unselectedInside: true,
      },
      fileRows: { update: 1, noOp: 1, create: 1 },
      linkedCommentCreated: true,
    };

    const chooseReplaceScope = async (pilotReferences, filePath) => {
      await waitForBrowser(
        cdp,
        `Boolean(document.querySelector('#flight-import-mode'))`,
        signal,
        "The flight import mode selector did not appear.",
      );
      const initialMode = await browserEvaluate(
        cdp,
        'document.querySelector("#flight-import-mode").value',
      );
      if (initialMode !== "merge")
        throw new Error("The flight import dialog did not default to Merge.");
      await selectOption(
        cdp,
        "#flight-import-mode",
        "Replace scoped history",
        signal,
        { exact: true },
      );
      await waitForBrowser(
        cdp,
        `Boolean(document.querySelector('.pilot-scope'))` +
          ` && !document.querySelector('.pilot-scope [role="status"]')`,
        signal,
        "The writable pilot scope references did not finish loading.",
      );
      const pilotLabels = pilotReferences.map(
        (reference) =>
          `${reference.name}${reference.context ? ` · ${reference.context}` : ""}`,
      );
      for (const pilotLabel of pilotLabels) {
        await clickText(cdp, pilotLabel, {
          selector: "label.pilot-scope-option",
          exact: true,
        });
      }
      await setValue(cdp, "#flight-replace-from", startDate);
      await setValue(cdp, "#flight-replace-to", endDate);
      await setBrowserFile(cdp, "#flight-import-file", filePath);
      const state = await browserEvaluate(
        cdp,
        `(() => ({
        mode: document.querySelector('#flight-import-mode')?.value,
        selectedCount: document.querySelectorAll('.pilot-scope-option input:checked').length,
        names: [...document.querySelectorAll('.pilot-scope-option input:checked')]
          .map((input) => input.closest('label')?.innerText.trim()),
        fromDate: document.querySelector('#flight-replace-from')?.value,
        toDate: document.querySelector('#flight-replace-to')?.value,
        fileCount: document.querySelector('#flight-import-file')?.files.length,
      }))()`,
      );
      if (
        state.mode !== "replace" ||
        state.selectedCount !== pilotReferences.length ||
        !pilotLabels.every((label) => state.names.includes(label)) ||
        state.fromDate !== startDate ||
        state.toDate !== endDate ||
        state.fileCount !== 1
      ) {
        throw new Error(
          `The visible replacement scope was incomplete: ${JSON.stringify(state)}.`,
        );
      }
      return { initialMode, state };
    };
    const previewFromUi = async () => {
      const start = browser.apiEventSequence;
      await clickText(cdp, "Preview replacement", {
        selector: ".flight-import button",
        exact: true,
      });
      const response = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/flight-transfers/preview" &&
          event.method === "POST" &&
          event.startedAtSequence > start,
        signal,
        "The scoped replacement preview did not complete.",
      );
      return { start, response };
    };

    await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
    await visit(cdp, `${FRONTEND_URL}/flights`, signal);
    await waitHeading("Flights");
    await clickText(cdp, "Import flights", { exact: true });
    const pilotScope = await chooseReplaceScope(
      [pilotAReference, pilotBReference],
      replacementFile.sourcePath,
    );
    const pilotPreview = await previewFromUi();
    if (pilotPreview.response.status !== 200) {
      throw new Error(
        `The managed PILOT scoped preview returned HTTP ${pilotPreview.response.status}.`,
      );
    }
    const pilotPreviewText = await assertFlightImportPreview({
      create: 1,
      update: 1,
      noOp: 1,
      remove: 1,
    });
    await waitForElementTextIncludes(
      cdp,
      ".flight-import .replace-warning",
      "selected pilot/date scope",
      signal,
      "the explicit scoped removal warning",
    );
    await waitForElementTextIncludes(
      cdp,
      ".flight-import .scope-summary",
      setup.pilotName,
      signal,
      "the visible first selected pilot name",
    );
    await waitForElementTextIncludes(
      cdp,
      ".flight-import .scope-summary",
      setup.sharedPilotName,
      signal,
      "the visible second selected pilot name",
    );
    await waitForElementTextIncludes(
      cdp,
      ".flight-import .scope-summary",
      `${startDate} through ${endDate} UTC (inclusive)`,
      signal,
      "the inclusive UTC date scope",
    );
    const pilotConfirmationDisabled = await browserEvaluate(
      cdp,
      'document.querySelector(".flight-import .preview-result .button-primary")?.disabled === true',
    );
    if (!pilotConfirmationDisabled)
      throw new Error(
        "Replacement was enabled before separate destructive confirmation.",
      );
    await capture("pilot-flight-import-desktop", setup.sharedPilotName);
    const pilotPreviewScreenshot = await captureTicketEvidence(
      cdp,
      evidenceDir,
      "feature-t17-pilot-scoped-replacement-preview",
    );
    flightReplaceEvidence.pilotPreview = {
      status: pilotPreview.response.status,
      counts: { create: 1, update: 1, noOp: 1, remove: 1 },
      initialMode: pilotScope.initialMode,
      selectedPilotCount: pilotScope.state.selectedCount,
      namesDisplayed: true,
      dateBoundsDisplayedInclusive: true,
      warningDisplayed: true,
      separateConfirmationRequired: pilotConfirmationDisabled,
      renderedSummary: pilotPreviewText,
      screenshot: pilotPreviewScreenshot,
    };

    const noRequestBaseline = browser.apiEventSequence;
    await waitForNoNewApiRequests(
      browser,
      noRequestBaseline,
      signal,
      "The preview reads did not settle before the actual browser keyboard Cancel check.",
    );
    const cancelFocus = await focusNextByKeyboard(
      cdp,
      (focus) => focus.text === "Cancel" && focus.tagName === "BUTTON",
      "flight import preview Cancel button",
      signal,
    );
    const previewCancelRequestStart = browser.apiEventSequence;
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForBrowser(
      cdp,
      '!document.querySelector(".flight-import")',
      signal,
      "Actual browser keyboard Enter did not dismiss the replacement preview.",
    );
    const restoredFocus = await readBrowserFocus(cdp);
    if (
      restoredFocus.text !== "Import flights" ||
      restoredFocus.tagName !== "BUTTON"
    ) {
      throw new Error(
        `Keyboard Cancel did not restore focus to the invoking button: ${JSON.stringify(restoredFocus)}.`,
      );
    }
    await waitForNoNewApiRequests(
      browser,
      previewCancelRequestStart,
      signal,
      "The keyboard-cancelled preview started a request after cancellation.",
    );
    const cancelledMutation = browser.apiEvents.some(
      (event) =>
        event.type === "request" &&
        event.startedAtSequence > previewCancelRequestStart &&
        event.method === "POST" &&
        [
          "/api/flight-transfers/preview",
          "/api/flight-transfers/import",
        ].includes(event.pathname),
    );
    if (cancelledMutation)
      throw new Error(
        "Keyboard Cancel started a flight import/preview mutation request.",
      );
    const cancelScreenshot = await captureTicketEvidence(
      cdp,
      evidenceDir,
      "feature-t17-pilot-replacement-keyboard-cancel-focus-restored",
    );
    flightReplaceEvidence.keyboardCancel = {
      inputSequence: [...cancelFocus.inputSequence, "Enter"],
      focusBefore: cancelFocus.focus.text,
      focusAfter: restoredFocus.text,
      viewport:
        cancelScreenshot?.viewport ??
        (await browserEvaluate(
          cdp,
          "({ width: innerWidth, height: innerHeight })",
        )),
      requestStarted: false,
      screenshot: cancelScreenshot,
    };

    await clickText(cdp, "Import flights", { exact: true });
    await chooseReplaceScope(
      [pilotAReference, pilotBReference],
      foreignFile.sourcePath,
    );
    const denial = await previewFromUi();
    if (denial.response.status !== 403) {
      throw new Error(
        `The foreign-actual-pilot PILOT replacement preview returned HTTP ${denial.response.status}.`,
      );
    }
    await waitForBrowser(
      cdp,
      'Boolean(document.querySelector(".flight-import [role=alert]"))',
      signal,
      "The foreign-pilot denial was not rendered in the import panel.",
    );
    const retainedErrorState = await browserEvaluate(
      cdp,
      `(() => ({
      selectedCount: document.querySelectorAll('.pilot-scope-option input:checked').length,
      fromDate: document.querySelector('#flight-replace-from')?.value,
      toDate: document.querySelector('#flight-replace-to')?.value,
      fileCount: document.querySelector('#flight-import-file')?.files.length,
    }))()`,
    );
    if (
      retainedErrorState.selectedCount !== 2 ||
      retainedErrorState.fromDate !== startDate ||
      retainedErrorState.toDate !== endDate ||
      retainedErrorState.fileCount !== 1
    ) {
      throw new Error(
        "The denied foreign-pilot preview did not preserve the valid replacement choices.",
      );
    }
    const unchangedAfterDenial = await authenticatedRequest(
      "/api/data-transfers/backup",
      { token: adminSession.token },
    );
    if (JSON.stringify(unchangedAfterDenial) !== JSON.stringify(beforeBackup)) {
      throw new Error(
        "The denied foreign-pilot preview changed application or engagement history.",
      );
    }
    const expectedDenialIssue = issues.indexOf(
      "403 /api/flight-transfers/preview",
    );
    if (expectedDenialIssue >= 0) issues.splice(expectedDenialIssue, 1);
    flightReplaceEvidence.foreignPilotDenial = {
      status: denial.response.status,
      selectedChoicesPreserved: true,
      noApplicationOrHistoryChanges: true,
      renderedError: true,
    };

    await signIn(cdp, FRONTEND_URL, setup.admin, signal);
    await visit(cdp, `${FRONTEND_URL}/flights`, signal);
    await waitHeading("Flights");
    await clickText(cdp, "Import flights", { exact: true });
    const adminScope = await chooseReplaceScope(
      [pilotAReference, pilotBReference],
      replacementFile.sourcePath,
    );
    const adminPreview = await previewFromUi();
    if (adminPreview.response.status !== 200) {
      throw new Error(
        `The ADMIN scoped replacement preview returned HTTP ${adminPreview.response.status}.`,
      );
    }
    await assertFlightImportPreview({
      create: 1,
      update: 1,
      noOp: 1,
      remove: 1,
    });
    await click(cdp, ".flight-import .preview-result .replace-confirm input");
    const confirmationEnabled = await browserEvaluate(
      cdp,
      'document.querySelector(".flight-import .preview-result .button-primary")?.disabled === false',
    );
    if (!confirmationEnabled)
      throw new Error(
        "The explicit replacement confirmation did not enable the commit action.",
      );
    await capture("admin-flight-import-desktop", setup.sharedPilotName);
    const adminPreviewScreenshot = await captureTicketEvidence(
      cdp,
      evidenceDir,
      "feature-t17-admin-scoped-replacement-preview",
    );
    const importRequestStart = browser.apiEventSequence;
    await clickText(cdp, "Confirm replacement", {
      selector: ".flight-import button",
      exact: true,
    });
    const importResponse = await waitForApiEvent(
      browser,
      (event) =>
        event.type === "response" &&
        event.pathname === "/api/flight-transfers/import" &&
        event.method === "POST" &&
        event.startedAtSequence > importRequestStart,
      signal,
      "The confirmed scoped replacement did not complete.",
    );
    if (importResponse.status !== 200) {
      throw new Error(
        `The confirmed ADMIN scoped replacement returned HTTP ${importResponse.status}.`,
      );
    }
    await waitForBrowser(
      cdp,
      'document.querySelector(".inline-state.state-success")?.innerText' +
        '.includes("Replacement complete: 1 created, 1 updated, 1 removed, 1 unchanged")',
      signal,
      "The successful replacement did not report its exact committed counts.",
    );
    await waitForApiResponses(
      browser,
      importRequestStart,
      ["/api/flights"],
      signal,
      "The committed replacement did not refresh the flights register.",
    );
    const afterFlights = await allFlights(adminSession.token);
    const flightWithEvent = (list, event) => {
      const matches = list.filter((flight) => flight.event === event);
      if (matches.length > 1)
        throw new Error(`The flight event "${event}" appeared more than once.`);
      return matches[0] ?? null;
    };
    const updatedAfter = flightWithEvent(afterFlights, events.corrected);
    const noOpAfter = flightWithEvent(afterFlights, events.matchedNoOp);
    const createdAfter = flightWithEvent(afterFlights, events.created);
    const removedAfter = flightWithEvent(afterFlights, events.missing);
    const beforeAfter = flightWithEvent(afterFlights, events.before);
    const afterAfter = flightWithEvent(afterFlights, events.after);
    const unselectedAfter = flightWithEvent(afterFlights, events.unselected);
    if (
      !updatedAfter ||
      updatedAfter.id !== matchedFlight.id ||
      updatedAfter.durationSeconds !== 777 ||
      !noOpAfter ||
      noOpAfter.id !== noOpFlight.id ||
      !createdAfter ||
      createdAfter.pilotId !== pilotBId ||
      removedAfter ||
      !beforeAfter ||
      beforeAfter.id !== beforeFlight.id ||
      !afterAfter ||
      afterAfter.id !== afterFlight.id ||
      !unselectedAfter ||
      unselectedAfter.id !== unselectedFlight.id
    ) {
      throw new Error(
        "The scoped replacement did not preserve matched identity and out-of-scope flight state.",
      );
    }
    const afterBackup = await authenticatedRequest(
      "/api/data-transfers/backup",
      { token: adminSession.token },
    );
    if (!unchangedBackupCollections(afterBackup)) {
      throw new Error(
        "Scoped replacement modified a non-flight collection, linked comments, or battery cycles.",
      );
    }
    const missingKey = rowForEvent(csvRowsA, events.missing)[keyIndex];
    const target = afterBackup.historicalTargets.find(
      (entry) => entry.type === "FLIGHT" && entry.key === missingKey,
    );
    const retainedComment = afterBackup.comments.find(
      (entry) => entry.text === events.comment,
    );
    const removalAudit = afterBackup.auditEntries.find(
      (entry) =>
        entry.action === "FLIGHT_REMOVED" &&
        entry.targetType === "FLIGHT" &&
        entry.targetKey === missingKey,
    );
    if (
      !target?.removed ||
      retainedComment?.targetType !== "FLIGHT" ||
      retainedComment?.targetKey !== missingKey ||
      !removalAudit ||
      removalAudit.actorUsername !== setup.admin.username
    ) {
      throw new Error(
        "The removed flight did not retain typed comment/audit identity and removal actor context.",
      );
    }

    const backupJson = JSON.stringify(afterBackup);
    const backupForm = new FormData();
    backupForm.append(
      "file",
      new Blob([backupJson], { type: "application/json" }),
      "feature-t17-flight-replace-complete-backup.json",
    );
    const backupPreviewResponse = await fetch(
      `${BACKEND_URL}/api/data-transfers/backup/preview?mode=merge`,
      {
        method: "POST",
        headers: { Authorization: `Bearer ${adminSession.token}` },
        body: backupForm,
      },
    );
    const backupPreviewPayload = await backupPreviewResponse.json();
    if (
      !backupPreviewResponse.ok ||
      typeof backupPreviewPayload.previewToken !== "string"
    ) {
      throw new Error(
        `The complete JSON backup preview returned HTTP ${backupPreviewResponse.status}.`,
      );
    }
    const importForm = new FormData();
    importForm.append(
      "file",
      new Blob([backupJson], { type: "application/json" }),
      "feature-t17-flight-replace-complete-backup.json",
    );
    importForm.append("mode", "merge");
    importForm.append("previewToken", backupPreviewPayload.previewToken);
    const backupImportResponse = await fetch(
      `${BACKEND_URL}/api/data-transfers/backup/import`,
      {
        method: "POST",
        headers: { Authorization: `Bearer ${adminSession.token}` },
        body: importForm,
      },
    );
    if (!backupImportResponse.ok) {
      throw new Error(
        `The complete JSON backup merge returned HTTP ${backupImportResponse.status}.`,
      );
    }
    const afterRoundTrip = await authenticatedRequest(
      "/api/data-transfers/backup",
      { token: adminSession.token },
    );
    const afterRoundTripTarget = afterRoundTrip.historicalTargets.find(
      (entry) => entry.type === "FLIGHT" && entry.key === missingKey,
    );
    const afterRoundTripComment = afterRoundTrip.comments.find(
      (entry) => entry.text === events.comment,
    );
    const afterRoundTripAudit = afterRoundTrip.auditEntries.find(
      (entry) =>
        entry.action === "FLIGHT_REMOVED" &&
        entry.targetType === "FLIGHT" &&
        entry.targetKey === missingKey,
    );
    if (
      !afterRoundTripTarget?.removed ||
      !afterRoundTripComment ||
      !afterRoundTripAudit ||
      afterFlights.some((flight) => flight.id === missingFlight.id) ||
      !unchangedBackupCollections(afterRoundTrip)
    ) {
      throw new Error(
        "The complete JSON merge round trip lost or rebound removed-flight history.",
      );
    }
    flightReplaceEvidence.adminReplacement = {
      previewStatus: adminPreview.response.status,
      importStatus: importResponse.status,
      counts: { create: 1, update: 1, noOp: 1, remove: 1 },
      separateConfirmationRequired: true,
      matchingIdPreserved:
        updatedAfter.id === matchedFlight.id && noOpAfter.id === noOpFlight.id,
      missingScopedFlightRemoved: removedAfter === null,
      beforeAndAfterDateFlightsPreserved:
        beforeAfter.id === beforeFlight.id && afterAfter.id === afterFlight.id,
      unselectedPilotFlightPreserved:
        unselectedAfter.id === unselectedFlight.id,
      unrelatedCollectionsCommentsAndCyclesUnchanged: true,
      typedHistoricalCommentAndRemovalAuditPreserved: true,
      removalAuditActorMatched: true,
      screenshots: { preview: adminPreviewScreenshot },
    };
    flightReplaceEvidence.jsonRoundTrip = {
      previewStatus: backupPreviewResponse.status,
      importStatus: backupImportResponse.status,
      removedTargetStillTypedAndRemoved: Boolean(afterRoundTripTarget?.removed),
      linkedCommentAndRemovalAuditStillTargetRemovedKey: Boolean(
        afterRoundTripComment && afterRoundTripAudit,
      ),
      removedNumericFlightIdNotRebound: !afterFlights.some(
        (flight) => flight.id === missingFlight.id,
      ),
      unrelatedCollectionsAndCyclesUnchanged: true,
    };
    void adminScope;
  };

  await scenario("ADMIN", "flight-export-admin-saved-files", async () => {
    flightExportEvidence.roleScreenshots ??= {};
    flightExportEvidence.roleScreenshots.ADMIN = await runRoleFlightExports(
      "ADMIN",
      setup.admin,
    );
  });
  await scenario("PILOT", "flight-export-pilot-saved-files", async () => {
    flightExportEvidence.roleScreenshots ??= {};
    flightExportEvidence.roleScreenshots.PILOT = await runRoleFlightExports(
      "PILOT",
      setup.pilot,
    );
  });
  await scenario("VIEWER", "flight-export-viewer-saved-files", async () => {
    flightExportEvidence.roleScreenshots ??= {};
    flightExportEvidence.roleScreenshots.VIEWER = await runRoleFlightExports(
      "VIEWER",
      setup.viewer,
    );
  });
  await scenario("ADMIN", "flight-import-admin-roundtrip", async () => {
    await runAdminFlightImportRoundTrips();
  });
  await scenario("PILOT", "flight-import-pilot-authorization", async () => {
    await runPilotFlightImportAuthorization();
  });
  await scenario("ADMIN", "flight-replace-scoped-ui", async () => {
    await runScopedFlightReplacement();
  });

  await scenario(
    "PILOT",
    "flight-import-pending-same-route-revisit",
    async () => {
      const fixture = await prepareFlightExportFixture();
      const source = flightImportFiles.get("pilot-csv-plain");
      if (!source)
        throw new Error(
          "The saved PILOT CSV prerequisite is missing for import navigation checks.",
        );
      await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
      const session = await browserEvaluate(
        cdp,
        `JSON.parse(localStorage.getItem("flightlog.session") ?? "null")`,
      );
      flightImportEvidence.pendingNavigation = [];
      for (const phase of ["preview", "import"]) {
        await visit(cdp, flightExportFilterUrl(fixture), signal);
        await waitHeading("Flights");
        if (phase === "preview") {
          await clickText(cdp, "Import flights", { exact: true });
          await setBrowserFile(cdp, "#flight-import-file", source.path);
        } else {
          const uploaded = await uploadFlightImport({
            token: session.token,
            filePath: source.path,
            format: "csv",
          });
          if (uploaded.previewResponse.status !== 200)
            throw new Error("The pending-import preview prerequisite failed.");
          await waitForBrowser(
            cdp,
            'Boolean(document.querySelector(".flight-import .preview-result"))',
            signal,
            "The pending-import preview did not render.",
          );
        }
        const requestStart = browser.apiEventSequence;
        const pending = {};
        const route = `/api/flight-transfers/${phase}`;
        const removeListener = cdp.on("Fetch.requestPaused", (request) => {
          if (new URL(request.request.url).pathname === route)
            pending.request = request;
        });
        await cdp.send("Fetch.enable", {
          patterns: [
            {
              urlPattern: `*://127.0.0.1:5173${route}*`,
              requestStage: "Request",
            },
          ],
        });
        try {
          await clickText(
            cdp,
            phase === "preview" ? "Preview merge" : "Import merge",
            { selector: ".flight-import button", exact: true },
          );
          const paused = await waitForFetchPause(route, pending, signal);
          const busy = await browserEvaluate(
            cdp,
            'Boolean(document.querySelector(".flight-import [role=status]")) && document.querySelector("#flight-import-format").disabled',
          );
          if (!busy)
            throw new Error(
              `The pending ${phase} did not expose a locked, accessible pending state.`,
            );
          await click(cdp, '.primary-nav a[href="/models"]');
          await waitHeading("Models");
          await browserEvaluate(cdp, "history.back(); true");
          await waitHeading("Flights");
          await cdp.send("Fetch.continueRequest", {
            requestId: paused.requestId,
          });
          const response = await waitForApiEvent(
            browser,
            (event) =>
              event.type === "response" &&
              event.pathname === route &&
              event.method === "POST" &&
              event.startedAtSequence > requestStart,
            signal,
            `The deferred import ${phase} did not complete.`,
          );
          if (response.status !== 200)
            throw new Error(
              `The deferred import ${phase} returned HTTP ${response.status}.`,
            );
          await waitForBrowser(
            cdp,
            '!document.querySelector(".flight-import") && !document.querySelector(".inline-state.state-success")',
            signal,
            `The stale ${phase} changed the revisited Flights page.`,
          );
          flightImportEvidence.pendingNavigation.push({
            phase,
            status: response.status,
            destination: "Flights → Models → same filtered Flights route",
            pendingControlsLocked: true,
            stalePanelAbsent: true,
            staleSuccessAbsent: true,
          });
        } finally {
          removeListener();
          await cdp.send("Fetch.disable");
        }
      }
    },
  );

  await scenario("PILOT", "flight-export-pending-navigation", async () => {
    const fixture = await prepareFlightExportFixture();
    await signIn(cdp, FRONTEND_URL, setup.pilot, signal);
    await visit(cdp, flightExportFilterUrl(fixture), signal);
    await waitHeading("Flights");
    await assertFlightExportViewState(fixture);
    const downloadsBefore = browser.downloads.length;
    const requestStart = browser.apiEventSequence;
    const pending = {};
    const removeListener = cdp.on("Fetch.requestPaused", (request) => {
      if (
        new URL(request.request.url).pathname === "/api/flight-transfers/export"
      )
        pending.request = request;
    });
    await cdp.send("Fetch.enable", {
      patterns: [
        {
          urlPattern: "*://127.0.0.1:5173/api/flight-transfers/export*",
          requestStage: "Request",
        },
      ],
    });
    try {
      await click(cdp, ".flight-export-controls button");
      await waitForBrowser(
        cdp,
        'document.querySelector(".flight-export-controls [role=status]")?.innerText.includes("Preparing")',
        signal,
        "The export control did not expose its pending state.",
      );
      const paused = await waitForFetchPause(
        "/api/flight-transfers/export",
        pending,
        signal,
      );
      await click(cdp, '.primary-nav a[href="/models"]');
      await waitHeading("Models");
      await cdp.send("Fetch.continueRequest", { requestId: paused.requestId });
      const response = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/flight-transfers/export" &&
          event.method === "GET" &&
          event.startedAtSequence > requestStart,
        signal,
        "The deferred flight export request did not complete after navigation.",
      );
      if (
        response.status !== 200 ||
        browser.downloads.length !== downloadsBefore
      ) {
        throw new Error(
          "A pending export response after navigation activated a stale download.",
        );
      }
      await visit(cdp, flightExportFilterUrl(fixture), signal);
      await waitHeading("Flights");
      await assertTextAbsent(
        cdp,
        "Saved flight-history.csv",
        "stale export success after navigation",
      );
      flightExportEvidence.pendingNavigation = {
        requestPaused: true,
        responseStatus: response.status,
        destinationDuringResponse: "/models",
        downloadActivated: false,
        staleSuccessShown: false,
      };
    } finally {
      removeListener();
      await cdp.send("Fetch.disable").catch(() => {});
    }
  });

  await scenario("VIEWER", "flight-export-error-state", async () => {
    const fixture = await prepareFlightExportFixture();
    await signIn(cdp, FRONTEND_URL, setup.viewer, signal);
    await visit(cdp, flightExportFilterUrl(fixture), signal);
    await waitHeading("Flights");
    await assertFlightExportViewState(fixture);
    const downloadsBefore = browser.downloads.length;
    const requestStart = browser.apiEventSequence;
    const failure = {};
    const removeListener = cdp.on("Fetch.requestPaused", (request) => {
      if (
        new URL(request.request.url).pathname === "/api/flight-transfers/export"
      )
        failure.request = request;
    });
    await cdp.send("Fetch.enable", {
      patterns: [
        {
          urlPattern: "*://127.0.0.1:5173/api/flight-transfers/export*",
          requestStage: "Request",
        },
      ],
    });
    try {
      await click(cdp, ".flight-export-controls button");
      const paused = await waitForFetchPause(
        "/api/flight-transfers/export",
        failure,
        signal,
      );
      const body = Buffer.from(
        JSON.stringify({
          timestamp: new Date().toISOString(),
          status: 503,
          error: "Service Unavailable",
          message: "Synthetic flight export failure.",
          fieldErrors: {},
        }),
      ).toString("base64");
      await cdp.send("Fetch.fulfillRequest", {
        requestId: paused.requestId,
        responseCode: 503,
        responseHeaders: [{ name: "Content-Type", value: "application/json" }],
        body,
      });
      await waitForBrowser(
        cdp,
        'document.querySelector(".flight-export-controls [role=alert]")?.innerText' +
          '.includes("Synthetic flight export failure.")',
        signal,
        "The export UI did not show its synthetic failure state.",
      );
      const response = await waitForApiEvent(
        browser,
        (event) =>
          event.type === "response" &&
          event.pathname === "/api/flight-transfers/export" &&
          event.method === "GET" &&
          event.startedAtSequence > requestStart,
        signal,
        "The synthetic flight export failure response was not observed.",
      );
      if (
        response.status !== 503 ||
        browser.downloads.length !== downloadsBefore
      ) {
        throw new Error(
          "The failed flight export did not remain a visible error without downloading.",
        );
      }
      const expectedIssue = "503 /api/flight-transfers/export";
      const issueIndex = issues.indexOf(expectedIssue);
      if (issueIndex >= 0) issues.splice(issueIndex, 1);
      flightExportEvidence.errorState = {
        injectedResponseStatus: response.status,
        renderedMessage: true,
        downloadActivated: false,
      };
    } finally {
      removeListener();
      await cdp.send("Fetch.disable").catch(() => {});
    }
  });

  if (process.env.FLIGHTLOG_FEATURE_T14_TWO_INSTANCE_MANUAL === "1") {
    await scenario(
      "ADMIN",
      "backup-replace-two-isolated-instances",
      async () => {
        const sourceBackendPort = 8081;
        const sourceFrontendPort = 5174;
        const sourceBackendUrl = `http://127.0.0.1:${sourceBackendPort}`;
        const sourceFrontendUrl = `http://127.0.0.1:${sourceFrontendPort}`;
        const sourceUsername = "synthetic-t14-source-admin";
        const sourcePassword = "T14-Isolated-Source-Admin-8391!";
        const sourceConfig = {
          ...config,
          adminUsername: sourceUsername,
          adminPassword: sourcePassword,
          childEnv: {
            ...config.childEnv,
            JWT_SECRET: "feature-t14-isolated-source-only-signing-key-20261118",
          },
        };
        const sourceBackend = createBackendLaunchConfig(
          sourceConfig,
          process.env,
          `t14-source-${randomBytes(12).toString("hex")}`,
        );
        sourceBackend.env.SERVER_PORT = String(sourceBackendPort);
        const sourceBackendArgs = [
          "bootRun",
          "--console=plain",
          "--no-daemon",
          `--args=${sourceBackend.args.join(" ")}`,
        ];
        const sourceFrontendEnv = Object.fromEntries(
          [
            "PATH",
            "JAVA_HOME",
            "HOME",
            "USERPROFILE",
            "TMPDIR",
            "TMP",
            "TEMP",
            "LANG",
            "LC_ALL",
            "SYSTEMROOT",
            "GRADLE_USER_HOME",
          ]
            .filter((name) => process.env[name])
            .map((name) => [name, process.env[name]]),
        );
        sourceFrontendEnv.VITE_BACKEND_URL = sourceBackendUrl;
        let sourceBackendProcess;
        let sourceFrontendProcess;
        let fixtureDirectory;
        try {
          await assertPortAvailable(sourceBackendPort);
          await assertPortAvailable(sourceFrontendPort);
          sourceBackendProcess = spawnOwned("./gradlew", sourceBackendArgs, {
            cwd: path.join(ROOT_DIR, "backend"),
            env: sourceBackend.env,
            label: "Feature-T14 isolated source backend",
          });
          await waitForHttpReady(
            sourceBackendProcess,
            `${sourceBackendUrl}/v3/api-docs`,
            (status) => status === 200,
            STARTUP_TIMEOUT_MS,
            signal,
            "Feature-T14 source backend",
          );
          sourceFrontendProcess = spawnOwned(
            "npm",
            [
              "run",
              "dev",
              "--",
              "--host",
              "127.0.0.1",
              "--port",
              String(sourceFrontendPort),
              "--strictPort",
            ],
            {
              cwd: FRONTEND_DIR,
              env: sourceFrontendEnv,
              label: "Feature-T14 isolated source frontend",
            },
          );
          await waitForHttpReady(
            sourceFrontendProcess,
            sourceFrontendUrl,
            (status) => status === 200,
            30_000,
            signal,
            "Feature-T14 source frontend",
          );
          fixtureDirectory = await mkdtemp(
            path.join(os.tmpdir(), "flightlog-t14-two-instance-"),
          );

          await signIn(
            cdp,
            sourceFrontendUrl,
            { username: sourceUsername, password: sourcePassword },
            signal,
          );
          const sourceMarker = `Feature-T14 isolated source ${randomBytes(4).toString("hex")}`;
          await visit(cdp, `${sourceFrontendUrl}/airfields`, signal);
          await waitHeading("Airfields");
          await click(cdp, ".page-heading button.button-primary");
          await waitForVisible(
            cdp,
            "#airfield-name",
            "isolated source airfield form",
            signal,
          );
          await typeInto(cdp, "#airfield-name", sourceMarker);
          await typeInto(cdp, "#airfield-latitude", "41.1");
          await typeInto(cdp, "#airfield-longitude", "12.3");
          const sourceCreateSequence = browser.apiEventSequence;
          await clickText(cdp, "Save airfield", {
            selector: 'form.modal-body button[type="submit"]',
            exact: true,
          });
          await waitForApiResponses(
            browser,
            sourceCreateSequence,
            ["/api/airfields"],
            signal,
            "The isolated source airfield was not created through its ADMIN UI.",
          );
          const sourceCreateResponse = await waitForApiEvent(
            browser,
            (event) =>
              event.type === "response" &&
              event.pathname === "/api/airfields" &&
              event.method === "POST" &&
              event.startedAtSequence > sourceCreateSequence,
            signal,
            "The isolated source airfield creation response was not captured.",
          );
          if (sourceCreateResponse.status !== 201) {
            throw new Error(
              `The isolated source airfield returned HTTP ${sourceCreateResponse.status}.`,
            );
          }

          await visit(cdp, `${sourceFrontendUrl}/data-transfer`, signal);
          await waitHeading("Data transfer");
          const sourceDownloadIndex = browser.downloads.length;
          const sourceDownloadSequence = browser.apiEventSequence;
          await click(cdp, ".backup-warning button.button-primary");
          const sourceDownloadResponse = await waitForApiEvent(
            browser,
            (event) =>
              event.type === "response" &&
              event.pathname === "/api/data-transfers/backup" &&
              event.method === "GET" &&
              event.startedAtSequence > sourceDownloadSequence,
            signal,
            "The isolated source backup export did not complete.",
          );
          if (sourceDownloadResponse.status !== 200) {
            throw new Error(
              `The isolated source backup export returned HTTP ${sourceDownloadResponse.status}.`,
            );
          }
          const sourceDownload = await waitForCompletedDownload(
            browser,
            sourceDownloadIndex,
            signal,
          );
          const sourceText = new TextDecoder("utf-8", { fatal: true }).decode(
            sourceDownload.bytes,
          );
          const sourceDocument = JSON.parse(sourceText);
          const completeCollections = [
            "users",
            "pilots",
            "models",
            "batteries",
            "airfields",
            "flights",
            "charges",
            "maintenanceEntries",
            "modelImages",
            "comments",
            "auditEntries",
            "historicalTargets",
          ];
          if (
            sourceDocument.formatVersion !== 1 ||
            completeCollections.some(
              (name) => !Array.isArray(sourceDocument[name]),
            )
          ) {
            throw new Error(
              "The isolated source download was not a complete version-1 backup.",
            );
          }
          const sourceAdmins = sourceDocument.users.filter(
            (user) => user.username === sourceUsername && user.role === "ADMIN",
          );
          if (
            sourceAdmins.length !== 1 ||
            !sourceAdmins[0].passwordHash ||
            sourceDocument.airfields.filter(
              (field) => field.name === sourceMarker,
            ).length !== 1 ||
            sourceText.includes(sourcePassword)
          ) {
            throw new Error(
              "The isolated source backup did not contain its synthetic ADMIN and visible marker safely.",
            );
          }
          const sourcePath = path.join(
            fixtureDirectory,
            "isolated-source-backup.json",
          );
          await writeFile(sourcePath, sourceDownload.bytes, { flag: "wx" });
          const sourceCollections = Object.fromEntries(
            completeCollections.map((name) => [
              name,
              sourceDocument[name].length,
            ]),
          );

          await signIn(cdp, FRONTEND_URL, setup.admin, signal);
          const destinationToken = await browserEvaluate(
            cdp,
            `(() => {
          try { return JSON.parse(localStorage.getItem("flightlog.session") ?? "null")?.token ?? null; }
          catch { return null; }
        })()`,
          );
          if (
            typeof destinationToken !== "string" ||
            destinationToken.length === 0
          ) {
            throw new Error(
              "The isolated destination ADMIN session was unavailable.",
            );
          }
          await visit(cdp, `${FRONTEND_URL}/airfields`, signal);
          await waitHeading("Airfields");
          const destinationOnlyName = `Feature-T14 isolated destination ${randomBytes(4).toString("hex")}`;
          await click(cdp, ".page-heading button.button-primary");
          await waitForVisible(
            cdp,
            "#airfield-name",
            "isolated destination airfield form",
            signal,
          );
          await typeInto(cdp, "#airfield-name", destinationOnlyName);
          await typeInto(cdp, "#airfield-latitude", "42.2");
          await typeInto(cdp, "#airfield-longitude", "13.4");
          const destinationCreateSequence = browser.apiEventSequence;
          await clickText(cdp, "Save airfield", {
            selector: 'form.modal-body button[type="submit"]',
            exact: true,
          });
          await waitForApiResponses(
            browser,
            destinationCreateSequence,
            ["/api/airfields"],
            signal,
            "The isolated destination-only airfield was not created through its ADMIN UI.",
          );
          const destinationCreateResponse = await waitForApiEvent(
            browser,
            (event) =>
              event.type === "response" &&
              event.pathname === "/api/airfields" &&
              event.method === "POST" &&
              event.startedAtSequence > destinationCreateSequence,
            signal,
            "The isolated destination-only airfield response was not captured.",
          );
          if (destinationCreateResponse.status !== 201) {
            throw new Error(
              `The isolated destination-only airfield returned HTTP ${destinationCreateResponse.status}.`,
            );
          }
          const destinationBefore = await authenticatedRequest(
            "/api/data-transfers/backup",
            {
              token: destinationToken,
            },
          );

          await visit(cdp, `${FRONTEND_URL}/data-transfer`, signal);
          await waitHeading("Data transfer");
          await setBrowserFile(cdp, "#backup-file", sourcePath);
          await selectOption(
            cdp,
            "#backup-mode",
            "Replace all application data",
            signal,
            { exact: true },
          );
          const warning = await browserEvaluate(
            cdp,
            'document.querySelector(".backup-import [role=note]")?.innerText ?? ""',
          );
          if (
            !warning.includes(
              "accounts, credentials, records, associations, images, comments, audits, and histories",
            ) ||
            !warning.includes("including yours")
          ) {
            throw new Error(
              "The isolated Replace UI did not expose its full destructive and reauthentication warning.",
            );
          }
          const previewSequence = browser.apiEventSequence;
          const previewFocus = await focusNextByKeyboard(
            cdp,
            (focus) =>
              focus.tagName === "BUTTON" && focus.text === "Preview replace",
            "isolated Replace preview action",
            signal,
          );
          await pressBrowserKey(cdp, "Enter", 13);
          const previewResponse = await waitForApiEvent(
            browser,
            (event) =>
              event.type === "response" &&
              event.pathname === "/api/data-transfers/backup/preview" &&
              event.method === "POST" &&
              event.startedAtSequence > previewSequence,
            signal,
            "The isolated destination Replace preview did not complete.",
          );
          if (previewResponse.status !== 200) {
            throw new Error(
              `The isolated destination Replace preview returned HTTP ${previewResponse.status}.`,
            );
          }
          await waitForBrowser(
            cdp,
            'document.querySelector(".preview-result")?.innerText.includes("Validated replace preview")',
            signal,
            "The isolated Replace counts were not rendered.",
          );
          const counts = await browserEvaluate(
            cdp,
            `(() => {
          const row = [...document.querySelectorAll(".preview-result tbody tr")]
            .filter((item) => item.querySelector("th")?.innerText.trim() === "airfields");
          if (row.length !== 1) return null;
          return { existing: Number(row[0].querySelectorAll("td")[0]?.innerText),
            incoming: Number(row[0].querySelectorAll("td")[1]?.innerText) };
        })()`,
          );
          if (
            counts?.existing !== destinationBefore.airfields.length ||
            counts.incoming !== sourceDocument.airfields.length
          ) {
            throw new Error(
              "The isolated Replace preview did not match the independent source and destination inventories.",
            );
          }
          const previewScreenshot = await captureTicketEvidence(
            cdp,
            evidenceDir,
            "feature-t14-two-instance-replace-preview",
          );
          const confirmationFocus = await focusNextByKeyboard(
            cdp,
            (focus) => focus.tagName === "INPUT" && focus.text === "on",
            "isolated destructive confirmation checkbox",
            signal,
          );
          await pressBrowserKey(cdp, " ", 32);
          if (
            !(await browserEvaluate(
              cdp,
              'document.querySelector(".destructive-confirmation input")?.checked === true',
            ))
          ) {
            throw new Error(
              "The isolated destructive checkbox did not separately confirm Replace.",
            );
          }
          const commitSequence = browser.apiEventSequence;
          const commitFocus = await focusNextByKeyboard(
            cdp,
            (focus) =>
              focus.tagName === "BUTTON" &&
              focus.text === "Confirm replacement",
            "isolated Confirm replacement action",
            signal,
          );
          await pressBrowserKey(cdp, "Enter", 13);
          const commitResponse = await waitForApiEvent(
            browser,
            (event) =>
              event.type === "response" &&
              event.pathname === "/api/data-transfers/backup/import" &&
              event.method === "POST" &&
              event.startedAtSequence > commitSequence,
            signal,
            "The isolated destination Replace commit did not complete.",
          );
          if (commitResponse.status !== 200) {
            throw new Error(
              `The isolated destination Replace commit returned HTTP ${commitResponse.status}.`,
            );
          }
          await waitForBrowser(
            cdp,
            'location.pathname === "/login"',
            signal,
            "The isolated destination browser did not reauthenticate after Replace.",
          );
          const oldSessionStatus = await authenticatedStatus(
            "/api/data-transfers/backup",
            destinationToken,
          );
          if (oldSessionStatus !== 401) {
            throw new Error(
              `The isolated destination pre-replacement token remained valid (${oldSessionStatus}).`,
            );
          }
          await signIn(
            cdp,
            FRONTEND_URL,
            { username: sourceUsername, password: sourcePassword },
            signal,
          );
          const restoredToken = await browserEvaluate(
            cdp,
            `(() => {
          try { return JSON.parse(localStorage.getItem("flightlog.session") ?? "null")?.token ?? null; }
          catch { return null; }
        })()`,
          );
          if (typeof restoredToken !== "string" || restoredToken.length === 0) {
            throw new Error(
              "The isolated restored ADMIN did not establish a new session.",
            );
          }
          const restoredDocument = await authenticatedRequest(
            "/api/data-transfers/backup",
            { token: restoredToken },
          );
          if (
            !restoredDocument.users.some(
              (user) =>
                user.username === sourceUsername && user.role === "ADMIN",
            ) ||
            !restoredDocument.airfields.some(
              (field) => field.name === sourceMarker,
            ) ||
            restoredDocument.airfields.some(
              (field) => field.name === destinationOnlyName,
            )
          ) {
            throw new Error(
              "The isolated destination did not contain the source ADMIN/marker or remove its own record.",
            );
          }
          await visit(cdp, `${FRONTEND_URL}/airfields`, signal);
          await waitHeading("Airfields");
          const visibleMarker = await clickRecordLinkAcrossPages(
            browser,
            sourceMarker,
            signal,
          );
          await waitHeading(sourceMarker);
          const restoredScreenshot = await captureTicketEvidence(
            cdp,
            evidenceDir,
            "feature-t14-two-instance-restored-airfield",
          );
          backupBrowserEvidence.twoInstanceManual = {
            sourceBackend: sourceBackendUrl,
            sourceFrontend: sourceFrontendUrl,
            destinationBackend: BACKEND_URL,
            destinationFrontend: FRONTEND_URL,
            datasourceIsolation:
              "distinct H2 in-memory database URLs on separate backend processes",
            sourceAdministrator: sourceUsername,
            destinationAdministrator: setup.admin.username,
            sourceExportStatus: sourceDownloadResponse.status,
            sourceDownloadFilename: sourceDownload.begin.suggestedFilename,
            sourceDownloadBytes: sourceDownload.progress.receivedBytes,
            sourceFormatVersion: sourceDocument.formatVersion,
            completeCollections,
            sourceCollectionCounts: sourceCollections,
            sourceVisibleMarker: sourceMarker,
            previewStatus: previewResponse.status,
            warningVisible: true,
            exactAirfieldCounts: counts,
            previewScreenshot,
            previewKeyboardInput: [...previewFocus.inputSequence, "Enter"],
            confirmationKeyboardInput: [
              ...confirmationFocus.inputSequence,
              "Space",
            ],
            commitKeyboardInput: [...commitFocus.inputSequence, "Enter"],
            commitStatus: commitResponse.status,
            oldDestinationSessionStatus: oldSessionStatus,
            restoredAdministratorLogin: true,
            destinationOnlyRecordRemoved: true,
            sourceRecordVisibleAfterRestore: true,
            visibleSourceRecordPage: visibleMarker.page,
            restoredScreenshot,
          };
          featureEvidence.push({
            name: "backup-replace-two-isolated-instances",
            ...backupBrowserEvidence.twoInstanceManual,
          });
        } finally {
          if (sourceFrontendProcess) await sourceFrontendProcess.cleanup();
          if (sourceBackendProcess) await sourceBackendProcess.cleanup();
          if (fixtureDirectory)
            await rm(fixtureDirectory, { recursive: true, force: true });
        }
      },
    );
  }

  if (evidenceDir) {
    const browserConfiguration = await browserEvaluate(
      cdp,
      `({
      userAgent: navigator.userAgent,
      viewport: { width: window.innerWidth, height: window.innerHeight, deviceScaleFactor: window.devicePixelRatio },
      frontendUrl: location.origin,
      backendUrl: ${JSON.stringify(BACKEND_URL)},
      interactionSurface: "configured local Chrome over CDP; UI controls and native keyboard/mouse input",
    })`,
    );
    const evidence = createFeatureBrowserEvidence({
      browserConfiguration,
      setup,
      scenarios: featureEvidence,
      scenarioFailures,
    });
    const diagnosticRequestIds = new Set(
      apiEvents
        .filter(
          (event) =>
            event.type === "failure" ||
            (event.type === "response" &&
              typeof event.status === "number" &&
              event.status >= 400),
        )
        .map((event) => event.requestId)
        .filter((requestId) => requestId !== undefined),
    );
    const diagnosticEvents = apiEvents
      .filter((event) => diagnosticRequestIds.has(event.requestId))
      .map((event) => ({
        type: event.type,
        sequence: event.sequence,
        startedAtSequence: event.startedAtSequence,
        requestId: event.requestId ?? null,
        method: event.method ?? null,
        pathname: event.pathname ?? null,
        url: event.url ?? null,
        initiator: event.initiator ?? null,
        status: event.status ?? null,
        responseReceived: event.responseReceived ?? null,
        errorText: event.errorText ?? null,
        canceled: event.canceled ?? null,
        blockedReason: event.blockedReason ?? null,
      }));
    await writeFile(
      path.resolve(evidenceDir, "feature-t22-browser-request-diagnostics.json"),
      `${JSON.stringify(
        {
          evidenceVersion: 1,
          runner: "frontend/tools/browser-check.mjs",
          diagnosticScope:
            "API requests with failed network completion or HTTP status >= 400; status meaning is scenario-specific and is not inferred here.",
          credentialsOrPayloadsRetained: false,
          requestEventFields:
            "URL path and method, sanitized initiator, response status, response/completion/failure event, cancellation and blocked reason.",
          requests: diagnosticEvents,
          inFlightAtCapture: browser.getInFlightApiRequests().map(
            (request) => ({
              requestId: request.requestId,
              method: request.method,
              pathname: request.pathname,
              url: request.url,
              initiator: request.initiator,
              status: request.status,
              responseReceived: request.responseReceived,
            }),
          ),
          pageConsoleErrors: browser.pageConsoleErrors,
          scenarioFailures: scenarioFailures.map((failure) => ({
            role: failure.role,
            name: failure.name,
            startedAfterSequence: failure.startedAfterSequence,
            pathname: failure.pathname,
            error: failure.error,
            pageConsoleErrors: failure.pageConsoleErrors,
            requestSequence: failure.recentApiEvents
              .filter(
                (event) =>
                  event.startedAtSequence > failure.startedAfterSequence,
              )
              .map((event) => ({
                type: event.type,
                sequence: event.sequence,
                startedAtSequence: event.startedAtSequence,
                requestId: event.requestId,
                method: event.method,
                pathname: event.pathname,
                url: event.url,
                initiator: event.initiator,
                status: event.status,
                responseReceived: event.responseReceived,
                errorText: event.errorText,
                canceled: event.canceled,
                blockedReason: event.blockedReason,
              })),
          })),
        },
        null,
        2,
      )}\n`,
      { flag: "w" },
    );
    await persistFeatureBrowserEvidence(evidenceDir, evidence);
    await writeFile(
      path.resolve(evidenceDir, "bug-t10-resource-dialog-browser.json"),
      `${JSON.stringify(
        {
          evidenceVersion: 1,
          runner: "frontend/tools/browser-check.mjs",
          browserConfiguration,
          syntheticFixtures:
            "Existing isolated browser-check backend; synthetic ADMIN, PILOT, model, airfield, maintenance and tile fixtures only.",
          scenarios: resourceDialogEvidence,
          scenarioFailures: scenarioFailures.filter((failure) =>
            [
              "resource-dialog-visibility-controls",
              "resource-dialog-viewport",
              "resource-dialog-keyboard-and-actions",
              "resource-detail-dialogs",
              "nested-map-picker",
            ].includes(failure.name),
          ),
        },
        null,
        2,
      )}\n`,
      { flag: "w" },
    );
    await writeFile(
      path.resolve(evidenceDir, "feature-t9-airfield-map-browser.json"),
      `${JSON.stringify(
        {
          evidenceVersion: 1,
          runner: "frontend/tools/browser-check.mjs",
          browserConfiguration,
          scenarios: airfieldMapEvidence,
          scenarioFailures,
        },
        null,
        2,
      )}\n`,
      { flag: "w" },
    );
    await writeFile(
      path.resolve(evidenceDir, "feature-t6-compatibility-browser.json"),
      `${JSON.stringify(
        {
          ...evidence,
          scenarios: featureEvidence.filter(
            (item) => item.name === "compatibility-browser-journey",
          ),
          scenarioFailures: scenarioFailures.filter(
            (item) => item.name === "compatibility-browser-journey",
          ),
        },
        null,
        2,
      )}\n`,
      { flag: "w" },
    );
    await writeFile(
      path.resolve(evidenceDir, "feature-t11-backup-download.json"),
      `${JSON.stringify(
        {
          evidenceVersion: 1,
          runner: "frontend/tools/browser-check.mjs",
          browserConfiguration: {
            viewport: await browserEvaluate(
              cdp,
              "({ width: innerWidth, height: innerHeight, deviceScaleFactor: devicePixelRatio })",
            ),
          },
          syntheticFixtures: {
            administrator: "configured synthetic bootstrap account",
            pilotAndViewer: "synthetic UI-created browser-check accounts",
            businessRecords: "created through existing application UI",
          },
          scenarios: backupBrowserEvidence,
        },
        null,
        2,
      )}\n`,
      { flag: "w" },
    );
    await writeFile(
      path.resolve(evidenceDir, "feature-t15-flight-export-browser.json"),
      `${JSON.stringify(
        {
          evidenceVersion: 1,
          runner: "frontend/tools/browser-check.mjs",
          browserConfiguration,
          syntheticFixtures: {
            filteredFlights: flightExportFixture?.flights.length ?? 0,
            visibleSecondPageRows: 1,
            pageSize: 20,
            sourceExpectation:
              "Independent authenticated GET /api/flights and paginated GET /api/flight-transfers/references responses.",
            stableIdentityExpectation:
              "Flight keys are UUIDs; related stable keys and non-secret names are resolved through the references endpoint.",
          },
          scenarios: flightExportEvidence,
        },
        null,
        2,
      )}\n`,
      { flag: "w" },
    );
    await writeFile(
      path.resolve(evidenceDir, "feature-t16-flight-import-browser.json"),
      `${JSON.stringify(
        {
          evidenceVersion: 1,
          runner: "frontend/tools/browser-check.mjs",
          browserConfiguration,
          syntheticFixtures: {
            sourceRows:
              "ADMIN and PILOT browser-completed CSV (plain UTF-8 and BOM) and XLSX saved exports from the 21-record filtered synthetic fixture.",
            authorization:
              "PILOT managed flight plus a synthetic foreign actual-pilot control flight.",
            data: "Synthetic account and business records only; no secrets or real user records.",
          },
          scenarios: flightImportEvidence,
        },
        null,
        2,
      )}\n`,
      { flag: "w" },
    );
    await writeFile(
      path.resolve(evidenceDir, "feature-t17-flight-replace-browser.json"),
      `${JSON.stringify(
        {
          evidenceVersion: 1,
          runner: "frontend/tools/browser-check.mjs",
          browserConfiguration,
          syntheticFixtures: flightReplaceEvidence.syntheticSetup,
          scenarios: {
            pilotPreview: flightReplaceEvidence.pilotPreview,
            keyboardCancel: flightReplaceEvidence.keyboardCancel,
            foreignPilotDenial: flightReplaceEvidence.foreignPilotDenial,
            adminReplacement: flightReplaceEvidence.adminReplacement,
            jsonRoundTrip: flightReplaceEvidence.jsonRoundTrip,
          },
        },
        null,
        2,
      )}\n`,
      { flag: "w" },
    );
    await writeFile(
      path.resolve(evidenceDir, "feature-t13-versioned-merge-browser.json"),
      `${JSON.stringify(
        {
          evidenceVersion: 1,
          runner: "frontend/tools/browser-check.mjs",
          browserConfiguration: {
            viewport: await browserEvaluate(
              cdp,
              "({ width: innerWidth, height: innerHeight, deviceScaleFactor: devicePixelRatio })",
            ),
          },
          syntheticFixtures:
            "Synthetic user, pilot, model, airfield, battery, flight, charge, comment, and image created through supported UI.",
          scenarios: backupBrowserEvidence,
        },
        null,
        2,
      )}\n`,
      { flag: "w" },
    );
    if (backupBrowserEvidence.twoInstanceManual) {
      await writeFile(
        path.resolve(evidenceDir, "feature-t14-two-instance-manual.json"),
        `${JSON.stringify(
          {
            evidenceVersion: 1,
            runner: "frontend/tools/browser-check.mjs",
            browserConfiguration,
            syntheticFixtures:
              "Two isolated in-memory backend instances; source airfield created in the source UI.",
            scenario: backupBrowserEvidence.twoInstanceManual,
          },
          null,
          2,
        )}\n`,
        { flag: "w" },
      );
    }
  }
  if (failures.length)
    throw new Error(`Browser scenarios failed: ${failures.join(", ")}.`);
}

function createSystemAdapters(
  captureDir,
  evidenceDir,
) {
  return {
    loadConfig: () => readLocalConfig(),
    findBrowser: () => findChrome(),
    checkPort: (port) => assertPortAvailable(port),
    startService(name, config) {
      if (name === "backend") {
        const backend = createBackendLaunchConfig(config);
        const gradleArgs = [
          "bootRun",
          "--console=plain",
          "--no-daemon",
          `--args=${backend.args.join(" ")}`,
        ];
        return spawnOwned("./gradlew", gradleArgs, {
          cwd: path.join(ROOT_DIR, "backend"),
          env: backend.env,
          label: "Backend",
        });
      }
      return spawnOwned(
        "npm",
        [
          "run",
          "dev",
          "--",
          "--host",
          "127.0.0.1",
          "--port",
          String(FRONTEND_PORT),
          "--strictPort",
        ],
        {
          cwd: FRONTEND_DIR,
          env: { ...config.childEnv, VITE_BACKEND_URL: BACKEND_URL },
          label: "Frontend",
        },
      );
    },
    waitForService(handle, name, signal) {
      return name === "backend"
        ? waitForHttpReady(
            handle,
            `${BACKEND_URL}/v3/api-docs`,
            (status) => status === 200,
            STARTUP_TIMEOUT_MS,
            signal,
            "Backend",
          )
        : waitForHttpReady(
            handle,
            FRONTEND_URL,
            (status) => status === 200,
            30_000,
            signal,
            "Frontend",
          );
    },
    startBrowser(browserPath, signal) {
      return startChrome(browserPath, signal);
    },
    runScenarios: (browser, config, signal, report) =>
      runRealScenarios(
        browser,
        config,
        signal,
        report,
        captureDir,
        evidenceDir,
      ),
  };
}

export function resolveBrowserEvidenceDirectory(
  evidenceDir,
  environment = process.env,
) {
  if (evidenceDir !== undefined) return evidenceDir || undefined;

  return Object.hasOwn(environment, "FLIGHTLOG_BROWSER_EVIDENCE_DIR")
    ? environment.FLIGHTLOG_BROWSER_EVIDENCE_DIR || undefined
    : undefined;
}

export async function writeBrowserEvidenceFile(evidenceDir, filename, content) {
  if (!evidenceDir) return null;
  const destination = path.resolve(evidenceDir, filename);
  await mkdir(path.dirname(destination), { recursive: true });
  await writeFile(destination, content, { flag: "w" });
  return destination;
}

export function createFeatureBrowserEvidence({
  browserConfiguration,
  setup,
  scenarios,
  scenarioFailures,
}) {
  return {
    evidenceVersion: 1,
    runner: "frontend/tools/browser-check.mjs",
    browserConfiguration,
    syntheticSetup: {
      pilotRegistration: "/register",
      bootstrapAdministrator: "configured local synthetic bootstrap account",
      pilotManagerAssignment:
        "ADMIN UI, exact username and PILOT role option",
      supportPilotProfiles: setup.latePageProfileNames.length,
      profileCreationPage: setup.pilotCreationPage,
      targetPilotId: setup.pilotId,
      targetPilotProfilePage: setup.pilotPageIndex ?? null,
      featureModelId: setup.modelId,
      featureAirfieldId: setup.airfieldId,
    },
    scenarios,
    scenarioFailures,
  };
}

export async function persistFeatureBrowserEvidence(evidenceDir, evidence) {
  return writeBrowserEvidenceFile(
    evidenceDir,
    "feature-t7-flight-editor-browser.json",
    `${JSON.stringify(evidence, null, 2)}\n`,
  );
}

export async function runBrowserChecks({
  captureDir,
  evidenceDir,
  signal,
  report,
  createAdapters = createSystemAdapters,
} = {}) {
  const selectedEvidenceDir = resolveBrowserEvidenceDirectory(evidenceDir);
  await executeBrowserChecks({
    adapters: createAdapters(captureDir, selectedEvidenceDir),
    signal,
    ...(report ? { report } : {}),
  });
}

export async function runManualDevAirfieldMetadataCheck({
  evidenceDir = resolveBrowserEvidenceDirectory(),
  signalSource = process,
  report = (message) => console.log(message),
} = {}) {
  const interrupts = createInterruptController(signalSource);
  let browser;
  try {
    const chromePath = await findChrome();
    if (!chromePath) throw new Error("Chrome is unavailable for the manual dev check.");
    const seedPath = path.join(
      ROOT_DIR,
      "backend",
      "src",
      "main",
      "resources",
      "dev",
      "seed.json",
    );
    const seed = JSON.parse(await readFile(seedPath, "utf8"));
    const admin = seed.users.find(
      (user) => user.username === "admin" && user.role === "ADMIN",
    );
    if (!admin?.password)
      throw new Error("The bundled dev seed ADMIN account is unavailable.");
    browser = await startChrome(chromePath, interrupts.signal);
    const { cdp } = browser;
    const waitForHeading = (title) =>
      waitForBrowser(
        cdp,
        `document.querySelector(".page-heading h1")?.innerText.trim() === ${JSON.stringify(title)}`,
        interrupts.signal,
        `The "${title}" page heading did not appear.`,
      );
    await signIn(
      cdp,
      FRONTEND_URL,
      { username: admin.username, password: admin.password },
      interrupts.signal,
    );
    await visit(cdp, `${FRONTEND_URL}/airfields`, interrupts.signal);
    await waitForHeading("Airfields");
    await clickText(cdp, "Add airfield");
    await waitForVisible(cdp, "#airfield-name", "airfield create form", interrupts.signal);

    const record = {
      name: "Feature-T20 Manual Field",
      latitude: 45.25,
      longitude: -122.6,
      elevationMeters: -7.5,
      types: ["CONVENTIONAL", "WATER_FLYING"],
      websiteUrl: "https://fictional.example/field",
      madbId: "AT4238",
    };
    await setValue(cdp, "#airfield-name", record.name);
    await setValue(cdp, "#airfield-latitude", record.latitude);
    await setValue(cdp, "#airfield-longitude", record.longitude);
    await setValue(cdp, "#airfield-elevation", record.elevationMeters);
    for (const type of record.types) {
      await clickWithBrowserInput(
        cdp,
        `input[type="checkbox"][value="${type}"]`,
        interrupts.signal,
      );
    }
    await setValue(cdp, "#airfield-website", record.websiteUrl);
    await setValue(cdp, "#airfield-madb", record.madbId);
    const createStart = browser.apiEventSequence;
    await clickText(cdp, "Save airfield", {
      selector: 'form.modal-body button[type="submit"]',
    });
    await waitForApiResponses(
      browser,
      createStart,
      ["/api/airfields"],
      interrupts.signal,
      "The manual airfield create and register refresh did not complete.",
    );
    const created = browser.apiEvents.findLast(
      (event) =>
        event.type === "request" &&
        event.method === "POST" &&
        event.pathname === "/api/airfields" &&
        event.airfieldRequestSummary?.name === record.name,
    );
    if (
      !created ||
      created.airfieldRequestSummary.latitude !== record.latitude ||
      created.airfieldRequestSummary.longitude !== record.longitude ||
      created.airfieldRequestSummary.elevationMeters !== record.elevationMeters ||
      JSON.stringify(created.airfieldRequestSummary.types) !== JSON.stringify(record.types) ||
      created.airfieldRequestSummary.websiteUrl !== record.websiteUrl ||
      created.airfieldRequestSummary.madbId !== record.madbId
    ) {
      throw new Error("The manual create UI did not submit the exact synthetic metadata.");
    }
    const recordHref = await browserEvaluate(
      cdp,
      `(() => {
        const rows = [...document.querySelectorAll(".data-table tbody tr")].filter(
          (row) => row.querySelector("a.table-link")?.innerText.trim() === ${JSON.stringify(record.name)},
        );
        return rows.length === 1 ? rows[0].querySelector("a.table-link")?.getAttribute("href") ?? null : null;
      })()`,
    );
    if (!recordHref) throw new Error("The refreshed register did not show one created airfield.");
    const recordId = Number(new URL(recordHref, FRONTEND_URL).pathname.split("/").at(-1));
    await clickText(cdp, record.name, { selector: "a.table-link" });
    await waitForBrowser(
      cdp,
      `location.pathname === ${JSON.stringify(`/airfields/${recordId}`)}`,
      interrupts.signal,
      "The refreshed airfield register link did not open the saved record.",
    );
    await waitForHeading(record.name);
    const savedView = await browserEvaluate(
      cdp,
      `(() => ({
        fields: [...document.querySelectorAll(".detail-grid .detail-cell")].map((cell) => ({
          label: cell.querySelector("span")?.textContent?.trim() ?? "",
          value: cell.querySelector("strong")?.innerText.trim() ?? "",
        })),
        links: [...document.querySelectorAll(".airfield-metadata a")].map((link) => ({
          href: link.getAttribute("href"),
          target: link.getAttribute("target"),
          rel: link.getAttribute("rel"),
        })),
      }))()`,
    );
    if (
      !savedView.fields.some((field) => field.label === "Elevation" && field.value.includes("-7.5")) ||
      !savedView.fields.some(
        (field) =>
          field.label === "Flying types" &&
          field.value.includes("Conventional") &&
          field.value.includes("Water Flying"),
      ) ||
      !savedView.links.some(
        (link) =>
          link.href === record.websiteUrl &&
          link.target === "_blank" &&
          link.rel.includes("noopener") &&
          link.rel.includes("noreferrer"),
      ) ||
      !savedView.links.some(
        (link) =>
          link.href === "https://ma-db.com/airfield/4238" &&
          link.target === "_blank" &&
          link.rel.includes("noopener") &&
          link.rel.includes("noreferrer"),
      ) ||
      browser.madbRequests.length !== 0
    ) {
      throw new Error(`The refreshed manual detail did not preserve the synthetic metadata: ${JSON.stringify(savedView)}.`);
    }
    const detailEvidence = await captureTicketEvidence(
      cdp,
      evidenceDir,
      "feature-t20-manual-detail-desktop",
    );

    await clickText(cdp, "Edit details");
    await waitForVisible(cdp, "#edit-airfield-name", "airfield edit form", interrupts.signal);
    await setValue(cdp, "#edit-airfield-elevation", 654.25);
    await waitForBrowser(
      cdp,
      '[...document.querySelectorAll("button")].find((button) => button.textContent?.includes("Save changes"))?.disabled === false',
      interrupts.signal,
      "The airfield Save changes control did not become enabled for the application draft.",
    );
    await clickWithBrowserInput(cdp, "#edit-airfield-madb", interrupts.signal);
    await pressBrowserKey(cdp, "Tab", 9);
    await waitForBrowser(
      cdp,
      'document.activeElement?.textContent?.trim() === "Cancel"',
      interrupts.signal,
      "Keyboard navigation did not reach the manual metadata cancel control.",
    );
    const cancelStart = browser.apiEventSequence;
    await pressBrowserKey(cdp, "Enter", 13);
    await waitForBrowser(
      cdp,
      '!document.querySelector("#edit-airfield-name")',
      interrupts.signal,
      "Keyboard cancel did not close the manual edit form.",
    );
    await waitForBrowser(
      cdp,
      'document.activeElement?.textContent?.trim() === "Edit details"',
      interrupts.signal,
      "Keyboard cancel did not restore focus to the manual edit trigger.",
    );
    if (
      browser.apiEvents.some(
        (event) =>
          event.type === "request" &&
          event.sequence > cancelStart &&
          ["POST", "PUT"].includes(event.method) &&
          event.pathname === `/api/airfields/${recordId}`,
      )
    ) {
      throw new Error("Keyboard-cancelling the manual edit unexpectedly mutated the airfield.");
    }
    const afterCancel = await browserEvaluate(
      cdp,
      `(() => ({
        text: document.querySelector(".detail-grid")?.innerText ?? "",
        links: [...document.querySelectorAll(".airfield-metadata a")].map((link) => link.getAttribute("href")),
      }))()`,
    );
    if (
      !afterCancel.text.includes("-7.5 m above sea level") ||
      afterCancel.text.includes("654.25") ||
      !afterCancel.text.includes("Conventional, Water Flying") ||
      !afterCancel.links.includes(record.websiteUrl) ||
      !afterCancel.links.includes("https://ma-db.com/airfield/4238") ||
      browser.madbRequests.length !== 0
    ) {
      throw new Error("Keyboard cancel did not preserve persisted metadata without MADB access.");
    }
    const cancelEvidence = await captureTicketEvidence(
      cdp,
      evidenceDir,
      "feature-t20-manual-cancel-focus-desktop",
    );

    const madbUrlCases = [
      { input: "4238", saved: "4238", attributeHref: "https://ma-db.com/airfield/4238",
        resolvedHref: "https://ma-db.com/airfield/4238", pathname: "/airfield/4238" },
      { input: "AT4238", saved: "AT4238", attributeHref: "https://ma-db.com/airfield/4238",
        resolvedHref: "https://ma-db.com/airfield/4238", pathname: "/airfield/4238" },
      { input: "DE4238", saved: "DE4238", attributeHref: "https://ma-db.com/airfield/4238",
        resolvedHref: "https://ma-db.com/airfield/4238", pathname: "/airfield/4238" },
      { input: "https://ma-db.com/airfield/4238", saved: "https://ma-db.com/airfield/4238",
        attributeHref: "https://ma-db.com/airfield/4238",
        resolvedHref: "https://ma-db.com/airfield/4238", pathname: "/airfield/4238" },
    ];
    const readResolvedMadbLink = async (surface) =>
      browserEvaluate(
        cdp,
        surface === "detail"
          ? `(() => {
              const links = [...document.querySelectorAll(".airfield-metadata a")]
                .filter((link) => link.textContent.includes("Open manual MADB link"));
              if (links.length !== 1) return null;
              const link = links[0];
              return { attributeHref: link.getAttribute("href"), resolvedHref: link.href,
                pathname: new URL(link.href).pathname };
            })()`
          : `(() => {
              const rows = [...document.querySelectorAll(".data-table tbody tr")]
                .filter((row) => row.innerText.includes(${JSON.stringify(record.name)}));
              if (rows.length !== 1) return null;
              const links = [...rows[0].querySelectorAll("a.table-link")]
                .filter((link) => link.textContent.includes("Open MADB"));
              if (links.length !== 1) return null;
              const link = links[0];
              return { attributeHref: link.getAttribute("href"), resolvedHref: link.href,
                pathname: new URL(link.href).pathname };
            })()`,
      );
    const resolveExpectedMadbLink = async (surface, expected) => {
      const actual = await readResolvedMadbLink(surface);
      if (
        !actual ||
        actual.attributeHref !== expected.attributeHref ||
        actual.resolvedHref !== expected.resolvedHref ||
        actual.pathname !== expected.pathname
      ) {
        throw new Error(
          `The browser-resolved ${surface} MADB anchor differed for ${JSON.stringify(expected.input)}: ${JSON.stringify(actual)}.`,
        );
      }
    };
    for (const expected of madbUrlCases) {
      await clickText(cdp, "Edit details");
      await waitForVisible(
        cdp,
        "#edit-airfield-madb",
        "airfield edit form for MADB URL resolution",
        interrupts.signal,
      );
      await setValue(cdp, "#edit-airfield-madb", expected.input);
      const updateStart = browser.apiEventSequence;
      await clickText(cdp, "Save changes", {
        selector: "form.form-grid button[type='submit']",
      });
      await waitForApiResponses(
        browser,
        updateStart,
        [`/api/airfields/${recordId}`],
        interrupts.signal,
        "The MADB URL-resolution edit and authoritative refresh did not complete.",
      );
      const update = browser.apiEvents.findLast(
        (event) =>
          event.type === "request" &&
          event.method === "PUT" &&
          event.pathname === `/api/airfields/${recordId}`,
      );
      if (update?.airfieldRequestSummary?.madbId !== expected.input) {
        throw new Error(
          `The UI did not submit the exact MADB ID input ${JSON.stringify(expected.input)}.`,
        );
      }
      await waitForHeading(record.name);
      await resolveExpectedMadbLink("detail", expected);
      await visit(cdp, `${FRONTEND_URL}/airfields`, interrupts.signal);
      await waitForHeading("Airfields");
      await waitForBrowser(
        cdp,
        `(() => [...document.querySelectorAll(".data-table tbody tr")]
          .filter((row) => row.innerText.includes(${JSON.stringify(record.name)})).length === 1)()`,
        interrupts.signal,
        "The updated MADB record did not return to the airfield register.",
      );
      await resolveExpectedMadbLink("list", expected);
      await visit(cdp, `${FRONTEND_URL}/airfields/${recordId}`, interrupts.signal);
      await waitForHeading(record.name);
      await resolveExpectedMadbLink("detail", expected);
    }
    if (browser.madbRequests.length !== 0) {
      throw new Error("Resolving MADB anchors unexpectedly fetched external data.");
    }
    report(
      `MADB browser URL resolution observations (list and detail): ${JSON.stringify(madbUrlCases.map(({ input, resolvedHref, pathname }) => ({ input, resolvedHref, pathname })))}.`,
    );
    if (browser.issues.length) {
      throw new Error(`The manual browser journey reported page issues: ${browser.issues.join(", ")}.`);
    }
    report(
      `ADMIN: manual dev airfield metadata journey: PASS; screenshots ${detailEvidence?.filename ?? "not captured"}, ${cancelEvidence?.filename ?? "not captured"}`,
    );
    return 0;
  } catch (error) {
    const message = error instanceof Error ? error.message : "Unexpected manual browser failure.";
    report(`Manual dev airfield metadata journey: FAIL — ${message}`);
    return 1;
  } finally {
    if (browser) await browser.cleanup();
    interrupts.dispose();
  }
}

export async function runManualDevAirfieldPrivacyCheck({
  evidenceDir = resolveBrowserEvidenceDirectory(),
  signalSource = process,
  report = (message) => console.log(message),
} = {}) {
  const interrupts = createInterruptController(signalSource);
  let browser;
  const screenshots = [];
  try {
    const chromePath = await findChrome();
    if (!chromePath) throw new Error("Chrome is unavailable for the manual dev check.");
    const seedPath = path.join(
      ROOT_DIR,
      "backend",
      "src",
      "main",
      "resources",
      "dev",
      "seed.json",
    );
    const seed = JSON.parse(await readFile(seedPath, "utf8"));
    const owner = seed.users.find(
      (user) => user.username === "dev-pilot" && user.role === "PILOT",
    );
    const mara = seed.pilots.find((pilot) => pilot.key === "pilot-mara");
    if (!owner?.password || !mara?.name)
      throw new Error("The bundled dev-pilot account or Mara profile is unavailable.");

    browser = await startChrome(chromePath, interrupts.signal);
    const { cdp, apiEvents, issues } = browser;
    const waitForHeading = (title) =>
      waitForBrowser(
        cdp,
        `document.querySelector(".page-heading h1")?.innerText.trim() === ${JSON.stringify(title)}`,
        interrupts.signal,
        `The "${title}" page heading did not appear.`,
      );
    const waitForAuth = () =>
      waitForBrowser(
        cdp,
        'Boolean(document.querySelector(".workspace-frame"))',
        interrupts.signal,
        "The signed-in FlightLog shell did not appear.",
      );
    const privateField = {
      name: `Feature T21 Fictional Private Field ${randomUUID().slice(0, 8)}`,
      latitude: 38.41731,
      longitude: -121.80642,
    };
    const publicControlField = {
      name: `Feature T21 Fictional Public Control ${randomUUID().slice(0, 8)}`,
      latitude: 39.21843,
      longitude: -120.71356,
    };
    const hiddenFlightEvent = `Feature T21 private-airfield verification flight ${randomUUID().slice(0, 8)}`;
    const evidence = {
      ticket: "Feature-T21",
      fixture: "fictional field and flight created through visible UI controls",
      ownerProfile: mara.name,
      publicControl: { ...publicControlField, ownerPilotId: null, id: null },
      airfield: { ...privateField, ownerPilotId: null, id: null },
      flight: { event: hiddenFlightEvent, id: null },
      secondPilot: { registration: "/register", username: `t21-observer-${randomUUID()}` },
      screenshots,
      observations: [],
    };
    const fieldCoordinates = `${privateField.latitude}, ${privateField.longitude}`;
    const assertHiddenAirfieldAbsent = async (label) => {
      const state = await browserEvaluate(
        cdp,
        `(() => ({
          text: document.body.innerText,
          links: [...document.querySelectorAll("a[href]")].map((link) => link.getAttribute("href") ?? ""),
          labels: [...document.querySelectorAll("[aria-label]")].map((element) => element.getAttribute("aria-label") ?? ""),
          markers: [...document.querySelectorAll(".map-marker")].map((element) => element.getAttribute("aria-label") ?? "")
        }))()`,
      );
      if (
        state.text.includes(privateField.name) ||
        state.text.includes(`record ${evidence.airfield.id}`) ||
        state.text.includes(`Airfield #${evidence.airfield.id}`) ||
        state.text.includes(String(privateField.latitude)) ||
        state.text.includes(String(privateField.longitude)) ||
        state.links.some((href) => href.includes(`/airfields/${evidence.airfield.id}`)) ||
        state.labels.some((value) => value.includes(`record ${evidence.airfield.id}`)) ||
        state.markers.some((value) => value.includes(`record ${evidence.airfield.id}`))
      ) {
        throw new Error(`${label} disclosed private airfield details, ID, coordinates, or link.`);
      }
      evidence.observations.push(`${label}: private name, ID, coordinates, link, and map marker absent`);
    };
    const capture = async (baseName) => {
      const item = await captureTicketEvidence(cdp, evidenceDir, baseName);
      if (item) screenshots.push({ state: baseName, ...item });
    };
    const recordIdFromLink = async (name) => {
      const href = await browserEvaluate(
        cdp,
        `(() => {
          const matches = [...document.querySelectorAll(".data-table tbody tr")]
            .filter((row) => row.querySelector("a.table-link")?.innerText.trim() === ${JSON.stringify(name)});
          return matches.length === 1 ? matches[0].querySelector("a.table-link")?.getAttribute("href") ?? null : null;
        })()`,
      );
      if (!href) throw new Error(`The refreshed register did not expose one UI link for "${name}".`);
      return Number(new URL(href, FRONTEND_URL).pathname.split("/").at(-1));
    };
    const createOwnedAirfield = async (field, visibility) => {
      await clickText(cdp, "Add airfield");
      await waitForVisible(cdp, "#airfield-name", "owned airfield form", interrupts.signal);
      await waitForSelector(cdp, "#airfield-owner", mara.name, interrupts.signal);
      await setValue(cdp, "#airfield-name", field.name);
      await setValue(cdp, "#airfield-latitude", field.latitude);
      await setValue(cdp, "#airfield-longitude", field.longitude);
      await selectOption(cdp, "#airfield-owner", mara.name, interrupts.signal);
      await selectOption(
        cdp,
        "#airfield-visibility",
        visibility === "PRIVATE" ? "Private" : "Public to signed-in users",
        interrupts.signal,
        { exact: true },
      );
      const start = browser.apiEventSequence;
      await clickText(cdp, "Save airfield", { selector: 'form.modal-body button[type="submit"]' });
      await waitForApiResponses(
        browser,
        start,
        ["/api/airfields"],
        interrupts.signal,
        `The ${visibility.toLowerCase()} airfield create and register refresh did not complete.`,
      );
      const request = apiEvents.findLast(
        (event) =>
          event.type === "request" &&
          event.method === "POST" &&
          event.pathname === "/api/airfields" &&
          event.airfieldRequestSummary?.name === field.name,
      );
      if (
        !request ||
        request.airfieldRequestSummary.ownerPilotId == null ||
        request.airfieldRequestSummary.visibility !== visibility
      ) {
        throw new Error(`The UI did not submit the selected Mara owner and ${visibility.toLowerCase()} visibility.`);
      }
      return {
        id: await recordIdFromLink(field.name),
        ownerPilotId: request.airfieldRequestSummary.ownerPilotId,
      };
    };

    await signIn(
      cdp,
      FRONTEND_URL,
      { username: owner.username, password: owner.password },
      interrupts.signal,
    );
    await visit(cdp, `${FRONTEND_URL}/airfields`, interrupts.signal);
    await waitForHeading("Airfields");
    Object.assign(evidence.publicControl, await createOwnedAirfield(publicControlField, "PUBLIC"));
    Object.assign(evidence.airfield, await createOwnedAirfield(privateField, "PRIVATE"));
    await clickText(cdp, privateField.name, { selector: "a.table-link" });
    await waitForBrowser(
      cdp,
      `location.pathname === ${JSON.stringify(`/airfields/${evidence.airfield.id}`)}`,
      interrupts.signal,
      "The private airfield register link did not open its record.",
    );
    await waitForHeading(privateField.name);
    await capture("feature-t21-owner-private-airfield-desktop");

    await visit(cdp, `${FRONTEND_URL}/flights`, interrupts.signal);
    await waitForHeading("Flights");
    await clickText(cdp, "Add flight");
    await waitForVisible(cdp, "#flight-pilot", "private-flight form", interrupts.signal);
    await selectOption(cdp, "#flight-pilot", mara.name, interrupts.signal);
    await selectOption(cdp, "#flight-model", "E-flite Apprentice STS 1.5m", interrupts.signal);
    await selectOption(cdp, "#flight-airfield", privateField.name, interrupts.signal);
    const flightDayOffset = 100 + Math.floor(Math.random() * 200);
    const localTakeoff = new Date(
      Date.now() + flightDayOffset * 24 * 60 * 60_000 - new Date().getTimezoneOffset() * 60_000,
    )
      .toISOString()
      .slice(0, 16);
    await setValue(cdp, "#flight-takeoff", localTakeoff);
    await setValue(cdp, "#flight-duration", 300);
    await setValue(cdp, "#flight-event", hiddenFlightEvent);
    const createFlightStart = browser.apiEventSequence;
    await clickText(cdp, "Save flight", { selector: 'form.modal-body button[type="submit"]' });
    try {
      await waitForApiResponses(
        browser,
        createFlightStart,
        ["/api/flights"],
        interrupts.signal,
        "The private-airfield flight create and register refresh did not complete.",
      );
    } catch (error) {
      const state = await browserEvaluate(
        cdp,
        `(() => ({
          form: document.querySelector("form.modal-body")?.innerText ?? "",
          submitDisabled: document.querySelector("form.modal-body button[type='submit']")?.disabled ?? null,
          takeoff: document.querySelector("#flight-takeoff")?.value ?? "",
          pilot: document.querySelector("#flight-pilot")?.value ?? "",
          model: document.querySelector("#flight-model")?.value ?? "",
          airfield: document.querySelector("#flight-airfield")?.value ?? ""
        }))()`,
      );
      throw new Error(
        `${error instanceof Error ? error.message : "Flight creation failed"}; UI state ${JSON.stringify(state)}`,
      );
    }
    const flightCreate = apiEvents.findLast(
      (event) =>
        event.type === "request" &&
        event.method === "POST" &&
        event.pathname === "/api/flights" &&
        event.flightRequestSummary?.event === hiddenFlightEvent,
    );
    if (flightCreate?.flightRequestSummary?.airfieldId !== evidence.airfield.id) {
      throw new Error("The UI-created flight did not retain the selected private airfield relationship.");
    }
    await visit(cdp, `${FRONTEND_URL}/flights`, interrupts.signal);
    await waitForHeading("Flights");
    const expectedTakeoffLabel = flightCreate.flightRequestSummary.takeoffAt.replace(
      /\.\d{3}Z$/u,
      "Z",
    );
    const flightRows = await browserEvaluate(
      cdp,
      `(() => {
        return [...document.querySelectorAll(".data-table tbody tr")].map((row) => ({
          text: row.innerText,
          href: row.querySelector("a.table-link")?.getAttribute("href") ?? null
        }));
      })()`,
    );
    const matchingFlightRows = flightRows.filter(
      (row) =>
        row.text.includes(mara.name) &&
        row.text.includes(expectedTakeoffLabel) &&
        row.href,
    );
    const flightLink =
      matchingFlightRows.length === 1 ? matchingFlightRows[0].href : null;
    if (!flightLink) {
      throw new Error(
        `The newly saved flight did not appear in the visible register; expected ${JSON.stringify(expectedTakeoffLabel)}, rows ${JSON.stringify(flightRows)}`,
      );
    }
    evidence.flight.id = Number(new URL(flightLink, FRONTEND_URL).pathname.split("/").at(-1));
    await visit(cdp, `${FRONTEND_URL}/flights/${evidence.flight.id}`, interrupts.signal);
    try {
      await waitForBrowser(
        cdp,
        `document.body.innerText.includes(${JSON.stringify(hiddenFlightEvent)})`,
        interrupts.signal,
        "The newly saved flight detail did not render.",
      );
    } catch (error) {
      const state = await browserEvaluate(
        cdp,
        `(() => ({
          path: location.pathname,
          heading: document.querySelector(".page-heading h1")?.innerText ?? "",
          body: document.body.innerText.slice(-1600),
          flightRows: [...document.querySelectorAll(".data-table tbody tr")].map((row) => row.innerText),
          submittedFlight: ${JSON.stringify(flightCreate?.flightRequestSummary ?? null)}
        }))()`,
      );
      throw new Error(
        `${error instanceof Error ? error.message : "Flight detail failed"}; rendered state ${JSON.stringify(state)}`,
      );
    }
    await capture("feature-t21-owner-private-flight-desktop");

    await click(cdp, 'button[aria-label="Sign out"]');
    await waitForBrowser(
      cdp,
      'location.pathname === "/login" && Boolean(document.querySelector("#username"))',
      interrupts.signal,
      "Signing out the airfield owner did not return to sign in.",
    );
    await visit(cdp, `${FRONTEND_URL}/register`, interrupts.signal);
    await waitForBrowser(
      cdp,
      'location.pathname === "/register" && Boolean(document.querySelector("#username"))',
      interrupts.signal,
      "The synthetic pilot registration page did not appear.",
    );
    await setValue(cdp, "#username", evidence.secondPilot.username);
    const registrationPassword = `T21-${randomUUID()}-Synthetic!`;
    await setValue(cdp, "#password", registrationPassword);
    await click(cdp, 'form.auth-form button[type="submit"]');
    await waitForAuth();

    await visit(cdp, `${FRONTEND_URL}/airfields`, interrupts.signal);
    await waitForHeading("Airfields");
    await waitForBrowser(
      cdp,
      `document.body.innerText.includes(${JSON.stringify(publicControlField.name)})`,
      interrupts.signal,
      "The second PILOT could not see the public airfield control in the register.",
    );
    evidence.observations.push("second PILOT can see the public airfield control in the register");
    await assertHiddenAirfieldAbsent("second PILOT airfield list");
    await capture("feature-t21-second-pilot-hidden-airfield-list-desktop");
    await visit(cdp, `${FRONTEND_URL}/airfields?view=map`, interrupts.signal);
    await waitForHeading("Airfields");
    await waitForBrowser(
      cdp,
      `([...document.querySelectorAll(".map-marker")].some((marker) =>
        marker.getAttribute("aria-label")?.includes(${JSON.stringify(publicControlField.name)})))`,
      interrupts.signal,
      "The second PILOT could not see the public airfield control on the map.",
    );
    evidence.observations.push("second PILOT can see the public airfield control on the map");
    await assertHiddenAirfieldAbsent("second PILOT airfield map");
    await capture("feature-t21-second-pilot-hidden-airfield-map-desktop");

    await visit(cdp, `${FRONTEND_URL}/flights`, interrupts.signal);
    await waitForHeading("Flights");
    await waitForBrowser(
      cdp,
      `document.body.innerText.includes(${JSON.stringify(hiddenFlightEvent)})
        && !document.body.innerText.includes(${JSON.stringify(privateField.name)})`,
      interrupts.signal,
      "The second PILOT flight list did not retain the flight while omitting the private airfield.",
    );
    await assertHiddenAirfieldAbsent("second PILOT flight list");
    await capture("feature-t21-second-pilot-visible-flight-hidden-airfield-list-desktop");

    const hiddenRouteStart = browser.apiEventSequence;
    await visit(cdp, `${FRONTEND_URL}/airfields/${evidence.airfield.id}`, interrupts.signal);
    await waitForBrowser(
      cdp,
      `!document.body.innerText.includes(${JSON.stringify(privateField.name)})`,
      interrupts.signal,
      "The hidden airfield detail route disclosed its name.",
    );
    await assertHiddenAirfieldAbsent("second PILOT hidden airfield detail");
    const hiddenDetailResponse = apiEvents.findLast(
      (event) =>
        event.type === "response" &&
        event.sequence > hiddenRouteStart &&
        event.pathname === `/api/airfields/${evidence.airfield.id}`,
    );
    if (hiddenDetailResponse?.status !== 404) {
      throw new Error("The UI hidden-airfield detail request did not match not-found behavior.");
    }
    await visit(cdp, `${FRONTEND_URL}/flights/${evidence.flight.id}`, interrupts.signal);
    await waitForBrowser(
      cdp,
      `document.body.innerText.includes(${JSON.stringify(hiddenFlightEvent)})
        && document.body.innerText.includes("Hidden airfield")`,
      interrupts.signal,
      "The second PILOT did not retain the visible flight and accessible hidden-airfield label.",
    );
    await assertHiddenAirfieldAbsent("second PILOT flight detail");
    await capture("feature-t21-second-pilot-visible-flight-hidden-airfield-desktop");

    await click(cdp, 'button[aria-label="Sign out"]');
    await waitForBrowser(
      cdp,
      'location.pathname === "/login" && Boolean(document.querySelector("#username"))',
      interrupts.signal,
      "Signing out the second PILOT did not return to sign in.",
    );
    await signIn(
      cdp,
      FRONTEND_URL,
      { username: owner.username, password: owner.password },
      interrupts.signal,
    );
    await visit(cdp, `${FRONTEND_URL}/airfields/${evidence.airfield.id}`, interrupts.signal);
    await waitForHeading(privateField.name);
    await clickText(cdp, "Edit details");
    await waitForVisible(cdp, "#edit-airfield-visibility", "airfield visibility editor", interrupts.signal);
    await selectOption(
      cdp,
      "#edit-airfield-visibility",
      "Public to signed-in users",
      interrupts.signal,
      { exact: true },
    );
    const publicUpdateStart = browser.apiEventSequence;
    await clickText(cdp, "Save changes", { selector: "form.form-grid button[type='submit']" });
    await waitForApiResponses(
      browser,
      publicUpdateStart,
      [`/api/airfields/${evidence.airfield.id}`],
      interrupts.signal,
      "The owner visibility update and detail refresh did not complete.",
    );
    const visibilityUpdate = apiEvents.findLast(
      (event) =>
        event.type === "request" &&
        event.method === "PUT" &&
        event.pathname === `/api/airfields/${evidence.airfield.id}`,
    );
    if (visibilityUpdate?.airfieldRequestSummary?.visibility !== "PUBLIC") {
      throw new Error("The owner UI update did not submit public visibility.");
    }
    await waitForHeading(privateField.name);
    await capture("feature-t21-owner-public-airfield-desktop");

    await click(cdp, 'button[aria-label="Sign out"]');
    await waitForBrowser(
      cdp,
      'location.pathname === "/login" && Boolean(document.querySelector("#username"))',
      interrupts.signal,
      "Signing out the owner after publication did not return to sign in.",
    );
    await signIn(
      cdp,
      FRONTEND_URL,
      { username: evidence.secondPilot.username, password: registrationPassword },
      interrupts.signal,
    );
    await visit(cdp, `${FRONTEND_URL}/airfields`, interrupts.signal);
    await waitForHeading("Airfields");
    await waitForBrowser(
      cdp,
      `document.body.innerText.includes(${JSON.stringify(privateField.name)})
        && document.body.innerText.includes(${JSON.stringify(String(privateField.latitude))})
        && document.body.innerText.includes(${JSON.stringify(String(privateField.longitude))})`,
      interrupts.signal,
      "The second PILOT could not see the now-public airfield in the list.",
    );
    await capture("feature-t21-second-pilot-public-airfield-list-desktop");
    await visit(cdp, `${FRONTEND_URL}/airfields?view=map`, interrupts.signal);
    await waitForHeading("Airfields");
    await waitForBrowser(
      cdp,
      `document.body.innerText.includes(${JSON.stringify(privateField.name)})
        && document.body.innerText.includes(${JSON.stringify(fieldCoordinates)})`,
      interrupts.signal,
      "The second PILOT could not see the now-public airfield on the map.",
    );
    await capture("feature-t21-second-pilot-public-airfield-map-desktop");

    const expectedHiddenTarget404 = `404 /api/airfields/${evidence.airfield.id}`;
    const pageIssues = issues.filter((issue) => issue !== expectedHiddenTarget404);
    if (pageIssues.length) {
      throw new Error(`The manual privacy browser journey reported page issues: ${pageIssues.join(", ")}.`);
    }
    evidence.observations.push(
      "second PILOT registered via /register; private field became public only after owner UI update",
    );
    evidence.observations.push(
      `direct hidden-airfield UI navigation returned the same expected 404 as an unknown target (${expectedHiddenTarget404})`,
    );
    evidence.apiEvidence = apiEvents
      .filter(
        (event) =>
          event.pathname === "/api/airfields" ||
          event.pathname === `/api/airfields/${evidence.airfield.id}` ||
          event.pathname === "/api/flights" ||
          event.pathname === `/api/flights/${evidence.flight.id}`,
      )
      .map((event) => ({
        type: event.type,
        method: event.method,
        pathname: event.pathname,
        status: event.status ?? null,
        airfieldRequestSummary: event.airfieldRequestSummary ?? null,
        flightRequestSummary: event.flightRequestSummary ?? null,
      }));
    await writeBrowserEvidenceFile(
      evidenceDir,
      "feature-t21-manual-privacy.json",
      `${JSON.stringify(evidence, null, 2)}\n`,
    );
    report(
      `PILOT: Feature-T21 manual private/public airfield journey: PASS; screenshots ${screenshots.map((item) => item.filename).join(", ")}`,
    );
    return 0;
  } catch (error) {
    const message = error instanceof Error ? error.message : "Unexpected manual browser failure.";
    report(`Feature-T21 manual private/public airfield journey: FAIL — ${message}`);
    return 1;
  } finally {
    if (browser) await browser.cleanup();
    interrupts.dispose();
  }
}

export async function executeBrowserChecks({
  adapters = createSystemAdapters(undefined, resolveBrowserEvidenceDirectory()),
  signal,
  report = (message) => console.log(message),
} = {}) {
  const owned = [];
  const reportedRoles = new Set();
  let failed = false;
  let firstError;
  const scenarioReport = (message) => {
    const role = /^(ADMIN|PILOT|VIEWER):/u.exec(message)?.[1];
    if (role) reportedRoles.add(role);
    report(message);
  };
  try {
    checkAborted(signal);
    const config = await adapters.loadConfig();
    if (!config.adminUsername || !config.adminPassword) {
      throw new Error(
        "Bootstrap administrator configuration is missing; set FLIGHTLOG_BOOTSTRAPADMIN_USERNAME and FLIGHTLOG_BOOTSTRAPADMIN_PASSWORD in the local .env file.",
      );
    }
    const browserPath = await adapters.findBrowser();
    if (!browserPath)
      throw new Error(
        "Chrome is unavailable; install local Chrome or set CHROME_BIN.",
      );
    for (const port of [BACKEND_PORT, FRONTEND_PORT]) {
      checkAborted(signal);
      await adapters.checkPort(port);
    }
    for (const name of ["backend", "frontend"]) {
      checkAborted(signal);
      const service = await adapters.startService(name, config);
      owned.push(service);
      await adapters.waitForService(service, name, signal);
    }
    const browser = await adapters.startBrowser(browserPath, signal);
    owned.push(browser);
    await adapters.runScenarios(browser, config, signal, scenarioReport);
  } catch (error) {
    failed = true;
    firstError = error;
    try {
      for (const role of ["ADMIN", "PILOT", "VIEWER"]) {
        if (!reportedRoles.has(role))
          scenarioReport(`${role}: NOT RUN (prerequisite or earlier failure)`);
      }
    } catch {
      // Keep the original failure if reporting it also fails.
    }
  } finally {
    let cleanupFailed = false;
    for (const resource of owned.reverse()) {
      try {
        await resource.cleanup();
      } catch {
        cleanupFailed = true;
      }
    }
    if (cleanupFailed) {
      const cleanupError = new Error(
        "Browser checks failed to clean up one or more owned resources.",
      );
      if (failed) {
        try {
          report(cleanupError.message);
        } catch {
          // Keep the original failure if reporting cleanup also fails.
        }
      } else {
        failed = true;
        firstError = cleanupError;
      }
    }
  }
  if (failed) throw firstError;
  report("Browser checks: PASS");
}

export function createInterruptController(target = process) {
  const controller = new AbortController();
  const onInterrupt = () =>
    controller.abort(new Error("Browser check interrupted."));
  target.once("SIGINT", onInterrupt);
  target.once("SIGTERM", onInterrupt);
  return {
    signal: controller.signal,
    dispose() {
      target.removeListener("SIGINT", onInterrupt);
      target.removeListener("SIGTERM", onInterrupt);
    },
  };
}

export async function runCli({
  adapters,
  createAdapters = createSystemAdapters,
  evidenceDir,
  signalSource = process,
  stdout = (message) => console.log(message),
  stderr = (message) => console.error(message),
} = {}) {
  const interrupts = createInterruptController(signalSource);
  try {
    await executeBrowserChecks({
      adapters: adapters ?? createAdapters(
        undefined,
        resolveBrowserEvidenceDirectory(evidenceDir),
      ),
      signal: interrupts.signal,
      report: stdout,
    });
    return 0;
  } catch (error) {
    const message =
      error instanceof Error
        ? error.message
        : "Unexpected browser-check failure.";
    stderr(`Browser checks: FAIL — ${message}`);
    return 1;
  } finally {
    interrupts.dispose();
  }
}

if (
  process.argv[1] &&
  path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)
) {
  process.exitCode = process.argv.includes("--manual-dev-airfield-metadata")
    ? await runManualDevAirfieldMetadataCheck()
    : await runCli();
}
