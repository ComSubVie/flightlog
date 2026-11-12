import assert from 'node:assert/strict'
import { mkdir, mkdtemp, readFile, readdir, rm, writeFile } from 'node:fs/promises'
import os from 'node:os'
import path from 'node:path'
import { test } from 'node:test'
import { createHash } from 'node:crypto'
import { fileURLToPath } from 'node:url'
import { JSDOM } from 'jsdom'
import { executeBrowserChecks, resolveUniqueOption } from './browser-check.mjs'
import * as browserCheck from './browser-check.mjs'
import {
  generateAtomically, GUIDE_CAPTURES, renderGuide, runCli, validateCaptures, validateGuideLinks,
} from './user-guide.mjs'

const PNG_SIGNATURE = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10])

async function snapshotTree(root) {
  const files = new Map()
  async function visit(directory, prefix = '') {
    for (const entry of (await readdir(directory, { withFileTypes: true })).sort((a, b) => a.name.localeCompare(b.name))) {
      const relative = path.posix.join(prefix, entry.name)
      const absolute = path.join(directory, entry.name)
      if (entry.isDirectory()) await visit(absolute, relative)
      else files.set(relative, createHash('sha256').update(await readFile(absolute)).digest('hex'))
    }
  }
  await visit(root)
  return files
}

test('guide rendering requires available captures and meaningful alternative text', () => {
  const source = '{{capture:pilot-model-record|Pilot model record with a synthetic model.}}'
  assert.equal(
    renderGuide(source, new Set(['pilot-model-record'])),
    '![Pilot model record with a synthetic model.](pilot-model-record.png)',
  )
  assert.throws(() => renderGuide('{{capture:missing|Missing image}}', new Set()), /unavailable screenshot/u)
  assert.throws(() => renderGuide('{{capture:present|   }}', new Set(['present'])), /meaningful alternative text/u)
})

test('generated local links are checked against the output inventory', () => {
  validateGuideLinks('[Pilot](./pilot.md) and ![Model](pilot-model-record.png)', new Set([
    'pilot.md',
    'pilot-model-record.png',
  ]))
  assert.throws(() => validateGuideLinks('[Missing](missing.md)', new Set()), /does not resolve/u)
})

test('expanded journey selectors wait for readiness and reject zero or ambiguous matches', () => {
  const options = [
    { value: '1', text: 'Synthetic pilot · PILOT', disabled: false },
    { value: '2', text: 'Other pilot · PILOT', disabled: false },
  ]
  assert.equal(resolveUniqueOption({ enabled: false, options }, 'Synthetic pilot'), null)
  assert.throws(() => resolveUniqueOption({ enabled: true, options: [] }, 'Synthetic pilot'), /No enabled selector option/u)
  assert.throws(() => resolveUniqueOption({ enabled: true, options }, 'pilot'), /More than one enabled selector option/u)
  assert.equal(resolveUniqueOption({ enabled: true, options }, 'Synthetic pilot'), '1')
  assert.equal(resolveUniqueOption({ enabled: true, options }, 'Synthetic pilot · PILOT', { exact: true }), '1')
})

test('browser battery cycle lookup handles CSS-uppercase labels and rejects invalid DOM values', () => {
  const renderedCycleCell = [{
    labels: [{ semanticText: 'Cycles', renderedText: 'CYCLES' }],
    displayedValues: ['1'],
  }]
  assert.equal(renderedCycleCell[0].labels[0].renderedText, 'CYCLES')
  const displayedIntegerLookup = typeof browserCheck.readDisplayedInteger === 'function'
    ? browserCheck.readDisplayedInteger
    // Keep a pre-fix run assertion-based: this is the original innerText lookup and null coercion.
    : (cells, label) => Number(cells.find((cell) =>
      cell.labels.some((item) => item.renderedText.trim() === label))?.displayedValues[0] ?? null)
  assert.equal(displayedIntegerLookup(renderedCycleCell, 'Cycles'), 1)

  if (typeof browserCheck.readDisplayedInteger !== 'function') return

  assert.throws(
    () => displayedIntegerLookup([], 'Cycles'),
    /no matching "Cycles" detail label was found/u,
  )
  assert.throws(
    () => displayedIntegerLookup([
      ...renderedCycleCell,
      { labels: [{ semanticText: 'Cycles', renderedText: 'CYCLES' }], displayedValues: ['1'] },
    ], 'Cycles'),
    /found 2 matching "Cycles" labels/u,
  )
  assert.throws(
    () => displayedIntegerLookup([{
      labels: [{ semanticText: 'Cycles', renderedText: 'CYCLES' }],
      displayedValues: [],
    }], 'Cycles'),
    /has no displayed value/u,
  )
  assert.throws(
    () => displayedIntegerLookup([{
      labels: [{ semanticText: 'Cycles', renderedText: 'CYCLES' }],
      displayedValues: ['1', '2'],
    }], 'Cycles'),
    /has 2 displayed values/u,
  )
  assert.throws(
    () => displayedIntegerLookup([{
      labels: [{ semanticText: 'Cycles', renderedText: 'CYCLES' }],
      displayedValues: ['  '],
    }], 'Cycles'),
    /value is blank/u,
  )
  assert.throws(
    () => displayedIntegerLookup([{
      labels: [{ semanticText: 'Cycles', renderedText: 'CYCLES' }],
      displayedValues: ['1.5'],
    }], 'Cycles'),
    /value is not an integer/u,
  )

  if (typeof browserCheck.collectDetailCells !== 'function') return
  const dom = new JSDOM('<div class="detail-cell"><span>Cycles</span><strong>1</strong></div>')
  const { document, HTMLElement } = dom.window
  const value = document.querySelector('strong')
  // jsdom has no layout or innerText; model Chrome's hidden-element innerText and layout boxes.
  Object.defineProperty(HTMLElement.prototype, 'innerText', { get() { return this.textContent } })
  value.getClientRects = () => value.style.display === 'none' ? [] : [{}]
  const lookup = () => displayedIntegerLookup(
    browserCheck.collectDetailCells(document, browserCheck.isDisplayed), 'Cycles',
  )
  assert.equal(lookup(), 1)
  value.style.display = 'none'
  assert.equal(value.innerText, '1')
  assert.throws(lookup, /has no displayed value/u)
  value.style.display = ''
  value.parentElement.style.visibility = 'hidden'
  assert.throws(lookup, /has no displayed value/u)
  value.parentElement.style.visibility = ''
  assert.equal(lookup(), 1)
  dom.window.close()
})

test('battery cycle subtitle matches the same record before charge, after charge and reload', () => {
  if (typeof browserCheck.assertBatteryCycleSubtitle !== 'function') return
  const snapshot = (count, path = '/batteries/42') => ({
    path, subtitles: [`Battery pack · 3 cells · ${count} recorded cycles`],
  })
  const check = browserCheck.assertBatteryCycleSubtitle
  check(snapshot(0), 42, 0)
  check(snapshot(1), 42, 1)
  check(snapshot(1), 42, 1)
  assert.throws(() => check(snapshot(0), 42, 1), /displayed 0 cycles, expected 1/u)
  assert.throws(() => check(snapshot(1, '/batteries/43'), 42, 1), /unexpected detail route/u)
  assert.throws(() => check({ path: '/batteries/42', subtitles: [] }, 42, 1), /expected one displayed subtitle/u)
  assert.throws(() => check({ path: '/batteries/42', subtitles: ['invalid'] }, 42, 1), /invalid displayed subtitle/u)
  assert.throws(() => check({ path: '/batteries/42', subtitles: [snapshot(1).subtitles[0], snapshot(1).subtitles[0]] }, 42, 1), /found 2/u)
})

test('the 21 screenshot names are complete and capture validation rejects extras or omissions', async () => {
  const expected = [
    'admin-users-access-desktop',
    'admin-manager-assignments-desktop',
    'admin-airfields-register-desktop',
    'admin-airfield-record-desktop',
    'pilot-profile-record-desktop',
    'pilot-model-register-desktop',
    'pilot-model-record-desktop',
    'pilot-flights-register-desktop',
    'pilot-batteries-register-desktop',
    'pilot-battery-record-desktop',
    'pilot-maintenance-record-desktop',
    'viewer-pilots-register-desktop',
    'viewer-pilot-record-desktop',
    'viewer-model-register-desktop',
    'viewer-model-record-desktop',
    'viewer-airfields-register-desktop',
    'viewer-airfield-record-desktop',
    'viewer-flights-register-desktop',
    'viewer-flight-record-desktop',
    'viewer-batteries-register-desktop',
    'viewer-battery-record-desktop',
  ]
  assert.deepEqual(GUIDE_CAPTURES, expected)
  assert.equal(GUIDE_CAPTURES.length, 21)
  assert.equal(new Set(GUIDE_CAPTURES).size, 21)
  const temporaryDir = await mkdtemp(path.join(os.tmpdir(), 'flightlog-guide-captures-'))
  try {
    for (const name of GUIDE_CAPTURES) await writeFile(path.join(temporaryDir, `${name}.png`), Buffer.concat([PNG_SIGNATURE, Buffer.from([0])]))
    await validateCaptures(temporaryDir)
    await writeFile(path.join(temporaryDir, 'unexpected.png'), Buffer.concat([PNG_SIGNATURE, Buffer.from([0])]))
    await assert.rejects(validateCaptures(temporaryDir), /complete expected screenshot set/u)
  } finally {
    await rm(temporaryDir, { recursive: true, force: true })
  }
})

test('authored role guides reference the complete role-specific capture inventory', async () => {
  const contentDir = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../docs/user-guide-content')
  const references = []
  for (const role of ['admin', 'pilot', 'viewer']) {
    const markdown = await readFile(path.join(contentDir, `${role}.md`), 'utf8')
    references.push(...[...markdown.matchAll(/\{\{capture:([a-z0-9-]+)\|([^}\n]+)\}\}/gu)]
      .map((match) => match[1]))
  }
  assert.equal(references.length, 21)
  assert.deepEqual([...references].sort(), [...GUIDE_CAPTURES].sort())
  const browserRunner = await readFile(new URL('./browser-check.mjs', import.meta.url), 'utf8')
  for (const name of GUIDE_CAPTURES) {
    assert.ok(browserRunner.includes(`'${name}'`), `The real-browser runner must capture ${name}.`)
  }
  assert.match(browserRunner, /capture\(item\.list, item\.identity\)/u)
  assert.match(browserRunner, /capture\(item\.detail, item\.identity, item\.captureSelectors\)/u)
})

test('failed prerequisites or journeys preserve every byte of the previous complete output', async () => {
  const temporaryDir = await mkdtemp(path.join(os.tmpdir(), 'flightlog-guide-test-'))
  const outputDir = path.join(temporaryDir, 'user-guide')
  try {
    await mkdir(path.join(outputDir, 'assets'), { recursive: true })
    await writeFile(path.join(outputDir, 'index.md'), '# Previous complete guide\n')
    await writeFile(path.join(outputDir, 'assets', 'prior.png'), Buffer.from([1, 2, 3, 4]))
    const before = await snapshotTree(outputDir)
    await assert.rejects(generateAtomically(outputDir, async (stageDir) => {
      await writeFile(path.join(stageDir, 'index.md'), '# Incomplete guide\n')
      throw new Error('The task journey failed before output replacement.')
    }), /task journey failed/u)
    assert.deepEqual(await snapshotTree(outputDir), before)
    assert.deepEqual((await readdir(outputDir)).sort(), ['assets', 'index.md'])

    await assert.rejects(generateAtomically(outputDir, async () => {
      throw new Error('Chrome is unavailable; no captures were written.')
    }), /Chrome is unavailable/u)
    assert.deepEqual(await snapshotTree(outputDir), before)
  } finally {
    await rm(temporaryDir, { recursive: true, force: true })
  }
})

test('owned process cleanup failure is explicit and preserves the previous guide tree', async () => {
  const temporaryDir = await mkdtemp(path.join(os.tmpdir(), 'flightlog-guide-cleanup-'))
  const outputDir = path.join(temporaryDir, 'user-guide')
  const cleaned = []
  try {
    await mkdir(outputDir)
    await writeFile(path.join(outputDir, 'index.md'), '# Prior complete tree\n')
    const before = await snapshotTree(outputDir)
    const adapters = {
      loadConfig: async () => ({ adminUsername: 'synthetic-admin', adminPassword: 'local-only-password' }),
      findBrowser: async () => '/local/chrome',
      checkPort: async () => {},
      startService: async (name) => ({
        cleanup: async () => {
          cleaned.push(name)
          if (name === 'frontend') throw new Error('simulated owned cleanup failure')
        },
      }),
      waitForService: async () => {},
      startBrowser: async () => ({ cleanup: async () => { cleaned.push('browser') } }),
      runScenarios: async (_browser, _config, _signal, report) => report('ADMIN: synthetic scenario'),
    }
    await assert.rejects(generateAtomically(outputDir, async (stageDir) => {
      await executeBrowserChecks({ adapters, report: () => {} })
      await writeFile(path.join(stageDir, 'index.md'), '# Must not replace\n')
    }), /failed to clean up/u)
    assert.deepEqual(cleaned.sort(), ['backend', 'browser', 'frontend'])
    assert.deepEqual(await snapshotTree(outputDir), before)
  } finally {
    await rm(temporaryDir, { recursive: true, force: true })
  }
})

test('output backup cleanup failure restores the exact previous tree and removes staging', async () => {
  const temporaryDir = await mkdtemp(path.join(os.tmpdir(), 'flightlog-guide-backup-cleanup-'))
  const outputDir = path.join(temporaryDir, 'user-guide')
  let injected = false
  try {
    await mkdir(path.join(outputDir, 'nested'), { recursive: true })
    await writeFile(path.join(outputDir, 'index.md'), '# Prior complete guide\n')
    await writeFile(path.join(outputDir, 'nested', 'prior.png'), Buffer.from([8, 6, 7, 5]))
    const before = await snapshotTree(outputDir)
    await assert.rejects(generateAtomically(outputDir, async (stageDir) => {
      await writeFile(path.join(stageDir, 'index.md'), '# New complete guide\n')
    }, {
      remove: async (target, options) => {
        if (!injected && path.basename(target).startsWith('.user-guide-backup-')) {
          injected = true
          throw new Error('simulated output-backup cleanup failure')
        }
        await rm(target, options)
      },
    }), /previous complete output was restored/u)
    assert.equal(injected, true)
    assert.deepEqual(await snapshotTree(outputDir), before)
    assert.deepEqual((await readdir(outputDir)).sort(), ['index.md', 'nested'])
    assert.deepEqual((await readdir(temporaryDir)).sort(), ['user-guide'])
  } finally {
    await rm(temporaryDir, { recursive: true, force: true })
  }
})

test('a complete output atomically replaces the previous guide', async () => {
  const temporaryDir = await mkdtemp(path.join(os.tmpdir(), 'flightlog-guide-test-'))
  const outputDir = path.join(temporaryDir, 'user-guide')
  try {
    await mkdir(outputDir)
    await writeFile(path.join(outputDir, 'old.md'), 'old')
    await generateAtomically(outputDir, async (stageDir) => {
      await writeFile(path.join(stageDir, 'index.md'), '# Complete guide\n')
    })
    assert.equal(await readFile(path.join(outputDir, 'index.md'), 'utf8'), '# Complete guide\n')
    assert.deepEqual(await readdir(outputDir), ['index.md'])
  } finally {
    await rm(temporaryDir, { recursive: true, force: true })
  }
})

test('unsupported guide invocations fail without generation', async () => {
  const output = []
  const status = await runCli({ args: ['--partial'], stderr: (message) => output.push(message) })
  assert.equal(status, 2)
  assert.match(output.join('\n'), /accepts no options/u)
})
