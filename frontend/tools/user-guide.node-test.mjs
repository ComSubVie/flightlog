import assert from 'node:assert/strict'
import { mkdir, mkdtemp, readFile, readdir, rm, writeFile } from 'node:fs/promises'
import os from 'node:os'
import path from 'node:path'
import { test } from 'node:test'
import { generateAtomically, renderGuide, runCli, validateGuideLinks } from './user-guide.mjs'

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

test('an unsuccessful journey leaves the previous complete output untouched', async () => {
  const temporaryDir = await mkdtemp(path.join(os.tmpdir(), 'flightlog-guide-test-'))
  const outputDir = path.join(temporaryDir, 'user-guide')
  try {
    const previousGuide = '# Previous complete guide\n'
    await mkdir(outputDir)
    await writeFile(path.join(outputDir, 'index.md'), previousGuide)
    await assert.rejects(generateAtomically(outputDir, async (stageDir) => {
      await writeFile(path.join(stageDir, 'index.md'), '# Incomplete guide\n')
      throw new Error('simulated journey failure')
    }), /simulated journey failure/u)
    assert.equal(await readFile(path.join(outputDir, 'index.md'), 'utf8'), previousGuide)
    assert.deepEqual(await readdir(outputDir), ['index.md'])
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
