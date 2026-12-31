import { config, flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/client'
import type { WeatherSuggestionResponse } from '../../api/types'
import {
  applyWeatherSuggestion,
  useWeatherSuggestion,
  WEATHER_SUGGESTION_MISSING_MESSAGE,
  WEATHER_SUGGESTION_UNAVAILABLE_MESSAGE,
  weatherSuggestionMessage,
  weatherSuggestionTarget,
} from './weatherSuggestion'

config.global.stubs.Teleport = true

const mocks = vi.hoisted(() => ({
  listPilots: vi.fn(),
  listModels: vi.fn(),
  listAirfields: vi.fn(),
  listBatteries: vi.fn(),
  createFlight: vi.fn(),
  suggestion: vi.fn(),
  role: 'ADMIN',
}))

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    flights: { create: mocks.createFlight },
    pilots: { list: mocks.listPilots },
    models: { list: mocks.listModels },
    airfields: { list: mocks.listAirfields },
    batteries: { list: mocks.listBatteries },
    weather: { suggestion: mocks.suggestion },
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

import ResourceEditor from '../resources/ResourceEditor.vue'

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
const secondAirfield = { id: 10, name: 'Second Field', latitude: 47.2, longitude: 15.5 }
const takeoffInput = '2026-01-02T10:15'
const takeoffIso = new Date(takeoffInput).toISOString()

const availableSuggestion: WeatherSuggestionResponse = {
  available: true,
  stationName: 'Station One',
  observedAt: '2026-01-02T10:10:00+00:00',
  temperatureCelsius: 12.3,
  windSpeedKmh: 4.1,
  windGustKmh: null,
  windDirectionDegrees: 0,
  airPressureHpa: 1013.3,
  humidityPercent: 55.6,
  sunDurationSeconds: 124,
  weatherCategory: 'CLOUDY',
  weatherCategoryStationName: 'Synop Station',
  weatherCategoryObservedAt: '2026-01-02T10:00:00+00:00',
}
const categoryOnlySuggestion: WeatherSuggestionResponse = {
  available: true,
  stationName: null,
  observedAt: null,
  temperatureCelsius: null,
  windSpeedKmh: null,
  windGustKmh: null,
  windDirectionDegrees: null,
  airPressureHpa: null,
  humidityPercent: null,
  sunDurationSeconds: null,
  weatherCategory: 'FOG',
  weatherCategoryStationName: 'Synop Fog Station',
  weatherCategoryObservedAt: '2026-01-02T10:00:00+00:00',
}
const unavailableSuggestion: WeatherSuggestionResponse = {
  available: false,
  stationName: null,
  observedAt: null,
  temperatureCelsius: null,
  windSpeedKmh: null,
  windGustKmh: null,
  windDirectionDegrees: null,
  airPressureHpa: null,
  humidityPercent: null,
  sunDurationSeconds: null,
  weatherCategory: null,
  weatherCategoryStationName: null,
  weatherCategoryObservedAt: null,
}

const mounted: Array<{ unmount: () => void }> = []

function trackedMount() {
  const wrapper = mount(ResourceEditor, {
    props: { open: true, kind: 'flights' as const },
    attachTo: document.body,
  })
  mounted.push(wrapper)
  return wrapper
}

async function chooseFlightOptions(wrapper: ReturnType<typeof trackedMount>): Promise<void> {
  await wrapper.get('#flight-pilot').setValue('3')
  await flushPromises()
  await wrapper.get('#flight-model').setValue('7')
  await wrapper.get('#flight-airfield').setValue('9')
}

function weatherButton(wrapper: ReturnType<typeof trackedMount>) {
  return wrapper.findAll('button').find((button) => button.text() === 'Use weather suggestion')
}

function deferredSuggestion() {
  let resolve!: (value: WeatherSuggestionResponse) => void
  let reject!: (cause: Error) => void
  const promise = new Promise<WeatherSuggestionResponse>((resolvePromise, rejectPromise) => {
    resolve = resolvePromise
    reject = rejectPromise
  })
  mocks.suggestion.mockImplementationOnce(() => promise)
  return { resolve, reject }
}

beforeEach(() => {
  mocks.role = 'ADMIN'
  mocks.listPilots.mockReset().mockResolvedValue(pageOf([pilot]))
  mocks.listModels.mockReset().mockResolvedValue(pageOf([model]))
  mocks.listAirfields.mockReset().mockResolvedValue(pageOf([airfield, secondAirfield]))
  mocks.listBatteries.mockReset().mockResolvedValue(pageOf([]))
  mocks.createFlight.mockReset().mockResolvedValue({ id: 20 })
  mocks.suggestion.mockReset()
})

afterEach(() => {
  while (mounted.length) mounted.pop()?.unmount()
})

describe('weather suggestion helper', () => {
  it('derives a valid request target only from a positive airfield and valid takeoff time', () => {
    expect(weatherSuggestionTarget({ airfieldId: 9, takeoffAt: takeoffInput }))
      .toEqual({ airfieldId: 9, takeoffAt: takeoffIso })
    expect(weatherSuggestionTarget({ airfieldId: 0, takeoffAt: takeoffInput })).toBeNull()
    expect(weatherSuggestionTarget({ airfieldId: -4, takeoffAt: takeoffInput })).toBeNull()
    expect(weatherSuggestionTarget({ airfieldId: 1.5, takeoffAt: takeoffInput })).toBeNull()
    expect(weatherSuggestionTarget({ airfieldId: 'abc', takeoffAt: takeoffInput })).toBeNull()
    expect(weatherSuggestionTarget({ airfieldId: 9, takeoffAt: '' })).toBeNull()
    expect(weatherSuggestionTarget({ airfieldId: 9, takeoffAt: 'not-a-date' })).toBeNull()
  })

  it('replaces only the eight suggested draft fields and clears null values', () => {
    const draft = {
      temperatureCelsius: '1', windSpeedKmh: '2', windGustKmh: '3', windDirectionDegrees: '4',
      airPressureHpa: '5', humidityPercent: '6', sunDurationSeconds: '7', weatherCategory: 'SUNNY',
      weather: 'Clear skies', event: 'Original event', energyUsedWh: '45.5',
    }
    applyWeatherSuggestion(draft, availableSuggestion)
    expect(draft).toEqual({
      temperatureCelsius: '12.3', windSpeedKmh: '4.1', windGustKmh: '', windDirectionDegrees: '0',
      airPressureHpa: '1013.3', humidityPercent: '55.6', sunDurationSeconds: '124',
      weatherCategory: 'CLOUDY', weather: 'Clear skies', event: 'Original event', energyUsedWh: '45.5',
    })
    applyWeatherSuggestion(draft, {
      ...availableSuggestion, temperatureCelsius: null, windSpeedKmh: null, windGustKmh: null,
      windDirectionDegrees: null, airPressureHpa: null, humidityPercent: null, sunDurationSeconds: null,
      weatherCategory: null, weatherCategoryStationName: null, weatherCategoryObservedAt: null,
    })
    expect(draft.temperatureCelsius).toBe('')
    expect(draft.windSpeedKmh).toBe('')
    expect(draft.windGustKmh).toBe('')
    expect(draft.windDirectionDegrees).toBe('')
    expect(draft.airPressureHpa).toBe('')
    expect(draft.humidityPercent).toBe('')
    expect(draft.sunDurationSeconds).toBe('')
    expect(draft.weatherCategory).toBe('')
    expect(draft.weather).toBe('Clear skies')
    expect(weatherSuggestionMessage(availableSuggestion))
      .toBe('Weather suggestion from Station One. You can edit the values before saving.')
    expect(weatherSuggestionMessage(categoryOnlySuggestion))
      .toBe('Weather suggestion from Synop Fog Station. You can edit the values before saving.')
  })

  it('sends one request only when called and ignores an invalidated pending response', async () => {
    const controller = useWeatherSuggestion()
    expect(mocks.suggestion).not.toHaveBeenCalled()
    expect(await controller.request({ airfieldId: 0, takeoffAt: takeoffInput }, vi.fn()))
      .toBe('invalid')
    expect(mocks.suggestion).not.toHaveBeenCalled()
    expect(controller.message.value).toBe(WEATHER_SUGGESTION_MISSING_MESSAGE)

    const pending = deferredSuggestion()
    const applied = vi.fn()
    const request = controller.request({ airfieldId: 9, takeoffAt: takeoffInput }, applied)
    expect(mocks.suggestion).toHaveBeenCalledTimes(1)
    expect(controller.pending.value).toBe(true)
    controller.invalidate()
    expect(controller.pending.value).toBe(false)
    pending.resolve(availableSuggestion)
    expect(await request).toBe('stale')
    expect(applied).not.toHaveBeenCalled()
    expect(controller.message.value).toBe('')
    expect(controller.alertMessage.value).toBe('')

    mocks.suggestion.mockResolvedValueOnce(unavailableSuggestion)
    expect(await controller.request({ airfieldId: 9, takeoffAt: takeoffInput }, applied))
      .toBe('unavailable')
    expect(applied).not.toHaveBeenCalled()
    expect(controller.message.value).toBe(WEATHER_SUGGESTION_UNAVAILABLE_MESSAGE)

    mocks.suggestion.mockRejectedValueOnce(new ApiError(404, 'Airfield not found'))
    expect(await controller.request({ airfieldId: 9, takeoffAt: takeoffInput }, applied))
      .toBe('error')
    expect(controller.alertMessage.value).toBe('Airfield not found')
  })
})

describe('flight creation weather suggestion', () => {
  it('shows the action for ADMIN and PILOT and hides it from VIEWER', async () => {
    for (const role of ['ADMIN', 'PILOT']) {
      mocks.role = role
      const wrapper = trackedMount()
      await flushPromises()
      expect(weatherButton(wrapper), role).toBeDefined()
      wrapper.unmount()
      mounted.splice(mounted.indexOf(wrapper), 1)
    }
    mocks.role = 'VIEWER'
    const viewer = trackedMount()
    await flushPromises()
    expect(weatherButton(viewer)).toBeUndefined()
  })

  it('does not request on open or input change and sends one request only on activation', async () => {
    mocks.suggestion.mockResolvedValue(availableSuggestion)
    const wrapper = trackedMount()
    await flushPromises()
    await chooseFlightOptions(wrapper)
    await wrapper.get('#flight-takeoff').setValue(takeoffInput)
    await wrapper.get('#flight-airfield').setValue('10')
    await wrapper.get('#flight-airfield').setValue('9')
    await wrapper.get('#flight-weather').setValue('Clear skies')
    await flushPromises()
    expect(mocks.suggestion).not.toHaveBeenCalled()

    await weatherButton(wrapper)!.trigger('click')
    await flushPromises()
    expect(mocks.suggestion).toHaveBeenCalledTimes(1)
    expect(mocks.suggestion).toHaveBeenCalledWith({ airfieldId: 9, takeoffAt: takeoffIso })
  })

  it('sends no request and shows the inline message when airfield or takeoff is missing', async () => {
    const wrapper = trackedMount()
    await flushPromises()
    await weatherButton(wrapper)!.trigger('click')
    await flushPromises()
    expect(mocks.suggestion).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain(WEATHER_SUGGESTION_MISSING_MESSAGE)

    await chooseFlightOptions(wrapper)
    await wrapper.get('#flight-takeoff').setValue('')
    await weatherButton(wrapper)!.trigger('click')
    await flushPromises()
    expect(mocks.suggestion).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain(WEATHER_SUGGESTION_MISSING_MESSAGE)
  })

  it('disables the button while pending, fills only eight fields, keeps the draft usable, and focuses the button', async () => {
    const wrapper = trackedMount()
    await flushPromises()
    await chooseFlightOptions(wrapper)
    await wrapper.get('#flight-takeoff').setValue(takeoffInput)
    await wrapper.get('#flight-weather').setValue('Clear skies')
    await wrapper.get('#flight-event').setValue('Original event')
    await wrapper.get('#flight-purpose').setValue('TRAINING')
    await wrapper.get('#flight-temperature').setValue('1')
    await wrapper.get('#flight-wind-speed').setValue('2')
    await wrapper.get('#flight-wind-gust').setValue('3')
    await wrapper.get('#flight-wind-direction').setValue('4')
    await wrapper.get('#flight-air-pressure').setValue('1')
    await wrapper.get('#flight-humidity').setValue('2')
    await wrapper.get('#flight-sun-duration').setValue('3')
    await wrapper.get('#flight-weather-category').setValue('SUNNY')
    await wrapper.get('#flight-energy-used').setValue('45.5')
    const pending = deferredSuggestion()
    await weatherButton(wrapper)!.trigger('click')
    await flushPromises()
    expect((weatherButton(wrapper)!.element as HTMLButtonElement).disabled).toBe(true)
    await wrapper.get('#flight-weather').setValue('Edited while pending')
    expect((wrapper.get('#flight-weather').element as HTMLInputElement).disabled).toBe(false)
    expect((wrapper.get('#flight-weather').element as HTMLInputElement).value).toBe('Edited while pending')
    ;(wrapper.get('#flight-event').element as HTMLInputElement).focus()
    pending.resolve(availableSuggestion)
    await flushPromises()

    expect((weatherButton(wrapper)!.element as HTMLButtonElement).disabled).toBe(false)
    expect((wrapper.get('#flight-temperature').element as HTMLInputElement).value).toBe('12.3')
    expect((wrapper.get('#flight-wind-speed').element as HTMLInputElement).value).toBe('4.1')
    expect((wrapper.get('#flight-wind-gust').element as HTMLInputElement).value).toBe('')
    expect((wrapper.get('#flight-wind-direction').element as HTMLInputElement).value).toBe('0')
    expect((wrapper.get('#flight-air-pressure').element as HTMLInputElement).value).toBe('1013.3')
    expect((wrapper.get('#flight-humidity').element as HTMLInputElement).value).toBe('55.6')
    expect((wrapper.get('#flight-sun-duration').element as HTMLInputElement).value).toBe('124')
    expect((wrapper.get('#flight-weather-category').element as HTMLSelectElement).value).toBe('CLOUDY')
    expect((wrapper.get('#flight-weather').element as HTMLInputElement).value).toBe('Edited while pending')
    expect((wrapper.get('#flight-event').element as HTMLInputElement).value).toBe('Original event')
    expect((wrapper.get('#flight-purpose').element as HTMLSelectElement).value).toBe('TRAINING')
    expect((wrapper.get('#flight-energy-used').element as HTMLInputElement).value).toBe('45.5')
    expect(wrapper.text()).toContain('Weather suggestion from Station One. You can edit the values before saving.')
    expect(document.activeElement).toBe(weatherButton(wrapper)!.element)
  })

  it('ignores a stale response after the airfield or takeoff time changes', async () => {
    for (const field of ['#flight-airfield', '#flight-takeoff']) {
      const wrapper = trackedMount()
      await flushPromises()
      await chooseFlightOptions(wrapper)
      await wrapper.get('#flight-takeoff').setValue(takeoffInput)
      await wrapper.get('#flight-temperature').setValue('1')
      const pending = deferredSuggestion()
      await weatherButton(wrapper)!.trigger('click')
      await flushPromises()
      await wrapper.get(field).setValue(field === '#flight-airfield' ? '10' : '2026-01-03T10:15')
      pending.resolve(availableSuggestion)
      await flushPromises()
      expect((wrapper.get('#flight-temperature').element as HTMLInputElement).value, field).toBe('1')
      expect(wrapper.text(), field).not.toContain('Weather suggestion from Station One.')
      wrapper.unmount()
      mounted.splice(mounted.indexOf(wrapper), 1)
    }
  })

  it('ignores a stale response after the form target closes or unmounts', async () => {
    const wrapper = trackedMount()
    await flushPromises()
    await chooseFlightOptions(wrapper)
    await wrapper.get('#flight-takeoff').setValue(takeoffInput)
    await wrapper.get('#flight-temperature').setValue('1')
    const pending = deferredSuggestion()
    await weatherButton(wrapper)!.trigger('click')
    await flushPromises()
    await wrapper.setProps({ open: false })
    pending.resolve(availableSuggestion)
    await flushPromises()
    await wrapper.setProps({ open: true })
    await flushPromises()
    await chooseFlightOptions(wrapper)
    await wrapper.get('#flight-takeoff').setValue(takeoffInput)
    expect((wrapper.get('#flight-temperature').element as HTMLInputElement).value).toBe('')
    expect(wrapper.text()).not.toContain('Weather suggestion from Station One.')

    const second = deferredSuggestion()
    await weatherButton(wrapper)!.trigger('click')
    await flushPromises()
    wrapper.unmount()
    mounted.splice(mounted.indexOf(wrapper), 1)
    second.resolve(availableSuggestion)
    await flushPromises()
  })

  it('leaves the draft unchanged and shows the stated messages for unavailable and failed responses', async () => {
    const wrapper = trackedMount()
    await flushPromises()
    await chooseFlightOptions(wrapper)
    await wrapper.get('#flight-takeoff').setValue(takeoffInput)
    await wrapper.get('#flight-weather').setValue('Clear skies')
    await wrapper.get('#flight-temperature').setValue('1')
    await wrapper.get('#flight-wind-speed').setValue('2')
    await wrapper.get('#flight-wind-gust').setValue('3')
    await wrapper.get('#flight-wind-direction').setValue('4')
    await wrapper.get('#flight-air-pressure').setValue('5')
    await wrapper.get('#flight-humidity').setValue('6')
    await wrapper.get('#flight-sun-duration').setValue('7')
    await wrapper.get('#flight-weather-category').setValue('SUNNY')

    mocks.suggestion.mockResolvedValueOnce(unavailableSuggestion)
    await weatherButton(wrapper)!.trigger('click')
    await flushPromises()
    expect((wrapper.get('#flight-temperature').element as HTMLInputElement).value).toBe('1')
    expect((wrapper.get('#flight-wind-speed').element as HTMLInputElement).value).toBe('2')
    expect((wrapper.get('#flight-wind-gust').element as HTMLInputElement).value).toBe('3')
    expect((wrapper.get('#flight-wind-direction').element as HTMLInputElement).value).toBe('4')
    expect((wrapper.get('#flight-air-pressure').element as HTMLInputElement).value).toBe('5')
    expect((wrapper.get('#flight-humidity').element as HTMLInputElement).value).toBe('6')
    expect((wrapper.get('#flight-sun-duration').element as HTMLInputElement).value).toBe('7')
    expect((wrapper.get('#flight-weather-category').element as HTMLSelectElement).value).toBe('SUNNY')
    expect(wrapper.text()).toContain(WEATHER_SUGGESTION_UNAVAILABLE_MESSAGE)

    mocks.suggestion.mockRejectedValueOnce(new ApiError(503, 'Weather provider unavailable'))
    await weatherButton(wrapper)!.trigger('click')
    await flushPromises()
    expect((wrapper.get('#flight-temperature').element as HTMLInputElement).value).toBe('1')
    expect((wrapper.get('#flight-air-pressure').element as HTMLInputElement).value).toBe('5')
    expect((wrapper.get('#flight-weather-category').element as HTMLSelectElement).value).toBe('SUNNY')
    expect((wrapper.get('#flight-weather').element as HTMLInputElement).value).toBe('Clear skies')
    expect(wrapper.find('.weather-suggestion [role="alert"]').text()).toContain('Weather provider unavailable')
  })

  it('saves the overwritten suggested draft values in one POST /api/flights', async () => {
    mocks.suggestion.mockResolvedValueOnce(availableSuggestion)
    const wrapper = trackedMount()
    await flushPromises()
    await chooseFlightOptions(wrapper)
    await wrapper.get('#flight-takeoff').setValue(takeoffInput)
    await wrapper.get('#flight-weather').setValue('Clear skies')
    await weatherButton(wrapper)!.trigger('click')
    await flushPromises()
    await wrapper.get('#flight-temperature').setValue('15.5')
    await wrapper.get('#flight-wind-speed').setValue('5')
    await wrapper.get('#flight-wind-direction').setValue('180')
    await wrapper.get('#flight-air-pressure').setValue('1000.5')
    await wrapper.get('#flight-humidity').setValue('60')
    await wrapper.get('#flight-sun-duration').setValue('90')
    await wrapper.get('#flight-weather-category').setValue('FOG')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(mocks.suggestion).toHaveBeenCalledTimes(1)
    expect(mocks.createFlight).toHaveBeenCalledTimes(1)
    expect(mocks.createFlight.mock.calls[0][0]).toMatchObject({
      pilotId: 3, modelId: 7, airfieldId: 9,
      weather: 'Clear skies', temperatureCelsius: 15.5, windSpeedKmh: 5, windGustKmh: null,
      windDirectionDegrees: 180, airPressureHpa: 1000.5, humidityPercent: 60, sunDurationSeconds: 90,
      weatherCategory: 'FOG',
    })
  })

  it('shows the Weather category select options and saves the chosen value or null', async () => {
    const wrapper = trackedMount()
    await flushPromises()
    await chooseFlightOptions(wrapper)
    await wrapper.get('#flight-takeoff').setValue(takeoffInput)
    const select = wrapper.get('#flight-weather-category')
    expect(select.element.tagName).toBe('SELECT')
    const options = select.findAll('option').map((option) => [
      option.text(), (option.element as HTMLOptionElement).value,
    ])
    expect(options).toEqual([
      ['Not recorded', ''],
      ['Sunny', 'SUNNY'],
      ['Cloudy', 'CLOUDY'],
      ['Very cloudy', 'VERY_CLOUDY'],
      ['Fog', 'FOG'],
    ])
    expect((select.element as HTMLSelectElement).value).toBe('')
    await select.setValue('VERY_CLOUDY')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createFlight).toHaveBeenLastCalledWith(
      expect.objectContaining({ weatherCategory: 'VERY_CLOUDY' }),
    )

    const second = trackedMount()
    await flushPromises()
    await chooseFlightOptions(second)
    await second.get('#flight-takeoff').setValue(takeoffInput)
    await second.get('#flight-weather-category').setValue('')
    await second.get('form').trigger('submit')
    await flushPromises()
    expect(mocks.createFlight).toHaveBeenLastCalledWith(
      expect.objectContaining({ weatherCategory: null }),
    )
  })

  it('fills a category-only suggestion and uses the SYNOP station name in the message', async () => {
    mocks.suggestion.mockResolvedValueOnce(categoryOnlySuggestion)
    const wrapper = trackedMount()
    await flushPromises()
    await chooseFlightOptions(wrapper)
    await wrapper.get('#flight-takeoff').setValue(takeoffInput)
    await weatherButton(wrapper)!.trigger('click')
    await flushPromises()
    expect((wrapper.get('#flight-weather-category').element as HTMLSelectElement).value).toBe('FOG')
    expect((wrapper.get('#flight-temperature').element as HTMLInputElement).value).toBe('')
    expect(wrapper.text()).toContain(
      'Weather suggestion from Synop Fog Station. You can edit the values before saving.',
    )
  })
})
