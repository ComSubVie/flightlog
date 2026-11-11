import { runCli } from './browser-check.mjs'

const failure = process.argv[2]
const config = {
  adminUsername: 'fixture-user',
  adminPassword: 'fixture-password',
  childEnv: { JWT_SECRET: 'fixture-jwt' },
}
const adapters = {
  async loadConfig() { return config },
  async findBrowser() { return failure === 'browser' ? null : '/fixture/chrome' },
  async checkPort(port) {
    if (failure === 'port') throw new Error(`Port ${port} is occupied.`)
  },
  async startService(name) {
    return { cleanup: async () => console.log(`${name} cleaned`) }
  },
  async waitForService(_service, name) {
    if (failure === 'service' && name === 'backend') throw new Error('Backend startup failed.')
  },
  async startBrowser() {
    return { cleanup: async () => console.log('browser cleaned') }
  },
  async runScenarios(_browser, _config, signal) {
    if (failure === 'assertion') throw new Error('UI assertion failed.')
    if (failure === 'interrupt') {
      process.emit('SIGINT')
      throw signal.reason
    }
  },
}

process.exitCode = await runCli({ adapters })
