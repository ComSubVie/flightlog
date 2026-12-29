import assert from "node:assert/strict";
import {
  mkdir,
  mkdtemp,
  readFile,
  readdir,
  rm,
  writeFile,
} from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { test } from "node:test";
import { createHash, randomBytes } from "node:crypto";
import { fileURLToPath } from "node:url";
import { JSDOM } from "jsdom";
import {
  addCaptureHighlight,
  assertSafeCaptureText,
  assertSyntheticTilePolicy,
  assertSyntheticApplicationAccounts,
  assertVisibleEnabledNamedControlCount,
  CAPTURE_INVENTORY,
  createFlightThroughUi,
  captureGeometry,
  collectVisibleCaptureText,
  createGuideCaptureMap,
  createCapturePrivacyArguments,
  createForbiddenCaptureText,
  createSyntheticMapObservation,
  createSyntheticTileFixtureFailureRecorder,
  FULL_APPLICATION_CAPTURE_NAMES,
  executeBrowserChecks,
  GUIDE_CAPTURE_MAP,
  GUIDE_EXAMPLES,
  guideBatteryResponseContext,
  guideModelResponseContext,
  inspectAirfieldRegister,
  inspectCaptureElementVisibility,
  inspectVisibleEnabledNamedControls,
  resolveUniqueOption,
  selectGuideFlightBattery,
  selectGuideFlightModel,
  selectOption,
  startSyntheticTileFixture,
  syntheticTilePolicyFailure,
  waitForSelector,
  withSyntheticTilePolicyDiagnostics,
} from "./browser-check.mjs";
import * as browserCheck from "./browser-check.mjs";
import {
  assertNoConfiguredSecrets,
  generateAtomically,
  GUIDE_CAPTURES,
  generateUserGuides,
  renderGuide,
  renderRoleGuides,
  runCli,
  validateCaptures,
  validateCaptureReferenceInventory,
  validateGuideLinks,
} from "./user-guide.mjs";

const PNG_SIGNATURE = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);

function captureDom(markup) {
  const dom = new JSDOM(`<main>${markup}</main>`);
  const rectFor = (element) => {
    if (!element?.hasAttribute("data-visible")) return [];
    const left = Number(element.dataset.left ?? 10);
    const top = Number(element.dataset.top ?? 10);
    return [
      {
        left,
        top,
        right: left + Number(element.dataset.width ?? 100),
        bottom: top + Number(element.dataset.height ?? 20),
      },
    ];
  };
  dom.window.HTMLElement.prototype.getClientRects = function getClientRects() {
    return rectFor(this);
  };
  dom.window.Range.prototype.getClientRects = function getClientRects() {
    const element =
      this.startContainer.nodeType === dom.window.Node.TEXT_NODE
        ? this.startContainer.parentElement
        : this.startContainer;
    return rectFor(element);
  };
  return dom;
}

function splitCaptureMarkup(
  value,
  {
    containerDisplay = "inline-flex",
    firstLeft = 10,
    firstTop = 10,
    firstHeight = 20,
    firstWidth = 100,
    secondLeft = 110,
    secondTop = 10,
    secondHeight = 20,
  } = {},
) {
  const splitAt = Math.floor(value.length / 2);
  const layoutStyle =
    containerDisplay === "inline-grid" ? "grid-auto-flow:column;" : "";
  return (
    `<span style="display:${containerDisplay};${layoutStyle}">` +
    `<span data-visible style="display:block" data-left="${firstLeft}" data-top="${firstTop}" data-height="${firstHeight}" data-width="${firstWidth}">synthetic-record ${value.slice(0, splitAt)}</span>` +
    `<span data-visible style="display:block" data-left="${secondLeft}" data-top="${secondTop}" data-height="${secondHeight}" data-width="100">${value.slice(splitAt)}</span>` +
    "</span>"
  );
}

async function snapshotTree(root) {
  const files = new Map();
  async function visit(directory, prefix = "") {
    for (const entry of (
      await readdir(directory, { withFileTypes: true })
    ).sort((a, b) => a.name.localeCompare(b.name))) {
      const relative = path.posix.join(prefix, entry.name);
      const absolute = path.join(directory, entry.name);
      if (entry.isDirectory()) await visit(absolute, relative);
      else
        files.set(
          relative,
          createHash("sha256")
            .update(await readFile(absolute))
            .digest("hex"),
        );
    }
  }
  await visit(root);
  return files;
}

function syntheticMapCdp({ failDisable = false, stallFulfill = false } = {}) {
  let pausedListener;
  const calls = [];
  return {
    calls,
    on(name, listener) {
      assert.equal(name, "Fetch.requestPaused");
      pausedListener = listener;
      return () => {
        pausedListener = undefined;
        calls.push({ method: "unsubscribe" });
      };
    },
    async send(method, parameters = {}) {
      calls.push({
        method,
        responseCode: parameters.responseCode ?? null,
      });
      if (failDisable && method === "Fetch.disable")
        throw new Error("Synthetic Fetch.disable failure.");
      if (stallFulfill && method === "Fetch.fulfillRequest")
        return new Promise(() => {});
    },
    pause(event) {
      assert.ok(pausedListener);
      pausedListener(event);
    },
  };
}

function syntheticMapBrowser() {
  const observation = createSyntheticMapObservation();
  const privacyScope = [];
  return {
    observation,
    browser: {
      tileRequests: observation.tileRequests,
      geocodingRequests: observation.geocodingRequests,
      mapConsoleFindings: observation.consoleFindings,
      getTileRequestById: observation.getTileRequestById,
      setMapConsolePrivacy: (enabled) => privacyScope.push(enabled),
    },
    privacyScope,
  };
}

test("guide rendering requires available captures and meaningful alternative text", () => {
  const source =
    "{{capture:pilot-model-record|Pilot model record with a synthetic model.}}";
  assert.equal(
    renderGuide(source, new Set(["pilot-model-record"])),
    "![Pilot model record with a synthetic model.](pilot-model-record.png)",
  );
  assert.throws(
    () => renderGuide("{{capture:missing|Missing image}}", new Set()),
    /unavailable screenshot/u,
  );
  assert.throws(
    () => renderGuide("{{capture:present|   }}", new Set(["present"])),
    /meaningful alternative text/u,
  );
});

test("generated local links are checked against the output inventory", () => {
  validateGuideLinks(
    "[Pilot](./pilot.md) and ![Model](pilot-model-record.png)",
    new Set(["pilot.md", "pilot-model-record.png"]),
  );
  assert.throws(
    () => validateGuideLinks("[Missing](missing.md)", new Set()),
    /does not resolve/u,
  );
});

test("guide privacy rejects exact configured identities and secrets without treating role names as accounts", () => {
  assert.doesNotThrow(() =>
    assertNoConfiguredSecrets(
      "Administrators can use the ADMIN role and account role management.",
      { adminUsername: "admin", adminPassword: "local-secret-value" },
    ),
  );
  assert.throws(
    () =>
      assertNoConfiguredSecrets(
        "Synthetic notes for admin show the configured account.",
        { adminUsername: "admin", adminPassword: "local-secret-value" },
      ),
    /configured account data/u,
  );
  assert.throws(
    () =>
      assertNoConfiguredSecrets(
        "Synthetic notes include local-secret-value in the generated guide.",
        { adminUsername: "other-admin", adminPassword: "local-secret-value" },
      ),
    /configured account data/u,
  );
});

test("expanded journey selectors wait for readiness and reject zero or ambiguous matches", () => {
  const options = [
    { value: "1", text: "Synthetic pilot · PILOT", disabled: false },
    { value: "2", text: "Other pilot · PILOT", disabled: false },
  ];
  assert.equal(
    resolveUniqueOption({ enabled: false, options }, "Synthetic pilot"),
    null,
  );
  assert.throws(
    () =>
      resolveUniqueOption({ enabled: true, options: [] }, "Synthetic pilot"),
    /No enabled selector option/u,
  );
  assert.throws(
    () => resolveUniqueOption({ enabled: true, options }, "pilot"),
    /More than one enabled selector option/u,
  );
  assert.equal(
    resolveUniqueOption({ enabled: true, options }, "Synthetic pilot"),
    "1",
  );
  assert.equal(
    resolveUniqueOption({ enabled: true, options }, "Synthetic pilot · PILOT", {
      exact: true,
    }),
    "1",
  );
});

test("selector consumer waits for enabled options and never dispatches on missing or ambiguous matches", async () => {
  const dom = new JSDOM(
    '<select id="pilot" disabled><option value="1">Mara Feldner</option></select>',
    {
      runScripts: "outside-only",
    },
  );
  const select = dom.window.document.querySelector("#pilot");
  const events = [];
  select.addEventListener("input", () => events.push("input"));
  select.addEventListener("change", () => events.push("change"));
  let observedFirstPoll;
  const firstPoll = new Promise((resolve) => {
    observedFirstPoll = resolve;
  });
  const cdp = {
    evaluate: async (expression) => {
      const result = dom.window.eval(expression);
      observedFirstPoll();
      return result;
    },
  };
  const pending = selectOption(cdp, "#pilot", "Mara Feldner", undefined, {
    exact: true,
  });
  await firstPoll;
  assert.deepEqual(events, []);
  select.disabled = false;
  await pending;
  assert.deepEqual(events, ["input", "change"]);
  assert.equal(select.value, "1");

  events.length = 0;
  select.disabled = true;
  await assert.rejects(
    selectOption(cdp, "#pilot", "Mara Feldner", undefined, {
      exact: true,
      timeoutMs: 200,
    }),
    /#pilot.*present=true, enabled=false, enabled matches=1/u,
  );
  assert.deepEqual(events, []);
  select.disabled = false;
  await assert.rejects(
    selectOption(cdp, "#pilot", "Missing", undefined, {
      exact: true,
      timeoutMs: 200,
    }),
    /#pilot.*present=true, enabled=true, enabled matches=0/u,
  );
  assert.deepEqual(events, []);
  const duplicate = dom.window.document.createElement("option");
  duplicate.value = "2";
  duplicate.textContent = "Mara Feldner";
  select.append(duplicate);
  await assert.rejects(
    selectOption(cdp, "#pilot", "Mara Feldner", undefined, { exact: true }),
    /#pilot.*present=true, enabled=true, enabled matches=2/u,
  );
  assert.deepEqual(events, []);
  assert.equal(select.value, "1");
  dom.window.close();
});

test("dependent selector diagnostics retain pilot prerequisite and match counts", async () => {
  const dom = new JSDOM(
    '<select id="flight-pilot"><option>Mara Feldner</option></select><select id="flight-model" disabled><option>Shared model</option></select><p role="status">Loading models for the selected pilot…</p>',
    { runScripts: "outside-only" },
  );
  const cdp = { evaluate: async (expression) => dom.window.eval(expression) };
  const model = dom.window.document.querySelector("#flight-model");
  const options = {
    pilotName: "Mara Feldner",
    requireUnique: true,
    timeoutMs: 100,
  };
  await assert.rejects(
    waitForSelector(cdp, "#flight-model", "Shared model", undefined, options),
    /present=true, enabled=false, enabled matches=1, matching options=\["Shared model"\], pilot present=true, enabled=true, selected="Mara Feldner", selected id="Mara Feldner".*models loading=true/u,
  );
  model.disabled = false;
  dom.window.document.querySelector('[role="status"]').remove();
  await assert.rejects(
    waitForSelector(cdp, "#flight-model", "Missing", undefined, options),
    /present=true, enabled=true, enabled matches=0, matching options=\[\], pilot present=true, enabled=true, selected="Mara Feldner", selected id="Mara Feldner".*models loading=false/u,
  );
  model.append(model.options[0].cloneNode(true));
  await assert.rejects(
    waitForSelector(cdp, "#flight-model", "Shared model", undefined, options),
    /present=true, enabled=true, enabled matches=2, matching options=\["Shared model","Shared model"\], pilot present=true, enabled=true, selected="Mara Feldner", selected id="Mara Feldner"/u,
  );
  await assert.rejects(
    waitForSelector(cdp, "#absent", "Shared model", undefined, options),
    /present=false, enabled=false, enabled matches=0/u,
  );
  model.options[1].remove();
  await assert.rejects(
    waitForSelector(cdp, "#flight-model", "Shared model", undefined, {
      ...options,
      pilotName: "Eva Moser",
    }),
    /enabled matches=1, matching options=\["Shared model"\], pilot present=true, enabled=true, selected="Mara Feldner", selected id="Mara Feldner", expected="Eva Moser"/u,
  );
  dom.window.close();
});

test("guide model selection failures retain the actual pilot response through the guide consumer", async () => {
  const cases = [
    {
      modelMarkup:
        '<select id="flight-model"><option value="0" disabled>Select model</option></select>',
      summary: [],
      expectedMatchCount: 0,
    },
    {
      modelMarkup:
        '<select id="flight-model"><option value="4">Shared model · Ready</option><option value="5">Shared model · Ready</option></select>',
      summary: [
        { name: "Shared model", pilotNames: ["Mara Feldner"] },
        { name: "Shared model", pilotNames: ["Mara Feldner"] },
      ],
      expectedMatchCount: 2,
    },
  ];
  for (const scenario of cases) {
    const dom = new JSDOM(
      `<div class="page-heading"><button class="button-primary">Add flight</button></div>
      <form class="modal-body"><select id="flight-pilot"><option value="17">Mara Feldner</option></select>
      ${scenario.modelMarkup}</form>`,
      { runScripts: "outside-only" },
    );
    const model = dom.window.document.querySelector("#flight-model");
    const events = [];
    model.addEventListener("input", () => events.push("input"));
    model.addEventListener("change", () => events.push("change"));
    const cdp = { evaluate: async (expression) => dom.window.eval(expression) };
    const apiEvents = [
      {
        type: "response",
        method: "GET",
        pathname: "/api/models",
        pilotId: "17",
        status: 200,
        modelSummary: scenario.summary,
      },
    ];
    const originalDateNow = Date.now;
    let time = 0;
    Date.now = () => {
      time += 15_001;
      return time;
    };
    try {
      await assert.rejects(
        selectGuideFlightModel(cdp, apiEvents, {
          pilotId: 17,
          pilotName: "Mara Feldner",
          modelName: "Shared model",
        }),
        (error) => {
          assert.match(
            error.message,
            new RegExp(
              `enabled matches=${scenario.expectedMatchCount}.*selected="Mara Feldner".*expected="Mara Feldner".*response=`,
              "u",
            ),
          );
          assert.match(
            error.message,
            /"path":"\/api\/models","status":200,"queriedPilot":"17"/u,
          );
          if (scenario.expectedMatchCount === 0) {
            assert.match(error.message, /"models":\[\]/u);
          } else {
            assert.match(
              error.message,
              /"models":\[\{"name":"Shared model","pilotNames":\["Mara Feldner"\]\}/u,
            );
          }
          return true;
        },
      );
      assert.deepEqual(events, []);
    } finally {
      Date.now = originalDateNow;
      dom.window.close();
    }
  }
});

test("guide battery selection failures retain the actual pilot response through the guide consumer", async () => {
  const scenarios = [
    {
      batteryMarkup:
        '<option value="0" disabled>Select battery</option><option value="9">Other pack · 4 cells · 5000 mAh · weight unknown</option>',
      summary: [
        { name: "Other pack", pilots: [{ id: 17, name: "Mara Feldner" }], status: "ACTIVE" },
        { name: "Guide pack", pilots: [{ id: 18, name: "Eva Moser" }], status: "ACTIVE" },
        { name: "Shared pack", pilots: [{ id: 17, name: "Mara Feldner" }, { id: 18, name: "Eva Moser" }], status: "ACTIVE" },
      ],
      expectedMatchCount: 0,
      expectedPilotBatteries: [
        { name: "Other pack", pilots: [{ id: 17, name: "Mara Feldner" }], status: "ACTIVE" },
        { name: "Shared pack", pilots: [{ id: 17, name: "Mara Feldner" }, { id: 18, name: "Eva Moser" }], status: "ACTIVE" },
      ],
    },
    {
      batteryMarkup:
        '<option value="9">Guide pack · 4 cells · 5000 mAh · weight unknown</option><option value="10">Guide pack · 4 cells · 5000 mAh · weight unknown</option>',
      summary: [
        { name: "Guide pack", pilots: [{ id: 17, name: "Mara Feldner" }], status: "ACTIVE" },
        { name: "Guide pack", pilots: [{ id: 17, name: "Mara Feldner" }], status: "ACTIVE" },
      ],
      expectedMatchCount: 2,
      expectedPilotBatteries: [
        { name: "Guide pack", pilots: [{ id: 17, name: "Mara Feldner" }], status: "ACTIVE" },
        { name: "Guide pack", pilots: [{ id: 17, name: "Mara Feldner" }], status: "ACTIVE" },
      ],
    },
  ];
  for (const scenario of scenarios) {
    const dom = new JSDOM(
      `<form class="modal-body">
      <select id="flight-pilot"><option value="17" selected>Mara Feldner</option></select>
      <select id="flight-model"><option value="4" selected>Shared model · Ready</option></select>
      <select id="flight-airfield"><option value="3" selected>Field</option></select>
      <select id="flight-batteries" multiple>${scenario.batteryMarkup}</select>
      </form>`,
      { runScripts: "outside-only" },
    );
    const batteries = dom.window.document.querySelector("#flight-batteries");
    const events = [];
    batteries.addEventListener("input", () => events.push("input"));
    batteries.addEventListener("change", () => events.push("change"));
    const cdp = { evaluate: async (expression) => dom.window.eval(expression) };
    const apiEvents = [
      {
        type: "response",
        method: "GET",
        pathname: "/api/batteries",
        status: 200,
        query: { page: "0" },
        batterySummary: scenario.summary,
      },
    ];
    const originalDateNow = Date.now;
    let time = 0;
    Date.now = () => {
      time += 15_001;
      return time;
    };
    try {
      await assert.rejects(
        selectGuideFlightBattery(cdp, apiEvents, {
          pilotId: 17,
          pilotName: "Mara Feldner",
          batteryName: "Guide pack",
        }),
        (error) => {
          assert.match(
            error.message,
            new RegExp(
              `enabled matches=${scenario.expectedMatchCount}.*selected="Mara Feldner", selected id="17", expected="Mara Feldner".*response=`,
              "u",
            ),
          );
          assert.match(
            error.message,
            /"path":"\/api\/batteries","status":200,"query":\{"page":"0"\}/u,
          );
          assert.match(
            error.message,
            /"selectedPilot":\{"name":"Mara Feldner","id":"17"\},"expectedPilot":\{"name":"Mara Feldner","id":"17"\},"expectedBattery":"Guide pack"/u,
          );
          assert.deepEqual(
            guideBatteryResponseContext(apiEvents, {
              pilotId: 17,
              pilotName: "Mara Feldner",
              batteryName: "Guide pack",
            }).pilotBatteries,
            scenario.expectedPilotBatteries,
          );
          if (scenario.expectedMatchCount === 0) {
            assert.match(error.message, /"matchingBatteries":\[\]/u);
          } else {
            assert.match(
              error.message,
              /"matchingBatteries":\[\{"name":"Guide pack","pilots":\[\{"id":17,"name":"Mara Feldner"\}\],"status":"ACTIVE"\}/u,
            );
          }
          return true;
        },
      );
      assert.deepEqual(
        [...batteries.selectedOptions].map((option) => option.value),
        [],
      );
      assert.deepEqual(events, []);
    } finally {
      Date.now = originalDateNow;
      dom.window.close();
    }
  }
});

test("pre-submit form visibility rejects a control clipped by a scrollable ancestor inside the viewport", () => {
  const dom = new JSDOM(
    '<section id="modal" style="overflow:auto"><button id="submit">Save model</button></section>',
  );
  const panel = dom.window.document.querySelector("#modal");
  const submit = dom.window.document.querySelector("#submit");
  Object.defineProperties(panel, {
    clientWidth: { configurable: true, value: 100 },
    clientHeight: { configurable: true, value: 80 },
    clientLeft: { configurable: true, value: 0 },
    clientTop: { configurable: true, value: 0 },
  });
  panel.getBoundingClientRect = () => ({
    left: 0,
    top: 0,
    right: 100,
    bottom: 80,
  });
  let submitTop = 65;
  submit.getBoundingClientRect = () => ({
    left: 10,
    top: submitTop,
    right: 90,
    bottom: submitTop + 25,
  });
  submit.getClientRects = () => [{}];
  const clipped = inspectCaptureElementVisibility(submit, {
    width: 200,
    height: 200,
  });
  assert.equal(clipped.visible, false);
  assert.equal(clipped.reason, "clipped-by-ancestor");
  assert.deepEqual(clipped.clippedBy, ["modal"]);
  submitTop = 45;
  assert.equal(
    inspectCaptureElementVisibility(submit, { width: 200, height: 200 })
      .visible,
    true,
  );
  dom.window.close();
});

test("named-control counts separate viewport visibility from screenshot containment", async () => {
  const dom = new JSDOM(
    '<div id="fixture"><button aria-label="Add Airfield">Add Airfield</button></div>',
    { runScripts: "outside-only" },
  );
  const { document } = dom.window;
  const root = document.querySelector("#fixture");
  const button = root.querySelector("button");
  const rect = (left, top, width, height) => ({
    left,
    top,
    right: left + width,
    bottom: top + height,
    width,
    height,
  });
  let buttonRect = rect(40, 40, 120, 30);
  let rootWidth = 300;
  let hit = button;
  Object.defineProperties(dom.window, {
    innerWidth: { configurable: true, value: 400 },
    innerHeight: { configurable: true, value: 300 },
  });
  Object.defineProperties(root, {
    clientWidth: { configurable: true, get: () => rootWidth },
    clientHeight: { configurable: true, value: 200 },
    clientLeft: { configurable: true, value: 0 },
    clientTop: { configurable: true, value: 0 },
  });
  root.getBoundingClientRect = () => rect(0, 0, rootWidth, 200);
  button.getBoundingClientRect = () => buttonRect;
  button.getClientRects = () => [buttonRect];
  Object.defineProperty(button, "innerText", {
    configurable: true,
    get: () =>
      button.style.visibility === "hidden" ||
      root.style.visibility === "hidden"
        ? ""
        : "Add Airfield",
  });
  document.elementFromPoint = () => hit;
  const cdp = { evaluate: async (expression) => dom.window.eval(expression) };
  const inspect = (captureClip) =>
    inspectVisibleEnabledNamedControls(
      cdp,
      "Add Airfield",
      "#fixture",
      captureClip,
    );
  const check = (expected, captureClip) =>
    assertVisibleEnabledNamedControlCount(
      cdp,
      "Add Airfield",
      expected,
      "fixture control",
      { rootSelector: "#fixture", captureClip },
    );
  try {
    let state = await check(1);
    assert.equal(state.matches.length, 1);
    assert.equal(state.matches[0].name, "Add Airfield");
    assert.equal(state.matches[0].enabled, true);
    assert.equal(state.matches[0].visible, true);

    for (const hidden of [button, root]) {
      hidden.style.visibility = "hidden";
      state = await inspect();
      assert.equal(state.matches.length, 1);
      assert.equal(state.matches[0].name, "Add Airfield");
      assert.equal(state.matches[0].text, "");
      assert.equal(state.matches[0].enabled, true);
      assert.equal(state.matches[0].visible, false);
      assert.equal(state.matches[0].visibilityReason, "hidden-style");
      await check(0);
      hidden.style.visibility = "";
    }

    rootWidth = 110;
    root.style.overflow = "hidden";
    state = await check(1);
    assert.equal(state.matches[0].visible, true);
    assert.equal(state.matches[0].visibilityReason, null);
    assert.equal(
      hit,
      button,
      "The partial clip must not depend on a missed center hit.",
    );
    state = await check(0, { x: 0, y: 0, width: 400, height: 300 });
    assert.equal(state.matches[0].visibilityReason, "clipped-by-ancestor");
    root.style.overflow = "visible";

    buttonRect = rect(-20, 40, 120, 30);
    state = await check(1);
    assert.equal(state.matches[0].visible, true);
    assert.equal(state.matches[0].visibilityReason, null);
    assert.equal(
      hit,
      button,
      "The partial viewport clip must keep the center hit.",
    );
    state = await check(0, { x: 0, y: 0, width: 400, height: 300 });
    assert.equal(state.matches[0].visibilityReason, "outside-viewport");

    buttonRect = rect(40, 40, 120, 30);
    state = await check(1);
    assert.equal(state.matches[0].visible, true);
    state = await check(0, { x: 80, y: 0, width: 200, height: 200 });
    assert.equal(state.matches[0].visibilityReason, "outside-capture");
    assert.equal(
      hit,
      button,
      "The capture clip must not depend on an obscured center.",
    );

    hit = root;
    state = await check(0);
    assert.equal(state.matches[0].visibilityReason, "center-obscured");
    hit = button;
    button.disabled = true;
    state = await check(0);
    assert.equal(state.matches[0].visible, true);
    assert.equal(state.matches[0].enabled, false);
    button.disabled = false;

    const duplicate = button.cloneNode(true);
    const duplicateRect = rect(200, 40, 120, 30);
    duplicate.getBoundingClientRect = () => duplicateRect;
    duplicate.getClientRects = () => [duplicateRect];
    Object.defineProperty(duplicate, "innerText", { value: "Add Airfield" });
    root.append(duplicate);
    document.elementFromPoint = (x) => (x >= 200 ? duplicate : button);
    state = await check(2);
    assert.equal(state.count, 2);
    state = await check(1, { x: 0, y: 0, width: 180, height: 200 });
    assert.equal(state.count, 1);
    assert.equal(
      state.matches.filter((control) => control.visible).length,
      1,
      "The screenshot region must exclude the visible duplicate outside its clip.",
    );
    await assert.rejects(() => check(1), /found 2/u);
  } finally {
    dom.window.close();
  }
});

test("flight creation passes pilot and loading context through model selection failures without selecting a model", async () => {
  const scenarios = [
    {
      model:
        '<select id="flight-model" disabled><option value="1">Shared model</option></select><p role="status">Loading models for the selected pilot…</p>',
      message:
        /enabled=false, enabled matches=1, matching options=\["Shared model"\], pilot present=true, enabled=true, selected="Mara Feldner", selected id="1", expected="Mara Feldner", models loading=true/u,
    },
    {
      model:
        '<select id="flight-model"><option disabled>Select a model</option></select>',
      message:
        /enabled=true, enabled matches=0, matching options=\[\], pilot present=true, enabled=true, selected="Mara Feldner", selected id="1", expected="Mara Feldner", models loading=false/u,
    },
    {
      model:
        '<select id="flight-model"><option value="1">Shared model</option><option value="2">Shared model</option></select>',
      message:
        /enabled=true, enabled matches=2, matching options=\["Shared model","Shared model"\], pilot present=true, enabled=true, selected="Mara Feldner", selected id="1", expected="Mara Feldner", models loading=false/u,
    },
  ];

  for (const scenario of scenarios) {
    const dom = new JSDOM(
      `<div class="page-heading"><button class="button-primary">Create</button></div>
      <select id="flight-pilot"><option value="1">Mara Feldner</option></select>
      ${scenario.model}
      <select id="flight-airfield"><option value="3">Field</option></select>`,
      { runScripts: "outside-only" },
    );
    const model = dom.window.document.querySelector("#flight-model");
    const events = [];
    model.addEventListener("input", () => events.push("input"));
    model.addEventListener("change", () => events.push("change"));
    const cdp = { evaluate: async (expression) => dom.window.eval(expression) };
    const originalDateNow = Date.now;
    let time = 0;
    Date.now = () => {
      time += 15_001;
      return time;
    };
    try {
      await assert.rejects(
        createFlightThroughUi(
          { cdp, apiEvents: [] },
          {
            pilotName: "Mara Feldner",
            modelName: "Shared model",
            airfieldName: "Field",
            durationSeconds: 60,
            event: "Synthetic flight",
            minutesAfterPastHour: 1,
          },
        ),
        scenario.message,
      );
      assert.deepEqual(events, []);
    } finally {
      Date.now = originalDateNow;
      dom.window.close();
    }
  }
});

test("airfield register binds unique rows to labeled latitude and longitude columns", () => {
  const dom = new JSDOM(
    '<table class="data-table"><thead><tr><th>AIRFIELD</th><th>LATITUDE</th><th>LONGITUDE</th></tr></thead><tbody><tr><td><a class="table-link">Flugfeld der FMG Amstetten</a></td><td>48.10422</td><td>14.82294</td></tr></tbody></table>',
  );
  const example = {
    name: "Flugfeld der FMG Amstetten",
    coordinates: { latitude: 48.10422, longitude: 14.82294 },
  };
  assert.deepEqual(inspectAirfieldRegister(dom.window.document, [example]), [
    { name: example.name, unique: true, latitude: true, longitude: true },
  ]);
  const cells = dom.window.document.querySelectorAll("tbody td");
  cells[1].textContent = "14.82294";
  cells[2].textContent = "48.10422";
  assert.deepEqual(inspectAirfieldRegister(dom.window.document, [example]), [
    { name: example.name, unique: true, latitude: false, longitude: false },
  ]);
  dom.window.close();
});

test("browser battery cycle lookup handles CSS-uppercase labels and rejects invalid DOM values", () => {
  const renderedCycleCell = [
    {
      labels: [{ semanticText: "Cycles", renderedText: "CYCLES" }],
      displayedValues: ["1"],
    },
  ];
  assert.equal(renderedCycleCell[0].labels[0].renderedText, "CYCLES");
  const displayedIntegerLookup =
    typeof browserCheck.readDisplayedInteger === "function"
      ? browserCheck.readDisplayedInteger
      : // Keep a pre-fix run assertion-based: this is the original innerText lookup and null coercion.
        (cells, label) =>
          Number(
            cells.find((cell) =>
              cell.labels.some((item) => item.renderedText.trim() === label),
            )?.displayedValues[0] ?? null,
          );
  assert.equal(displayedIntegerLookup(renderedCycleCell, "Cycles"), 1);

  if (typeof browserCheck.readDisplayedInteger !== "function") return;

  assert.throws(
    () => displayedIntegerLookup([], "Cycles"),
    /no matching "Cycles" detail label was found/u,
  );
  assert.throws(
    () =>
      displayedIntegerLookup(
        [
          ...renderedCycleCell,
          {
            labels: [{ semanticText: "Cycles", renderedText: "CYCLES" }],
            displayedValues: ["1"],
          },
        ],
        "Cycles",
      ),
    /found 2 matching "Cycles" labels/u,
  );
  assert.throws(
    () =>
      displayedIntegerLookup(
        [
          {
            labels: [{ semanticText: "Cycles", renderedText: "CYCLES" }],
            displayedValues: [],
          },
        ],
        "Cycles",
      ),
    /has no displayed value/u,
  );
  assert.throws(
    () =>
      displayedIntegerLookup(
        [
          {
            labels: [{ semanticText: "Cycles", renderedText: "CYCLES" }],
            displayedValues: ["1", "2"],
          },
        ],
        "Cycles",
      ),
    /has 2 displayed values/u,
  );
  assert.throws(
    () =>
      displayedIntegerLookup(
        [
          {
            labels: [{ semanticText: "Cycles", renderedText: "CYCLES" }],
            displayedValues: ["  "],
          },
        ],
        "Cycles",
      ),
    /value is blank/u,
  );
  assert.throws(
    () =>
      displayedIntegerLookup(
        [
          {
            labels: [{ semanticText: "Cycles", renderedText: "CYCLES" }],
            displayedValues: ["1.5"],
          },
        ],
        "Cycles",
      ),
    /value is not an integer/u,
  );

  if (typeof browserCheck.collectDetailCells !== "function") return;
  const dom = new JSDOM(
    '<div class="detail-cell"><span>Cycles</span><strong>1</strong></div>',
  );
  const { document, HTMLElement } = dom.window;
  const value = document.querySelector("strong");
  // jsdom has no layout or innerText; model Chrome's hidden-element innerText and layout boxes.
  Object.defineProperty(HTMLElement.prototype, "innerText", {
    get() {
      return this.textContent;
    },
  });
  value.getClientRects = () => (value.style.display === "none" ? [] : [{}]);
  const lookup = () =>
    displayedIntegerLookup(
      browserCheck.collectDetailCells(document, browserCheck.isDisplayed),
      "Cycles",
    );
  assert.equal(lookup(), 1);
  value.style.display = "none";
  assert.equal(value.innerText, "1");
  assert.throws(lookup, /has no displayed value/u);
  value.style.display = "";
  value.parentElement.style.visibility = "hidden";
  assert.throws(lookup, /has no displayed value/u);
  value.parentElement.style.visibility = "";
  assert.equal(lookup(), 1);
  dom.window.close();
});

test("battery cycle subtitle matches the same record before charge, after charge and reload", () => {
  if (typeof browserCheck.assertBatteryCycleSubtitle !== "function") return;
  const snapshot = (count, path = "/batteries/42") => ({
    path,
    subtitles: [`Battery pack · 3 cells · ${count} recorded charge ${count === 1 ? "entry" : "entries"}`],
  });
  const check = browserCheck.assertBatteryCycleSubtitle;
  check(snapshot(0), 42, 0);
  check(snapshot(1), 42, 1);
  check(snapshot(2), 42, 2);
  assert.throws(
    () => check({ path: "/batteries/42", subtitles: ["Battery pack · 3 cells · 1 recorded cycles"] }, 42, 1),
    /invalid displayed subtitle/u,
  );
  check(snapshot(1), 42, 1);
  assert.throws(
    () => check(snapshot(0), 42, 1),
    /displayed 0 charge entries, expected 1/u,
  );
  assert.throws(
    () => check(snapshot(1, "/batteries/43"), 42, 1),
    /unexpected detail route/u,
  );
  assert.throws(
    () => check({ path: "/batteries/42", subtitles: [] }, 42, 1),
    /expected one displayed subtitle/u,
  );
  assert.throws(
    () => check({ path: "/batteries/42", subtitles: ["invalid"] }, 42, 1),
    /invalid displayed subtitle/u,
  );
  assert.throws(
    () =>
      check(
        {
          path: "/batteries/42",
          subtitles: [snapshot(1).subtitles[0], snapshot(1).subtitles[0]],
        },
        42,
        1,
      ),
    /found 2/u,
  );
});

test("capture inventory is deterministic and role-specific Airfields views stay separate", async () => {
  const expected = [
    "admin-users-access-desktop",
    "admin-manager-assignments-desktop",
    "admin-airfields-register-desktop",
    "admin-airfield-record-desktop",
    "admin-data-transfer-desktop",
    "admin-flight-import-desktop",
    "admin-pilot-profile-edit-form",
    "admin-pilot-profile-record",
    "admin-model-create-form",
    "admin-model-edit-form",
    "admin-model-record",
    "admin-battery-create-form",
    "admin-battery-charge-form",
    "admin-battery-record",
    "admin-flight-create-form",
    "admin-flight-correction-form",
    "admin-flight-record",
    "admin-maintenance-form",
    "admin-comment-form",
    "admin-maintenance-record",
    "admin-airfield-create-form",
    "admin-airfield-edit-form",
    "admin-account-role-form",
    "admin-manager-assignment-form",
    "admin-json-merge-preview",
    "admin-json-replace-preview",
    "pilot-profile-record-desktop",
    "pilot-profile-edit-form",
    "pilot-model-register-desktop",
    "pilot-model-create-form",
    "pilot-model-edit-form",
    "pilot-model-record-desktop",
    "pilot-flights-register-desktop",
    "pilot-flight-create-form",
    "pilot-flight-correction-form",
    "pilot-flight-record-desktop",
    "pilot-flight-export-controls",
    "pilot-flight-import-desktop",
    "pilot-batteries-register-desktop",
    "pilot-battery-create-form",
    "pilot-battery-charge-form",
    "pilot-battery-record-desktop",
    "pilot-maintenance-form",
    "pilot-comment-form",
    "pilot-maintenance-note-form",
    "pilot-maintenance-record-desktop",
    "pilot-airfields-register-desktop",
    "viewer-pilots-register-desktop",
    "viewer-pilot-record-desktop",
    "viewer-model-register-desktop",
    "viewer-model-record-desktop",
    "viewer-airfields-register-desktop",
    "viewer-airfield-record-desktop",
    "viewer-flights-register-desktop",
    "viewer-flight-record-desktop",
    "viewer-flight-export-controls",
    "viewer-comment-form",
    "viewer-comment-record",
    "viewer-batteries-register-desktop",
    "viewer-battery-record-desktop",
  ];
  assert.deepEqual(GUIDE_CAPTURES, expected);
  assert.equal(
    CAPTURE_INVENTORY.length,
    new Set(CAPTURE_INVENTORY.map((capture) => capture.name)).size,
  );
  assert.equal(new Set(GUIDE_CAPTURES).size, GUIDE_CAPTURES.length);
  assert.deepEqual(GUIDE_CAPTURE_MAP, {
    admin: [
      "admin-users-access-desktop",
      "admin-manager-assignments-desktop",
      "admin-airfields-register-desktop",
      "admin-airfield-record-desktop",
      "admin-data-transfer-desktop",
      "admin-flight-import-desktop",
      "admin-pilot-profile-edit-form",
      "admin-pilot-profile-record",
      "admin-model-create-form",
      "admin-model-edit-form",
      "admin-model-record",
      "admin-battery-create-form",
      "admin-battery-charge-form",
      "admin-battery-record",
      "admin-flight-create-form",
      "admin-flight-correction-form",
      "admin-flight-record",
      "admin-maintenance-form",
      "admin-comment-form",
      "admin-maintenance-record",
      "admin-airfield-create-form",
      "admin-airfield-edit-form",
      "admin-account-role-form",
      "admin-manager-assignment-form",
      "admin-json-merge-preview",
      "admin-json-replace-preview",
    ],
    pilot: [
      "pilot-profile-record-desktop",
      "pilot-profile-edit-form",
      "pilot-model-register-desktop",
      "pilot-model-create-form",
      "pilot-model-edit-form",
      "pilot-model-record-desktop",
      "pilot-flights-register-desktop",
      "pilot-flight-create-form",
      "pilot-flight-correction-form",
      "pilot-flight-record-desktop",
      "pilot-flight-export-controls",
      "pilot-flight-import-desktop",
      "pilot-batteries-register-desktop",
      "pilot-battery-create-form",
      "pilot-battery-charge-form",
      "pilot-battery-record-desktop",
      "pilot-maintenance-form",
      "pilot-comment-form",
      "pilot-maintenance-note-form",
      "pilot-maintenance-record-desktop",
      "pilot-airfields-register-desktop",
    ],
    viewer: [
      "viewer-pilots-register-desktop",
      "viewer-pilot-record-desktop",
      "viewer-model-register-desktop",
      "viewer-model-record-desktop",
      "viewer-airfields-register-desktop",
      "viewer-airfield-record-desktop",
      "viewer-flights-register-desktop",
      "viewer-flight-record-desktop",
      "viewer-flight-export-controls",
      "viewer-comment-form",
      "viewer-comment-record",
      "viewer-batteries-register-desktop",
      "viewer-battery-record-desktop",
    ],
  });
  assert.deepEqual(
    CAPTURE_INVENTORY.filter(
      (capture) =>
        capture.route === "/airfields" &&
        capture.guides.includes("pilot") &&
        capture.guides.includes("viewer"),
    ),
    [],
  );
  const adminAirfields = CAPTURE_INVENTORY.find(
    (capture) => capture.name === "admin-airfields-register-desktop",
  );
  const pilotAirfields = CAPTURE_INVENTORY.find(
    (capture) => capture.name === "pilot-airfields-register-desktop",
  );
  const viewerAirfields = CAPTURE_INVENTORY.find(
    (capture) => capture.name === "viewer-airfields-register-desktop",
  );
  assert.deepEqual(
    {
      role: adminAirfields.role,
      scenario: adminAirfields.scenario,
      target: adminAirfields.target,
      guides: adminAirfields.guides,
    },
    {
      role: "ADMIN",
      scenario: "shared airfield create",
      target: ".table-shell",
      guides: ["admin"],
    },
  );
  assert.notEqual(adminAirfields.name, viewerAirfields.name);
  assert.deepEqual(
    {
      role: pilotAirfields.role,
      scenario: pilotAirfields.scenario,
      route: pilotAirfields.route,
      target: pilotAirfields.target,
      guides: pilotAirfields.guides,
    },
    {
      role: "PILOT",
      scenario: "airfield register with create control",
      route: "/airfields",
      target: ".table-shell",
      guides: ["pilot"],
    },
  );
  assert.deepEqual(
    {
      role: viewerAirfields.role,
      scenario: viewerAirfields.scenario,
      route: viewerAirfields.route,
      target: viewerAirfields.target,
      guides: viewerAirfields.guides,
    },
    {
      role: "VIEWER",
      scenario: "shared read-only airfields register",
      route: "/airfields",
      target: ".table-shell",
      guides: ["viewer"],
    },
  );
  assert.ok(
    CAPTURE_INVENTORY.some(
      (capture) =>
        capture.name === "pilot-model-record-desktop" &&
        capture.scenario === "model edit and status" &&
        capture.role === "PILOT",
    ),
  );
  assert.ok(
    CAPTURE_INVENTORY.some(
      (capture) =>
        capture.name === "viewer-model-record-desktop" &&
        capture.scenario === "permitted model record" &&
        capture.role === "VIEWER",
    ),
  );
  assert.deepEqual(
    [...new Set(Object.values(GUIDE_CAPTURE_MAP).flat())].sort(),
    [...GUIDE_CAPTURES].sort(),
  );
  const fullApplicationCaptureNames = [...FULL_APPLICATION_CAPTURE_NAMES];
  assert.deepEqual(
    CAPTURE_INVENTORY.filter((capture) => capture.scope === "application").map(
      (capture) => capture.name,
    ),
    fullApplicationCaptureNames,
  );
  assert.ok(
    CAPTURE_INVENTORY.filter(
      (capture) => capture.scope === "application",
    ).every((capture) => !capture.crop),
  );
  assert.ok(
    CAPTURE_INVENTORY.filter(
      (capture) => capture.scope !== "application",
    ).every((capture) => ["row", "safe", "workspace"].includes(capture.scope)),
  );
  assert.deepEqual(
    CAPTURE_INVENTORY.filter((capture) => capture.scope === "row").map(
      (capture) => capture.name,
    ),
    [
      "admin-flight-correction-form",
      "admin-account-role-form",
      "admin-manager-assignment-form",
      "viewer-comment-record",
    ],
  );
  assert.ok(
    [
      "admin-model-create-form",
      "admin-flight-create-form",
      "pilot-model-create-form",
      "pilot-battery-create-form",
      "pilot-flight-create-form",
    ].every(
      (name) =>
        CAPTURE_INVENTORY.find((capture) => capture.name === name).viewportClip,
    ),
  );
  assert.ok(
    [
      "admin-model-create-form",
      "admin-flight-create-form",
      "pilot-model-create-form",
      "pilot-flight-create-form",
    ].every(
      (name) =>
        CAPTURE_INVENTORY.find((capture) => capture.name === name)
          .scrollablePanelCapture,
    ),
  );
  assert.deepEqual(
    CAPTURE_INVENTORY.filter((capture) => capture.scope === "safe").map(
      (capture) => ({
        name: capture.name,
        crop: capture.crop,
      }),
    ),
    [
      { name: "admin-data-transfer-desktop", crop: [".backup-warning"] },
      {
        name: "admin-model-record",
        crop: [".model-header-meta", ".detail-grid"],
      },
      {
        name: "admin-battery-record",
        crop: [".battery-header-meta", ".detail-grid", ".battery-detail-health", ".charge-list"],
      },
      { name: "admin-flight-record", crop: [".detail-grid"] },
      { name: "admin-comment-form", crop: [".comment-form"] },
      {
        name: "admin-maintenance-record",
        crop: [
          ".detail-heading",
          ".maintenance-list .maintenance-row",
          ".detail-lower-grid > section:first-child .activity-copy span",
        ],
      },
      { name: "pilot-battery-charge-form", crop: [".charge-panel"] },
      {
        name: "pilot-battery-record-desktop",
        crop: [".detail-heading", ".detail-grid", ".battery-detail-health", ".charge-list"],
      },
      {
        name: "pilot-maintenance-form",
        crop: [".detail-heading", ".maintenance-form"],
      },
      { name: "pilot-comment-form", crop: [".comment-form"] },
      {
        name: "pilot-maintenance-record-desktop",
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
            selector:
              ".detail-lower-grid > section:first-child .activity-copy span",
            pad: 6,
            scale: 2,
          },
        ],
      },
      { name: "viewer-comment-form", crop: [".comment-form"] },
      {
        name: "viewer-battery-record-desktop",
        crop: [".detail-heading", ".detail-grid", ".battery-detail-health", ".charge-list"],
      },
    ],
  );
  assert.ok(
    CAPTURE_INVENTORY.every(
      (capture) => capture.route && capture.scenario && capture.target,
    ),
  );

  const temporaryDir = await mkdtemp(
    path.join(os.tmpdir(), "flightlog-guide-captures-"),
  );
  try {
    for (const name of GUIDE_CAPTURES)
      await writeFile(
        path.join(temporaryDir, `${name}.png`),
        Buffer.concat([PNG_SIGNATURE, Buffer.from([0])]),
      );
    await validateCaptures(temporaryDir);
    await rm(path.join(temporaryDir, `${GUIDE_CAPTURES.at(-1)}.png`));
    await assert.rejects(
      validateCaptures(temporaryDir),
      /complete expected screenshot set/u,
    );
    await writeFile(
      path.join(temporaryDir, `${GUIDE_CAPTURES.at(-1)}.png`),
      Buffer.concat([PNG_SIGNATURE, Buffer.from([0])]),
    );
    await writeFile(
      path.join(temporaryDir, "unexpected.png"),
      Buffer.concat([PNG_SIGNATURE, Buffer.from([0])]),
    );
    await assert.rejects(
      validateCaptures(temporaryDir),
      /complete expected screenshot set/u,
    );
  } finally {
    await rm(temporaryDir, { recursive: true, force: true });
  }
});

test("ADMIN fixed-dialog and PILOT/VIEWER discontiguous-region captures keep deterministic field, highlight-clearance, and ordering guarantees", async () => {
  const browserRunner = await readFile(
    new URL("./browser-check.mjs", import.meta.url),
    "utf8",
  );

  function extractPrepareModalCaptureSelectors(name) {
    // Non-greedy up to the first "] possibly-followed-by-)" keeps this
    // correct even though one selector (the submit button) has its own
    // square brackets (button[type="submit"]) nested inside the array.
    // String.raw keeps each backslash literal through to RegExp (a plain
    // template literal would otherwise drop "\(" to "(" before RegExp
    // ever saw it, since "(" is not a recognized string escape).
    const match = browserRunner.match(
      new RegExp(
        String.raw`prepareModalCapture\(cdp, signal, ${name}, \[([\s\S]+?)\]\s*\)`,
        "u",
      ),
    );
    assert.ok(
      match,
      `prepareModalCapture(cdp, signal, ${name}, [...]) was not found in browser-check.mjs.`,
    );
    return [...match[1].matchAll(/"([^"]*)"|'([^']*)'/gu)].map(
      (entry) => entry[1] ?? entry[2],
    );
  }

  // admin-model-create-form and admin-flight-create-form moved onto the same
  // scrollablePanelCapture + prepareModalCapture pattern PILOT's own create
  // forms already use, so their dialogs reset scroll, compose their full
  // content, and assert every promised field (including an enabled submit
  // control) is actually visible before the capture is spent.
  assert.deepEqual(extractPrepareModalCaptureSelectors('"admin-model-create-form"'), [
    "#model-pilot",
    "#model-name",
    "#model-type",
    "#model-status",
    'form.modal-body button[type="submit"]',
  ]);
  assert.deepEqual(extractPrepareModalCaptureSelectors('"admin-flight-create-form"'), [
    "#flight-pilot",
    "#flight-model",
    "#flight-airfield",
    "#flight-takeoff-landing-count",
    "#flight-event",
    'form.modal-body button[type="submit"]',
  ]);
  assert.match(
    browserRunner,
    /name === "pilot-model-create-form" \|\| name === "admin-model-create-form"\s*\?\s*"Save model"/u,
  );
  assert.match(
    browserRunner,
    /name === "pilot-flight-create-form" \|\|\s*name === "admin-flight-create-form"\s*\?\s*"Save flight"/u,
  );
  assert.match(
    browserRunner,
    /disabled: Boolean\(element\?\.disabled\)/u,
    "prepareModalCapture must record each field's disabled state.",
  );
  assert.match(
    browserRunner,
    /!disabled &&\s*label\.includes\(expectedSubmit\)/u,
    "prepareModalCapture must require the submit control to be enabled, not only visible.",
  );
  for (const [prepareCall, captureCall] of [
    [
      'prepareModalCapture(cdp, signal, "admin-model-create-form"',
      'captureAdminSetup("admin-model-create-form", modelName)',
    ],
    [
      'prepareModalCapture(cdp, signal, "admin-flight-create-form"',
      'capture("admin-flight-create-form", setup.adminFlightEvent)',
    ],
  ]) {
    const prepareIndex = browserRunner.indexOf(prepareCall);
    const captureIndex = browserRunner.indexOf(captureCall);
    assert.ok(prepareIndex >= 0, `${prepareCall} was not found.`);
    assert.ok(captureIndex >= 0, `${captureCall} was not found.`);
    assert.ok(
      prepareIndex < captureIndex,
      `${prepareCall} must run before ${captureCall} so the capture is only taken once options and requests are ready.`,
    );
  }

  // captureDocumentRegions and its probe both accept a bare selector string
  // (unchanged pad:0/scale:1 behavior) or a { selector, pad, scale } object
  // (a larger, higher-resolution tile); either shape must normalize to a
  // plain selector before being embedded into the probe's own DOM query.
  assert.match(
    browserRunner,
    /const cropSelectors = \(metadata\.crop \?\? \[\]\)\.map\(\(entry\) =>\s*typeof entry === "string" \? entry : entry\.selector,/u,
  );
  assert.match(
    browserRunner,
    /const entry =\s*typeof rawEntry === "string" \? \{ selector: rawEntry \} : rawEntry;/u,
  );
  assert.match(
    browserRunner,
    /const collectRoots = pad > 0 \? \[document\.body\] : \[element\];/u,
    "A padded document-region crop must widen its privacy scan past the single cropped element (Dev-T23 whole-written-region coverage).",
  );

  // pilot-maintenance-record-desktop pads and scales its note/comment tiles
  // so the capture's dashed border clears the glyphs instead of crossing
  // them. The border sits ~3.5 canvas-pixels inside each tile's own edge (a
  // 3px stroke centered 2px in); in page pixels (/scale) that leaves
  // pad - 3.5/scale of clearance, a constant independent of any measured
  // element position. Require every padded crop entry, for every capture,
  // to clear that margin with a safety margin (pad * scale >= 8).
  for (const capture of CAPTURE_INVENTORY) {
    for (const entry of capture.crop ?? []) {
      if (typeof entry === "string") continue;
      assert.ok(
        entry.pad > 0 && entry.scale > 0 && entry.pad * entry.scale >= 8,
        `${capture.name} crop entry ${entry.selector} must pad and scale enough (pad * scale >= 8) to keep its highlight border clear of the padded text.`,
      );
    }
  }
  assert.deepEqual(
    CAPTURE_INVENTORY.find(
      (capture) => capture.name === "pilot-maintenance-record-desktop",
    ).crop.filter((entry) => typeof entry !== "string"),
    [
      {
        selector:
          ".maintenance-list .entry-activity .entry-event:first-child span",
        pad: 6,
        scale: 2,
      },
      {
        selector:
          ".detail-lower-grid > section:first-child .activity-copy span",
        pad: 6,
        scale: 2,
      },
    ],
  );
  const maintenancePrepareIndex = browserRunner.indexOf(
    "const maintenanceNoteSelector =",
  );
  const maintenanceCaptureIndex = browserRunner.indexOf(
    'capture("pilot-maintenance-record-desktop", setup.guideModelName)',
  );
  assert.ok(maintenancePrepareIndex >= 0 && maintenanceCaptureIndex >= 0);
  assert.ok(
    maintenancePrepareIndex < maintenanceCaptureIndex,
    "The PILOT maintenance date/note/comment readiness check must run before its capture.",
  );

  // pilot-maintenance-form composes the model detail heading (its model-name
  // task identity) with the real maintenance form (the synthetic service date
  // and Record maintenance control) as a discontiguous safe-scope capture.
  // This metadata assertion must fail the pre-fix workspace-scope definition.
  const pilotMaintenanceForm = CAPTURE_INVENTORY.find(
    (capture) => capture.name === "pilot-maintenance-form",
  );
  assert.ok(
    pilotMaintenanceForm,
    "pilot-maintenance-form must remain in the capture inventory.",
  );
  assert.deepEqual(
    {
      scope: pilotMaintenanceForm.scope,
      target: pilotMaintenanceForm.target,
      crop: pilotMaintenanceForm.crop,
      documentRegionCapture: pilotMaintenanceForm.documentRegionCapture,
      role: pilotMaintenanceForm.role,
      route: pilotMaintenanceForm.route,
      scenario: pilotMaintenanceForm.scenario,
      guides: pilotMaintenanceForm.guides,
    },
    {
      scope: "safe",
      target: ".maintenance-form",
      crop: [".detail-heading", ".maintenance-form"],
      documentRegionCapture: true,
      role: "PILOT",
      route: "/models/:id",
      scenario: "maintenance creation form",
      guides: ["pilot"],
    },
    "pilot-maintenance-form must compose the detail heading and maintenance form under safe privacy scope.",
  );
  // viewer-battery-record-desktop composes its heading, detail grid, health
  // charts, and charge list as discontiguous safe-scope tiles so each tile fits
  // the viewport. This metadata assertion must fail against the pre-fix
  // four-element crop union definition.
  const viewerBatteryRecord = CAPTURE_INVENTORY.find(
    (capture) => capture.name === "viewer-battery-record-desktop",
  );
  assert.ok(
    viewerBatteryRecord,
    "viewer-battery-record-desktop must remain in the capture inventory.",
  );
  assert.deepEqual(
    {
      scope: viewerBatteryRecord.scope,
      target: viewerBatteryRecord.target,
      crop: viewerBatteryRecord.crop,
      documentRegionCapture: viewerBatteryRecord.documentRegionCapture,
      role: viewerBatteryRecord.role,
      route: viewerBatteryRecord.route,
      scenario: viewerBatteryRecord.scenario,
      guides: viewerBatteryRecord.guides,
    },
    {
      scope: "safe",
      target: ".charge-list",
      crop: [".detail-heading", ".detail-grid", ".battery-detail-health", ".charge-list"],
      documentRegionCapture: true,
      role: "VIEWER",
      route: "/batteries/:id",
      scenario: "permitted charged battery record",
      guides: ["viewer"],
    },
    "viewer-battery-record-desktop must compose its task regions as discontiguous safe-scope tiles.",
  );
  // pilot-battery-record-desktop composes the same heading, detail grid,
  // health charts, and charge list as discontiguous safe-scope tiles so each
  // tile fits the viewport. This metadata assertion must fail against the
  // pre-fix four-element crop union definition.
  const pilotBatteryRecord = CAPTURE_INVENTORY.find(
    (capture) => capture.name === "pilot-battery-record-desktop",
  );
  assert.ok(
    pilotBatteryRecord,
    "pilot-battery-record-desktop must remain in the capture inventory.",
  );
  assert.deepEqual(
    {
      scope: pilotBatteryRecord.scope,
      target: pilotBatteryRecord.target,
      crop: pilotBatteryRecord.crop,
      documentRegionCapture: pilotBatteryRecord.documentRegionCapture,
      role: pilotBatteryRecord.role,
      route: pilotBatteryRecord.route,
      scenario: pilotBatteryRecord.scenario,
      guides: pilotBatteryRecord.guides,
    },
    {
      scope: "safe",
      target: ".charge-list",
      crop: [".detail-heading", ".detail-grid", ".battery-detail-health", ".charge-list"],
      documentRegionCapture: true,
      role: "PILOT",
      route: "/batteries/:id",
      scenario: "battery charge and retirement",
      guides: ["pilot"],
    },
    "pilot-battery-record-desktop must compose its task regions as discontiguous safe-scope tiles.",
  );
  const pilotMaintenanceCaptureCall =
    'capture("pilot-maintenance-form", setup.guideModelName)';
  const pilotCommentAssignment =
    'setup.pilotComment = "Synthetic PILOT guide comment"';
  const maintenanceSubmitCall = 'clickText(cdp, "Record maintenance")';
  const pilotMaintenanceCaptureIndex = browserRunner.indexOf(
    pilotMaintenanceCaptureCall,
  );
  const maintenanceSubmitIndex = browserRunner.indexOf(maintenanceSubmitCall);
  const pilotCommentAssignmentIndex = browserRunner.indexOf(
    pilotCommentAssignment,
  );
  const viewerCommentCheck = browserRunner.match(
    /assertBodyIncludes\(\s*cdp,\s*setup\.pilotComment,\s*"pilot-authored synthetic model comment",?\s*\)/u,
  );
  const viewerCommentCheckIndex = viewerCommentCheck?.index ?? -1;
  assert.ok(
    pilotMaintenanceCaptureIndex >= 0 &&
      maintenanceSubmitIndex >= 0 &&
      pilotCommentAssignmentIndex >= 0 &&
      viewerCommentCheckIndex >= 0,
    "The PILOT maintenance capture, maintenance submit, PILOT comment creation, and VIEWER synthetic comment check must stay present.",
  );
  assert.ok(
    pilotMaintenanceCaptureIndex < maintenanceSubmitIndex &&
      maintenanceSubmitIndex < pilotCommentAssignmentIndex &&
      pilotCommentAssignmentIndex < viewerCommentCheckIndex,
    "The PILOT maintenance capture must precede maintenance submission and PILOT synthetic comment creation, which must precede the VIEWER synthetic comment check.",
  );
  const pilotOrderingBoundary = browserRunner.slice(
    pilotMaintenanceCaptureIndex,
    viewerCommentCheckIndex + viewerCommentCheck[0].length,
  );
  assert.ok(
    pilotOrderingBoundary.startsWith(pilotMaintenanceCaptureCall) &&
      pilotOrderingBoundary.includes(maintenanceSubmitCall) &&
      pilotOrderingBoundary.includes(pilotCommentAssignment) &&
      pilotOrderingBoundary.endsWith(viewerCommentCheck[0]),
    "The extracted source boundary must extend from the PILOT maintenance capture through the complete VIEWER synthetic comment assertion.",
  );

  // viewer-comment-record now targets the whole activity row so the capture
  // shows the complete comment (marker, author, text, and timestamp), not
  // only the text span.
  assert.equal(
    CAPTURE_INVENTORY.find((capture) => capture.name === "viewer-comment-record")
      .target,
    ".detail-lower-grid > section:first-child .activity-item",
  );
  const viewerCommentPrepareIndex = browserRunner.indexOf(
    "const viewerCommentRowReadiness = await browserEvaluate(",
  );
  const viewerCommentCaptureIndex = browserRunner.indexOf(
    'capture("viewer-comment-record", setup.viewerComment)',
  );
  assert.ok(
    viewerCommentPrepareIndex >= 0 && viewerCommentCaptureIndex >= 0,
  );
  assert.ok(
    viewerCommentPrepareIndex < viewerCommentCaptureIndex,
    "The VIEWER comment row author/text/time readiness check must run before its capture.",
  );
  assert.match(
    browserRunner,
    /author: item\.querySelector\("strong"\)\?\.innerText\.trim\(\) \?\? null,/u,
  );
  assert.match(
    browserRunner,
    /time: item\.querySelector\("time"\)\?\.innerText\.trim\(\) \?\? null,/u,
  );

  const contentDir = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../docs/user-guide-content",
  );
  const viewerSource = await readFile(
    path.join(contentDir, "viewer.md"),
    "utf8",
  );
  const [, viewerCommentRecordAlt] =
    viewerSource.match(/\{\{capture:viewer-comment-record\|([^}]+)\}\}/u) ??
    [];
  assert.ok(viewerCommentRecordAlt, "viewer-comment-record must still be referenced.");
  assert.match(viewerCommentRecordAlt, /author/iu);
  assert.match(viewerCommentRecordAlt, /time|timestamp/iu);
  assert.match(viewerCommentRecordAlt, /text|comment|note/iu);
});

test("equivalent views share one less-privileged capture through mapping and rendering", async () => {
  const name = "viewer-equivalent-synthetic-register";
  const sharedCapture = {
    name,
    role: "VIEWER",
    route: "/synthetic-equivalent",
    scenario: "equivalent read-only view",
    scope: "workspace",
    target: ".table-shell",
    guides: ["pilot", "viewer"],
  };
  const inventory = [...CAPTURE_INVENTORY, sharedCapture];
  const mapping = createGuideCaptureMap(inventory);
  assert.equal(inventory.filter((capture) => capture.name === name).length, 1);
  assert.equal(sharedCapture.role, "VIEWER");
  assert.deepEqual(sharedCapture.guides, ["pilot", "viewer"]);
  assert.equal(mapping.pilot.filter((capture) => capture === name).length, 1);
  assert.equal(mapping.viewer.filter((capture) => capture === name).length, 1);
  assert.equal(mapping.admin.includes(name), false);

  const contentDir = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../docs/user-guide-content",
  );
  const sources = Object.fromEntries(
    await Promise.all(
      ["admin", "pilot", "viewer"].map(async (role) => [
        role,
        await readFile(path.join(contentDir, `${role}.md`), "utf8"),
      ]),
    ),
  );
  const token = `{{capture:${name}|VIEWER equivalent read-only workspace shared by both guides.}}`;
  sources.pilot += `\n${token}\n`;
  sources.viewer += `\n${token}\n`;
  const originalMapping = Object.fromEntries(
    Object.entries(GUIDE_CAPTURE_MAP).map(([role, captures]) => [
      role,
      [...captures],
    ]),
  );
  try {
    for (const role of ["admin", "pilot", "viewer"]) {
      GUIDE_CAPTURE_MAP[role].splice(
        0,
        GUIDE_CAPTURE_MAP[role].length,
        ...mapping[role],
      );
    }
    GUIDE_CAPTURES.push(name);
    const rendered = renderRoleGuides(sources);
    const reference = `](${name}.png)`;
    const occurrences = (markdown, target) => markdown.split(target).length - 1;
    assert.equal(GUIDE_CAPTURES.filter((capture) => capture === name).length, 1);
    assert.equal(occurrences(rendered.get("pilot.md"), reference), 1);
    assert.equal(occurrences(rendered.get("viewer.md"), reference), 1);
    assert.equal(occurrences(rendered.get("admin.md"), reference), 0);
    assert.equal(
      occurrences(
        rendered.get("pilot.md"),
        "](pilot-airfields-register-desktop.png)",
      ),
      1,
    );
    assert.equal(
      occurrences(
        rendered.get("viewer.md"),
        "](viewer-airfields-register-desktop.png)",
      ),
      1,
    );
    assert.equal(
      occurrences(
        rendered.get("pilot.md"),
        "](viewer-airfields-register-desktop.png)",
      ),
      0,
    );
    assert.equal(
      occurrences(
        rendered.get("viewer.md"),
        "](pilot-airfields-register-desktop.png)",
      ),
      0,
    );
    assert.throws(
      () =>
        renderRoleGuides({
          ...sources,
          viewer: sources.viewer.replace(token, ""),
        }),
      /complete screenshot mapping/u,
    );
    assert.throws(
      () => renderRoleGuides({ ...sources, admin: `${sources.admin}\n${token}` }),
      /unavailable screenshot/u,
    );
  } finally {
    for (const role of ["admin", "pilot", "viewer"]) {
      GUIDE_CAPTURE_MAP[role].splice(
        0,
        GUIDE_CAPTURE_MAP[role].length,
        ...originalMapping[role],
      );
    }
    const addedCapture = GUIDE_CAPTURES.indexOf(name);
    if (addedCapture !== -1) GUIDE_CAPTURES.splice(addedCapture, 1);
  }
});

test("authored guides resolve every mapped image and give shared and separate captures useful alternative text", async () => {
  const contentDir = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../docs/user-guide-content",
  );
  const sources = {};
  for (const role of ["admin", "pilot", "viewer"]) {
    sources[role] = await readFile(path.join(contentDir, `${role}.md`), "utf8");
  }
  const rendered = renderRoleGuides(sources);
  const namesByGuide = Object.fromEntries(
    [...rendered].map(([fileName, markdown]) => [
      fileName.slice(0, -3),
      [...markdown.matchAll(/!\[([^\]]+)\]\(([a-z0-9-]+)\.png\)/gu)].map(
        (match) => ({
          alt: match[1],
          name: match[2],
        }),
      ),
    ]),
  );
  for (const [role, images] of Object.entries(namesByGuide)) {
    assert.deepEqual(
      images.map((image) => image.name).sort(),
      [...GUIDE_CAPTURE_MAP[role]].sort(),
    );
    assert.ok(images.every(({ alt }) => alt.trim().length >= 20));
  }
  const pilotAirfieldsImage = namesByGuide.pilot.find(
    (image) => image.name === "pilot-airfields-register-desktop",
  );
  const viewerAirfieldsImage = namesByGuide.viewer.find(
    (image) => image.name === "viewer-airfields-register-desktop",
  );
  assert.ok(pilotAirfieldsImage);
  assert.match(pilotAirfieldsImage.alt, /PILOT.*enabled Add Airfield control/iu);
  assert.ok(viewerAirfieldsImage);
  assert.match(viewerAirfieldsImage.alt, /VIEWER.*read-only/iu);
  assert.doesNotMatch(
    sources.pilot,
    /\{\{capture:viewer-airfields-register-desktop\|/u,
  );
  assert.doesNotMatch(
    sources.viewer,
    /\{\{capture:pilot-airfields-register-desktop\|/u,
  );
  for (const role of ["admin", "pilot", "viewer"]) {
    for (const image of namesByGuide[role]) {
      assert.ok(
        image.alt.includes("workspace") ||
          image.alt.includes("row") ||
          image.alt.includes("record context") ||
          image.alt.includes("profile context") ||
          image.alt.includes("viewport") ||
          image.alt.includes("form"),
        `${role} ${image.name} needs useful context in its alt text.`,
      );
    }
  }
  const browserRunner = await readFile(
    new URL("./browser-check.mjs", import.meta.url),
    "utf8",
  );
  for (const name of GUIDE_CAPTURES) {
    assert.ok(
      browserRunner.includes(`'${name}'`) ||
        browserRunner.includes(`"${name}"`),
      `The real-browser runner must capture ${name}.`,
    );
  }
  const adminOnlyCaptures = [
    "admin-pilot-profile-edit-form",
    "admin-pilot-profile-record",
    "admin-model-create-form",
    "admin-model-edit-form",
    "admin-model-record",
    "admin-battery-create-form",
    "admin-battery-charge-form",
    "admin-battery-record",
    "admin-flight-create-form",
    "admin-flight-correction-form",
    "admin-flight-record",
    "admin-maintenance-form",
    "admin-comment-form",
    "admin-maintenance-record",
    "admin-airfield-create-form",
    "admin-airfield-edit-form",
    "admin-account-role-form",
    "admin-manager-assignment-form",
    "admin-json-merge-preview",
    "admin-json-replace-preview",
  ];
  for (const name of adminOnlyCaptures) {
    const matches = CAPTURE_INVENTORY.filter(
      (capture) => capture.name === name,
    );
    assert.equal(
      matches.length,
      1,
      `${name} must appear exactly once in the deterministic inventory.`,
    );
    assert.deepEqual(
      { role: matches[0].role, guides: matches[0].guides },
      { role: "ADMIN", guides: ["admin"] },
      `${name} must belong only to the ADMIN guide.`,
    );
    const references = [
      ...sources.admin.matchAll(
        new RegExp(`\\{\\{capture:${name}\\|([^}]+)\\}\\}`, "gu"),
      ),
    ];
    assert.equal(
      references.length,
      1,
      `${name} must be referenced exactly once by the ADMIN guide.`,
    );
    assert.ok(
      references[0][1].trim().length >= 20,
      `${name} needs useful alternative text.`,
    );
    assert.equal(
      [...sources.pilot.matchAll(new RegExp(`\\{\\{capture:${name}\\|`, "gu"))]
        .length,
      0,
      `${name} must not be substituted by a PILOT management capture.`,
    );
  }
  assert.match(browserRunner, /capture\(item\.list, item\.identity\)/u);
  assert.match(browserRunner, /capture\(item\.detail, item\.identity\)/u);
  assert.match(
    browserRunner,
    /namedControl: \{\s*name: "Add Airfield",\s*expectedCount: 1,\s*viewportExpectedCount: 1,\s*label: "PILOT airfield create control"/u,
  );
  assert.match(
    browserRunner,
    /namedControl: \{\s*name: "Add Airfield",\s*expectedCount: 0,\s*viewportExpectedCount: 0,\s*label: "VIEWER airfield create control"/u,
  );
});

test("every retained and new guide capture keeps its independently specified role, route, task and guide mapping", async () => {
  const contentDir = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../docs/user-guide-content",
  );
  const sources = Object.fromEntries(
    await Promise.all(
      ["admin", "pilot", "viewer"].map(async (role) => [
        role,
        await readFile(path.join(contentDir, `${role}.md`), "utf8"),
      ]),
    ),
  );
  const expected = `admin-users-access-desktop|ADMIN|/users|account roles|admin
admin-manager-assignments-desktop|ADMIN|/users|manager assignments|admin
admin-airfields-register-desktop|ADMIN|/airfields|shared airfield create|admin
admin-airfield-record-desktop|ADMIN|/airfields/:id|shared airfield edit|admin
admin-data-transfer-desktop|ADMIN|/data-transfer|sensitive complete JSON backup|admin
admin-flight-import-desktop|ADMIN|/data-transfer|scoped replacement preview|admin
admin-pilot-profile-edit-form|ADMIN|/pilots/:id|pilot profile edit form|admin
admin-pilot-profile-record|ADMIN|/pilots/:id|saved pilot profile|admin
admin-model-create-form|ADMIN|/models|model creation form|admin
admin-model-edit-form|ADMIN|/models/:id|model edit form|admin
admin-model-record|ADMIN|/models/:id|saved model and status|admin
admin-battery-create-form|ADMIN|/batteries|battery creation form|admin
admin-battery-charge-form|ADMIN|/batteries/:id|battery charge form|admin
admin-battery-record|ADMIN|/batteries/:id|saved battery charge and retirement|admin
admin-flight-create-form|ADMIN|/flights|flight creation form|admin
admin-flight-correction-form|ADMIN|/flights/:id|flight correction form|admin
admin-flight-record|ADMIN|/flights/:id|saved flight correction|admin
admin-maintenance-form|ADMIN|/models/:id|maintenance creation form|admin
admin-comment-form|ADMIN|/models/:id|model comment form|admin
admin-maintenance-record|ADMIN|/models/:id|saved maintenance and comment|admin
admin-airfield-create-form|ADMIN|/airfields|airfield creation form|admin
admin-airfield-edit-form|ADMIN|/airfields/:id|airfield edit form|admin
admin-account-role-form|ADMIN|/users|account role change form|admin
admin-manager-assignment-form|ADMIN|/users|pilot manager assignment form|admin
admin-json-merge-preview|ADMIN|/data-transfer|JSON merge preview|admin
admin-json-replace-preview|ADMIN|/data-transfer|JSON replace preview|admin
pilot-profile-record-desktop|PILOT|/pilots/:id|managed profile edit|pilot
pilot-profile-edit-form|PILOT|/pilots/:id|managed profile edit form|pilot
pilot-model-register-desktop|PILOT|/models|model create|pilot
pilot-model-create-form|PILOT|/models|model creation form|pilot
pilot-model-edit-form|PILOT|/models/:id|model edit form|pilot
pilot-model-record-desktop|PILOT|/models/:id|model edit and status|pilot
pilot-flights-register-desktop|PILOT|/flights|flight record|pilot
pilot-flight-create-form|PILOT|/flights|flight creation form|pilot
pilot-flight-correction-form|PILOT|/flights/:id|flight correction form|pilot
pilot-flight-record-desktop|PILOT|/flights/:id|saved corrected flight|pilot
pilot-flight-export-controls|PILOT|/data-transfer|flight export controls|pilot
pilot-flight-import-desktop|PILOT|/data-transfer|managed-pilot scoped replacement preview|pilot
pilot-batteries-register-desktop|PILOT|/batteries|battery retirement|pilot
pilot-battery-create-form|PILOT|/batteries|battery creation form|pilot
pilot-battery-charge-form|PILOT|/batteries/:id|battery charge form|pilot
pilot-battery-record-desktop|PILOT|/batteries/:id|battery charge and retirement|pilot
pilot-maintenance-form|PILOT|/models/:id|maintenance creation form|pilot
pilot-comment-form|PILOT|/models/:id|model comment form|pilot
pilot-maintenance-note-form|PILOT|/models/:id|maintenance note form|pilot
pilot-maintenance-record-desktop|PILOT|/models/:id|maintenance and comments|pilot
pilot-airfields-register-desktop|PILOT|/airfields|airfield register with create control|pilot
viewer-pilots-register-desktop|VIEWER|/pilots|permitted pilot register|viewer
viewer-pilot-record-desktop|VIEWER|/pilots/:id|permitted pilot record|viewer
viewer-model-register-desktop|VIEWER|/models|permitted model register|viewer
viewer-model-record-desktop|VIEWER|/models/:id|permitted model record|viewer
viewer-airfields-register-desktop|VIEWER|/airfields|shared read-only airfields register|viewer
viewer-airfield-record-desktop|VIEWER|/airfields/:id|permitted airfield record|viewer
viewer-flights-register-desktop|VIEWER|/flights|permitted flight register|viewer
viewer-flight-record-desktop|VIEWER|/flights/:id|permitted flight record|viewer
viewer-flight-export-controls|VIEWER|/data-transfer|flight export controls|viewer
viewer-comment-form|VIEWER|/models/:id|supported model comment form|viewer
viewer-comment-record|VIEWER|/models/:id|saved supported model comment|viewer
viewer-batteries-register-desktop|VIEWER|/batteries|permitted battery register|viewer
viewer-battery-record-desktop|VIEWER|/batteries/:id|permitted charged battery record|viewer`
    .split("\n")
    .map((line) => {
      const [name, role, route, scenario, guideRoles] = line.split("|");
      return { name, role, route, scenario, guides: guideRoles.split(",") };
    });
  assert.deepEqual(
    CAPTURE_INVENTORY.map(({ name, role, route, scenario, guides }) => ({
      name,
      role,
      route,
      scenario,
      guides,
    })),
    expected,
    "The complete test-owned role/route/task inventory must match exactly.",
  );
  for (const role of ["admin", "pilot", "viewer"]) {
    assert.deepEqual(
      GUIDE_CAPTURE_MAP[role],
      expected
        .filter((capture) => capture.guides.includes(role))
        .map((capture) => capture.name),
      `${role} must retain exactly its independently specified capture inventory.`,
    );
  }
  const browserRunner = await readFile(
    new URL("./browser-check.mjs", import.meta.url),
    "utf8",
  );
  assert.match(
    browserRunner,
    /if \(role === ["']PILOT["']\) \{\s*await capture\(["']pilot-flight-export-controls["'], ["']Data transfer["']\);\s*\} else if \(role === ["']VIEWER["']\) \{\s*await capture\(["']viewer-flight-export-controls["'], ["']Data transfer["']\);\s*\}/u,
    "Only the PILOT and VIEWER export journeys may create their role-specific guide captures.",
  );
  for (const { name, guides } of expected) {
    const ownerReferences = [
      ...sources[guides[0]].matchAll(
        new RegExp(`\\{\\{capture:${name}\\|([^}]+)\\}\\}`, "gu"),
      ),
    ];
    assert.equal(
      ownerReferences.length,
      1,
      `${name} must be referenced once by ${guides[0]}.`,
    );
    assert.ok(
      ownerReferences[0][1].trim().length >= 20,
      `${name} needs useful alternative text.`,
    );
    for (const role of ["admin", "pilot", "viewer"].filter(
      (candidate) => !guides.includes(candidate),
    )) {
      assert.equal(
        [
          ...sources[role].matchAll(
            new RegExp(`\\{\\{capture:${name}\\|`, "gu"),
          ),
        ].length,
        0,
        `${name} must not be substituted into the ${role.toUpperCase()} guide.`,
      );
    }
  }
  const privacyCrops = new Map([
    ["pilot-battery-charge-form", [".charge-panel"]],
    ["pilot-maintenance-form", [".detail-heading", ".maintenance-form"]],
    ["pilot-comment-form", [".comment-form"]],
    [
      "pilot-maintenance-record-desktop",
      [
        ".detail-heading",
        ".maintenance-list .maintenance-row",
        {
          selector:
            ".maintenance-list .entry-activity .entry-event:first-child span",
          pad: 6,
          scale: 2,
        },
        {
          selector:
            ".detail-lower-grid > section:first-child .activity-copy span",
          pad: 6,
          scale: 2,
        },
      ],
    ],
    ["viewer-comment-form", [".comment-form"]],
    [
      "pilot-battery-record-desktop",
      [".detail-heading", ".detail-grid", ".battery-detail-health", ".charge-list"],
    ],
    [
      "viewer-battery-record-desktop",
      [".detail-heading", ".detail-grid", ".battery-detail-health", ".charge-list"],
    ],
  ]);
  for (const [name, crop] of privacyCrops) {
    const [capture] = CAPTURE_INVENTORY.filter((item) => item.name === name);
    assert.equal(
      capture.scope,
      "safe",
      `${name} must use a privacy-scoped capture.`,
    );
    assert.deepEqual(
      capture.crop,
      crop,
      `${name} must capture only its verified task regions.`,
    );
  }
});

test("ADMIN JSON preview captures fit inside the taller guide viewport and restore the baseline viewport", async () => {
  const browserRunner = await readFile(
    new URL("./browser-check.mjs", import.meta.url),
    "utf8",
  );
  const scenarioStart = browserRunner.indexOf(
    'await scenario("ADMIN", "preview JSON Merge and Replace", async () => {',
  );
  const scenarioEnd = browserRunner.indexOf(
    'await scenario("ADMIN", "backup-replace-ui", async () => {',
    scenarioStart,
  );
  assert.ok(
    scenarioStart >= 0,
    "The ADMIN preview JSON Merge and Replace scenario was not found in browser-check.mjs.",
  );
  assert.ok(
    scenarioEnd > scenarioStart,
    "The ADMIN backup-replace-ui scenario must follow the ADMIN preview JSON Merge and Replace scenario.",
  );
  const previewScenario = browserRunner.slice(scenarioStart, scenarioEnd);
  const raiseViewport = "await setBrowserViewport(cdp, 1280, 1400, signal);";
  const restoreViewport = "await setBrowserViewport(cdp, 1280, 900, signal);";
  const mergeCapture =
    'capture("admin-json-merge-preview", "Validated merge preview")';
  const replaceCapture =
    'capture("admin-json-replace-preview", "Validated replace preview")';
  const raiseIndex = previewScenario.indexOf(raiseViewport);
  const mergeIndex = previewScenario.indexOf(mergeCapture);
  const replaceIndex = previewScenario.indexOf(replaceCapture);
  const restoreIndex = previewScenario.indexOf(restoreViewport);
  assert.ok(
    raiseIndex >= 0,
    "The ADMIN preview scenario must raise the viewport to 1280x1400 before capturing the JSON previews.",
  );
  assert.ok(
    mergeIndex >= 0,
    "The admin-json-merge-preview capture call was not found in the ADMIN preview scenario.",
  );
  assert.ok(
    replaceIndex >= 0,
    "The admin-json-replace-preview capture call was not found in the ADMIN preview scenario.",
  );
  assert.ok(
    restoreIndex >= 0,
    "The ADMIN preview scenario must restore the 1280x900 viewport after capturing the JSON previews.",
  );
  assert.ok(
    raiseIndex < mergeIndex,
    "The 1280x1400 viewport must be set before the admin-json-merge-preview capture.",
  );
  assert.ok(
    mergeIndex < restoreIndex && replaceIndex < restoreIndex,
    "Both JSON preview captures must run before the 1280x900 viewport is restored.",
  );
  const finallyRestoreMatch = previewScenario.match(
    /finally\s*\{[^}]*await setBrowserViewport\(cdp, 1280, 900, signal\);[^}]*\}/u,
  );
  assert.ok(
    finallyRestoreMatch,
    "The 1280x900 viewport restore must appear inside a finally block.",
  );
  const finallyStart = previewScenario.indexOf(finallyRestoreMatch[0]);
  assert.ok(
    restoreIndex >= finallyStart &&
      restoreIndex < finallyStart + finallyRestoreMatch[0].length,
    "The 1280x900 viewport restore must appear inside the finally block.",
  );
  for (const [name, scenario] of [
    ["admin-json-merge-preview", "JSON merge preview"],
    ["admin-json-replace-preview", "JSON replace preview"],
  ]) {
    const capture = CAPTURE_INVENTORY.find((entry) => entry.name === name);
    assert.ok(capture, `${name} must exist in CAPTURE_INVENTORY.`);
    assert.equal(
      capture.scope,
      "workspace",
      `${name} must keep the workspace scope.`,
    );
    assert.equal(
      capture.target,
      ".backup-import .preview-result",
      `${name} must keep its workspace target.`,
    );
    assert.equal(capture.crop, undefined, `${name} must not declare a crop.`);
    assert.equal(
      capture.documentRegionCapture,
      undefined,
      `${name} must not declare documentRegionCapture.`,
    );
    assert.deepEqual(
      {
        name: capture.name,
        role: capture.role,
        route: capture.route,
        scenario: capture.scenario,
        guides: capture.guides,
      },
      {
        name,
        role: "ADMIN",
        route: "/data-transfer",
        scenario,
        guides: ["admin"],
      },
      `${name} must keep its exact role, route, scenario, and guide mapping.`,
    );
  }
});

test("PILOT and VIEWER Airfields journeys check role controls after their registers load", async () => {
  const browserRunner = await readFile(
    new URL("./browser-check.mjs", import.meta.url),
    "utf8",
  );
  const pilotStart = browserRunner.indexOf(
    'await scenario(\n        "PILOT",\n        "capture the permitted Airfields register"',
  );
  const pilotCapture = browserRunner.indexOf(
    'await capture(\n            "pilot-airfields-register-desktop"',
    pilotStart,
  );
  const pilotCaptureEnd = browserRunner.indexOf("\n          );", pilotCapture);
  assert.ok(pilotStart >= 0);
  assert.ok(pilotCapture > pilotStart);
  assert.ok(pilotCaptureEnd > pilotCapture);
  const pilotJourney = browserRunner.slice(pilotStart, pilotCaptureEnd);
  assert.ok(pilotJourney.includes('await visit(cdp, `${FRONTEND_URL}/airfields`, signal);'));
  assert.ok(pilotJourney.includes('await waitForApiReads('));
  assert.ok(pilotJourney.includes('{ pathname: "/api/airfields" }'));
  assert.ok(pilotJourney.includes("setup.guideAirfieldName"));
  assert.match(
    pilotJourney,
    /namedControl: \{\s*name: "Add Airfield",\s*expectedCount: 1,\s*viewportExpectedCount: 1,\s*label: "PILOT airfield create control"/u,
  );
  const pilotReads = pilotJourney.indexOf("await waitForApiReads(");
  const pilotRows = pilotJourney.indexOf("await assertAirfieldRegister(");
  assert.ok(
    pilotReads >= 0 &&
      pilotReads < pilotRows &&
      pilotRows < pilotCapture - pilotStart,
  );

  const viewerStart = browserRunner.indexOf(
    '"VIEWER",\n        "capture the read-only real and fictional Austrian airfields"',
  );
  const viewerCapture = browserRunner.indexOf(
    'await capture(\n            "viewer-airfields-register-desktop"',
    viewerStart,
  );
  const viewerCaptureEnd = browserRunner.indexOf("\n          );", viewerCapture);
  assert.ok(viewerStart >= 0);
  assert.ok(viewerCapture > viewerStart);
  assert.ok(viewerCaptureEnd > viewerCapture);
  const viewerJourney = browserRunner.slice(viewerStart, viewerCaptureEnd);
  assert.ok(viewerJourney.includes('await waitForApiReads('));
  assert.ok(viewerJourney.includes('{ pathname: "/api/airfields" }'));
  assert.match(
    viewerJourney,
    /namedControl: \{\s*name: "Add Airfield",\s*expectedCount: 0,\s*viewportExpectedCount: 0,\s*label: "VIEWER airfield create control"/u,
  );
  const viewerReads = viewerJourney.indexOf("await waitForApiReads(");
  const viewerRows = viewerJourney.indexOf("await assertAirfieldRegister(");
  assert.ok(
    viewerReads >= 0 &&
      viewerReads < viewerRows &&
      viewerRows < viewerCapture - viewerStart,
  );

  const wrapperStart = browserRunner.indexOf(
    "const capture = (name, identity, { namedControl } = {}) => {",
  );
  const wrapperEnd = browserRunner.indexOf("\n  const waitHeading", wrapperStart);
  assert.ok(wrapperStart >= 0 && wrapperEnd > wrapperStart);
  assert.match(
    browserRunner.slice(wrapperStart, wrapperEnd),
    /return captureGuideState\(cdp, captureDir, name, \{[\s\S]*?namedControl,/u,
  );

  const captureStart = browserRunner.indexOf(
    "async function captureGuideState(",
  );
  const captureEnd = browserRunner.indexOf(
    "\nasync function captureTicketEvidence(",
    captureStart,
  );
  assert.ok(captureStart >= 0 && captureEnd > captureStart);
  const captureFunction = browserRunner.slice(captureStart, captureEnd);
  const scroll = captureFunction.indexOf("await probeCapture(true)");
  const frame = captureFunction.indexOf("requestAnimationFrame", scroll);
  const measure = captureFunction.indexOf(
    "const probe = await probeCapture(!namedControl)",
  );
  const geometry = captureFunction.indexOf(
    "const geometry = captureGeometry(probe)",
  );
  const viewportNamedControlCheck = captureFunction.indexOf(
    "namedControl.viewportExpectedCount",
    geometry,
  );
  const viewportCountAssertion = captureFunction.indexOf(
    "await assertVisibleEnabledNamedControlCount(",
    geometry,
  );
  const captureRegionCountAssertion = captureFunction.indexOf(
    "await assertVisibleEnabledNamedControlCount(",
    viewportCountAssertion + 1,
  );
  const clip = captureFunction.indexOf(
    "{ captureClip: geometry.clip }",
    captureRegionCountAssertion,
  );
  const screenshot = captureFunction.indexOf(
    'cdp.send("Page.captureScreenshot"',
    clip,
  );
  const write = captureFunction.indexOf("await writeFile(", screenshot);
  assert.ok(
    scroll >= 0 &&
      scroll < frame &&
      frame < measure &&
      measure < geometry &&
      geometry < viewportNamedControlCheck &&
      viewportNamedControlCheck < viewportCountAssertion &&
      viewportCountAssertion < captureRegionCountAssertion &&
      captureRegionCountAssertion < clip &&
      clip < screenshot &&
      screenshot < write,
    "The page-wide and screenshot-region checks must run after capture scrolling and before the screenshot is written.",
  );

  const visibilityStart = browserRunner.indexOf(
    "function isRenderedVisible(element) {",
  );
  const visibilityEnd = browserRunner.indexOf(
    "\nfunction buttonAccessibleName",
    visibilityStart,
  );
  const visibilityCheck = browserRunner.slice(visibilityStart, visibilityEnd);
  assert.match(
    visibilityCheck,
    /for \(\s*let current = element\.parentElement;[\s\S]*?current = current\.parentElement/u,
  );
  assert.match(
    visibilityCheck,
    /elementStyle\.visibility === "hidden"/u,
  );
  assert.doesNotMatch(
    visibilityCheck,
    /style\.visibility === "hidden"/u,
    "An ancestor visibility:hidden must not hide a child that overrides it.",
  );
  assert.match(
    browserRunner,
    /const matches = \[\.\.\.root\.querySelectorAll\('button, input\[type="button"\]/u,
  );
  assert.match(
    browserRunner,
    /button instanceof view\.HTMLInputElement[\s\S]*?button\.value\.trim\(\)/u,
  );
  const captureVisibilityStart = browserRunner.indexOf(
    "export function inspectCaptureElementVisibility(element, viewport) {",
  );
  const captureVisibilityEnd = browserRunner.indexOf(
    "\nexport function addCaptureHighlight",
    captureVisibilityStart,
  );
  const captureVisibilityCheck = browserRunner.slice(
    captureVisibilityStart,
    captureVisibilityEnd,
  );
  assert.match(
    captureVisibilityCheck,
    /elementStyle\.visibility === "hidden"/u,
  );
  assert.doesNotMatch(
    captureVisibilityCheck,
    /style\.visibility === "hidden"/u,
    "Strict capture visibility must allow a visible child under a hidden ancestor.",
  );
  assert.match(
    browserRunner,
    /buttonAccessibleName\(button\)[\s\S]*?toLowerCase\(\) === expectedName/u,
  );
  const regressionStart = browserRunner.indexOf(
    "async function verifyCssVisibilityRegression(cdp) {",
  );
  const regressionEnd = browserRunner.indexOf(
    "\nasync function verifyResourceDialogVisibilityControls",
    regressionStart,
  );
  const visibilityRegression = browserRunner.slice(
    regressionStart,
    regressionEnd,
  );
  assert.match(visibilityRegression, /ancestorStyle: "visibility:hidden"/u);
  assert.match(
    visibilityRegression,
    /id: "browser-check-visible-visibility-override"[\s\S]*?controlStyle: "visibility:visible"/u,
  );
  assert.match(visibilityRegression, /controlStyle: "visibility:hidden"/u);
  assert.match(visibilityRegression, /control\.textContent = "Add Airfield"/u);
  assert.match(
    visibilityRegression,
    /control\.setAttribute\("aria-label", "Add Airfield"\)/u,
  );
  assert.match(
    visibilityRegression,
    /viewportState\.matches\.length !== expectedMatchCount[\s\S]*?control\.enabled !== !fixture\.disabled[\s\S]*?control\.visible !== fixture\.expectedVisible[\s\S]*?await assertVisibleEnabledNamedControlCount\(/u,
  );
  assert.match(
    visibilityRegression,
    /expectedViewportCount[\s\S]*?expectedCaptureCount[\s\S]*?captureClip/u,
  );
  assert.match(
    visibilityRegression,
    /overlayPointerEvents: "none"[\s\S]*?expectedVisible: false[\s\S]*?centerHit: true/u,
  );
  assert.match(
    visibilityRegression,
    /nativeInputButton: true[\s\S]*?viewerAbsenceNegativeControl: true/u,
  );
  assert.match(
    visibilityRegression,
    /control\.value = "Add Airfield"/u,
  );
  for (const { id, image, visible } of [
    {
      id: "browser-check-opaque-gradient-overlay",
      image: /linear-gradient\(black, black\)/u,
      visible: false,
    },
    {
      id: "browser-check-transparent-gradient-overlay",
      image: /linear-gradient\(transparent, transparent\)/u,
      visible: true,
    },
    {
      id: "browser-check-translucent-gradient-overlay",
      image: /rgba\(0, 0, 0, 0\.5\)/u,
      visible: true,
    },
    {
      id: "browser-check-clipped-gradient-overlay",
      image: /background-clip:content-box/u,
      visible: true,
    },
    {
      id: "browser-check-partial-gradient-overlay",
      image: /linear-gradient\(black, black\)/u,
      visible: true,
    },
    {
      id: "browser-check-opaque-background-image-overlay",
      image: /overlayBackgroundImage: `url\("\$\{opaqueImage\}"\)`/u,
      visible: false,
    },
    {
      id: "browser-check-transparent-background-image-overlay",
      image: /overlayBackgroundImage: `url\("\$\{transparentImage\}"\)`/u,
      visible: true,
    },
    {
      id: "browser-check-opaque-img-overlay",
      image: /overlayImageSrc: opaqueImage/u,
      visible: false,
    },
    {
      id: "browser-check-transparent-img-overlay",
      image: /overlayImageSrc: transparentImage/u,
      visible: true,
    },
  ]) {
    const start = visibilityRegression.indexOf(`id: "${id}"`);
    const end = visibilityRegression.indexOf("\n    },", start);
    assert.ok(start >= 0 && end > start, `${id} must be a live fixture.`);
    const fixture = visibilityRegression.slice(start, end);
    assert.match(fixture, image);
    assert.match(fixture, /overlayPointerEvents: "none"/u);
    assert.match(fixture, new RegExp(`expectedVisible: ${visible}`, "u"));
    assert.match(fixture, /centerHit: true/u);
  }
  assert.match(visibilityRegression, /await cover\.decode\(\)/u);
  assert.match(
    visibilityRegression,
    /afterProbe\.style !== geometry\.overlayStyle \|\| afterProbe\.activeProbes !== 0/u,
  );
  assert.match(visibilityRegression, /await assertVisible\(/u);
  for (const id of [
    "browser-check-visible-control",
    "browser-check-visible-visibility-override",
    "browser-check-clipped-control",
    "browser-check-partly-clipped-control",
    "browser-check-offscreen-control",
    "browser-check-partly-offscreen-control",
    "browser-check-outside-capture-control",
    "browser-check-covered-control",
    "browser-check-opaque-pointer-events-none-overlay",
    "browser-check-duplicate-split-clip",
    "browser-check-native-input-button",
    "browser-check-disabled-control",
  ]) {
    assert.ok(
      visibilityRegression.includes(id),
      `${id} must use the browser count path.`,
    );
  }
});

const forbiddenAirfieldClaims = [
  {
    description: "ADMIN-only airfield actions",
    pattern:
      /only ADMIN.{0,100}(?:create|edit|coordinate picker).*airfield|only ADMIN.{0,100}(?:create|edit|coordinate picker)/iu,
    examples: ["Only ADMIN can create or edit airfields."],
  },
  {
    description: "same, identical, or equivalent PILOT and VIEWER Airfields controls",
    pattern:
      /(?=[^.!?\n]*\bPILOTs?\b)(?=[^.!?\n]*\bVIEWERs?\b)(?=[^.!?\n]*\b(?:same|identical|equivalent)\b)(?=[^.!?\n]*\bAirfields?\b)(?=[^.!?\n]*\bcontrols?\b)[^.!?\n]*/iu,
    examples: [
      "PILOT and VIEWER have the same read-only Airfields controls.",
      "PILOT and VIEWER have identical Airfields controls.",
      "PILOT and VIEWER have equivalent Airfields controls.",
    ],
  },
  {
    description: "access to all or every flight-log data",
    pattern:
      /\b(?:all|every)\b[^.!?\n]{0,80}\bflight(?:[- ]log)?\b[^.!?\n]{0,40}\b(?:data|records?|entries|content)\b|\bflight(?:[- ]log)?\b[^.!?\n]{0,40}\b(?:data|records?|entries|content)\b[^.!?\n]{0,80}\b(?:all|every)\b/iu,
    examples: [
      "You can browse all flight-log data.",
      "PILOTs can read every flight-log record.",
      "PILOTs can access all of the flight log entries.",
    ],
  },
];

function assertNoForbiddenAirfieldClaims(sources) {
  for (const [role, source] of Object.entries(sources)) {
    for (const { description, pattern } of forbiddenAirfieldClaims) {
      assert.doesNotMatch(
        source,
        pattern,
        `${role} must not claim ${description}.`,
      );
    }
  }
}

test("PILOT and VIEWER airfield guidance matches role permissions without broad access claims", async () => {
  const contentDir = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../docs/user-guide-content",
  );
  const [pilot, viewer] = await Promise.all(
    ["pilot", "viewer"].map((role) =>
      readFile(path.join(contentDir, `${role}.md`), "utf8"),
    ),
  );
  const sources = { pilot, viewer };
  assertNoForbiddenAirfieldClaims(sources);
  for (const role of ["pilot", "viewer"]) {
    for (const { description, examples } of forbiddenAirfieldClaims) {
      for (const example of examples) {
        assert.throws(
          () =>
            assertNoForbiddenAirfieldClaims({
              ...sources,
              [role]: `${sources[role]}\n${example}`,
            }),
          { name: "AssertionError" },
          `${role} must reject the ${description} negative control: ${example}`,
        );
      }
    }
  }
  assert.match(pilot, /You can read all flights/iu);
  assert.match(pilot, /You can read public airfields/iu);
  assert.match(
    pilot,
    /read a private airfield only if you currently manage its owner profile or if it was explicitly shared with a profile you manage/iu,
  );
  assert.match(
    pilot,
    /create an airfield only for an owner profile you currently manage/iu,
  );
  assert.match(pilot, /new airfields are private by default/iu);
  assert.match(
    pilot,
    /edit an airfield or change who can see it only while you manage its owner profile/iu,
  );
  assert.match(
    pilot,
    /eligible ADMIN and PILOT creators can use the coordinate picker/iu,
  );
  assert.match(viewer, /Viewers can read public airfields/iu);
  assert.match(
    viewer,
    /cannot create or edit airfields or use the creator-coordinate picker/iu,
  );
  assert.match(
    viewer,
    /eligible ADMIN and PILOT creators can use the coordinate picker/iu,
  );
});

test("PILOT and VIEWER task order, controls, outcomes, and prerequisites stay bounded and practical", async () => {
  const contentDir = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../docs/user-guide-content",
  );
  const [pilot, viewer] = await Promise.all(
    ["pilot", "viewer"].map((role) =>
      readFile(path.join(contentDir, `${role}.md`), "utf8"),
    ),
  );
  const headings = (source) =>
    [...source.matchAll(/^## (.+)$/gmu)].map((match) => match[1]);
  const section = (source, heading) => {
    const headingStart = source.indexOf(`## ${heading}\n`);
    assert.notEqual(
      headingStart,
      -1,
      `The ${heading} task section must exist.`,
    );
    const contentStart = headingStart + `## ${heading}\n`.length;
    const nextHeading = source.indexOf("\n## ", contentStart);
    return source.slice(
      contentStart,
      nextHeading === -1 ? undefined : nextHeading,
    );
  };
  const assertWorkflow = (source, heading, controls, result) => {
    const content = section(source, heading);
    assert.match(
      content,
      controls,
      `${heading} must name its real page and controls.`,
    );
    assert.match(
      content,
      result,
      `${heading} must state an observable successful result.`,
    );
  };
  const pilotOrder = [
    "Before you begin",
    "Edit a managed pilot profile",
    "Create and manage a model",
    "Add a battery and record a charge",
    "Record and correct a flight",
    "Record maintenance and comments",
    "Browse shared airfields",
    "Export flight history",
    "Import battery data",
    "Import flight history",
  ];
  const viewerOrder = [
    "Before you begin",
    "Browse permitted records and related history",
    "Export flight history",
    "Add a supported comment",
  ];
  assert.deepEqual(
    headings(pilot),
    pilotOrder,
    "PILOT prerequisites and daily work precede transfers.",
  );
  assert.deepEqual(
    headings(viewer),
    viewerOrder,
    "VIEWER browsing precedes export and supported comments.",
  );
  assertWorkflow(
    pilot,
    "Edit a managed pilot profile",
    /Open \*\*Pilots\*\*.*\*\*Edit details\*\*.*save/isu,
    /successful save and refresh.*updated registration/isu,
  );
  assertWorkflow(
    pilot,
    "Create and manage a model",
    /Open \*\*Models\*\*.*\*\*Add Model\*\*.*save/isu,
    /saved model appears.*refreshed record shows the change/isu,
  );
  assertWorkflow(
    pilot,
    "Add a battery and record a charge",
    /Open \*\*Batteries\*\*.*\*\*Add Battery\*\*.*\*\*Record charge\*\*.*\*\*Save charge\*\*/isu,
    /refreshed record shows the charge.*one additional cycle/isu,
  );
  assertWorkflow(
    pilot,
    "Record and correct a flight",
    /open \*\*Flights\*\*.*\*\*Add Flight\*\*.*\*\*Edit details\*\*/isu,
    /refreshed register.*count.*refreshed flight record and count/isu,
  );
  assertWorkflow(
    pilot,
    "Record maintenance and comments",
    /managed model.*\*\*Add entry\*\*.*\*\*Record maintenance\*\*.*\*\*Add comment\*\*.*\*\*Notes & audit\*\*/isu,
    /refreshed model shows the maintenance entry.*saved comment appears.*note appears/isu,
  );
  assertWorkflow(
    pilot,
    "Browse shared airfields",
    /Select \*\*Airfields\*\*.*\*\*List\*\*.*\*\*Map\*\*/isu,
    /Open a location to see its read-only map and exact stored coordinates/isu,
  );
  assertWorkflow(
    pilot,
    "Export flight history",
    /Open \*\*Data transfer\*\*.*\*\*CSV\*\*.*\*\*XLSX\*\*.*\*\*Export flights\*\*/isu,
    /browser verifies the actual saved file/isu,
  );
  assertWorkflow(
    pilot,
    "Import flight history",
    /On \*\*Data transfer\*\*.*\*\*Import flights\*\*.*\*\*Merge\*\*.*\*\*Replace scoped history\*\*.*\*\*Cancel\*\*/isu,
    /Preview is read-only, reports exact create, update, matching-no-op, and removal counts/isu,
  );
  assertWorkflow(
    viewer,
    "Browse permitted records and related history",
    /open \*\*Pilots\*\*, \*\*Models\*\*, \*\*Airfields\*\*, \*\*Flights\*\*, or \*\*Batteries\*\*.*\*\*Back to \.\.\.\*\*/isu,
    /review its permitted details, related flights, maintenance or charge history, comments, and audit history/isu,
  );
  assertWorkflow(
    viewer,
    "Export flight history",
    /Open \*\*Data transfer\*\*.*\*\*CSV\*\*.*\*\*XLSX\*\*.*\*\*Export flights\*\*/isu,
    /browser verifies the actual saved file/isu,
  );
  assertWorkflow(
    viewer,
    "Add a supported comment",
    /record with a \*\*Comments\*\* panel.*\*\*Add comment\*\*/isu,
    /after the successful save and reload, the comment remains on the record/isu,
  );
});

test("PILOT and VIEWER flight guidance documents count, overlap, transfer defaults and role limits", async () => {
  const contentDir = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../docs/user-guide-content",
  );
  const [pilot, viewer] = await Promise.all(
    ["pilot", "viewer"].map((role) =>
      readFile(path.join(contentDir, `${role}.md`), "utf8"),
    ),
  );
  assert.match(
    pilot,
    /one model cannot have overlapping flight intervals across pilots or airfields/iu,
  );
  assert.match(pilot, /endpoint-adjacent intervals are valid/iu);
  assert.match(
    pilot,
    /UI retains the draft when the server rejects an overlap/iu,
  );
  assert.match(
    pilot,
    /shared \*\*Takeoffs and landings\*\* count.*starts at `1`/iu,
  );
  assert.match(
    pilot,
    /positive integer.*both takeoff and landing use this one count/iu,
  );
  assert.match(pilot, /CSV\/XLSX exports include the count/iu);
  assert.match(
    pilot,
    /older 14-column flight histories and empty count cells default to `1`/iu,
  );
  assert.match(
    pilot,
    /same-model overlap rules apply to imported flights as well/iu,
  );
  assert.match(pilot, /Merge.*Replace scoped history.*Cancel/isu);
  assert.match(
    pilot,
    /currently manage every affected old and new actual pilot/iu,
  );
  assert.match(
    pilot,
    /reviewing the exact scope and removal warning, then separately confirming replacement/iu,
  );
  assert.match(
    viewer,
    /flight details display the shared takeoff\/landing count/iu,
  );
  assert.match(viewer, /CSV\/XLSX exports include the count/iu);
  assert.match(viewer, /without a control to change it/iu);
  assert.match(
    viewer,
    /cannot create or edit managed records, change model status, or import flight history/iu,
  );
  assert.match(
    viewer,
    /Merge is the default.*Replace requires an explicitly selected pilot\/date scope/iu,
  );
  assert.match(viewer, /Comments are append-only/iu);
  assert.match(viewer, /no comment edit or delete controls/iu);
  assert.match(
    viewer,
    /The Data transfer workspace does not show \*\*Import flights\*\* to VIEWER accounts/iu,
  );
  assert.doesNotMatch(
    viewer,
    /VIEWER.{0,80}(?:can import|Import flights is available|may import)/iu,
  );
});

test("role guidance and browser checks document battery export formats, controls, and validation", async () => {
  const contentDir = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../docs/user-guide-content",
  );
  const sources = Object.fromEntries(
    await Promise.all(
      ["admin", "pilot", "viewer"].map(async (role) => [
        role,
        await readFile(path.join(contentDir, `${role}.md`), "utf8"),
      ]),
    ),
  );
  for (const role of ["admin", "pilot", "viewer"]) {
    assert.match(sources[role], /Battery transfers/u, `${role} names Battery transfers`);
    assert.match(sources[role], /SQLite[^.]*default/iu, `${role} states the SQLite default`);
    assert.match(sources[role], /Include UTF-8 BOM/u, `${role} names the CSV BOM option`);
    assert.match(sources[role], /Export batteries/u, `${role} names Export batteries`);
    assert.match(sources[role], /JSON/u, `${role} names JSON`);
    assert.match(sources[role], /CSV/u, `${role} names CSV`);
    assert.match(sources[role], /XLSX/u, `${role} names XLSX`);
    assert.match(sources[role], /fail instead of truncating/iu, `${role} states limit failures`);
  }
  assert.match(sources.admin, /19 columns/u);
  assert.match(sources.pilot, /19 ordered columns/u);
  assert.match(sources.viewer, /19 ordered columns/u);
  const browserRunner = await readFile(
    new URL("./browser-check.mjs", import.meta.url),
    "utf8",
  );
  for (const scenarioName of [
    "battery-export-admin-saved-files",
    "battery-export-pilot-saved-files",
    "battery-export-viewer-saved-files",
    "battery-export-pending-navigation",
    "battery-export-error-state",
  ]) {
    assert.ok(
      browserRunner.includes(`"${scenarioName}"`),
      `The real-browser runner must execute ${scenarioName}.`,
    );
  }
  for (const validator of [
    "assertBatteryJsonPayload",
    "assertBatterySqlitePayload",
    "assertBatteryCsvPayload",
    "assertBatteryXlsxPayload",
    "DatabaseSync",
  ]) {
    assert.ok(
      browserRunner.includes(validator),
      `The browser runner must independently validate saved battery exports with ${validator}.`,
    );
  }
  assert.match(browserRunner, /\.battery-export-bom/u);
  assert.match(browserRunner, /\/api\/battery-transfers\/export/u);
  assert.match(browserRunner, /noFilterParameters: true/u);
});

test("role guidance and browser checks document battery health columns, trends, and score charts", async () => {
  const contentDir = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../docs/user-guide-content",
  );
  const sources = Object.fromEntries(
    await Promise.all(
      ["admin", "pilot", "viewer"].map(async (role) => [
        role,
        await readFile(path.join(contentDir, `${role}.md`), "utf8"),
      ]),
    ),
  );
  for (const role of ["admin", "pilot", "viewer"]) {
    assert.match(sources[role], /\*\*HEALTH\*\*/u, `${role} names the HEALTH column`);
    assert.match(
      sources[role],
      /\*\*LIFETIME CYCLES\*\*/u,
      `${role} places health after lifetime cycles`,
    );
    assert.match(sources[role], /`Unknown`/u, `${role} explains an unknown health value`);
    assert.match(sources[role], /status badge/u, `${role} names the structured status badge`);
    assert.match(sources[role], /trend icon/u, `${role} names the trend icon`);
    assert.match(sources[role], /Trend: Unknown/u, `${role} explains an unknown trend`);
    assert.match(
      sources[role],
      /improving, declining, or stable|Trend: Improving/u,
      `${role} explains known trend icons`,
    );
    assert.match(sources[role], /\*\*Health score over time\*\*/u, `${role} names the score chart`);
    assert.match(
      sources[role],
      /battery record to (?:see|read) (?:its matching |its )?\*\*Health\*\* summary cell and the read-only \*\*Battery health\*\* charts, including the per-battery \*\*Health score over time\*\* chart/u,
      `${role} directs readers to the battery detail health summary and per-battery charts`,
    );
    assert.match(
      sources[role],
      /compare the filtered battery set in the all-battery charts/u,
      `${role} directs readers to the Health view for the filtered all-battery comparison`,
    );
    assert.doesNotMatch(
      sources[role],
      /\bselected battery\b|single-battery/iu,
      `${role} must not describe a selected-battery selector or single-battery Health view charts`,
    );
    assert.doesNotMatch(
      sources[role],
      /Good · 86 · Stable|Trend unknown/u,
      `${role} must not describe the old single health text`,
    );
  }
  assert.match(sources.admin, /Good\*\* badge, `86`, and a stable trend icon/u);
  assert.match(sources.admin, /Recording a charge or changing capacity updates the stored scores/u);
  assert.match(sources.pilot, /`Trend: Unknown`/u);
  const browserRunner = await readFile(
    new URL("./browser-check.mjs", import.meta.url),
    "utf8",
  );
  for (const scenarioName of [
    "battery-health-admin",
    "battery-health-pilot",
    "battery-health-viewer",
    "battery-health-null-score",
  ]) {
    assert.ok(
      browserRunner.includes(`"${scenarioName}"`),
      `The real-browser runner must execute ${scenarioName}.`,
    );
  }
  assert.match(browserRunner, /"HEALTH"/u);
  assert.match(browserRunner, /"CAPACITY"/u);
  assert.match(browserRunner, /"Search batteries"/u);
  assert.match(browserRunner, /Health score over time/u);
  assert.match(browserRunner, /"Trend: Unknown"/u);
  assert.match(browserRunner, /"Trend: Improving"/u);
  assert.match(browserRunner, /\.battery-detail-health/u);
  assert.match(browserRunner, /"Battery health"/u);
  assert.match(browserRunner, /"Per-cell resistance over time"/u);
  assert.match(browserRunner, /"Per-cell voltage deviation over time"/u);
  assert.doesNotMatch(
    browserRunner,
    /Good · 87 · Improving|Fair · 67 · Trend unknown/u,
    "The real-browser runner must not keep the old single health text.",
  );
});

test("role guidance and browser checks document battery import, overrides, and the legacy converter", async () => {
  const contentDir = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../docs/user-guide-content",
  );
  const sources = Object.fromEntries(
    await Promise.all(
      ["admin", "pilot", "viewer"].map(async (role) => [
        role,
        await readFile(path.join(contentDir, `${role}.md`), "utf8"),
      ]),
    ),
  );
  for (const role of ["admin", "pilot"]) {
    assert.match(sources[role], /Import batteries/u, `${role} names Import batteries`);
    assert.match(sources[role], /Default pilots/u, `${role} names default pilots`);
    assert.match(sources[role], /Current pilots/u, `${role} names Current pilots`);
    assert.match(sources[role], /Override pilots/u, `${role} names Override pilots`);
    assert.match(sources[role], /Preview merge/u, `${role} names Preview merge`);
    assert.match(sources[role], /Import merge/u, `${role} names Import merge`);
    assert.match(sources[role], /never remove/iu, `${role} states add-only associations`);
  }
  assert.match(sources.admin, /battery_log_convert\.py/u);
  assert.match(sources.viewer, /does not show \*\*Import batteries\*\*/u);
  assert.match(sources.viewer, /direct battery import calls/u);
  const toolsReadme = await readFile(
    path.resolve(
      path.dirname(fileURLToPath(import.meta.url)),
      "../../tools/README.md",
    ),
    "utf8",
  );
  assert.match(toolsReadme, /battery_log_convert\.py/u);
  assert.match(toolsReadme, /--input/u);
  assert.match(toolsReadme, /--output/u);
  assert.match(toolsReadme, /unmatched resistance rows/iu);
  const browserRunner = await readFile(
    new URL("./browser-check.mjs", import.meta.url),
    "utf8",
  );
  for (const scenarioName of [
    "battery-import-viewer-visibility",
    "battery-import-admin-preview",
    "battery-import-pilot-preview",
    "battery-import-admin-commit",
  ]) {
    assert.ok(
      browserRunner.includes(`"${scenarioName}"`),
      `The real-browser runner must execute ${scenarioName}.`,
    );
  }
  for (const marker of [
    "/api/battery-transfers/preview",
    "/api/battery-transfers/import",
    "#battery-import-format",
    "#battery-import-file",
    ".battery-import-pilots",
    ".battery-import button",
  ]) {
    assert.ok(
      browserRunner.includes(marker),
      `The browser runner must exercise ${marker}.`,
    );
  }
});

test("guide mapping rejects missing, extra, repeated, malformed and unreferenced capture references", async () => {
  const contentDir = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../docs/user-guide-content",
  );
  const sources = Object.fromEntries(
    await Promise.all(
      ["admin", "pilot", "viewer"].map(async (role) => [
        role,
        await readFile(path.join(contentDir, `${role}.md`), "utf8"),
      ]),
    ),
  );
  assert.throws(
    () => renderRoleGuides({ ...sources, pilot: undefined }),
    /source is unavailable/u,
  );
  assert.throws(
    () =>
      renderRoleGuides({
        ...sources,
        pilot: sources.pilot.replace(
          /\{\{capture:pilot-airfields-register-desktop\|[^}]+\}\}/u,
          "",
        ),
      }),
    /complete screenshot mapping/u,
  );
  assert.throws(
    () =>
      renderRoleGuides({
        ...sources,
        pilot: `${sources.pilot}\n{{capture:viewer-flight-record-desktop|An image that belongs only to another guide.}}`,
      }),
    /unavailable screenshot/u,
  );
  assert.throws(
    () =>
      renderRoleGuides({
        ...sources,
        pilot: sources.pilot.replace(
          "{{capture:pilot-airfields-register-desktop|PILOT Airfields workspace showing the enabled Add Airfield control and guide fields available to the session.}}",
          "{{capture:pilot-airfields-register-desktop|PILOT Airfields workspace showing the enabled Add Airfield control and guide fields available to the session.}}\n{{capture:pilot-airfields-register-desktop|A repeated image reference should fail.}}",
        ),
      }),
    /repeats screenshot/u,
  );
  assert.throws(
    () =>
      renderRoleGuides({
        ...sources,
        pilot: `${sources.pilot}\n{{capture:pilot-airfields-register-desktop|Unreferenced duplicate image.}}`,
      }),
    /repeats screenshot/u,
  );
  assert.throws(
    () => validateCaptureReferenceInventory(GUIDE_CAPTURES.slice(1)),
    /complete deterministic screenshot inventory/u,
  );
  assert.throws(
    () =>
      validateCaptureReferenceInventory([
        ...GUIDE_CAPTURES,
        "unreferenced.png",
      ]),
    /complete deterministic screenshot inventory/u,
  );
  assert.throws(
    () => renderGuide("{{capture:present|A screenshot}}", new Set(["present"])),
    /meaningful alternative text/u,
  );
  assert.throws(
    () =>
      renderGuide(
        "{{capture:present|Valid meaningful alternative}} {{capture:broken}}",
        new Set(["present"]),
      ),
    /malformed screenshot reference/u,
  );
});

test("expanded workspace geometry highlights the task without hiding content or capturing account chrome", () => {
  const geometry = captureGeometry({
    scope: "workspace",
    workspace: { left: 248, right: 1280 },
    sidebar: { right: 248 },
    target: { left: 400, top: 240, width: 650, height: 260 },
    viewport: { width: 1280, height: 900 },
  });
  assert.deepEqual(geometry.clip, { x: 248, y: 0, width: 1032, height: 900 });
  assert.deepEqual(geometry.highlight, {
    x: 147,
    y: 235,
    width: 660,
    height: 270,
  });
  assert.ok(geometry.clip.x >= 248);
  const application = captureGeometry({
    scope: "application",
    workspace: { left: 248, right: 1280 },
    sidebar: { right: 248 },
    target: { left: 300, top: 250, width: 900, height: 300 },
    viewport: { width: 1280, height: 900 },
  });
  assert.deepEqual(application.clip, { x: 0, y: 0, width: 1280, height: 900 });
  assert.deepEqual(application.highlight, {
    x: 295,
    y: 245,
    width: 910,
    height: 310,
  });
  assert.ok(application.highlight.x >= 0);
  assert.ok(
    application.highlight.x + application.highlight.width <
      application.clip.width,
  );
  assert.ok(application.highlight.y >= 0);
  assert.ok(
    application.highlight.y + application.highlight.height <
      application.clip.height,
  );
  const dom = new JSDOM(
    '<main class="workspace-main"><section id="task">Synthetic register context</section></main>',
  );
  const task = dom.window.document.querySelector("#task");
  const contentBefore = task.textContent;
  const annotation = addCaptureHighlight(dom.window.document, geometry);
  assert.equal(task.textContent, contentBefore);
  assert.equal(annotation.getAttribute("aria-hidden"), "true");
  assert.equal(annotation.style.pointerEvents, "none");
  assert.equal(annotation.querySelector("rect").getAttribute("fill"), "none");
  assert.equal(
    annotation.querySelector("rect").getAttribute("stroke"),
    "#c94d2b",
  );
  assert.equal(
    annotation.querySelector("rect").getAttribute("stroke-dasharray"),
    "8 4",
  );
  annotation.remove();
  dom.window.close();

  const safeDetail = captureGeometry({
    scope: "safe",
    workspace: { left: 248, top: 130, right: 1180, bottom: 420 },
    sidebar: { right: 248 },
    target: { left: 280, top: 180, width: 320, height: 60 },
    viewport: { width: 1280, height: 900 },
  });
  assert.deepEqual(safeDetail.clip, {
    x: 248,
    y: 130,
    width: 932,
    height: 290,
  });
  assert.throws(
    () =>
      captureGeometry({
        scope: "workspace",
        workspace: { left: 200, right: 1280 },
        sidebar: { right: 248 },
        target: { left: 400, top: 240, width: 650, height: 260 },
        viewport: { width: 1280, height: 900 },
      }),
    /account chrome/u,
  );
  assert.throws(
    () =>
      captureGeometry({
        scope: "workspace",
        workspace: { left: 248, right: 1280 },
        sidebar: { right: 248 },
        target: { left: 400, top: 910, width: 300, height: 40 },
        viewport: { width: 1280, height: 900 },
      }),
    /outside the captured workspace/u,
  );
  assert.throws(
    () =>
      captureGeometry({
        scope: "application",
        workspace: { left: 248, right: 1280 },
        sidebar: { right: 1281 },
        target: { left: 400, top: 240, width: 300, height: 100 },
        viewport: { width: 1280, height: 900 },
      }),
    /account chrome/u,
  );
});

test("full application captures allow only isolated synthetic accounts and exclude private data", () => {
  const accessCaptures = CAPTURE_INVENTORY.filter((capture) =>
    [
      "admin-users-access-desktop",
      "admin-manager-assignments-desktop",
    ].includes(capture.name),
  );
  assert.equal(accessCaptures.length, 2);
  assert.ok(
    accessCaptures.every(
      (capture) => capture.role === "ADMIN" && capture.scope === "application",
    ),
  );
  const forbiddenCredentials = ["local-password", "bootstrap.jwt.token"];
  const forbiddenIdentities = ["non-synthetic-member"];
  assert.doesNotThrow(() =>
    assertSafeCaptureText(
      "admin-users-access-desktop",
      "synthetic-bootstrap synthetic-viewer PILOT role selector",
      "synthetic-viewer",
      forbiddenCredentials,
      forbiddenIdentities,
    ),
  );
  assert.doesNotThrow(() =>
    assertSafeCaptureText(
      "admin-manager-assignments-desktop",
      "synthetic-bootstrap synthetic-pilot synthetic-manager UNASSIGNED",
      "synthetic-pilot",
      forbiddenCredentials,
      forbiddenIdentities,
    ),
  );
  for (const value of forbiddenCredentials) {
    assert.throws(
      () =>
        assertSafeCaptureText(
          "admin-users-access-desktop",
          `synthetic-viewer ${value} role selector`,
          "synthetic-viewer",
          forbiddenCredentials,
          forbiddenIdentities,
        ),
      /forbidden credential/u,
    );
  }
  assert.throws(
    () =>
      assertSafeCaptureText(
        "admin-manager-assignments-desktop",
        "synthetic-pilot Bearer abcdefghijklmnop",
        "synthetic-pilot",
        forbiddenCredentials,
        forbiddenIdentities,
      ),
    /credential-shaped/u,
  );
  assert.throws(
    () =>
      assertSafeCaptureText(
        "admin-users-access-desktop",
        "synthetic-viewer non-synthetic-member role selector",
        "synthetic-viewer",
        forbiddenCredentials,
        forbiddenIdentities,
      ),
    /forbidden account identity/u,
  );
  const syntheticUsernames = [
    "synthetic-bootstrap",
    "flightlog-check-abc-pilot",
    "flightlog-check-abc-viewer",
    "flightlog-check-abc-role-user",
    "flightlog-check-abc-delete-user",
  ];
  const allowedAccounts = {
    sessionUsername: "synthetic-bootstrap",
    visibleAccountNames: ["synthetic-bootstrap"],
    listedUsernames: syntheticUsernames,
    assignmentUsernames: ["flightlog-check-abc-pilot"],
  };
  assert.doesNotThrow(() =>
    assertSyntheticApplicationAccounts(
      "admin-users-access-desktop",
      allowedAccounts,
      syntheticUsernames,
      {
        completeUserList: true,
        expectedSessionUsername: "synthetic-bootstrap",
        bootstrapUsername: "synthetic-bootstrap",
      },
    ),
  );
  assert.throws(
    () =>
      assertSyntheticApplicationAccounts(
        "admin-users-access-desktop",
        {
          ...allowedAccounts,
          listedUsernames: [...syntheticUsernames, "real-member"],
        },
        syntheticUsernames,
        {
          completeUserList: true,
          expectedSessionUsername: "synthetic-bootstrap",
          bootstrapUsername: "synthetic-bootstrap",
        },
      ),
    /unexpected or non-synthetic/u,
  );
  assert.throws(
    () =>
      assertSyntheticApplicationAccounts(
        "admin-users-access-desktop",
        {
          ...allowedAccounts,
          sessionUsername: "real-admin",
          visibleAccountNames: ["real-admin"],
        },
        syntheticUsernames,
        {
          completeUserList: true,
          expectedSessionUsername: "synthetic-bootstrap",
          bootstrapUsername: "synthetic-bootstrap",
        },
      ),
    /unexpected or non-synthetic/u,
  );
  assert.throws(
    () =>
      assertSyntheticApplicationAccounts(
        "admin-users-access-desktop",
        { ...allowedAccounts, listedUsernames: syntheticUsernames.slice(1) },
        syntheticUsernames,
        {
          completeUserList: true,
          expectedSessionUsername: "synthetic-bootstrap",
          bootstrapUsername: "synthetic-bootstrap",
        },
      ),
    /exactly the isolated synthetic accounts/u,
  );
  const nonSyntheticBootstrapAccounts = [
    "jane.smith",
    ...syntheticUsernames.slice(1),
  ];
  assert.throws(
    () =>
      assertSyntheticApplicationAccounts(
        "admin-users-access-desktop",
        {
          ...allowedAccounts,
          sessionUsername: "jane.smith",
          visibleAccountNames: ["jane.smith"],
          listedUsernames: nonSyntheticBootstrapAccounts,
        },
        nonSyntheticBootstrapAccounts,
        {
          completeUserList: true,
          expectedSessionUsername: "jane.smith",
          bootstrapUsername: "jane.smith",
        },
      ),
    /unverified bootstrap account identity/u,
  );
});

test("scenario capture allowlist includes every synthetic setup account", async () => {
  const browserRunner = await readFile(
    new URL("./browser-check.mjs", import.meta.url),
    "utf8",
  );
  const setupStart = browserRunner.indexOf(
    "async function createSyntheticSetup(",
  );
  const setupEnd = browserRunner.indexOf(
    "\nasync function assertShell(",
    setupStart,
  );
  assert.ok(
    setupStart >= 0 && setupEnd > setupStart,
    "createSyntheticSetup was not found in browser-check.mjs.",
  );
  const setupSource = browserRunner.slice(setupStart, setupEnd);
  const setupReturnStart = setupSource.indexOf("  return {\n    admin: {");
  assert.ok(
    setupReturnStart >= 0,
    "The createSyntheticSetup account return object was not found.",
  );
  const setupAccountKeys = [
    ...setupSource
      .slice(setupReturnStart)
      .matchAll(/^    (\w+): \{[ \t\n]*username:/gmu),
  ].map((match) => match[1]);
  assert.deepEqual(setupAccountKeys, [
    "admin",
    "pilot",
    "viewer",
    "guideAdmin",
    "disposable",
  ]);
  const captureStart = browserRunner.indexOf(
    "const capture = (name, identity, { namedControl } = {}) => {",
  );
  const captureEnd = browserRunner.indexOf(
    "\n  const waitHeading =",
    captureStart,
  );
  assert.ok(
    captureStart >= 0 && captureEnd > captureStart,
    "The scenario-level capture helper was not found in browser-check.mjs.",
  );
  const captureSource = browserRunner.slice(captureStart, captureEnd);
  const allowlistMatch = captureSource.match(
    /syntheticUsernames:\s*\[([\s\S]*?)\]/u,
  );
  assert.ok(
    allowlistMatch,
    "The scenario-level capture allowlist was not found in browser-check.mjs.",
  );
  const allowlist = [
    ...allowlistMatch[1].matchAll(/setup\.([A-Za-z0-9_]+)\.username/gu),
  ].map((match) => `setup.${match[1]}.username`);
  assert.deepEqual(
    [...allowlist].sort(),
    setupAccountKeys.map((key) => `setup.${key}.username`).sort(),
    "The scenario-level capture allowlist must include every synthetic setup account.",
  );
});

test("runtime capture identity arguments reject punctuation outside the six synthetic full-view exceptions", () => {
  const fullViewNames = [...FULL_APPLICATION_CAPTURE_NAMES];
  const fullViews = CAPTURE_INVENTORY.filter(
    (capture) => capture.scope === "application",
  );
  assert.deepEqual(
    fullViews.map(({ name }) => name),
    fullViewNames,
  );
  const forbiddenCredentials = ["configured-password-fixture"];

  for (const capture of CAPTURE_INVENTORY.filter(
    ({ scope }) => scope !== "application",
  )) {
    const args = createCapturePrivacyArguments(
      capture.scope,
      "admin",
      forbiddenCredentials,
      capture.name,
    );
    assert.deepEqual(args.forbiddenIdentities, ["admin"]);
    for (const visibleText of [
      "synthetic-record (admin)",
      "synthetic-record admin,",
    ]) {
      assert.throws(
        () =>
          assertSafeCaptureText(
            capture.name,
            visibleText,
            "synthetic-record",
            args.forbiddenCredentials,
            args.forbiddenIdentities,
          ),
        /forbidden account identity/u,
      );
    }
    assert.doesNotThrow(() =>
      assertSafeCaptureText(
        capture.name,
        "synthetic-record administrator ADMIN PILOT VIEWER",
        "synthetic-record",
        args.forbiddenCredentials,
        args.forbiddenIdentities,
      ),
    );
  }

  const syntheticUsernames = [
    "admin",
    "synthetic-run-pilot",
    "synthetic-run-viewer",
  ];
  const accountProbe = {
    sessionUsername: "admin",
    visibleAccountNames: ["admin"],
    listedUsernames: syntheticUsernames,
    assignmentUsernames: ["synthetic-run-pilot"],
  };
  for (const capture of fullViews) {
    const args = createCapturePrivacyArguments(
      capture.scope,
      "admin",
      forbiddenCredentials,
      capture.name,
    );
    assert.deepEqual(args.forbiddenIdentities, []);
    assert.equal(args.forbiddenCredentials, forbiddenCredentials);
    assert.doesNotThrow(() =>
      assertSafeCaptureText(
        capture.name,
        "synthetic-record (admin), ADMIN PILOT VIEWER",
        "synthetic-record",
        args.forbiddenCredentials,
        args.forbiddenIdentities,
      ),
    );
    assert.doesNotThrow(() =>
      assertSyntheticApplicationAccounts(
        capture.name,
        accountProbe,
        syntheticUsernames,
        {
          completeUserList: capture.route === "/users",
          expectedSessionUsername: "admin",
          bootstrapUsername: "admin",
        },
      ),
    );
  }
});

test("backup warning capture is a safe workspace crop and excludes configured account identity", () => {
  const backup = CAPTURE_INVENTORY.find(
    ({ name }) => name === "admin-data-transfer-desktop",
  );
  assert.ok(backup);
  assert.equal(backup.scope, "safe");
  assert.deepEqual(backup.crop, [".backup-warning"]);
  assert.equal(FULL_APPLICATION_CAPTURE_NAMES.includes(backup.name), false);

  const privacy = createCapturePrivacyArguments(
    backup.scope,
    "configured-admin",
    ["configured-password-fixture"],
    backup.name,
  );
  assert.deepEqual(privacy.forbiddenIdentities, ["configured-admin"]);
  assert.throws(
    () =>
      assertSafeCaptureText(
        backup.name,
        "Sensitive backup warning for configured-admin",
        "configured-admin",
        privacy.forbiddenCredentials,
        privacy.forbiddenIdentities,
      ),
    /forbidden account identity/u,
  );
  assert.doesNotThrow(() =>
    assertSafeCaptureText(
      backup.name,
      "Sensitive backup warning: stored password hashes and private history",
      "Sensitive backup warning",
      privacy.forbiddenCredentials,
      privacy.forbiddenIdentities,
    ),
  );
});

test("capture text collection follows rendered adjacency and inspects visible live control text", () => {
  const configuredPassword = "configured-password-fixture";
  const generatedPassword = randomBytes(32).toString("base64url");
  const adminToken = "synthetic-bootstrap-token";
  const forbidden = createForbiddenCaptureText(configuredPassword, adminToken, [
    generatedPassword,
  ]);
  const privacy = createCapturePrivacyArguments(
    "workspace",
    "admin",
    forbidden,
  );
  const cases = [
    {
      markup:
        '<p><span data-visible style="display:inline-block">synthetic-record configured-password</span><strong data-visible style="display:inline-block">-fixture</strong></p>',
      rejected: true,
    },
    {
      markup: `<p><span data-visible>synthetic-record ${generatedPassword.slice(0, 16)}</span><strong data-visible>${generatedPassword.slice(16)}</strong></p>`,
      rejected: true,
    },
    {
      markup:
        '<p><span data-visible>synthetic-record</span><input data-visible value="ordinary initial value"></p>',
      setValue: (document) => {
        document.querySelector("input").value = configuredPassword;
      },
      rejected: true,
    },
    {
      markup:
        "<p><span data-visible>synthetic-record</span><textarea data-visible>ordinary initial value</textarea></p>",
      setValue: (document) => {
        document.querySelector("textarea").value = generatedPassword;
      },
      rejected: true,
    },
    ...["inline-flex", "flex", "inline-grid", "grid"].map(
      (containerDisplay) => ({
        markup: splitCaptureMarkup(configuredPassword, { containerDisplay }),
        rejected: true,
      }),
    ),
    ...[configuredPassword, generatedPassword, adminToken].flatMap(
      (credential) =>
        ["inline-flex", "flex", "inline-grid"]
          .map((containerDisplay) => ({
            markup: splitCaptureMarkup(credential, { containerDisplay }),
            rejected: true,
          }))
          .concat(
            ["inline-flex", "flex", "inline-grid"].map((containerDisplay) => ({
              markup: splitCaptureMarkup(credential, {
                containerDisplay,
                firstHeight: 16,
                secondTop: 8,
                secondHeight: 18,
              }),
              rejected: true,
            })),
          ),
    ),
    {
      markup: splitCaptureMarkup("ordinary label", {
        containerDisplay: "inline-flex",
        firstHeight: 16,
        secondTop: 8,
        secondHeight: 18,
      }),
      rejected: false,
      ordinaryText: true,
    },
    {
      markup: splitCaptureMarkup(configuredPassword, { secondLeft: 130 }),
      rejected: false,
      separated: true,
    },
    {
      markup: splitCaptureMarkup(configuredPassword, {
        firstWidth: 340,
        secondLeft: 350,
        firstHeight: 16,
        secondTop: 8,
        secondHeight: 18,
      }),
      rejected: true,
    },
    {
      markup: splitCaptureMarkup(configuredPassword, {
        secondLeft: 10,
        secondTop: 35,
      }),
      rejected: false,
      separated: true,
    },
  ];
  for (const { markup, setValue, rejected, separated, ordinaryText } of cases) {
    const dom = captureDom(markup);
    try {
      setValue?.(dom.window.document);
      const visibleText = collectVisibleCaptureText(
        dom.window.document,
        [dom.window.document.querySelector("main")],
        { left: 0, top: 0, right: 400, bottom: 300 },
      );
      if (rejected) {
        assert.throws(
          () =>
            assertSafeCaptureText(
              "admin-users-access-desktop",
              visibleText,
              "synthetic-record",
              privacy.forbiddenCredentials,
              privacy.forbiddenIdentities,
            ),
          /forbidden credential/u,
        );
      } else {
        assert.doesNotThrow(() =>
          assertSafeCaptureText(
            "admin-users-access-desktop",
            visibleText,
            "synthetic-record",
            privacy.forbiddenCredentials,
            privacy.forbiddenIdentities,
          ),
        );
        if (separated)
          assert.equal(visibleText.includes(configuredPassword), false);
        if (ordinaryText)
          assert.equal(visibleText.includes("ordinary label"), true);
      }
    } finally {
      dom.window.close();
    }
  }

  for (const credential of [
    configuredPassword,
    generatedPassword,
    adminToken,
  ]) {
    for (const type of ["button", "submit", "reset"]) {
      const controls = captureDom(
        `<p data-visible>synthetic-record</p><input data-visible data-left="10" data-width="900" type="${type}" value="ordinary label">`,
      );
      try {
        controls.window.document.querySelector("input").value = credential;
        const visibleText = collectVisibleCaptureText(
          controls.window.document,
          [controls.window.document.querySelector("main")],
          { left: 0, top: 0, right: 400, bottom: 300 },
        );
        assert.equal(visibleText.includes(credential), true);
        assert.throws(
          () =>
            assertSafeCaptureText(
              "admin-users-access-desktop",
              visibleText,
              "synthetic-record",
              privacy.forbiddenCredentials,
              privacy.forbiddenIdentities,
            ),
          /forbidden credential/u,
        );
      } finally {
        controls.window.close();
      }
    }
  }

  const controls = captureDom(
    "<p data-visible>Synthetic record</p>" +
      '<input data-visible type="text" value="Synthetic note">' +
      "<textarea data-visible>Ordinary viewer annotation</textarea>" +
      '<input data-visible type="date" value="2025-11-14">' +
      '<input data-visible type="datetime-local" value="2025-11-14T12:30">' +
      '<input data-visible type="number" value="42">' +
      '<input data-visible type="button" value="Ordinary action">' +
      '<input data-visible type="submit" value="Ordinary submit">' +
      '<input data-visible type="reset" value="Ordinary reset">' +
      '<input data-visible type="hidden" value="configured-password-fixture">' +
      '<input data-visible type="checkbox" value="configured-password-fixture">' +
      '<input data-visible type="radio" value="configured-password-fixture">' +
      '<input data-visible type="image" value="configured-password-fixture">' +
      '<input data-visible type="file" value="configured-password-fixture">' +
      '<input data-visible type="color" value="#ffffff">' +
      '<input data-visible type="range" value="50">' +
      '<input data-visible data-left="500" type="button" value="configured-password-fixture">',
  );
  try {
    const visibleText = collectVisibleCaptureText(
      controls.window.document,
      [controls.window.document.querySelector("main")],
      { left: 0, top: 0, right: 400, bottom: 300 },
    );
    for (const label of [
      "Synthetic note",
      "Ordinary viewer annotation",
      "2025-11-14",
      "2025-11-14T12:30",
      "42",
      "Ordinary action",
      "Ordinary submit",
      "Ordinary reset",
    ]) {
      assert.equal(visibleText.includes(label), true);
    }
    assert.equal(visibleText.includes(configuredPassword), false);
    assert.doesNotThrow(() =>
      assertSafeCaptureText(
        "admin-users-access-desktop",
        visibleText,
        "Synthetic record",
        privacy.forbiddenCredentials,
        privacy.forbiddenIdentities,
      ),
    );
  } finally {
    controls.window.close();
  }
});

test("safe-scope capture preflight inspects DOM gap text inside the written region union", () => {
  const identity = "synthetic-safe-region-identity";
  const forbidden = "synthetic-forbidden-bootstrap-account";
  const privacy = createCapturePrivacyArguments(
    "safe",
    forbidden,
    [],
    "admin-maintenance-record",
  );
  const dom = captureDom(
    `<p data-visible data-left="10" data-top="10" data-width="200" data-height="20">${identity}</p>` +
      '<p data-visible data-left="10" data-top="40" data-width="200" data-height="20">' +
      `${forbidden}</p>` +
      '<p data-visible data-left="10" data-top="70" data-width="200" data-height="20">trailing crop text</p>',
  );
  try {
    const crops = [...dom.window.document.querySelectorAll("p")];
    const [cropFirst, , cropLast] = crops;
    const regionBounds = { left: 10, top: 10, right: 210, bottom: 90 };
    const narrowText = collectVisibleCaptureText(
      dom.window.document,
      [cropFirst, cropLast],
      regionBounds,
    );
    assert.equal(
      narrowText.includes(forbidden),
      false,
      "roots limited to the crop elements cannot see gap text between them",
    );
    const fullText = collectVisibleCaptureText(
      dom.window.document,
      [dom.window.document.body],
      regionBounds,
    );
    assert.equal(fullText.includes(forbidden), true);
    assert.throws(
      () =>
        assertSafeCaptureText(
          "admin-maintenance-record",
          fullText,
          identity,
          privacy.forbiddenCredentials,
          privacy.forbiddenIdentities,
        ),
      /forbidden account identity/u,
    );
  } finally {
    dom.window.close();
  }
});

test("safe-scope capture preflight inspects teleported overlays outside the crop elements", () => {
  const identity = "synthetic-safe-region-identity";
  const forbidden = "synthetic-forbidden-bootstrap-account";
  const privacy = createCapturePrivacyArguments(
    "safe",
    forbidden,
    [],
    "admin-maintenance-record",
  );
  const dom = captureDom(
    `<p data-visible data-left="10" data-top="10" data-width="200" data-height="20">${identity}</p>`,
  );
  try {
    const cropElement = dom.window.document.querySelector("p");
    const main = dom.window.document.querySelector("main");
    dom.window.document.body.insertAdjacentHTML(
      "beforeend",
      `<div data-visible data-left="10" data-top="40" data-width="200" data-height="20">${forbidden}</div>`,
    );
    const regionBounds = { left: 10, top: 10, right: 210, bottom: 60 };
    const cropOnlyText = collectVisibleCaptureText(
      dom.window.document,
      [cropElement],
      regionBounds,
    );
    assert.equal(
      cropOnlyText.includes(forbidden),
      false,
      "a crop-rooted walk cannot see a teleported overlay outside the crop element",
    );
    const mainOnlyText = collectVisibleCaptureText(
      dom.window.document,
      [main],
      regionBounds,
    );
    assert.equal(
      mainOnlyText.includes(forbidden),
      false,
      "a main-rooted walk cannot see an overlay teleported to document.body",
    );
    const fullText = collectVisibleCaptureText(
      dom.window.document,
      [dom.window.document.body],
      regionBounds,
    );
    assert.equal(fullText.includes(forbidden), true);
    assert.throws(
      () =>
        assertSafeCaptureText(
          "admin-maintenance-record",
          fullText,
          identity,
          privacy.forbiddenCredentials,
          privacy.forbiddenIdentities,
        ),
      /forbidden account identity/u,
    );
  } finally {
    dom.window.close();
  }
});

test("safe-scope capture preflight excludes text positioned outside the written clip", () => {
  const identity = "synthetic-safe-region-identity";
  const forbidden = "synthetic-forbidden-bootstrap-account";
  const privacy = createCapturePrivacyArguments(
    "safe",
    forbidden,
    [],
    "admin-maintenance-record",
  );
  const dom = captureDom(
    `<p data-visible data-left="10" data-top="10" data-width="200" data-height="20">${identity}</p>` +
      '<p data-visible data-left="10" data-top="500" data-width="200" data-height="20">' +
      `${forbidden}</p>`,
  );
  try {
    const regionBounds = { left: 10, top: 10, right: 210, bottom: 30 };
    const text = collectVisibleCaptureText(
      dom.window.document,
      [dom.window.document.body],
      regionBounds,
    );
    assert.equal(text.includes(forbidden), false);
    assert.equal(text.includes(identity), true);
    assert.doesNotThrow(() =>
      assertSafeCaptureText(
        "admin-maintenance-record",
        text,
        identity,
        privacy.forbiddenCredentials,
        privacy.forbiddenIdentities,
      ),
    );
  } finally {
    dom.window.close();
  }
});

test("safe-scope capture preflight excludes hidden content positioned inside the written clip", () => {
  const identity = "synthetic-safe-region-identity";
  const forbidden = "synthetic-forbidden-bootstrap-account";
  const privacy = createCapturePrivacyArguments(
    "safe",
    forbidden,
    [],
    "admin-maintenance-record",
  );
  const dom = captureDom(
    `<p data-visible data-left="10" data-top="10" data-width="200" data-height="20">${identity}</p>` +
      '<p data-visible style="display:none" data-left="10" data-top="40" data-width="200" data-height="20">' +
      `${forbidden}</p>`,
  );
  try {
    const regionBounds = { left: 10, top: 10, right: 210, bottom: 60 };
    const text = collectVisibleCaptureText(
      dom.window.document,
      [dom.window.document.body],
      regionBounds,
    );
    assert.equal(text.includes(forbidden), false);
    assert.equal(text.includes(identity), true);
    assert.doesNotThrow(() =>
      assertSafeCaptureText(
        "admin-maintenance-record",
        text,
        identity,
        privacy.forbiddenCredentials,
        privacy.forbiddenIdentities,
      ),
    );
  } finally {
    dom.window.close();
  }
});

test("inline-flex credentials and visible input labels fail closed without replacing prior output", async () => {
  const temporaryDir = await mkdtemp(
    path.join(os.tmpdir(), "flightlog-guide-collector-"),
  );
  const outputDir = path.join(temporaryDir, "user-guide");
  const configuredPassword = "configured-password-fixture";
  const generatedPassword = randomBytes(32).toString("base64url");
  const adminToken = "synthetic-bootstrap-token";
  const forbidden = createForbiddenCaptureText(configuredPassword, adminToken, [
    generatedPassword,
  ]);
  const privacy = createCapturePrivacyArguments(
    "workspace",
    "admin",
    forbidden,
  );
  const cases = [
    ...[configuredPassword, generatedPassword, adminToken].flatMap(
      (credential) => [
        { markup: splitCaptureMarkup(credential) },
        ...["inline-flex", "flex", "inline-grid"].map((containerDisplay) => ({
          markup: splitCaptureMarkup(credential, {
            containerDisplay,
            firstHeight: 16,
            secondTop: 8,
            secondHeight: 18,
          }),
        })),
      ],
    ),
    ...[configuredPassword, generatedPassword, adminToken].flatMap(
      (credential) =>
        ["button", "submit", "reset"].map((type) => ({
          markup: `<p data-visible>synthetic-record</p><input data-visible data-left="10" data-width="900" type="${type}" value="ordinary label">`,
          setValue: (document) => {
            document.querySelector("input").value = credential;
          },
        })),
    ),
  ];

  try {
    await mkdir(path.join(outputDir, "assets"), { recursive: true });
    await writeFile(
      path.join(outputDir, "index.md"),
      "# Previous complete guide\n",
    );
    await writeFile(
      path.join(outputDir, "assets", "prior.png"),
      Buffer.from([1, 2, 3, 4]),
    );
    const before = await snapshotTree(outputDir);
    for (const { markup, setValue } of cases) {
      const dom = captureDom(markup);
      try {
        setValue?.(dom.window.document);
        await assert.rejects(
          generateAtomically(outputDir, async (stageDir) => {
            await writeFile(
              path.join(stageDir, "index.md"),
              "# Incomplete guide\n",
            );
            const visibleText = collectVisibleCaptureText(
              dom.window.document,
              [dom.window.document.querySelector("main")],
              { left: 0, top: 0, right: 400, bottom: 300 },
            );
            assertSafeCaptureText(
              "admin-users-access-desktop",
              visibleText,
              "synthetic-record",
              privacy.forbiddenCredentials,
              privacy.forbiddenIdentities,
            );
          }),
          /forbidden credential/u,
        );
        assert.deepEqual(await snapshotTree(outputDir), before);
      } finally {
        dom.window.close();
      }
    }
  } finally {
    await rm(temporaryDir, { recursive: true, force: true });
  }
});

test("runtime capture guard rejects punctuated and embedded configured and generated credentials", () => {
  const configuredPassword = "configured-password-fixture";
  const adminToken = "synthetic-bootstrap-token";
  const generatedPassword = randomBytes(32).toString("base64url");
  const forbidden = createForbiddenCaptureText(configuredPassword, adminToken, [
    generatedPassword,
  ]);

  assert.equal(forbidden.includes(configuredPassword), true);
  assert.equal(forbidden.includes(adminToken), true);
  assert.equal(forbidden.includes(generatedPassword), true);
  for (const credential of [
    configuredPassword,
    generatedPassword,
    adminToken,
  ]) {
    for (const visibleText of [
      `synthetic-viewer (${credential}), role selector`,
      `synthetic-viewer prefix${credential}suffix role selector`,
    ]) {
      assert.throws(
        () =>
          assertSafeCaptureText(
            "admin-users-access-desktop",
            visibleText,
            "synthetic-viewer",
            forbidden,
          ),
        /forbidden credential/u,
      );
    }
  }
  assert.doesNotThrow(() =>
    assertSafeCaptureText(
      "admin-users-access-desktop",
      "synthetic-bootstrap synthetic-viewer PILOT VIEWER ADMIN role selector",
      "synthetic-viewer",
      forbidden,
      ["non-synthetic-member"],
    ),
  );
  assert.throws(
    () =>
      assertSafeCaptureText(
        "admin-users-access-desktop",
        "synthetic-viewer non-synthetic-member role selector",
        "synthetic-viewer",
        forbidden,
        ["non-synthetic-member"],
      ),
    /forbidden account identity/u,
  );
});

test("tile-policy failures retain bounded redacted evidence and preserve guide cleanup", async (context) => {
  for (const mode of ["assertion", "earlier journey failure"]) {
    await context.test(mode, async () => {
      const temporaryDir = await mkdtemp(
        path.join(os.tmpdir(), "flightlog-tile-failure-"),
      );
      const outputDir = path.join(temporaryDir, "user-guide");
      const evidenceDir =
        mode === "assertion" ? path.join(temporaryDir, "evidence") : undefined;
      const reported = [];
      const cleaned = [];
      const cdp = syntheticMapCdp();
      const { observation, browser, privacyScope } = syntheticMapBrowser();
      const secrets = [
        "tile-url-user-secret",
        "tile-url-password-secret",
        "tile-query-key-secret",
        "tile-query-value-secret",
        "tile-fragment-secret",
        "referrer-user-secret",
        "referrer-password-secret",
        "referrer-query-key-secret",
        "referrer-query-value-secret",
        "referrer-fragment-secret",
        "authorization-value-secret",
        "cookie-value-secret",
        "initiator-query-secret",
        "console-message-secret",
        "geocoding-query-key-secret",
        "geocoding-query-value-secret",
      ];
      const request = {
        url: `https://${secrets[0]}:${secrets[1]}@tile.openstreetmap.org/19/9999999/2.png?${secrets[2]}=${secrets[3]}#${secrets[4]}`,
        method: "POST",
        headers: {
          Referer: `http://${secrets[5]}:${secrets[6]}@127.0.0.1:5173/airfields?${secrets[7]}=${secrets[8]}#${secrets[9]}`,
          Authorization: `Bearer ${secrets[10]}`,
          Cookie: `session=${secrets[11]}`,
        },
      };
      let fixture;
      let capturedEvidence;
      try {
        await mkdir(path.join(outputDir, "assets"), { recursive: true });
        await writeFile(path.join(outputDir, "index.md"), "# Previous guide\n");
        await writeFile(path.join(outputDir, "assets", "prior.png"), "prior");
        const before = await snapshotTree(outputDir);
        const adapters = {
          loadConfig: async () => ({
            adminUsername: "synthetic-admin",
            adminPassword: "synthetic-password",
          }),
          findBrowser: async () => "/synthetic/chrome",
          checkPort: async () => {},
          startService: async (name) => ({
            cleanup: async () => cleaned.push(name),
          }),
          waitForService: async () => {},
          startBrowser: async () => ({
            ...browser,
            cleanup: async () => cleaned.push("browser"),
          }),
          async runScenarios(activeBrowser, _config, signal, report) {
            fixture = await startSyntheticTileFixture(cdp, activeBrowser);
            let reachedPolicy = false;
            await withSyntheticTilePolicyDiagnostics(
              {
                browser: activeBrowser,
                fixtures: () => [fixture],
                stopFixture: () => fixture.stop(),
                didReachPolicyCheck: () => reachedPolicy,
                consoleStart: 0,
                readGeolocation: async () => 0,
                evidenceDir,
                report,
                signal,
                onEvidence: (evidence) => {
                  capturedEvidence = evidence;
                },
              },
              async () => {
                // The Network event arrives after Fetch pauses the request.
                cdp.pause({
                  requestId: "fetch-1",
                  networkId: "network-1",
                  request,
                });
                observation.requestWillBeSent({
                  requestId: "network-1",
                  request,
                  initiator: {
                    type: "script",
                    url: `http://127.0.0.1:5173/src/map.js?${secrets[12]}`,
                  },
                });
                await Promise.resolve();
                observation.responseReceived({
                  requestId: "network-1",
                  response: { status: 400 },
                });
                observation.loadingFailed({
                  requestId: "network-1",
                  canceled: true,
                  blockedReason: "inspector",
                });
                observation.consoleEntry({
                  source: "network",
                  level: "error",
                  url: request.url,
                  text: `Failed to load resource: the server responded with a status of 400 ${secrets[13]}`,
                });
                observation.consoleEntry({
                  source: "console-api",
                  level: "error",
                  url: `http://127.0.0.1:5173/src/map.js?${secrets[12]}`,
                  text: secrets[13],
                });
                observation.requestWillBeSent({
                  requestId: "geocode-1",
                  request: {
                    url: `https://nominatim.openstreetmap.org/search?${secrets[14]}=${secrets[15]}`,
                    method: "GET",
                  },
                  initiator: { type: "parser" },
                });
                observation.responseReceived({
                  requestId: "geocode-1",
                  response: { status: 403 },
                });
                observation.loadingFinished({ requestId: "geocode-1" });
                if (mode === "earlier journey failure")
                  throw new Error("Synthetic map wait failed before the policy assertion.");
                reachedPolicy = true;
                assertSyntheticTilePolicy({
                  browser: activeBrowser,
                  fixtures: [fixture],
                });
              },
            );
          },
        };
        await assert.rejects(
          generateAtomically(outputDir, async () => {
            await executeBrowserChecks({
              adapters,
              report: (message) => reported.push(message),
            });
          }),
          mode === "assertion"
            ? /synthetic OSM host\/path\/referrer policy/u
            : /Synthetic map wait failed before the policy assertion/u,
        );
        assert.deepEqual(await snapshotTree(outputDir), before);
        assert.deepEqual((await readdir(outputDir)).sort(), ["assets", "index.md"]);
        assert.deepEqual(cleaned, ["browser", "frontend", "backend"]);
        assert.deepEqual(privacyScope, [true, true, false, false]);
        assert.equal(
          cdp.calls.find((call) => call.method === "Fetch.fulfillRequest")
            ?.responseCode,
          400,
        );
        assert.deepEqual(
          cdp.calls.slice(-2).map((call) => call.method),
          ["unsubscribe", "Fetch.disable"],
        );

        const prefix = "Synthetic OSM tile-policy failure evidence: ";
        const line = reported.find((message) => message.startsWith(prefix));
        assert.ok(line, "The failure must be reported even without an evidence directory.");
        const trace = JSON.parse(line.slice(prefix.length));
        assert.deepEqual(capturedEvidence, trace);
        if (evidenceDir) {
          assert.deepEqual(
            JSON.parse(
              await readFile(
                path.join(evidenceDir, "feature-t9-tile-policy-failure.json"),
                "utf8",
              ),
            ),
            trace,
          );
        } else {
          assert.deepEqual(await readdir(temporaryDir), ["user-guide"]);
        }
        assert.equal(trace.fixtureViolationCount, 1);
        assert.equal(trace.browserViolationCount, 1);
        assert.equal(trace.geocodingRequestCount, 1);
        assert.equal(trace.geolocationCalls, 0);
        const rejected = trace.fixtureViolations[0];
        assert.deepEqual(rejected.reasons, [
          "query",
          "fragment",
          "method",
          "x-range",
          "credentials",
          "referrer",
        ]);
        assert.equal(rejected.fixtureResponseStatus, 400);
        assert.equal(rejected.fulfillment, "fulfilled");
        assert.equal(rejected.request.requestNumber, 1);
        assert.equal(rejected.request.method, "POST");
        assert.equal(rejected.request.host, "tile.openstreetmap.org");
        assert.equal(rejected.request.hostValid, true);
        assert.equal(rejected.request.pathValid, false);
        assert.equal(rejected.request.xValid, false);
        assert.equal(rejected.request.queryPresent, true);
        assert.equal(rejected.request.urlCredentialsPresent, true);
        assert.equal(rejected.request.referrer.origin, "http://127.0.0.1:5173");
        assert.equal(rejected.request.referrer.path, "/airfields");
        assert.equal(rejected.request.referrer.originValid, true);
        assert.equal(rejected.request.referrer.pathValid, false);
        assert.equal(rejected.request.referrer.queryPresent, true);
        assert.deepEqual(rejected.request.credentialHeaders, {
          authorization: true,
          cookie: true,
        });
        assert.deepEqual(rejected.request.initiator, { type: "script" });
        assert.equal(rejected.request.responseStatus, 400);
        assert.equal(rejected.request.completion, "failed");
        assert.equal(rejected.request.canceled, true);
        assert.equal(rejected.request.blockedReasonPresent, true);
        assert.equal(trace.geocodingRequests[0].path, "/search");
        assert.equal(trace.geocodingRequests[0].queryPresent, true);
        assert.equal(trace.geocodingRequests[0].responseStatus, 403);
        assert.equal(trace.geocodingRequests[0].completion, "finished");
        assert.deepEqual(trace.consoleFindings.map((item) => item.messageKind), [
          "http-error",
          "other",
        ]);

        const retained = JSON.stringify({
          trace,
          reported,
          tileRequests: browser.tileRequests,
          geocodingRequests: browser.geocodingRequests,
          responses: fixture.responses,
          violations: fixture.violations,
        });
        for (const secret of secrets) assert.equal(retained.includes(secret), false);
      } finally {
        await rm(temporaryDir, { recursive: true, force: true });
      }
    });
  }
});

test("tile-policy violations before or after the assertion fail the scenario and runner", async (context) => {
  const cases = [
    { name: "before assertion", timing: "before" },
    { name: "after assertion", timing: "after", rejectedCount: 14 },
    { name: "during fixture cleanup", timing: "cleanup" },
    {
      name: "earlier journey error and failed fixture cleanup",
      timing: "after",
      earlierError: true,
      failDisable: true,
    },
    {
      name: "earlier journey error and failed owned cleanup",
      timing: "after",
      earlierError: true,
      failOwnedCleanup: true,
    },
    {
      name: "failed owned cleanup after valid tiles",
      timing: "none",
      failOwnedCleanup: true,
    },
    { name: "valid tiles", timing: "none" },
  ];

  for (const fixtureCase of cases) {
    await context.test(fixtureCase.name, async () => {
      const evidenceDir = await mkdtemp(
        path.join(os.tmpdir(), "flightlog-late-tile-policy-"),
      );
      const { observation, browser, privacyScope } = syntheticMapBrowser();
      const cdp = syntheticMapCdp({ failDisable: fixtureCase.failDisable });
      const reported = [];
      const cleaned = [];
      const events = [];
      let aggregateEvidence;
      let fixtureEvidence;
      let assertionError;
      let scenarioError;
      const earlierError = new Error("The earlier synthetic map wait failed.");
      const rejectedCount = fixtureCase.rejectedCount ?? 1;
      const emitTile = (number, rejected) => {
        const requestId = `network-${number}`;
        const request = {
          url:
            "https://tile.openstreetmap.org/1/1/0.png" +
            (rejected ? "?private-query-key=private-query-value" : ""),
          method: "GET",
          headers: { Referer: "http://127.0.0.1:5173/" },
        };
        events.push(rejected ? "rejected request" : "valid request");
        observation.requestWillBeSent({
          requestId,
          request,
          initiator: { type: "script" },
        });
        cdp.pause({ requestId: `fetch-${number}`, networkId: requestId, request });
        observation.responseReceived({
          requestId,
          response: { status: rejected ? 400 : 200 },
        });
        observation.loadingFinished({ requestId });
      };
      const emitRejectedTiles = () => {
        for (let index = 0; index < rejectedCount; index += 1)
          emitTile(index + 1, true);
      };
      const adapters = {
        loadConfig: async () => ({
          adminUsername: "synthetic-admin",
          adminPassword: "synthetic-password",
        }),
        findBrowser: async () => "/synthetic/chrome",
        checkPort: async () => {},
        startService: async (name) => ({
          cleanup: async () => {
            cleaned.push(name);
            if (fixtureCase.failOwnedCleanup && name === "frontend")
              throw new Error("Synthetic owned cleanup failure.");
          },
        }),
        waitForService: async () => {},
        startBrowser: async () => ({
          ...browser,
          cleanup: async () => cleaned.push("browser"),
        }),
        async runScenarios(activeBrowser, _config, signal, report) {
          activeBrowser.recordSyntheticTileFixtureFailure =
            createSyntheticTileFixtureFailureRecorder({
              browser: activeBrowser,
              evidenceDir,
              report,
              signal,
              readGeolocation: async () => 0,
              onEvidence: (evidence) => {
                fixtureEvidence = evidence;
              },
            });
          const fixture = await startSyntheticTileFixture(cdp, activeBrowser);
          let reachedPolicy = false;
          try {
            await withSyntheticTilePolicyDiagnostics(
              {
                browser: activeBrowser,
                fixtures: () => [fixture],
                stopFixture: async () => {
                  events.push("fixture cleanup");
                  if (fixtureCase.timing === "cleanup") emitRejectedTiles();
                  await fixture.stop();
                },
                didReachPolicyCheck: () => reachedPolicy,
                consoleStart: 0,
                readGeolocation: async () => 0,
                evidenceDir,
                report,
                signal,
                onEvidence: (evidence) => {
                  aggregateEvidence = evidence;
                },
              },
              async () => {
                emitTile(0, false);
                if (fixtureCase.timing === "before") emitRejectedTiles();
                reachedPolicy = true;
                events.push("policy assertion");
                try {
                  assertSyntheticTilePolicy({
                    browser: activeBrowser,
                    fixtures: [fixture],
                  });
                } catch (error) {
                  assertionError = error;
                  throw error;
                }
                await Promise.resolve();
                if (fixtureCase.timing === "after") emitRejectedTiles();
                if (fixtureCase.earlierError) throw earlierError;
              },
            );
            report("ADMIN: synthetic tile scenario: PASS");
          } catch (error) {
            scenarioError = error;
            report("ADMIN: synthetic tile scenario: FAIL");
            throw error;
          }
        },
      };

      try {
        let runnerError;
        try {
          await executeBrowserChecks({
            adapters,
            report: (message) => reported.push(message),
          });
        } catch (error) {
          runnerError = error;
        }
        assert.deepEqual(cleaned, ["browser", "frontend", "backend"]);
        assert.deepEqual(privacyScope, [true, true, false, false]);
        assert.equal(
          cdp.calls.filter((call) => call.method === "Fetch.disable").length,
          1,
        );
        if (fixtureCase.timing === "none") {
          assert.ok(reported.includes("ADMIN: synthetic tile scenario: PASS"));
          if (fixtureCase.failOwnedCleanup) {
            assert.match(runnerError.message, /failed to clean up/u);
            assert.equal(reported.includes("Browser checks: PASS"), false);
          } else {
            assert.equal(runnerError, undefined);
            assert.ok(reported.includes("Browser checks: PASS"));
          }
          assert.equal(aggregateEvidence, undefined);
          assert.equal(fixtureEvidence, undefined);
          return;
        }

        assert.ok(runnerError instanceof Error);
        assert.equal(runnerError, scenarioError);
        assert.ok(reported.includes("ADMIN: synthetic tile scenario: FAIL"));
        assert.equal(reported.includes("Browser checks: PASS"), false);
        if (fixtureCase.earlierError) assert.equal(runnerError, earlierError);
        else if (fixtureCase.timing === "before")
          assert.equal(runnerError, assertionError);
        else
          assert.match(runnerError.message, /synthetic OSM host\/path\/referrer policy/u);
        if (fixtureCase.timing === "before")
          assert.ok(events.indexOf("rejected request") < events.indexOf("policy assertion"));
        else
          assert.ok(events.indexOf("rejected request") > events.indexOf("policy assertion"));
        if (fixtureCase.failOwnedCleanup)
          assert.ok(reported.some((message) => message.includes("failed to clean up")));
        if (fixtureCase.timing === "cleanup")
          assert.ok(events.indexOf("rejected request") > events.indexOf("fixture cleanup"));

        assert.equal(aggregateEvidence.fixtureViolationCount, rejectedCount);
        assert.equal(fixtureEvidence.fixtureViolationCount, rejectedCount);
        assert.equal(aggregateEvidence.fixtureViolations.length, Math.min(rejectedCount, 12));
        assert.equal(fixtureEvidence.fixtureViolations.length, Math.min(rejectedCount, 12));
        assert.equal(aggregateEvidence.fixtureViolations[0].fixtureResponseStatus, 400);
        for (const filename of [
          "feature-t9-tile-policy-failure.json",
          "feature-t9-tile-policy-failure-fixture-1.json",
        ]) {
          const retained = await readFile(path.join(evidenceDir, filename), "utf8");
          const trace = JSON.parse(retained);
          assert.equal(trace.fixtureViolationCount, rejectedCount);
          assert.equal(trace.entryLimit, 12);
          assert.equal(retained.includes("private-query"), false);
          assert.ok(JSON.stringify(trace).length < 25_000);
          assert.ok(Buffer.byteLength(retained) < 60_000);
        }
        assert.equal(reported.join("\n").includes("private-query"), false);
      } finally {
        await rm(evidenceDir, { recursive: true, force: true });
      }
    });
  }
});

test("tile-policy diagnostics retain the existing checks and bound rejected requests", async (context) => {
  const valid = {
    url: "https://tile.openstreetmap.org/1/1/0.png",
    method: "GET",
    headers: { Referer: "http://127.0.0.1:5173/" },
  };
  const cases = [
    { name: "host", request: { ...valid, url: "http://tile.openstreetmap.org/1/1/0.png" }, reason: "host" },
    { name: "unknown host", request: { ...valid, url: "https://host-secret.invalid/1/1/0.png" }, reason: "host" },
    { name: "path shape", request: { ...valid, url: "https://tile.openstreetmap.org/path-secret" }, reason: "path-shape" },
    { name: "zoom", request: { ...valid, url: "https://tile.openstreetmap.org/20/1/0.png" }, reason: "zoom" },
    { name: "x range", request: { ...valid, url: "https://tile.openstreetmap.org/1/2/0.png" }, reason: "x-range" },
    { name: "y range", request: { ...valid, url: "https://tile.openstreetmap.org/1/1/2.png" }, reason: "y-range" },
    { name: "query", request: { ...valid, url: `${valid.url}?query-key-secret=query-value-secret` }, reason: "query" },
    { name: "fragment", request: { ...valid, url: `${valid.url}#fragment-secret` }, reason: "fragment" },
    { name: "method", request: { ...valid, method: "POST" }, reason: "method" },
    { name: "authorization", request: { ...valid, headers: { ...valid.headers, AUTHORIZATION: "header-secret" } }, reason: "credentials" },
    { name: "cookie", request: { ...valid, headers: { ...valid.headers, Cookie: "cookie-secret" } }, reason: "credentials" },
    { name: "missing referrer", request: { ...valid, headers: {} }, reason: "referrer" },
    { name: "referrer path", request: { ...valid, headers: { Referer: "http://127.0.0.1:5173/referrer-path-secret" } }, reason: "referrer" },
    { name: "referrer query", request: { ...valid, headers: { Referer: "http://127.0.0.1:5173/?ref-query-secret=value-secret" } }, reason: "referrer" },
    { name: "referrer origin", request: { ...valid, headers: { Referer: "https://referrer-host-secret.invalid/" } }, reason: "referrer" },
    { name: "malformed referrer", request: { ...valid, headers: { Referer: "invalid-referrer-secret" } }, reason: "invalid-referrer" },
    { name: "malformed URL", request: { ...valid, url: "invalid-url-secret" }, reason: "invalid-url" },
  ];
  for (const { name, request, reason } of cases) {
    await context.test(name, async () => {
      const { observation, browser } = syntheticMapBrowser();
      const cdp = syntheticMapCdp();
      const fixture = await startSyntheticTileFixture(cdp, browser);
      observation.requestWillBeSent({
        requestId: "network",
        request,
        initiator: { type: "script" },
      });
      cdp.pause({ requestId: "fetch", networkId: "network", request });
      await fixture.stop();
      const trace = syntheticTilePolicyFailure({
        browser,
        fixtures: [fixture],
        requireRequests: false,
      });
      assert.ok(trace);
      assert.ok(trace.fixtureViolations[0].reasons.includes(reason));
      assert.equal(
        trace.fixtureViolations[0].fixtureResponseStatus,
        reason.startsWith("invalid-") ? null : 400,
      );
      if (reason.startsWith("invalid-")) {
        assert.equal(trace.fixtureViolations[0].fulfillment, "failed");
        assert.equal(trace.fixtureViolations[0].failRequest, "sent");
      }
      if (name === "unknown host") {
        assert.equal(trace.fixtureViolations[0].request.host, "[redacted]");
        assert.equal(trace.fixtureViolations[0].request.completion, "unavailable");
      }
      if (name === "path shape" || name === "referrer path") {
        const requestEvidence = trace.fixtureViolations[0].request;
        assert.equal(
          name === "path shape" ? requestEvidence.path : requestEvidence.referrer.path,
          "[redacted]",
        );
      }
      const retained = JSON.stringify({ trace, responses: fixture.responses, requests: browser.tileRequests });
      assert.equal(retained.includes("secret"), false);
    });
  }

  await context.test("valid tile and intentional failure retry", async () => {
    const { observation, browser } = syntheticMapBrowser();
    const cdp = syntheticMapCdp();
    const fixture = await startSyntheticTileFixture(cdp, browser, {
      failOnceUrl: valid.url,
    });
    for (const number of [1, 2]) {
      const requestId = `network-${number}`;
      observation.requestWillBeSent({
        requestId,
        request: valid,
        initiator: { type: "parser" },
      });
      cdp.pause({ requestId: `fetch-${number}`, networkId: requestId, request: valid });
      await Promise.resolve();
      observation.responseReceived({
        requestId,
        response: { status: number === 1 ? 503 : 200 },
      });
      observation.loadingFinished({ requestId });
    }
    await fixture.stop();
    await fixture.stop();
    assert.deepEqual(fixture.responses.map((response) => response.status), [503, 200]);
    assert.deepEqual(fixture.violations, []);
    assert.doesNotThrow(() =>
      assertSyntheticTilePolicy({ browser, fixtures: [fixture] }),
    );
    assert.equal(cdp.calls.filter((call) => call.method === "Fetch.disable").length, 1);
  });

  await context.test("browser-only and missing-request failures", () => {
    const { observation, browser } = syntheticMapBrowser();
    assert.equal(
      syntheticTilePolicyFailure({ browser, fixtures: [], requireRequests: false }),
      null,
    );
    assert.equal(
      syntheticTilePolicyFailure({ browser, fixtures: [] }).missingTileRequests,
      true,
    );
    observation.requestWillBeSent({
      requestId: "missing-initiator",
      request: valid,
      initiator: null,
    });
    observation.consoleEntry({
      source: "javascript",
      level: "error",
      url: "http://127.0.0.1:5173/src/map.js",
      text: "private console details",
    });
    const trace = syntheticTilePolicyFailure({ browser, fixtures: [] });
    assert.deepEqual(trace.browserViolations[0].reasons, ["initiator"]);
    assert.deepEqual(trace.browserViolations[0].request.initiator, { type: null });
    assert.equal(trace.browserViolations[0].request.completion, "pending");
    assert.equal(trace.consoleFindings[0].source, "javascript");
    assert.equal(JSON.stringify(trace).includes("private console details"), false);
  });

  await context.test("evidence cap", async () => {
    const { observation, browser } = syntheticMapBrowser();
    const cdp = syntheticMapCdp();
    const fixture = await startSyntheticTileFixture(cdp, browser);
    for (let index = 0; index < 30; index += 1) {
      const request = { ...valid, url: `${valid.url}?private-key=private-value` };
      const requestId = `network-${index}`;
      observation.requestWillBeSent({
        requestId,
        request,
        initiator: { type: "script" },
      });
      cdp.pause({ requestId: `fetch-${index}`, networkId: requestId, request });
      observation.consoleEntry({
        source: "network",
        level: "error",
        url: request.url,
        text: "private-console-value",
      });
      observation.requestWillBeSent({
        requestId: `geocode-${index}`,
        request: {
          url: "https://nominatim.openstreetmap.org/reverse?private-geocode=value",
          method: "GET",
        },
        initiator: { type: "script" },
      });
    }
    await fixture.stop();
    const trace = syntheticTilePolicyFailure({ browser, fixtures: [fixture] });
    assert.equal(trace.fixtureViolationCount, 30);
    assert.equal(trace.browserViolationCount, 30);
    assert.equal(trace.geocodingRequestCount, 30);
    assert.equal(trace.consoleFindingCount, 30);
    assert.equal(trace.entryLimit, 12);
    for (const key of ["fixtureViolations", "browserViolations", "geocodingRequests", "consoleFindings"])
      assert.equal(trace[key].length, 12);
    const retained = JSON.stringify(trace);
    assert.equal(retained.includes("private-"), false);
    assert.ok(retained.length < 25_000);
  });
});

test("tile fixture cleanup failure still reports rejected requests", async () => {
  const { observation, browser, privacyScope } = syntheticMapBrowser();
  const reported = [];
  let captured;
  browser.recordSyntheticTileFixtureFailure =
    createSyntheticTileFixtureFailureRecorder({
      browser,
      report: (message) => reported.push(message),
      readGeolocation: async () => 0,
      onEvidence: (evidence) => {
        captured = evidence;
      },
    });
  const cdp = syntheticMapCdp({ failDisable: true });
  const fixture = await startSyntheticTileFixture(cdp, browser);
  const request = {
    url: "https://tile.openstreetmap.org/1/1/0.png?cleanup-key=cleanup-value",
    method: "GET",
    headers: { Referer: "http://127.0.0.1:5173/" },
  };
  observation.requestWillBeSent({
    requestId: "network",
    request,
    initiator: { type: "parser" },
  });
  cdp.pause({ requestId: "fetch", networkId: "network", request });
  observation.responseReceived({ requestId: "network", response: { status: 400 } });
  observation.loadingFinished({ requestId: "network" });
  await assert.rejects(fixture.stop(), /Synthetic Fetch\.disable failure/u);
  assert.deepEqual(privacyScope, [true, false]);
  assert.equal(captured.fixtureViolations[0].request.completion, "finished");
  assert.equal(reported.length, 1);
  assert.equal(reported[0].includes("cleanup-key"), false);
  assert.equal(reported[0].includes("cleanup-value"), false);
});

test("tile fixture cleanup failure does not wait indefinitely for a stalled response", async () => {
  const { observation, browser, privacyScope } = syntheticMapBrowser();
  let captured;
  browser.recordSyntheticTileFixtureFailure =
    createSyntheticTileFixtureFailureRecorder({
      browser,
      report: () => {},
      readGeolocation: async () => 0,
      onEvidence: (evidence) => {
        captured = evidence;
      },
    });
  const cdp = syntheticMapCdp({ failDisable: true, stallFulfill: true });
  const fixture = await startSyntheticTileFixture(cdp, browser);
  const request = {
    url: "https://tile.openstreetmap.org/1/1/0.png?private-key=private-value",
    method: "GET",
    headers: { Referer: "http://127.0.0.1:5173/" },
  };
  observation.requestWillBeSent({
    requestId: "network",
    request,
    initiator: { type: "parser" },
  });
  cdp.pause({ requestId: "fetch", networkId: "network", request });
  let timeout;
  try {
    await assert.rejects(
      Promise.race([
        fixture.stop(),
        new Promise((_, reject) => {
          timeout = setTimeout(() => reject(new Error("Cleanup stalled.")), 1500);
        }),
      ]),
      /Synthetic Fetch\.disable failure/u,
    );
  } finally {
    clearTimeout(timeout);
  }
  assert.deepEqual(privacyScope, [true, false]);
  assert.equal(captured.fixtureViolations[0].fulfillment, "pending");
  assert.equal(captured.fixtureViolations[0].request.completion, "pending");
  assert.equal(JSON.stringify(captured).includes("private-key"), false);
  assert.equal(JSON.stringify(captured).includes("private-value"), false);
});

test("each stopped tile fixture keeps its own redacted failure evidence", async () => {
  const temporaryDir = await mkdtemp(
    path.join(os.tmpdir(), "flightlog-tile-fixture-evidence-"),
  );
  const { observation, browser, privacyScope } = syntheticMapBrowser();
  const reported = [];
  const captured = [];
  browser.recordSyntheticTileFixtureFailure =
    createSyntheticTileFixtureFailureRecorder({
      browser,
      evidenceDir: temporaryDir,
      report: (message) => reported.push(message),
      readGeolocation: async () => {
        throw new Error("unavailable");
      },
      onEvidence: (evidence) => captured.push(evidence),
    });
  try {
    for (const number of [1, 2]) {
      const cdp = syntheticMapCdp();
      const fixture = await startSyntheticTileFixture(cdp, browser);
      const request = {
        url: "https://tile.openstreetmap.org/1/1/0.png?fixture-query-key=fixture-query-value",
        method: "GET",
        headers: {
          Referer: "http://127.0.0.1:5173/",
          Authorization: "fixture-authorization-value",
        },
      };
      const requestId = `network-${number}`;
      observation.requestWillBeSent({
        requestId,
        request,
        initiator: { type: "script" },
      });
      cdp.pause({ requestId: `fetch-${number}`, networkId: requestId, request });
      await Promise.resolve();
      observation.responseReceived({ requestId, response: { status: 400 } });
      observation.loadingFinished({ requestId });
      observation.consoleEntry({
        source: "network",
        level: "error",
        url: request.url,
        text: "fixture-console-value",
      });
      await fixture.stop();
    }
    assert.deepEqual(privacyScope, [true, false, true, false]);
    assert.equal(captured.length, 2);
    assert.equal(reported.length, 2);
    for (const number of [1, 2]) {
      const content = await readFile(
        path.join(
          temporaryDir,
          `feature-t9-tile-policy-failure-fixture-${number}.json`,
        ),
        "utf8",
      );
      const evidence = JSON.parse(content);
      assert.deepEqual(evidence, captured[number - 1]);
      assert.equal(evidence.fixtureViolations[0].request.requestNumber, number);
      assert.equal(evidence.fixtureViolations[0].request.completion, "finished");
      assert.equal(evidence.geolocationCalls, null);
      for (const forbidden of [
        "fixture-query-key",
        "fixture-query-value",
        "fixture-authorization-value",
        "fixture-console-value",
      ])
        assert.equal(content.includes(forbidden), false);
    }
    const runnerSource = await readFile(
      path.join(path.dirname(fileURLToPath(import.meta.url)), "browser-check.mjs"),
      "utf8",
    );
    assert.match(
      runnerSource,
      /browser\.recordSyntheticTileFixtureFailure\s*=\s*createSyntheticTileFixtureFailureRecorder\(/u,
    );
    assert.match(
      runnerSource,
      /await browser\?\.recordSyntheticTileFixtureFailure\?\.\(/u,
    );
    const start = runnerSource.indexOf(
      'await scenario("ADMIN", "shared airfield create and edit"',
    );
    const end = runnerSource.indexOf(
      'await scenario("ADMIN", "airfield-share-keyboard-grant-cancel-revoke"',
      start,
    );
    assert.ok(start >= 0 && end > start);
    const scenarioSource = runnerSource.slice(start, end);
    assert.match(scenarioSource, /withSyntheticTilePolicyDiagnostics\(/u);
    assert.match(
      scenarioSource,
      /tilePolicyReached = true;[\s\S]*?assertSyntheticTilePolicy\(/u,
    );
    assert.match(
      scenarioSource,
      /airfieldMapEvidence\.tilePolicyFailure = evidence/u,
    );
  } finally {
    await rm(temporaryDir, { recursive: true, force: true });
  }
});

test("failed prerequisites or journeys preserve every byte of the previous complete output", async () => {
  const temporaryDir = await mkdtemp(
    path.join(os.tmpdir(), "flightlog-guide-test-"),
  );
  const outputDir = path.join(temporaryDir, "user-guide");
  try {
    await mkdir(path.join(outputDir, "assets"), { recursive: true });
    await writeFile(
      path.join(outputDir, "index.md"),
      "# Previous complete guide\n",
    );
    await writeFile(
      path.join(outputDir, "assets", "prior.png"),
      Buffer.from([1, 2, 3, 4]),
    );
    const before = await snapshotTree(outputDir);
    await assert.rejects(
      generateAtomically(outputDir, async (stageDir) => {
        await writeFile(
          path.join(stageDir, "index.md"),
          "# Incomplete guide\n",
        );
        throw new Error("The task journey failed before output replacement.");
      }),
      /task journey failed/u,
    );
    assert.deepEqual(await snapshotTree(outputDir), before);
    assert.deepEqual((await readdir(outputDir)).sort(), ["assets", "index.md"]);

    await assert.rejects(
      generateAtomically(outputDir, async () => {
        throw new Error("Chrome is unavailable; no captures were written.");
      }),
      /Chrome is unavailable/u,
    );
    assert.deepEqual(await snapshotTree(outputDir), before);

    await assert.rejects(
      generateAtomically(outputDir, async (stageDir) => {
        await mkdir(path.join(stageDir, "captures"));
        await validateCaptures(path.join(stageDir, "captures"));
      }),
      /complete expected screenshot set/u,
    );
    assert.deepEqual(await snapshotTree(outputDir), before);

    const generatedPassword = randomBytes(32).toString("base64url");
    const rejectedCapture = captureDom(
      "<p><span data-visible>synthetic-viewer</span><textarea data-visible>ordinary initial value</textarea></p>",
    );
    rejectedCapture.window.document.querySelector("textarea").value =
      generatedPassword;
    try {
      await assert.rejects(
        generateAtomically(outputDir, async (stageDir) => {
          await writeFile(
            path.join(stageDir, "index.md"),
            "# Must not replace\n",
          );
          const visibleText = collectVisibleCaptureText(
            rejectedCapture.window.document,
            [rejectedCapture.window.document.querySelector("main")],
            { left: 0, top: 0, right: 400, bottom: 300 },
          );
          const credentials = createForbiddenCaptureText(
            "configured-admin",
            "synthetic-admin-token",
            [generatedPassword],
          );
          const privacyArguments = createCapturePrivacyArguments(
            "workspace",
            "configured-admin",
            credentials,
          );
          assertSafeCaptureText(
            "admin-users-access-desktop",
            visibleText,
            "synthetic-viewer",
            privacyArguments.forbiddenCredentials,
            privacyArguments.forbiddenIdentities,
          );
        }),
        /forbidden credential/u,
      );
    } finally {
      rejectedCapture.window.close();
    }
    assert.deepEqual(await snapshotTree(outputDir), before);
  } finally {
    await rm(temporaryDir, { recursive: true, force: true });
  }
});

test("owned process cleanup failure is explicit and preserves the previous guide tree", async () => {
  const temporaryDir = await mkdtemp(
    path.join(os.tmpdir(), "flightlog-guide-cleanup-"),
  );
  const outputDir = path.join(temporaryDir, "user-guide");
  const cleaned = [];
  try {
    await mkdir(outputDir);
    await writeFile(
      path.join(outputDir, "index.md"),
      "# Prior complete tree\n",
    );
    const before = await snapshotTree(outputDir);
    const adapters = {
      loadConfig: async () => ({
        adminUsername: "synthetic-admin",
        adminPassword: "local-only-password",
      }),
      findBrowser: async () => "/local/chrome",
      checkPort: async () => {},
      startService: async (name) => ({
        cleanup: async () => {
          cleaned.push(name);
          if (name === "frontend")
            throw new Error("simulated owned cleanup failure");
        },
      }),
      waitForService: async () => {},
      startBrowser: async () => ({
        cleanup: async () => {
          cleaned.push("browser");
        },
      }),
      runScenarios: async (_browser, _config, _signal, report) =>
        report("ADMIN: synthetic scenario"),
    };
    await assert.rejects(
      generateAtomically(outputDir, async (stageDir) => {
        await executeBrowserChecks({ adapters, report: () => {} });
        await writeFile(
          path.join(stageDir, "index.md"),
          "# Must not replace\n",
        );
      }),
      /failed to clean up/u,
    );
    assert.deepEqual(cleaned.sort(), ["backend", "browser", "frontend"]);
    assert.deepEqual(await snapshotTree(outputDir), before);
  } finally {
    await rm(temporaryDir, { recursive: true, force: true });
  }
});

test("output backup cleanup failure restores the exact previous tree and removes staging", async () => {
  const temporaryDir = await mkdtemp(
    path.join(os.tmpdir(), "flightlog-guide-backup-cleanup-"),
  );
  const outputDir = path.join(temporaryDir, "user-guide");
  let injected = false;
  try {
    await mkdir(path.join(outputDir, "nested"), { recursive: true });
    await writeFile(
      path.join(outputDir, "index.md"),
      "# Prior complete guide\n",
    );
    await writeFile(
      path.join(outputDir, "nested", "prior.png"),
      Buffer.from([8, 6, 7, 5]),
    );
    const before = await snapshotTree(outputDir);
    await assert.rejects(
      generateAtomically(
        outputDir,
        async (stageDir) => {
          await writeFile(
            path.join(stageDir, "index.md"),
            "# New complete guide\n",
          );
        },
        {
          remove: async (target, options) => {
            if (
              !injected &&
              path.basename(target).startsWith(".user-guide-backup-")
            ) {
              injected = true;
              throw new Error("simulated output-backup cleanup failure");
            }
            await rm(target, options);
          },
        },
      ),
      /previous complete output was restored/u,
    );
    assert.equal(injected, true);
    assert.deepEqual(await snapshotTree(outputDir), before);
    assert.deepEqual((await readdir(outputDir)).sort(), ["index.md", "nested"]);
    assert.deepEqual((await readdir(temporaryDir)).sort(), ["user-guide"]);
  } finally {
    await rm(temporaryDir, { recursive: true, force: true });
  }
});

test("a complete output atomically replaces the previous guide", async () => {
  const temporaryDir = await mkdtemp(
    path.join(os.tmpdir(), "flightlog-guide-test-"),
  );
  const outputDir = path.join(temporaryDir, "user-guide");
  try {
    await mkdir(outputDir);
    await writeFile(path.join(outputDir, "old.md"), "old");
    await generateAtomically(outputDir, async (stageDir) => {
      await writeFile(path.join(stageDir, "index.md"), "# Complete guide\n");
    });
    assert.equal(
      await readFile(path.join(outputDir, "index.md"), "utf8"),
      "# Complete guide\n",
    );
    assert.deepEqual(await readdir(outputDir), ["index.md"]);
  } finally {
    await rm(temporaryDir, { recursive: true, force: true });
  }
});

test("guide examples are a credential-free, stable-keyed projection of the bundled dev seed", async () => {
  const seedPath = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../backend/src/main/resources/dev/seed.json",
  );
  const seed = JSON.parse(await readFile(seedPath, "utf8"));
  const projection = browserCheck.projectGuideExamples(seed);
  assert.equal(GUIDE_EXAMPLES.pilot.primary, projection.pilot.primary);
  assert.equal(GUIDE_EXAMPLES.pilot.shared, projection.pilot.shared);
  assert.deepEqual(GUIDE_EXAMPLES.models.plane, projection.models.plane);
  assert.deepEqual(GUIDE_EXAMPLES.models.drone, projection.models.drone);
  assert.deepEqual(GUIDE_EXAMPLES.batteries, projection.batteries);
  assert.deepEqual(GUIDE_EXAMPLES.airfields, projection.airfields);
  assert.equal(projection.pilot.primary, "Mara Feldner");
  assert.equal(projection.pilot.shared, "Eva Moser");
  assert.deepEqual(projection.models.plane, {
    name: "E-flite Apprentice STS 1.5m",
    type: "PLANE",
    status: "READY",
    statusLabel: "Ready",
    label: "Plane",
  });
  assert.deepEqual(projection.models.drone, {
    name: "DJI Mini 4 Pro",
    type: "DRONE",
    status: "READY",
    statusLabel: "Ready",
    label: "Drone",
  });
  assert.deepEqual(projection.batteries.primary, {
    name: "Guide Battery Feldner",
    cellCount: 3,
    capacity: 1800,
    cRating: 35,
    purchaseDate: "2026-02-01",
  });
  assert.deepEqual(projection.batteries.shared, {
    name: "Guide Shared Battery Feldner",
    cellCount: 3,
    capacity: 2000,
    cRating: 40,
    purchaseDate: "2026-01-02",
  });
  assert.deepEqual(projection.airfields.shared, {
    name: "Flugfeld der FMG Amstetten",
    coordinates: { latitude: 48.10422, longitude: 14.82294 },
  });
  assert.deepEqual(projection.airfields.guide, {
    name: "Fictional guide field near Graz (Austria)",
    createdCoordinates: { latitude: 47.07, longitude: 15.44 },
    editedCoordinates: { latitude: 47.071, longitude: 15.441 },
  });

  const changedAndReordered = structuredClone(seed);
  changedAndReordered.pilots.find((record) => record.key === "pilot-eva").name =
    "Eva Master-Changed";
  changedAndReordered.pilots.find(
    (record) => record.key === "pilot-mara",
  ).name = "Mara Master-Changed";
  changedAndReordered.batteries.find(
    (record) => record.key === "battery-mara-guide",
  ).cellCount = 4;
  changedAndReordered.batteries.find(
    (record) => record.key === "battery-mara-guide",
  ).capacity = 1850.25;
  changedAndReordered.batteries.find(
    (record) => record.key === "battery-mara-guide",
  ).cRating = 35.5;
  changedAndReordered.batteries.find(
    (record) => record.key === "battery-mara-guide",
  ).name = "Changed Four-Cell Battery";
  for (const collection of [
    "users",
    "pilots",
    "models",
    "batteries",
    "airfields",
    "flights",
  ]) {
    changedAndReordered[collection].reverse();
  }
  const changedProjection =
    browserCheck.projectGuideExamples(changedAndReordered);
  assert.equal(changedProjection.pilot.shared, "Eva Master-Changed");
  assert.equal(changedProjection.pilot.primary, "Mara Master-Changed");
  assert.equal(changedProjection.models.drone.name, "DJI Mini 4 Pro");
  assert.equal(
    changedProjection.airfields.shared.name,
    "Flugfeld der FMG Amstetten",
  );
  assert.deepEqual(changedProjection.batteries.primary, {
    name: "Changed Four-Cell Battery",
    cellCount: 4,
    capacity: 1850.25,
    cRating: 35.5,
    purchaseDate: "2026-02-01",
  });
  assert.deepEqual(
    browserCheck.guideBatteryChargeCellIndices(changedProjection),
    [1, 2, 3, 4],
  );

  const missingEntry = structuredClone(seed);
  missingEntry.batteries = missingEntry.batteries.filter(
    (record) => record.key !== "battery-eva-guide",
  );
  assert.throws(
    () => browserCheck.projectGuideExamples(missingEntry),
    /exactly one batteries entry with key "battery-eva-guide"/u,
  );
  const duplicateEntry = structuredClone(seed);
  duplicateEntry.pilots.push(
    structuredClone(
      duplicateEntry.pilots.find((record) => record.key === "pilot-mara"),
    ),
  );
  assert.throws(
    () => browserCheck.projectGuideExamples(duplicateEntry),
    /exactly one pilots entry with key "pilot-mara"/u,
  );
  const malformedEntry = structuredClone(seed);
  malformedEntry.models.find(
    (record) => record.key === "model-mini",
  ).pilotKeys = ["pilot-mara"];
  assert.throws(
    () => browserCheck.projectGuideExamples(malformedEntry),
    /missing, duplicate, or unexpected pilot relationships/u,
  );

  for (const [field, value] of [
    ["cellCount", 3.5],
    ["capacity", 1800.123],
    ["cRating", 35.123],
  ]) {
    const malformedBattery = structuredClone(seed);
    malformedBattery.batteries.find(
      (record) => record.key === "battery-mara-guide",
    )[field] = value;
    assert.throws(
      () => browserCheck.projectGuideExamples(malformedBattery),
      /batteries entry "battery-mara-guide" has a missing or malformed/u,
    );
  }
  const pilotKeysBattery = structuredClone(seed);
  const convertedBattery = pilotKeysBattery.batteries.find(
    (record) => record.key === "battery-mara-guide",
  );
  convertedBattery.pilotKeys = [convertedBattery.pilotKey];
  delete convertedBattery.pilotKey;
  assert.deepEqual(
    browserCheck.projectGuideExamples(pilotKeysBattery).batteries.primary,
    projection.batteries.primary,
  );
  const bothBatteryProperties = structuredClone(seed);
  bothBatteryProperties.batteries.find(
    (record) => record.key === "battery-mara-guide",
  ).pilotKeys = ["pilot-mara"];
  assert.throws(
    () => browserCheck.projectGuideExamples(bothBatteryProperties),
    /batteries entry "battery-mara-guide" has an unexpected owner or starting state/u,
  );
  const missingBatteryPilot = structuredClone(seed);
  delete missingBatteryPilot.batteries.find(
    (record) => record.key === "battery-mara-guide",
  ).pilotKey;
  assert.throws(
    () => browserCheck.projectGuideExamples(missingBatteryPilot),
    /batteries entry "battery-mara-guide" has missing, duplicate, or unexpected pilot relationships/u,
  );
  const sharedBatteryPilot = structuredClone(seed);
  const sharedBatteryRecord = sharedBatteryPilot.batteries.find(
    (record) => record.key === "battery-mara-guide",
  );
  sharedBatteryRecord.pilotKeys = ["pilot-mara", "pilot-eva"];
  delete sharedBatteryRecord.pilotKey;
  assert.throws(
    () => browserCheck.projectGuideExamples(sharedBatteryPilot),
    /batteries entry "battery-mara-guide" has missing, duplicate, or unexpected pilot relationships/u,
  );

  const malformedName = structuredClone(seed);
  malformedName.batteries.find(
    (record) => record.key === "battery-mara-guide",
  ).name = "x".repeat(121);
  assert.throws(
    () => browserCheck.projectGuideExamples(malformedName),
    /batteries entry "battery-mara-guide" has a missing or malformed name/u,
  );

  const collidingPilot = structuredClone(seed);
  collidingPilot.pilots.find((record) => record.key === "pilot-mara").name =
    "Anja Berger";
  assert.throws(
    () => browserCheck.projectGuideExamples(collidingPilot),
    /ambiguous duplicate names/u,
  );
  const nonCollidingPilot = structuredClone(seed);
  nonCollidingPilot.pilots.find((record) => record.key === "pilot-mara").name =
    "Mara Master-Control";
  assert.equal(
    browserCheck.projectGuideExamples(nonCollidingPilot).pilot.primary,
    "Mara Master-Control",
  );

  const validFourCell = structuredClone(seed);
  validFourCell.batteries.find(
    (record) => record.key === "battery-mara-guide",
  ).cellCount = 101;
  assert.equal(
    browserCheck.projectGuideExamples(validFourCell).batteries.primary
      .cellCount,
    101,
  );

  const rawSeed = await readFile(seedPath, "utf8");
  const rawSeedDir = await mkdtemp(
    path.join(os.tmpdir(), "flightlog-guide-raw-seed-"),
  );
  const rawSeedPath = path.join(rawSeedDir, "seed.json");
  try {
    const trailingZeroScale = rawSeed.replace(
      '"capacity": 1800',
      '"capacity": 1800.120',
    );
    assert.notEqual(trailingZeroScale, rawSeed);
    await writeFile(rawSeedPath, trailingZeroScale);
    await assert.rejects(
      browserCheck.loadGuideExamples(rawSeedPath),
      (error) => {
        assert.match(
          error.message,
          /batteries entry "battery-mara-guide" has a missing or malformed capacity/u,
        );
        assert.doesNotMatch(error.message, /1800\.120/u);
        return true;
      },
    );

    const integerOverflow = rawSeed.replace(
      '"cellCount": 3',
      '"cellCount": 2147483648',
    );
    assert.notEqual(integerOverflow, rawSeed);
    await writeFile(rawSeedPath, integerOverflow);
    await assert.rejects(
      browserCheck.loadGuideExamples(rawSeedPath),
      (error) => {
        assert.match(
          error.message,
          /batteries entry "battery-mara-guide" has a missing or malformed cellCount/u,
        );
        assert.doesNotMatch(error.message, /2147483648/u);
        return true;
      },
    );

    const integerMaximum = rawSeed.replace(
      '"cellCount": 3',
      '"cellCount": 2147483647',
    );
    assert.notEqual(integerMaximum, rawSeed);
    await writeFile(rawSeedPath, integerMaximum);
    assert.equal(
      (await browserCheck.loadGuideExamples(rawSeedPath)).batteries.primary
        .cellCount,
      2147483647,
    );

    const validRawControls = rawSeed
      .replace('"cellCount": 3', '"cellCount": 101')
      .replace('"capacity": 1800', '"capacity": 1800.12');
    assert.notEqual(validRawControls, rawSeed);
    await writeFile(rawSeedPath, validRawControls);
    const rawProjection = await browserCheck.loadGuideExamples(rawSeedPath);
    assert.equal(rawProjection.batteries.primary.cellCount, 101);
    assert.equal(rawProjection.batteries.primary.capacity, 1800.12);
  } finally {
    await rm(rawSeedDir, { recursive: true, force: true });
  }

  const secretSentinel = "SYNTHETIC_PROJECTION_SECRET_SENTINEL";
  const accountFields = structuredClone(seed);
  const manager = accountFields.users.find(
    (record) => record.key === "pilot-manager",
  );
  manager.username = secretSentinel;
  manager.password = secretSentinel;
  manager.token = secretSentinel;
  const boundedProjection = browserCheck.projectGuideExamples(accountFields);
  const serializedProjection = JSON.stringify(boundedProjection);
  assert.doesNotMatch(serializedProjection, /username|password|token/iu);
  assert.doesNotMatch(serializedProjection, new RegExp(secretSentinel, "u"));
  const contentDir = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../docs/user-guide-content",
  );
  const sources = Object.fromEntries(
    await Promise.all(
      ["admin", "pilot", "viewer"].map(async (role) => [
        role,
        await readFile(path.join(contentDir, `${role}.md`), "utf8"),
      ]),
    ),
  );
  for (const [role, source] of Object.entries(sources)) {
    assert.match(
      source,
      /Guide Battery Feldner.*3 cells, 1800 mAh, 35C.*2026-02-01/u,
      `${role} guide must match Mara's shared seed battery fields.`,
    );
    assert.match(
      source,
      /Guide Shared Battery Feldner.*3 cells, 2000 mAh, 40C.*2026-01-02/u,
      `${role} guide must match Eva's shared seed battery fields.`,
    );
    assert.match(
      source,
      /recreates the same public examples as the bundled development seed through its own UI/u,
    );
  }
  const generatedText = [...renderRoleGuides(sources).values()].join("\n");
  assert.doesNotMatch(generatedText, new RegExp(secretSentinel, "u"));
});

test("guide battery examples distinguish seed dates from journey values and describe the VIEWER crop", async () => {
  const contentDir = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../docs/user-guide-content",
  );
  for (const role of ["admin", "pilot", "viewer"]) {
    const source = await readFile(path.join(contentDir, `${role}.md`), "utf8");
    const example = source
      .split("\n")
      .find((line) =>
        line.includes(
          "recreates the same public examples as the bundled development seed through its own UI",
        ),
      );
    assert.ok(example, `${role}: missing seed and journey example`);
    assert.match(
      example,
      /Mara Feldner's.*Guide Battery Feldner.*3 cells, 1800 mAh, 35C, purchased `2026-02-01`/u,
    );
    assert.match(
      example,
      /Eva Moser's.*Guide Shared Battery Feldner.*3 cells, 2000 mAh, 40C; the seed date is `2026-01-02`/u,
    );
    assert.match(
      example,
      /(?:PILOT )?journey enters seven earlier cycles for Mara's pack and leaves Eva's lifetime count and purchase date unknown/u,
    );
    assert.doesNotMatch(example, /\b(?:zero|0) (?:earlier |lifetime )?cycles\b/iu);
    assert.doesNotMatch(
      source,
      /\b(?:start|starts|starting|begin|begins) (?:at|with) (?:zero|0) cycles\b/iu,
    );
    assert.deepEqual(
      [...example.matchAll(/\b\d{4}-\d{2}-\d{2}\b/gu)].map(([date]) => date),
      ["2026-02-01", "2026-01-02"],
      `${role}: example must not give the journey another purchase date`,
    );

    if (role === "viewer") {
      const alt = source.match(
        /\{\{capture:viewer-battery-record-desktop\|([^}]+)\}\}/u,
      )?.[1];
      assert.ok(alt, "missing VIEWER battery record alt text");
      assert.match(alt, /battery details/iu);
      assert.match(alt, /(?:permitted )?charge history/iu);
      assert.doesNotMatch(alt, /audit/iu);
    }
  }
});

test("guide example profiles are fictional human names and model references match their supported types", async () => {
  const expectedPilots = [
    "Mara Feldner",
    "Eva Moser",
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
  ];
  const actualPilots = [
    GUIDE_EXAMPLES.pilot.primary,
    GUIDE_EXAMPLES.pilot.shared,
    GUIDE_EXAMPLES.pilot.uiFirst,
    GUIDE_EXAMPLES.pilot.uiSecond,
    GUIDE_EXAMPLES.pilot.foreignControl,
    GUIDE_EXAMPLES.pilot.unselectedControl,
    ...GUIDE_EXAMPLES.pilot.supporting,
  ];
  assert.deepEqual(actualPilots, expectedPilots);
  assert.equal(new Set(actualPilots).size, expectedPilots.length);
  assert.ok(
    actualPilots.every((name) =>
      /^\p{Lu}[\p{L}'-]+ \p{Lu}[\p{L}'-]+$/u.test(name),
    ),
  );

  const expectedModels = [
    {
      name: "E-flite Apprentice STS 1.5m",
      type: "PLANE",
      status: "READY",
      statusLabel: "Ready",
      label: "Plane",
    },
    {
      name: "DJI Mini 4 Pro",
      type: "DRONE",
      status: "READY",
      statusLabel: "Ready",
      label: "Drone",
    },
    { name: "HobbyZone AeroScout S 1.1m RTF", type: "PLANE", label: "Plane" },
    { name: "DJI Air 3S", type: "DRONE", label: "Drone" },
  ];
  assert.deepEqual(
    [
      GUIDE_EXAMPLES.models.plane,
      GUIDE_EXAMPLES.models.drone,
      GUIDE_EXAMPLES.models.sharedWorkflow,
      GUIDE_EXAMPLES.models.unmanaged,
    ],
    expectedModels,
  );
  assert.equal(
    new Set(expectedModels.map((model) => model.name)).size,
    expectedModels.length,
  );
  assert.equal(new Set(expectedModels.map((model) => model.type)).size, 2);

  const contentDir = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../docs/user-guide-content",
  );
  const sources = Object.fromEntries(
    await Promise.all(
      ["admin", "pilot", "viewer"].map(async (role) => [
        role,
        await readFile(path.join(contentDir, `${role}.md`), "utf8"),
      ]),
    ),
  );
  for (const [role, source] of Object.entries(sources)) {
    assert.ok(
      source.includes(expectedPilots[0]),
      `${role} guide must identify the fictional example pilot.`,
    );
    for (const name of expectedPilots.slice(1, 6)) {
      assert.ok(
        source.includes(name),
        `${role} guide must agree on the other visible fictional profiles.`,
      );
    }
    for (const model of expectedModels) {
      const link = source.match(
        new RegExp(
          `\\[${model.name.replace(/[.*+?^${}()|[\]\\]/gu, "\\$&")}\\]\\([^)]*\\) \\(\\*\\*${model.label}\\*\\*\\)`,
          "u",
        ),
      );
      assert.ok(
        link,
        `${role} guide must pair ${model.name} with ${model.label}.`,
      );
    }
    assert.match(
      source,
      /(?:fictional.*(?:pilot|profile)|(?:pilot|profile).*fictional)/iu,
    );
    assert.match(
      source,
      /(?:does|do) not claim.*own|(?:does|do) not imply.*own|no ownership.*claim/iu,
    );
  }

  const runnerSource = await readFile(
    new URL("./browser-check.mjs", import.meta.url),
    "utf8",
  );
  assert.match(
    runnerSource,
    /const guideBattery = GUIDE_EXAMPLES\.batteries\.primary/u,
  );
  assert.match(
    runnerSource,
    /const sharedBattery = GUIDE_EXAMPLES\.batteries\.shared/u,
  );
  assert.match(
    runnerSource,
    /primary battery did not preserve the shared master public fields/u,
  );
  assert.match(
    runnerSource,
    /shared battery did not preserve the shared master public fields/u,
  );
  assert.match(
    runnerSource,
    /const pilotName = GUIDE_EXAMPLES\.pilot\.primary/u,
  );
  assert.match(runnerSource, /GUIDE_EXAMPLES\.models\.plane\.name/u);
  assert.match(runnerSource, /GUIDE_EXAMPLES\.models\.drone\.name/u);
  assert.match(runnerSource, /GUIDE_EXAMPLES\.models\.plane\.label/u);
  assert.match(runnerSource, /GUIDE_EXAMPLES\.models\.drone\.label/u);
  assert.match(runnerSource, /GUIDE_EXAMPLES\.models\.plane\.statusLabel/u);
  assert.match(runnerSource, /GUIDE_EXAMPLES\.models\.drone\.statusLabel/u);
  assert.match(runnerSource, /GUIDE_EXAMPLES\.models\.sharedWorkflow\.name/u);
  assert.match(runnerSource, /GUIDE_EXAMPLES\.models\.sharedWorkflow\.label/u);
  assert.match(runnerSource, /GUIDE_EXAMPLES\.models\.unmanaged\.name/u);
  assert.match(runnerSource, /GUIDE_EXAMPLES\.models\.unmanaged\.label/u);
  assert.match(runnerSource, /GUIDE_EXAMPLES\.pilot\.foreignControl/u);
  assert.match(runnerSource, /GUIDE_EXAMPLES\.pilot\.unselectedControl/u);
  assert.match(runnerSource, /guideModelRows/u);
  assert.doesNotMatch(
    runnerSource,
    /Guide Pilot|Guide Model|Browser Check Model|Browser Check Unmanaged Model|Guide Shared Pilot|UI Pilot [AB]|UI Shared Model/u,
  );
});

test("Austrian airfield examples retain their paired coordinates in data, journeys, and prose", async () => {
  const expectedAirfields = [
    {
      name: "Flugfeld der FMG Amstetten",
      coordinates: { latitude: 48.10422, longitude: 14.82294 },
    },
    {
      name: "Fictional guide field near Graz (Austria)",
      createdCoordinates: { latitude: 47.07, longitude: 15.44 },
      editedCoordinates: { latitude: 47.071, longitude: 15.441 },
    },
  ];
  assert.deepEqual(
    [GUIDE_EXAMPLES.airfields.shared, GUIDE_EXAMPLES.airfields.guide],
    expectedAirfields,
  );
  const points = [
    expectedAirfields[0].coordinates,
    expectedAirfields[1].createdCoordinates,
    expectedAirfields[1].editedCoordinates,
  ];
  assert.ok(
    points.every(
      ({ latitude, longitude }) =>
        latitude >= 46.3 &&
        latitude <= 49.1 &&
        longitude >= 9.5 &&
        longitude <= 17.2,
    ),
  );
  assert.equal(
    new Set(expectedAirfields.map((field) => field.name)).size,
    expectedAirfields.length,
  );

  const contentDir = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../docs/user-guide-content",
  );
  for (const role of ["admin", "pilot", "viewer"]) {
    const source = await readFile(path.join(contentDir, `${role}.md`), "utf8");
    assert.ok(
      source.includes(
        "[Flugfeld der FMG Amstetten](https://fmg-amstetten.at/fluggelaende/) is a real field at approximately `48.10422, 14.82294`",
      ),
    );
    assert.ok(
      source.includes(
        "**Fictional guide field near Graz (Austria)** is created at approximately `47.07, 15.44` and edited to `47.071, 15.441`",
      ),
    );
    assert.match(
      source,
      /fictional.*(?:field|airfield)|(?:field|airfield).*fictional/iu,
    );
    assert.match(source, /not.*(?:real|club)|no.*(?:real|club)/iu);
  }
  const runnerSource = await readFile(
    new URL("./browser-check.mjs", import.meta.url),
    "utf8",
  );
  assert.match(runnerSource, /GUIDE_EXAMPLES\.airfields\.shared\.name/u);
  assert.match(
    runnerSource,
    /GUIDE_EXAMPLES\.airfields\.shared\.coordinates\.latitude/u,
  );
  assert.match(
    runnerSource,
    /GUIDE_EXAMPLES\.airfields\.shared\.coordinates\.longitude/u,
  );
  assert.match(runnerSource, /GUIDE_EXAMPLES\.airfields\.guide\.name/u);
  assert.match(
    runnerSource,
    /GUIDE_EXAMPLES\.airfields\.guide\.createdCoordinates/u,
  );
  assert.match(
    runnerSource,
    /GUIDE_EXAMPLES\.airfields\.guide\.editedCoordinates/u,
  );
  assert.doesNotMatch(runnerSource, /Guide Airfield|Browser Check Field/u);
});

test("unsupported guide invocations fail without generation", async () => {
  const output = [];
  const status = await runCli({
    args: ["--partial"],
    stderr: (message) => output.push(message),
  });
  assert.equal(status, 2);
  assert.match(output.join("\n"), /accepts no options/u);
});

test("user-guide journey carries evidence configuration into the runner's evidence writer", async () => {
  const temporaryDirectory = await mkdtemp(
    path.join(os.tmpdir(), "flightlog-guide-evidence-boundary-"),
  );
  const priorCanonical = process.env.FLIGHTLOG_BROWSER_EVIDENCE_DIR;
  const originalCwd = process.cwd();
  const originalWarn = console.warn;
  const warnings = [];
  const guideOutputDirectory = path.resolve(
    path.dirname(fileURLToPath(import.meta.url)),
    "../../docs/user-guide",
  );
  const guideOutputBefore = await readdir(guideOutputDirectory).catch((error) => {
    if (error?.code === "ENOENT") return null;
    throw error;
  });
  console.warn = (message) => warnings.push(String(message));

  const setEnvironment = (canonical) => {
    if (canonical === undefined) delete process.env.FLIGHTLOG_BROWSER_EVIDENCE_DIR;
    else process.env.FLIGHTLOG_BROWSER_EVIDENCE_DIR = canonical;
    warnings.length = 0;
  };
  const invokeGuideJourney = async () => {
    let selectedDirectory;
    await assert.rejects(
      generateUserGuides({
        runJourneys: async ({ captureDir, report }) => {
          await browserCheck.runBrowserChecks({
            captureDir,
            report,
            createAdapters(_captureDirectory, evidenceDirectory) {
              selectedDirectory = evidenceDirectory;
              return {
                async loadConfig() {
                  return { adminUsername: "synthetic-admin", adminPassword: "synthetic-password" };
                },
                async findBrowser() {
                  return "/synthetic/chrome";
                },
                async checkPort() {},
                async startService() {
                  return { async cleanup() {} };
                },
                async waitForService() {},
                async startBrowser() {
                  return { async cleanup() {} };
                },
                async runScenarios() {
                  await browserCheck.persistFeatureBrowserEvidence(
                    evidenceDirectory,
                    browserCheck.createFeatureBrowserEvidence({
                      browserConfiguration: {
                        userAgent: "synthetic-guide-browser",
                        viewport: { width: 800, height: 600, deviceScaleFactor: 1 },
                        frontendUrl: "http://synthetic-guide.invalid",
                        backendUrl: "http://synthetic-api.invalid",
                        interactionSurface: "synthetic guide test",
                      },
                      setup: {
                        latePageProfileNames: ["Synthetic Guide Pilot"],
                        pilotCreationPage: 2,
                        pilotId: "synthetic-guide-pilot-id",
                        pilotPageIndex: null,
                        modelId: "synthetic-guide-model-id",
                        airfieldId: "synthetic-guide-airfield-id",
                      },
                      scenarios: [{ name: "synthetic-guide-journey", result: "pass" }],
                      scenarioFailures: [],
                    }),
                  );
                },
              };
            },
          });
          throw new Error("synthetic guide journey stop before guide generation");
        },
      }),
      /synthetic guide journey stop/u,
    );
    return selectedDirectory;
  };
  const assertEvidence = async (directory) => {
    const evidence = JSON.parse(
      await readFile(path.resolve(directory, "feature-t7-flight-editor-browser.json"), "utf8"),
    );
    assert.equal(evidence.evidenceVersion, 1);
    assert.equal(evidence.runner, "frontend/tools/browser-check.mjs");
    assert.deepEqual(evidence.syntheticSetup, {
      pilotRegistration: "/register",
      bootstrapAdministrator: "configured local synthetic bootstrap account",
      pilotManagerAssignment: "ADMIN UI, exact username and PILOT role option",
      supportPilotProfiles: 1,
      profileCreationPage: 2,
      targetPilotId: "synthetic-guide-pilot-id",
      targetPilotProfilePage: null,
      featureModelId: "synthetic-guide-model-id",
      featureAirfieldId: "synthetic-guide-airfield-id",
    });
    assert.deepEqual(evidence.scenarios, [
      { name: "synthetic-guide-journey", result: "pass" },
    ]);
    assert.deepEqual(evidence.scenarioFailures, []);
  };

  try {
    const cases = [
      {
        name: "canonical",
        canonical: path.join(temporaryDirectory, "guide-canonical"),
        selected: path.join(temporaryDirectory, "guide-canonical"),
      },
      { name: "unconfigured", selected: undefined },
      {
        name: "relative",
        canonical: "relative-guide-evidence",
        selected: "relative-guide-evidence",
        resolved: path.join(temporaryDirectory, "relative-working-directory", "relative-guide-evidence"),
      },
    ];
    for (const testCase of cases) {
      const workingDirectory = path.join(
        temporaryDirectory,
        testCase.name === "relative" ? "relative-working-directory" : `${testCase.name}-working-directory`,
      );
      await mkdir(workingDirectory);
      process.chdir(workingDirectory);
      setEnvironment(testCase.canonical);
      assert.equal(await invokeGuideJourney(), testCase.selected, testCase.name);
      if (testCase.selected === undefined) {
        assert.deepEqual(await readdir(workingDirectory), []);
      } else {
        await assertEvidence(testCase.resolved ?? testCase.selected);
      }
      assert.deepEqual(warnings, []);
    }

    const failureWorkingDirectory = path.join(temporaryDirectory, "write-failure-working-directory");
    await mkdir(failureWorkingDirectory);
    process.chdir(failureWorkingDirectory);
    const blocker = path.join(temporaryDirectory, "guide-not-a-directory");
    await writeFile(blocker, "synthetic blocker");
    const failedDestination = path.join(blocker, "evidence");
    setEnvironment(failedDestination);
    await assert.rejects(invokeGuideJourney(), /EEXIST|ENOTDIR/u);
    assert.deepEqual(warnings, []);
  } finally {
    process.chdir(originalCwd);
    if (priorCanonical === undefined) delete process.env.FLIGHTLOG_BROWSER_EVIDENCE_DIR;
    else process.env.FLIGHTLOG_BROWSER_EVIDENCE_DIR = priorCanonical;
    console.warn = originalWarn;
    await rm(temporaryDirectory, { recursive: true, force: true });
  }

  const guideOutputAfter = await readdir(guideOutputDirectory).catch((error) => {
    if (error?.code === "ENOENT") return null;
    throw error;
  });
  assert.deepEqual(guideOutputAfter, guideOutputBefore);
});

test("README documents the canonical runner and guide evidence configuration", async () => {
  const readme = await readFile(new URL("../../README.md", import.meta.url), "utf8");
  assert.match(readme, /FLIGHTLOG_BROWSER_EVIDENCE_DIR=\/absolute\/path\/to\/fresh-run npm run browser-check/u);
  assert.match(readme, /FLIGHTLOG_BROWSER_EVIDENCE_DIR=\/absolute\/path\/to\/another-fresh-run make user-guide/u);
  assert.match(readme, /If it is not set, neither command writes optional browser evidence/u);
  assert.match(readme, /Relative directory values resolve from the Node runner's working directory/u);
  assert.match(readme, /fresh, access-controlled directory for every run/u);
  assert.match(readme, /Evidence may contain synthetic records, so inspect it before sharing/u);
});

test("airfield revoke path keeps click, response and rendered-row checks without a completion wait", async () => {
  const runnerSource = await readFile(
    new URL("./browser-check.mjs", import.meta.url),
    "utf8",
  );
  const revokeSection = runnerSource.match(
    String.raw`const revokeStart = browser\.apiEventSequence;([\s\S]*?)featureEvidence\.push\(\{\s*name: "airfield-share-keyboard-grant-cancel-revoke"`,
  )?.[1];
  assert.ok(revokeSection, "the full revoke path must remain identifiable");
  const completionWait = /(?:event\s*\.\s*type\s*===\s*["']complete["']|Network\.loadingFinished)/u;
  assert.doesNotMatch(revokeSection, completionWait);
  assert.throws(() => assert.doesNotMatch(
    `${revokeSection}\nawait waitForApiEvent(browser, (event) => event.type ===\n "complete"\n && event.pathname === revokePath, signal);`,
    completionWait,
  ));
  const activation = runnerSource.match(
    /export async function activateRevokeWithKeyboard\([\s\S]*?\n\}\n/u,
  )?.[0];
  assert.ok(activation);
  assert.doesNotMatch(activation, /await\s+delay\(\s*200\b/u);
  assert.match(activation, /waitForBrowser\(cdp,\s*clickExpression/u);
  assert.match(activation, /__t22RevokeClickEvents\?\.length/u);
  assert.match(revokeSection, /activateRevokeWithKeyboard\(cdp,\s*signal\)/u);
  assert.match(revokeSection, /event\.trusted\s*&&\s*event\.activeElement\s*===/u);
  assert.match(revokeSection, /event\.type\s*===\s*"request"[\s\S]*?event\.method\s*===\s*"DELETE"[\s\S]*?event\.pathname\s*===\s*revokePath/u);
  assert.match(revokeSection, /event\.type\s*===\s*"response"[\s\S]*?event\.startedAtSequence\s*===\s*revokeRequest\.sequence/u);
  assert.match(revokeSection, /revokeResponse\.status\s*!==\s*204/u);
  assert.match(revokeSection, /await\s+waitForBrowser\([\s\S]*?The authoritative share list did not remove the revoked recipient/u);
});

test("revoke keyboard activation stops on abort or browser error and only falls back after a missed click", async () => {
  const run = async ({ evaluate, timeoutMs = 20, signal, enterStartsDelete = true }) => {
    const keys = [];
    const deletes = [];
    const cdp = {
      async send(method, event) {
        assert.equal(method, "Input.dispatchKeyEvent");
        keys.push([event.key, event.type]);
        if (event.type === "keyUp" && (event.key === " " || enterStartsDelete)) deletes.push(event.key);
      },
      evaluate,
    };
    const result = browserCheck.activateRevokeWithKeyboard(cdp, signal, timeoutMs);
    return { result, keys, deletes };
  };

  const controller = new AbortController();
  const abortReason = new Error("synthetic cancellation");
  const aborted = await run({
    signal: controller.signal,
    evaluate: async () => {
      controller.abort(abortReason);
      return false;
    },
  });
  await assert.rejects(aborted.result, (error) => error === abortReason);
  assert.deepEqual(aborted.keys.map(([key]) => key), ["Enter", "Enter", "Enter"]);
  assert.deepEqual(aborted.deletes, ["Enter"]);

  const delayController = new AbortController();
  const delayReason = new Error("synthetic cancellation during delay");
  const delayedAbort = await run({
    signal: delayController.signal,
    evaluate: async () => {
      setTimeout(() => delayController.abort(delayReason), 5);
      return false;
    },
  });
  await assert.rejects(delayedAbort.result, (error) => error === delayReason);
  assert.ok(delayedAbort.keys.every(([key]) => key === "Enter"));
  assert.deepEqual(delayedAbort.deletes, ["Enter"]);

  const browserError = new Error("synthetic browser failure");
  const failed = await run({ evaluate: async () => { throw browserError; } });
  await assert.rejects(failed.result, (error) => error === browserError);
  assert.deepEqual(failed.deletes, ["Enter"]);
  assert.ok(failed.keys.every(([key]) => key === "Enter"));

  const boundaryController = new AbortController();
  const boundaryReason = new Error("synthetic cancellation at deadline");
  let boundaryPolls = 0;
  const boundaryAbort = await run({
    signal: boundaryController.signal,
    evaluate: async () => {
      if (++boundaryPolls === 2) boundaryController.abort(boundaryReason);
      return false;
    },
  });
  await assert.rejects(boundaryAbort.result, (error) => error === boundaryReason);
  assert.ok(boundaryAbort.keys.every(([key]) => key === "Enter"));
  assert.deepEqual(boundaryAbort.deletes, ["Enter"]);

  let polls = 0;
  const lateClick = await run({ evaluate: async () => ++polls >= 2 });
  assert.equal(await lateClick.result, "Enter");
  assert.deepEqual(lateClick.deletes, ["Enter"]);

  polls = 0;
  const fallback = await run({ evaluate: async () => ++polls >= 3, enterStartsDelete: false });
  assert.equal(await fallback.result, "Space");
  assert.deepEqual(fallback.deletes, [" "]);
});

test("createChromeLaunchArguments always fixes Chrome's language to en-US, independent of the host LANG, LC_ALL, and LANGUAGE values", () => {
  const priorLang = process.env.LANG;
  const priorLcAll = process.env.LC_ALL;
  const priorLanguage = process.env.LANGUAGE;
  const setLocaleEnvironment = (lang, lcAll, language) => {
    const apply = (name, value) => {
      if (value === undefined) delete process.env[name];
      else process.env[name] = value;
    };
    apply("LANG", lang);
    apply("LC_ALL", lcAll);
    apply("LANGUAGE", language);
  };
  const profileDir = "/tmp/flightlog-guide-profile-locale-test";
  try {
    setLocaleEnvironment(priorLang, priorLcAll, priorLanguage);
    const argumentsWithHostLocale =
      browserCheck.createChromeLaunchArguments(profileDir);

    // learnings/headless-chrome-native-controls-follow-host-locale.md: a
    // synthetic, clearly non-production locale (Austrian German) stands in
    // for an arbitrary non-English host so this test never depends on
    // whatever locale actually runs the suite.
    setLocaleEnvironment("de_AT.UTF-8", "de_AT.UTF-8", "de_AT");
    const argumentsWithSyntheticGermanLocale =
      browserCheck.createChromeLaunchArguments(profileDir);

    setLocaleEnvironment(undefined, undefined, undefined);
    const argumentsWithNoLocaleConfigured =
      browserCheck.createChromeLaunchArguments(profileDir);

    assert.deepEqual(
      argumentsWithSyntheticGermanLocale,
      argumentsWithHostLocale,
      "createChromeLaunchArguments must return identical arguments under a synthetic non-English LANG, LC_ALL, and LANGUAGE.",
    );
    assert.deepEqual(
      argumentsWithNoLocaleConfigured,
      argumentsWithHostLocale,
      "createChromeLaunchArguments must return identical arguments whether or not LANG, LC_ALL, and LANGUAGE are configured at all.",
    );
    for (const chromeArguments of [
      argumentsWithHostLocale,
      argumentsWithSyntheticGermanLocale,
      argumentsWithNoLocaleConfigured,
    ]) {
      assert.ok(
        chromeArguments.includes("--lang=en-US"),
        "createChromeLaunchArguments must always include --lang=en-US.",
      );
      // --accept-lang=en-US is required alongside --lang=en-US: measured
      // directly against this project's own Chrome build, --lang alone left
      // navigator.language following the host's own regional format; only
      // --accept-lang was confirmed to fix navigator.language and the
      // Accept-Language header. It does NOT fix Intl-based JavaScript
      // formatting (for example Number.toLocaleString): measured directly,
      // that stayed on the host's own regional format under this exact
      // flag, with no CDP locale override (for example
      // Emulation.setLocaleOverride) present, and this tool does not
      // implement one. Neither flag was observed to change the rendered
      // appearance of native form controls on this project's macOS Chrome
      // build; that was measured to keep following the host's own macOS
      // Language & Region setting regardless. See
      // learnings/headless-chrome-native-controls-follow-host-locale.md.
      assert.ok(
        chromeArguments.includes("--accept-lang=en-US"),
        "createChromeLaunchArguments must always include --accept-lang=en-US.",
      );
      assert.ok(
        chromeArguments.includes(`--user-data-dir=${profileDir}`),
        "createChromeLaunchArguments must keep composing the caller's own profile directory.",
      );
      assert.ok(
        !chromeArguments.some(
          (argument) =>
            argument.startsWith("--lang=") && argument !== "--lang=en-US",
        ),
        "createChromeLaunchArguments must never request a non-English Chrome language.",
      );
      assert.ok(
        !chromeArguments.some(
          (argument) =>
            argument.startsWith("--accept-lang=") &&
            argument !== "--accept-lang=en-US",
        ),
        "createChromeLaunchArguments must never request a non-English Chrome accept-language.",
      );
      assert.equal(
        chromeArguments.at(-1),
        "about:blank",
        "createChromeLaunchArguments must keep about:blank as the final (URL) argument.",
      );
    }
    assert.ok(
      !argumentsWithHostLocale.includes("--no-sandbox"),
      "createChromeLaunchArguments must not add --no-sandbox under the real (non-root) test process uid.",
    );
  } finally {
    setLocaleEnvironment(priorLang, priorLcAll, priorLanguage);
  }
});

test("createChromeLaunchArguments adds --no-sandbox only when the current process is running as root (container uid 0), never for a non-root host process", () => {
  const originalGetuid = process.getuid;
  const profileDir = "/tmp/flightlog-guide-profile-sandbox-test";
  try {
    process.getuid = () => 0;
    const rootArguments = browserCheck.createChromeLaunchArguments(profileDir);
    assert.ok(
      rootArguments.includes("--no-sandbox"),
      "Running as root (uid 0, the container's default user) must add --no-sandbox so Chrome does not refuse to start.",
    );
    assert.equal(
      rootArguments.at(-1),
      "about:blank",
      "--no-sandbox must not disturb the final about:blank (URL) argument.",
    );

    process.getuid = () => 501;
    const nonRootArguments =
      browserCheck.createChromeLaunchArguments(profileDir);
    assert.ok(
      !nonRootArguments.includes("--no-sandbox"),
      "A non-root uid (every existing local host invocation) must never receive --no-sandbox.",
    );

    delete process.getuid;
    const noGetuidArguments =
      browserCheck.createChromeLaunchArguments(profileDir);
    assert.ok(
      !noGetuidArguments.includes("--no-sandbox"),
      "A platform without process.getuid must never receive --no-sandbox.",
    );
  } finally {
    process.getuid = originalGetuid;
  }
});

test("assertEnglishNativeControlPreconditions rejects a non-English browser language or a native date input that drifted from its expected ISO value, without reading the placeholder property", async () => {
  const observedExpressions = [];
  const createMockCdp = (result) => ({
    evaluate: async (expression) => {
      observedExpressions.push(expression);
      return result;
    },
  });

  await assert.rejects(
    browserCheck.assertEnglishNativeControlPreconditions(
      createMockCdp({ language: "de-AT", dateValue: null }),
      "example-capture",
    ),
    /example-capture.*de-AT/u,
  );

  await assert.rejects(
    browserCheck.assertEnglishNativeControlPreconditions(
      createMockCdp({ language: "en-US", dateValue: "2099-01-01T00:00" }),
      "example-capture",
      { selector: "#example-date", expectedValue: "2026-11-20T08:00" },
    ),
    /example-capture.*#example-date.*2026-11-20T08:00.*2099-01-01T00:00/u,
  );

  await assert.doesNotReject(
    browserCheck.assertEnglishNativeControlPreconditions(
      createMockCdp({ language: "en-US", dateValue: null }),
      "example-capture",
    ),
    "A capture with no native date control to check must pass once the browser language is confirmed English.",
  );

  await assert.doesNotReject(
    browserCheck.assertEnglishNativeControlPreconditions(
      createMockCdp({ language: "en-US", dateValue: "2026-11-20T08:00" }),
      "example-capture",
      { selector: "#example-date", expectedValue: "2026-11-20T08:00" },
    ),
    "A capture whose native date input still holds its expected ISO value must pass.",
  );

  assert.ok(
    observedExpressions.some((expression) =>
      expression.includes('document.querySelector("#example-date")'),
    ),
    "The evaluated expression must query the supplied native date control selector.",
  );
  assert.ok(
    observedExpressions.every(
      (expression) => !expression.includes("placeholder"),
    ),
    "The native-control precondition must never read the placeholder property as proof of a rendered native format (see learnings/headless-chrome-native-controls-follow-host-locale.md).",
  );
});

function extractDockerfileInstructions(dockerfile) {
  return dockerfile
    .split(/\r?\n/u)
    .filter((line) => !/^\s*#/u.test(line))
    .join("\n");
}

test("frontend/Dockerfile.browser-check installs a real Linux Chromium and fixes en_US.UTF-8 using only apt/system packages, with no Playwright, Puppeteer, or other npm dependency", async () => {
  const dockerfile = await readFile(
    new URL("../Dockerfile.browser-check", import.meta.url),
    "utf8",
  );
  const instructions = extractDockerfileInstructions(dockerfile);

  assert.ok(
    !/playwright|puppeteer/iu.test(instructions),
    "The browser-check container image must not add Playwright, Puppeteer, or any other browser-automation npm dependency.",
  );
  assert.ok(
    !/\bnpm\b/iu.test(instructions),
    "The browser-check container image must never run npm itself: node_modules is installed only at container-run time by the Make targets, against a container-only volume, never baked into this image.",
  );
  assert.match(
    instructions,
    /apt-get install[\s\S]*?\bchromium\b/u,
    "The image must install the real (non-snap-transitional) Debian apt chromium package.",
  );
  assert.match(
    instructions,
    /\blocale-gen en_US\.UTF-8\b/u,
    "The image must generate the en_US.UTF-8 locale data that Linux Chromium's native controls render from.",
  );
  assert.match(
    instructions,
    /\bLANG=en_US\.UTF-8\b/u,
    "The image must fix LANG to en_US.UTF-8 regardless of the invoking host shell's own LANG.",
  );
  assert.match(
    instructions,
    /\bLC_ALL=en_US\.UTF-8\b/u,
    "The image must fix LC_ALL to en_US.UTF-8 regardless of the invoking host shell's own LC_ALL.",
  );
  assert.match(
    instructions,
    /\bCHROME_BIN=\/usr\/bin\/chromium\b/u,
    "The image must point CHROME_BIN at the installed chromium binary, which the project's existing findChrome() reads as its first candidate.",
  );
  assert.match(
    instructions,
    /COPY --from=jdk \/opt\/java\/openjdk \/opt\/java\/openjdk/u,
    "The image must supply the Java toolchain the backend's Gradle wrapper (./gradlew bootRun) needs, reused from the Eclipse Temurin stage rather than installed a second time from apt.",
  );
});

test("Makefile defines browser-check-image, user-guide-container, and browser-check-container Docker targets that never forward the host's LANG, LC_ALL, or LANGUAGE into the container", async () => {
  const makefile = await readFile(
    new URL("../../Makefile", import.meta.url),
    "utf8",
  );

  for (const volumeVariable of [
    "BROWSER_CHECK_IMAGE",
    "BROWSER_CHECK_NODE_MODULES_VOLUME",
  ]) {
    assert.match(
      makefile,
      new RegExp(`^${volumeVariable}\\s*(?::=|\\?=)`, "mu"),
      `Makefile must define ${volumeVariable}.`,
    );
  }

  const imageTargetMatch = makefile.match(
    /^browser-check-image:([^\n]*)\n((?:\t.*\n?)+)/mu,
  );
  assert.ok(
    imageTargetMatch,
    "Makefile must define a browser-check-image target.",
  );
  assert.match(
    imageTargetMatch[2],
    /(?:\$\(DOCKER\)|docker)\s+build\s+-f\s+frontend\/Dockerfile\.browser-check/u,
    "browser-check-image must build frontend/Dockerfile.browser-check.",
  );

  for (const [targetName, expectedCommand] of [
    ["user-guide-container", "make user-guide"],
    ["browser-check-container", "npm run browser-check"],
  ]) {
    const targetMatch = makefile.match(
      new RegExp(`^${targetName}:([^\\n]*)\\n((?:\\t.*\\n?)+)`, "mu"),
    );
    assert.ok(targetMatch, `Makefile must define a ${targetName} target.`);
    assert.match(
      targetMatch[1],
      /\bbrowser-check-image\b/u,
      `${targetName} must depend on browser-check-image so the container image is always built first.`,
    );
    const recipe = targetMatch[2];
    assert.match(
      recipe,
      /(?:\$\(DOCKER\)|docker)\s+run\s+--rm/u,
      `${targetName} must run the container with \`docker run --rm\` so it is disposable and never left behind.`,
    );
    assert.match(
      recipe,
      /-v\s+"\$\(CURDIR\):\/workspace"/u,
      `${targetName} must bind-mount the live repository into the container at /workspace.`,
    );
    assert.match(
      recipe,
      /-v\s+"\$\(BROWSER_CHECK_NODE_MODULES_VOLUME\):\/workspace\/frontend\/node_modules"/u,
      `${targetName} must shadow frontend/node_modules with a container-only named volume so its npm ci never overwrites the host's own (possibly non-Linux) node_modules.`,
    );
    const expectedCommandPattern = expectedCommand.replace(
      /[.*+?^${}()|[\]\\]/gu,
      "\\$&",
    );
    assert.match(
      recipe,
      new RegExp(expectedCommandPattern, "u"),
      `${targetName} must run the project's existing \`${expectedCommand}\` command, unchanged, inside the container.`,
    );
    assert.ok(
      !/-e\s+(?:LANG|LC_ALL|LANGUAGE)\b/u.test(recipe) &&
        !/--env(?:-file)?[\s=]+(?:LANG|LC_ALL|LANGUAGE)\b/u.test(recipe),
      `${targetName} must never forward the host's LANG, LC_ALL, or LANGUAGE into the container, so the image's own fixed en_US.UTF-8 locale always wins.`,
    );
  }
});
