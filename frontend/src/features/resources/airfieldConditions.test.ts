import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { nextTick, reactive } from 'vue'
import { ApiError } from '../../api/client'
import type { AirfieldConditionsResponse, AirfieldForecastEntryResponse } from '../../api/types'
import AirfieldConditionsSection from './AirfieldConditionsSection.vue'
import ResourceDetailView from './ResourceDetailView.vue'
import {
  conditionDegrees, conditionValue, formatConditionTime, weatherCategoryText,
} from './airfieldConditions'

const mocks = vi.hoisted(() => ({
  airfieldConditions: vi.fn(),
  getAirfield: vi.fn(),
  listAirfields: vi.fn(),
  shares: vi.fn(),
  pilots: vi.fn(),
  models: vi.fn(),
  flights: vi.fn(),
  comments: vi.fn(),
  audit: vi.fn(),
  route: { meta: { resource: 'airfields' }, params: { id: '7' }, query: {} },
}))

vi.mock('vue-router', () => ({
  useRoute: () => route,
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
}))
vi.mock('../../stores/auth', () => ({
  useAuthStore: () => ({
    hasRole: (...roles: string[]) => roles.includes('ADMIN'),
    isAuthenticated: true,
    role: 'ADMIN',
    session: { userId: 20 },
  }),
}))
vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    weather: { airfieldConditions: mocks.airfieldConditions },
    airfields: { get: mocks.getAirfield, list: mocks.listAirfields, shares: mocks.shares },
    pilots: { list: mocks.pilots, image: vi.fn() },
    models: { list: mocks.models },
    flights: { list: mocks.flights },
    comments: { list: mocks.comments },
    audit: { list: mocks.audit },
  },
}))

const route = reactive(mocks.route)

function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (error: unknown) => void
  const promise = new Promise<T>((yes, no) => { resolve = yes; reject = no })
  return { promise, resolve, reject }
}

function forecastEntry(index: number, overrides: Partial<AirfieldForecastEntryResponse> = {}):
AirfieldForecastEntryResponse {
  return {
    forecastAt: `2026-01-02T${String(11 + index).padStart(2, '0')}:00:00Z`,
    temperatureCelsius: 10 + index,
    windSpeedKmh: 18.5,
    windGustKmh: 27.5,
    windDirectionDegrees: 217,
    weatherCategory: 'CLOUDY',
    precipitationMm: 0.5,
    ...overrides,
  }
}

function fixture(overrides: Partial<AirfieldConditionsResponse> = {}): AirfieldConditionsResponse {
  return {
    available: true,
    timezone: 'UTC',
    stationName: 'Station Alpha',
    observedAt: '2026-01-02T10:20:00Z',
    temperatureCelsius: 12.3,
    windSpeedKmh: 4.1,
    windGustKmh: 9.0,
    windDirectionDegrees: 217,
    airPressureHpa: 1013.3,
    humidityPercent: 55.6,
    sunDurationSeconds: 124,
    weatherCategory: 'CLOUDY',
    weatherCategoryStationName: 'Synop Beta',
    weatherCategoryObservedAt: '2026-01-02T10:00:00Z',
    forecast: Array.from({ length: 12 }, (_, index) => forecastEntry(index)),
    ...overrides,
  }
}

function currentCells(wrapper: ReturnType<typeof mount>) {
  return wrapper.findAll('.airfield-conditions .detail-grid .detail-cell').map((cell) => ({
    label: cell.get('span').text().trim(), value: cell.get('strong').text().trim(),
  }))
}

const mountedWrappers: Array<{ unmount: () => void }> = []

function mountSection(airfieldId = 7) {
  const wrapper = mount(AirfieldConditionsSection, { props: { airfieldId } })
  mountedWrappers.push(wrapper)
  return wrapper
}

afterEach(() => {
  mountedWrappers.splice(0).forEach((wrapper) => wrapper.unmount())
  vi.useRealTimers()
})

beforeEach(() => {
  vi.clearAllMocks()
  route.meta.resource = 'airfields'
  route.params.id = '7'
  mocks.airfieldConditions.mockResolvedValue(fixture())
})

describe('airfield condition formatting helpers', () => {
  it('formats values, degrees, categories, and times with a UTC fallback', () => {
    expect(conditionValue(12.3, '°C')).toBe('12.3 °C')
    expect(conditionValue(0, 'km/h')).toBe('0 km/h')
    expect(conditionValue(null, 'hPa')).toBe('—')
    expect(conditionValue(undefined, 'mm')).toBe('—')
    expect(conditionDegrees(217)).toBe('217°')
    expect(conditionDegrees(null)).toBe('—')
    expect(weatherCategoryText('SUNNY')).toBe('Sunny')
    expect(weatherCategoryText('CLOUDY')).toBe('Cloudy')
    expect(weatherCategoryText('VERY_CLOUDY')).toBe('Very cloudy')
    expect(weatherCategoryText('FOG')).toBe('Fog')
    expect(weatherCategoryText(null)).toBe('—')
    expect(formatConditionTime('2026-01-02T11:00:00Z', 'UTC')).toBe('Jan 2, 2026, 11:00 AM')
    expect(formatConditionTime('2026-01-02T11:00:00Z', 'Europe/Vienna')).toBe('Jan 2, 2026, 12:00 PM')
    expect(formatConditionTime('2026-01-02T11:00:00Z', 'Invalid/Zone')).toBe('Jan 2, 2026, 11:00 AM')
    expect(formatConditionTime(null, 'UTC')).toBe('—')
  })
})

describe('AirfieldConditionsSection rendering', () => {
  it('shows the loading status while pending and settled values afterwards', async () => {
    const pending = deferred<AirfieldConditionsResponse>()
    mocks.airfieldConditions.mockReturnValue(pending.promise)
    const wrapper = mountSection()
    await nextTick()

    const status = wrapper.get('.airfield-conditions-loading')
    expect(status.attributes('role')).toBe('status')
    expect(status.text()).toBe('Loading airfield conditions…')
    expect(wrapper.find('.airfield-conditions table').exists()).toBe(false)
    expect(mocks.airfieldConditions).toHaveBeenCalledTimes(1)
    expect(mocks.airfieldConditions).toHaveBeenCalledWith({ airfieldId: 7 })

    pending.resolve(fixture())
    await flushPromises()

    expect(wrapper.find('.airfield-conditions-loading').exists()).toBe(false)
    expect(currentCells(wrapper)).toEqual([
      { label: 'Temperature', value: '12.3 °C' },
      { label: 'Wind speed', value: '4.1 km/h' },
      { label: 'Wind gust', value: '9 km/h' },
      { label: 'Wind direction', value: '217°' },
      { label: 'Air pressure', value: '1013.3 hPa' },
      { label: 'Humidity', value: '55.6 %' },
      { label: 'Sun duration', value: '124 s' },
      { label: 'Weather category', value: 'Cloudy' },
    ])
    const hints = wrapper.findAll('.airfield-conditions .field-hint').map((hint) => hint.text().trim())
    expect(hints).toContain('Measurements from Station Alpha at Jan 2, 2026, 10:20 AM.')
    expect(hints).toContain('Weather category from Synop Beta at Jan 2, 2026, 10:00 AM.')
    expect(wrapper.get('#airfield-conditions-title').text()).toBe('Airfield conditions')
    expect(wrapper.get('#airfield-conditions-current-title').text()).toBe('Current conditions')
    expect(wrapper.get('#airfield-conditions-forecast-title').text()).toBe('12-hour forecast')
    expect(wrapper.get('.section-band').text()).toContain('LIVE WEATHER AND FORECAST')
  })

  it('renders the exact forecast table headers and twelve ascending row-header rows', async () => {
    const wrapper = mountSection()
    await flushPromises()

    const table = wrapper.get('table.airfield-forecast-table')
    expect(table.findAll('thead th[scope="col"]').map((cell) => cell.text().trim())).toEqual([
      'TIME', 'TEMPERATURE', 'WIND SPEED', 'WIND GUST', 'WIND DIRECTION', 'WEATHER', 'PRECIPITATION',
    ])
    const rows = table.findAll('tbody tr')
    expect(rows).toHaveLength(12)
    const expectedTimes = Array.from({ length: 12 }, (_, index) =>
      new Intl.DateTimeFormat('en', { dateStyle: 'medium', timeStyle: 'short', timeZone: 'UTC' })
        .format(new Date(Date.UTC(2026, 0, 2, 11 + index))))
    expect(rows.map((row) => row.get('th[scope="row"]').text().trim())).toEqual(expectedTimes)
    expect(rows[0].findAll('td').map((cell) => cell.text().trim())).toEqual([
      '10 °C', '18.5 km/h', '27.5 km/h', '217°', 'Cloudy', '0.5 mm',
    ])
  })

  it('formats every forecast and observation time in the response timezone', async () => {
    const vienna = mountSection()
    mocks.airfieldConditions.mockResolvedValue(fixture({ timezone: 'Europe/Vienna' }))
    await vienna.setProps({ airfieldId: 8 })
    await flushPromises()
    expect(vienna.text()).toContain('Measurements from Station Alpha at Jan 2, 2026, 11:20 AM.')
    expect(vienna.get('tbody th[scope="row"]').text().trim()).toBe('Jan 2, 2026, 12:00 PM')
    vienna.unmount()

    mocks.airfieldConditions.mockResolvedValue(fixture({ timezone: 'Invalid/Zone' }))
    const invalid = mountSection(9)
    await flushPromises()
    expect(invalid.get('tbody th[scope="row"]').text().trim()).toBe('Jan 2, 2026, 11:00 AM')
  })

  it('renders a dash for every null value and the exact category labels', async () => {
    const empty = fixture({
      temperatureCelsius: null, windSpeedKmh: null, windGustKmh: null, windDirectionDegrees: null,
      airPressureHpa: null, humidityPercent: null, sunDurationSeconds: null, weatherCategory: 'FOG',
    })
    mocks.airfieldConditions.mockResolvedValue(empty)
    const wrapper = mountSection()
    await flushPromises()
    expect(currentCells(wrapper)).toEqual([
      { label: 'Temperature', value: '—' },
      { label: 'Wind speed', value: '—' },
      { label: 'Wind gust', value: '—' },
      { label: 'Wind direction', value: '—' },
      { label: 'Air pressure', value: '—' },
      { label: 'Humidity', value: '—' },
      { label: 'Sun duration', value: '—' },
      { label: 'Weather category', value: 'Fog' },
    ])
    for (const [category, label] of [['SUNNY', 'Sunny'], ['CLOUDY', 'Cloudy'],
      ['VERY_CLOUDY', 'Very cloudy'], ['FOG', 'Fog'], [null, '—']] as const) {
      mocks.airfieldConditions.mockResolvedValue(fixture({ weatherCategory: category }))
      await wrapper.setProps({ airfieldId: Number(category?.length ?? 0) + 20 })
      await flushPromises()
      expect(currentCells(wrapper).find((cell) => cell.label === 'Weather category')?.value).toBe(label)
    }
  })

  it('shows both unavailable texts without forecast rows and omits provenance lines', async () => {
    mocks.airfieldConditions.mockResolvedValue({
      ...fixture(), available: false, stationName: null, observedAt: null, temperatureCelsius: null,
      windSpeedKmh: null, windGustKmh: null, windDirectionDegrees: null, airPressureHpa: null,
      humidityPercent: null, sunDurationSeconds: null, weatherCategory: null,
      weatherCategoryStationName: null, weatherCategoryObservedAt: null, forecast: [],
    })
    const wrapper = mountSection()
    await flushPromises()
    const hints = wrapper.findAll('.field-hint').map((hint) => hint.text().trim())
    expect(hints).toContain('Current conditions unavailable.')
    expect(hints).toContain('Forecast unavailable.')
    expect(wrapper.find('.detail-grid').exists()).toBe(false)
    expect(wrapper.find('table').exists()).toBe(false)
    expect(wrapper.findAll('tbody tr')).toHaveLength(0)
    expect(wrapper.text()).not.toContain('Measurements from')
    expect(wrapper.text()).not.toContain('Weather category from')
  })

  it('requests once per mount and per airfieldId change and ignores stale responses', async () => {
    const first = deferred<AirfieldConditionsResponse>()
    const second = deferred<AirfieldConditionsResponse>()
    mocks.airfieldConditions.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise)
    const wrapper = mountSection(7)
    await nextTick()
    expect(mocks.airfieldConditions).toHaveBeenCalledTimes(1)
    expect(mocks.airfieldConditions).toHaveBeenLastCalledWith({ airfieldId: 7 })

    await wrapper.setProps({ airfieldId: 8 })
    await nextTick()
    expect(mocks.airfieldConditions).toHaveBeenCalledTimes(2)
    expect(mocks.airfieldConditions).toHaveBeenLastCalledWith({ airfieldId: 8 })

    second.resolve(fixture({ stationName: 'Station Two', temperatureCelsius: 20.0 }))
    await flushPromises()
    expect(wrapper.text()).toContain('Measurements from Station Two')
    expect(wrapper.text()).toContain('20 °C')

    first.resolve(fixture({ stationName: 'Station One', temperatureCelsius: 99.9 }))
    await flushPromises()
    expect(wrapper.text()).toContain('Station Two')
    expect(wrapper.text()).not.toContain('Station One')
    expect(wrapper.text()).not.toContain('99.9 °C')
  })

  it('sends no periodic or polled request after timers advance', async () => {
    vi.useFakeTimers()
    const wrapper = mountSection()
    await flushPromises()
    expect(mocks.airfieldConditions).toHaveBeenCalledTimes(1)
    vi.advanceTimersByTime(10 * 60 * 1000)
    await flushPromises()
    expect(mocks.airfieldConditions).toHaveBeenCalledTimes(1)
    expect(wrapper.find('.airfield-conditions-loading').exists()).toBe(false)
  })

  it('shows the API error message, an alert, and one retry request that renders values', async () => {
    mocks.airfieldConditions.mockRejectedValueOnce(new ApiError(500, 'Weather service unavailable'))
      .mockResolvedValueOnce(fixture())
    const wrapper = mountSection()
    await flushPromises()

    const alert = wrapper.get('.state-error')
    expect(alert.attributes('role')).toBe('alert')
    expect(alert.text()).toContain('Weather service unavailable')
    const retry = alert.findAll('button')
    expect(retry).toHaveLength(1)
    expect(retry[0].text().trim()).toBe('Retry conditions')
    expect(wrapper.find('table').exists()).toBe(false)

    await retry[0].trigger('click')
    await flushPromises()
    expect(mocks.airfieldConditions).toHaveBeenCalledTimes(2)
    expect(mocks.airfieldConditions).toHaveBeenLastCalledWith({ airfieldId: 7 })
    expect(wrapper.find('.state-error').exists()).toBe(false)
    expect(currentCells(wrapper).find((cell) => cell.label === 'Temperature')?.value).toBe('12.3 °C')
  })

  it('uses the fallback message when the failure cause has no message', async () => {
    mocks.airfieldConditions.mockRejectedValueOnce(new Error(''))
    const wrapper = mountSection()
    await flushPromises()
    expect(wrapper.get('.state-error').text()).toContain('Unable to load airfield conditions.')
    expect(wrapper.get('.state-error button').text().trim()).toBe('Retry conditions')
  })
})

describe('ResourceDetailView airfield conditions placement', () => {
  const airfield = { id: 7, name: 'Field Seven', latitude: 47.0, longitude: 15.0, types: [],
    elevationMeters: null, websiteUrl: null, madbId: null, ownerPilotId: null, visibility: 'PUBLIC',
    canEdit: true, flightCount: 0, lastFlightDate: null }
  const page = <T,>(content: T[]) => ({
    content, totalElements: content.length, totalPages: 1, page: 0, size: 20,
  })

  beforeEach(() => {
    mocks.getAirfield.mockReset().mockResolvedValue(airfield)
    mocks.listAirfields.mockReset().mockResolvedValue(page([airfield]))
    mocks.shares.mockReset().mockResolvedValue(page([]))
    mocks.pilots.mockReset().mockResolvedValue(page([]))
    mocks.models.mockReset().mockResolvedValue(page([]))
    mocks.flights.mockReset().mockResolvedValue(page([]))
    mocks.comments.mockReset().mockResolvedValue(page([]))
    mocks.audit.mockReset().mockResolvedValue(page([]))
  })

  function mountDetail() {
    const wrapper = mount(ResourceDetailView, {
      global: { stubs: { RouterLink: true, AirfieldMap: true, Teleport: true } },
    })
    mountedWrappers.push(wrapper)
    return wrapper
  }

  it('renders the section after the map and before Pilot shares and requests once with the airfield id', async () => {
    const wrapper = mountDetail()
    await flushPromises()
    const map = wrapper.get('section.airfield-detail-map')
    const conditions = wrapper.get('section.airfield-conditions')
    expect(map.element.nextElementSibling).toBe(conditions.element)
    const shares = wrapper.get('section[aria-labelledby="airfield-shares-title"]')
    expect(conditions.element.compareDocumentPosition(shares.element) & Node.DOCUMENT_POSITION_FOLLOWING)
      .toBeTruthy()
    expect(mocks.airfieldConditions).toHaveBeenCalledTimes(1)
    expect(mocks.airfieldConditions).toHaveBeenCalledWith({ airfieldId: 7 })
    expect(conditions.text()).toContain('Airfield conditions')
  })

  it('sends no conditions request for an unknown or hidden airfield', async () => {
    mocks.getAirfield.mockReset().mockRejectedValue(new ApiError(404, 'Airfield not found'))
    const wrapper = mountDetail()
    await flushPromises()
    expect(wrapper.text()).toContain('Airfield not found')
    expect(wrapper.find('section.airfield-conditions').exists()).toBe(false)
    expect(mocks.airfieldConditions).not.toHaveBeenCalled()
  })
})
