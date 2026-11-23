import assert from 'node:assert/strict'
import { spawn, spawnSync } from 'node:child_process'
import { EventEmitter } from 'node:events'
import { mkdir, mkdtemp, readFile, readdir, rm, writeFile } from 'node:fs/promises'
import { createServer } from 'node:net'
import { once } from 'node:events'
import { fileURLToPath } from 'node:url'
import os from 'node:os'
import path from 'node:path'
import { test } from 'node:test'
import {
  assertPortAvailable,
  createBackendLaunchConfig,
  createFeatureBrowserEvidence,
  createInterruptController,
  executeBrowserChecks,
  runCli as runBrowserCheckCli,
  runBrowserChecks,
  persistFeatureBrowserEvidence,
} from './browser-check.mjs'

const config = { adminUsername: 'local-admin', adminPassword: 'local-secret' }
const cliFixture = fileURLToPath(new URL('./browser-check.cli-fixture.mjs', import.meta.url))
const featureEvidenceFilename = 'feature-t7-flight-editor-browser.json'

function evidenceFixture() {
  return createFeatureBrowserEvidence({
    browserConfiguration: {
      userAgent: 'synthetic-browser',
      viewport: { width: 800, height: 600, deviceScaleFactor: 1 },
      frontendUrl: 'http://synthetic.invalid',
      backendUrl: 'http://synthetic-api.invalid',
      interactionSurface: 'synthetic test fixture',
    },
    setup: {
      latePageProfileNames: ['Synthetic Guide Pilot'],
      pilotCreationPage: 3,
      pilotId: 'synthetic-pilot-id',
      pilotPageIndex: null,
      modelId: 'synthetic-model-id',
      airfieldId: 'synthetic-airfield-id',
    },
    scenarios: [{ name: 'synthetic-browser-scenario', result: 'pass' }],
    scenarioFailures: [],
  })
}

function evidenceAdapters(directory) {
  return adapters({
    async runScenarios() {
      await persistFeatureBrowserEvidence(directory, evidenceFixture())
    },
  })
}

test('standalone runner and CLI carry selected settings through scenario execution to evidence output', async (context) => {
  const temporaryDirectory = await mkdtemp(path.join(os.tmpdir(), 'flightlog-browser-boundary-'))
  const priorCanonical = process.env.FLIGHTLOG_BROWSER_EVIDENCE_DIR
  const priorLegacy = process.env.FEATURE_T7_EVIDENCE_DIR
  const warnings = []
  const originalWarn = console.warn
  const originalCwd = process.cwd()
  console.warn = (message) => warnings.push(String(message))
  try {
    process.chdir(temporaryDirectory)
    const setEnvironment = (canonical, legacy) => {
      if (canonical === undefined) delete process.env.FLIGHTLOG_BROWSER_EVIDENCE_DIR
      else process.env.FLIGHTLOG_BROWSER_EVIDENCE_DIR = canonical
      if (legacy === undefined) delete process.env.FEATURE_T7_EVIDENCE_DIR
      else process.env.FEATURE_T7_EVIDENCE_DIR = legacy
      warnings.length = 0
    }
    const invokeRunner = async (evidenceDir) => {
      const selected = []
      await runBrowserChecks({
        ...(evidenceDir === undefined ? {} : { evidenceDir }),
        createAdapters(_captureDir, directory) {
          selected.push(directory)
          return evidenceAdapters(directory)
        },
        report() {},
      })
      return selected.at(-1)
    }
    const invokeCli = async () => {
      const selected = []
      const errors = []
      const status = await runBrowserCheckCli({
        createAdapters(_captureDir, directory) {
          selected.push(directory)
          return evidenceAdapters(directory)
        },
        stdout() {},
        stderr(message) { errors.push(String(message)) },
      })
      return { status, selected: selected.at(-1), errors }
    }
    const assertEvidence = async (directory) => {
      const target = path.resolve(directory, featureEvidenceFilename)
      const evidence = JSON.parse(await readFile(target, 'utf8'))
      assert.deepEqual(Object.keys(evidence).sort(), [
        'browserConfiguration',
        'evidenceVersion',
        'runner',
        'scenarioFailures',
        'scenarios',
        'syntheticSetup',
      ])
      assert.equal(evidence.evidenceVersion, 1)
      assert.equal(evidence.runner, 'frontend/tools/browser-check.mjs')
      assert.deepEqual(evidence.browserConfiguration, evidenceFixture().browserConfiguration)
      assert.deepEqual(evidence.syntheticSetup, {
        pilotRegistration: '/register',
        bootstrapAdministrator: 'configured local synthetic bootstrap account',
        pilotManagerAssignment: 'ADMIN UI, exact username and PILOT role option',
        supportPilotProfiles: 1,
        profileCreationPage: 3,
        targetPilotId: 'synthetic-pilot-id',
        targetPilotProfilePage: null,
        featureModelId: 'synthetic-model-id',
        featureAirfieldId: 'synthetic-airfield-id',
      })
      assert.deepEqual(evidence.scenarios, evidenceFixture().scenarios)
      assert.deepEqual(evidence.scenarioFailures, [])
      return target
    }
    const assertPathFreeWarning = (expectedMessage, ...secretPaths) => {
      assert.equal(warnings.length, 1)
      assert.match(warnings[0], expectedMessage)
      for (const secretPath of secretPaths) {
        assert.equal(warnings[0].includes(secretPath), false)
      }
    }

    await context.test('canonical only writes to the selected runner and CLI destinations', async () => {
      const runnerDirectory = path.join(temporaryDirectory, 'canonical-runner')
      const cliDirectory = path.join(temporaryDirectory, 'canonical-cli')
      setEnvironment(runnerDirectory, undefined)
      assert.equal(await invokeRunner(), runnerDirectory)
      await assertEvidence(runnerDirectory)
      assert.deepEqual(warnings, [])
      setEnvironment(cliDirectory, undefined)
      const cli = await invokeCli()
      assert.equal(cli.status, 0)
      assert.equal(cli.selected, cliDirectory)
      assert.deepEqual(cli.errors, [])
      await assertEvidence(cliDirectory)
      assert.deepEqual(warnings, [])
    })
    await context.test('legacy only falls back with a path-free warning', async () => {
      const runnerDirectory = path.join(temporaryDirectory, 'legacy-runner')
      const cliDirectory = path.join(temporaryDirectory, 'legacy-cli')
      setEnvironment(undefined, runnerDirectory)
      assert.equal(await invokeRunner(), runnerDirectory)
      await assertEvidence(runnerDirectory)
      assertPathFreeWarning(/FEATURE_T7_EVIDENCE_DIR is deprecated; use FLIGHTLOG_BROWSER_EVIDENCE_DIR instead/u, runnerDirectory)
      setEnvironment(undefined, cliDirectory)
      const cli = await invokeCli()
      assert.equal(cli.status, 0)
      assert.equal(cli.selected, cliDirectory)
      await assertEvidence(cliDirectory)
      assertPathFreeWarning(/FEATURE_T7_EVIDENCE_DIR is deprecated; use FLIGHTLOG_BROWSER_EVIDENCE_DIR instead/u, cliDirectory)
    })
    await context.test('canonical wins when both settings are present', async () => {
      const canonicalRunner = path.join(temporaryDirectory, 'canonical-precedence-runner')
      const legacyRunner = path.join(temporaryDirectory, 'ignored-legacy-runner')
      setEnvironment(canonicalRunner, legacyRunner)
      assert.equal(await invokeRunner(), canonicalRunner)
      await assertEvidence(canonicalRunner)
      assertPathFreeWarning(/FEATURE_T7_EVIDENCE_DIR is deprecated and ignored because FLIGHTLOG_BROWSER_EVIDENCE_DIR is set/u, canonicalRunner, legacyRunner)
      const canonicalCli = path.join(temporaryDirectory, 'canonical-precedence-cli')
      const legacyCli = path.join(temporaryDirectory, 'ignored-legacy-cli')
      setEnvironment(canonicalCli, legacyCli)
      const cli = await invokeCli()
      assert.equal(cli.status, 0)
      assert.equal(cli.selected, canonicalCli)
      await assertEvidence(canonicalCli)
      assertPathFreeWarning(/FEATURE_T7_EVIDENCE_DIR is deprecated and ignored because FLIGHTLOG_BROWSER_EVIDENCE_DIR is set/u, canonicalCli, legacyCli)
      await assert.rejects(readdir(legacyRunner), { code: 'ENOENT' })
      await assert.rejects(readdir(legacyCli), { code: 'ENOENT' })
    })
    await context.test('no configuration produces no evidence through runner or CLI', async () => {
      const noEvidenceDirectory = path.join(temporaryDirectory, 'no-evidence-working-directory')
      await mkdir(noEvidenceDirectory)
      try {
        process.chdir(noEvidenceDirectory)
        setEnvironment(undefined, undefined)
        assert.equal(await invokeRunner(), undefined)
        assert.deepEqual(warnings, [])
        const cli = await invokeCli()
        assert.equal(cli.status, 0)
        assert.equal(cli.selected, undefined)
        assert.deepEqual(cli.errors, [])
        assert.deepEqual(warnings, [])
        assert.deepEqual(await readdir(noEvidenceDirectory), [])
      } finally {
        process.chdir(temporaryDirectory)
      }
    })
    await context.test('explicit directory and empty argument override environment', async () => {
      const environmentDirectory = path.join(temporaryDirectory, 'explicit-env')
      const legacyDirectory = path.join(temporaryDirectory, 'explicit-legacy')
      const explicitDirectory = path.join(temporaryDirectory, 'explicit-argument')
      setEnvironment(environmentDirectory, legacyDirectory)
      assert.equal(await invokeRunner(explicitDirectory), explicitDirectory)
      await assertEvidence(explicitDirectory)
      assert.deepEqual(warnings, [])
      assert.equal(await invokeRunner(''), undefined)
      assert.deepEqual(warnings, [])
      for (const directory of [environmentDirectory, legacyDirectory, path.join(temporaryDirectory, 'empty')]) {
        await assert.rejects(readdir(directory), { code: 'ENOENT' })
      }
    })
    await context.test('relative destinations resolve from the invoking working directory', async () => {
      const runnerDirectory = 'relative-runner-evidence'
      setEnvironment(runnerDirectory, undefined)
      assert.equal(await invokeRunner(), runnerDirectory)
      await assertEvidence(runnerDirectory)
      const cliDirectory = 'relative-cli-evidence'
      setEnvironment(cliDirectory, undefined)
      const cli = await invokeCli()
      assert.equal(cli.status, 0)
      assert.equal(cli.selected, cliDirectory)
      await assertEvidence(cliDirectory)
      assert.deepEqual(warnings, [])
    })
    await context.test('filesystem write failures reject the runner and fail the CLI', async () => {
      const blocker = path.join(temporaryDirectory, 'not-a-directory')
      await writeFile(blocker, 'synthetic blocker')
      const failedDirectory = path.join(blocker, 'evidence')
      setEnvironment(failedDirectory, undefined)
      await assert.rejects(invokeRunner(), (error) =>
        ['EEXIST', 'ENOTDIR'].includes(error.code))
      assert.deepEqual(warnings, [])

      const cliBlocker = path.join(temporaryDirectory, 'cli-not-a-directory')
      await writeFile(cliBlocker, 'synthetic blocker')
      const cliDirectory = path.join(cliBlocker, 'evidence')
      setEnvironment(cliDirectory, undefined)
      const cli = await invokeCli()
      assert.equal(cli.status, 1)
      assert.equal(cli.selected, cliDirectory)
      assert.match(cli.errors.join('\n'), /Browser checks: FAIL/u)
      assert.match(cli.errors.join('\n'), /EEXIST|ENOTDIR/u)
    })
  } finally {
    process.chdir(originalCwd)
    if (priorCanonical === undefined) delete process.env.FLIGHTLOG_BROWSER_EVIDENCE_DIR
    else process.env.FLIGHTLOG_BROWSER_EVIDENCE_DIR = priorCanonical
    if (priorLegacy === undefined) delete process.env.FEATURE_T7_EVIDENCE_DIR
    else process.env.FEATURE_T7_EVIDENCE_DIR = priorLegacy
    console.warn = originalWarn
    await rm(temporaryDirectory, { recursive: true, force: true })
  }
})

test('backend launch ignores injected datasource, profile, and config overrides', () => {
  const overrides = {
    SPRING_DATASOURCE_URL: 'jdbc:h2:file:/user-data/should-never-open',
    SPRING_DATASOURCE_USERNAME: 'injected-user',
    SPRING_DATASOURCE_PASSWORD: 'injected-password',
    SPRING_PROFILES_ACTIVE: 'production',
    SPRING_CONFIG_LOCATION: 'file:/user-config/application.yml',
    SPRING_CONFIG_ADDITIONAL_LOCATION: 'file:/additional-config/',
    SPRING_APPLICATION_JSON: '{"spring":{"datasource":{"url":"jdbc:h2:file:/json-override"}}}',
    JAVA_TOOL_OPTIONS: '-Dspring.datasource.url=jdbc:h2:file:/java-override',
    JDK_JAVA_OPTIONS: '-Dspring.profiles.active=production',
    GRADLE_OPTS: '-Dspring.config.location=file:/gradle-override.yml',
  }
  const config = {
    adminUsername: 'synthetic-admin',
    adminPassword: 'synthetic-password',
    childEnv: { ...overrides, JWT_SECRET: 'synthetic-jwt-secret' },
  }
  const first = createBackendLaunchConfig(config, { PATH: '/synthetic/path', ...overrides }, 'isolated-run-one')
  const second = createBackendLaunchConfig(config, { PATH: '/synthetic/path', ...overrides }, 'isolated-run-two')
  const serializedLaunch = JSON.stringify([first, second])

  assert.match(first.env.SPRING_DATASOURCE_URL, /^jdbc:h2:mem:flightlog-browser-check-isolated-run-one;/u)
  assert.equal(first.env.SPRING_DATASOURCE_USERNAME, 'sa')
  assert.equal(first.env.SPRING_DATASOURCE_PASSWORD, '')
  assert.equal(first.env.PATH, '/synthetic/path')
  assert.equal(first.env.JWT_SECRET, 'synthetic-jwt-secret')
  assert.notEqual(first.env.SPRING_DATASOURCE_URL, second.env.SPRING_DATASOURCE_URL)
  assert.ok(first.args.includes(`--spring.datasource.url=${first.env.SPRING_DATASOURCE_URL}`))
  assert.ok(first.args.includes('--spring.datasource.username=sa'))
  assert.ok(first.args.includes('--spring.datasource.password='))
  assert.ok(first.args.includes('--spring.config.location=classpath:/application.yml'))
  assert.ok(first.args.includes('--spring.profiles.active='))
  for (const name of Object.keys(overrides).filter((key) => !key.startsWith('SPRING_DATASOURCE_'))) {
    assert.equal(Object.hasOwn(first.env, name), false, `${name} must not reach the backend environment`)
  }
  for (const unsafeValue of Object.values(overrides)) assert.equal(serializedLaunch.includes(unsafeValue), false)
})

function adapters(overrides = {}) {
  const events = []
  const defaults = {
    async loadConfig() { return config },
    async findBrowser() { return '/local/chrome' },
    async checkPort(port) { events.push(`port:${port}`) },
    async startService(name) {
      events.push(`start:${name}`)
      return { cleanup: async () => events.push(`stop:${name}`) }
    },
    async waitForService(_service, name) { events.push(`ready:${name}`) },
    async startBrowser() {
      events.push('browser:start')
      return { cleanup: async () => events.push('browser:stop') }
    },
    async runScenarios(_browser, _config, signal) {
      if (signal?.aborted) throw signal.reason
      events.push('scenarios')
    },
  }
  return { ...defaults, ...overrides, events }
}

test('preflight rejects an unavailable browser before starting services', async () => {
  const setup = adapters({ async findBrowser() { return null } })
  await assert.rejects(executeBrowserChecks({ adapters: setup, report() {} }), /Chrome is unavailable/u)
  assert.equal(setup.events.some((event) => event.startsWith('start:')), false)
})

test('missing bootstrap configuration fails clearly before taking ownership', async () => {
  const setup = adapters({ async loadConfig() { return { adminUsername: '', adminPassword: '' } } })
  await assert.rejects(executeBrowserChecks({ adapters: setup, report() {} }),
    /FLIGHTLOG_BOOTSTRAPADMIN_USERNAME and FLIGHTLOG_BOOTSTRAPADMIN_PASSWORD/u)
  assert.equal(setup.events.some((event) => event.startsWith('start:')), false)
})

test('occupied ports are detected without disturbing the process that owns the port', async () => {
  const server = createServer()
  server.listen(0, '127.0.0.1')
  await once(server, 'listening')
  const { port } = server.address()
  try {
    await assert.rejects(assertPortAvailable(port), /unavailable or occupied/u)
    assert.equal(server.listening, true)
  } finally {
    server.close()
    await once(server, 'close')
  }
})

test('service startup failure cleans only previously owned services', async () => {
  const unrelated = createServer()
  unrelated.listen(0, '127.0.0.1')
  await once(unrelated, 'listening')
  const setup = adapters({
    async waitForService(_service, name) {
      if (name === 'backend') throw new Error('service startup failure')
    },
  })
  try {
    await assert.rejects(executeBrowserChecks({ adapters: setup, report() {} }), /service startup failure/u)
    assert.deepEqual(setup.events.filter((event) => event.startsWith('stop:')), ['stop:backend'])
    assert.equal(unrelated.listening, true)
  } finally {
    unrelated.close()
    await once(unrelated, 'close')
  }
})

test('a process start failure does not start later services', async () => {
  const setup = adapters({
    async startService(name) {
      setup.events.push(`start:${name}`)
      throw new Error('backend could not start')
    },
  })
  await assert.rejects(executeBrowserChecks({ adapters: setup, report() {} }), /backend could not start/u)
  assert.deepEqual(setup.events.filter((event) => event.startsWith('start:')), ['start:backend'])
})

test('CLI failure cases produce a nonzero process result and clean owned resources', async (context) => {
  const cases = ['browser', 'port', 'service', 'assertion', 'interrupt']
  for (const failure of cases) {
    await context.test(failure, () => {
      const result = spawnSync(process.execPath, [cliFixture, failure], {
        encoding: 'utf8',
        timeout: 10_000,
      })
      assert.equal(result.error, undefined)
      assert.equal(result.status, 1)
      const output = `${result.stdout}\n${result.stderr}`
      assert.match(output, /Browser checks: FAIL/u)
      for (const credential of ['fixture-user', 'fixture-password', 'fixture-jwt']) {
        assert.equal(output.includes(credential), false)
      }
      if (failure === 'service') assert.match(output, /backend cleaned/u)
      if (failure === 'assertion' || failure === 'interrupt') {
        for (const resource of ['browser cleaned', 'frontend cleaned', 'backend cleaned']) {
          assert.match(output, new RegExp(resource.replace(' ', '\\s'), 'u'))
        }
      }
    })
  }
})

test('assertion failure and interruption clean browser and owned services', async (context) => {
  for (const kind of ['assertion failure', 'interruption']) {
    await context.test(kind, async () => {
      const interruptSource = new EventEmitter()
      const interruptController = kind === 'interruption' ? createInterruptController(interruptSource) : null
      const controller = new AbortController()
      const setup = adapters({
        async runScenarios(_browser, _config, signal) {
          if (kind === 'interruption') {
            interruptSource.emit('SIGINT')
            assert.equal(signal.aborted, true)
            throw signal.reason
          }
          throw new Error('assertion failed')
        },
      })
      try {
        await assert.rejects(executeBrowserChecks({
          adapters: setup,
          signal: interruptController?.signal ?? controller.signal,
          report() {},
        }), kind === 'interruption' ? /Browser check interrupted/u : /assertion failed/u)
      } finally {
        interruptController?.dispose()
      }
      assert.deepEqual(setup.events.slice(-3), ['browser:stop', 'stop:frontend', 'stop:backend'])
    })
  }
})

test('success and scenario failure diagnostics omit configured credentials', async (context) => {
  for (const fail of [false, true]) {
    await context.test(fail ? 'failure' : 'success', async () => {
      const secrets = ['local-admin', 'local-secret', 'private-jwt']
      const output = []
      const setup = adapters({
        async loadConfig() {
          return { ...config, childEnv: { JWT_SECRET: secrets[2] } }
        },
        async runScenarios(_browser, _config, _signal, report) {
          report('ADMIN: PASS')
          report('PILOT: PASS')
          report('VIEWER: PASS')
          if (fail) throw new Error('one or more role scenarios failed')
        },
      })
      if (fail) {
        await assert.rejects(executeBrowserChecks({
          adapters: setup, report: (message) => output.push(message),
        }), /role scenarios failed/u)
      } else {
        await executeBrowserChecks({ adapters: setup, report: (message) => output.push(message) })
      }
      const printed = output.join('\n')
      for (const secret of secrets) assert.equal(printed.includes(secret), false)
    })
  }
})

test('service process cleanup targets only the process group it started', async () => {
  const unrelated = spawn(process.execPath, ['-e', 'setInterval(() => {}, 1000)'], { stdio: 'ignore' })
  await once(unrelated, 'spawn')
  const ownedChildren = []
  const setup = adapters({
    async startService() {
      const child = spawn(process.execPath, ['-e', 'setInterval(() => {}, 1000)'], {
        detached: true,
        stdio: 'ignore',
      })
      await once(child, 'spawn')
      const exited = once(child, 'exit')
      ownedChildren.push({ child, exited })
      return {
        cleanup: async () => {
          process.kill(-child.pid, 'SIGTERM')
          await exited
        },
      }
    },
    async runScenarios() { throw new Error('assertion failed') },
  })
  try {
    await assert.rejects(executeBrowserChecks({
      adapters: setup,
      report() {},
    }), /assertion failed/u)
    assert.equal(ownedChildren.length, 2)
    assert.equal(ownedChildren.every(({ child }) => child.exitCode !== null || child.signalCode !== null), true)
    assert.equal(unrelated.exitCode, null)
    assert.equal(unrelated.signalCode, null)
  } finally {
    unrelated.kill('SIGTERM')
    await once(unrelated, 'exit')
  }
})
