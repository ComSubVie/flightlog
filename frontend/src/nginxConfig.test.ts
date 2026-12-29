import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { describe, expect, it } from 'vitest'

const DOCUMENTED_TRANSFER_ENVELOPE_BYTES = 65 * 1024 * 1024
const NGINX_DEFAULT_CLIENT_MAX_BODY_SIZE_BYTES = 1024 * 1024

interface ConfigBlock {
  name: string
  args: string[]
  directives: Map<string, string[]>
  blocks: ConfigBlock[]
}

function tokenizeConfig(config: string): string[] {
  const tokens: string[] = []
  let current = ''
  let quote: '"' | "'" | null = null
  for (let i = 0; i < config.length; i += 1) {
    const ch = config[i]
    if (quote !== null) {
      if (ch === '\\' && i + 1 < config.length) {
        current += ch + config[i + 1]
        i += 1
        continue
      }
      current += ch
      if (ch === quote) {
        quote = null
      }
      continue
    }
    if (ch === '#') {
      while (i < config.length && config[i] !== '\n') {
        i += 1
      }
      continue
    }
    if (ch === '"' || ch === "'") {
      quote = ch
      current += ch
      continue
    }
    if (/\s/.test(ch)) {
      if (current.length > 0) {
        tokens.push(current)
        current = ''
      }
      continue
    }
    if (ch === '{' || ch === '}' || ch === ';') {
      if (current.length > 0) {
        tokens.push(current)
        current = ''
      }
      tokens.push(ch)
      continue
    }
    current += ch
  }
  if (current.length > 0) {
    tokens.push(current)
  }
  return tokens
}

function parseConfig(config: string): ConfigBlock {
  const root: ConfigBlock = { name: '', args: [], directives: new Map(), blocks: [] }
  const stack: ConfigBlock[] = [root]
  let words: string[] = []
  for (const token of tokenizeConfig(config)) {
    if (token === ';') {
      if (words.length > 0) {
        const [name, ...args] = words
        stack[stack.length - 1].directives.set(name, args)
        words = []
      }
      continue
    }
    if (token === '{') {
      const [name = '', ...args] = words
      const block: ConfigBlock = { name, args, directives: new Map(), blocks: [] }
      stack[stack.length - 1].blocks.push(block)
      stack.push(block)
      words = []
      continue
    }
    if (token === '}') {
      if (stack.length > 1) {
        stack.pop()
      }
      words = []
      continue
    }
    words.push(token)
  }
  return root
}

function parseClientMaxBodySize(value: string): number {
  const match = /^([0-9]+)([kmg]?)$/i.exec(value)
  if (!match) {
    throw new Error(`unsupported client_max_body_size value: ${value}`)
  }
  const suffix = match[2].toLowerCase()
  const multiplier =
    suffix === 'k' ? 1024 : suffix === 'm' ? 1024 ** 2 : suffix === 'g' ? 1024 ** 3 : 1
  return Number(match[1]) * multiplier
}

function firstDirective(block: ConfigBlock | undefined, name: string): string | undefined {
  return block?.directives.get(name)?.[0]
}

function effectiveClientMaxBodySize(config: string): number {
  const root = parseConfig(config)
  const server = root.blocks.find((block) => block.name === 'server')
  const apiLocation = server?.blocks.find(
    (block) => block.name === 'location' && block.args[0] === '/api/',
  )
  const configured =
    firstDirective(apiLocation, 'client_max_body_size') ??
    firstDirective(server, 'client_max_body_size')
  if (configured === undefined) {
    return NGINX_DEFAULT_CLIENT_MAX_BODY_SIZE_BYTES
  }
  return parseClientMaxBodySize(configured)
}

function assertTransferEnvelope(config: string): number {
  const effective = effectiveClientMaxBodySize(config)
  if (effective !== 0 && effective < DOCUMENTED_TRANSFER_ENVELOPE_BYTES) {
    throw new Error(
      `effective client_max_body_size ${effective} bytes must be 0 (unlimited) or at least ${DOCUMENTED_TRANSFER_ENVELOPE_BYTES} bytes`,
    )
  }
  return effective
}

describe('frontend nginx configuration', () => {
  it('frontend nginx client_max_body_size permits the documented 64 MiB transfer envelope', () => {
    const config = readFileSync(resolve(process.cwd(), 'nginx.conf'), 'utf8')
    expect(() => assertTransferEnvelope(config)).not.toThrow()

    expect(() => assertTransferEnvelope('server {\n  client_max_body_size 6m;\n}\n')).toThrow()
    expect(() => assertTransferEnvelope('server {\n  client_max_body_size 64m;\n}\n')).toThrow()
    expect(() => assertTransferEnvelope('server {\n  listen 80;\n}\n')).toThrow()
    expect(() =>
      assertTransferEnvelope('server {\n  client_max_body_size 65m;\n}\n'),
    ).not.toThrow()
  })

  it('resolves an api location directive over the server directive', () => {
    const locationOverridesServer = `server {
  client_max_body_size 6m;
  location /api/ {
    client_max_body_size 65m;
  }
}`
    const serverOverridesLocation = `server {
  client_max_body_size 65m;
  location /api/ {
    client_max_body_size 6m;
  }
}`
    expect(effectiveClientMaxBodySize(locationOverridesServer)).toBe(65 * 1024 * 1024)
    expect(effectiveClientMaxBodySize(serverOverridesLocation)).toBe(6 * 1024 * 1024)
  })

  it('uses the Nginx 1m default and treats 0 as unlimited', () => {
    expect(
      effectiveClientMaxBodySize(
        'server {\n  location /api/ {\n    proxy_pass http://backend:8080;\n  }\n}\n',
      ),
    ).toBe(1024 * 1024)
    expect(effectiveClientMaxBodySize('server {\n  client_max_body_size 0;\n}\n')).toBe(0)
    expect(() =>
      assertTransferEnvelope('server {\n  client_max_body_size 0;\n}\n'),
    ).not.toThrow()
  })

  it('parses k, m, and g suffixes case-insensitively as 1024-based multiples', () => {
    expect(parseClientMaxBodySize('512k')).toBe(512 * 1024)
    expect(parseClientMaxBodySize('512K')).toBe(512 * 1024)
    expect(parseClientMaxBodySize('2m')).toBe(2 * 1024 * 1024)
    expect(parseClientMaxBodySize('2M')).toBe(2 * 1024 * 1024)
    expect(parseClientMaxBodySize('1g')).toBe(1024 * 1024 * 1024)
    expect(parseClientMaxBodySize('1G')).toBe(1024 * 1024 * 1024)
  })
})
