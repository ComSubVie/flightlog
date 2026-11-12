#!/usr/bin/env node

import { spawn } from 'node:child_process'
import { randomBytes } from 'node:crypto'
import { access, mkdir, mkdtemp, readFile, rm, writeFile } from 'node:fs/promises'
import { constants } from 'node:fs'
import { createServer } from 'node:net'
import os from 'node:os'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const FRONTEND_DIR = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const ROOT_DIR = path.resolve(FRONTEND_DIR, '..')
const BACKEND_PORT = 8080
const FRONTEND_PORT = 5173
const FRONTEND_URL = `http://127.0.0.1:${FRONTEND_PORT}`
const BACKEND_URL = `http://127.0.0.1:${BACKEND_PORT}`
const STARTUP_TIMEOUT_MS = 90_000
const POLL_INTERVAL_MS = 250

function abortError(signal) {
  return signal?.reason instanceof Error ? signal.reason : new Error('Browser check interrupted.')
}

function checkAborted(signal) {
  if (signal?.aborted) throw abortError(signal)
}

function parseEnvFile(source) {
  const values = {}
  for (const line of source.split(/\r?\n/u)) {
    const match = /^\s*(?:export\s+)?([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*?)\s*$/u.exec(line)
    if (!match || match[1].startsWith('#')) continue
    let value = match[2]
    if ((value.startsWith('"') && value.endsWith('"')) || (value.startsWith("'") && value.endsWith("'"))) {
      value = value.slice(1, -1)
    } else {
      value = value.replace(/\s+#.*$/u, '').trim()
    }
    values[match[1]] = value
  }
  return values
}

export async function readLocalConfig({ env = process.env, rootDir = ROOT_DIR } = {}) {
  let fileValues = {}
  try {
    fileValues = parseEnvFile(await readFile(path.join(rootDir, '.env'), 'utf8'))
  } catch (error) {
    if (error?.code !== 'ENOENT') throw new Error('Could not read the local application configuration.')
  }
  const value = (name) => env[name] || fileValues[name] || ''
  return {
    adminUsername: value('FLIGHTLOG_BOOTSTRAPADMIN_USERNAME'),
    adminPassword: value('FLIGHTLOG_BOOTSTRAPADMIN_PASSWORD'),
    childEnv: { ...fileValues, ...env },
  }
}

export function createBackendLaunchConfig(config, hostEnv = process.env, databaseName = randomBytes(12).toString('hex')) {
  const runtimeEnv = {}
  for (const name of ['PATH', 'JAVA_HOME', 'HOME', 'USERPROFILE', 'TMPDIR', 'TMP', 'TEMP', 'LANG', 'LC_ALL', 'SYSTEMROOT', 'GRADLE_USER_HOME']) {
    if (hostEnv[name]) runtimeEnv[name] = hostEnv[name]
  }
  const datasourceUrl = `jdbc:h2:mem:flightlog-browser-check-${databaseName};DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE`
  const springArgs = [
    `--spring.datasource.url=${datasourceUrl}`,
    '--spring.datasource.username=sa',
    '--spring.datasource.password=',
    '--spring.datasource.driver-class-name=org.h2.Driver',
    '--spring.config.location=classpath:/application.yml',
    '--spring.profiles.active=',
  ]
  return {
    env: {
      ...runtimeEnv,
      SERVER_PORT: String(BACKEND_PORT),
      FLIGHTLOG_BOOTSTRAPADMIN_USERNAME: config.adminUsername,
      FLIGHTLOG_BOOTSTRAPADMIN_PASSWORD: config.adminPassword,
      ...(config.childEnv?.JWT_SECRET ? { JWT_SECRET: config.childEnv.JWT_SECRET } : {}),
      SPRING_DATASOURCE_URL: datasourceUrl,
      SPRING_DATASOURCE_USERNAME: 'sa',
      SPRING_DATASOURCE_PASSWORD: '',
    },
    args: springArgs,
  }
}

async function findChrome(env = process.env) {
  const candidates = [
    env.CHROME_BIN,
    '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
    '/Applications/Chromium.app/Contents/MacOS/Chromium',
    '/usr/bin/google-chrome',
    '/usr/bin/chromium',
    '/usr/bin/chromium-browser',
  ].filter(Boolean)
  for (const candidate of candidates) {
    try {
      await access(candidate, constants.X_OK)
      return candidate
    } catch {
      // Try the next supported local browser path.
    }
  }
  return null
}

export async function assertPortAvailable(port, host = '127.0.0.1') {
  const server = createServer()
  await new Promise((resolve, reject) => {
    server.once('error', reject)
    server.listen(port, host, resolve)
  }).catch((error) => {
    if (error?.code === 'EADDRINUSE' || error?.code === 'EACCES') {
      throw new Error(`Required local port ${port} is unavailable or occupied.`)
    }
    throw new Error(`Could not check required local port ${port}.`)
  })
  await new Promise((resolve, reject) => server.close((error) => error ? reject(error) : resolve()))
}

function delay(milliseconds, signal) {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) return reject(abortError(signal))
    const timer = setTimeout(() => {
      signal?.removeEventListener('abort', onAbort)
      resolve()
    }, milliseconds)
    const onAbort = () => {
      clearTimeout(timer)
      signal?.removeEventListener('abort', onAbort)
      reject(abortError(signal))
    }
    signal?.addEventListener('abort', onAbort, { once: true })
  })
}

function spawnOwned(command, args, options = {}) {
  let child
  try {
    child = spawn(command, args, {
      cwd: options.cwd,
      env: options.env ?? process.env,
      stdio: 'ignore',
      detached: true,
    })
  } catch {
    throw new Error(`${options.label ?? 'Owned process'} could not be started.`)
  }
  let spawnError = null
  let exitInfo = null
  child.once('error', () => { spawnError = true })
  child.once('exit', (code, signal) => { exitInfo = { code, signal } })
  return {
    child,
    get exitInfo() { return exitInfo },
    get spawnError() { return spawnError },
    async cleanup() {
      if (child.pid) {
        try {
          process.kill(-child.pid, 'SIGTERM')
        } catch (error) {
          if (error?.code !== 'ESRCH') throw new Error(`${options.label ?? 'Owned process'} could not be stopped.`)
        }
        const groupExists = () => {
          try {
            process.kill(-child.pid, 0)
            return true
          } catch (error) {
            return error?.code !== 'ESRCH'
          }
        }
        const waitForGroupExit = async () => {
          const deadline = Date.now() + 2_000
          while (groupExists() && Date.now() < deadline) await delay(50)
          return !groupExists()
        }
        if (!(await waitForGroupExit())) {
          try {
            process.kill(-child.pid, 'SIGKILL')
          } catch (error) {
            if (error?.code !== 'ESRCH') throw new Error(`${options.label ?? 'Owned process'} could not be terminated.`)
          }
          if (!(await waitForGroupExit())) throw new Error(`${options.label ?? 'Owned process'} did not stop.`)
        }
      }
    },
  }
}

async function waitForHttpReady(handle, url, expectedStatus, timeout = STARTUP_TIMEOUT_MS, signal, serviceName = 'A required service') {
  const deadline = Date.now() + timeout
  while (Date.now() < deadline) {
    checkAborted(signal)
    if (handle.spawnError || handle.exitInfo) throw new Error(`${serviceName} exited before becoming ready.`)
    try {
      const response = await fetch(url, { signal: AbortSignal.timeout(1_000) })
      const ready = expectedStatus(response.status)
      await response.body?.cancel()
      if (ready) return
    } catch {
      // Keep probing until the service is ready, exits, or times out.
    }
    await delay(POLL_INTERVAL_MS, signal)
  }
  throw new Error(`${serviceName} did not become ready before the startup timeout.`)
}

class CdpConnection {
  constructor(socket) {
    this.socket = socket
    this.nextId = 0
    this.pending = new Map()
    this.listeners = new Map()
    socket.addEventListener('message', (event) => {
      const message = JSON.parse(event.data)
      if (message.id !== undefined) {
        const pending = this.pending.get(message.id)
        if (!pending) return
        this.pending.delete(message.id)
        if (message.error) pending.reject(new Error('Chrome DevTools command failed.'))
        else pending.resolve(message.result ?? {})
        return
      }
      for (const listener of this.listeners.get(message.method) ?? []) listener(message.params)
    })
    socket.addEventListener('close', () => {
      for (const pending of this.pending.values()) pending.reject(new Error('The browser session closed unexpectedly.'))
      this.pending.clear()
    })
  }

  static async connect(url, signal) {
    checkAborted(signal)
    const socket = new WebSocket(url)
    await new Promise((resolve, reject) => {
      const onAbort = () => {
        socket.close()
        reject(abortError(signal))
      }
      signal?.addEventListener('abort', onAbort, { once: true })
      socket.addEventListener('open', () => {
        signal?.removeEventListener('abort', onAbort)
        resolve()
      }, { once: true })
      socket.addEventListener('error', () => {
        signal?.removeEventListener('abort', onAbort)
        reject(new Error('Could not connect to the local browser session.'))
      }, { once: true })
    })
    return new CdpConnection(socket)
  }

  on(method, callback) {
    const listeners = this.listeners.get(method) ?? []
    listeners.push(callback)
    this.listeners.set(method, listeners)
  }

  send(method, params = {}) {
    const id = ++this.nextId
    return new Promise((resolve, reject) => {
      this.pending.set(id, { resolve, reject })
      this.socket.send(JSON.stringify({ id, method, params }))
    })
  }

  async evaluate(expression) {
    const response = await this.send('Runtime.evaluate', {
      expression,
      awaitPromise: true,
      returnByValue: true,
      userGesture: true,
    })
    if (response.exceptionDetails) throw new Error('A browser UI assertion could not be evaluated.')
    return response.result?.value
  }

  close() {
    this.socket.close()
  }
}

async function startChrome(chromePath, signal) {
  const profileDir = await mkdtemp(path.join(os.tmpdir(), 'flightlog-browser-check-'))
  let processHandle
  try {
    processHandle = spawnOwned(chromePath, [
      '--headless=new',
      '--no-first-run',
      '--no-default-browser-check',
      '--disable-background-networking',
      '--disable-extensions',
      '--disable-gpu',
      '--remote-debugging-address=127.0.0.1',
      '--remote-debugging-port=0',
      `--user-data-dir=${profileDir}`,
      '--window-size=1280,900',
      'about:blank',
    ], { label: 'Chrome' })
    const activePortFile = path.join(profileDir, 'DevToolsActivePort')
    const deadline = Date.now() + 30_000
    let devtoolsPort
    while (Date.now() < deadline) {
      checkAborted(signal)
      if (processHandle.exitInfo || processHandle.spawnError) throw new Error('Chrome exited before the browser session was ready.')
      try {
        devtoolsPort = Number((await readFile(activePortFile, 'utf8')).split(/\r?\n/u)[0])
        if (Number.isInteger(devtoolsPort) && devtoolsPort > 0) break
      } catch {
        // Chrome creates the DevTools port file after starting.
      }
      await delay(POLL_INTERVAL_MS, signal)
    }
    if (!devtoolsPort) throw new Error('Chrome did not expose a browser session before the startup timeout.')
    const versionResponse = await fetch(`http://127.0.0.1:${devtoolsPort}/json/version`)
    if (!versionResponse.ok) throw new Error('Chrome browser readiness check failed.')
    const targetsResponse = await fetch(`http://127.0.0.1:${devtoolsPort}/json/list`)
    if (!targetsResponse.ok) throw new Error('Chrome page session could not be opened.')
    const targets = await targetsResponse.json()
    const target = targets.find((item) => item.type === 'page')
    if (!target?.webSocketDebuggerUrl) throw new Error('Chrome did not provide a page for browser checks.')
    const cdp = await CdpConnection.connect(target.webSocketDebuggerUrl, signal)
    await cdp.send('Page.enable')
    await cdp.send('Runtime.enable')
    await cdp.send('Network.enable')
    await cdp.send('Log.enable')
    const issues = []
    cdp.on('Runtime.exceptionThrown', () => issues.push('page exception'))
    cdp.on('Log.entryAdded', ({ entry }) => {
      if (entry?.source === 'console-api' && entry.level === 'error') issues.push('page console error')
    })
    cdp.on('Network.responseReceived', ({ response }) => {
      if (response?.status >= 400 && response.url.includes('/api/')) issues.push('API request failed')
    })
    return {
      cdp,
      issues,
      async cleanup() {
        cdp.close()
        try {
          await processHandle.cleanup()
        } finally {
          await rm(profileDir, { recursive: true, force: true })
        }
      },
    }
  } catch (error) {
    try {
      if (processHandle) await processHandle.cleanup()
    } finally {
      await rm(profileDir, { recursive: true, force: true })
    }
    throw error
  }
}

async function browserEvaluate(cdp, expression) {
  return cdp.evaluate(expression)
}

async function waitForBrowser(cdp, expression, signal, message) {
  const deadline = Date.now() + 15_000
  while (Date.now() < deadline) {
    checkAborted(signal)
    if (await browserEvaluate(cdp, expression)) return
    await delay(100, signal)
  }
  throw new Error(message)
}

async function visit(cdp, url, signal) {
  const expected = new URL(url)
  const pathCondition = expected.pathname === '/'
    ? `(location.pathname === "/" || location.pathname === "/login")`
    : `location.pathname === ${JSON.stringify(expected.pathname)}`
  await cdp.send('Page.navigate', { url })
  await waitForBrowser(cdp,
    `document.readyState === "complete" && location.origin === ${JSON.stringify(expected.origin)} && ${pathCondition}`,
    signal, 'The FlightLog page did not finish loading.')
}

async function typeInto(cdp, selector, value) {
  const encoded = JSON.stringify(value)
  const found = await browserEvaluate(cdp, `(() => {
    const element = document.querySelector(${JSON.stringify(selector)});
    if (!element) return false;
    element.focus();
    element.value = ${encoded};
    element.dispatchEvent(new Event('input', { bubbles: true }));
    element.dispatchEvent(new Event('change', { bubbles: true }));
    return true;
  })()`)
  if (!found) throw new Error('A required sign-in field was not found.')
}

async function click(cdp, selector) {
  const clicked = await browserEvaluate(cdp, `(() => {
    const element = document.querySelector(${JSON.stringify(selector)});
    if (!element || element.disabled) return false;
    element.click();
    return true;
  })()`)
  if (!clicked) throw new Error('A required visible control was not found.')
}

async function visibleText(cdp) {
  return browserEvaluate(cdp, 'document.body?.innerText ?? ""')
}

function visibilityExpression(selector) {
  return `(() => {
    const element = document.querySelector(${JSON.stringify(selector)});
    if (!element || !element.getClientRects().length) return false;
    for (let current = element; current; current = current.parentElement) {
      const style = getComputedStyle(current);
      if (style.visibility === "hidden" || style.visibility === "collapse"
        || style.contentVisibility === "hidden" || Number.parseFloat(style.opacity) <= 0) return false;
    }
    return true;
  })()`
}

async function assertVisible(cdp, selector, label) {
  const visible = await browserEvaluate(cdp, visibilityExpression(selector))
  if (!visible) throw new Error(`Expected visible ${label}.`)
}

async function waitForVisible(cdp, selector, label, signal) {
  await waitForBrowser(cdp, visibilityExpression(selector), signal, `Expected visible ${label}.`)
}

async function verifyCssVisibilityRegression(cdp) {
  const fixtures = [
    { id: 'browser-check-hidden-opacity', ancestorStyle: 'opacity:0', controlStyle: '' },
    { id: 'browser-check-hidden-ancestor', ancestorStyle: 'visibility:hidden', controlStyle: '' },
    { id: 'browser-check-hidden-control', ancestorStyle: '', controlStyle: 'visibility:hidden' },
  ]
  const hasLayoutBoxes = await browserEvaluate(cdp, `(() => {
    const fixtures = ${JSON.stringify(fixtures)};
    return fixtures.every(({ id, ancestorStyle, controlStyle }) => {
      const ancestor = document.createElement("div");
      ancestor.id = id;
      ancestor.style.cssText = "position:fixed;left:0;top:0;" + ancestorStyle;
      const control = document.createElement("button");
      control.id = id + "-control";
      control.style.cssText = controlStyle;
      control.textContent = "Hidden regression control";
      ancestor.append(control);
      document.body.append(ancestor);
      return Boolean(control.getClientRects().length);
    });
  })()`)
  if (!hasLayoutBoxes) throw new Error('The CSS visibility regression fixtures did not have layout boxes.')
  try {
    for (const { id } of fixtures) {
      try {
        await assertVisible(cdp, `#${id}-control`, 'CSS-hidden regression control')
      } catch (error) {
        if (error instanceof Error && error.message === 'Expected visible CSS-hidden regression control.') continue
        throw error
      }
      throw new Error('A CSS-hidden control with a layout box passed the visibility assertion.')
    }
  } finally {
    await browserEvaluate(cdp, `for (const fixture of ${JSON.stringify(fixtures)}) {
      document.getElementById(fixture.id)?.remove();
    }`)
  }
}

async function assertTextEquals(cdp, selector, expected, label) {
  const actual = await browserEvaluate(cdp,
    `document.querySelector(${JSON.stringify(selector)})?.innerText.trim() ?? null`)
  if (actual !== expected) throw new Error(`Expected ${label}.`)
}

async function assertAbsent(cdp, selector, label) {
  const present = await browserEvaluate(cdp, `Boolean(document.querySelector(${JSON.stringify(selector)}))`)
  if (present) throw new Error(`Unexpected ${label}.`)
}

async function assertTextAbsent(cdp, expected, label) {
  if ((await visibleText(cdp)).includes(expected)) throw new Error(`Unexpected ${label}.`)
}

async function assertBodyIncludes(cdp, expected, label) {
  if (!(await visibleText(cdp)).includes(expected)) throw new Error(`Expected ${label}.`)
}

async function waitForElementTextIncludes(cdp, selector, expected, signal, label) {
  const expression = `document.querySelector(${JSON.stringify(selector)})?.innerText.includes(${JSON.stringify(expected)}) ?? false`
  await waitForBrowser(cdp, expression, signal, `Expected ${label}.`)
}

async function signIn(cdp, url, credentials, signal) {
  await visit(cdp, url, signal)
  await cdp.evaluate(`localStorage.removeItem("flightlog.session"); location.assign(${JSON.stringify(`${url}/login`)})`)
  await waitForBrowser(cdp, 'Boolean(document.querySelector("#username") && document.querySelector("#password"))',
    signal, 'The sign-in form did not appear.')
  await typeInto(cdp, '#username', credentials.username)
  await typeInto(cdp, '#password', credentials.password)
  await click(cdp, 'form.auth-form button[type="submit"]')
  await waitForBrowser(cdp, 'location.pathname !== "/login" && Boolean(document.querySelector(".workspace-frame"))',
    signal, 'Sign-in failed or the application shell did not appear.')
}

async function authenticatedRequest(pathname, { token, body, method = 'GET' } = {}) {
  let response
  try {
    response = await fetch(`${BACKEND_URL}${pathname}`, {
      method,
      headers: {
        Accept: 'application/json',
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...(body ? { 'Content-Type': 'application/json' } : {}),
      },
      ...(body ? { body: JSON.stringify(body) } : {}),
    })
  } catch {
    throw new Error('Could not reach the isolated local backend.')
  }
  if (!response.ok) throw new Error(`Local browser-check setup request failed (${response.status}).`)
  if (response.status === 204) return undefined
  return response.json()
}

async function createSyntheticSetup(config) {
  let admin
  try {
    admin = await authenticatedRequest('/api/auth/login', {
      method: 'POST',
      body: { username: config.adminUsername, password: config.adminPassword },
    })
  } catch {
    throw new Error('Bootstrap administrator sign-in failed; confirm the local bootstrap credentials.')
  }
  const nonce = randomBytes(8).toString('hex')
  const password = randomBytes(32).toString('base64url')
  const pilotUsername = `flightlog-check-${nonce}-pilot`
  const viewerUsername = `flightlog-check-${nonce}-viewer`
  const pilotAccount = await authenticatedRequest('/api/auth/register', {
    method: 'POST', body: { username: pilotUsername, password },
  })
  const viewerAccount = await authenticatedRequest('/api/auth/register', {
    method: 'POST', body: { username: viewerUsername, password },
  })
  await authenticatedRequest(`/api/users/${viewerAccount.userId}/role`, {
    method: 'PATCH', token: admin.token, body: { role: 'VIEWER' },
  })
  const pilot = await authenticatedRequest('/api/pilots', {
    method: 'POST',
    token: admin.token,
    body: { name: `Browser Check ${nonce}`, description: 'Synthetic browser-check profile.', registration: `BC-${nonce}` },
  })
  await authenticatedRequest(`/api/pilots/${pilot.id}/managers`, {
    method: 'POST', token: admin.token, body: { userId: pilotAccount.userId },
  })
  const model = await authenticatedRequest('/api/models', {
    method: 'POST',
    token: admin.token,
    body: { pilotId: pilot.id, name: `Browser Check Model ${nonce}`, buildDate: null, status: 'READY', type: 'PLANE' },
  })
  const airfield = await authenticatedRequest('/api/airfields', {
    method: 'POST',
    token: admin.token,
    body: { name: `Browser Check Field ${nonce}`, latitude: 0, longitude: 0 },
  })
  return {
    admin: { username: config.adminUsername, password: config.adminPassword },
    pilot: { username: pilotUsername, password },
    viewer: { username: viewerUsername, password },
    modelId: model.id,
    modelName: model.name,
    airfieldId: airfield.id,
  }
}

async function assertShell(cdp, role, usersLinkExpected, signal) {
  await waitForVisible(cdp, '.workspace-frame', 'application shell', signal)
  await waitForVisible(cdp, 'nav[aria-label="Main navigation"]', 'main navigation', signal)
  const links = [
    ['Overview', '/'],
    ['Pilots', '/pilots'],
    ['Models', '/models'],
    ['Airfields', '/airfields'],
    ['Flights', '/flights'],
    ['Batteries', '/batteries'],
  ]
  for (const [label, href] of links) {
    await waitForVisible(cdp, `nav[aria-label="Main navigation"] a[href="${href}"]`, `${label} navigation link`, signal)
  }
  if (usersLinkExpected) {
    await waitForVisible(cdp, 'nav[aria-label="Main navigation"] a[href="/users"]', 'administrator navigation link', signal)
  }
  else await assertAbsent(cdp, 'nav a[href="/users"]', 'administrator navigation')
  await assertTextEquals(cdp, '.account-copy span', role, `the ${role} account role`)
}

async function captureGuideState(cdp, captureDir, name) {
  if (!captureDir) return
  const clip = await browserEvaluate(cdp, `(() => {
    const element = document.querySelector(".workspace-content");
    if (!element) return null;
    const bounds = element.getBoundingClientRect();
    return { x: bounds.x, y: bounds.y, width: bounds.width, height: bounds.height };
  })()`)
  if (!clip || clip.width <= 0 || clip.height <= 0) throw new Error('The guide screenshot area was unavailable.')
  await mkdir(captureDir, { recursive: true })
  const { data } = await cdp.send('Page.captureScreenshot', {
    format: 'png',
    fromSurface: true,
    captureBeyondViewport: true,
    clip: { ...clip, scale: 1 },
  })
  if (!data) throw new Error('Chrome did not return a guide screenshot.')
  await writeFile(path.join(captureDir, `${name}.png`), Buffer.from(data, 'base64'), { flag: 'wx' })
}

async function runRealScenarios(browser, config, signal, report, captureDir) {
  const { cdp, issues } = browser
  await verifyCssVisibilityRegression(cdp)
  report('CSS visibility regression: PASS')
  let setup
  try {
    setup = await createSyntheticSetup(config)
  } catch (error) {
    for (const role of ['ADMIN', 'PILOT', 'VIEWER']) report(`${role}: NOT RUN (setup failed)`)
    throw error
  }
  const scenarios = [
    {
      role: 'ADMIN',
      run: async () => {
        await signIn(cdp, FRONTEND_URL, setup.admin, signal)
        await assertShell(cdp, 'ADMIN', true, signal)
        await visit(cdp, `${FRONTEND_URL}/airfields`, signal)
        await waitForElementTextIncludes(cdp, '.page-heading h1', 'Airfields', signal, 'airfield list')
        await waitForVisible(cdp, '.page-heading button.button-primary', 'Add Airfield control', signal)
        await captureGuideState(cdp, captureDir, 'admin-airfields-register-desktop')
        await visit(cdp, `${FRONTEND_URL}/airfields/${setup.airfieldId}`, signal)
        await waitForElementTextIncludes(cdp, '.page-heading h1', 'Browser Check Field', signal, 'airfield detail')
        await waitForVisible(cdp, '.edit-panel button', 'airfield edit control', signal)
        await assertBodyIncludes(cdp, 'Edit details', 'airfield edit control label')
        await captureGuideState(cdp, captureDir, 'admin-airfield-record-desktop')
      },
    },
    {
      role: 'PILOT',
      run: async () => {
        await signIn(cdp, FRONTEND_URL, setup.pilot, signal)
        await assertShell(cdp, 'PILOT', false, signal)
        await visit(cdp, `${FRONTEND_URL}/models`, signal)
        await waitForElementTextIncludes(cdp, '.page-heading h1', 'Models', signal, 'model list')
        await waitForVisible(cdp, '.page-heading button.button-primary', 'Add Model control', signal)
        await captureGuideState(cdp, captureDir, 'pilot-model-register-desktop')
        await visit(cdp, `${FRONTEND_URL}/models/${setup.modelId}`, signal)
        await waitForElementTextIncludes(cdp, '.page-heading h1', setup.modelName, signal, 'model detail')
        await waitForVisible(cdp, '.edit-panel button', 'assigned pilot model edit control', signal)
        await assertBodyIncludes(cdp, 'Edit details', 'assigned pilot model edit control label')
        await captureGuideState(cdp, captureDir, 'pilot-model-record-desktop')
      },
    },
    {
      role: 'VIEWER',
      run: async () => {
        await signIn(cdp, FRONTEND_URL, setup.viewer, signal)
        await assertShell(cdp, 'VIEWER', false, signal)
        await visit(cdp, `${FRONTEND_URL}/models`, signal)
        await waitForElementTextIncludes(cdp, '.page-heading h1', 'Models', signal, 'model list')
        await assertAbsent(cdp, '.page-heading button.button-primary', 'model creation control')
        await captureGuideState(cdp, captureDir, 'viewer-model-register-desktop')
        await visit(cdp, `${FRONTEND_URL}/models/${setup.modelId}`, signal)
        await waitForElementTextIncludes(cdp, '.page-heading h1', setup.modelName, signal, 'model detail')
        await assertAbsent(cdp, '.edit-panel', 'model edit panel')
        await assertTextAbsent(cdp, 'Edit details', 'model edit control')
        await assertTextAbsent(cdp, 'Change status', 'model status control')
        await captureGuideState(cdp, captureDir, 'viewer-model-record-desktop')
      },
    },
  ]

  let failure = false
  for (const scenario of scenarios) {
    checkAborted(signal)
    issues.length = 0
    try {
      await scenario.run()
      if (issues.length > 0) throw new Error('The page reported an application or API error.')
      report(`${scenario.role}: PASS`)
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Unexpected browser assertion failure.'
      report(`${scenario.role}: FAIL — ${message}`)
      failure = true
    }
  }
  if (failure) throw new Error('One or more role browser scenarios failed.')
}

function createSystemAdapters(captureDir) {
  return {
    loadConfig: () => readLocalConfig(),
    findBrowser: () => findChrome(),
    checkPort: (port) => assertPortAvailable(port),
    startService(name, config) {
      if (name === 'backend') {
        const backend = createBackendLaunchConfig(config)
        const gradleArgs = ['bootRun', '--console=plain', '--no-daemon', `--args=${backend.args.join(' ')}`]
        return spawnOwned('./gradlew', gradleArgs, {
          cwd: path.join(ROOT_DIR, 'backend'),
          env: backend.env,
          label: 'Backend',
        })
      }
      return spawnOwned('npm', ['run', 'dev', '--', '--host', '127.0.0.1', '--port', String(FRONTEND_PORT), '--strictPort'], {
        cwd: FRONTEND_DIR,
        env: { ...config.childEnv, VITE_BACKEND_URL: BACKEND_URL },
        label: 'Frontend',
      })
    },
    waitForService(handle, name, signal) {
      return name === 'backend'
        ? waitForHttpReady(handle, `${BACKEND_URL}/v3/api-docs`, (status) => status === 200,
          STARTUP_TIMEOUT_MS, signal, 'Backend')
        : waitForHttpReady(handle, FRONTEND_URL, (status) => status === 200, 30_000, signal, 'Frontend')
    },
    startBrowser(browserPath, signal) {
      return startChrome(browserPath, signal)
    },
    runScenarios: (browser, config, signal, report) => runRealScenarios(browser, config, signal, report, captureDir),
  }
}

export async function runBrowserChecks({ captureDir, signal, report } = {}) {
  await executeBrowserChecks({
    adapters: createSystemAdapters(captureDir),
    signal,
    ...(report ? { report } : {}),
  })
}

export async function executeBrowserChecks({
  adapters = createSystemAdapters(),
  signal,
  report = (message) => console.log(message),
} = {}) {
  const owned = []
  const reportedRoles = new Set()
  const scenarioReport = (message) => {
    const role = /^(ADMIN|PILOT|VIEWER):/u.exec(message)?.[1]
    if (role) reportedRoles.add(role)
    report(message)
  }
  try {
    checkAborted(signal)
    const config = await adapters.loadConfig()
    if (!config.adminUsername || !config.adminPassword) {
      throw new Error('Bootstrap administrator configuration is missing; set FLIGHTLOG_BOOTSTRAPADMIN_USERNAME and FLIGHTLOG_BOOTSTRAPADMIN_PASSWORD in the local .env file.')
    }
    const browserPath = await adapters.findBrowser()
    if (!browserPath) throw new Error('Chrome is unavailable; install local Chrome or set CHROME_BIN.')
    for (const port of [BACKEND_PORT, FRONTEND_PORT]) {
      checkAborted(signal)
      await adapters.checkPort(port)
    }
    for (const name of ['backend', 'frontend']) {
      checkAborted(signal)
      const service = await adapters.startService(name, config)
      owned.push(service)
      await adapters.waitForService(service, name, signal)
    }
    const browser = await adapters.startBrowser(browserPath, signal)
    owned.push(browser)
    await adapters.runScenarios(browser, config, signal, scenarioReport)
    report('Browser checks: PASS')
  } catch (error) {
    for (const role of ['ADMIN', 'PILOT', 'VIEWER']) {
      if (!reportedRoles.has(role)) scenarioReport(`${role}: NOT RUN (prerequisite or earlier failure)`)
    }
    throw error
  } finally {
    let cleanupFailed = false
    for (const resource of owned.reverse()) {
      try {
        await resource.cleanup()
      } catch {
        cleanupFailed = true
      }
    }
    if (cleanupFailed) throw new Error('Browser checks failed to clean up one or more owned resources.')
  }
}

export function createInterruptController(target = process) {
  const controller = new AbortController()
  const onInterrupt = () => controller.abort(new Error('Browser check interrupted.'))
  target.once('SIGINT', onInterrupt)
  target.once('SIGTERM', onInterrupt)
  return {
    signal: controller.signal,
    dispose() {
      target.removeListener('SIGINT', onInterrupt)
      target.removeListener('SIGTERM', onInterrupt)
    },
  }
}

export async function runCli({
  adapters = createSystemAdapters(),
  signalSource = process,
  stdout = (message) => console.log(message),
  stderr = (message) => console.error(message),
} = {}) {
  const interrupts = createInterruptController(signalSource)
  try {
    await executeBrowserChecks({ adapters, signal: interrupts.signal, report: stdout })
    return 0
  } catch (error) {
    const message = error instanceof Error ? error.message : 'Unexpected browser-check failure.'
    stderr(`Browser checks: FAIL — ${message}`)
    return 1
  } finally {
    interrupts.dispose()
  }
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  process.exitCode = await runCli()
}
