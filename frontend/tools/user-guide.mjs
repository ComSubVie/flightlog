#!/usr/bin/env node

import { access, cp, mkdir, mkdtemp, readFile, readdir, rename, rm, writeFile } from 'node:fs/promises'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { randomUUID } from 'node:crypto'
import { createInterruptController, readLocalConfig, runBrowserChecks } from './browser-check.mjs'

const ROOT_DIR = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..')
const GUIDE_DIR = path.join(ROOT_DIR, 'docs', 'user-guide')
const CONTENT_DIR = path.join(ROOT_DIR, 'docs', 'user-guide-content')
const ROLES = ['admin', 'pilot', 'viewer']
const ROLE_CAPTURES = {
  admin: [
    'admin-users-access-desktop',
    'admin-manager-assignments-desktop',
    'admin-airfields-register-desktop',
    'admin-airfield-record-desktop',
  ],
  pilot: [
    'pilot-profile-record-desktop',
    'pilot-model-register-desktop',
    'pilot-model-record-desktop',
    'pilot-flights-register-desktop',
    'pilot-batteries-register-desktop',
    'pilot-battery-record-desktop',
    'pilot-maintenance-record-desktop',
  ],
  viewer: [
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
  ],
}
export const GUIDE_CAPTURES = ROLES.flatMap((role) => ROLE_CAPTURES[role])
const CAPTURE_TOKEN = /\{\{capture:([a-z0-9-]+)\|([^}\n]+)\}\}/gu
const LINK = /!?\[[^\]]*\]\(([^)]+)\)/gu
const PNG_SIGNATURE = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10])

function exists(filePath) {
  return access(filePath).then(() => true, (error) => {
    if (error?.code === 'ENOENT') return false
    throw error
  })
}

export function renderGuide(source, captureNames) {
  const found = new Set()
  const rendered = source.replace(CAPTURE_TOKEN, (_token, name, alt) => {
    if (!captureNames.has(name)) throw new Error(`Guide references unavailable screenshot "${name}".`)
    if (found.has(name)) throw new Error(`Guide repeats screenshot "${name}".`)
    found.add(name)
    const accessibleAlt = alt.trim()
    if (!accessibleAlt) throw new Error(`Screenshot "${name}" needs meaningful alternative text.`)
    return `![${accessibleAlt}](${name}.png)`
  })
  if (rendered.includes('{{capture:')) throw new Error('Guide contains a malformed screenshot reference.')
  return rendered
}

export function validateGuideLinks(markdown, files) {
  for (const [, target] of markdown.matchAll(LINK)) {
    if (/^(?:[a-z]+:|#)/iu.test(target)) continue
    const localPath = path.posix.normalize(target.split('#', 1)[0].replace(/^\.\//u, ''))
    if (localPath && !files.has(path.posix.normalize(localPath))) {
      throw new Error(`Generated guide link does not resolve: ${target}`)
    }
  }
}

export async function validateCaptures(captureDir) {
  const actual = (await readdir(captureDir)).filter((name) => name.endsWith('.png')).sort()
  const expected = GUIDE_CAPTURES.map((name) => `${name}.png`).sort()
  if (JSON.stringify(actual) !== JSON.stringify(expected)) {
    throw new Error('The browser journey did not produce the complete expected screenshot set.')
  }
  for (const name of expected) {
    const data = await readFile(path.join(captureDir, name))
    if (data.length <= PNG_SIGNATURE.length || !data.subarray(0, PNG_SIGNATURE.length).equals(PNG_SIGNATURE)) {
      throw new Error(`The browser journey produced an invalid screenshot (${name}).`)
    }
  }
}

function assertNoConfiguredSecrets(markdown, secrets) {
  for (const secret of secrets.filter(Boolean)) {
    if (markdown.includes(secret)) throw new Error('Generated guide text contains configured account data.')
  }
  if (/\bBearer\s+[A-Za-z0-9._~-]{12,}|\beyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\b/u.test(markdown)) {
    throw new Error('Generated guide text contains a credential-shaped value.')
  }
}

async function writeGeneratedGuides(stageDir, captureDir, secrets) {
  await validateCaptures(captureDir)
  const generatedFiles = new Map()
  for (const role of ROLES) {
    const sourcePath = path.join(CONTENT_DIR, `${role}.md`)
    const source = await readFile(sourcePath, 'utf8')
    const markdown = renderGuide(source, new Set(ROLE_CAPTURES[role]))
    const referenced = [...markdown.matchAll(/!\[[^\]]+\]\(([a-z0-9-]+)\.png\)/gu)]
      .map((match) => match[1]).sort()
    if (JSON.stringify(referenced) !== JSON.stringify([...ROLE_CAPTURES[role]].sort())) {
      throw new Error(`The ${role.toUpperCase()} guide does not reference its complete screenshot inventory.`)
    }
    assertNoConfiguredSecrets(markdown, secrets)
    generatedFiles.set(`${role}.md`, markdown)
  }
  generatedFiles.set('index.md', [
    '# FlightLog user guides',
    '',
    'Choose a guide for your account role:',
    '',
    ...ROLES.map((role) => `- [${role.toUpperCase()}](./${role}.md)`),
    '',
  ].join('\n'))
  const files = new Set([...generatedFiles.keys(), ...GUIDE_CAPTURES.map((name) => `${name}.png`)])
  for (const [fileName, markdown] of generatedFiles) {
    validateGuideLinks(markdown, files)
    await writeFile(path.join(stageDir, fileName), markdown, { flag: 'wx' })
  }
  for (const name of GUIDE_CAPTURES) {
    await rename(path.join(captureDir, `${name}.png`), path.join(stageDir, `${name}.png`))
  }
  for (const fileName of files) {
    if (!(await exists(path.join(stageDir, fileName)))) {
      throw new Error(`Generated guide output is missing ${fileName}.`)
    }
  }
}

async function installCompleteOutput(stageDir, outputDir, remove = rm) {
  const parentDir = path.dirname(outputDir)
  const backupDir = path.join(parentDir, `.user-guide-backup-${randomUUID()}`)
  const rollbackDir = path.join(parentDir, `.user-guide-rollback-${randomUUID()}`)
  const stageName = path.basename(stageDir)
  const failedDir = path.join(parentDir, `.user-guide-failed-${randomUUID()}`)
  let previousMoved = false
  try {
    await cp(outputDir, rollbackDir, { recursive: true, errorOnExist: true, force: false })
    await rename(outputDir, backupDir)
    previousMoved = true
    await rename(path.join(backupDir, stageName), outputDir)
  } catch (error) {
    if (previousMoved && !(await exists(outputDir))) {
      try {
        await rename(rollbackDir, outputDir)
      } catch {
        throw new Error('Could not restore the previous complete user guide output.')
      }
    }
    await rm(backupDir, { recursive: true, force: true })
    await rm(rollbackDir, { recursive: true, force: true })
    throw error
  }
  if (previousMoved) {
    try {
      await remove(backupDir, { recursive: true, force: true })
    } catch {
      try {
        await rename(outputDir, failedDir)
        await rename(rollbackDir, outputDir)
      } catch {
        throw new Error('Output cleanup failed and the previous complete user guide output could not be restored.')
      }
      await rm(backupDir, { recursive: true, force: true })
      await rm(failedDir, { recursive: true, force: true })
      throw new Error('User guides were not replaced because output cleanup failed; the previous complete output was restored.')
    }
    try {
      await remove(rollbackDir, { recursive: true, force: true })
    } catch {
      try {
        await rename(outputDir, failedDir)
        await rename(rollbackDir, outputDir)
      } catch {
        throw new Error('Output cleanup failed and the previous complete user guide output could not be restored.')
      }
      await rm(backupDir, { recursive: true, force: true })
      await rm(failedDir, { recursive: true, force: true })
      throw new Error('User guides were not replaced because rollback cleanup failed; the previous complete output was restored.')
    }
  }
}

export async function generateAtomically(outputDir, generate, { remove = rm } = {}) {
  const hadPreviousOutput = await exists(outputDir)
  await mkdir(outputDir, { recursive: true })
  const stageDir = await mkdtemp(path.join(outputDir, '.staging-'))
  try {
    await generate(stageDir)
    await installCompleteOutput(stageDir, outputDir, remove)
  } catch (error) {
    try {
      await rm(stageDir, { recursive: true, force: true })
      if (!hadPreviousOutput) await rm(outputDir, { recursive: true, force: true })
    } catch {
      throw new Error('User-guide generation failed and temporary-output cleanup also failed.')
    }
    throw error
  }
}

export async function generateUserGuides({
  outputDir = GUIDE_DIR,
  contentDir = CONTENT_DIR,
  runJourneys = runBrowserChecks,
  report = (message) => console.log(message),
} = {}) {
  const resolvedOutput = path.resolve(outputDir)
  const resolvedContent = path.resolve(contentDir)
  if (resolvedOutput !== GUIDE_DIR || resolvedContent !== CONTENT_DIR) {
    throw new Error('User-guide output and authored content locations are fixed by the repository.')
  }
  await generateAtomically(GUIDE_DIR, async (stageDir) => {
    const captureDir = path.join(stageDir, 'captures')
    report('Running the existing isolated real-browser role journeys…')
    await runJourneys({ captureDir, report })
    const config = await readLocalConfig()
    await writeGeneratedGuides(stageDir, captureDir, [config.adminUsername, config.adminPassword])
    await rm(captureDir, { recursive: true, force: true })
  })
  report('User guides: PASS (ADMIN, PILOT, VIEWER)')
}

export async function runCli({ args = process.argv.slice(2), stdout = console.log, stderr = console.error } = {}) {
  if (args.length > 0) {
    stderr('Usage: make user-guide (the command accepts no options).')
    return 2
  }
  const interrupts = createInterruptController()
  try {
    await generateUserGuides({ report: stdout, runJourneys: ({ captureDir, report }) => runBrowserChecks({
      captureDir,
      signal: interrupts.signal,
      report,
    }) })
    return 0
  } catch (error) {
    const message = error instanceof Error ? error.message : 'Unexpected user-guide generation failure.'
    stderr(`User-guide generation: FAIL — ${message}`)
    return 1
  } finally {
    interrupts.dispose()
  }
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  process.exitCode = await runCli()
}
