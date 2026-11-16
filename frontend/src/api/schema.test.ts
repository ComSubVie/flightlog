import { describe, expect, expectTypeOf, it } from 'vitest'
import type { components, paths } from './schema'
import type { LoginRequest, PilotRequest } from './types'

type Schemas = components['schemas']
type OptionalKeys<T> = { [K in keyof T]-?: object extends Pick<T, K> ? K : never }[keyof T]
type PilotListOperation = paths['/api/pilots']['get']
type PilotCreateOperation = paths['/api/pilots']['post']
type CompatibilityGuideRequest = Schemas['BatteryCompatibilityRequest']
type CompatibilityGuideResponse = Schemas['BatteryCompatibilityResponse']
type ModelUpdateRequest = Schemas['ModelUpdateRequest']
type ModelRequest = Schemas['ModelRequest']
type ModelResponse = Schemas['ModelResponse']
type BatteryRequest = Schemas['BatteryRequest']
type BatteryResponse = Schemas['BatteryResponse']
type FlightRequest = Schemas['FlightRequest']
type FlightResponse = Schemas['FlightResponse']

describe('generated response contract types', () => {
  it('keeps pilot-list and restricted pilot-create operation types accurate', () => {
    expectTypeOf<keyof PilotListOperation['responses']>().toEqualTypeOf<200 | 400 | 401>()
    expectTypeOf<PilotListOperation['responses']['200']['content']['application/json']>()
      .toEqualTypeOf<Schemas['PageResponsePilotResponse']>()
    expectTypeOf<NonNullable<PilotListOperation['parameters']['query']>>()
      .toEqualTypeOf<{ page?: number; size?: number }>()

    expectTypeOf<PilotCreateOperation['responses']['403']['content']['application/json']>()
      .toEqualTypeOf<Schemas['ApiErrorResponse']>()
    expectTypeOf<PilotCreateOperation['responses']['201']['content']['application/json']>()
      .toEqualTypeOf<Schemas['PilotResponse']>()
    expectTypeOf<PilotCreateOperation['requestBody']['content']['application/json']>()
      .toEqualTypeOf<Schemas['PilotRequest']>()
  })

  it('marks always-present ApiErrorResponse fields as non-optional', () => {
    expectTypeOf<OptionalKeys<Schemas['ApiErrorResponse']>>().toEqualTypeOf<never>()
    expectTypeOf<Schemas['ApiErrorResponse']['fieldErrors']>().toEqualTypeOf<{ [key: string]: string }>()
  })

  it('keeps nullable PilotResponse values required but nullable', () => {
    expectTypeOf<OptionalKeys<Schemas['PilotResponse']>>().toEqualTypeOf<never>()
    expectTypeOf<Schemas['PilotResponse']['description']>().toEqualTypeOf<string | null>()
    expectTypeOf<Schemas['PilotResponse']['registration']>().toEqualTypeOf<string | null>()
    expectTypeOf<Schemas['PilotResponse']['name']>().toEqualTypeOf<string>()
  })

  it('marks paginated response fields as non-optional', () => {
    expectTypeOf<OptionalKeys<Schemas['PageResponsePilotResponse']>>().toEqualTypeOf<never>()
    expectTypeOf<Schemas['PageResponsePilotResponse']['totalElements']>().toEqualTypeOf<number>()
  })

  it('keeps request optionality unchanged', () => {
    expectTypeOf<OptionalKeys<PilotRequest>>().toEqualTypeOf<'description' | 'registration'>()
    expectTypeOf<OptionalKeys<LoginRequest>>().toEqualTypeOf<never>()
    expect(true).toBe(true)
  })

  it('types optional-nullable compatibility requests and required-nullable responses exactly', () => {
    expectTypeOf<OptionalKeys<CompatibilityGuideRequest>>()
      .toEqualTypeOf<'minCells' | 'maxCells' | 'minCapacity' | 'maxCapacity' | 'minWeightGrams' | 'maxWeightGrams'>()
    expectTypeOf<CompatibilityGuideRequest['minCells']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<CompatibilityGuideRequest['minWeightGrams']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<OptionalKeys<ModelRequest>>().toEqualTypeOf<'batteryCompatibility' | 'buildDate'>()
    expectTypeOf<ModelRequest['batteryCompatibility']>()
      .toEqualTypeOf<CompatibilityGuideRequest | null | undefined>()
    expectTypeOf<OptionalKeys<ModelUpdateRequest>>().toEqualTypeOf<'batteryCompatibility' | 'buildDate'>()
    expectTypeOf<ModelUpdateRequest['batteryCompatibility']>()
      .toEqualTypeOf<CompatibilityGuideRequest | null | undefined>()
    expectTypeOf<OptionalKeys<ModelResponse>>().toEqualTypeOf<never>()
    expectTypeOf<ModelResponse['batteryCompatibility']>().toEqualTypeOf<CompatibilityGuideResponse | null>()
    expectTypeOf<OptionalKeys<CompatibilityGuideResponse>>().toEqualTypeOf<never>()
    expectTypeOf<CompatibilityGuideResponse['maxWeightGrams']>().toEqualTypeOf<number | null>()
    expectTypeOf<BatteryRequest['weightGrams']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<BatteryResponse['weightGrams']>().toEqualTypeOf<number | null>()
    expectTypeOf<FlightRequest['batteryConnectionMode']>()
      .toEqualTypeOf<'SERIES' | 'PARALLEL' | null | undefined>()
    expectTypeOf<FlightResponse['batteryConnectionMode']>().toEqualTypeOf<'SERIES' | 'PARALLEL' | null>()
  })
})
