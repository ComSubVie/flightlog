import { config, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { nextTick, reactive } from 'vue'
import { ApiError } from '../../api/client'

config.global.stubs.Teleport = true

const mocks = vi.hoisted(() => ({
  listPilots: vi.fn(),
  listModels: vi.fn(),
  listAirfields: vi.fn(),
  listBatteries: vi.fn(),
  listFlights: vi.fn(),
  listComments: vi.fn(),
  listAudit: vi.fn(),
  listUsers: vi.fn(),
  getFlight: vi.fn(),
  createFlight: vi.fn(),
  correctFlight: vi.fn(),
  route: { meta: { resource: 'flights' }, params: { id: '10' }, query: {} },
  role: 'ADMIN',
}))

vi.mock('vue-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('vue-router')>()
  return {
    ...actual,
    useRoute: () => route,
    useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
  }
})

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    flights: { list: mocks.listFlights, create: mocks.createFlight, get: mocks.getFlight,
      correct: mocks.correctFlight },
    pilots: { list: mocks.listPilots, get: vi.fn(), image: vi.fn(), create: vi.fn(), update: vi.fn(),
      uploadImage: vi.fn(), removeImage: vi.fn() },
    models: { list: mocks.listModels, get: vi.fn(), image: vi.fn(), maintenance: vi.fn(), create: vi.fn(),
      update: vi.fn(), uploadImage: vi.fn(), removeImage: vi.fn(), setStatus: vi.fn(), addPilot: vi.fn(),
      removePilot: vi.fn() },
    airfields: { list: mocks.listAirfields, get: vi.fn(), shares: vi.fn(), addShare: vi.fn(),
      removeShare: vi.fn(), create: vi.fn(), update: vi.fn() },
    batteries: { list: mocks.listBatteries, get: vi.fn(), create: vi.fn(), update: vi.fn(), charges: vi.fn(),
      charge: vi.fn(), retire: vi.fn(), addPilot: vi.fn(), removePilot: vi.fn() },
    comments: { list: mocks.listComments, add: vi.fn() },
    audit: { list: mocks.listAudit },
    users: { list: mocks.listUsers },
    statistics: { get: vi.fn() },
  },
}))

vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({
    hasRole: (...roles: string[]) => roles.includes(mocks.role),
    isAuthenticated: true,
    role: mocks.role,
    username: 'test-admin',
    session: { userId: 1 },
  }),
}))

import ResourceEditor from './ResourceEditor.vue'
import ResourceDetailView from './ResourceDetailView.vue'

const route = reactive(mocks.route)
const emptyPage = {
  content: [], totalElements: 0, totalPages: 1, number: 0, size: 20, first: true,
  last: true, empty: true, numberOfElements: 0,
}
const pageOf = <T,>(content: T[]) => ({
  ...emptyPage, content, totalElements: content.length, totalPages: 1,
  first: true, last: true, empty: content.length === 0, numberOfElements: content.length,
})

const pilot = { id: 3, name: 'Sam Pilot', managerIds: [1], imageUrl: '/api/pilots/3/image' }
const model = { id: 7, pilots: [{ id: 3, name: 'Sam Pilot' }], name: 'Ridge Glider', status: 'READY',
  type: 'PLANE', imageUrl: '/api/models/7/image' }
const airfield = { id: 9, name: 'Home Field', latitude: 47.1, longitude: 15.4 }
const flightRecord = {
  id: 10, pilotId: 3, modelId: 7, airfieldId: 9, batteryIds: [],
  takeoffAt: '2026-01-02T10:00:00Z', durationSeconds: 300, takeoffLandingCount: 4,
  event: 'Original event', purpose: 'TRAINING', weather: 'Clear skies', temperatureCelsius: 21.5,
  windSpeedKmh: 12.25, windGustKmh: 18.5, windDirectionDegrees: 270, airPressureHpa: 1013.25,
  humidityPercent: 55.5, sunDurationSeconds: 124, weatherCategory: 'CLOUDY', energyUsedWh: 45.5,
  fuelUsedMl: 12.25, motorRunTimeSeconds: 125, batteryConnectionMode: null,
}
const emptyContextFlight = {
  ...flightRecord, id: 11, event: '', purpose: null, weather: null, temperatureCelsius: null,
  windSpeedKmh: null, windGustKmh: null, windDirectionDegrees: null, airPressureHpa: null,
  humidityPercent: null, sunDurationSeconds: null, weatherCategory: null, energyUsedWh: null,
  fuelUsedMl: null, motorRunTimeSeconds: null,
}

const contextLabels: Array<[string, string]> = [
  ['purpose', 'Purpose'],
  ['weather', 'Weather'],
  ['temperature', 'Temperature (°C)'],
  ['wind-speed', 'Wind speed (km/h)'],
  ['wind-gust', 'Wind gust (km/h)'],
  ['wind-direction', 'Wind direction (°)'],
  ['air-pressure', 'Air pressure (hPa)'],
  ['humidity', 'Humidity (%)'],
  ['sun-duration', 'Sun duration (seconds)'],
  ['weather-category', 'Weather category'],
  ['energy-used', 'Energy used (Wh)'],
  ['fuel-used', 'Fuel used (ml)'],
  ['motor-run-time', 'Motor run time (seconds)'],
]

const detailCells: Array<[string, string]> = [
  ['Purpose', 'Training'],
  ['Weather', 'Clear skies'],
  ['Temperature', '21.5 °C'],
  ['Wind speed', '12.25 km/h'],
  ['Wind gust', '18.5 km/h'],
  ['Wind direction', '270°'],
  ['Air pressure', '1013.25 hPa'],
  ['Humidity', '55.5 %'],
  ['Sun duration', '124 s'],
  ['Weather category', 'Cloudy'],
  ['Energy used', '45.5 Wh'],
  ['Fuel used', '12.25 ml'],
  ['Motor run time', '2m 05s'],
]

const mounted: Array<{ unmount: () => void }> = []
function trackedMount(component: typeof ResourceEditor | typeof ResourceDetailView,
  options?: Parameters<typeof mount>[1]) {
  const wrapper = mount(component, options)
  mounted.push(wrapper)
  return wrapper
}

function assertMeasurementBounds(
  wrapper: ReturnType<typeof mount>,
  prefix: string,
  expected: Array<[string, string, string]>,
): void {
  for (const [id, max, step] of expected) {
    const input = wrapper.get<HTMLInputElement>(`${prefix}${id}`).element
    expect(input.type, `${id} numeric input`).toBe('number')
    expect(input.getAttribute('min'), `${id} minimum`).toBe('0')
    expect(input.getAttribute('max'), `${id} maximum`).toBe(max)
    expect(input.getAttribute('step'), `${id} step`).toBe(step)
  }
}

function cellValue(wrapper: ReturnType<typeof mount>, label: string): string {
  const cell = wrapper.findAll('.detail-cell').find((item) => item.find('span').text() === label)
  expect(cell, `${label} detail cell`).toBeDefined()
  return cell!.find('strong').text()
}

async function chooseFlightOptions(wrapper: ReturnType<typeof mount>): Promise<void> {
  await wrapper.get('#flight-pilot').setValue('3')
  await flushPromises()
  await wrapper.get('#flight-model').setValue('7')
  await wrapper.get('#flight-airfield').setValue('9')
}

beforeEach(() => {
  mocks.listPilots.mockReset().mockResolvedValue(pageOf([pilot]))
  mocks.listModels.mockReset().mockResolvedValue(pageOf([model]))
  mocks.listAirfields.mockReset().mockResolvedValue(pageOf([airfield]))
  mocks.listBatteries.mockReset().mockResolvedValue(pageOf([]))
  mocks.listFlights.mockReset().mockResolvedValue(pageOf([]))
  mocks.listComments.mockReset().mockResolvedValue(pageOf([]))
  mocks.listAudit.mockReset().mockResolvedValue(pageOf([]))
  mocks.listUsers.mockReset().mockResolvedValue(pageOf([]))
  mocks.getFlight.mockReset().mockResolvedValue(flightRecord)
  mocks.createFlight.mockReset().mockResolvedValue({ id: 20 })
  mocks.correctFlight.mockReset().mockResolvedValue(flightRecord)
  mocks.role = 'ADMIN'
  mocks.route.meta.resource = 'flights'
  mocks.route.params.id = '10'
  mocks.route.query = {}
})

afterEach(() => {
  while (mounted.length) mounted.pop()?.unmount()
})

describe('flight context frontend', () => {
  it('shows every context field in the flight creation form and submits populated values', async () => {
    const wrapper = trackedMount(ResourceEditor, { props: { open: true, kind: 'flights' } })
    await flushPromises()
    for (const [id, label] of contextLabels) {
      expect(wrapper.get(`label[for="flight-${id}"]`).text()).toContain(label)
      expect(wrapper.find(`#flight-${id}`).exists(), `flight-${id} control`).toBe(true)
    }
    expect(wrapper.get('#flight-purpose').findAll('option').map((option) => option.text()))
      .toEqual(['Not recorded', 'Training', 'Competition', 'Test', 'Other'])
    expect(wrapper.get('#flight-weather-category').findAll('option').map((option) => option.text()))
      .toEqual(['Not recorded', 'Sunny', 'Cloudy', 'Very cloudy', 'Fog'])
    assertMeasurementBounds(wrapper, '#flight-', [['air-pressure', '1500', 'any'], ['humidity', '100', 'any'],
      ['sun-duration', '600', '1']])
    await chooseFlightOptions(wrapper)
    await wrapper.get('#flight-purpose').setValue('TRAINING')
    await wrapper.get('#flight-weather').setValue('Clear skies')
    await wrapper.get('#flight-temperature').setValue('21.5')
    await wrapper.get('#flight-wind-speed').setValue('12.25')
    await wrapper.get('#flight-wind-gust').setValue('18.5')
    await wrapper.get('#flight-wind-direction').setValue('270')
    await wrapper.get('#flight-air-pressure').setValue('1013.25')
    await wrapper.get('#flight-humidity').setValue('55.5')
    await wrapper.get('#flight-sun-duration').setValue('124')
    await wrapper.get('#flight-weather-category').setValue('CLOUDY')
    await wrapper.get('#flight-energy-used').setValue('45.5')
    await wrapper.get('#flight-fuel-used').setValue('12.25')
    await wrapper.get('#flight-motor-run-time').setValue('125')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(mocks.createFlight).toHaveBeenCalledTimes(1)
    expect(mocks.createFlight.mock.calls[0][0]).toMatchObject({
      pilotId: 3, modelId: 7, airfieldId: 9,
      purpose: 'TRAINING', weather: 'Clear skies', temperatureCelsius: 21.5, windSpeedKmh: 12.25,
      windGustKmh: 18.5, windDirectionDegrees: 270, airPressureHpa: 1013.25, humidityPercent: 55.5,
      sunDurationSeconds: 124, weatherCategory: 'CLOUDY', energyUsedWh: 45.5, fuelUsedMl: 12.25,
      motorRunTimeSeconds: 125,
    })
  })

  it('submits null for every blank context field when creating a flight', async () => {
    const wrapper = trackedMount(ResourceEditor, { props: { open: true, kind: 'flights' } })
    await flushPromises()
    await chooseFlightOptions(wrapper)
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(mocks.createFlight).toHaveBeenCalledTimes(1)
    expect(mocks.createFlight.mock.calls[0][0]).toMatchObject({
      purpose: null, weather: null, temperatureCelsius: null, windSpeedKmh: null, windGustKmh: null,
      windDirectionDegrees: null, airPressureHpa: null, humidityPercent: null, sunDurationSeconds: null,
      weatherCategory: null, energyUsedWh: null, fuelUsedMl: null, motorRunTimeSeconds: null,
    })
  })

  it('renders all thirteen detail cells after Event with units and dashes for null values', async () => {
    const full = trackedMount(ResourceDetailView)
    await flushPromises()

    const labels = full.findAll('.detail-cell').map((cell) => cell.find('span').text())
    const eventIndex = labels.indexOf('Event')
    expect(eventIndex).toBeGreaterThanOrEqual(0)
    expect(labels.slice(eventIndex + 1, eventIndex + 14)).toEqual([
      'Purpose', 'Weather', 'Temperature', 'Wind speed', 'Wind gust', 'Wind direction', 'Air pressure',
      'Humidity', 'Sun duration', 'Weather category', 'Energy used', 'Fuel used', 'Motor run time',
    ])
    for (const [label, expected] of detailCells) {
      expect(cellValue(full, label), label).toBe(expected)
    }

    mocks.getFlight.mockResolvedValue(emptyContextFlight)
    const empty = trackedMount(ResourceDetailView)
    await nextTick()
    await flushPromises()
    for (const label of ['Purpose', 'Weather', 'Temperature', 'Wind speed', 'Wind gust', 'Wind direction',
      'Air pressure', 'Humidity', 'Sun duration', 'Weather category', 'Energy used', 'Fuel used',
      'Motor run time']) {
      expect(cellValue(empty, label), `${label} null value`).toBe('—')
    }
  })

  it('renders the exact human label for every weather category and a dash for null', async () => {
    for (const [category, label] of [
      ['SUNNY', 'Sunny'], ['CLOUDY', 'Cloudy'], ['VERY_CLOUDY', 'Very cloudy'], ['FOG', 'Fog'],
    ] as const) {
      mocks.getFlight.mockResolvedValue({ ...flightRecord, weatherCategory: category })
      const wrapper = trackedMount(ResourceDetailView)
      await flushPromises()
      expect(cellValue(wrapper, 'Weather category'), category).toBe(label)
    }
    mocks.getFlight.mockResolvedValue({ ...flightRecord, weatherCategory: null })
    const empty = trackedMount(ResourceDetailView)
    await flushPromises()
    expect(cellValue(empty, 'Weather category')).toBe('—')
  })

  it('shows a stored sun duration of zero seconds instead of a dash', async () => {
    mocks.getFlight.mockResolvedValue({ ...emptyContextFlight, sunDurationSeconds: 0 })
    const wrapper = trackedMount(ResourceDetailView)
    await flushPromises()

    expect(cellValue(wrapper, 'Sun duration')).toBe('0 s')
    expect(cellValue(wrapper, 'Air pressure')).toBe('—')
    expect(cellValue(wrapper, 'Humidity')).toBe('—')
  })

  it('shows every context control in the Edit flight dialog and refreshes detail after correction', async () => {
    let authoritativeFlight: Record<string, unknown> = { ...flightRecord }
    mocks.getFlight.mockImplementation(async () => authoritativeFlight)
    mocks.correctFlight.mockImplementation(async (_id: number, request: Record<string, unknown>) => {
      expect(request).toMatchObject({
        purpose: 'TRAINING', weather: 'Crosswind', temperatureCelsius: null, windSpeedKmh: 12.25,
        windGustKmh: 18.5, windDirectionDegrees: 270, airPressureHpa: 1013.25, humidityPercent: 55.5,
        sunDurationSeconds: 124, weatherCategory: 'FOG', energyUsedWh: 45.5, fuelUsedMl: null,
        motorRunTimeSeconds: 125,
      })
      authoritativeFlight = {
        ...authoritativeFlight,
        weather: request.weather,
        temperatureCelsius: request.temperatureCelsius,
        fuelUsedMl: request.fuelUsedMl,
        weatherCategory: request.weatherCategory,
      }
      return authoritativeFlight
    })
    const wrapper = trackedMount(ResourceDetailView)
    await flushPromises()
    await wrapper.get('button[aria-label="Edit details"]').trigger('click')
    await flushPromises()

    for (const [id, label] of contextLabels) {
      expect(wrapper.get(`label[for="edit-flight-${id}"]`).text()).toContain(label)
      expect(wrapper.find(`#edit-flight-${id}`).exists(), `edit-flight-${id} control`).toBe(true)
    }
    expect(wrapper.get('#edit-flight-purpose').findAll('option').map((option) => option.text()))
      .toEqual(['Not recorded', 'Training', 'Competition', 'Test', 'Other'])
    expect(wrapper.get<HTMLSelectElement>('#edit-flight-purpose').element.value).toBe('TRAINING')
    expect(wrapper.get('#edit-flight-weather-category').findAll('option').map((option) => option.text()))
      .toEqual(['Not recorded', 'Sunny', 'Cloudy', 'Very cloudy', 'Fog'])
    expect(wrapper.get<HTMLSelectElement>('#edit-flight-weather-category').element.value).toBe('CLOUDY')
    assertMeasurementBounds(wrapper, '#edit-flight-', [['air-pressure', '1500', 'any'], ['humidity', '100', 'any'],
      ['sun-duration', '600', '1']])
    await wrapper.get('#edit-flight-weather').setValue('Crosswind')
    await wrapper.get('#edit-flight-temperature').setValue('')
    await wrapper.get('#edit-flight-fuel-used').setValue('')
    await wrapper.get('#edit-flight-weather-category').setValue('FOG')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()

    expect(mocks.correctFlight).toHaveBeenCalledTimes(1)
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    expect(cellValue(wrapper, 'Weather')).toBe('Crosswind')
    expect(cellValue(wrapper, 'Temperature')).toBe('—')
    expect(cellValue(wrapper, 'Fuel used')).toBe('—')
    expect(cellValue(wrapper, 'Weather category')).toBe('Fog')
    expect(cellValue(wrapper, 'Purpose')).toBe('Training')
  })

  it('keeps the edit draft and shows the server error when saving fails', async () => {
    mocks.correctFlight.mockRejectedValueOnce(new ApiError(
      400, 'Motor run time must not exceed flight duration',
      { motorRunTimeSeconds: 'Motor run time must not exceed flight duration.' },
    ))
    const wrapper = trackedMount(ResourceDetailView)
    await flushPromises()
    await wrapper.get('button[aria-label="Edit details"]').trigger('click')
    await flushPromises()
    await wrapper.get('#edit-flight-motor-run-time').setValue('301')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()

    expect(mocks.correctFlight).toHaveBeenCalledTimes(1)
    expect(mocks.correctFlight.mock.calls[0][1]).toMatchObject({
      durationSeconds: 300, motorRunTimeSeconds: 301,
    })
    expect(wrapper.find('[role="dialog"]').exists()).toBe(true)
    expect(wrapper.get<HTMLInputElement>('#edit-flight-motor-run-time').element.value).toBe('301')
    expect(wrapper.get('[role="alert"]').text()).toContain('Motor run time must not exceed flight duration')
    expect(cellValue(wrapper, 'Motor run time')).toBe('2m 05s')
  })

  it('keeps creation draft context values and shows the server error when creation fails', async () => {
    mocks.createFlight.mockRejectedValueOnce(new ApiError(400, 'Validation failed', {
      weather: 'Weather must be 200 characters or fewer.',
    }))
    const wrapper = trackedMount(ResourceEditor, { props: { open: true, kind: 'flights' } })
    await flushPromises()
    await chooseFlightOptions(wrapper)
    await wrapper.get('#flight-weather').setValue('Draft weather')
    await wrapper.get('#flight-motor-run-time').setValue('301')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(mocks.createFlight).toHaveBeenCalledTimes(1)
    expect(wrapper.get<HTMLInputElement>('#flight-weather').element.value).toBe('Draft weather')
    expect(wrapper.get<HTMLInputElement>('#flight-motor-run-time').element.value).toBe('301')
    expect(wrapper.get('[role="alert"]').text()).toContain('Validation failed')
    expect(wrapper.text()).toContain('Weather must be 200 characters or fewer.')
  })
})
