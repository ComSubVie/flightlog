import assert from 'node:assert/strict'
import { spawn, spawnSync } from 'node:child_process'
import { EventEmitter } from 'node:events'
import { mkdtemp, readFile, readdir, rm, writeFile } from 'node:fs/promises'
import { createServer } from 'node:net'
import { once } from 'node:events'
import { fileURLToPath } from 'node:url'
import os from 'node:os'
import path from 'node:path'
import { test } from 'node:test'
import {
  assertPortAvailable,
  createBackendLaunchConfig,
  createInterruptController,
  executeBrowserChecks,
  runCli as runBrowserCheckCli,
  runBrowserChecks,
  writeBrowserEvidenceFile,
} from './browser-check.mjs'

const config = { adminUsername: 'local-admin', adminPassword: 'local-secret' }
const cliFixture = fileURLToPath(new URL('./browser-check.cli-fixture.mjs', import.meta.url))

test('browser runner and standalone CLI select canonical and legacy evidence directories', async (context) => {
  const priorCanonical = process.env.FLIGHTLOG_BROWSER_EVIDENCE_DIR
  const priorLegacy = process.env.FEATURE_T7_EVIDENCE_DIR
  const warnings = []
  const originalWarn = console.warn
  console.warn = (message) => warnings.push(String(message))
  const selected = []
  try {
    const invoke = async (evidenceDir) => {
      await runBrowserChecks({
        ...(evidenceDir === undefined ? {} : { evidenceDir }),
        createAdapters(_captureDir, selectedDirectory) {
          selected.push(selectedDirectory)
          return adapters()
        },
        report() {},
      })
    }
    const invokeCli = async () => {
      const status = await runBrowserCheckCli({
        createAdapters(_captureDir, selectedDirectory) {
          selected.push(selectedDirectory)
          return adapters()
        },
        stdout() {},
        stderr() {},
      })
      assert.equal(status, 0)
    }
    const setEnvironment = (canonical, legacy) => {
      if (canonical === undefined) delete process.env.FLIGHTLOG_BROWSER_EVIDENCE_DIR
      else process.env.FLIGHTLOG_BROWSER_EVIDENCE_DIR = canonical
      if (legacy === undefined) delete process.env.FEATURE_T7_EVIDENCE_DIR
      else process.env.FEATURE_T7_EVIDENCE_DIR = legacy
      warnings.length = 0
    }

    await context.test('canonical only', async () => {
      setEnvironment('/synthetic/canonical', undefined)
      await invoke()
      assert.equal(selected.at(-1), '/synthetic/canonical')
      assert.deepEqual(warnings, [])
      warnings.length = 0
      await invokeCli()
      assert.equal(selected.at(-1), '/synthetic/canonical')
      assert.deepEqual(warnings, [])
    })
    await context.test('legacy only', async () => {
      setEnvironment(undefined, '/synthetic/legacy')
      await invoke()
      assert.equal(selected.at(-1), '/synthetic/legacy')
      assert.equal(warnings.length, 1)
      assert.match(warnings[0], /deprecated/u)
      assert.equal(warnings[0].includes('/synthetic/legacy'), false)
      warnings.length = 0
      await invokeCli()
      assert.equal(selected.at(-1), '/synthetic/legacy')
      assert.equal(warnings.length, 1)
      assert.match(warnings[0], /deprecated/u)
      assert.equal(warnings[0].includes('/synthetic/legacy'), false)
    })
    await context.test('canonical wins when both settings are present', async () => {
      setEnvironment('/synthetic/canonical-wins', '/synthetic/ignored-legacy')
      await invoke()
      assert.equal(selected.at(-1), '/synthetic/canonical-wins')
      assert.equal(warnings.length, 1)
      assert.match(warnings[0], /ignored/u)
      assert.equal(warnings[0].includes('/synthetic/ignored-legacy'), false)
      warnings.length = 0
      await invokeCli()
      assert.equal(selected.at(-1), '/synthetic/canonical-wins')
      assert.equal(warnings.length, 1)
      assert.match(warnings[0], /ignored/u)
      assert.equal(warnings[0].includes('/synthetic/ignored-legacy'), false)
    })
    await context.test('no configuration selects no evidence directory', async () => {
      setEnvironment(undefined, undefined)
      await invoke()
      assert.equal(selected.at(-1), undefined)
      assert.deepEqual(warnings, [])
      await invokeCli()
      assert.equal(selected.at(-1), undefined)
      assert.deepEqual(warnings, [])
    })
    await context.test('explicit directory and empty argument override environment', async () => {
      setEnvironment('/synthetic/environment', '/synthetic/legacy')
      await invoke('/synthetic/explicit')
      assert.equal(selected.at(-1), '/synthetic/explicit')
      await invoke('')
      assert.equal(selected.at(-1), undefined)
      assert.deepEqual(warnings, [])
    })
  } finally {
    if (priorCanonical === undefined) delete process.env.FLIGHTLOG_BROWSER_EVIDENCE_DIR
    else process.env.FLIGHTLOG_BROWSER_EVIDENCE_DIR = priorCanonical
    if (priorLegacy === undefined) delete process.env.FEATURE_T7_EVIDENCE_DIR
    else process.env.FEATURE_T7_EVIDENCE_DIR = priorLegacy
    console.warn = originalWarn
  }
})

test('configured evidence output preserves names and JSON shape, skips absent directories, and surfaces write failures', async () => {
  const temporaryDirectory = await mkdtemp(path.join(os.tmpdir(), 'flightlog-browser-evidence-'))
  const destinationDirectory = path.join(temporaryDirectory, 'fresh-run')
  const filename = 'feature-t7-flight-editor-browser.json'
  try {
    assert.equal(await writeBrowserEvidenceFile(undefined, filename, '{}\n'), null)
    assert.deepEqual(await readdir(temporaryDirectory), [])

    const output = {
      evidenceVersion: 1,
      runner: 'frontend/tools/browser-check.mjs',
      scenarios: [{ name: 'synthetic-browser-scenario' }],
      scenarioFailures: [],
    }
    const relativeDirectory = path.relative(process.cwd(), destinationDirectory)
    const destination = await writeBrowserEvidenceFile(
      relativeDirectory,
      filename,
      `${JSON.stringify(output, null, 2)}\n`,
    )
    assert.equal(destination, path.join(destinationDirectory, filename))
    assert.deepEqual(JSON.parse(await readFile(destination, 'utf8')), output)
    const replacement = { ...output, scenarios: [{ name: 'replacement-scenario' }] }
    await writeBrowserEvidenceFile(
      relativeDirectory,
      filename,
      `${JSON.stringify(replacement, null, 2)}\n`,
    )
    assert.deepEqual(JSON.parse(await readFile(destination, 'utf8')), replacement)

    const blockingFile = path.join(temporaryDirectory, 'not-a-directory')
    await writeFile(blockingFile, 'synthetic')
    await assert.rejects(
      writeBrowserEvidenceFile(blockingFile, filename, '{}\n'),
      (error) => ['EEXIST', 'ENOTDIR'].includes(error.code),
    )
  } finally {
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
