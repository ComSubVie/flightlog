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

export const CAPTURE_INVENTORY = [
  { name: 'admin-users-access-desktop', role: 'ADMIN', route: '/users', scenario: 'account roles', scope: 'application', target: 'tbody tr', guides: ['admin'] },
  { name: 'admin-manager-assignments-desktop', role: 'ADMIN', route: '/users', scenario: 'manager assignments', scope: 'application', target: '.assignment-row', guides: ['admin'] },
  { name: 'admin-airfields-register-desktop', role: 'ADMIN', route: '/airfields', scenario: 'shared airfield create', scope: 'workspace', target: '.table-shell', guides: ['admin'] },
  { name: 'admin-airfield-record-desktop', role: 'ADMIN', route: '/airfields/:id', scenario: 'shared airfield edit', scope: 'application', target: '.detail-grid', guides: ['admin'] },
  { name: 'pilot-profile-record-desktop', role: 'PILOT', route: '/pilots/:id', scenario: 'managed profile edit', scope: 'application', target: '.detail-grid', guides: ['pilot'] },
  { name: 'pilot-model-register-desktop', role: 'PILOT', route: '/models', scenario: 'model create', scope: 'workspace', target: '.table-shell', guides: ['pilot'] },
  { name: 'pilot-model-record-desktop', role: 'PILOT', route: '/models/:id', scenario: 'model edit and status', scope: 'workspace', target: '.detail-grid', guides: ['pilot'] },
  { name: 'pilot-flights-register-desktop', role: 'PILOT', route: '/flights', scenario: 'flight record', scope: 'workspace', target: '.table-shell', guides: ['pilot'] },
  { name: 'pilot-batteries-register-desktop', role: 'PILOT', route: '/batteries', scenario: 'battery retirement', scope: 'workspace', target: '.table-shell', guides: ['pilot'] },
  { name: 'pilot-battery-record-desktop', role: 'PILOT', route: '/batteries/:id', scenario: 'battery charge and retirement', scope: 'workspace', target: '.charge-list', guides: ['pilot'] },
  { name: 'pilot-maintenance-record-desktop', role: 'PILOT', route: '/models/:id', scenario: 'maintenance and comments', scope: 'workspace', target: '.maintenance-list', guides: ['pilot'] },
  { name: 'viewer-pilots-register-desktop', role: 'VIEWER', route: '/pilots', scenario: 'permitted pilot register', scope: 'workspace', target: '.table-shell', guides: ['viewer'] },
  { name: 'viewer-pilot-record-desktop', role: 'VIEWER', route: '/pilots/:id', scenario: 'permitted pilot record', scope: 'application', target: '.detail-grid', guides: ['viewer'] },
  { name: 'viewer-model-register-desktop', role: 'VIEWER', route: '/models', scenario: 'permitted model register', scope: 'workspace', target: '.table-shell', guides: ['viewer'] },
  { name: 'viewer-model-record-desktop', role: 'VIEWER', route: '/models/:id', scenario: 'permitted model record', scope: 'workspace', target: '.detail-grid', guides: ['viewer'] },
  { name: 'viewer-airfields-register-desktop', role: 'VIEWER', route: '/airfields', scenario: 'shared read-only airfields register', scope: 'workspace', target: '.table-shell', guides: ['pilot', 'viewer'] },
  { name: 'viewer-airfield-record-desktop', role: 'VIEWER', route: '/airfields/:id', scenario: 'permitted airfield record', scope: 'application', target: '.detail-grid', guides: ['viewer'] },
  { name: 'viewer-flights-register-desktop', role: 'VIEWER', route: '/flights', scenario: 'permitted flight register', scope: 'workspace', target: '.table-shell', guides: ['viewer'] },
  { name: 'viewer-flight-record-desktop', role: 'VIEWER', route: '/flights/:id', scenario: 'permitted flight record', scope: 'workspace', target: '.detail-grid', guides: ['viewer'] },
  { name: 'viewer-batteries-register-desktop', role: 'VIEWER', route: '/batteries', scenario: 'permitted battery register', scope: 'workspace', target: '.table-shell', guides: ['viewer'] },
  { name: 'viewer-battery-record-desktop', role: 'VIEWER', route: '/batteries/:id', scenario: 'permitted charged battery record', scope: 'workspace', target: '.charge-list', guides: ['viewer'] },
]

export const GUIDE_CAPTURE_MAP = Object.freeze(Object.fromEntries(
  ['admin', 'pilot', 'viewer'].map((guideRole) => [
    guideRole,
    CAPTURE_INVENTORY.filter((capture) => capture.guides.includes(guideRole)).map((capture) => capture.name),
  ]),
))

const CAPTURE_BY_NAME = new Map(CAPTURE_INVENTORY.map((capture) => [capture.name, capture]))

export function captureGeometry({ scope, workspace, target, sidebar, viewport }) {
  const clip = scope === 'row'
    ? { x: target.left - 5, y: target.top - 5, width: target.width + 10, height: target.height + 10 }
    : scope === 'safe'
      ? {
          x: workspace.left,
          y: workspace.top,
          width: workspace.right - workspace.left,
          height: workspace.bottom - workspace.top,
        }
    : scope === 'application'
      ? { x: 0, y: 0, width: viewport.width, height: viewport.height }
    : {
        x: workspace.left,
        y: 0,
        width: Math.min(workspace.right, viewport.width) - workspace.left,
        height: viewport.height,
      }
  if (clip.width <= 0 || clip.height <= 0
    || clip.x < 0 || clip.y < 0
    || clip.x + clip.width > viewport.width
    || clip.y + clip.height > viewport.height) {
    throw new Error('The guide screenshot area was unavailable or outside the visible application workspace.')
  }
  if ((scope === 'workspace' && (clip.x < sidebar.right || clip.height !== viewport.height))
    || (scope === 'safe' && clip.x < sidebar.right)
    || (scope === 'application' && (clip.x !== 0 || clip.y !== 0
      || clip.width !== viewport.width || clip.height !== viewport.height
      || sidebar.right <= 0 || sidebar.right > viewport.width))) {
    throw new Error('The wide guide screenshot would include account chrome or leave the application viewport.')
  }
  const pad = 5
  const highlight = {
    x: Math.max(1, target.left - clip.x - pad),
    y: Math.max(1, target.top - clip.y - pad),
    width: Math.min(clip.width - 2, target.width + 2 * pad),
    height: Math.min(clip.height - 2, target.height + 2 * pad),
  }
  if (highlight.x + highlight.width > clip.width - 1) highlight.width = clip.width - highlight.x - 1
  if (highlight.y + highlight.height > clip.height - 1) highlight.height = clip.height - highlight.y - 1
  if (highlight.width <= 0 || highlight.height <= 0) {
    throw new Error('The highlighted task region was outside the captured workspace.')
  }
  return { clip, highlight }
}

export function addCaptureHighlight(document, { clip, highlight }, id = 'flightlog-guide-highlight') {
  if (document.getElementById(id)) throw new Error('A guide highlight annotation is already present.')
  const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg')
  svg.id = id
  svg.setAttribute('aria-hidden', 'true')
  svg.setAttribute('data-guide-annotation', 'true')
  Object.assign(svg.style, {
    position: 'fixed',
    left: `${clip.x}px`,
    top: `${clip.y}px`,
    width: `${clip.width}px`,
    height: `${clip.height}px`,
    overflow: 'visible',
    pointerEvents: 'none',
    zIndex: '2147483647',
  })
  const outline = document.createElementNS('http://www.w3.org/2000/svg', 'rect')
  outline.setAttribute('x', String(highlight.x))
  outline.setAttribute('y', String(highlight.y))
  outline.setAttribute('width', String(highlight.width))
  outline.setAttribute('height', String(highlight.height))
  outline.setAttribute('fill', 'none')
  outline.setAttribute('stroke', '#c94d2b')
  outline.setAttribute('stroke-width', '3')
  outline.setAttribute('stroke-dasharray', '8 4')
  svg.append(outline)
  document.body.append(svg)
  return svg
}

function containsIdentityToken(text, identity) {
  if (!identity) return false
  let start = text.indexOf(identity)
  while (start !== -1) {
    const before = Array.from(text.slice(0, start)).at(-1)
    const after = Array.from(text.slice(start + identity.length))[0]
    const isIdentityCharacter = (character) => character !== undefined
      && /[\p{L}\p{N}\p{M}_]/u.test(character)
    if (!isIdentityCharacter(before) && !isIdentityCharacter(after)) return true
    start = text.indexOf(identity, start + identity.length)
  }
  return false
}

export function assertSafeCaptureText(name, text, identity, forbiddenCredentials = [], forbiddenIdentities = []) {
  if (identity && !text.includes(identity)) {
    throw new Error(`The ${name} capture region did not contain its expected synthetic task identity.`)
  }
  if (forbiddenCredentials.some((value) => value && text.includes(value))) {
    throw new Error(`The ${name} capture region contained a forbidden credential.`)
  }
  if (forbiddenIdentities.some((value) => containsIdentityToken(text, value))) {
    throw new Error(`The ${name} capture region contained a forbidden account identity.`)
  }
  if (/\bBearer\s+[A-Za-z0-9._~-]{12,}|\beyJ[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\b/u.test(text)) {
    throw new Error(`The ${name} capture region contained a credential-shaped value.`)
  }
}

export function createCapturePrivacyArguments(scope, bootstrapUsername, forbiddenCredentials) {
  return {
    forbiddenCredentials,
    forbiddenIdentities: scope === 'application' || !bootstrapUsername ? [] : [bootstrapUsername],
  }
}

export function createForbiddenCaptureText(adminPassword, adminToken, syntheticAccountPasswords = []) {
  return [adminPassword, adminToken, ...syntheticAccountPasswords]
}

export function collectVisibleCaptureText(document, roots, clip) {
  const nodeFilter = document.defaultView.NodeFilter
  const elementNode = document.defaultView.Node.ELEMENT_NODE
  const inlineDisplays = new Set(['inline', 'contents', 'inline-block', 'inline-flex', 'inline-grid'])
  const isWithinClip = (rect) => rect.right > clip.left && rect.left < clip.right
    && rect.bottom > clip.top && rect.top < clip.bottom
  const visibleRects = (rects) => [...rects].filter(isWithinClip)
  const hasVisibleStyle = (element) => {
    const style = document.defaultView.getComputedStyle(element)
    return style.display !== 'none' && style.visibility !== 'hidden'
  }
  const isVisibleControl = (element) => hasVisibleStyle(element)
    && visibleRects(element.getClientRects()).length > 0
  const touchesOnSameLine = (firstRects, secondRects) => {
    const first = firstRects.at(-1)
    const second = secondRects[0]
    const verticalOverlap = first && second
      ? Math.min(first.bottom, second.bottom) - Math.max(first.top, second.top)
      : 0
    // Baseline-aligned mixed-font runs can have different tops but a shared bottom.
    return Boolean(first && second && verticalOverlap > 0
      && Math.abs(first.bottom - second.bottom) <= 1
      && (Math.abs(first.right - second.left) <= 1 || Math.abs(first.left - second.right) <= 1))
  }
  const blockContext = (element, root) => {
    let current = element
    while (current && current !== root) {
      const display = document.defaultView.getComputedStyle(current).display
      if (display && !inlineDisplays.has(display)) return current
      current = current.parentElement
    }
    return root
  }
  const inputTypesWithoutRenderedText = new Set([
    'hidden', 'checkbox', 'radio', 'image', 'file', 'color', 'range',
  ])
  let text = ''
  let previousBlock = null
  let previousRects = []
  const appendVisibleText = (value, block, rects) => {
    if (previousBlock && block !== previousBlock && !touchesOnSameLine(previousRects, rects)) text += '\n'
    text += value
    previousBlock = block
    previousRects = rects
  }
  for (const root of roots) {
    const walker = document.createTreeWalker(
      root,
      nodeFilter.SHOW_ELEMENT | nodeFilter.SHOW_TEXT,
    )
    while (walker.nextNode()) {
      const node = walker.currentNode
      if (node.nodeType === elementNode) {
        if (node.tagName !== 'INPUT' && node.tagName !== 'TEXTAREA') continue
        if (node.tagName === 'INPUT' && inputTypesWithoutRenderedText.has(node.type)) continue
        if (!node.value || !isVisibleControl(node)) continue
        const block = blockContext(node, root)
        appendVisibleText(node.value, block, visibleRects(node.getClientRects()))
        continue
      }
      if (node.parentElement?.tagName === 'TEXTAREA') continue
      if (!node.textContent) continue
      const range = document.createRange()
      range.selectNodeContents(node)
      const rects = visibleRects(range.getClientRects())
      if (!rects.length || !hasVisibleStyle(node.parentElement)) continue
      const block = blockContext(node.parentElement, root)
      appendVisibleText(node.textContent, block, rects)
    }
    if (previousBlock) text += '\n'
    previousBlock = null
    previousRects = []
  }
  return text
}

export function assertSyntheticApplicationAccounts(name, {
  sessionUsername,
  visibleAccountNames,
  listedUsernames = [],
  assignmentUsernames = [],
}, expectedUsernames, {
  completeUserList = false,
  expectedSessionUsername,
  bootstrapUsername,
} = {}) {
  const expected = [...new Set(expectedUsernames)]
  const allowed = new Set(expected)
  const observed = [sessionUsername, ...visibleAccountNames, ...listedUsernames, ...assignmentUsernames]
  const syntheticBootstrap = /^(?:admin|(?:synthetic|test|bootstrap|flightlog-check)[-_][a-z0-9][a-z0-9_-]*)$/iu
  if (!bootstrapUsername || !syntheticBootstrap.test(bootstrapUsername) || !allowed.has(bootstrapUsername)) {
    throw new Error(`The ${name} application viewport had an unverified bootstrap account identity.`)
  }
  if (!sessionUsername || sessionUsername !== expectedSessionUsername || !allowed.has(sessionUsername)
    || visibleAccountNames.length !== 1 || visibleAccountNames[0] !== sessionUsername
    || observed.some((username) => !username || !allowed.has(username))) {
    throw new Error(`The ${name} application viewport contained an unexpected or non-synthetic account identity.`)
  }
  if (completeUserList
    && (listedUsernames.length !== expected.length
      || JSON.stringify([...listedUsernames].sort()) !== JSON.stringify([...expected].sort()))) {
    throw new Error(`The ${name} application viewport did not contain exactly the isolated synthetic accounts.`)
  }
}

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
    return () => this.listeners.set(method, listeners.filter((listener) => listener !== callback))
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
      '--window-size=1280,1400',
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
    const apiRequests = new Map()
    const apiEvents = []
    let apiEventSequence = 0
    cdp.on('Runtime.exceptionThrown', () => issues.push('page exception'))
    cdp.on('Log.entryAdded', ({ entry }) => {
      if (entry?.source === 'console-api' && entry.level === 'error') issues.push('page console error')
    })
    cdp.on('Network.requestWillBeSent', ({ requestId, request }) => {
      if (request?.url) {
        let pathname = '/api/[invalid path]'
        let pilotId = null
        let modelId = null
        try {
          const requestUrl = new URL(request.url)
          pathname = requestUrl.pathname
          pilotId = requestUrl.searchParams.get('pilotId')
          modelId = requestUrl.searchParams.get('modelId')
        } catch {
          pathname = '/api/[invalid path]'
        }
        if (pathname !== '/api' && !pathname.startsWith('/api/')) return
        const method = request.method ?? 'UNKNOWN'
        const requestState = {
          requestId, pathname, method, pilotId, modelId, responseReceived: false,
          startedAtSequence: ++apiEventSequence,
        }
        apiRequests.set(requestId, requestState)
        apiEvents.push({ type: 'request', sequence: requestState.startedAtSequence, requestId, pathname, method, pilotId, modelId })
      }
    })
    cdp.on('Network.responseReceived', ({ requestId, response }) => {
      const request = apiRequests.get(requestId)
      if (request) {
        request.responseReceived = true
        const event = {
          type: 'response', sequence: ++apiEventSequence, pathname: request.pathname, method: request.method,
          pilotId: request.pilotId, modelId: request.modelId, startedAtSequence: request.startedAtSequence,
          status: response?.status ?? null,
        }
        apiEvents.push(event)
        if (request.pathname === '/api/batteries' && request.method === 'GET' && response?.status === 200) {
          cdp.send('Network.getResponseBody', { requestId }).then(({ body }) => {
            try {
              const payload = JSON.parse(body)
              event.batterySummary = (payload.content ?? []).map((battery) => ({
                name: battery.name,
                pilotId: battery.pilotId,
                status: battery.status,
              }))
            } catch {
              event.batterySummaryUnavailable = true
            }
          }, () => { event.batterySummaryUnavailable = true })
        }
        if (request.pathname === '/api/models' && request.method === 'GET' && response?.status === 200) {
          cdp.send('Network.getResponseBody', { requestId }).then(({ body }) => {
            try {
              const payload = JSON.parse(body)
              event.modelSummary = (payload.content ?? []).map((model) => ({
                name: model.name,
                pilotNames: (model.pilots ?? []).map((pilot) => pilot.name),
              }))
              event.pageSummary = { page: payload.page, size: payload.size, totalElements: payload.totalElements }
            } catch {
              event.modelSummaryUnavailable = true
            }
          }, () => { event.modelSummaryUnavailable = true })
        }
        if (/^\/api\/flights\/\d+$/u.test(request.pathname) && request.method === 'GET'
          && response?.status === 200) {
          cdp.send('Network.getResponseBody', { requestId }).then(({ body }) => {
            try {
              const payload = JSON.parse(body)
              event.flightSummary = {
                id: payload.id,
                batteryIds: Array.isArray(payload.batteryIds) ? payload.batteryIds : null,
              }
            } catch {
              event.flightSummaryUnavailable = true
            }
          }, () => { event.flightSummaryUnavailable = true })
        }
      }
      if (response?.status >= 400 && response.url.includes('/api/')) {
        let pathname = '/api/[unknown path]'
        try {
          pathname = new URL(response.url).pathname
        } catch {
          // Keep the safe path-only fallback.
        }
        issues.push(`${response.status} ${pathname}`)
      }
    })
    cdp.on('Network.loadingFinished', ({ requestId }) => {
      const request = apiRequests.get(requestId)
      if (request) {
        apiEvents.push({
          type: 'complete', sequence: ++apiEventSequence, pathname: request.pathname, method: request.method,
          pilotId: request.pilotId, modelId: request.modelId, startedAtSequence: request.startedAtSequence,
        })
        apiRequests.delete(requestId)
      }
    })
    cdp.on('Network.loadingFailed', ({ requestId }) => {
      const request = apiRequests.get(requestId)
      if (request) {
        apiRequests.delete(requestId)
        if (!request.responseReceived) {
          apiEvents.push({
            type: 'failure', sequence: ++apiEventSequence, pathname: request.pathname, method: request.method,
            pilotId: request.pilotId, modelId: request.modelId, startedAtSequence: request.startedAtSequence,
          })
          issues.push(`network failure ${request.pathname}`)
        }
      }
    })
    return {
      cdp,
      issues,
      apiEvents,
      get apiEventSequence() { return apiEventSequence },
      getInFlightApiRequests() {
        return [...apiRequests.values()].map(({ pathname, method, startedAtSequence, responseReceived }) => ({
          pathname, method, startedAtSequence, responseReceived,
        }))
      },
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

async function waitForApiResponses(browser, startedAfterSequence, requiredPaths, signal, message, quietMs = 300) {
  const deadline = Date.now() + 15_000
  let quietSince = null
  let lastRelevantSequence = startedAfterSequence
  const relevantEvents = () => browser.apiEvents.filter((event) => {
    if (event.type === 'request') return event.sequence > startedAfterSequence
    return event.startedAtSequence > startedAfterSequence
  })
  while (Date.now() < deadline) {
    checkAborted(signal)
    const events = relevantEvents()
    const requests = events.filter((event) => event.type === 'request')
    const responses = events.filter((event) => event.type === 'response')
    const failedRequests = events.filter((event) => event.type === 'failure')
    const missingPaths = requiredPaths.filter((pathname) => !requests.some((event) =>
      event.pathname === pathname && event.method === 'GET'))
    const pending = browser.getInFlightApiRequests().filter((request) =>
      request.startedAtSequence > startedAfterSequence && !request.responseReceived)
    const latestSequence = events.at(-1)?.sequence ?? startedAfterSequence
    if (failedRequests.length) {
      throw new Error(`${message} API requests failed before responding: ${JSON.stringify(failedRequests)}.`)
    }
    if (missingPaths.length === 0 && pending.length === 0
      && responses.length === requests.length && latestSequence === lastRelevantSequence) {
      quietSince ??= Date.now()
      if (Date.now() - quietSince >= quietMs) return
    } else {
      quietSince = null
      lastRelevantSequence = latestSequence
    }
    await delay(50, signal)
  }
  throw new Error(`${message} Missing paths: ${JSON.stringify(requiredPaths.filter((pathname) =>
    !browser.apiEvents.some((event) => event.type === 'request' && event.sequence > startedAfterSequence
      && event.pathname === pathname && event.method === 'GET')))}; in-flight: ${
    JSON.stringify(browser.getInFlightApiRequests().filter((request) =>
      request.startedAtSequence > startedAfterSequence))}.`)
}

async function waitForNoNewApiRequests(browser, actionStartSequence, signal, message, quietMs = 1000) {
  const deadline = Date.now() + 15_000
  let quietSince = null
  let lastRequestSequence = actionStartSequence
  while (Date.now() < deadline) {
    checkAborted(signal)
    const newRequests = browser.apiEvents.filter((event) => event.type === 'request'
      && event.sequence > actionStartSequence)
    const newestSequence = newRequests.at(-1)?.sequence ?? actionStartSequence
    const newlyInFlight = browser.getInFlightApiRequests()
      .filter((request) => request.startedAtSequence > actionStartSequence)
    if (newlyInFlight.length === 0 && newestSequence === lastRequestSequence) {
      quietSince ??= Date.now()
      if (Date.now() - quietSince >= quietMs) return
    } else {
      quietSince = null
      lastRequestSequence = newestSequence
    }
    await delay(50, signal)
  }
  throw new Error(`${message} New API requests: ${JSON.stringify(browser.apiEvents.filter((event) =>
    event.type === 'request' && event.sequence > actionStartSequence))}.`)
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

async function clickWithBrowserInput(cdp, selector) {
  const target = await browserEvaluate(cdp, `(() => {
    const matches = [...document.querySelectorAll(${JSON.stringify(selector)})]
      .filter((element) => !element.disabled && element.getClientRects().length === 1);
    if (matches.length !== 1) return null;
    const rect = matches[0].getBoundingClientRect();
    return { x: rect.left + rect.width / 2, y: rect.top + rect.height / 2 };
  })()`)
  if (!target) throw new Error(`Expected one visible enabled control for browser input: ${selector}.`)
  await cdp.send('Input.dispatchMouseEvent', { type: 'mouseMoved', x: target.x, y: target.y })
  await cdp.send('Input.dispatchMouseEvent', {
    type: 'mousePressed', x: target.x, y: target.y, button: 'left', clickCount: 1,
  })
  await cdp.send('Input.dispatchMouseEvent', {
    type: 'mouseReleased', x: target.x, y: target.y, button: 'left', clickCount: 1,
  })
}

async function pressBrowserKey(cdp, key, keyCode) {
  const keyEvent = {
    key,
    code: key,
    windowsVirtualKeyCode: keyCode,
    nativeVirtualKeyCode: keyCode,
  }
  await cdp.send('Input.dispatchKeyEvent', { type: 'keyDown', ...keyEvent })
  if (key === 'Enter') {
    await cdp.send('Input.dispatchKeyEvent', {
      type: 'char', ...keyEvent, text: '\r', unmodifiedText: '\r',
    })
  }
  await cdp.send('Input.dispatchKeyEvent', { type: 'keyUp', ...keyEvent })
}

async function readBrowserFocus(cdp) {
  return browserEvaluate(cdp, `(() => {
    const active = document.activeElement;
    if (!active) return null;
    return {
      tagName: active.tagName,
      id: active.id || null,
      role: active.getAttribute("role"),
      ariaLabel: active.getAttribute("aria-label"),
      text: active === document.body ? "" : (active.innerText || active.value || "").trim().slice(0, 100),
      isCancel: active.matches('.modal-body button.button-secondary')
        && active.innerText.trim() === "Cancel",
      selectedOptions: active instanceof HTMLSelectElement
        ? [...active.selectedOptions].map((option) => option.textContent.trim()) : [],
      selection: typeof active.selectionStart === "number"
        ? { start: active.selectionStart, end: active.selectionEnd } : null,
      documentSelection: document.getSelection()?.toString() ?? "",
      documentVisibility: document.visibilityState,
    };
  })()`)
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

export function resolveUniqueOption({ enabled, options }, expectedIdentity, { exact = false } = {}) {
  if (!enabled) return null
  const matches = options.filter((option) => !option.disabled
    && (exact ? option.text.trim() === expectedIdentity : option.text.includes(expectedIdentity)))
  if (matches.length !== 1) {
    throw new Error(matches.length === 0
      ? `No enabled selector option matched "${expectedIdentity}".`
      : `More than one enabled selector option matched "${expectedIdentity}".`)
  }
  return matches[0].value
}

async function setValue(cdp, selector, value) {
  const updated = await browserEvaluate(cdp, `(() => {
    const element = document.querySelector(${JSON.stringify(selector)});
    if (!element || element.disabled) return false;
    const setter = element instanceof HTMLTextAreaElement
      ? Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, "value").set
      : Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set;
    setter.call(element, ${JSON.stringify(String(value))});
    element.dispatchEvent(new Event("input", { bubbles: true }));
    element.dispatchEvent(new Event("change", { bubbles: true }));
    return true;
  })()`)
  if (!updated) throw new Error(`A required form field was not ready: ${selector}.`)
}

async function selectOption(cdp, selector, expectedIdentity, signal, { exact = false, multiple = false } = {}) {
  await waitForBrowser(cdp, `(() => {
    const select = document.querySelector(${JSON.stringify(selector)});
    return Boolean(select && !select.disabled && [...select.options].some((option) => !option.disabled));
  })()`, signal, `The ${selector} options did not become ready.`)
  const state = await browserEvaluate(cdp, `(() => {
    const select = document.querySelector(${JSON.stringify(selector)});
    return { enabled: Boolean(select && !select.disabled), options: [...(select?.options ?? [])]
      .map((option) => ({ value: option.value, text: option.textContent ?? "", disabled: option.disabled })) };
  })()`)
  const value = resolveUniqueOption(state, expectedIdentity, { exact })
  if (value === null) throw new Error(`The ${selector} selector was not enabled.`)
  const selected = await browserEvaluate(cdp, `(() => {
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
  })()`)
  if (!selected) throw new Error(`The ${selector} selector rejected "${expectedIdentity}".`)
}

async function clickText(cdp, text, { selector = 'button', exact = true, within = '.workspace-content' } = {}) {
  const result = await browserEvaluate(cdp, `(() => {
    const root = document.querySelector(${JSON.stringify(within)}) ?? document;
    const matches = [...root.querySelectorAll(${JSON.stringify(selector)})].filter((element) => {
      if (element.disabled || !element.getClientRects().length) return false;
      const actual = element.innerText.trim();
      return ${JSON.stringify(exact)} ? actual === ${JSON.stringify(text)} : actual.includes(${JSON.stringify(text)});
    });
    if (matches.length !== 1) return {
      clicked: false,
      count: matches.length,
      candidates: [...root.querySelectorAll(${JSON.stringify(selector)})]
        .filter((element) => element.getClientRects().length)
        .map((element) => element.innerText.trim()).filter(Boolean).slice(0, 20),
    };
    matches[0].click();
    return { clicked: true, count: 1, candidates: [] };
  })()`)
  if (!result?.clicked) {
    throw new Error(`Expected one enabled "${text}" control (matched ${result?.count ?? 0}; visible controls: ${result?.candidates?.join(' | ') ?? 'unavailable'}).`)
  }
}

async function clickAndAcceptDialog(cdp, text) {
  let resolveDialog
  const opened = new Promise((resolve) => { resolveDialog = resolve })
  const unsubscribe = cdp.on('Page.javascriptDialogOpening', () => {
    cdp.send('Page.handleJavaScriptDialog', { accept: true }).then(resolveDialog, resolveDialog)
  })
  try {
    await clickText(cdp, text)
    await opened
  } finally {
    unsubscribe()
  }
}

async function clickRecordLink(cdp, identity, signal) {
  const href = await browserEvaluate(cdp, `(() => {
    const rows = [...document.querySelectorAll(".data-table tbody tr")]
      .filter((row) => row.innerText.includes(${JSON.stringify(identity)}));
    if (rows.length !== 1) return null;
    return rows[0].querySelector("a.table-link")?.getAttribute("href") ?? null;
  })()`)
  if (!href) throw new Error(`Expected one register row for "${identity}".`)
  await cdp.send('Page.navigate', { url: new URL(href, FRONTEND_URL).href })
  await waitForBrowser(cdp, `location.pathname === ${JSON.stringify(new URL(href, FRONTEND_URL).pathname)}`,
    signal, `The "${identity}" record did not open.`)
  return new URL(href, FRONTEND_URL).pathname
}

export function readDisplayedInteger(cells, label) {
  const field = label.toLowerCase()
  const matches = Array.isArray(cells)
    ? cells.flatMap((cell) => (Array.isArray(cell?.labels) ? cell.labels : [])
      .filter((item) => item?.semanticText?.trim() === label)
      .map(() => cell))
    : []
  if (matches.length === 0) {
    throw new Error(`Could not read the displayed ${field}: no matching "${label}" detail label was found.`)
  }
  if (matches.length !== 1) {
    throw new Error(`Could not read the displayed ${field}: found ${matches.length} matching "${label}" labels.`)
  }

  const values = matches[0].displayedValues
  if (!Array.isArray(values) || values.length === 0) {
    throw new Error(`Could not read the displayed ${field}: the "${label}" detail cell has no displayed value.`)
  }
  if (values.length !== 1) {
    throw new Error(`Could not read the displayed ${field}: the "${label}" detail cell has ${values.length} displayed values.`)
  }

  const value = values[0]?.trim()
  if (!value) {
    throw new Error(`Could not read the displayed ${field}: the "${label}" value is blank.`)
  }
  if (!/^-?\d+$/u.test(value)) {
    throw new Error(`Could not read the displayed ${field}: the "${label}" value is not an integer ("${value}").`)
  }
  const parsed = Number(value)
  if (!Number.isSafeInteger(parsed)) {
    throw new Error(`Could not read the displayed ${field}: the "${label}" value is not a safe integer ("${value}").`)
  }
  return parsed
}

export function isDisplayed(element) {
  if (!element.getClientRects().length) return false
  for (let current = element; current; current = current.parentElement) {
    const style = element.ownerDocument.defaultView.getComputedStyle(current)
    if (style.display === 'none' || style.visibility === 'hidden' || style.visibility === 'collapse'
      || style.contentVisibility === 'hidden' || Number.parseFloat(style.opacity) <= 0) return false
  }
  return true
}

export function collectDetailCells(document, isVisible) {
  return [...document.querySelectorAll('.detail-cell')].map((element) => ({
    labels: [...element.querySelectorAll('span')].map((span) => ({
      semanticText: span.textContent?.trim() ?? '',
      renderedText: span.innerText?.trim() ?? '',
    })),
    displayedValues: [...element.querySelectorAll('strong')]
      .filter(isVisible).map((value) => value.innerText?.trim() ?? ''),
  }))
}

async function detailCount(cdp, label) {
  const cells = await browserEvaluate(cdp, `(${collectDetailCells})(document, ${isDisplayed})`)
  return readDisplayedInteger(cells, label)
}

export function assertBatteryCycleSubtitle(snapshot, batteryId, expected) {
  const field = `Battery ${batteryId} cycle subtitle`
  if (snapshot.path !== `/batteries/${batteryId}`) {
    throw new Error(`${field}: unexpected detail route ${snapshot.path}.`)
  }
  if (snapshot.subtitles.length !== 1) {
    throw new Error(`${field}: expected one displayed subtitle, found ${snapshot.subtitles.length}.`)
  }
  const match = /^Battery pack · \d+ cells · (-?\d+) recorded cycles$/u.exec(snapshot.subtitles[0].trim())
  if (!match || !Number.isSafeInteger(Number(match[1]))) {
    throw new Error(`${field}: invalid displayed subtitle "${snapshot.subtitles[0]}".`)
  }
  const actual = Number(match[1])
  if (actual !== expected) {
    throw new Error(`${field}: displayed ${actual} cycles, expected ${expected}.`)
  }
}

async function assertDisplayedBatteryCycleSubtitle(cdp, batteryId, expected) {
  const snapshot = await browserEvaluate(cdp, `(() => ({
    path: location.pathname,
    subtitles: [...document.querySelectorAll(".detail-heading .detail-title h1 + p")]
      .filter(${isDisplayed}).map((element) => element.innerText),
  }))()`)
  assertBatteryCycleSubtitle(snapshot, batteryId, expected)
}

async function waitForDisplayedInteger(cdp, label, expected, signal, message) {
  const deadline = Date.now() + 15_000
  let observed
  while (Date.now() < deadline) {
    checkAborted(signal)
    observed = await detailCount(cdp, label)
    if (observed === expected) return observed
    await delay(50, signal)
  }
  throw new Error(`${message} (expected ${expected}; last displayed ${label.toLowerCase()} value was ${observed}).`)
}

async function persistedBatteryCycles(cdp, batteryId) {
  const result = await browserEvaluate(cdp, `(async () => {
    let session;
    try { session = JSON.parse(localStorage.getItem("flightlog.session") ?? "null"); } catch { return null; }
    if (!session?.token) return null;
    const response = await fetch(${JSON.stringify(`/api/batteries/${batteryId}`)}, {
      headers: { Authorization: "Bearer " + session.token, Accept: "application/json" },
    });
    if (!response.ok) return null;
    const battery = await response.json();
    return Number.isInteger(battery.cycles) ? battery.cycles : null;
  })()`)
  if (!Number.isInteger(result)) throw new Error('The saved battery cycle count could not be independently read.')
  return result
}

function observeBatteryDetailRequests(cdp, batteryId) {
  const expectedPath = `/api/batteries/${batteryId}`
  const requests = new Map()
  const consumed = new Set()
  const requestListener = ({ requestId, request }) => {
    try {
      if (request.method === 'GET' && new URL(request.url).pathname === expectedPath) {
        requests.set(requestId, { status: null, finished: false, failed: false, bodyPromise: null })
      }
    } catch {
      // Ignore non-URL and unrelated requests.
    }
  }
  const responseListener = ({ requestId, response }) => {
    const request = requests.get(requestId)
    if (request) request.status = response.status
  }
  const finishedListener = ({ requestId }) => {
    const request = requests.get(requestId)
    if (request) {
      request.finished = true
      request.bodyPromise = cdp.send('Network.getResponseBody', { requestId }).catch(() => null)
    }
  }
  const failedListener = ({ requestId }) => {
    const request = requests.get(requestId)
    if (request) request.failed = true
  }
  const unsubscribe = [
    cdp.on('Network.requestWillBeSent', requestListener),
    cdp.on('Network.responseReceived', responseListener),
    cdp.on('Network.loadingFinished', finishedListener),
    cdp.on('Network.loadingFailed', failedListener),
  ]
  return {
    async nextCompleted(signal) {
      const deadline = Date.now() + 15_000
      while (Date.now() < deadline) {
        checkAborted(signal)
        const failedRequest = [...requests.entries()]
          .find(([requestId, item]) => !consumed.has(requestId) && item.failed)
        if (failedRequest) {
          consumed.add(failedRequest[0])
          throw new Error(`The UI-issued GET ${expectedPath} failed before completion.`)
        }
        const completedEntry = [...requests.entries()]
          .find(([requestId, item]) => !consumed.has(requestId) && item.status !== null && item.finished)
        if (completedEntry) {
          const [requestId, completed] = completedEntry
          consumed.add(requestId)
          if (completed.status !== 200) {
            throw new Error(`The UI-issued GET ${expectedPath} completed with HTTP ${completed.status}.`)
          }
          const body = await completed.bodyPromise
          let battery
          try {
            const text = body.base64Encoded ? Buffer.from(body.body, 'base64').toString('utf8') : body.body
            battery = JSON.parse(text)
          } catch {
            throw new Error(`The completed UI-issued GET ${expectedPath} returned unreadable JSON.`)
          }
          if (!Number.isInteger(battery?.cycles)) {
            throw new Error(`The completed UI-issued GET ${expectedPath} had no integer cycle count.`)
          }
          return { status: completed.status, cycles: battery.cycles }
        }
        await delay(50, signal)
      }
      throw new Error(`The UI-issued GET ${expectedPath} did not complete before the browser-check timeout.`)
    },
    stop() {
      for (const removeListener of unsubscribe) removeListener()
    },
  }
}

async function waitForElementTextIncludes(cdp, selector, expected, signal, label) {
  const expression = `[...document.querySelectorAll(${JSON.stringify(selector)})].some((element) => element.innerText.includes(${JSON.stringify(expected)}))`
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
  const battery = await authenticatedRequest('/api/batteries', {
    method: 'POST',
    token: admin.token,
    body: {
      pilotId: pilot.id,
      name: `Browser Check Active Battery ${nonce}`,
      cellCount: 3,
      capacity: 2200,
      cRating: 45,
      purchaseDate: '2026-01-01',
    },
  })
  return {
    admin: { username: config.adminUsername, password: config.adminPassword },
    pilot: { username: pilotUsername, password },
    viewer: { username: viewerUsername, password },
    pilotId: pilot.id,
    pilotName: pilot.name,
    modelId: model.id,
    modelName: model.name,
    airfieldId: airfield.id,
    airfieldName: airfield.name,
    flightBatteryId: battery.id,
    flightBatteryName: battery.name,
    forbiddenCaptureText: createForbiddenCaptureText(config.adminPassword, admin.token, [password]),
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

function routePatternMatches(pattern, pathname) {
  const expected = pattern.split('/').filter(Boolean)
  const actual = pathname.split('/').filter(Boolean)
  return expected.length === actual.length
    && expected.every((segment, index) => segment.startsWith(':')
      ? /^\d+$/u.test(actual[index])
      : segment === actual[index])
}

async function captureGuideState(cdp, captureDir, name, {
  identity,
  forbiddenCredentials = [],
  forbiddenIdentities = [],
  syntheticUsernames = [],
  bootstrapUsername,
  sessionUsername,
  signal,
} = {}) {
  if (!captureDir) return
  await waitForBrowser(cdp,
    `(() => {
      const page = document.querySelector(".page-enter");
      return !page || page.getAnimations().every((animation) => animation.playState === "finished");
    })()`,
    signal, `The ${name} application view did not finish its transition before capture.`)
  const metadata = CAPTURE_BY_NAME.get(name)
  if (!metadata) throw new Error(`The guide capture "${name}" is not in the deterministic inventory.`)
  const currentPath = await browserEvaluate(cdp, 'location.pathname')
  if (!routePatternMatches(metadata.route, currentPath)) {
    throw new Error(`The ${name} capture was attempted outside its verified ${metadata.route} journey.`)
  }
  const probe = await browserEvaluate(cdp, `(() => {
    const scope = ${JSON.stringify(metadata.scope)};
    const main = document.querySelector(".workspace-main");
    const sidebar = document.querySelector(".sidebar");
    const requestedSelector = ${JSON.stringify(metadata.target)};
    const candidates = [...document.querySelectorAll(requestedSelector)];
    const cropElements = ${JSON.stringify(metadata.crop ?? [])}
      .map((selector) => document.querySelector(selector)).filter(Boolean);
    const matches = candidates.filter((element) =>
      ${JSON.stringify(metadata.scope === 'row' || metadata.target === 'tbody tr' ? identity : '')}
        ? element.innerText.includes(${JSON.stringify(identity)})
        : true);
    if (!main || !sidebar || matches.length !== 1
      || (scope === "safe" && cropElements.length !== ${JSON.stringify(metadata.crop?.length ?? 0)})) return null;
    const target = matches[0];
    const viewport = { width: window.innerWidth, height: window.innerHeight };
    if (scope === "workspace" || scope === "application") {
      const before = target.getBoundingClientRect();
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
        : {
            left: workspaceBounds.left,
            top: scope === "safe" ? workspaceBounds.top : 0,
            right: Math.min(workspaceBounds.right, viewport.width),
            bottom: scope === "safe" ? Math.min(workspaceBounds.bottom, viewport.height) : viewport.height,
          };
    const captureRoots = scope === "application" ? [document.body]
      : scope === "safe" ? cropElements
        : [scope === "row" ? target : main];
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
      viewport,
      hasAccountChrome: Boolean(main.querySelector(".sidebar, .sidebar-footer, .account-copy, .account-avatar")),
    };
  })()`)
  if (!probe) throw new Error(`The ${name} screenshot target was missing or ambiguous.`)
  if (probe.hasAccountChrome && metadata.scope !== 'application') {
    throw new Error(`The ${name} screenshot region included account chrome.`)
  }
  if (metadata.scope === 'application') {
    assertSyntheticApplicationAccounts(name, probe, syntheticUsernames, {
      completeUserList: metadata.route === '/users',
      expectedSessionUsername: sessionUsername,
      bootstrapUsername,
    })
  }
  const geometry = captureGeometry(probe)
  assertSafeCaptureText(name, probe.text, identity, forbiddenCredentials, forbiddenIdentities)
  await mkdir(captureDir, { recursive: true })
  const annotationId = 'flightlog-guide-highlight'
  const installAnnotation = `(() => {
    const add = ${addCaptureHighlight.toString()};
    add(document, ${JSON.stringify(geometry)}, ${JSON.stringify(annotationId)});
    return true;
  })()`
  if (!(await browserEvaluate(cdp, installAnnotation))) {
    throw new Error(`The ${name} task highlight could not be added.`)
  }
  try {
    const { data } = await cdp.send('Page.captureScreenshot', {
      format: 'png',
      fromSurface: true,
      captureBeyondViewport: false,
      clip: { ...geometry.clip, scale: 1 },
    })
    if (!data) throw new Error('Chrome did not return a guide screenshot.')
    await writeFile(path.join(captureDir, `${name}.png`), Buffer.from(data, 'base64'), { flag: 'wx' })
  } finally {
    await browserEvaluate(cdp, `document.getElementById(${JSON.stringify(annotationId)})?.remove(); true`)
  }
}

async function runRealScenarios(browser, config, signal, report, captureDir) {
  const { cdp, issues, apiEvents } = browser
  await verifyCssVisibilityRegression(cdp)
  report('CSS visibility regression: PASS')
  let setup
  try {
    setup = await createSyntheticSetup(config)
  } catch (error) {
    for (const role of ['ADMIN', 'PILOT', 'VIEWER']) report(`${role}: NOT RUN (setup failed)`)
    throw error
  }
  const failures = []
  const scenario = async (role, name, run) => {
    checkAborted(signal)
    issues.length = 0
    try {
      await run()
      if (issues.length) throw new Error(`Dependent request or page error: ${issues.join('; ')}.`)
      report(`${role}: ${name}: PASS`)
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Unexpected browser assertion failure.'
      let uiFailure = ''
      try {
        uiFailure = await browserEvaluate(cdp, `document.querySelector('[role="alert"], .form-error, .inline-error')?.innerText.trim() ?? ""`)
      } catch {
        uiFailure = ''
      }
      const requestFailure = issues.length ? `; requests/page errors: ${issues.join('; ')}` : ''
      const visibleFailure = uiFailure ? `; visible UI: ${uiFailure}` : ''
      report(`${role}: ${name}: FAIL — ${message}${requestFailure}${visibleFailure}`)
      failures.push(`${role}: ${name}`)
    }
  }
  const capture = (name, identity) => {
    const metadata = CAPTURE_BY_NAME.get(name)
    const roleAccount = setup[metadata.role.toLowerCase()]
    const privacyArguments = createCapturePrivacyArguments(
      metadata.scope,
      setup.admin.username,
      setup.forbiddenCaptureText,
    )
    return captureGuideState(cdp, captureDir, name, {
      identity,
      ...privacyArguments,
      syntheticUsernames: [setup.admin.username, setup.pilot.username, setup.viewer.username],
      bootstrapUsername: setup.admin.username,
      sessionUsername: roleAccount.username,
      signal,
    })
  }
  const waitHeading = (title) => waitForElementTextIncludes(
    cdp, '.page-heading h1', title, signal, `${title} page heading`,
  )
  const completedApiRead = (start, { pathname, pilotId = null, modelId = null }) =>
    apiEvents.slice(start).some((event) => event.type === 'response' && event.method === 'GET'
      && event.pathname === pathname && event.pilotId === pilotId
      && event.modelId === modelId && event.status === 200)
  const waitForApiReads = async (start, reads, description) => {
    const deadline = Date.now() + STARTUP_TIMEOUT_MS
    while (Date.now() < deadline && reads.some((read) => !completedApiRead(start, read))) {
      await delay(100, signal)
    }
    const missing = reads.find((read) => !completedApiRead(start, read))
    if (missing) throw new Error(`${description} did not complete ${missing.pathname} successfully.`)
  }
  const assertRoleOptions = async (selector) => {
    const values = await browserEvaluate(cdp, `(() => {
      const select = document.querySelector(${JSON.stringify(selector)});
      return select ? [...select.options].map((option) => option.text.trim()) : null;
    })()`)
    if (!values || JSON.stringify(values) !== JSON.stringify(['ADMIN', 'PILOT', 'VIEWER'])) {
      throw new Error('The account-role selector did not offer exactly ADMIN, PILOT, and VIEWER.')
    }
  }
  const detailPath = (kind, id) => `${FRONTEND_URL}/${kind}/${id}`
  const assertDetailHistory = async (expected) => {
    await waitForElementTextIncludes(cdp, '.detail-lower-grid', 'Comments', signal, 'record comments panel')
    await waitForElementTextIncludes(cdp, '.detail-lower-grid', 'Audit history', signal, 'record audit history')
    if (expected.includes('flights')) {
      await waitForElementTextIncludes(cdp, '.workspace-content', 'Recorded flights', signal, 'related flight history')
    }
    if (expected.includes('maintenance')) {
      await waitForElementTextIncludes(cdp, '.workspace-content', 'Maintenance history', signal, 'maintenance history')
    }
    if (expected.includes('charges')) {
      await waitForElementTextIncludes(cdp, '.workspace-content', 'Charge history', signal, 'charge history')
    }
  }
  const assertAuditEntries = async () => {
    const count = await browserEvaluate(cdp, `document.querySelectorAll(".detail-lower-grid > .detail-section:last-child .activity-item").length`)
    if (!Number.isInteger(count) || count < 1) throw new Error('The synthetic record did not show its audit history entry.')
  }
  const assertRelatedFlight = async (flightId, identity, label) => {
    const route = `/flights/${flightId}`
    await waitForBrowser(cdp, `(() => [...document.querySelectorAll(".related-list .related-row")]
      .filter((row) => new URL(row.href, location.href).pathname === ${JSON.stringify(route)}
        && row.innerText.includes(${JSON.stringify(identity)})).length === 1)()`,
    signal, `The completed ${label} history did not show the expected synthetic flight and ${identity}.`)
  }
  const assertViewerReadOnly = async () => {
    for (const [selector, label] of [
      ['.edit-panel', 'record edit panel'],
      ['#model-status-quick', 'model status control'],
      ['.manager-assignment', 'manager control'],
      ['.retire-row', 'battery retirement control'],
      ['.maintenance-form', 'maintenance form'],
      ['#correct-date', 'maintenance correction control'],
    ]) await assertAbsent(cdp, selector, label)
    for (const text of ['Edit details', 'Change status', 'Add entry', 'Record maintenance', 'Record charge', 'Correct']) {
      await assertTextAbsent(cdp, text, `${text} management control`)
    }
  }

  await scenario('ADMIN', 'account roles and manager assignments', async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal)
    await assertShell(cdp, 'ADMIN', true, signal)
    await visit(cdp, `${FRONTEND_URL}/users`, signal)
    await waitForElementTextIncludes(cdp, '.page-heading h1', 'Users & access', signal, 'account access view')
    await waitForElementTextIncludes(cdp, '.section-band', 'Manager assignments', signal, 'manager assignments section')
    const roleSelector = `select[aria-label="Change role for ${setup.viewer.username}"]`
    await waitForVisible(cdp, roleSelector, 'synthetic viewer role selector', signal)
    await assertRoleOptions(roleSelector)
    await selectOption(cdp, roleSelector, 'PILOT', signal, { exact: true })
    await waitForBrowser(cdp, `document.querySelector(${JSON.stringify(roleSelector)})?.closest("tr")?.querySelectorAll("td")[2]?.innerText.trim() === "PILOT"`,
      signal, 'The temporary synthetic VIEWER role change did not refresh.')
    try {
      await capture('admin-users-access-desktop', setup.viewer.username)
    } finally {
      await selectOption(cdp, roleSelector, 'VIEWER', signal, { exact: true })
      await waitForBrowser(cdp, `document.querySelector(${JSON.stringify(roleSelector)})?.closest("tr")?.querySelectorAll("td")[2]?.innerText.trim() === "VIEWER"`,
        signal, 'The synthetic VIEWER role was not restored.')
    }
    await waitForBrowser(cdp, `document.querySelector(${JSON.stringify(`select[aria-label="Change role for ${setup.pilot.username}"]`)})?.closest("tr")?.querySelectorAll("td")[2]?.innerText.trim() === "PILOT"`,
      signal, 'The synthetic manager account did not remain PILOT.')
    const assignmentSelector = '.assignment-row'
    const row = await browserEvaluate(cdp, `(() => [...document.querySelectorAll(${JSON.stringify(assignmentSelector)})]
      .find((element) => element.innerText.includes(${JSON.stringify(setup.pilotName)}))?.innerText ?? null)()`)
    if (!row?.includes(setup.pilot.username)) throw new Error('The synthetic manager was not initially assigned.')
    await click(cdp, `button[aria-label="Remove ${setup.pilot.username}"]`)
    await waitForBrowser(cdp, `(() => {
      const row = [...document.querySelectorAll(${JSON.stringify(assignmentSelector)})]
        .find((element) => element.innerText.includes(${JSON.stringify(setup.pilotName)}));
      return Boolean(row?.innerText.includes("UNASSIGNED"));
    })()`, signal, 'The refreshed manager row did not show the unassigned state.')
    const managerSelector = `select[aria-label="Select manager for ${setup.pilotName}"]`
    await selectOption(cdp, managerSelector, setup.pilot.username, signal)
    await click(cdp, `button[aria-label="Assign manager to ${setup.pilotName}"]`)
    await waitForBrowser(cdp, `(() => {
      const row = [...document.querySelectorAll(${JSON.stringify(assignmentSelector)})]
        .find((element) => element.innerText.includes(${JSON.stringify(setup.pilotName)}));
      return Boolean(row?.innerText.includes(${JSON.stringify(setup.pilot.username)}));
    })()`, signal, 'The manager assignment did not refresh with the synthetic PILOT.')
    await capture('admin-manager-assignments-desktop', setup.pilotName)
  })

  await scenario('ADMIN', 'shared airfield create and edit', async () => {
    await visit(cdp, `${FRONTEND_URL}/airfields`, signal)
    await waitHeading('Airfields')
    await waitForVisible(cdp, '.page-heading button.button-primary', 'Add Airfield control', signal)
    await click(cdp, '.page-heading button.button-primary')
    await waitForVisible(cdp, '#airfield-name', 'airfield creation form', signal)
    setup.guideAirfieldName = `Guide Airfield ${setup.pilotName.split(' ').at(-1)}`
    await setValue(cdp, '#airfield-name', setup.guideAirfieldName)
    await setValue(cdp, '#airfield-latitude', '41.25')
    await setValue(cdp, '#airfield-longitude', '-72.5')
    await clickText(cdp, 'Save airfield', { selector: 'form.modal-body button[type="submit"]', exact: true })
    await waitForElementTextIncludes(cdp, '.data-table', setup.guideAirfieldName, signal, 'created airfield register row')
    await capture('admin-airfields-register-desktop', setup.guideAirfieldName)
    await clickRecordLink(cdp, setup.guideAirfieldName, signal)
    setup.guideAirfieldId = Number((await browserEvaluate(cdp, 'location.pathname')).split('/').at(-1))
    await waitHeading(setup.guideAirfieldName)
    await clickText(cdp, 'Edit details')
    await waitForVisible(cdp, '#edit-airfield-name', 'airfield edit form', signal)
    setup.guideAirfieldName = `${setup.guideAirfieldName} Updated`
    await setValue(cdp, '#edit-airfield-name', setup.guideAirfieldName)
    await setValue(cdp, '#edit-airfield-latitude', '42.5')
    await setValue(cdp, '#edit-airfield-longitude', '-73.25')
    await clickText(cdp, 'Save changes')
    await waitForElementTextIncludes(cdp, '.page-heading h1', setup.guideAirfieldName, signal, 'saved airfield name')
    await waitForElementTextIncludes(cdp, '.detail-grid', '42.5', signal, 'saved airfield latitude')
    await waitForElementTextIncludes(cdp, '.detail-grid', '-73.25', signal, 'saved airfield longitude')
    await capture('admin-airfield-record-desktop', setup.guideAirfieldName)
  })

  await scenario('PILOT', 'managed profile edit', async () => {
    await signIn(cdp, FRONTEND_URL, setup.pilot, signal)
    await assertShell(cdp, 'PILOT', false, signal)
    await visit(cdp, detailPath('pilots', setup.pilotId), signal)
    await waitHeading(setup.pilotName)
    await clickText(cdp, 'Edit details')
    await waitForVisible(cdp, '#edit-pilot-name', 'managed pilot edit form', signal)
    setup.pilotName = `Guide Pilot ${setup.pilotName.split(' ').at(-1)}`
    await setValue(cdp, '#edit-pilot-name', setup.pilotName)
    await setValue(cdp, '#edit-pilot-description', 'Synthetic profile updated through the pilot workflow.')
    await clickText(cdp, 'Save changes')
    await waitForElementTextIncludes(cdp, '.page-heading h1', setup.pilotName, signal, 'refreshed managed pilot name')
    await capture('pilot-profile-record-desktop', setup.pilotName)
  })

  await scenario('PILOT', 'model create, edit, and status', async () => {
    await visit(cdp, `${FRONTEND_URL}/models`, signal)
    await waitHeading('Models')
    await click(cdp, '.page-heading button.button-primary')
    await waitForVisible(cdp, '#model-pilot', 'assigned-pilot model form', signal)
    await selectOption(cdp, '#model-pilot', setup.pilotName, signal)
    setup.guideModelName = `Guide Model ${setup.pilotName.split(' ').at(-1)}`
    await setValue(cdp, '#model-name', setup.guideModelName)
    await selectOption(cdp, '#model-type', 'Plane', signal, { exact: true })
    await clickText(cdp, 'Save model', { selector: 'form.modal-body button[type="submit"]', exact: true })
    await waitForElementTextIncludes(cdp, '.data-table', setup.guideModelName, signal, 'created model row')
    await capture('pilot-model-register-desktop', setup.guideModelName)
    await clickRecordLink(cdp, setup.guideModelName, signal)
    await waitHeading(setup.guideModelName)
    await clickText(cdp, 'Edit details')
    await waitForVisible(cdp, '#edit-model-name', 'model edit form', signal)
    setup.guideModelName = `${setup.guideModelName} Updated`
    await setValue(cdp, '#edit-model-name', setup.guideModelName)
    await clickText(cdp, 'Save changes')
    await waitForElementTextIncludes(cdp, '.page-heading h1', setup.guideModelName, signal, 'refreshed model name')
    await selectOption(cdp, '#model-status-quick', 'Ready', signal, { exact: true })
    await waitForElementTextIncludes(cdp, '.detail-heading .status-chip', 'Ready', signal, 'updated model status')
    const modelPath = await browserEvaluate(cdp, 'location.pathname')
    setup.guideModelId = Number(modelPath.split('/').at(-1))
    if (!Number.isInteger(setup.guideModelId)) throw new Error('The created model detail route did not identify its record.')
    await assertAbsent(cdp, 'button[aria-label="Edit pilot associations"]', 'pilot association editor control')
  })

  await scenario('ADMIN', 'create shared pilot, associate model, and verify cancel', async () => {
    await signIn(cdp, FRONTEND_URL, setup.admin, signal)
    await visit(cdp, `${FRONTEND_URL}/pilots`, signal)
    await waitHeading('Pilots')
    await click(cdp, '.page-heading button.button-primary')
    await waitForVisible(cdp, '#pilot-name', 'shared pilot creation form', signal)
    setup.sharedPilotName = `Guide Shared Pilot ${setup.pilotName.split(' ').at(-1)}`
    await setValue(cdp, '#pilot-name', setup.sharedPilotName)
    await setValue(cdp, '#pilot-description', 'Synthetic shared-aircraft profile created through the pilot workflow.')
    await setValue(cdp, '#pilot-registration', `GSP-${setup.pilotName.split(' ').at(-1)}`)
    await clickText(cdp, 'Save pilot', { selector: 'form.modal-body button[type="submit"]', exact: true })
    await waitForElementTextIncludes(cdp, '.data-table', setup.sharedPilotName, signal, 'new shared pilot row')

    await visit(cdp, `${FRONTEND_URL}/users`, signal)
    await waitHeading('Users & access')
    const managerSelector = `select[aria-label="Select manager for ${setup.sharedPilotName}"]`
    await waitForVisible(cdp, managerSelector, 'shared pilot manager selector', signal)
    await selectOption(cdp, managerSelector, setup.pilot.username, signal, { exact: true })
    const assignButton = `button[aria-label="Assign manager to ${setup.sharedPilotName}"]`
    await waitForVisible(cdp, assignButton, 'shared pilot manager assignment button', signal)
    await click(cdp, assignButton)
    await waitForBrowser(cdp, `(() => {
      const row = [...document.querySelectorAll(".assignment-row")]
        .find((element) => element.innerText.includes(${JSON.stringify(setup.sharedPilotName)}));
      return Boolean(row?.innerText.includes(${JSON.stringify(setup.pilot.username)}));
    })()`, signal, 'The synthetic PILOT account was not assigned to the shared pilot through the UI.')

    await visit(cdp, detailPath('models', setup.guideModelId), signal)
    await waitHeading(setup.guideModelName)
    const associationButton = 'button[aria-label="Edit pilot associations"]'
    await assertVisible(cdp, associationButton, 'administrator association editor control')
    const editorEnabled = await browserEvaluate(cdp, `(() => {
      const button = document.querySelector(${JSON.stringify(associationButton)});
      return Boolean(button && !button.disabled);
    })()`)
    if (!editorEnabled) throw new Error('The administrator association editor control was disabled.')
    await clickText(cdp, 'Edit pilot associations')
    await waitForVisible(cdp, '.association-options', 'pilot association editor', signal)
    await clickText(cdp, setup.sharedPilotName, { selector: 'label.association-option', exact: true })
    await clickText(cdp, 'Save associations', { selector: '.modal-body button.button-primary', exact: true })
    await waitForElementTextIncludes(cdp, '.detail-grid', setup.sharedPilotName, signal, 'saved shared pilot association')
    await waitForElementTextIncludes(cdp, '.detail-grid', setup.pilotName, signal, 'preserved initial pilot association')
    const associationPath = `/api/models/${setup.guideModelId}/pilots`
    await waitForBrowser(cdp, `document.body.innerText.includes(${JSON.stringify(setup.sharedPilotName)})`,
      signal, 'The refreshed shared model detail did not include both pilot names.')
    if (!apiEvents.some((event) => event.type === 'request' && event.method === 'POST'
      && event.pathname === associationPath)) {
      throw new Error('The browser did not issue the expected model-pilot association request.')
    }

    await clickText(cdp, 'Edit pilot associations')
    await waitForVisible(cdp, '.association-options', 'association editor for cancel check', signal)
    const mutationCount = () => apiEvents.filter((event) => event.type === 'request'
      && ['POST', 'DELETE'].includes(event.method)
      && (event.pathname === associationPath || event.pathname.startsWith(`${associationPath}/`))).length
    const mutationsBeforeCancel = mutationCount()
    await clickText(cdp, setup.sharedPilotName, { selector: 'label.association-option', exact: true })
    await clickText(cdp, 'Cancel', { selector: '.modal-body button.button-secondary', exact: true })
    await waitForBrowser(cdp, `!document.querySelector('[role="dialog"]')`, signal,
      'The cancelled association editor did not close.')
    const focusedControl = await browserEvaluate(cdp, 'document.activeElement?.innerText.trim() ?? ""')
    if (focusedControl !== 'Edit pilot associations') {
      throw new Error('Cancelling association edits did not restore focus to the invoking control.')
    }
    if (mutationCount() !== mutationsBeforeCancel) {
      throw new Error('Cancelling staged association removal sent an association mutation request.')
    }
    await waitForElementTextIncludes(cdp, '.detail-grid', setup.sharedPilotName, signal, 'unchanged association after cancel')

    let sharedModelPath
    for (const pilotName of [setup.pilotName, setup.sharedPilotName]) {
      const eventStart = apiEvents.length
      await visit(cdp, `${FRONTEND_URL}/pilots`, signal)
      await waitHeading('Pilots')
      await clickRecordLink(cdp, pilotName, signal)
      await waitHeading(pilotName)
      await waitForElementTextIncludes(cdp, '.related-list', setup.guideModelName, signal,
        `shared model on ${pilotName} detail`)
      const pilotPath = await browserEvaluate(cdp, 'location.pathname')
      const pilotId = pilotPath.match(/^\/pilots\/(\d+)$/)?.[1]
      if (!pilotId) throw new Error(`The visible ${pilotName} link did not open a pilot detail route.`)
      const visibleModelLinks = await browserEvaluate(cdp, `(() => [...document.querySelectorAll(".related-list .related-row")]
        .filter((link) => link.innerText.includes(${JSON.stringify(setup.guideModelName)}))
        .map((link) => new URL(link.href, location.origin).pathname))()`)
      const expectedModelPath = new URL(detailPath('models', setup.guideModelId)).pathname
      if (visibleModelLinks.length !== 1 || visibleModelLinks[0] !== expectedModelPath) {
        throw new Error(`${pilotName} did not expose exactly one visible link to the same shared model.`)
      }
      if (sharedModelPath && visibleModelLinks[0] !== sharedModelPath) {
        throw new Error('The two pilot details linked to different shared model records.')
      }
      sharedModelPath = visibleModelLinks[0]
      const requiredReads = [
        { pathname: `/api/pilots/${pilotId}`, pilotId: null },
        { pathname: '/api/flights', pilotId },
        { pathname: '/api/models', pilotId },
        { pathname: `/api/pilots/${pilotId}/comments`, pilotId: null },
        { pathname: `/api/pilots/${pilotId}/audit`, pilotId: null },
      ]
      const readCompleted = (required) => apiEvents.slice(eventStart).some((event) =>
        event.type === 'response' && event.method === 'GET' && event.pathname === required.pathname
        && event.pilotId === required.pilotId && event.status === 200)
      const deadline = Date.now() + STARTUP_TIMEOUT_MS
      while (Date.now() < deadline && requiredReads.some((required) => !readCompleted(required))) {
        await delay(100, signal)
      }
      const missingRead = requiredReads.find((required) => !readCompleted(required))
      if (missingRead) throw new Error(`${pilotName} detail did not complete ${missingRead.pathname} successfully.`)

      await clickText(cdp, setup.guideModelName, { selector: '.related-list .related-row', exact: false })
      await waitHeading(setup.guideModelName)
      await waitForElementTextIncludes(cdp, '.detail-grid', setup.pilotName, signal,
        'shared model detail initial pilot')
      await waitForElementTextIncludes(cdp, '.detail-grid', setup.sharedPilotName, signal,
        'shared model detail associated pilot')
    }
  })

  await scenario('PILOT', 'flight and related histories', async () => {
    await signIn(cdp, FRONTEND_URL, setup.pilot, signal)
    await visit(cdp, detailPath('batteries', setup.flightBatteryId), signal)
    await waitHeading(setup.flightBatteryName)
    const cyclesBeforeFlight = await detailCount(cdp, 'Cycles')
    await visit(cdp, `${FRONTEND_URL}/flights`, signal)
    await waitHeading('Flights')
    await click(cdp, '.page-heading button.button-primary')
    await waitForVisible(cdp, '#flight-pilot', 'flight creation form', signal)
    await selectOption(cdp, '#flight-pilot', setup.pilotName, signal)
    await selectOption(cdp, '#flight-model', setup.guideModelName, signal)
    await selectOption(cdp, '#flight-airfield', setup.guideAirfieldName, signal)
    await selectOption(cdp, '#flight-batteries', setup.flightBatteryName, signal, { multiple: true })
    const takeoff = new Date(Date.now() - 3_600_000)
    await setValue(cdp, '#flight-takeoff', new Date(takeoff.getTime() - takeoff.getTimezoneOffset() * 60_000)
      .toISOString().slice(0, 16))
    await setValue(cdp, '#flight-duration', '180')
    setup.guideFlightEvent = `Guide flight ${setup.pilotName.split(' ').at(-1)}`
    await setValue(cdp, '#flight-event', setup.guideFlightEvent)
    await clickText(cdp, 'Save flight', { selector: 'form.modal-body button[type="submit"]', exact: true })
    await waitForElementTextIncludes(cdp, '.data-table', setup.guideFlightEvent, signal, 'saved flight register row')
    await clickRecordLink(cdp, setup.guideFlightEvent, signal)
    const flightPath = await browserEvaluate(cdp, 'location.pathname')
    setup.guideFlightId = Number(flightPath.split('/').at(-1))
    await waitForElementTextIncludes(cdp, '.page-heading h1', 'Flight', signal, 'saved flight detail')
    await visit(cdp, detailPath('batteries', setup.flightBatteryId), signal)
    await waitHeading(setup.flightBatteryName)
    const cyclesAfterFlight = await detailCount(cdp, 'Cycles')
    if (cyclesAfterFlight !== cyclesBeforeFlight) {
      throw new Error('Recording the flight changed its selected battery cycle count.')
    }
    for (const [kind, id, heading] of [
      ['pilots', setup.pilotId, setup.pilotName],
      ['models', setup.guideModelId, setup.guideModelName],
      ['airfields', setup.guideAirfieldId, setup.guideAirfieldName],
      ['batteries', setup.flightBatteryId, setup.flightBatteryName],
    ]) {
      await visit(cdp, detailPath(kind, id), signal)
      await waitHeading(heading)
      await waitForElementTextIncludes(cdp, '.related-list',
        kind === 'models' ? setup.pilotName : setup.guideModelName, signal,
        `${kind} flight history for the saved flight`)
    }

    await visit(cdp, `${FRONTEND_URL}/flights`, signal)
    await waitHeading('Flights')
    await click(cdp, '.page-heading button.button-primary')
    await waitForVisible(cdp, '#flight-pilot', 'optional-battery flight creation form', signal)
    await selectOption(cdp, '#flight-pilot', setup.pilotName, signal, { exact: true })
    await selectOption(cdp, '#flight-model', setup.guideModelName, signal)
    await selectOption(cdp, '#flight-airfield', setup.guideAirfieldName, signal, { exact: true })
    const emptyFlightSelection = await browserEvaluate(cdp, `(() => {
      const select = document.querySelector("#flight-batteries");
      return { enabled: Boolean(select && !select.disabled), selected: [...(select?.selectedOptions ?? [])]
        .map((option) => option.value) };
    })()`)
    if (!emptyFlightSelection.enabled || emptyFlightSelection.selected.length !== 0) {
      throw new Error('The optional-battery journey did not reach an enabled battery selector with no selection.')
    }
    const emptyTakeoff = new Date(Date.now() - 1_800_000)
    await setValue(cdp, '#flight-takeoff', new Date(emptyTakeoff.getTime()
      - emptyTakeoff.getTimezoneOffset() * 60_000).toISOString().slice(0, 16))
    await setValue(cdp, '#flight-duration', '120')
    setup.guideEmptyFlightEvent = `Guide flight without packs ${setup.pilotName.split(' ').at(-1)}`
    await setValue(cdp, '#flight-event', setup.guideEmptyFlightEvent)
    const emptyFlightRequestStart = apiEvents.length
    await clickText(cdp, 'Save flight', { selector: 'form.modal-body button[type="submit"]', exact: true })
    await waitForBrowser(cdp, 'document.querySelector(".modal-panel") === null',
      signal, 'The optional-battery flight form did not close after saving.')
    await waitForElementTextIncludes(cdp, '.data-table', setup.guideEmptyFlightEvent, signal,
      'saved optional-battery flight register row')
    await waitForBrowser(cdp, `(() => {
      const rows = [...document.querySelectorAll(".data-table tbody tr")]
        .filter((row) => row.innerText.includes(${JSON.stringify(setup.guideEmptyFlightEvent)}));
      return rows.length === 1 && rows[0].innerText.includes("0 packs");
    })()`, signal, 'The saved optional-battery flight row did not show 0 packs.')
    const emptyFlightCreate = apiEvents.slice(emptyFlightRequestStart).find((event) => event.type === 'response'
      && event.method === 'POST' && event.pathname === '/api/flights')
    if (emptyFlightCreate?.status !== 201) {
      throw new Error('The empty-battery flight submission did not complete with HTTP 201.')
    }
    await capture('pilot-flights-register-desktop', setup.guideEmptyFlightEvent)
    await clickRecordLink(cdp, setup.guideEmptyFlightEvent, signal)
    setup.guideEmptyFlightId = Number((await browserEvaluate(cdp, 'location.pathname')).split('/').at(-1))
    const detailResponseDeadline = Date.now() + STARTUP_TIMEOUT_MS
    let emptyFlightDetailResponse
    while (Date.now() < detailResponseDeadline) {
      checkAborted(signal)
      emptyFlightDetailResponse = apiEvents.findLast((event) => event.type === 'response'
        && event.method === 'GET' && event.pathname === `/api/flights/${setup.guideEmptyFlightId}`)
      if (emptyFlightDetailResponse?.flightSummary || emptyFlightDetailResponse?.flightSummaryUnavailable) break
      await delay(POLL_INTERVAL_MS, signal)
    }
    if (emptyFlightDetailResponse?.status !== 200 || !emptyFlightDetailResponse.flightSummary
      || emptyFlightDetailResponse.flightSummary.id !== setup.guideEmptyFlightId
      || JSON.stringify(emptyFlightDetailResponse.flightSummary.batteryIds) !== '[]') {
      throw new Error(`The empty-flight detail API response was not the expected HTTP 200 identity and empty array: ${
        JSON.stringify({ status: emptyFlightDetailResponse?.status ?? null,
          summary: emptyFlightDetailResponse?.flightSummary ?? null,
          summaryUnavailable: emptyFlightDetailResponse?.flightSummaryUnavailable ?? false })
      }.`)
    }
    const hasZeroBatteryDetail = () => browserEvaluate(cdp, `(() => [...document.querySelectorAll(".detail-cell")]
      .some((cell) => cell.querySelector("span")?.textContent.trim().toLowerCase() === "batteries"
        && cell.querySelector("strong")?.innerText.trim() === "0 packs"))()`)
    const detailUiDeadline = Date.now() + 15_000
    while (Date.now() < detailUiDeadline && !(await hasZeroBatteryDetail())) {
      checkAborted(signal)
      await delay(POLL_INTERVAL_MS, signal)
    }
    if (!(await hasZeroBatteryDetail())) {
      const renderedState = await browserEvaluate(cdp, `(() => ({
        path: location.pathname,
        heading: document.querySelector(".page-heading h1")?.innerText.trim() ?? null,
        detailGridPresent: Boolean(document.querySelector(".detail-grid")),
        detailFields: [...document.querySelectorAll(".detail-cell")].map((cell) => ({
          label: cell.querySelector("span")?.innerText.trim() ?? null,
          value: cell.querySelector("strong")?.innerText.trim() ?? null,
        })),
        pageError: document.querySelector('[role="alert"]')?.innerText.trim() ?? null,
        asyncState: document.querySelector(".async-state")?.innerText.trim() ?? null,
      }))()`)
      throw new Error(`The optional-battery flight detail did not show 0 packs after its API returned batteryIds []; ${
        JSON.stringify({ renderedState, pageErrors: issues })
      }`)
    }
    for (const [kind, id, heading] of [
      ['pilots', setup.pilotId, setup.pilotName],
      ['models', setup.guideModelId, setup.guideModelName],
      ['airfields', setup.guideAirfieldId, setup.guideAirfieldName],
    ]) {
      await visit(cdp, detailPath(kind, id), signal)
      await waitHeading(heading)
      await waitForElementTextIncludes(cdp, '.related-list', '0 battery packs', signal,
        `${kind} related-flight summary for the optional-battery flight`)
      if (kind === 'models') {
        await capture('pilot-model-record-desktop', setup.guideModelName)
      }
    }

    const flightRegisterStartSequence = browser.apiEventSequence
    await visit(cdp, `${FRONTEND_URL}/flights`, signal)
    await waitHeading('Flights')
    await waitForApiResponses(browser, flightRegisterStartSequence, ['/api/flights'], signal,
      'The flight register API requests did not settle before opening the cancel check.')
    const flightFormStartSequence = browser.apiEventSequence
    await clickWithBrowserInput(cdp, '.page-heading button.button-primary')
    await waitForVisible(cdp, '#flight-pilot', 'flight form cancel check', signal)
    await waitForBrowser(cdp, `(() => {
      const pilot = document.querySelector("#flight-pilot");
      const airfield = document.querySelector("#flight-airfield");
      const batteries = document.querySelector("#flight-batteries");
      const loading = [...document.querySelectorAll(".modal-body [role='status']")]
        .some((status) => status.innerText.includes("Loading selection options"));
      return Boolean(pilot && !pilot.disabled && airfield && !airfield.disabled
        && batteries && !batteries.disabled && !loading);
    })()`, signal, 'The flight form prerequisite loads did not settle.')
    const flightFormPrerequisitePaths = ['/api/pilots', '/api/airfields', '/api/batteries']
    await waitForApiResponses(browser, flightFormStartSequence, flightFormPrerequisitePaths, signal,
      'The flight form prerequisite API requests did not settle.')
    const focusAfterOpen = await readBrowserFocus(cdp)
    await clickWithBrowserInput(cdp, '#flight-pilot')
    const focusAtKeyboardStart = await readBrowserFocus(cdp)
    if (focusAtKeyboardStart?.id !== 'flight-pilot') {
      throw new Error(`Browser pointer input did not focus the first flight selector: ${JSON.stringify(focusAtKeyboardStart)}.`)
    }
    const tabFocusPath = []
    let focusOnCancel = focusAtKeyboardStart?.isCancel === true
    for (let tabCount = 0; tabCount < 80 && !focusOnCancel; tabCount++) {
      await pressBrowserKey(cdp, 'Tab', 9)
      const focus = await readBrowserFocus(cdp)
      tabFocusPath.push(focus)
      focusOnCancel = focus?.isCancel === true
    }
    if (!focusOnCancel) {
      throw new Error(`Actual browser Tab input did not reach the flight form Cancel control; observed ${JSON.stringify(tabFocusPath.slice(-8))}.`)
    }
    await waitForApiResponses(browser, flightFormStartSequence, flightFormPrerequisitePaths, signal,
      'The flight form API requests did not settle immediately before Cancel.')
    const focusImmediatelyBeforeCancel = await readBrowserFocus(cdp)
    if (!focusImmediatelyBeforeCancel?.isCancel) {
      throw new Error('The flight form Cancel control lost keyboard focus before activation.')
    }
    const requestStateImmediatelyBeforeCancel = {
      eventSequence: browser.apiEventSequence,
      inFlight: browser.getInFlightApiRequests(),
    }
    const rowsBeforeCancel = await browserEvaluate(cdp,
      'document.querySelectorAll(".data-table tbody tr").length')
    const flightCreatesBeforeCancel = apiEvents.filter((event) => event.type === 'request'
      && event.method === 'POST' && event.pathname === '/api/flights').length
    const actionStartSequence = browser.apiEventSequence
    const actionStartEventIndex = apiEvents.length
    await pressBrowserKey(cdp, 'Enter', 13)
    await waitForBrowser(cdp, 'document.querySelector(".modal-panel") === null',
      signal, 'Cancelling the flight form did not close it.')
    const focusAfterCancel = await readBrowserFocus(cdp)
    await waitForNoNewApiRequests(browser, actionStartSequence, signal,
      'API requests did not settle after keyboard cancellation.')
    await cdp.send('Page.bringToFront')
    await waitForBrowser(cdp, 'document.visibilityState === "visible"',
      signal, 'The Chrome page did not return to the foreground after keyboard cancellation.')
    const focusAfterForegroundRestore = await readBrowserFocus(cdp)
    const rowsAfterCancel = await browserEvaluate(cdp,
      'document.querySelectorAll(".data-table tbody tr").length')
    const flightCreatesAfterCancel = apiEvents.filter((event) => event.type === 'request'
      && event.method === 'POST' && event.pathname === '/api/flights').length
    const requestsBegunBeforeCancel = apiEvents.filter((event) => event.type === 'request'
      && event.sequence > flightRegisterStartSequence && event.sequence <= actionStartSequence)
      .map(({ sequence, method, pathname }) => ({ sequence, method, pathname }))
    const requestsStartedDuringCancel = apiEvents.slice(actionStartEventIndex)
      .filter((event) => event.type === 'request' && event.sequence > actionStartSequence)
      .map(({ sequence, method, pathname }) => ({ sequence, method, pathname }))
    const prerequisiteResponses = apiEvents.filter((event) => event.type === 'response'
      && event.startedAtSequence > flightFormStartSequence
      && flightFormPrerequisitePaths.includes(event.pathname))
      .map(({ sequence, startedAtSequence, method, pathname, status }) => ({
        sequence, startedAtSequence, method, pathname, status,
      }))
    const apiEventsAfterCancelAction = apiEvents.filter((event) => event.sequence > actionStartSequence)
      .map(({ sequence, type, method, pathname, status, startedAtSequence }) => ({
        sequence, type, method, pathname, ...(status === undefined ? {} : { status }),
        ...(startedAtSequence === undefined ? {} : { startedAtSequence }),
      }))
    const cancelEvidence = {
      viewport: await browserEvaluate(cdp, '({ width: innerWidth, height: innerHeight })'),
      inputSequence: [
        'Open Add Flight using CDP browser mouse input.',
        'Use CDP browser mouse input to focus the Pilot select without changing its value.',
        `Press Tab ${tabFocusPath.length} time(s) through the flight form until the visible Cancel button is focused.`,
        'Observe API event sequence and all in-flight API requests immediately before activation.',
        'Press Enter using CDP browser keyboard input.',
      ],
      focusAfterOpen,
      focusAtKeyboardStart,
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
    }
    if (captureDir) {
      await mkdir(captureDir, { recursive: true })
      await writeFile(path.join(captureDir, 'feature-t4-cancel-keyboard-desktop.json'),
        `${JSON.stringify(cancelEvidence, null, 2)}\n`, { flag: 'wx' })
    }
    if (requestsStartedDuringCancel.length) {
      throw new Error(`Keyboard Cancel caused API requests after action sequence ${actionStartSequence}: ${JSON.stringify({
        requestsStartedDuringCancel, requestStateImmediatelyBeforeCancel,
      })}.`)
    }
    if (rowsAfterCancel !== rowsBeforeCancel || flightCreatesAfterCancel !== flightCreatesBeforeCancel) {
      throw new Error('Keyboard Cancel changed the register or sent a flight-creation request.')
    }
    if (focusAfterCancel?.tagName !== 'BODY' || focusAfterCancel.documentSelection !== '') {
      throw new Error(`Keyboard Cancel changed the existing post-close focus behavior: ${JSON.stringify(focusAfterCancel)}.`)
    }
    if (focusAfterForegroundRestore?.tagName !== 'BODY'
      || focusAfterForegroundRestore.documentVisibility !== 'visible') {
      throw new Error(`Restoring the Chrome target foreground changed DOM focus or failed to restore page visibility: ${JSON.stringify(focusAfterForegroundRestore)}.`)
    }
    await waitForElementTextIncludes(cdp, '.data-table', setup.guideEmptyFlightEvent, signal,
      'unchanged optional-battery flight after cancelling another form')
  })

  await scenario('PILOT', 'shared model selection and flight for associated pilot', async () => {
    await signIn(cdp, FRONTEND_URL, setup.pilot, signal)
    await visit(cdp, `${FRONTEND_URL}/batteries`, signal)
    await waitHeading('Batteries')
    await click(cdp, '.page-heading button.button-primary')
    await waitForVisible(cdp, '#battery-pilot', 'shared pilot battery selector', signal)
    await selectOption(cdp, '#battery-pilot', setup.sharedPilotName, signal, { exact: true })
    setup.sharedBatteryName = `Guide Shared Battery ${setup.pilotName.split(' ').at(-1)}`
    await setValue(cdp, '#battery-name', setup.sharedBatteryName)
    await setValue(cdp, '#battery-cells', '3')
    await setValue(cdp, '#battery-capacity', '2000')
    await setValue(cdp, '#battery-c-rating', '40')
    await setValue(cdp, '#battery-date', '2026-01-02')
    await clickText(cdp, 'Save battery', { selector: 'form.modal-body button[type="submit"]', exact: true })
    await waitForElementTextIncludes(cdp, '.data-table', setup.sharedBatteryName, signal, 'active battery owned by shared pilot')

    await visit(cdp, `${FRONTEND_URL}/flights`, signal)
    await waitHeading('Flights')
    await click(cdp, '.page-heading button.button-primary')
    await waitForVisible(cdp, '#flight-pilot', 'shared-pilot flight selector', signal)
    await selectOption(cdp, '#flight-pilot', setup.sharedPilotName, signal, { exact: true })
    await waitForBrowser(cdp, `(() => {
      const pilot = document.querySelector("#flight-pilot");
      const model = document.querySelector("#flight-model");
      const selectedPilot = pilot?.selectedOptions?.[0]?.textContent?.trim();
      return selectedPilot === ${JSON.stringify(setup.sharedPilotName)}
        && Boolean(model && !model.disabled)
        && [...model.options].filter((option) => !option.disabled
          && option.textContent.includes(${JSON.stringify(setup.guideModelName)})).length === 1;
    })()`, signal, 'The completed pilot-filtered model response did not produce one visible shared-model option.')
    const selectorState = await browserEvaluate(cdp, `(() => {
      const select = document.querySelector("#flight-model");
      return { enabled: Boolean(select && !select.disabled),
        options: [...(select?.options ?? [])].map((option) => ({
          text: option.text.trim(), value: option.value, disabled: option.disabled,
        })), selectedPilot: document.querySelector("#flight-pilot")?.selectedOptions?.[0]?.textContent?.trim(),
        selectedPilotValue: document.querySelector("#flight-pilot")?.value };
    })()`)
    if (selectorState.selectedPilot !== setup.sharedPilotName
      || !apiEvents.some((event) => event.type === 'response' && event.method === 'GET'
        && event.pathname === '/api/models' && event.pilotId === selectorState.selectedPilotValue
        && event.status === 200)) {
      throw new Error('The model selector was not populated by a successful GET filtered for the visible selected pilot.')
    }
    const responseDeadline = Date.now() + 15_000
    let filteredModelResponse
    while (Date.now() < responseDeadline) {
      checkAborted(signal)
      filteredModelResponse = apiEvents.findLast((event) => event.type === 'response'
        && event.method === 'GET' && event.pathname === '/api/models'
        && event.pilotId === selectorState.selectedPilotValue && event.status === 200)
      if (filteredModelResponse?.modelSummary || filteredModelResponse?.modelSummaryUnavailable) break
      await delay(100, signal)
    }
    if (!filteredModelResponse?.modelSummary?.some((model) => model.name === setup.guideModelName
      && model.pilotNames.includes(setup.sharedPilotName))) {
      const observedNames = filteredModelResponse?.modelSummary?.map((model) => model.name).join(', ')
        ?? 'response body unavailable'
      throw new Error(`The filtered response did not contain the shared model associated with the selected pilot; observed: ${observedNames}.`)
    }
    const expectedModel = resolveUniqueOption(selectorState, setup.guideModelName)
    if (expectedModel === null) throw new Error('The shared model selector was not enabled after loading.')
    await selectOption(cdp, '#flight-model', setup.guideModelName, signal)
    await selectOption(cdp, '#flight-airfield', setup.guideAirfieldName, signal, { exact: true })
    await selectOption(cdp, '#flight-batteries', setup.sharedBatteryName, signal, { multiple: true })
    const takeoff = new Date(Date.now() - 3_600_000)
    await setValue(cdp, '#flight-takeoff', new Date(takeoff.getTime() - takeoff.getTimezoneOffset() * 60_000)
      .toISOString().slice(0, 16))
    await setValue(cdp, '#flight-duration', '120')
    setup.sharedFlightEvent = `Guide shared flight ${setup.sharedPilotName.split(' ').at(-1)}`
    await setValue(cdp, '#flight-event', setup.sharedFlightEvent)
    await clickText(cdp, 'Save flight', { selector: 'form.modal-body button[type="submit"]', exact: true })
    await waitForElementTextIncludes(cdp, '.data-table', setup.sharedFlightEvent, signal, 'flight using shared model')
    await clickRecordLink(cdp, setup.sharedFlightEvent, signal)
    await waitForElementTextIncludes(cdp, '.detail-grid', setup.sharedPilotName, signal, 'actual pilot for shared-model flight')
    await waitForElementTextIncludes(cdp, '.detail-grid', setup.guideModelName, signal, 'associated shared model for flight')
  })

  await scenario('PILOT', 'battery charge and retirement', async () => {
    await visit(cdp, `${FRONTEND_URL}/batteries`, signal)
    await waitHeading('Batteries')
    await click(cdp, '.page-heading button.button-primary')
    await waitForVisible(cdp, '#battery-pilot', 'battery creation form', signal)
    await selectOption(cdp, '#battery-pilot', setup.pilotName, signal)
    setup.guideBatteryName = `Guide Battery ${setup.pilotName.split(' ').at(-1)}`
    await setValue(cdp, '#battery-name', setup.guideBatteryName)
    await setValue(cdp, '#battery-cells', '3')
    await setValue(cdp, '#battery-capacity', '1800')
    await setValue(cdp, '#battery-c-rating', '35')
    await setValue(cdp, '#battery-date', '2026-02-01')
    await clickText(cdp, 'Save battery', { selector: 'form.modal-body button[type="submit"]', exact: true })
    await waitForElementTextIncludes(cdp, '.data-table', setup.guideBatteryName, signal, 'created battery row')
    await visit(cdp, `${FRONTEND_URL}/batteries`, signal)
    await clickRecordLink(cdp, setup.guideBatteryName, signal)
    const batteryPath = await browserEvaluate(cdp, 'location.pathname')
    setup.guideBatteryId = Number(batteryPath.split('/').at(-1))
    await waitHeading(setup.guideBatteryName)
    const cyclesBeforeCharge = await detailCount(cdp, 'Cycles')
    await assertDisplayedBatteryCycleSubtitle(cdp, setup.guideBatteryId, cyclesBeforeCharge)
    await clickText(cdp, 'Record charge')
    await waitForVisible(cdp, '#charge-capacity', 'battery charge form', signal)
    for (const cell of [1, 2, 3]) {
      await waitForVisible(cdp, `#cell-resistance-${cell}`, `cell ${cell} resistance input`, signal)
    }
    const chargePostCountBeforeCancel = apiEvents.filter((event) => event.type === 'request'
      && event.method === 'POST' && event.pathname === `/api/batteries/${setup.guideBatteryId}/charges`).length
    const requestsBeforeCancel = apiEvents.filter((event) => event.type === 'request')
    const requestSequenceBeforeCancel = requestsBeforeCancel.at(-1)?.sequence ?? 0
    const historyRowsBeforeCancel = await browserEvaluate(cdp, 'document.querySelectorAll(".charge-row").length')
    await clickText(cdp, 'Cancel', { selector: '.charge-panel button.button-secondary' })
    await waitForBrowser(cdp, '!document.querySelector(".charge-panel")', signal,
      'Cancelling charge entry did not close the form.')
    await waitForBrowser(cdp, 'document.activeElement?.innerText.trim() === "Record charge"', signal,
      'Cancelling charge entry did not restore focus to Record charge.')
    await waitForNoNewApiRequests(browser, requestSequenceBeforeCancel, signal,
      'API requests did not settle after cancelling charge entry.')
    const focusAfterChargeCancel = await readBrowserFocus(cdp)
    const chargePostCountAfterCancel = apiEvents.filter((event) => event.type === 'request'
      && event.method === 'POST' && event.pathname === `/api/batteries/${setup.guideBatteryId}/charges`).length
    const historyRowsAfterCancel = await browserEvaluate(cdp, 'document.querySelectorAll(".charge-row").length')
    if (chargePostCountAfterCancel !== chargePostCountBeforeCancel
      || historyRowsAfterCancel !== historyRowsBeforeCancel) {
      throw new Error('Cancelling charge entry sent a charge request or changed charge history.')
    }
    if (focusAfterChargeCancel?.text !== 'Record charge') {
      throw new Error(`Cancelling charge entry did not restore focus to Record charge: ${JSON.stringify(focusAfterChargeCancel)}.`)
    }
    await clickText(cdp, 'Record charge')
    await waitForVisible(cdp, '#charge-capacity', 'battery charge form after cancellation', signal)
    await setValue(cdp, '#charge-capacity', '1250')
    for (const cell of [1, 2, 3]) {
      await waitForVisible(cdp, `#cell-voltage-${cell}`, `cell ${cell} pre-charge voltage input`, signal)
      await setValue(cdp, `#cell-voltage-${cell}`, `${3.7 + cell / 100}`)
      await waitForVisible(cdp, `#cell-resistance-${cell}`, `cell ${cell} resistance input`, signal)
      await setValue(cdp, `#cell-resistance-${cell}`, ['8.25', '9.5', '10.75'][cell - 1])
    }
    const persistedCyclesBeforeCharge = await persistedBatteryCycles(cdp, setup.guideBatteryId)
    if (cyclesBeforeCharge !== persistedCyclesBeforeCharge) {
      throw new Error(`Before charging battery ${setup.guideBatteryId}, rendered cycles ${cyclesBeforeCharge} differed from authenticated persisted cycles ${persistedCyclesBeforeCharge}.`)
    }
    const batteryDetailObserver = observeBatteryDetailRequests(cdp, setup.guideBatteryId)
    let cyclesAfterCharge
    try {
      await clickText(cdp, 'Save charge')
      await waitForBrowser(cdp, '!document.querySelector(".charge-panel")', signal,
        'Saving the charge did not close the form.')
      await waitForBrowser(cdp, 'document.activeElement?.innerText.trim() === "Record charge"', signal,
        'Saving the charge did not restore focus to Record charge.')
      const focusAfterChargeSave = await readBrowserFocus(cdp)
      if (focusAfterChargeSave?.text !== 'Record charge') {
        throw new Error(`Saving the charge did not restore focus to Record charge: ${JSON.stringify(focusAfterChargeSave)}.`)
      }
      await waitForBrowser(cdp, 'Boolean(document.querySelector(".charge-row"))',
        signal, 'The successful charge did not appear in the battery charge history.')
      const uiBatteryResponse = await batteryDetailObserver.nextCompleted(signal)
      const persistedCyclesAfterCharge = await persistedBatteryCycles(cdp, setup.guideBatteryId)
      cyclesAfterCharge = await waitForDisplayedInteger(cdp, 'Cycles', uiBatteryResponse.cycles, signal,
        `For battery ${setup.guideBatteryId}, the rendered cycle count did not settle to the completed UI GET (HTTP ${uiBatteryResponse.status}); the authenticated persisted read returned ${persistedCyclesAfterCharge}`)
      await assertDisplayedBatteryCycleSubtitle(cdp, setup.guideBatteryId, cyclesAfterCharge)
      if (uiBatteryResponse.cycles !== persistedCyclesAfterCharge) {
        throw new Error(`For battery ${setup.guideBatteryId}, the completed UI GET returned cycles ${uiBatteryResponse.cycles} but the authenticated persisted read returned ${persistedCyclesAfterCharge}.`)
      }
      if (cyclesAfterCharge !== cyclesBeforeCharge + 1) {
        throw new Error(`One successful charge did not increment displayed cycles for battery ${setup.guideBatteryId} exactly once (${cyclesBeforeCharge} to ${cyclesAfterCharge}; completed UI GET ${uiBatteryResponse.status} returned ${uiBatteryResponse.cycles}; authenticated persisted read ${persistedCyclesAfterCharge}).`)
      }
      await visit(cdp, detailPath('batteries', setup.guideBatteryId), signal)
      const reloadedUiResponse = await batteryDetailObserver.nextCompleted(signal)
      const persistedCyclesAfterReload = await persistedBatteryCycles(cdp, setup.guideBatteryId)
      const reloadedDisplayedCycles = await waitForDisplayedInteger(cdp, 'Cycles', reloadedUiResponse.cycles, signal,
        'The reloaded battery display did not settle to the completed UI detail response.')
      await assertDisplayedBatteryCycleSubtitle(cdp, setup.guideBatteryId, reloadedDisplayedCycles)
      if (reloadedUiResponse.cycles !== persistedCyclesAfterReload
        || reloadedDisplayedCycles !== cyclesAfterCharge) {
        throw new Error(`For battery ${setup.guideBatteryId}, the completed reloaded UI GET returned cycles ${reloadedUiResponse.cycles}, authenticated persisted read returned ${persistedCyclesAfterReload}, and rendered cycles did not retain ${cyclesAfterCharge}.`)
      }
      await waitHeading(setup.guideBatteryName)
      await waitForBrowser(cdp, 'Boolean(document.querySelector(".charge-row"))',
        signal, 'The saved charge did not persist after reloading the battery record.')
      const chargeRows = await browserEvaluate(cdp, `document.querySelectorAll(".charge-row").length`)
      const expectedChargeShown = await browserEvaluate(cdp, `(() => {
        const rows = [...document.querySelectorAll(".charge-row")];
        return rows.length === 1 && rows[0].innerText.includes("1250 mAh added")
          && ["C1 3.710V · 8.25 mΩ", "C2 3.720V · 9.5 mΩ",
            "C3 3.730V · 10.75 mΩ"].every((value) => rows[0].innerText.includes(value));
      })()`)
      if (chargeRows !== 1 || !expectedChargeShown) {
        throw new Error('The newly created synthetic battery did not show exactly its expected saved charge entry and cell voltages.')
      }
    } finally {
      batteryDetailObserver.stop()
    }
    for (const cell of [1, 2, 3]) {
      await assertBodyIncludes(cdp, `C${cell} ${(3.7 + cell / 100).toFixed(3)}V`, `saved cell ${cell} voltage`)
      await assertBodyIncludes(cdp, `${['8.25', '9.5', '10.75'][cell - 1]} mΩ`,
        `saved cell ${cell} resistance`)
    }
    await clickAndAcceptDialog(cdp, 'Retire')
    await waitForElementTextIncludes(cdp, '.detail-heading .status-chip', 'Retired', signal, 'retired battery state')
    await assertTextAbsent(cdp, 'Record charge', 'retired battery charge control')
    await visit(cdp, `${FRONTEND_URL}/batteries`, signal)
    await waitHeading('Batteries')
    await waitForElementTextIncludes(cdp, '.data-table', setup.guideBatteryName, signal, 'retired battery register row')
    await waitForElementTextIncludes(cdp, '.data-table', 'Retired', signal, 'retired status in battery register')
    await capture('pilot-batteries-register-desktop', setup.guideBatteryName)
    await clickRecordLink(cdp, setup.guideBatteryName, signal)
    await waitHeading(setup.guideBatteryName)
    await assertTextAbsent(cdp, 'Record charge', 'retired battery charge control')
    await capture('pilot-battery-record-desktop', setup.guideBatteryName)
    await visit(cdp, `${FRONTEND_URL}/flights`, signal)
    await waitHeading('Flights')
    await click(cdp, '.page-heading button.button-primary')
    await waitForVisible(cdp, '#flight-pilot', 'flight selector for retired-battery check', signal)
    await selectOption(cdp, '#flight-pilot', setup.pilotName, signal)
    await waitForBrowser(cdp, `(() => [...(document.querySelector("#flight-batteries")?.options ?? [])]
      .some((option) => option.textContent.includes(${JSON.stringify(setup.flightBatteryName)})))()`,
    signal, 'Active battery options did not load for the retired-battery check.')
    const retiredChoicePresent = await browserEvaluate(cdp, `(() => {
      const select = document.querySelector("#flight-batteries");
      return [...(select?.options ?? [])].some((option) => option.textContent.includes(${JSON.stringify(setup.guideBatteryName)}));
    })()`)
    if (retiredChoicePresent) throw new Error('The retired battery remained in active flight choices.')
  })

  await scenario('PILOT', 'maintenance and comments', async () => {
    await visit(cdp, detailPath('models', setup.guideModelId), signal)
    await waitHeading(setup.guideModelName)
    await clickText(cdp, 'Add entry')
    await waitForVisible(cdp, '#maintenance-date', 'maintenance entry form', signal)
    setup.maintenanceNote = `Synthetic maintenance note ${setup.pilotName.split(' ').at(-1)}`
    await setValue(cdp, '#maintenance-date', '2026-03-01')
    await clickText(cdp, 'Record maintenance')
    await waitForElementTextIncludes(cdp, '.maintenance-list', 'Service record', signal, 'saved maintenance entry')
    await waitForVisible(cdp, '#comment-text', 'model comment form', signal)
    setup.pilotComment = `Synthetic model comment ${setup.pilotName.split(' ').at(-1)}`
    await setValue(cdp, '#comment-text', setup.pilotComment)
    await clickText(cdp, 'Add comment')
    await waitForElementTextIncludes(cdp, '.activity-list', setup.pilotComment, signal, 'saved model comment')
    await visit(cdp, detailPath('models', setup.guideModelId), signal)
    await waitForElementTextIncludes(cdp, '.activity-list', setup.pilotComment, signal, 'model comment after reload')
    const commentControls = await browserEvaluate(cdp, `(() => {
      const item = [...document.querySelectorAll(".activity-item")]
        .find((element) => element.innerText.includes(${JSON.stringify(setup.pilotComment)}));
      return Boolean(item?.querySelector("button, a[aria-label*=edit i], a[aria-label*=delete i]"));
    })()`)
    if (commentControls) throw new Error('The append-only model comment exposed an edit or delete control.')
    await clickText(cdp, 'Notes & audit')
    await waitForVisible(cdp, '.entry-comment input', 'maintenance entry note field', signal)
    await setValue(cdp, '.entry-comment input', setup.maintenanceNote)
    await clickText(cdp, 'Add', { selector: '.entry-comment button', exact: true })
    await waitForElementTextIncludes(cdp, '.history-details', setup.maintenanceNote, signal, 'saved maintenance-entry note')
    await capture('pilot-maintenance-record-desktop', setup.guideModelName)
  })

  await scenario('PILOT', 'browse all resource details', async () => {
    for (const [kind, id, heading, histories] of [
      ['pilots', setup.pilotId, setup.pilotName, ['flights']],
      ['models', setup.guideModelId, setup.guideModelName, ['flights', 'maintenance']],
      ['airfields', setup.airfieldId, setup.airfieldName, ['flights']],
      ['airfields', setup.guideAirfieldId, setup.guideAirfieldName, ['flights']],
      ['flights', setup.guideFlightId, setup.guideFlightEvent, []],
      ['batteries', setup.flightBatteryId, setup.flightBatteryName, ['flights']],
      ['batteries', setup.guideBatteryId, setup.guideBatteryName, ['flights', 'charges']],
    ]) {
      await visit(cdp, detailPath(kind, id), signal)
      await waitForElementTextIncludes(cdp, '.workspace-content h1',
        kind === 'flights' ? 'Flight' : heading, signal, `${kind} detail`)
      if (kind === 'flights') await assertBodyIncludes(cdp, heading, 'saved flight event on its detail record')
      await assertDetailHistory(histories)
      await assertVisible(cdp, '.detail-grid', `${kind} detail values`)
    }
    for (const [kind, identity] of [
      ['pilots', setup.pilotName], ['models', setup.guideModelName],
      ['airfields', setup.guideAirfieldName], ['flights', setup.guideFlightEvent],
      ['batteries', setup.guideBatteryName],
    ]) {
      await visit(cdp, `${FRONTEND_URL}/${kind}`, signal)
      await waitHeading(({ pilots: 'Pilots', models: 'Models', airfields: 'Airfields', flights: 'Flights', batteries: 'Batteries' })[kind])
      await waitForElementTextIncludes(cdp, '.data-table', identity, signal, `${kind} register data`)
      if (kind === 'airfields') {
        await assertAbsent(cdp, '.page-heading button.button-primary', 'PILOT shared-airfield create control')
      }
    }
  })

  await scenario('ADMIN', 'UI-only shared model end-to-end workflow', async () => {
    const suffix = randomBytes(5).toString('hex')
    const pilotAName = `UI Pilot A ${suffix}`
    const pilotBName = `UI Pilot B ${suffix}`
    let airfieldName
    const modelName = `UI Shared Model ${suffix}`
    const batteryName = `UI Pilot B Battery ${suffix}`
    const flightEvent = `UI Pilot B Flight ${suffix}`

    await signIn(cdp, FRONTEND_URL, setup.admin, signal)
    const pilotListStart = apiEvents.length
    await visit(cdp, `${FRONTEND_URL}/pilots`, signal)
    await waitHeading('Pilots')
    await waitForApiReads(pilotListStart, [{ pathname: '/api/pilots' }], 'Pilot register')
    const createPilotInUi = async (name) => {
      await click(cdp, '.page-heading button.button-primary')
      await waitForVisible(cdp, '#pilot-name', 'pilot creation form', signal)
      await setValue(cdp, '#pilot-name', name)
      await setValue(cdp, '#pilot-description', 'Synthetic pilot created through the browser UI.')
      await setValue(cdp, '#pilot-registration', `UI-${suffix}-${name.endsWith('A ' + suffix) ? 'A' : 'B'}`)
      await clickText(cdp, 'Save pilot', { selector: 'form.modal-body button[type="submit"]', exact: true })
      await waitForElementTextIncludes(cdp, '.data-table', name, signal, 'UI-created pilot row')
    }
    await createPilotInUi(pilotAName)
    await createPilotInUi(pilotBName)

    const usersStart = apiEvents.length
    await visit(cdp, `${FRONTEND_URL}/users`, signal)
    await waitHeading('Users & access')
    await waitForApiReads(usersStart, [
      { pathname: '/api/users' },
      { pathname: '/api/pilots' },
    ], 'User manager assignment view')
    const managerSelector = `select[aria-label="Select manager for ${pilotBName}"]`
    await waitForVisible(cdp, managerSelector, 'Pilot B manager selector', signal)
    await selectOption(cdp, managerSelector, setup.pilot.username, signal, { exact: true })
    await click(cdp, `button[aria-label="Assign manager to ${pilotBName}"]`)
    await waitForBrowser(cdp, `(() => {
      const row = [...document.querySelectorAll(".assignment-row")]
        .find((element) => element.innerText.includes(${JSON.stringify(pilotBName)}));
      return Boolean(row?.innerText.includes(${JSON.stringify(setup.pilot.username)}));
    })()`, signal, 'The synthetic PILOT account was not assigned to UI-created Pilot B.')

    const airfieldsStart = apiEvents.length
    await visit(cdp, `${FRONTEND_URL}/airfields`, signal)
    await waitHeading('Airfields')
    await waitForApiReads(airfieldsStart, [{ pathname: '/api/airfields' }], 'Airfield register')
    const visibleAirfields = await browserEvaluate(cdp, `(() => [...document.querySelectorAll(".data-table tbody tr")]
      .map((row) => row.querySelector("td:first-child a")?.innerText.trim()).filter(Boolean))()`)
    const existingAirfield = visibleAirfields.find((name) => name === setup.guideAirfieldName)
      ?? visibleAirfields[0]
    if (existingAirfield) {
      airfieldName = existingAirfield
    } else {
      airfieldName = `UI Airfield ${suffix}`
      await click(cdp, '.page-heading button.button-primary')
      await waitForVisible(cdp, '#airfield-name', 'UI airfield creation form', signal)
      await setValue(cdp, '#airfield-name', airfieldName)
      await setValue(cdp, '#airfield-latitude', '43.125')
      await setValue(cdp, '#airfield-longitude', '-71.75')
      await clickText(cdp, 'Save airfield', { selector: 'form.modal-body button[type="submit"]', exact: true })
      await waitForElementTextIncludes(cdp, '.data-table', airfieldName, signal, 'UI-created airfield row')
    }

    const modelListStart = apiEvents.length
    await visit(cdp, `${FRONTEND_URL}/models`, signal)
    await waitHeading('Models')
    await waitForApiReads(modelListStart, [
      { pathname: '/api/models' },
      { pathname: '/api/pilots' },
    ], 'Model register and pilot references')
    await click(cdp, '.page-heading button.button-primary')
    await waitForVisible(cdp, '#model-pilot', 'UI model initial pilot selector', signal)
    await selectOption(cdp, '#model-pilot', pilotAName, signal, { exact: true })
    await setValue(cdp, '#model-name', modelName)
    await selectOption(cdp, '#model-type', 'Plane', signal, { exact: true })
    await clickText(cdp, 'Save model', { selector: 'form.modal-body button[type="submit"]', exact: true })
    await waitForElementTextIncludes(cdp, '.data-table', modelName, signal, 'UI-created model row')
    const modelReadsStart = apiEvents.length
    await clickRecordLink(cdp, modelName, signal)
    await waitHeading(modelName)
    const modelPath = await browserEvaluate(cdp, 'location.pathname')
    const modelMatch = modelPath.match(/^\/models\/(\d+)$/)
    if (!modelMatch) throw new Error('The visible model link did not open its model detail.')
    const modelId = modelMatch[1]
    await waitForApiReads(modelReadsStart, [
      { pathname: `/api/models/${modelId}` },
      { pathname: '/api/flights', modelId },
      { pathname: `/api/models/${modelId}/maintenance` },
      { pathname: `/api/models/${modelId}/comments` },
      { pathname: `/api/models/${modelId}/audit` },
    ], 'Model detail')
    await assertVisible(cdp, 'button[aria-label="Edit pilot associations"]', 'admin association editor')
    await clickText(cdp, 'Edit pilot associations')
    await waitForVisible(cdp, '.association-options', 'UI model association editor', signal)
    await clickText(cdp, pilotBName, { selector: 'label.association-option', exact: true })
    await clickText(cdp, 'Save associations', { selector: '.modal-body button.button-primary', exact: true })
    await waitForElementTextIncludes(cdp, '.detail-grid', pilotAName, signal, 'initial model pilot')
    await waitForElementTextIncludes(cdp, '.detail-grid', pilotBName, signal, 'added shared pilot')

    await clickText(cdp, 'Edit pilot associations')
    await waitForVisible(cdp, '.association-options', 'association editor for staged-removal cancel', signal)
    const readStagedPilotMembership = async () => browserEvaluate(cdp, `(() => {
      const membership = {};
      for (const name of [${JSON.stringify(pilotAName)}, ${JSON.stringify(pilotBName)}]) {
        const label = [...document.querySelectorAll("label.association-option")]
          .find((option) => option.innerText.trim() === name);
        membership[name] = label?.querySelector("input[type=checkbox]")?.checked ?? null;
      }
      return membership;
    })()`)
    const initialMembership = await readStagedPilotMembership()
    if (initialMembership[pilotAName] !== true || initialMembership[pilotBName] !== true) {
      throw new Error('Pilot A and Pilot B were not both checked in the initial association editor state.')
    }
    await clickText(cdp, pilotAName, { selector: 'label.association-option', exact: true })
    await clickText(cdp, pilotBName, { selector: 'label.association-option', exact: true })
    const allUnchecked = await readStagedPilotMembership()
    const saveDisabledWithEmptyDraft = await browserEvaluate(cdp,
      'document.querySelector(".modal-body button.button-primary")?.disabled ?? null')
    if (allUnchecked[pilotAName] !== false || allUnchecked[pilotBName] !== false
      || saveDisabledWithEmptyDraft !== true) {
      throw new Error('Removing both checked pilots did not change the application draft to its disabled empty state.')
    }
    await clickText(cdp, pilotAName, { selector: 'label.association-option', exact: true })
    const associationPath = `/api/models/${modelId}/pilots`
    const mutationsBeforeCancel = apiEvents.filter((event) => event.type === 'request'
      && ['POST', 'DELETE'].includes(event.method)
      && (event.pathname === associationPath || event.pathname.startsWith(`${associationPath}/`))).length
    const stagedRemoval = await browserEvaluate(cdp, `(() => {
      const label = [...document.querySelectorAll("label.association-option")]
        .find((option) => option.innerText.trim() === ${JSON.stringify(pilotBName)});
      return label?.querySelector("input[type=checkbox]")?.checked === false;
    })()`)
    const stagedMembership = await readStagedPilotMembership()
    const saveEnabledWithRemovalDraft = await browserEvaluate(cdp,
      'document.querySelector(".modal-body button.button-primary")?.disabled === false')
    if (!stagedRemoval || stagedMembership[pilotAName] !== true || stagedMembership[pilotBName] !== false
      || !saveEnabledWithRemovalDraft) {
      throw new Error('The application did not show the intended Pilot B removal draft before cancellation.')
    }
    await clickText(cdp, 'Cancel', { selector: '.modal-body button.button-secondary', exact: true })
    await waitForBrowser(cdp, '!document.querySelector(\'[role="dialog"]\')', signal,
      'The cancelled pilot-removal editor did not close.')
    const focusText = await browserEvaluate(cdp, 'document.activeElement?.innerText.trim() ?? ""')
    if (focusText !== 'Edit pilot associations') {
      throw new Error('Cancelling staged removal did not restore focus to the association editor trigger.')
    }
    const mutationsAfterCancel = apiEvents.filter((event) => event.type === 'request'
      && ['POST', 'DELETE'].includes(event.method)
      && (event.pathname === associationPath || event.pathname.startsWith(`${associationPath}/`))).length
    if (mutationsAfterCancel !== mutationsBeforeCancel) {
      throw new Error('Cancelling staged pilot removal sent an association request.')
    }
    const membershipAfterCancel = await browserEvaluate(cdp, `(() => {
      const details = document.querySelector(".detail-grid")?.innerText ?? "";
      return {
        pilotA: details.includes(${JSON.stringify(pilotAName)}),
        pilotB: details.includes(${JSON.stringify(pilotBName)}),
      };
    })()`)
    if (!membershipAfterCancel.pilotA || !membershipAfterCancel.pilotB) {
      throw new Error('Cancelling the application-owned removal draft changed persisted model memberships.')
    }
    await waitForElementTextIncludes(cdp, '.detail-grid', pilotBName, signal, 'retained association after cancel')

    let sharedModelPath
    const pilotDetailPaths = []
    for (const pilotName of [pilotAName, pilotBName]) {
      await visit(cdp, `${FRONTEND_URL}/pilots`, signal)
      await waitHeading('Pilots')
      const pilotReadsStart = apiEvents.length
      await clickRecordLink(cdp, pilotName, signal)
      await waitHeading(pilotName)
      await waitForElementTextIncludes(cdp, '.related-list', modelName, signal, `shared model on ${pilotName} detail`)
      const pilotPath = await browserEvaluate(cdp, 'location.pathname')
      const pilotMatch = pilotPath.match(/^\/pilots\/(\d+)$/)
      if (!pilotMatch) throw new Error(`The visible pilot link did not open ${pilotName} detail.`)
      const pilotId = pilotMatch[1]
      pilotDetailPaths.push({ name: pilotName, pilotId })
      await waitForApiReads(pilotReadsStart, [
        { pathname: `/api/pilots/${pilotId}` },
        { pathname: '/api/flights', pilotId },
        { pathname: '/api/models', pilotId },
        { pathname: `/api/pilots/${pilotId}/comments` },
        { pathname: `/api/pilots/${pilotId}/audit` },
      ], `${pilotName} detail`)
      const visibleModelPaths = await browserEvaluate(cdp, `(() => [...document.querySelectorAll(".related-list .related-row")]
        .filter((link) => link.innerText.includes(${JSON.stringify(modelName)}))
        .map((link) => new URL(link.href, location.origin).pathname))()`)
      const expectedPath = new URL(detailPath('models', modelId)).pathname
      if (visibleModelPaths.length !== 1 || visibleModelPaths[0] !== expectedPath) {
        throw new Error(`${pilotName} did not expose one visible link to the same shared model.`)
      }
      if (sharedModelPath && visibleModelPaths[0] !== sharedModelPath) {
        throw new Error('Pilot A and Pilot B linked to different model records.')
      }
      sharedModelPath = visibleModelPaths[0]
      await clickText(cdp, modelName, { selector: '.related-list .related-row', exact: false })
      await waitHeading(modelName)
      await waitForElementTextIncludes(cdp, '.detail-grid', pilotAName, signal, 'Pilot A on shared model detail')
      await waitForElementTextIncludes(cdp, '.detail-grid', pilotBName, signal, 'Pilot B on shared model detail')
    }

    await signIn(cdp, FRONTEND_URL, setup.pilot, signal)
    const batteryPageStart = apiEvents.length
    await visit(cdp, `${FRONTEND_URL}/batteries`, signal)
    await waitHeading('Batteries')
    await waitForApiReads(batteryPageStart, [
      { pathname: '/api/pilots' },
      { pathname: '/api/batteries' },
    ], 'Pilot B battery register')
    await click(cdp, '.page-heading button.button-primary')
    await waitForVisible(cdp, '#battery-pilot', 'Pilot B battery pilot selector', signal)
    await selectOption(cdp, '#battery-pilot', pilotBName, signal, { exact: true })
    await setValue(cdp, '#battery-name', batteryName)
    await setValue(cdp, '#battery-cells', '3')
    await setValue(cdp, '#battery-capacity', '2100')
    await setValue(cdp, '#battery-c-rating', '40')
    await setValue(cdp, '#battery-date', '2026-02-01')
    await clickText(cdp, 'Save battery', { selector: 'form.modal-body button[type="submit"]', exact: true })
    await waitForElementTextIncludes(cdp, '.data-table', batteryName, signal, 'UI-created Pilot B battery')

    const flightPageStart = apiEvents.length
    await visit(cdp, `${FRONTEND_URL}/flights`, signal)
    await waitHeading('Flights')
    await click(cdp, '.page-heading button.button-primary')
    await waitForVisible(cdp, '#flight-pilot', 'Pilot B flight pilot selector', signal)
    await selectOption(cdp, '#flight-pilot', pilotBName, signal, { exact: true })
    const selectedPilotId = await browserEvaluate(cdp, 'document.querySelector("#flight-pilot")?.value ?? ""')
    await waitForApiReads(flightPageStart, [
      { pathname: '/api/pilots' },
      { pathname: '/api/airfields' },
      { pathname: '/api/batteries' },
      { pathname: '/api/models', pilotId: selectedPilotId },
    ], 'Pilot B flight selector')
    const batteryResponseDeadline = Date.now() + 15_000
    let batteryResponse
    while (Date.now() < batteryResponseDeadline) {
      batteryResponse = apiEvents.findLast((event) => event.type === 'response'
        && event.method === 'GET' && event.pathname === '/api/batteries' && event.status === 200
        && (event.batterySummary || event.batterySummaryUnavailable))
      if (batteryResponse) break
      await delay(100, signal)
    }
    if (!batteryResponse?.batterySummary?.some((battery) => battery.name === batteryName
      && String(battery.pilotId) === String(selectedPilotId) && battery.status === 'ACTIVE')) {
      const observed = batteryResponse?.batterySummary?.map((battery) =>
        `${battery.name} (${battery.pilotId}, ${battery.status})`).join(', ') ?? 'response body unavailable'
      throw new Error(`Pilot B battery read did not contain the UI-created active battery; observed: ${observed}.`)
    }
    const filterDeadline = Date.now() + 15_000
    let filteredModels
    while (Date.now() < filterDeadline) {
      filteredModels = apiEvents.findLast((event) => event.type === 'response'
        && event.method === 'GET' && event.pathname === '/api/models'
        && event.pilotId === selectedPilotId && event.status === 200)
      if (filteredModels?.modelSummary || filteredModels?.modelSummaryUnavailable) break
      await delay(100, signal)
    }
    if (!filteredModels?.modelSummary?.some((model) => model.name === modelName
      && model.pilotNames.includes(pilotBName))) {
      const observed = filteredModels?.modelSummary?.map((model) => model.name).join(', ')
        ?? 'filtered response body unavailable'
      throw new Error(`Pilot B filtered model API response omitted the shared model; observed: ${observed}.`)
    }
    await waitForBrowser(cdp, `(() => {
      const select = document.querySelector("#flight-model");
      return Boolean(select && !select.disabled
        && [...select.options].filter((option) => !option.disabled
          && option.textContent.includes(${JSON.stringify(modelName)})).length === 1);
    })()`, signal, 'Pilot B did not receive exactly one enabled shared-model option.')
    const modelSelector = await browserEvaluate(cdp, `(() => {
      const select = document.querySelector("#flight-model");
      return { enabled: Boolean(select && !select.disabled), options: [...(select?.options ?? [])]
        .map((option) => ({ text: option.textContent.trim(), value: option.value, disabled: option.disabled })) };
    })()`)
    if (!resolveUniqueOption(modelSelector, modelName)) {
      throw new Error('The visible Pilot B flight selector did not uniquely resolve the shared model by name.')
    }
    await selectOption(cdp, '#flight-model', modelName, signal)
    await selectOption(cdp, '#flight-airfield', airfieldName, signal, { exact: true })
    await selectOption(cdp, '#flight-batteries', batteryName, signal, { multiple: true })
    const takeoff = new Date(Date.now() - 3_600_000)
    await setValue(cdp, '#flight-takeoff', new Date(takeoff.getTime() - takeoff.getTimezoneOffset() * 60_000)
      .toISOString().slice(0, 16))
    await setValue(cdp, '#flight-duration', '120')
    await setValue(cdp, '#flight-event', flightEvent)
    await clickText(cdp, 'Save flight', { selector: 'form.modal-body button[type="submit"]', exact: true })
    await waitForElementTextIncludes(cdp, '.data-table', flightEvent, signal, 'UI-created Pilot B flight')
    const flightDetailStart = apiEvents.length
    await clickRecordLink(cdp, flightEvent, signal)
    await waitForElementTextIncludes(cdp, '.detail-grid', pilotBName, signal, 'Pilot B as actual flight pilot')
    await waitForElementTextIncludes(cdp, '.detail-grid', modelName, signal, 'same shared model on Pilot B flight')
    const flightRoute = await browserEvaluate(cdp, 'location.pathname')
    const flightMatch = flightRoute.match(/^\/flights\/(\d+)$/)
    if (!flightMatch) throw new Error('The visible flight link did not open the saved flight record.')
    await waitForApiReads(flightDetailStart, [
      { pathname: `/api/flights/${flightMatch[1]}` },
    ], 'Saved Pilot B flight detail')
    if (pilotDetailPaths.length !== 2 || pilotDetailPaths[0].name !== pilotAName
      || pilotDetailPaths[1].name !== pilotBName) {
      throw new Error('The workflow did not follow visible links to both pilot detail views.')
    }
  })

  await scenario('VIEWER', 'browse, back navigation, and read-only controls', async () => {
    await signIn(cdp, FRONTEND_URL, setup.viewer, signal)
    await assertShell(cdp, 'VIEWER', false, signal)
    const viewerRecords = [
      { kind: 'pilots', id: setup.pilotId, label: 'Pilots', identity: setup.pilotName, list: 'viewer-pilots-register-desktop', detail: 'viewer-pilot-record-desktop', history: ['flights'] },
      { kind: 'models', id: setup.guideModelId, label: 'Models', identity: setup.guideModelName, list: 'viewer-model-register-desktop', detail: 'viewer-model-record-desktop', history: ['flights', 'maintenance'], flightIdentity: setup.pilotName },
      { kind: 'airfields', id: setup.guideAirfieldId, label: 'Airfields', identity: setup.guideAirfieldName, list: 'viewer-airfields-register-desktop', detail: 'viewer-airfield-record-desktop', history: ['flights'] },
      { kind: 'flights', id: setup.guideEmptyFlightId, label: 'Flights', identity: setup.guideEmptyFlightEvent, list: 'viewer-flights-register-desktop', detail: 'viewer-flight-record-desktop', history: [] },
      { kind: 'batteries', id: setup.flightBatteryId, label: 'Batteries', identity: setup.flightBatteryName, list: 'viewer-batteries-register-desktop', detail: 'viewer-battery-record-desktop', history: ['flights'] },
    ]
    viewerRecords[0].flightIdentity = setup.guideModelName
    viewerRecords[2].flightIdentity = setup.guideModelName
    viewerRecords[4].flightIdentity = setup.guideModelName
    for (const item of viewerRecords) {
      await visit(cdp, `${FRONTEND_URL}/${item.kind}`, signal)
      await waitHeading(item.label)
      await waitForElementTextIncludes(cdp, '.data-table', item.identity, signal, `${item.label} synthetic register record`)
      await assertAbsent(cdp, '.page-heading button.button-primary', `${item.label} create control`)
      await capture(item.list, item.identity)
      await clickRecordLink(cdp, item.identity, signal)
      await waitForElementTextIncludes(cdp, '.workspace-content h1',
        item.kind === 'flights' ? 'Flight' : item.identity, signal, `${item.label} detail`)
      if (item.kind === 'flights') await assertBodyIncludes(cdp, item.identity, 'viewer flight detail event')
      await assertDetailHistory(item.history)
      if (item.flightIdentity) await assertRelatedFlight(setup.guideFlightId, item.flightIdentity, `${item.label.toLowerCase()} flight`)
      await assertAuditEntries()
      if (item.kind === 'models') {
        await assertAbsent(cdp, 'button[aria-label="Edit pilot associations"]', 'VIEWER pilot association editor control')
        await assertBodyIncludes(cdp, setup.pilotComment, 'pilot-authored synthetic model comment')
        await waitForBrowser(cdp, `(() => [...document.querySelectorAll(".maintenance-entry")]
          .filter((entry) => entry.innerText.includes("Service record")).length === 1)()`,
        signal, 'The viewer model detail did not show its expected saved maintenance entry.')
        await clickText(cdp, 'Notes & audit', { exact: false })
        await waitForElementTextIncludes(cdp, '.history-details', setup.maintenanceNote, signal,
          'viewer-visible synthetic maintenance note in the saved entry audit')
      }
      if (item.kind === 'batteries') await assertRelatedFlight(
        setup.guideFlightId, setup.guideModelName, 'battery flight',
      )
      await assertViewerReadOnly()
      if (item.kind !== 'batteries') await capture(item.detail, item.identity)
      await clickText(cdp, `Back to ${item.label.toLowerCase()}`, { exact: false })
      await waitForBrowser(cdp, `location.pathname === ${JSON.stringify(`/${item.kind}`)}`,
        signal, `${item.label} Back to register control did not return to the register.`)
      await waitHeading(item.label)
      await waitForElementTextIncludes(cdp, '.data-table', item.identity, signal, `${item.label} register after back navigation`)
    }
    await visit(cdp, `${FRONTEND_URL}/batteries`, signal)
    await waitHeading('Batteries')
    await waitForElementTextIncludes(cdp, '.data-table', setup.guideBatteryName,
      signal, 'charged synthetic battery register row')
    await clickRecordLink(cdp, setup.guideBatteryName, signal)
    await waitHeading(setup.guideBatteryName)
    await assertDetailHistory(['charges'])
    const viewerChargeEntry = await browserEvaluate(cdp, `(() => {
      const rows = [...document.querySelectorAll(".charge-row")];
      return rows.length === 1 && rows[0].innerText.includes("1250 mAh added")
        && ["C1 3.710V", "C2 3.720V", "C3 3.730V"].every((value) => rows[0].innerText.includes(value));
    })()`)
    if (!viewerChargeEntry) throw new Error('The viewer charged-battery detail did not show its expected synthetic charge entry and cell voltages.')
    await assertAuditEntries()
    await assertViewerReadOnly()
    await capture('viewer-battery-record-desktop', setup.guideBatteryName)
    await clickText(cdp, 'Back to batteries', { exact: false })
    await waitForBrowser(cdp, 'location.pathname === "/batteries"',
      signal, 'The charged battery Back to register control did not return to the register.')
    await waitHeading('Batteries')
    await waitForElementTextIncludes(cdp, '.data-table', setup.guideBatteryName,
      signal, 'The charged synthetic battery register after back navigation')
    await cdp.send('Page.navigate', { url: `${FRONTEND_URL}/users` })
    await waitForBrowser(cdp, 'location.pathname === "/" && Boolean(document.querySelector(".workspace-frame"))',
      signal, 'Viewer direct /users navigation did not return to the non-admin view.')
    await assertShell(cdp, 'VIEWER', false, signal)
  })

  await scenario('VIEWER', 'supported comment', async () => {
    await visit(cdp, detailPath('models', setup.guideModelId), signal)
    await waitHeading(setup.guideModelName)
    await assertViewerReadOnly()
    await waitForVisible(cdp, '#comment-text', 'viewer supported comment form', signal)
    setup.viewerComment = `Synthetic viewer comment ${setup.pilotName.split(' ').at(-1)}`
    await setValue(cdp, '#comment-text', setup.viewerComment)
    await clickText(cdp, 'Add comment')
    await waitForElementTextIncludes(cdp, '.activity-list', setup.viewerComment, signal, 'viewer comment persistence')
    await visit(cdp, detailPath('models', setup.guideModelId), signal)
    await waitForElementTextIncludes(cdp, '.activity-list', setup.viewerComment, signal, 'viewer comment after reload')
    await assertViewerReadOnly()
    const commentControls = await browserEvaluate(cdp, `(() => {
      const item = [...document.querySelectorAll(".activity-item")]
        .find((element) => element.innerText.includes(${JSON.stringify(setup.viewerComment)}));
      return Boolean(item?.querySelector("button, a[aria-label*=edit i], a[aria-label*=delete i]"));
    })()`)
    if (commentControls) throw new Error('The viewer comment exposed an edit or delete control.')
  })

  if (failures.length) throw new Error(`Browser scenarios failed: ${failures.join(', ')}.`)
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
