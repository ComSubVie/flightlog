import { describe, expect, expectTypeOf, it } from 'vitest'
import type { components } from './schema'
import type { LoginRequest, PilotRequest } from './types'

type Schemas = components['schemas']
type OptionalKeys<T> = { [K in keyof T]-?: object extends Pick<T, K> ? K : never }[keyof T]

describe('generated response contract types', () => {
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
})
