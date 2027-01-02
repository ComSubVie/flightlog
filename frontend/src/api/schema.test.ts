import { afterAll, beforeAll, describe, expect, expectTypeOf, it, vi } from 'vitest'
import { execFileSync } from 'node:child_process'
import { mkdtempSync, readFileSync, rmSync } from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import { createRequire } from 'node:module'
import type { components, paths } from './schema'
import type {
  AirfieldListQuery, AirfieldRequest, AirfieldResponse, BatteryHealthStatus, BatteryHealthSummaryResponse,
  BatteryHealthTrend, BatteryListQuery, FlightDayListQuery, FlightDayResponse, FlightFilters, FlightListQuery,
  LoginRequest, ModelListQuery, PilotRequest, SavedViewKind, SavedViewListQuery, SavedViewRequest,
  SavedViewResponse, ThemePreference, UserPreferencesRequest, UserPreferencesResponse,
} from './types'

const requireFromFrontend = createRequire(`${process.cwd()}/package.json`)
const yaml = requireFromFrontend('js-yaml') as {
  load: (source: string) => unknown
}
const Ajv = requireFromFrontend('@redocly/ajv') as new (options: { strict: boolean }) => {
  compile: (schema: unknown) => (value: unknown) => boolean
  addSchema: (schema: unknown) => void
  addFormat: (
    name: string,
    format:
      | ((value: string) => boolean)
      | { type: 'number'; validate: (value: number) => boolean },
  ) => void
}
type OpenApiSchema = {
  properties?: Record<string, unknown>
  required?: string[]
}
type OpenApiMediaType = { schema?: Record<string, unknown> }
type OpenApiOperation = {
  parameters: Array<{
    name: string; in: string; required: boolean; description?: string; schema: Record<string, unknown>
  }>
  requestBody?: { content?: Record<string, OpenApiMediaType> }
  responses: Record<string, { content?: Record<string, OpenApiMediaType> }>
  operationId?: string
  summary?: string
  description?: string
  tags?: string[]
  security?: Array<Record<string, unknown>>
}
type OpenApiDocument = {
  components: { schemas: Record<string, OpenApiSchema> }
  paths: Record<string, Record<string, OpenApiOperation>>
  $id?: string
}
const contractId = 'https://flightlog.test/openapi.json'
const openApi = yaml.load(readFileSync('../contracts/openapi.yaml', 'utf8')) as OpenApiDocument
const generatedSchemaFormatWarnings: string[] = []
const negativeControlFormatWarnings: string[] = []
let capturingNegativeControl = false
const originalWarn = console.warn.bind(console)

function isValidDate(value: string) {
  if (typeof value !== 'string') return false
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value)
  if (!match) return false

  const [, yearText, monthText, dayText] = match
  const year = Number(yearText)
  const month = Number(monthText)
  const day = Number(dayText)
  if (year < 1 || month < 1 || month > 12) return false

  const leapYear = year % 4 === 0 && (year % 100 !== 0 || year % 400 === 0)
  const daysInMonth = [31, leapYear ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31]
  return day >= 1 && day <= daysInMonth[month - 1]
}

function isValidDateTime(value: string) {
  if (typeof value !== 'string') return false
  const match = /^(\d{4})-(\d{2})-(\d{2})[Tt](\d{2}):(\d{2}):(\d{2})(?:\.(\d+))?([Zz]|([+-])(\d{2}):(\d{2}))$/
    .exec(value)
  if (!match || !isValidDate(`${match[1]}-${match[2]}-${match[3]}`)) return false

  const hour = Number(match[4])
  const minute = Number(match[5])
  const second = Number(match[6])
  if (hour > 23 || minute > 59 || second > 60) return false
  if (match[8].toUpperCase() === 'Z') return true

  const offsetHour = Number(match[10])
  const offsetMinute = Number(match[11])
  return offsetHour <= 23 && offsetMinute <= 59
}

function isIntegerInRange(value: number, minimum: number, maximumExclusive: number) {
  return Number.isInteger(value) &&
    value >= minimum &&
    value < maximumExclusive
}

function isValidUri(value: string) {
  try {
    new URL(value)
    return true
  } catch {
    return false
  }
}

function isValidEmail(value: string) {
  return /^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(value)
}

function compileGeneratedSchema(schema: unknown) {
  const validator = new Ajv({ strict: false })
  validator.addFormat('binary', () => true)
  validator.addFormat('date', isValidDate)
  validator.addFormat('date-time', isValidDateTime)
  validator.addFormat('double', { type: 'number', validate: () => true })
  validator.addFormat('email', isValidEmail)
  validator.addFormat('int32', {
    type: 'number',
    validate: (value) => isIntegerInRange(value, -(2 ** 31), 2 ** 31),
  })
  validator.addFormat('int64', {
    type: 'number',
    validate: (value) => isIntegerInRange(value, -(2 ** 63), 2 ** 63),
  })
  validator.addFormat('uri', isValidUri)
  validator.addSchema({ ...openApi, $id: contractId })
  return validator.compile(schema)
}

function validateProperty(schemaName: string, field: string) {
  const schema = openApi.components.schemas[schemaName].properties?.[field]
  if (!schema) throw new Error(`Missing generated schema ${schemaName}.${field}`)
  return compileGeneratedSchema(schema)
}

function validateComponent(schemaName: string) {
  return compileGeneratedSchema({ $ref: `${contractId}#/components/schemas/${schemaName}` })
}

type Schemas = components['schemas']
type OptionalKeys<T> = { [K in keyof T]-?: object extends Pick<T, K> ? K : never }[keyof T]
type PilotListOperation = paths['/api/pilots']['get']
type PilotCreateOperation = paths['/api/pilots']['post']
type CompatibilityGuideRequest = Schemas['BatteryCompatibilityRequest']
type CompatibilityGuideResponse = Schemas['BatteryCompatibilityResponse']
type ModelUpdateRequest = Schemas['ModelUpdateRequest']
type ModelRequest = Schemas['ModelRequest']
type ModelResponse = Schemas['ModelResponse']
type ModelRecord = Schemas['ModelRecord']
type BatteryRequest = Schemas['BatteryRequest']
type BatteryUpdateRequest = Schemas['BatteryUpdateRequest']
type BatteryPilotRequest = Schemas['BatteryPilotRequest']
type BatteryPilotResponse = Schemas['BatteryPilotResponse']
type BatteryResponse = Schemas['BatteryResponse']
type ChargeResponse = Schemas['ChargeResponse']
type BatteryImportPreviewResponse = Schemas['BatteryImportPreviewResponse']
type BatteryImportResponse = Schemas['BatteryImportResponse']
type FlightRequest = Schemas['FlightRequest']
type FlightResponse = Schemas['FlightResponse']
type FlightContextField = 'purpose' | 'weather' | 'temperatureCelsius' | 'windSpeedKmh' | 'windGustKmh'
  | 'windDirectionDegrees' | 'airPressureHpa' | 'humidityPercent' | 'sunDurationSeconds'
  | 'weatherCategory' | 'energyUsedWh' | 'fuelUsedMl' | 'motorRunTimeSeconds'
type FlightImportPreviewResponse = Schemas['FlightImportPreviewResponse']
type FlightImportScope = Schemas['FlightImportScope']
type SearchResponseSchema = Schemas['SearchResponse']
type SearchResultResponseSchema = Schemas['SearchResultResponse']

describe('generated response contract types', () => {
  beforeAll(() => {
    vi.spyOn(console, 'warn').mockImplementation((...args) => {
      const message = args.map(String).join(' ')
      if (/unknown format/i.test(message)) {
        const warnings = capturingNegativeControl
          ? negativeControlFormatWarnings
          : generatedSchemaFormatWarnings
        warnings.push(message)
        return
      }
      originalWarn(...args)
    })
  })

  afterAll(() => {
    const warnings = [...generatedSchemaFormatWarnings]
    vi.restoreAllMocks()
    expect(warnings, 'unknown-format warnings from generated-schema compilations').toEqual([])
  })

  it('validates registered OpenAPI formats without unknown-format warnings', () => {
    const purchaseDate = validateProperty('BatteryResponse', 'purchaseDate')
    expect(purchaseDate('2024-02-29')).toBe(true)
    expect(purchaseDate('2025-02-29')).toBe(false)
    expect(purchaseDate('2025-13-01')).toBe(false)

    const timestamp = validateProperty('ApiErrorResponse', 'timestamp')
    expect(timestamp('2025-03-08T14:30:00Z')).toBe(true)
    expect(timestamp('2025-03-08T14:30:00.123+05:30')).toBe(true)
    expect(timestamp('2025-02-29T14:30:00Z')).toBe(false)
    expect(timestamp('2025-03-08T25:30:00Z')).toBe(false)
    expect(timestamp('2025-03-08T14:30:00')).toBe(false)

    const status = validateProperty('ApiErrorResponse', 'status')
    expect(status(200)).toBe(true)
    expect(status(2_147_483_647)).toBe(true)
    expect(status(-2_147_483_648)).toBe(true)
    expect(status(2_147_483_648)).toBe(false)
    expect(status(-2_147_483_649)).toBe(false)
    expect(status(1.5)).toBe(false)

    const comments = openApi.paths['/api/{entityType}/{entityId}/comments'].get
    const idSchema = comments.parameters.find((parameter) => parameter.name === 'entityId')?.schema
    const pageSchema = comments.parameters.find((parameter) => parameter.name === 'page')?.schema
    const sizeSchema = comments.parameters.find((parameter) => parameter.name === 'size')?.schema
    expect(idSchema).toMatchObject({ type: 'integer', format: 'int64' })
    expect(pageSchema).toMatchObject({ type: 'integer', format: 'int32', minimum: 0 })
    expect(sizeSchema).toMatchObject({ type: 'integer', format: 'int32', minimum: 1, maximum: 100 })

    const entityId = compileGeneratedSchema(idSchema)
    expect(entityId(1)).toBe(true)
    expect(entityId(2 ** 62)).toBe(true)
    expect(entityId(-(2 ** 63))).toBe(true)
    expect(entityId(2 ** 63)).toBe(false)
    expect(entityId(-(2 ** 63) - 2_048)).toBe(false)
    expect(entityId(1.5)).toBe(false)

    const page = compileGeneratedSchema(pageSchema)
    const size = compileGeneratedSchema(sizeSchema)
    expect(page(0)).toBe(true)
    expect(page(-1)).toBe(false)
    expect(size(1)).toBe(true)
    expect(size(100)).toBe(true)
    expect(size(0)).toBe(false)
    expect(size(101)).toBe(false)
  })

  it('detects an unknown-format warning with an isolated negative control', () => {
    const controlFormat = 'flightlog-ticket-unknown-format-negative-control'
    const validator = new Ajv({ strict: false })
    capturingNegativeControl = true
    try {
      validator.compile({ type: 'string', format: controlFormat })
    } finally {
      capturingNegativeControl = false
    }
    expect(negativeControlFormatWarnings.some((warning) => warning.includes(controlFormat))).toBe(true)
  })

  it('validates the generated double format without adding numeric bounds', () => {
    const latitudeSchema = openApi.components.schemas.AirfieldRequest.properties?.latitude
    expect(latitudeSchema).toMatchObject({
      type: 'number',
      format: 'double',
      minimum: -90,
      maximum: 90,
    })
    const latitude = compileGeneratedSchema(latitudeSchema)
    for (const value of [-90, 47.123456, 90]) expect(latitude(value), `latitude ${value}`).toBe(true)
    for (const value of [-90.0001, 90.0001, '47.123456']) {
      expect(latitude(value), `invalid latitude ${value}`).toBe(false)
    }
  })

  it('validates the generated nullable airfield website URI format', () => {
    const websiteSchema = openApi.components.schemas.AirfieldRequest.properties?.websiteUrl
    expect(websiteSchema).toMatchObject({
      type: ['string', 'null'],
      format: 'uri',
      description:
        'Optional absolute HTTP(S) URL with a domain-name host, no credentials. IPv4 and IPv6 hosts are rejected with 400. After surrounding-whitespace trim, a blank or null value clears the website; omission on update keeps the stored value.',
      maxLength: 2048,
      minLength: 0,
    })
    const website = compileGeneratedSchema(websiteSchema)
    expect(website('http://example.test/field')).toBe(true)
    expect(website('https://example.test/field')).toBe(true)
    expect(website(null)).toBe(true)
    expect(website('/relative/field')).toBe(false)
    expect(website('https://[invalid')).toBe(false)
    const prefix = 'https://example.test/'
    const tooLongWebsite = `${prefix}${'a'.repeat(2049 - prefix.length)}`
    expect(tooLongWebsite.length).toBe(2049)
    expect(website(tooLongWebsite)).toBe(false)
  })

  it('compiles generated binary image request and response schemas as transport metadata', () => {
    const imageUpload = openApi.paths['/api/models/{id}/image'].put
    const multipartSchema = imageUpload.requestBody?.content?.['multipart/form-data']?.schema
    expect(multipartSchema).toMatchObject({
      type: 'object',
      properties: { file: { type: 'string', format: 'binary' } },
      required: ['file'],
    })
    const upload = compileGeneratedSchema(multipartSchema)
    expect(upload({ file: 'synthetic file payload' })).toBe(true)
    expect(upload({})).toBe(false)
    expect(upload({ file: 42 })).toBe(false)

    const imageResponse = openApi.paths['/api/models/{id}/image'].get.responses['200'].content
    expect(Object.keys(imageResponse ?? {}).sort()).toEqual(['image/png', 'image/svg+xml'])
    for (const mediaType of ['image/png', 'image/svg+xml']) {
      const schema = imageResponse?.[mediaType]?.schema
      expect(schema, mediaType).toMatchObject({ type: 'string', format: 'binary' })
      const validateResponse = compileGeneratedSchema(schema)
      expect(validateResponse('synthetic image payload'), `${mediaType} string`).toBe(true)
      expect(validateResponse(42), `${mediaType} non-string`).toBe(false)
    }
  })

  it('validates required nullable backup flight connection modes', () => {
    type FlightRecord = Schemas['FlightRecord']
    expectTypeOf<FlightRecord['batteryConnectionMode']>().toEqualTypeOf<'SERIES' | 'PARALLEL' | null>()
    expect(openApi.components.schemas.FlightRecord.required).toContain('batteryConnectionMode')

    const validate = validateComponent('FlightRecord')
    const record = {
      key: 'flight-1', pilotKey: 'pilot-1', airfieldKey: 'airfield-1', modelKey: 'model-1',
      batteryKeys: [], takeoffAt: '2025-01-01T10:00:00Z', durationSeconds: 60,
      takeoffLandingCount: 1, event: null,
      purpose: null, weather: null, temperatureCelsius: null, windSpeedKmh: null, windGustKmh: null,
      windDirectionDegrees: null, airPressureHpa: null, humidityPercent: null, sunDurationSeconds: null,
      weatherCategory: null, energyUsedWh: null, fuelUsedMl: null, motorRunTimeSeconds: null,
    }
    for (const field of ['batteryConnectionMode', 'purpose', 'weather', 'temperatureCelsius', 'windSpeedKmh',
      'windGustKmh', 'windDirectionDegrees', 'airPressureHpa', 'humidityPercent', 'sunDurationSeconds',
      'weatherCategory', 'energyUsedWh', 'fuelUsedMl', 'motorRunTimeSeconds']) {
      expect(openApi.components.schemas.FlightRecord.required).toContain(field)
    }
    for (const mode of ['SERIES', 'PARALLEL', null]) {
      expect(validate({ ...record, batteryConnectionMode: mode }), `backup mode ${mode}`).toBe(true)
    }
    expect(validate({ ...record, batteryConnectionMode: 'UNKNOWN' }), 'unknown backup mode').toBe(false)
    expect(validate(record), 'missing backup mode').toBe(false)
  })

  it('validates required nullable flight-import preview scopes against the combined schema', () => {
    const schema = openApi.components.schemas.FlightImportPreviewResponse
    expect(new Set(schema.required)).toEqual(new Set(['previewToken', 'mode', 'scope', 'flights']))
    expect(Object.keys(schema.properties ?? {}).sort()).toEqual(['flights', 'mode', 'previewToken', 'scope'])
    expect(schema.properties?.mode).toMatchObject({ type: 'string', enum: ['merge', 'replace'] })
    expect(openApi.components.schemas.FlightImportScope.required).toEqual(['pilotKeys'])
    expect(Object.keys(openApi.components.schemas.FlightImportScope.properties ?? {}).sort())
      .toEqual(['fromDate', 'pilotKeys', 'toDate'])
    expectTypeOf<OptionalKeys<FlightImportPreviewResponse>>().toEqualTypeOf<never>()
    expectTypeOf<FlightImportPreviewResponse['mode']>().toEqualTypeOf<'merge' | 'replace'>()
    expectTypeOf<FlightImportPreviewResponse['scope']>().toEqualTypeOf<FlightImportScope | null>()

    const validate = validateComponent('FlightImportPreviewResponse')
    const response = {
      previewToken: 'synthetic-preview-token',
      mode: 'merge',
      scope: null,
      flights: { create: 0, update: 0, noOp: 0, remove: 0 },
    }
    expect(validate(response), 'merge response with null scope').toBe(true)
    expect(validate({
      ...response,
      mode: 'replace',
      scope: {
        pilotKeys: ['synthetic-pilot-key'],
        fromDate: '2026-03-01',
        toDate: '2026-03-31',
      },
    }), 'replace response with a valid scope object').toBe(true)
    expect(validate({ ...response, mode: 'unknown' }), 'reject unknown mode').toBe(false)
    expect(validate({ ...response, mode: null }), 'reject null mode').toBe(false)
    const missingMode = { ...response } as Partial<typeof response>
    delete missingMode.mode
    expect(validate(missingMode), 'reject response without required mode').toBe(false)
    for (const invalidScope of ['not-an-object', 1, [], {}]) {
      expect(validate({ ...response, scope: invalidScope }), `reject scope ${JSON.stringify(invalidScope)}`)
        .toBe(false)
    }
    const missingScope = { ...response } as Partial<typeof response>
    delete missingScope.scope
    expect(validate(missingScope), 'reject response without required scope').toBe(false)
  })

  it('describes the complete nullable battery contract', () => {
    const optional = ['cRating', 'chargeCRating', 'maxDischargeCRating', 'manufacturer',
      'batteryType', 'cycles', 'purchaseDate', 'weightGrams']
    const common = ['name', 'cellCount', 'capacity', ...optional]
    for (const [name, properties, required] of [
      ['BatteryRequest', ['pilotId', ...common], ['pilotId', 'name', 'cellCount', 'capacity']],
      ['BatteryUpdateRequest', common, ['name', 'cellCount', 'capacity']],
      ['BatteryResponse', ['id', 'pilots', ...common, 'status', 'health'], ['id', 'pilots', ...common, 'status', 'health']],
      ['BatteryRecord', ['key', 'pilotKeys', ...common, 'status'], ['key', 'pilotKeys', ...common, 'status']],
    ] as Array<[string, string[], string[]]>) {
      const schema = openApi.components.schemas[name]
      expect(Object.keys(schema.properties ?? {}).sort(), name).toEqual([...properties].sort())
      expect([...(schema.required ?? [])].sort(), name).toEqual([...required].sort())
      for (const field of optional) {
        expect(validateProperty(name, field)(null), `${name}.${field}`).toBe(true)
      }
      for (const field of properties.filter((key) => !optional.includes(key)
        && !(name === 'BatteryResponse' && (key === 'pilots' || key === 'health')))) {
        expect(validateProperty(name, field)(null), `${name}.${field}`).toBe(false)
      }
      for (const rating of ['cRating', 'chargeCRating', 'maxDischargeCRating']) {
        const validate = validateProperty(name, rating)
        expect(validate(0.01)).toBe(true)
        expect(validate(0)).toBe(false)
        expect(validate(-1)).toBe(false)
      }
      const cycles = validateProperty(name, 'cycles')
      for (const valid of [0, 7, 2_147_483_647]) expect(cycles(valid)).toBe(true)
      for (const invalid of [-1, 1.5, 2_147_483_648]) expect(cycles(invalid)).toBe(false)
      for (const text of ['manufacturer', 'batteryType']) {
        const property = schema.properties?.[text] as Record<string, unknown>
        expect(property.enum).toBeUndefined()
        expect(property.maxLength).toBeUndefined()
      }
      expect(schema.properties?.purchaseDate).toMatchObject({ format: 'date' })
    }
    expectTypeOf<OptionalKeys<BatteryRequest>>().toEqualTypeOf<
      'cRating' | 'chargeCRating' | 'maxDischargeCRating' | 'manufacturer' |
      'batteryType' | 'cycles' | 'purchaseDate' | 'weightGrams'
    >()
    expectTypeOf<OptionalKeys<BatteryUpdateRequest>>().toEqualTypeOf<
      'cRating' | 'chargeCRating' | 'maxDischargeCRating' | 'manufacturer' |
      'batteryType' | 'cycles' | 'purchaseDate' | 'weightGrams'
    >()
    expectTypeOf<keyof BatteryUpdateRequest>().not.toEqualTypeOf<'pilotId'>()
    expectTypeOf<OptionalKeys<BatteryResponse>>().toEqualTypeOf<never>()
    expectTypeOf<OptionalKeys<Schemas['BatteryRecord']>>().toEqualTypeOf<never>()
    expectTypeOf<BatteryRequest['cycles']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<BatteryResponse['cycles']>().toEqualTypeOf<number | null>()
    expectTypeOf<BatteryPilotRequest>().toEqualTypeOf<{ pilotId: number }>()
    expectTypeOf<BatteryPilotResponse>().toEqualTypeOf<{ id: number; name: string }>()
    expectTypeOf<BatteryResponse['pilots']>().toEqualTypeOf<BatteryPilotResponse[]>()
    expectTypeOf<BatteryResponse['health']>().toEqualTypeOf<BatteryHealthSummaryResponse>()
    expectTypeOf<BatteryHealthSummaryResponse>().toEqualTypeOf<Schemas['BatteryHealthSummaryResponse']>()
    expectTypeOf<BatteryHealthStatus>().toEqualTypeOf<'GOOD' | 'FAIR' | 'POOR' | 'UNKNOWN'>()
    expectTypeOf<BatteryHealthTrend>().toEqualTypeOf<'IMPROVING' | 'STABLE' | 'DECLINING' | 'UNKNOWN'>()
    expectTypeOf<Schemas['BatteryRecord']['pilotKeys']>().toEqualTypeOf<string[]>()
  })

  it('documents the optional battery list name query alongside page and size', () => {
    const operation = openApi.paths['/api/batteries'].get
    expect(operation?.parameters.map((parameter) => [parameter.name, parameter.in, parameter.required]))
      .toEqual([['page', 'query', false], ['size', 'query', false], ['name', 'query', false],
        ['sort', 'query', false], ['order', 'query', false]])
    const nameParameter = operation?.parameters.find((parameter) => parameter.name === 'name')
    expect(nameParameter?.schema).toMatchObject({ type: 'string' })
    expect(nameParameter?.schema).not.toHaveProperty('nullable')
    expect(operation?.responses?.['200']?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/PageResponseBatteryResponse' })
    for (const status of ['400', '401']) {
      expect(operation?.responses?.[status]?.content?.['application/json']?.schema)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    expectTypeOf<NonNullable<paths['/api/batteries']['get']['parameters']['query']>>()
      .toEqualTypeOf<BatteryListQuery>()
    expectTypeOf<BatteryListQuery>()
      .toEqualTypeOf<{
        page?: number; size?: number; name?: string;
        sort?: 'name' | 'cellCount' | 'capacity' | 'cycles' | 'healthScore' | 'status';
        order?: 'asc' | 'desc';
      }>()
  })

  it('documents flights, batteries, and airfields list sorting parameters and tracked declarations', () => {
    const expected = [
      {
        path: '/api/flights',
        names: ['pilotId', 'modelId', 'airfieldId', 'batteryId', 'search', 'fromDate', 'toDate', 'page', 'size',
          'sort', 'order'],
        keys: ['pilotName', 'modelName', 'takeoffAt', 'durationSeconds', 'takeoffLandingCount'],
      },
      {
        path: '/api/batteries',
        names: ['page', 'size', 'name', 'sort', 'order'],
        keys: ['name', 'cellCount', 'capacity', 'cycles', 'healthScore', 'status'],
      },
      {
        path: '/api/airfields',
        names: ['page', 'size', 'pilotId', 'search', 'sort', 'order'],
        keys: ['name', 'latitude', 'longitude', 'elevationMeters', 'visibility', 'madbId', 'flightCount',
          'lastFlightDate'],
      },
    ] as const
    for (const { path, names, keys } of expected) {
      const operation = openApi.paths[path].get
      expect(operation?.parameters.map((parameter) => parameter.name), path).toEqual([...names])
      for (const parameter of operation?.parameters ?? []) {
        expect(parameter.in, `${path} ${parameter.name}`).toBe('query')
        expect(parameter.required, `${path} ${parameter.name}`).toBe(false)
      }
      const parameters = new Map((operation?.parameters ?? []).map((parameter) => [parameter.name, parameter]))
      const sort = parameters.get('sort')!
      expect(sort.schema, `${path} sort schema`).toMatchObject({ type: 'string', enum: [...keys] })
      expect(sort.schema, `${path} sort schema`).not.toHaveProperty('format')
      expect(sort.description, `${path} sort description`).toMatch(/\S/u)
      for (const key of keys) expect(sort.description, `${path} sort description`).toContain(key)
      for (const pattern of [/trim/u, /empty/u, /whitespace-only/u, /default/u, /case-sensitive/u, /400/u]) {
        expect(sort.description, `${path} sort description`).toMatch(pattern)
      }
      const order = parameters.get('order')!
      expect(order.schema, `${path} order schema`).toMatchObject({
        type: 'string', enum: ['asc', 'desc'],
      })
      expect(order.schema, `${path} order schema`).not.toHaveProperty('format')
      expect(order.description, `${path} order description`).toMatch(/\S/u)
      for (const pattern of [/trim/u, /empty/u, /whitespace-only/u, /default/u, /case-sensitive/u, /400/u]) {
        expect(order.description, `${path} order description`).toMatch(pattern)
      }
    }
    expectTypeOf<FlightListQuery>().toEqualTypeOf<NonNullable<FlightFilters>>()
    expectTypeOf<FlightListQuery>().toEqualTypeOf<{
      pilotId?: number; modelId?: number; airfieldId?: number; batteryId?: number; search?: string;
      fromDate?: string; toDate?: string; page?: number; size?: number;
      sort?: 'pilotName' | 'modelName' | 'takeoffAt' | 'durationSeconds' | 'takeoffLandingCount';
      order?: 'asc' | 'desc';
    }>()
    expectTypeOf<AirfieldListQuery>().toEqualTypeOf<NonNullable<paths['/api/airfields']['get']['parameters']['query']>>()
    expectTypeOf<AirfieldListQuery>().toEqualTypeOf<{
      page?: number; size?: number; pilotId?: number; search?: string;
      sort?: 'name' | 'latitude' | 'longitude' | 'elevationMeters' | 'visibility' | 'madbId' | 'flightCount'
        | 'lastFlightDate';
      order?: 'asc' | 'desc';
    }>()
    const tracked = readFileSync(path.resolve(process.cwd(), 'src/api/schema.d.ts'), 'utf8')
    expect(tracked).toContain(
      'sort?: "pilotName" | "modelName" | "takeoffAt" | "durationSeconds" | "takeoffLandingCount";')
    expect(tracked).toContain('sort?: "name" | "cellCount" | "capacity" | "cycles" | "healthScore" | "status";')
    expect(tracked).toContain(
      'sort?: "name" | "latitude" | "longitude" | "elevationMeters" | "visibility" | "madbId" | "flightCount" '
        + '| "lastFlightDate";')
    expect(tracked).toContain('order?: "asc" | "desc";')
    const temporaryDirectory = mkdtempSync(path.join(os.tmpdir(), 'flightlog-register-sorting-schema-repeat-'))
    try {
      const output = path.join(temporaryDirectory, 'schema.d.ts')
      execFileSync(process.execPath, [
        'node_modules/openapi-typescript/bin/cli.js',
        '../contracts/openapi.yaml',
        '--default-non-nullable', 'false',
        '-o', output,
      ], { cwd: process.cwd(), stdio: 'pipe' })
      expect(readFileSync(output, 'utf8')).toBe(tracked)
    } finally {
      rmSync(temporaryDirectory, { recursive: true, force: true })
    }
  })

  it('documents register search query parameters in exact order with string schemas and field lists', () => {
    const expected = [
      {
        path: '/api/pilots',
        names: ['page', 'size', 'search', 'sort', 'order'],
        fields: ['name', 'description', 'registration'],
      },
      {
        path: '/api/airfields',
        names: ['page', 'size', 'pilotId', 'search', 'sort', 'order'],
        fields: ['name', 'madbId'],
      },
      {
        path: '/api/flights',
        names: ['pilotId', 'modelId', 'airfieldId', 'batteryId', 'search', 'fromDate', 'toDate', 'page', 'size',
          'sort', 'order'],
        fields: ['event', 'weather', 'pilot name', 'model name', 'airfield name', 'battery name'],
      },
    ] as const
    for (const { path, names, fields } of expected) {
      const operation = openApi.paths[path].get
      expect(operation?.parameters.map((parameter) => parameter.name), path).toEqual([...names])
      const searchParameter = operation?.parameters.find((parameter) => parameter.name === 'search')
      expect(searchParameter, `${path} search parameter`).toBeDefined()
      expect(searchParameter?.in, `${path} search location`).toBe('query')
      expect(searchParameter?.required, `${path} search required`).toBe(false)
      expect(searchParameter?.schema, `${path} search schema`).toMatchObject({ type: 'string' })
      expect(searchParameter?.schema, `${path} search schema`).not.toHaveProperty('format')
      expect(searchParameter?.schema, `${path} search schema`).not.toHaveProperty('enum')
      expect(searchParameter?.schema, `${path} search schema`).not.toHaveProperty('nullable')
      const description = searchParameter?.description ?? ''
      expect(description, `${path} search description`).toMatch(/\S/u)
      for (const pattern of [/trimmed/u, /case-insensitive substring/u, /Missing, empty, or whitespace-only/u,
        /no filter/u]) {
        expect(description, `${path} search description`).toMatch(pattern)
      }
      for (const field of fields) {
        expect(description, `${path} search description names ${field}`).toContain(field)
      }
    }
    const tracked = readFileSync(path.resolve(process.cwd(), 'src/api/schema.d.ts'), 'utf8')
    expect(tracked).toContain('search?: string;')
    expect(tracked).toContain('Optional pilot search text.')
    expect(tracked).toContain('Optional airfield search text.')
    expect(tracked).toContain('Optional flight search text.')
  })

  it('documents every optional model list query parameter and the retired status enum', () => {
    const operation = openApi.paths['/api/models'].get
    expect(operation?.parameters.map((parameter) => [parameter.name, parameter.in, parameter.required]))
      .toEqual([
        ['page', 'query', false], ['size', 'query', false], ['pilotId', 'query', false],
        ['name', 'query', false], ['type', 'query', false], ['status', 'query', false],
        ['minSizeMm', 'query', false], ['maxSizeMm', 'query', false],
        ['minWeightGrams', 'query', false], ['maxWeightGrams', 'query', false],
        ['sort', 'query', false], ['order', 'query', false],
      ])
    const parameters = new Map((operation?.parameters ?? []).map((parameter) => [parameter.name, parameter]))
    for (const name of parameters.keys()) {
      expect(parameters.get(name)?.description, `${name} description`).toMatch(/\S/u)
    }
    expect(parameters.get('page')?.schema).toMatchObject({
      type: 'integer', format: 'int32', minimum: 0, default: 0,
    })
    expect(parameters.get('size')?.schema).toMatchObject({
      type: 'integer', format: 'int32', minimum: 1, maximum: 100, default: 20,
    })
    expect(parameters.get('pilotId')?.schema).toMatchObject({ type: 'integer', format: 'int64' })
    expect(parameters.get('name')?.schema).toMatchObject({ type: 'string' })
    expect(parameters.get('name')?.schema).not.toHaveProperty('nullable')
    expect(parameters.get('type')?.schema).toMatchObject({
      type: 'string', enum: ['PLANE', 'HELICOPTER', 'DRONE', 'OTHER'],
    })
    expect(parameters.get('status')?.schema).toMatchObject({
      type: 'string', enum: ['BUILDING', 'READY', 'MAINTENANCE_NEEDED', 'CRASHED', 'RETIRED'],
    })
    for (const name of ['minSizeMm', 'maxSizeMm']) {
      expect(parameters.get(name)?.schema, name).toMatchObject({
        type: 'integer', format: 'int32', minimum: 1, maximum: 2147483647,
      })
    }
    for (const name of ['minWeightGrams', 'maxWeightGrams']) {
      expect(parameters.get(name)?.schema, name).toMatchObject({
        type: 'number', minimum: 0, exclusiveMinimum: 0,
      })
      expect(parameters.get(name)?.schema, name).not.toHaveProperty('maximum')
      expect(parameters.get(name)?.schema, name).not.toHaveProperty('format')
    }
    expect(operation?.responses?.['200']?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/PageResponseModelResponse' })
    for (const status of ['400', '401']) {
      expect(operation?.responses?.[status]?.content?.['application/json']?.schema)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    expectTypeOf<ModelListQuery>().toEqualTypeOf<NonNullable<paths['/api/models']['get']['parameters']['query']>>()
    expectTypeOf<ModelListQuery>().toEqualTypeOf<{
      page?: number; size?: number; pilotId?: number; name?: string;
      type?: 'PLANE' | 'HELICOPTER' | 'DRONE' | 'OTHER';
      status?: 'BUILDING' | 'READY' | 'MAINTENANCE_NEEDED' | 'CRASHED' | 'RETIRED';
      minSizeMm?: number; maxSizeMm?: number; minWeightGrams?: number; maxWeightGrams?: number;
      sort?: 'flightCount' | 'totalDurationSeconds' | 'averageDurationSeconds' | 'usagePerPilot';
      order?: 'asc' | 'desc';
    }>()
    expectTypeOf<ModelListQuery['name']>().toEqualTypeOf<string | undefined>()
    expectTypeOf<ModelListQuery['minWeightGrams']>().toEqualTypeOf<number | undefined>()
  })

  it('documents battery pilot association endpoints and minimal pilot summaries', () => {
    expectTypeOf<Schemas['BatteryPilotRequest']>().toEqualTypeOf<{ pilotId: number }>()
    expectTypeOf<Schemas['BatteryPilotResponse']>().toEqualTypeOf<{ id: number; name: string }>()
    expect(openApi.components.schemas.BatteryResponse.properties?.pilots).toMatchObject({ type: 'array' })
    expect(Object.keys(openApi.components.schemas.BatteryPilotResponse.properties ?? {}).sort())
      .toEqual(['id', 'name'])
    expect([...(openApi.components.schemas.BatteryPilotResponse.required ?? [])].sort())
      .toEqual(['id', 'name'])

    const add = openApi.paths['/api/batteries/{id}/pilots'].post
    const remove = openApi.paths['/api/batteries/{id}/pilots/{pilotId}'].delete
    expect(add?.summary).toContain('administrator only')
    expect(add?.requestBody?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/BatteryPilotRequest' })
    expect(add?.responses?.['200']?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/BatteryResponse' })
    for (const status of ['400', '401', '403', '404']) {
      expect(add?.responses?.[status]?.content?.['application/json']?.schema)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    expect(remove?.summary).toContain('administrator only')
    for (const status of ['204', '400', '401', '403', '404', '409']) {
      expect(remove?.responses?.[status], `remove ${status}`).toBeDefined()
    }
    for (const status of ['400', '401', '403', '404', '409']) {
      expect(remove?.responses?.[status]?.content?.['application/json']?.schema)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    expect(add?.parameters?.map((parameter) => [parameter.name, parameter.required]))
      .toEqual([['id', true]])
    expect(remove?.parameters?.map((parameter) => [parameter.name, parameter.required]))
      .toEqual([['id', true], ['pilotId', true]])

    const update = openApi.paths['/api/batteries/{id}'].put
    expect(update?.requestBody?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/BatteryUpdateRequest' })
    expect(openApi.components.schemas.BatteryUpdateRequest.properties?.pilotId).toBeUndefined()
  })

  it('documents battery import operations, multipart parts, query parameters, and result schemas', () => {
    const preview = openApi.paths['/api/battery-transfers/preview'].post
    const commit = openApi.paths['/api/battery-transfers/import'].post
    expect(preview?.operationId).toBe('previewBatteryImport')
    expect(commit?.operationId).toBe('importBatteryData')
    expect(preview?.parameters.map((parameter) => [parameter.name, parameter.in, parameter.required]))
      .toEqual([['format', 'query', true], ['defaultPilotIds', 'query', true]])
    expect(commit?.parameters.map((parameter) => [parameter.name, parameter.in, parameter.required]))
      .toEqual([
        ['format', 'query', true],
        ['defaultPilotIds', 'query', true],
        ['previewToken', 'query', true],
      ])
    expect(preview?.parameters[0].schema).toMatchObject({ type: 'string', enum: ['json', 'sqlite'] })
    for (const operation of [preview, commit]) {
      const defaultPilotIds = operation?.parameters.find(
        (parameter) => parameter.name === 'defaultPilotIds',
      )
      expect(defaultPilotIds).toMatchObject({
        name: 'defaultPilotIds',
        in: 'query',
        required: true,
        description: 'Default pilot IDs; repeat for each pilot',
      })
      expect(typeof defaultPilotIds?.required).toBe('boolean')
      expect(defaultPilotIds?.schema).toEqual({
        type: 'array',
        description: 'Default pilot IDs; repeat for each pilot',
        minItems: 1,
        uniqueItems: true,
        items: {
          type: 'integer',
          format: 'int64',
          description: 'Default pilot IDs; repeat for each pilot',
          minimum: 1,
        },
      })
      expect(defaultPilotIds?.schema).not.toHaveProperty('maxItems')
      expect(defaultPilotIds?.schema.items).not.toHaveProperty('maximum')
      const validateDefaultPilotIds = compileGeneratedSchema(defaultPilotIds?.schema)
      expect(validateDefaultPilotIds([1, 2])).toBe(true)
      expect(validateDefaultPilotIds([])).toBe(false)
      expect(validateDefaultPilotIds([1, 1])).toBe(false)
      expect(validateDefaultPilotIds([0])).toBe(false)
      expect(validateDefaultPilotIds([-1])).toBe(false)

      const multipart = operation?.requestBody?.content?.['multipart/form-data']?.schema as {
        properties?: Record<string, Record<string, unknown>>
        required?: string[]
      } | undefined
      expect(multipart?.properties?.file).toMatchObject({ type: 'string', format: 'binary' })
      expect(multipart?.properties?.assignments).toEqual({
        type: 'string',
        description: 'Optional raw JSON object mapping a battery key in the file to a nonempty array of unique positive pilot IDs',
      })
      expect(multipart?.required).toEqual(['file'])
    }
    expect(preview?.responses?.['200']?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/BatteryImportPreviewResponse' })
    expect(commit?.responses?.['200']?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/BatteryImportResponse' })
    for (const status of ['400', '401', '403']) {
      expect(preview?.responses?.[status]?.content?.['application/json']?.schema)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    for (const status of ['400', '401', '403', '409']) {
      expect(commit?.responses?.[status]?.content?.['application/json']?.schema)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    expectTypeOf<BatteryImportPreviewResponse>().toEqualTypeOf<{
      previewToken: string
      counts: {
        batteries: { create: number; update: number; noOp: number }
        charges: { create: number; update: number; noOp: number }
      }
      batteries: Array<{
        key: string
        name: string
        action: 'create' | 'update' | 'noOp'
        existingPilots: Array<{ id: number; name: string }>
      }>
    }>()
    expectTypeOf<BatteryImportResponse>().toEqualTypeOf<{
      counts: {
        batteries: { create: number; update: number; noOp: number }
        charges: { create: number; update: number; noOp: number }
      }
    }>()
    expect(validateComponent('BatteryImportPreviewResponse')({
      previewToken: 'token',
      counts: {
        batteries: { create: 1, update: 2, noOp: 3 },
        charges: { create: 4, update: 5, noOp: 6 },
      },
      batteries: [{
        key: 'battery-a',
        name: 'Pack',
        action: 'create',
        existingPilots: [{ id: 1, name: 'Pilot' }],
      }],
    })).toBe(true)
    expect(validateComponent('BatteryImportPreviewResponse')({
      previewToken: 'token',
      counts: {
        batteries: { create: 1, update: 2, noOp: 3 },
        charges: { create: 4, update: 5, noOp: 6 },
      },
      batteries: [{ key: 'battery-a', name: 'Pack', action: 'remove', existingPilots: [] }],
    })).toBe(false)
  })

  it('documents the single-flight delete operation and bodyless 204 contract', () => {
    type FlightDelete = paths['/api/flights/{id}']['delete']
    expectTypeOf<FlightDelete['parameters']['path']>().toEqualTypeOf<{ id: number }>()
    expectTypeOf<keyof FlightDelete['responses']>().toEqualTypeOf<204 | 400 | 401 | 403 | 404>()
    expectTypeOf<FlightDelete['responses'][204]['content']>().toEqualTypeOf<undefined>()
    for (const status of [400, 401, 403, 404] as const) {
      expectTypeOf<FlightDelete['responses'][typeof status]['content']['application/json']>()
        .toEqualTypeOf<Schemas['ApiErrorResponse']>()
    }
    const del = openApi.paths['/api/flights/{id}'].delete
    expect(del?.summary).toBe('Delete a single flight')
    expect(del?.description).toContain('ADMIN')
    expect(del?.description).toContain('PILOT')
    expect(del?.description).toContain('actual pilot')
    expect(del?.description).toContain('comments and audits are retained')
    expect(del?.description).toContain('stable historical target')
    expect(del?.description).toContain('FLIGHT_DELETED')
    expect(Object.keys(del?.responses ?? {}).sort()).toEqual(['204', '400', '401', '403', '404'])
    expect(del?.responses?.['204']?.content).toBeUndefined()
    for (const code of ['400', '401', '403', '404']) {
      expect(del?.responses?.[code]?.content?.['application/json']?.schema)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    const tracked = readFileSync(path.resolve(process.cwd(), 'src/api/schema.d.ts'), 'utf8')
    expect(tracked).toContain('delete: operations["delete"]')
  })

  it('documents share request, pagination, status and error schemas', () => {
    type ShareList = paths['/api/airfields/{id}/shares']['get']
    type SharePost = paths['/api/airfields/{id}/shares']['post']
    type ShareDelete = paths['/api/airfields/{id}/shares/{pilotId}']['delete']
    expectTypeOf<SharePost['requestBody']['content']['application/json']>()
      .toEqualTypeOf<{ pilotId: number }>()
    expectTypeOf<SharePost['responses'][200]['content']['application/json']>()
      .toEqualTypeOf<{ pilotId: number; pilotName: string }>()
    expectTypeOf<ShareList['responses'][200]['content']['application/json']>()
      .toEqualTypeOf<Schemas['PageResponseAirfieldShareResponse']>()
    expectTypeOf<ShareDelete['responses'][403]['content']['application/json']>()
      .toEqualTypeOf<Schemas['ApiErrorResponse']>()
    expectTypeOf<ShareDelete['responses'][404]['content']['application/json']>()
      .toEqualTypeOf<Schemas['ApiErrorResponse']>()
    expectTypeOf<ShareDelete['parameters']['path']>().toEqualTypeOf<{ id: number; pilotId: number }>()
    expectTypeOf<keyof ShareDelete['responses']>().toEqualTypeOf<204 | 400 | 401 | 403 | 404>()
    const request = validateComponent('AirfieldShareRequest')
    const response = validateComponent('AirfieldShareResponse')
    expect(request({ pilotId: 1 })).toBe(true)
    expect(request({})).toBe(false)
    expect(request({ pilotId: null })).toBe(false)
    expect(response({ pilotId: 1, pilotName: 'Pilot' })).toBe(true)
    expect(response({ pilotId: 1 })).toBe(false)
    expect(response({ pilotId: null, pilotName: 'Pilot' })).toBe(false)
    const list = openApi.paths['/api/airfields/{id}/shares'].get
    const post = openApi.paths['/api/airfields/{id}/shares'].post
    const remove = openApi.paths['/api/airfields/{id}/shares/{pilotId}'].delete
    expect(list.parameters.find((parameter) => parameter.name === 'page')?.schema)
      .toMatchObject({ type: 'integer', minimum: 0 })
    expect(list.parameters.find((parameter) => parameter.name === 'size')?.schema)
      .toMatchObject({ type: 'integer', minimum: 1, maximum: 100 })
    expect(remove.parameters.filter((parameter) => parameter.in === 'path')
      .map((parameter) => [parameter.name, parameter.required])).toEqual([['id', true], ['pilotId', true]])
    expect(post.responses['200'].content).toHaveProperty('application/json')
    expect(remove.responses['204'].content).toBeUndefined()
    for (const code of ['400', '401', '403', '404']) {
      expect(remove.responses[code].content?.['application/json']).toEqual({
        schema: { $ref: '#/components/schemas/ApiErrorResponse' },
      })
    }
  })

  it('matches MADB whitespace and strict responses using generated ECMAScript patterns', () => {
    // Kept in sync with the public HTTP cases in FlightLogApiIntegrationTest.
    const whitespace = [
      '\t', '\n', '\v', '\f', '\r', ' ', '\u00a0', '\u1680',
      '\u2000', '\u2001', '\u2002', '\u2003', '\u2004', '\u2005', '\u2006',
      '\u2007', '\u2008', '\u2009', '\u200a', '\u2028', '\u2029', '\u202f',
      '\u205f', '\u3000', '\ufeff',
    ]
    function pattern(schemaName: string) {
      const property = openApi.components.schemas[schemaName].properties?.madbId as { pattern?: unknown }
      expect(typeof property?.pattern).toBe('string')
      return new RegExp(property.pattern as string)
    }
    const request = pattern('AirfieldRequest')
    const responses = [pattern('AirfieldResponse'), pattern('AirfieldRecord')]
    for (const form of ['4238', 'AT4238', 'DE4238', 'https://ma-db.com/airfield/4238']) {
      expect(request.test(form), form).toBe(true)
      for (const response of responses) expect(response.test(form), form).toBe(true)
    }
    expect(request.test('')).toBe(true)
    for (const space of whitespace) {
      for (const value of [space, `${space}AT4238${space}`]) {
        expect(request.test(value), JSON.stringify(value)).toBe(true)
      }
      for (const response of responses) {
        for (const value of [space, `${space}4238`, `4238${space}`, `${space}4238${space}`]) {
          expect(response.test(value), JSON.stringify(value)).toBe(false)
        }
      }
    }
    for (const nonWhitespace of ['\0', '\u001c', '\u0085', '\u180e', '\u200b']) {
      for (const value of [nonWhitespace, `${nonWhitespace}4238${nonWhitespace}`]) {
        expect(request.test(value), JSON.stringify(value)).toBe(false)
      }
    }
    for (const response of responses) {
      for (const invalid of ['', '.', '..', '4238\n', '4238\r', '4238\r\n', '4238\u2028', '4238\u2029']) {
        expect(response.test(invalid), JSON.stringify(invalid)).toBe(false)
      }
    }
  })

  it('rejects blank text with every generated request nonblank pattern in ECMAScript', () => {
    const fields = [
      ['PilotRequest', 'name'],
      ['ModelRequest', 'name'],
      ['ModelUpdateRequest', 'name'],
      ['BatteryRequest', 'name'],
      ['AirfieldRequest', 'name'],
      ['CommentRequest', 'text'],
    ] as const
    for (const [schemaName, field] of fields) {
      const property = openApi.components.schemas[schemaName].properties?.[field] as { pattern?: unknown }
      expect(typeof property?.pattern).toBe('string')
      const pattern = new RegExp(property.pattern as string)
      for (const blank of ['', ' ', '\t\n', '\u2003', '\u001c']) {
        expect(pattern.test(blank), `${schemaName}.${field} rejects ${JSON.stringify(blank)}`).toBe(false)
      }
      expect(pattern.test('x'), `${schemaName}.${field} accepts one character`).toBe(true)
      expect(pattern.test('\n representative \n'), `${schemaName}.${field} accepts representative text`)
        .toBe(true)
    }
  })

  it('keeps pilot-list and restricted pilot-create operation types accurate', () => {
    expectTypeOf<keyof PilotListOperation['responses']>().toEqualTypeOf<200 | 400 | 401>()
    expectTypeOf<PilotListOperation['responses']['200']['content']['application/json']>()
      .toEqualTypeOf<Schemas['PageResponsePilotResponse']>()
    expectTypeOf<NonNullable<PilotListOperation['parameters']['query']>>()
      .toEqualTypeOf<{
        page?: number
        size?: number
        search?: string
        sort?: 'flightCount' | 'totalDurationSeconds' | 'averageDurationSeconds' | 'lastFlightDate'
        order?: 'asc' | 'desc'
      }>()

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
    expectTypeOf<Schemas['PilotResponse']['imageUrl']>().toEqualTypeOf<string>()
    expectTypeOf<Schemas['PilotResponse']['flightCount']>().toEqualTypeOf<number>()
    expectTypeOf<Schemas['PilotResponse']['totalDurationSeconds']>().toEqualTypeOf<number>()
    expectTypeOf<Schemas['PilotResponse']['lastFlightDate']>().toEqualTypeOf<string | null>()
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
    expectTypeOf<OptionalKeys<ModelRequest>>().toEqualTypeOf<
      | 'batteryCompatibility'
      | 'buildDate'
      | 'wingspanMm'
      | 'lengthMm'
      | 'weightGrams'
      | 'manufacturer'
      | 'sourceUrl'
      | 'notes'
    >()
    expectTypeOf<ModelRequest['batteryCompatibility']>()
      .toEqualTypeOf<CompatibilityGuideRequest | null | undefined>()
    expectTypeOf<ModelRequest['wingspanMm']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<ModelRequest['lengthMm']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<ModelRequest['weightGrams']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<ModelRequest['manufacturer']>().toEqualTypeOf<string | null | undefined>()
    expectTypeOf<ModelRequest['sourceUrl']>().toEqualTypeOf<string | null | undefined>()
    expectTypeOf<ModelRequest['notes']>().toEqualTypeOf<string | null | undefined>()
    expectTypeOf<OptionalKeys<ModelUpdateRequest>>().toEqualTypeOf<
      | 'batteryCompatibility'
      | 'buildDate'
      | 'wingspanMm'
      | 'lengthMm'
      | 'weightGrams'
      | 'manufacturer'
      | 'sourceUrl'
      | 'notes'
    >()
    expectTypeOf<ModelUpdateRequest['batteryCompatibility']>()
      .toEqualTypeOf<CompatibilityGuideRequest | null | undefined>()
    expectTypeOf<ModelUpdateRequest['wingspanMm']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<ModelUpdateRequest['lengthMm']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<ModelUpdateRequest['weightGrams']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<ModelUpdateRequest['manufacturer']>().toEqualTypeOf<string | null | undefined>()
    expectTypeOf<ModelUpdateRequest['sourceUrl']>().toEqualTypeOf<string | null | undefined>()
    expectTypeOf<ModelUpdateRequest['notes']>().toEqualTypeOf<string | null | undefined>()
    expectTypeOf<OptionalKeys<ModelResponse>>().toEqualTypeOf<never>()
    expectTypeOf<ModelResponse['batteryCompatibility']>().toEqualTypeOf<CompatibilityGuideResponse | null>()
    expectTypeOf<ModelResponse['wingspanMm']>().toEqualTypeOf<number | null>()
    expectTypeOf<ModelResponse['lengthMm']>().toEqualTypeOf<number | null>()
    expectTypeOf<ModelResponse['weightGrams']>().toEqualTypeOf<number | null>()
    expectTypeOf<ModelResponse['manufacturer']>().toEqualTypeOf<string | null>()
    expectTypeOf<ModelResponse['sourceUrl']>().toEqualTypeOf<string | null>()
    expectTypeOf<ModelResponse['notes']>().toEqualTypeOf<string | null>()
    expectTypeOf<ModelResponse['flightCount']>().toEqualTypeOf<number>()
    expectTypeOf<ModelResponse['totalDurationSeconds']>().toEqualTypeOf<number>()
    expectTypeOf<OptionalKeys<ModelRecord>>().toEqualTypeOf<never>()
    expectTypeOf<ModelRecord['batteryCompatibility']>().toEqualTypeOf<CompatibilityGuideResponse | null>()
    expectTypeOf<ModelRecord['wingspanMm']>().toEqualTypeOf<number | null>()
    expectTypeOf<ModelRecord['lengthMm']>().toEqualTypeOf<number | null>()
    expectTypeOf<ModelRecord['weightGrams']>().toEqualTypeOf<number | null>()
    expectTypeOf<ModelRecord['manufacturer']>().toEqualTypeOf<string | null>()
    expectTypeOf<ModelRecord['sourceUrl']>().toEqualTypeOf<string | null>()
    expectTypeOf<ModelRecord['notes']>().toEqualTypeOf<string | null>()
    expectTypeOf<OptionalKeys<CompatibilityGuideResponse>>().toEqualTypeOf<never>()
    expectTypeOf<CompatibilityGuideResponse['maxWeightGrams']>().toEqualTypeOf<number | null>()
    expectTypeOf<BatteryRequest['weightGrams']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<BatteryResponse['weightGrams']>().toEqualTypeOf<number | null>()
    expectTypeOf<FlightRequest['batteryConnectionMode']>()
      .toEqualTypeOf<'SERIES' | 'PARALLEL' | null | undefined>()
    expectTypeOf<FlightResponse['batteryConnectionMode']>().toEqualTypeOf<'SERIES' | 'PARALLEL' | null>()
    expectTypeOf<OptionalKeys<FlightRequest>>()
      .toEqualTypeOf<'batteryConnectionMode' | 'event' | 'takeoffLandingCount' | FlightContextField>()
    expectTypeOf<FlightRequest['takeoffLandingCount']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<FlightRequest['purpose']>()
      .toEqualTypeOf<'TRAINING' | 'COMPETITION' | 'TEST' | 'OTHER' | null | undefined>()
    expectTypeOf<FlightRequest['weather']>().toEqualTypeOf<string | null | undefined>()
    expectTypeOf<FlightRequest['temperatureCelsius']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<FlightRequest['windSpeedKmh']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<FlightRequest['windGustKmh']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<FlightRequest['windDirectionDegrees']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<FlightRequest['airPressureHpa']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<FlightRequest['humidityPercent']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<FlightRequest['sunDurationSeconds']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<FlightRequest['weatherCategory']>()
      .toEqualTypeOf<'SUNNY' | 'CLOUDY' | 'VERY_CLOUDY' | 'FOG' | null | undefined>()
    expectTypeOf<FlightRequest['energyUsedWh']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<FlightRequest['fuelUsedMl']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<FlightRequest['motorRunTimeSeconds']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<FlightResponse['purpose']>()
      .toEqualTypeOf<'TRAINING' | 'COMPETITION' | 'TEST' | 'OTHER' | null>()
    expectTypeOf<FlightResponse['weather']>().toEqualTypeOf<string | null>()
    expectTypeOf<FlightResponse['temperatureCelsius']>().toEqualTypeOf<number | null>()
    expectTypeOf<FlightResponse['windSpeedKmh']>().toEqualTypeOf<number | null>()
    expectTypeOf<FlightResponse['windGustKmh']>().toEqualTypeOf<number | null>()
    expectTypeOf<FlightResponse['windDirectionDegrees']>().toEqualTypeOf<number | null>()
    expectTypeOf<FlightResponse['airPressureHpa']>().toEqualTypeOf<number | null>()
    expectTypeOf<FlightResponse['humidityPercent']>().toEqualTypeOf<number | null>()
    expectTypeOf<FlightResponse['sunDurationSeconds']>().toEqualTypeOf<number | null>()
    expectTypeOf<FlightResponse['weatherCategory']>()
      .toEqualTypeOf<'SUNNY' | 'CLOUDY' | 'VERY_CLOUDY' | 'FOG' | null>()
    expectTypeOf<FlightResponse['energyUsedWh']>().toEqualTypeOf<number | null>()
    expectTypeOf<FlightResponse['fuelUsedMl']>().toEqualTypeOf<number | null>()
    expectTypeOf<FlightResponse['motorRunTimeSeconds']>().toEqualTypeOf<number | null>()
    expectTypeOf<OptionalKeys<FlightResponse>>().toEqualTypeOf<never>()
    expectTypeOf<FlightResponse['takeoffLandingCount']>().toEqualTypeOf<number>()
  })

  it('matches airfield privacy and hidden-flight request and response schemas', () => {
    const request = openApi.components.schemas.AirfieldRequest
    const response = openApi.components.schemas.AirfieldResponse
    const flightRequestSchema = openApi.components.schemas.FlightRequest
    const flightResponseSchema = openApi.components.schemas.FlightResponse
    expect(new Set(request.required)).toEqual(new Set(['name', 'latitude', 'longitude']))
    expect(new Set(response.required)).toEqual(new Set([
      'id', 'name', 'latitude', 'longitude', 'elevationMeters', 'types', 'websiteUrl', 'madbId',
      'ownerPilotId', 'visibility', 'canEdit', 'aeroclub', 'flightCount', 'lastFlightDate',
    ]))
    expect(Object.keys(request.properties ?? {}).sort()).toEqual([
      'elevationMeters', 'latitude', 'longitude', 'madbId', 'name', 'ownerPilotId', 'types', 'visibility',
      'websiteUrl',
    ])
    expect(Object.keys(response.properties ?? {}).sort()).toEqual([
      'aeroclub', 'canEdit', 'elevationMeters', 'flightCount', 'id', 'lastFlightDate', 'latitude', 'longitude',
      'madbId', 'name', 'ownerPilotId', 'types', 'visibility', 'websiteUrl',
    ])
    expect(new Set(flightRequestSchema.required)).toEqual(new Set([
      'pilotId', 'airfieldId', 'modelId', 'batteryIds', 'takeoffAt', 'durationSeconds',
    ]))
    expect(Object.keys(flightRequestSchema.properties ?? {}).sort()).toEqual([
      'airPressureHpa', 'airfieldId', 'batteryConnectionMode', 'batteryIds', 'durationSeconds', 'energyUsedWh',
      'event', 'fuelUsedMl', 'humidityPercent', 'modelId', 'motorRunTimeSeconds', 'pilotId', 'purpose',
      'sunDurationSeconds', 'takeoffAt', 'takeoffLandingCount', 'temperatureCelsius', 'weather',
      'weatherCategory', 'windDirectionDegrees', 'windGustKmh', 'windSpeedKmh',
    ])
    expect(new Set(flightResponseSchema.required)).toEqual(new Set([
      'id', 'pilotId', 'airfieldId', 'modelId', 'modelImageUrl', 'batteryIds', 'takeoffAt',
      'durationSeconds', 'takeoffLandingCount', 'event', 'batteryConnectionMode', 'purpose', 'weather',
      'temperatureCelsius', 'windSpeedKmh', 'windGustKmh', 'windDirectionDegrees', 'airPressureHpa',
      'humidityPercent', 'sunDurationSeconds', 'weatherCategory', 'energyUsedWh', 'fuelUsedMl',
      'motorRunTimeSeconds',
    ]))
    expect(Object.keys(flightResponseSchema.properties ?? {}).sort()).toEqual([
      'airPressureHpa', 'airfieldId', 'batteryConnectionMode', 'batteryIds', 'durationSeconds', 'energyUsedWh',
      'event', 'fuelUsedMl', 'humidityPercent', 'id', 'modelId', 'modelImageUrl', 'motorRunTimeSeconds',
      'pilotId', 'purpose', 'sunDurationSeconds', 'takeoffAt', 'takeoffLandingCount', 'temperatureCelsius',
      'weather', 'weatherCategory', 'windDirectionDegrees', 'windGustKmh', 'windSpeedKmh',
    ])
    expectTypeOf<OptionalKeys<AirfieldRequest>>()
      .toEqualTypeOf<'elevationMeters' | 'types' | 'websiteUrl' | 'madbId' | 'ownerPilotId' | 'visibility'>()
    expectTypeOf<AirfieldRequest['ownerPilotId']>().toEqualTypeOf<number | null | undefined>()
    expectTypeOf<AirfieldRequest['visibility']>().toEqualTypeOf<'PRIVATE' | 'PUBLIC' | undefined>()
    expectTypeOf<AirfieldResponse['ownerPilotId']>().toEqualTypeOf<number | null>()
    expectTypeOf<AirfieldResponse['elevationMeters']>().toEqualTypeOf<number | null>()
    expectTypeOf<AirfieldResponse['websiteUrl']>().toEqualTypeOf<string | null>()
    expectTypeOf<AirfieldResponse['madbId']>().toEqualTypeOf<string | null>()
    expectTypeOf<AirfieldResponse['visibility']>().toEqualTypeOf<'PRIVATE' | 'PUBLIC'>()
    expectTypeOf<AirfieldResponse['canEdit']>().toEqualTypeOf<boolean>()
    expectTypeOf<AirfieldResponse['flightCount']>().toEqualTypeOf<number>()
    expectTypeOf<AirfieldResponse['lastFlightDate']>().toEqualTypeOf<string | null>()
    expectTypeOf<FlightRequest['airfieldId']>().toEqualTypeOf<number | null>()
    expectTypeOf<FlightResponse['airfieldId']>().toEqualTypeOf<number | null>()
    expectTypeOf<FlightResponse['event']>().toEqualTypeOf<string | null>()
    expectTypeOf<FlightResponse['batteryConnectionMode']>().toEqualTypeOf<'SERIES' | 'PARALLEL' | null>()
    expectTypeOf<FlightResponse['modelImageUrl']>().toEqualTypeOf<string>()
    expectTypeOf<OptionalKeys<FlightRequest>>()
      .toEqualTypeOf<'takeoffLandingCount' | 'event' | 'batteryConnectionMode' | FlightContextField>()

    const createAirfield = validateComponent('AirfieldRequest')
    const valid = { name: 'Synthetic field', latitude: 12, longitude: 34 }
    expect(createAirfield(valid)).toBe(true)
    expect(createAirfield({ ...valid, ownerPilotId: null, visibility: 'PRIVATE' })).toBe(true)
    expect(createAirfield({ ...valid, ownerPilotId: 0 })).toBe(false)
    expect(createAirfield({ ...valid, visibility: 'HIDDEN' })).toBe(false)
    const airfieldResponse = validateComponent('AirfieldResponse')
    expect(airfieldResponse({
      id: 1, ...valid, elevationMeters: null, types: [], websiteUrl: null, madbId: null,
      ownerPilotId: null, visibility: 'PUBLIC', canEdit: false, aeroclub: null,
      flightCount: 0, lastFlightDate: null,
    })).toBe(true)
    expect(airfieldResponse({
      id: 1, ...valid, elevationMeters: null, types: [], websiteUrl: null, madbId: null,
      ownerPilotId: null, visibility: 'PUBLIC', canEdit: false, aeroclub: null,
      flightCount: 23, lastFlightDate: '2026-02-03',
    })).toBe(true)
    const flightRequest = validateComponent('FlightRequest')
    expect(flightRequest({
      pilotId: 1, airfieldId: null, modelId: 2, batteryIds: [],
      takeoffAt: '2026-01-02T03:04:05Z', durationSeconds: 60,
    })).toBe(true)
    expect(flightRequest({
      pilotId: 1, modelId: 2, batteryIds: [],
      takeoffAt: '2026-01-02T03:04:05Z', durationSeconds: 60,
    })).toBe(false)
    const flightResponse = validateComponent('FlightResponse')
    const redactedFlight = {
      id: 1, pilotId: 2, airfieldId: null, modelId: 3, modelImageUrl: '/api/models/3/image',
      batteryIds: [], takeoffAt: '2026-01-02T03:04:05Z', durationSeconds: 60,
      takeoffLandingCount: 1, event: null, batteryConnectionMode: null,
      purpose: null, weather: null, temperatureCelsius: null, windSpeedKmh: null, windGustKmh: null,
      windDirectionDegrees: null, airPressureHpa: null, humidityPercent: null, sunDurationSeconds: null,
      weatherCategory: null, energyUsedWh: null, fuelUsedMl: null, motorRunTimeSeconds: null,
    }
    expect(flightResponse(redactedFlight)).toBe(true)
    const missingAirfield = { ...redactedFlight }
    delete (missingAirfield as Partial<typeof redactedFlight>).airfieldId
    expect(flightResponse(missingAirfield)).toBe(false)
  })

  it('validates populated Aeroclub provenance in the airfield response and the backup contract', () => {
    const baseline = { name: 'Synthetic club', latitude: 47.5, longitude: 13.5, websiteUrl: 'https://club.example/' }
    const link = {
      clubId: '0042', vereinsnummer: null, zvr: 'Z-1', odaLink: null, homepage: 'https://club.example/', baseline,
    }
    const airfield = {
      id: 1, name: 'Synthetic field', latitude: 12, longitude: 34, elevationMeters: null, types: [],
      websiteUrl: null, madbId: null, ownerPilotId: null, visibility: 'PUBLIC', canEdit: false, aeroclub: link,
      flightCount: 0, lastFlightDate: null,
    }
    const response = validateComponent('AirfieldResponse')
    expect(response(airfield)).toBe(true)
    for (const aeroclub of [
      { ...link, clubId: 42 },
      { ...link, clubId: '' },
      { ...link, homepage: 5 },
      { ...link, baseline: { ...baseline, name: '   ' } },
      { ...link, baseline: { ...baseline, latitude: 91 } },
      { ...link, baseline: { ...baseline, longitude: -181 } },
      { ...link, baseline: { ...baseline, websiteUrl: 7 } },
      { ...link, baseline: { name: 'x', latitude: 1, longitude: 1 } },
      { ...link, baseline: null },
    ]) {
      expect(response({ ...airfield, aeroclub })).toBe(false)
    }
    expect(Object.keys(openApi.components.schemas.AeroclubBaselineResponse.properties ?? {}).sort())
      .toEqual(['latitude', 'longitude', 'name', 'websiteUrl'])
    expect(openApi.components.schemas.Baseline).toBeUndefined()

    const record = validateComponent('AeroclubRecord')
    expect(record(link)).toBe(true)
    expect(record({ ...link, baseline: { ...baseline, name: 'x'.repeat(121) } })).toBe(false)
    expect(record({ ...link, baseline: { ...baseline, latitude: '47.5' } })).toBe(false)
    expect(record({ ...link, clubId: 'x'.repeat(65) })).toBe(false)
    const expectation = validateComponent('SourceLinkExpectation')
    expect(expectation({ clubId: '0042', airfieldKey: null })).toBe(true)
    expect(expectation({ clubId: '', airfieldKey: null })).toBe(false)
    expect(expectation({ clubId: '0042', airfieldKey: '' })).toBe(false)
    expect(expectation({ clubId: '0042' })).toBe(false)
    const airfieldExpectation = validateComponent('AirfieldExpectation')
    expect(airfieldExpectation({ key: 'k', exists: false, state: null })).toBe(true)
    expect(airfieldExpectation({ key: '', exists: false, state: null })).toBe(false)
    expect(airfieldExpectation({ key: 'k', exists: 'no', state: null })).toBe(false)
  })

  it('validates generated nullable guide and battery-weight fields with positive-only bounds', () => {
    const guideFields = [
      'minCells', 'maxCells', 'minCapacity', 'maxCapacity', 'minWeightGrams', 'maxWeightGrams',
    ]
    const integerBounds = new Set(['minCells', 'maxCells'])
    const capacities = new Set(['minCapacity', 'maxCapacity'])
    for (const [schemaName, isResponse] of [
      ['BatteryCompatibilityRequest', false],
      ['BatteryCompatibilityResponse', true],
    ] as const) {
      const owner = openApi.components.schemas[schemaName]
      for (const field of guideFields) {
        const validate = validateProperty(schemaName, field)
        expect(validate(null), `${schemaName}.${field} null`).toBe(true)
        if (integerBounds.has(field)) {
          expect(validate(1), `${schemaName}.${field} positive integer`).toBe(true)
          expect(validate(0), `${schemaName}.${field} zero`).toBe(false)
          expect(validate(-1), `${schemaName}.${field} negative`).toBe(false)
          expect(validate(1.5), `${schemaName}.${field} fractional integer`).toBe(false)
        } else if (capacities.has(field)) {
          expect(validate(0.015), `${schemaName}.${field} accepted decimal`).toBe(true)
          expect(validate(0), `${schemaName}.${field} zero`).toBe(false)
          expect(validate(-0.01), `${schemaName}.${field} negative`).toBe(false)
        } else {
          expect(validate(0.0000001), `${schemaName}.${field} tiny positive`).toBe(true)
          expect(validate(0), `${schemaName}.${field} zero`).toBe(false)
          expect(validate(-0.0000001), `${schemaName}.${field} negative`).toBe(false)
        }
        expect(owner.required?.includes(field) ?? false, `${schemaName}.${field} requiredness`)
          .toBe(isResponse)
      }
    }

    for (const [schemaName, isResponse] of [
      ['BatteryRequest', false],
      ['BatteryUpdateRequest', false],
      ['BatteryResponse', true],
    ] as const) {
      const validate = validateProperty(schemaName, 'weightGrams')
      expect(validate(null), `${schemaName}.weightGrams null`).toBe(true)
      expect(validate(0.0000001), `${schemaName}.weightGrams tiny positive`).toBe(true)
      expect(validate(0), `${schemaName}.weightGrams zero`).toBe(false)
      expect(validate(-0.0000001), `${schemaName}.weightGrams negative`).toBe(false)
      expect(openApi.components.schemas[schemaName].required?.includes('weightGrams') ?? false)
        .toBe(isResponse)
    }
  })

  it('validates omitted and explicit-null requests and required-nullable response values', () => {
    const model = { pilotId: 1, name: 'Test model', status: 'READY', type: 'PLANE' }
    for (const schemaName of ['ModelRequest', 'ModelUpdateRequest']) {
      const validate = validateComponent(schemaName)
      expect(validate(model), `${schemaName} omitted guide`).toBe(true)
      expect(validate({ ...model, batteryCompatibility: null }), `${schemaName} null guide`).toBe(true)
      expect(validate({ ...model, batteryCompatibility: { minWeightGrams: null } }),
        `${schemaName} nullable nested weight`).toBe(true)
    }

    const battery = {
      pilotId: 1, name: 'Test battery', cellCount: 1, capacity: 1500,
      cRating: 20, purchaseDate: '2025-01-01',
    }
    const batteryRequest = validateComponent('BatteryRequest')
    expect(batteryRequest(battery), 'omitted battery weight').toBe(true)
    expect(batteryRequest({ ...battery, weightGrams: null }), 'null battery weight').toBe(true)
    const { pilotId: _pilotId, ...batteryUpdateFields } = battery
    const batteryUpdate = validateComponent('BatteryUpdateRequest')
    expect(batteryUpdate(batteryUpdateFields), 'battery update without pilotId').toBe(true)
    expect(batteryUpdate({ ...batteryUpdateFields, weightGrams: null }), 'null battery update weight').toBe(true)
    expect(batteryUpdate({ capacity: 1500, cellCount: 1 }), 'missing battery update name').toBe(false)

    const flight = {
      pilotId: 1, airfieldId: 2, modelId: 3, batteryIds: [],
      takeoffAt: '2025-01-01T10:00:00Z', durationSeconds: 60,
    }
    const flightRequest = validateComponent('FlightRequest')
    expect(flightRequest(flight), 'omitted connection mode').toBe(true)
    expect(flightRequest({ ...flight, takeoffLandingCount: null }), 'null takeoff/landing count').toBe(true)
    expect(flightRequest({ ...flight, takeoffLandingCount: 7 }), 'explicit takeoff/landing count').toBe(true)
    for (const count of [0, -1, 1.5, 2_147_483_648]) {
      expect(flightRequest({ ...flight, takeoffLandingCount: count }), `invalid count ${count}`).toBe(false)
    }
    for (const mode of [null, 'SERIES', 'PARALLEL']) {
      expect(flightRequest({ ...flight, batteryConnectionMode: mode }), `request mode ${mode}`).toBe(true)
    }
    for (const mode of ['UNKNOWN', 'series']) {
      expect(flightRequest({ ...flight, batteryConnectionMode: mode }), `invalid request mode ${mode}`).toBe(false)
    }

    const modelResponse = {
      id: 1, pilots: [{ id: 1, name: 'Test pilot' }], name: 'Test model', buildDate: null,
      status: 'READY', type: 'PLANE', imageUrl: '/api/models/1/image', batteryCompatibility: null,
      wingspanMm: null, lengthMm: null, weightGrams: null, manufacturer: null, sourceUrl: null, notes: null,
      flightCount: 0, totalDurationSeconds: 0,
    }
    expect(openApi.components.schemas.ModelResponse.required?.includes('batteryCompatibility') ?? false)
      .toBe(true)
    expect(validateComponent('ModelResponse')(modelResponse), 'required nullable model guide').toBe(true)

    const batteryResponse = {
      id: 2, pilots: [{ id: 1, name: 'Test pilot' }], name: 'Test battery', cellCount: 1, capacity: 1500,
      cRating: 20, cycles: 0, purchaseDate: '2025-01-01', status: 'ACTIVE', weightGrams: null,
      chargeCRating: null, maxDischargeCRating: null, manufacturer: null, batteryType: null,
      health: { score: null, status: 'UNKNOWN', trend: 'UNKNOWN' },
    }
    expect(openApi.components.schemas.BatteryResponse.required?.includes('weightGrams') ?? false).toBe(true)
    expect(openApi.components.schemas.BatteryResponse.required?.includes('health') ?? false).toBe(true)
    const validateBatteryResponse = validateComponent('BatteryResponse')
    expect(validateBatteryResponse(batteryResponse), 'required nullable battery weight and health').toBe(true)
    expect(validateBatteryResponse({ ...batteryResponse, health: null }), 'null battery health').toBe(false)
    const { health: _health, ...withoutHealth } = batteryResponse
    expect(validateBatteryResponse(withoutHealth), 'missing battery health').toBe(false)
    expect(validateBatteryResponse({ ...batteryResponse, pilots: null }), 'null battery pilots').toBe(false)
    expect(validateBatteryResponse({ ...batteryResponse, pilots: [{ id: 1 }] }), 'battery pilot missing name').toBe(false)
    expect(validateBatteryResponse({ ...batteryResponse, pilots: [{ id: null, name: 'Test pilot' }] }),
      'null battery pilot id').toBe(false)

    const flightResponse = {
      id: 3, pilotId: 1, airfieldId: 2, modelId: 1, modelImageUrl: '/api/models/1/image',
      batteryIds: [], takeoffAt: '2025-01-01T10:00:00Z', durationSeconds: 60,
      takeoffLandingCount: 1, event: null, batteryConnectionMode: null,
      purpose: null, weather: null, temperatureCelsius: null, windSpeedKmh: null, windGustKmh: null,
      windDirectionDegrees: null, airPressureHpa: null, humidityPercent: null, sunDurationSeconds: null,
      weatherCategory: null, energyUsedWh: null, fuelUsedMl: null, motorRunTimeSeconds: null,
    }
    expect(openApi.components.schemas.FlightResponse.required?.includes('batteryConnectionMode') ?? false)
      .toBe(true)
    const validateFlightResponse = validateComponent('FlightResponse')
    expect(validateFlightResponse(flightResponse), 'required nullable flight mode').toBe(true)
    expect(openApi.components.schemas.FlightResponse.required?.includes('takeoffLandingCount') ?? false)
      .toBe(true)
    const validateCount = validateProperty('FlightResponse', 'takeoffLandingCount')
    expect(validateCount(1), 'positive response count').toBe(true)
    expect(validateCount(2_147_483_647), 'maximum response count').toBe(true)
    for (const count of [null, 0, -1, 1.5, 2_147_483_648]) {
      expect(validateCount(count), `invalid response count ${count}`).toBe(false)
    }
    const requestCountSchema = openApi.components.schemas.FlightRequest.properties
      ?.takeoffLandingCount as Record<string, unknown> | undefined
    expect(requestCountSchema?.type).toEqual(['integer', 'null'])
    expect(requestCountSchema?.minimum).toBe(1)
    expect(requestCountSchema?.maximum).toBe(2_147_483_647)
    expect(requestCountSchema?.default).toBe(1)
    expect(openApi.components.schemas.FlightRequest.required?.includes('takeoffLandingCount') ?? false)
      .toBe(false)
    for (const mode of ['SERIES', 'PARALLEL']) {
      expect(validateFlightResponse({ ...flightResponse, batteryConnectionMode: mode }), mode).toBe(true)
    }
    for (const mode of ['UNKNOWN', 'series']) {
      expect(validateFlightResponse({ ...flightResponse, batteryConnectionMode: mode }), mode).toBe(false)
    }
  })

  it('validates optional nullable model metadata across requests, responses, and backup records', () => {
    const modelSchemaNames = ['ModelRequest', 'ModelUpdateRequest', 'ModelResponse', 'ModelRecord'] as const
    type ModelSchemaName = (typeof modelSchemaNames)[number]
    type MetadataField =
      | 'wingspanMm' | 'lengthMm' | 'weightGrams' | 'manufacturer' | 'sourceUrl' | 'notes'
    const metadataFields: MetadataField[] = [
      'wingspanMm', 'lengthMm', 'weightGrams', 'manufacturer', 'sourceUrl', 'notes',
    ]
    const expectedProperties: Record<ModelSchemaName, string[]> = {
      ModelRequest: [
        'batteryCompatibility', 'buildDate', 'lengthMm', 'manufacturer', 'name', 'notes', 'pilotId',
        'sourceUrl', 'status', 'type', 'weightGrams', 'wingspanMm',
      ],
      ModelUpdateRequest: [
        'batteryCompatibility', 'buildDate', 'lengthMm', 'manufacturer', 'name', 'notes', 'sourceUrl',
        'status', 'type', 'weightGrams', 'wingspanMm',
      ],
      ModelResponse: [
        'batteryCompatibility', 'buildDate', 'flightCount', 'id', 'imageUrl', 'lengthMm', 'manufacturer',
        'name', 'notes', 'pilots', 'sourceUrl', 'status', 'totalDurationSeconds', 'type', 'weightGrams',
        'wingspanMm',
      ],
      ModelRecord: [
        'batteryCompatibility', 'buildDate', 'key', 'lengthMm', 'manufacturer', 'name', 'notes',
        'pilotKeys', 'sourceUrl', 'status', 'type', 'weightGrams', 'wingspanMm',
      ],
    }
    const expectedRequired: Record<ModelSchemaName, string[]> = {
      ModelRequest: ['name', 'pilotId', 'status', 'type'],
      ModelUpdateRequest: ['name', 'status', 'type'],
      ModelResponse: [
        'batteryCompatibility', 'buildDate', 'flightCount', 'id', 'imageUrl', 'lengthMm', 'manufacturer',
        'name', 'notes', 'pilots', 'sourceUrl', 'status', 'totalDurationSeconds', 'type', 'weightGrams',
        'wingspanMm',
      ],
      ModelRecord: [
        'batteryCompatibility', 'buildDate', 'key', 'lengthMm', 'manufacturer', 'name', 'notes',
        'pilotKeys', 'sourceUrl', 'status', 'type', 'weightGrams', 'wingspanMm',
      ],
    }
    const wingspanDescription = 'Optional wingspan in whole millimetres, from 1 through 2147483647.'
    const lengthDescription = 'Optional length in whole millimetres, from 1 through 2147483647.'
    const weightDescriptionPrefix = 'Optional empty weight in grams, greater than zero; it excludes the battery and uses an empty fuel tank for IC engines.'
    const manufacturerDescription = 'Optional manufacturer or 3D-print designer, trimmed to at most 120 characters;'
    const sourceUrlDescription = 'Optional source product page URL, trimmed to at most 2048 characters. It must be an absolute HTTP(S) URL with a domain-name host and no credentials; IPv4 and IPv6 hosts are rejected.'
    const notesDescription = 'Optional free-text notes, trimmed to at most 2000 characters;'
    const expectedDescriptions: Record<ModelSchemaName, Record<MetadataField, string>> = {
      ModelRequest: {
        wingspanMm: `${wingspanDescription} Omission or null means not recorded.`,
        lengthMm: `${lengthDescription} Omission or null means not recorded.`,
        weightGrams: `${weightDescriptionPrefix} Omission or null means not recorded; decimals are preserved exactly.`,
        manufacturer: `${manufacturerDescription} blank, null, or omission means not recorded.`,
        sourceUrl: `${sourceUrlDescription} Blank, null, or omission means not recorded.`,
        notes: `${notesDescription} blank, null, or omission means not recorded.`,
      },
      ModelUpdateRequest: {
        wingspanMm: `${wingspanDescription} Omission or null clears the stored value.`,
        lengthMm: `${lengthDescription} Omission or null clears the stored value.`,
        weightGrams: `${weightDescriptionPrefix} Omission or null clears the stored value; decimals are preserved exactly.`,
        manufacturer: `${manufacturerDescription} blank, null, or omission clears the stored value.`,
        sourceUrl: `${sourceUrlDescription} Blank, null, or omission clears the stored value.`,
        notes: `${notesDescription} blank, null, or omission clears the stored value.`,
      },
      ModelResponse: {
        wingspanMm: 'Wingspan in whole millimetres, from 1 through 2147483647, or null when not recorded.',
        lengthMm: 'Length in whole millimetres, from 1 through 2147483647, or null when not recorded.',
        weightGrams: 'Empty weight in grams, greater than zero, or null when not recorded; it excludes the battery and uses an empty fuel tank for IC engines.',
        manufacturer: 'Trimmed manufacturer or 3D-print designer, or null when not recorded.',
        sourceUrl: 'Trimmed source product page URL, or null when not recorded.',
        notes: 'Trimmed free-text notes, or null when not recorded.',
      },
      ModelRecord: {
        wingspanMm: 'Wingspan in whole millimetres, from 1 through 2147483647, or null when not recorded.',
        lengthMm: 'Length in whole millimetres, from 1 through 2147483647, or null when not recorded.',
        weightGrams: 'Empty weight in grams, greater than zero, or null when not recorded; it excludes the battery and uses an empty fuel tank for IC engines.',
        manufacturer: 'Trimmed manufacturer or 3D-print designer, or null when not recorded.',
        sourceUrl: 'Trimmed source product page URL, or null when not recorded.',
        notes: 'Trimmed free-text notes, or null when not recorded.',
      },
    }

    for (const schemaName of modelSchemaNames) {
      const owner = openApi.components.schemas[schemaName]
      expect(Object.keys(owner.properties ?? {}).sort(), `${schemaName} properties`)
        .toEqual(expectedProperties[schemaName])
      expect([...(owner.required ?? [])].sort(), `${schemaName} required`)
        .toEqual([...expectedRequired[schemaName]].sort())
      for (const field of metadataFields) {
        const property = owner.properties?.[field] as Record<string, unknown> | undefined
        expect(property?.description, `${schemaName}.${field} description`)
          .toBe(expectedDescriptions[schemaName][field])
        if (field === 'wingspanMm' || field === 'lengthMm') {
          expect(property, `${schemaName}.${field} shape`).toMatchObject({
            type: ['integer', 'null'],
            format: 'int32',
            minimum: 1,
            maximum: 2_147_483_647,
          })
        } else if (field === 'weightGrams') {
          expect(property?.anyOf, `${schemaName}.${field} positive-only schema`).toEqual([
            { type: 'number', not: { maximum: 0 } },
            { type: 'null' },
          ])
          expect(property, `${schemaName}.${field} unbounded`).not.toHaveProperty('maximum')
        } else if (field === 'manufacturer') {
          expect(property, `${schemaName}.${field} shape`)
            .toMatchObject({ type: ['string', 'null'], maxLength: 120 })
        } else if (field === 'sourceUrl') {
          expect(property, `${schemaName}.${field} shape`)
            .toMatchObject({ type: ['string', 'null'], format: 'uri', maxLength: 2048 })
        } else {
          expect(property, `${schemaName}.${field} shape`)
            .toMatchObject({ type: ['string', 'null'], maxLength: 2000 })
        }
      }
    }

    const assertMetadataValidation = (
      validate: (value: unknown) => boolean,
      base: Record<string, unknown>,
      label: string,
    ) => {
      const validateWith = (overrides: Record<string, unknown>) => validate({ ...base, ...overrides })
      expect(validate(base), `${label} omitted metadata`).toBe(true)
      expect(validateWith({
        wingspanMm: null, lengthMm: null, weightGrams: null,
        manufacturer: null, sourceUrl: null, notes: null,
      }), `${label} null metadata`).toBe(true)
      expect(validateWith({
        wingspanMm: 1, lengthMm: 2_147_483_647, weightGrams: 0.0000001,
        manufacturer: 'm'.repeat(120), sourceUrl: 'https://example.test/model', notes: 'n'.repeat(2000),
      }), `${label} boundary metadata`).toBe(true)
      expect(validateWith({ weightGrams: 1234.5678 }), `${label} decimal weight`).toBe(true)
      expect(validateWith({ weightGrams: 1_000_000_000_000.5 }), `${label} large decimal weight`).toBe(true)

      for (const field of ['wingspanMm', 'lengthMm'] as const) {
        for (const value of [0, -1, 1.5, 2_147_483_648, '1']) {
          expect(validateWith({ [field]: value }), `${label} invalid ${field} ${value}`).toBe(false)
        }
      }
      for (const value of [0, -0.0000001, '1']) {
        expect(validateWith({ weightGrams: value }), `${label} invalid weightGrams ${value}`).toBe(false)
      }
      for (const value of ['m'.repeat(121), 42]) {
        expect(validateWith({ manufacturer: value }), `${label} invalid manufacturer`).toBe(false)
      }
      for (const value of ['n'.repeat(2001), 42]) {
        expect(validateWith({ notes: value }), `${label} invalid notes`).toBe(false)
      }
      const urlPrefix = 'https://example.test/'
      const url2048 = `${urlPrefix}${'a'.repeat(2048 - urlPrefix.length)}`
      expect(url2048).toHaveLength(2048)
      expect(validateWith({ sourceUrl: 'http://example.test/model' }), `${label} http source URL`).toBe(true)
      expect(validateWith({ sourceUrl: url2048 }), `${label} 2048-char source URL`).toBe(true)
      for (const value of [`${url2048}a`, 'not a url', '/relative/model', 42]) {
        expect(validateWith({ sourceUrl: value }), `${label} invalid sourceUrl ${String(value).slice(0, 32)}`)
          .toBe(false)
      }
    }

    const requestBase = { pilotId: 1, name: 'Test model', status: 'READY', type: 'PLANE' }
    for (const schemaName of ['ModelRequest', 'ModelUpdateRequest'] as const) {
      assertMetadataValidation(validateComponent(schemaName), requestBase, schemaName)
    }

    const responseBase = {
      id: 1, pilots: [{ id: 1, name: 'Test pilot' }], name: 'Test model', buildDate: null,
      status: 'READY', type: 'PLANE', imageUrl: '/api/models/1/image', batteryCompatibility: null,
      wingspanMm: null, lengthMm: null, weightGrams: null,
      manufacturer: null, sourceUrl: null, notes: null,
      flightCount: 0, totalDurationSeconds: 0,
    }
    const recordBase = {
      key: 'model-1', name: 'Test model', buildDate: null, type: 'PLANE', status: 'READY',
      pilotKeys: ['pilot-1'], batteryCompatibility: null,
      wingspanMm: null, lengthMm: null, weightGrams: null,
      manufacturer: null, sourceUrl: null, notes: null,
    }
    for (const [schemaName, base] of [
      ['ModelResponse', responseBase],
      ['ModelRecord', recordBase],
    ] as const) {
      const validate = validateComponent(schemaName)
      assertMetadataValidation(validate, base, schemaName)
      for (const field of metadataFields) {
        const missing: Record<string, unknown> = { ...base }
        delete missing[field]
        expect(validate(missing), `${schemaName} missing required ${field}`).toBe(false)
      }
    }

    const validateModelResponse = validateComponent('ModelResponse')
    for (const [field, description] of [
      ['flightCount', 'Total number of recorded flights for this model; 0 when none exist.'],
      ['totalDurationSeconds', 'Sum of durationSeconds across all recorded flights for this model; 0 when none exist.'],
    ] as const) {
      const property = openApi.components.schemas.ModelResponse.properties?.[field] as Record<string, unknown>
      expect(property).toMatchObject({ type: 'integer', format: 'int64', minimum: 0, description })
      expect(property).not.toHaveProperty('maximum')
      expect(property).not.toHaveProperty('nullable')
      const validate = validateProperty('ModelResponse', field)
      for (const value of [0, 1, 761]) {
        expect(validate(value), `ModelResponse.${field} accepts ${value}`).toBe(true)
      }
      for (const value of [null, -1, 1.5, '1']) {
        expect(validate(value), `ModelResponse.${field} rejects ${String(value)}`).toBe(false)
      }
      const missing: Record<string, unknown> = { ...responseBase }
      delete missing[field]
      expect(validateModelResponse(missing), `ModelResponse missing required ${field}`).toBe(false)
    }
  })

  it('documents account registration, response, and update schemas', () => {
    const validateRegister = validateComponent('RegisterRequest')
    const username64 = 'a'.repeat(64)
    const email254 = `${'a'.repeat(254 - '@example.org'.length)}@example.org`
    const email255 = `${'a'.repeat(255 - '@example.org'.length)}@example.org`
    expect(email254).toHaveLength(254)
    expect(email255).toHaveLength(255)
    const invalidUsernames = ['bad name', 'abc ', ' abc', 'abc@', 'abc\n']
    const invalidEmails = ['junk a@b.co junk', ' a@b.co', 'a@b.co ', 'a@b.co\n']
    const validUsernames = ['abc', 'a._-', username64]
    const validEmails = ['a@b.co', 'Pilot+Club@Example.Org', email254]

    for (const schemaName of ['RegisterRequest', 'UserUpdateRequest'] as const) {
      for (const field of ['username', 'email'] as const) {
        const property = openApi.components.schemas[schemaName].properties?.[field] as
          { pattern?: unknown } | undefined
        expect(typeof property?.pattern, `${schemaName}.${field} has a pattern`).toBe('string')
        const pattern = new RegExp(property?.pattern as string)
        const invalid = field === 'username' ? invalidUsernames : invalidEmails
        const valid = field === 'username' ? validUsernames : validEmails
        for (const value of invalid) {
          expect(pattern.test(value),
            `${schemaName}.${field} pattern rejects ${JSON.stringify(value)}`).toBe(false)
        }
        for (const value of valid) {
          expect(pattern.test(value),
            `${schemaName}.${field} pattern accepts ${JSON.stringify(value)}`).toBe(true)
        }
      }
    }

    expect(openApi.components.schemas.RegisterRequest.required).toEqual(
      expect.arrayContaining(['name', 'username', 'email', 'password']),
    )
    expect(openApi.components.schemas.RegisterRequest.required).not.toContain('role')
    expect(validateRegister({
      name: 'Pilot Name', username: 'pilot-name', email: 'pilot+club@example.org',
      password: 'PilotPassword123!', role: null,
    }), 'valid registration').toBe(true)
    expect(validateRegister({
      name: 'Pilot Name', username: 'pilot-name', email: 'pilot+club@example.org',
      password: 'PilotPassword123!',
    }), 'registration role is optional').toBe(true)
    expect(validateRegister({
      name: 'Pilot Name', username: 'pilot-name', password: 'PilotPassword123!',
    }), 'registration without email is invalid').toBe(false)
    expect(validateRegister({
      name: 'Pilot Name', username: 'pilot-name', email: null, password: 'PilotPassword123!',
    }), 'registration email is not nullable').toBe(false)
    const baseRegister = {
      name: 'Pilot Name', username: 'abc', email: 'a@b.co', password: 'PilotPassword123!',
    }
    expect(validateRegister(baseRegister), 'registration at minimum boundaries').toBe(true)
    expect(validateRegister({ ...baseRegister, username: username64, email: email254 }),
      'registration at maximum lengths').toBe(true)
    expect(validateRegister({ ...baseRegister, role: 'PILOT' }), 'registration with role').toBe(true)
    for (const username of invalidUsernames) {
      expect(validateRegister({ ...baseRegister, username }),
        `invalid registration username ${JSON.stringify(username)}`).toBe(false)
    }
    for (const email of invalidEmails) {
      expect(validateRegister({ ...baseRegister, email }),
        `invalid registration email ${JSON.stringify(email)}`).toBe(false)
    }
    for (const username of ['ab', 'a'.repeat(65)]) {
      expect(validateRegister({ ...baseRegister, username }),
        `registration username length ${username.length}`).toBe(false)
    }
    expect(validateRegister({ ...baseRegister, email: email255 }), 'registration email length 255')
      .toBe(false)

    const validateUser = validateComponent('UserResponse')
    expect(openApi.components.schemas.UserResponse.required).toEqual(
      expect.arrayContaining(['id', 'username', 'name', 'email', 'role']),
    )
    expect(validateUser({ id: 1, username: 'pilot-name', name: 'Pilot Name', email: null, role: 'PILOT' }))
      .toBe(true)
    expect(validateUser({ id: 1, username: 'pilot-name', name: 'Pilot Name', role: 'PILOT' })).toBe(false)

    const validateUpdate = validateComponent('UserUpdateRequest')
    expect(openApi.components.schemas.UserUpdateRequest.required).toEqual(
      expect.arrayContaining(['name', 'username', 'role']),
    )
    expect(openApi.components.schemas.UserUpdateRequest.required).not.toContain('email')
    expect(openApi.components.schemas.UserUpdateRequest.required).not.toContain('password')
    expect(validateUpdate({ name: 'Pilot Name', username: 'pilot-name', email: null, role: 'PILOT' }))
      .toBe(true)
    expect(validateUpdate({ name: 'Pilot Name', username: 'pilot-name', role: 'PILOT' })).toBe(true)
    expect(validateUpdate({ name: 'Pilot Name', username: 'pilot-name', email: null, role: 'PILOT',
      password: 'ChangedPassword123!' })).toBe(true)
    const baseUpdate = { name: 'Pilot Name', username: 'abc', role: 'PILOT' }
    expect(validateUpdate(baseUpdate), 'update without optional fields').toBe(true)
    expect(validateUpdate({ ...baseUpdate, email: 'a@b.co' }), 'update with email').toBe(true)
    expect(validateUpdate({ ...baseUpdate, username: username64, email: email254 }),
      'update at maximum lengths').toBe(true)
    for (const field of ['name', 'username', 'role'] as const) {
      const body: Record<string, unknown> = { ...baseUpdate }
      delete body[field]
      expect(validateUpdate(body), `update missing required ${field}`).toBe(false)
    }
    for (const username of invalidUsernames) {
      expect(validateUpdate({ ...baseUpdate, username }),
        `invalid update username ${JSON.stringify(username)}`).toBe(false)
    }
    for (const email of invalidEmails) {
      expect(validateUpdate({ ...baseUpdate, email }),
        `invalid update email ${JSON.stringify(email)}`).toBe(false)
    }
    for (const username of ['ab', 'a'.repeat(65)]) {
      expect(validateUpdate({ ...baseUpdate, username }),
        `update username length ${username.length}`).toBe(false)
    }
    expect(validateUpdate({ ...baseUpdate, email: email255 }), 'update email length 255').toBe(false)
  })

  it('types and validates pilot image operations, binary media schemas, and backup pilot images', () => {
    expectTypeOf<Schemas['PilotResponse']['imageUrl']>().toEqualTypeOf<string>()
    expectTypeOf<Schemas['BackupDocument']['pilotImages']>()
      .toEqualTypeOf<Schemas['PilotImageRecord'][]>()
    expectTypeOf<Schemas['PilotImageRecord']>().toEqualTypeOf<{
      key: string; pilotKey: string; imageBase64: string;
    }>()
    expectTypeOf<paths['/api/pilots/{id}/image']['get']['responses'][200]['content']>()
      .toEqualTypeOf<{ 'image/png': string; 'image/svg+xml': string }>()
    expectTypeOf<paths['/api/pilots/{id}/image']['put']['requestBody']>()
      .toEqualTypeOf<{ content: { 'multipart/form-data': { file: string } } } | undefined>()
    expectTypeOf<paths['/api/pilots/{id}/image']['delete']['responses'][200]['content']>()
      .toEqualTypeOf<{ 'application/json': Schemas['PilotResponse'] }>()

    const get = openApi.paths['/api/pilots/{id}/image'].get
    const put = openApi.paths['/api/pilots/{id}/image'].put
    const del = openApi.paths['/api/pilots/{id}/image'].delete
    expect(get.operationId).toBe('getPilotImage')
    expect(put.operationId).toBe('uploadPilotImage')
    expect(del.operationId).toBe('deletePilotImage')
    expect(get.summary).toContain('placeholder image')
    expect(put.summary).toContain('assigned manager or administrator')
    expect(del.summary).toContain('assigned manager or administrator')
    expect(Object.keys(get.responses['200'].content ?? {}).sort())
      .toEqual(['image/png', 'image/svg+xml'])
    for (const mediaType of ['image/png', 'image/svg+xml']) {
      expect(get.responses['200'].content?.[mediaType]?.schema).toMatchObject({
        type: 'string', format: 'binary',
      })
    }

    const multipart = put.requestBody?.content?.['multipart/form-data']?.schema
    const validateMultipart = compileGeneratedSchema(multipart)
    expect(validateMultipart({ file: 'synthetic-binary' })).toBe(true)
    expect(validateMultipart({})).toBe(false)
    expect(validateMultipart({ other: 'synthetic-binary' })).toBe(false)
    expect(put.responses['200'].content?.['application/json']?.schema?.['$ref'])
      .toBe('#/components/schemas/PilotResponse')
    expect(del.responses['200'].content?.['application/json']?.schema?.['$ref'])
      .toBe('#/components/schemas/PilotResponse')
    for (const error of ['400', '401', '403', '404']) {
      expect(put.responses[error].content?.['application/json']?.schema?.['$ref'])
        .toBe('#/components/schemas/ApiErrorResponse')
      expect(del.responses[error].content?.['application/json']?.schema?.['$ref'])
        .toBe('#/components/schemas/ApiErrorResponse')
    }
    for (const error of ['400', '401', '404']) {
      expect(get.responses[error].content?.['application/json']?.schema?.['$ref'])
        .toBe('#/components/schemas/ApiErrorResponse')
    }

    const validatePilot = validateComponent('PilotResponse')
    const pilot = {
      id: 1, name: 'Test pilot', description: null, registration: null, managerIds: [7],
      imageUrl: '/api/pilots/1/image', flightCount: 0, totalDurationSeconds: 3725, lastFlightDate: null,
    }
    expect(validatePilot(pilot)).toBe(true)
    expect(validatePilot({ ...pilot, lastFlightDate: '2025-02-28' })).toBe(true)
    expect(validatePilot({ ...pilot, lastFlightDate: '2025-02-30' })).toBe(false)
    expect(validatePilot({ ...pilot, lastFlightDate: 20250228 })).toBe(false)
    const { lastFlightDate: _omittedLastFlight, ...withoutLastFlight } = pilot
    expect(validatePilot(withoutLastFlight)).toBe(false)
    expect(Object.keys(openApi.components.schemas.PilotResponse.properties ?? {})).toEqual([
      'id', 'name', 'description', 'registration', 'managerIds', 'imageUrl', 'flightCount',
      'totalDurationSeconds', 'lastFlightDate',
    ])
    expect(openApi.components.schemas.PilotResponse.properties?.lastFlightDate).toMatchObject({
      type: ['string', 'null'], format: 'date',
      description: "Date of the latest recorded flight for this pilot in the caller's preferred timezone, or null when the pilot has no recorded flights.",
    })
    const { imageUrl: _omitted, ...withoutImageUrl } = pilot
    expect(validatePilot(withoutImageUrl)).toBe(false)
    expect(validatePilot({ ...pilot, imageUrl: null })).toBe(false)
    expect(validatePilot({ ...pilot, imageUrl: 5 })).toBe(false)
    for (const [field, description] of [
      ['flightCount', 'Total number of recorded flights for this pilot; 0 when none exist.'],
      ['totalDurationSeconds', 'Sum of durationSeconds across all recorded flights for this pilot; 0 when none exist.'],
    ] as const) {
      const property = openApi.components.schemas.PilotResponse.properties?.[field] as Record<string, unknown>
      expect(property).toMatchObject({ type: 'integer', format: 'int64', minimum: 0, description })
      expect(property).not.toHaveProperty('maximum')
      expect(property).not.toHaveProperty('nullable')
      const validate = validateProperty('PilotResponse', field)
      for (const value of [0, 1, 761]) {
        expect(validate(value), `PilotResponse.${field} accepts ${value}`).toBe(true)
      }
      for (const value of [null, -1, 1.5, '1']) {
        expect(validate(value), `PilotResponse.${field} rejects ${String(value)}`).toBe(false)
      }
      const missing: Record<string, unknown> = { ...pilot }
      delete missing[field]
      expect(validatePilot(missing), `PilotResponse missing required ${field}`).toBe(false)
    }

    const backup = openApi.components.schemas.BackupDocument
    expect(backup.required).toContain('pilotImages')
    expect(backup.properties?.pilotImages).toMatchObject({
      type: 'array', items: { $ref: '#/components/schemas/PilotImageRecord' },
    })
    const validatePilotImage = validateComponent('PilotImageRecord')
    const image = { key: 'image-key', pilotKey: 'pilot-key', imageBase64: 'cG5n' }
    expect(validatePilotImage(image)).toBe(true)
    for (const field of ['key', 'pilotKey', 'imageBase64'] as const) {
      const { [field]: _omittedField, ...withoutField } = image
      expect(validatePilotImage(withoutField), `missing ${field}`).toBe(false)
      expect(validatePilotImage({ ...image, [field]: null }), `null ${field}`).toBe(false)
    }
  })
  it('documents battery export formats, parameters, response media types, and tracked stable declarations', () => {
    const operation = openApi.paths['/api/battery-transfers/export']?.get
    expect(operation).toBeDefined()
    expect(operation?.operationId).toBe('exportBatteryData')
    expect(operation?.summary).toContain('Export all battery data')
    expect(operation?.description).toContain('without filters')
    const parameters = operation?.parameters ?? []
    const format = parameters.find((parameter) => parameter.name === 'format')
    expect(format).toBeDefined()
    expect(format?.in).toBe('query')
    expect(format?.required).toBe(true)
    expect(format?.schema.type).toBe('string')
    expect(format?.schema.enum).toEqual(['json', 'sqlite', 'csv', 'xlsx'])
    const bom = parameters.find((parameter) => parameter.name === 'bom')
    expect(bom).toBeDefined()
    expect(bom?.in).toBe('query')
    expect(bom?.required).toBe(false)
    expect(bom?.schema.type).toBe('boolean')
    expect(bom?.schema.default).toBe(false)
    const accept = parameters.find((parameter) => parameter.name === 'Accept')
    expect(accept).toMatchObject({ in: 'header', required: false, schema: { type: 'string' } })

    const content = operation?.responses['200'].content ?? {}
    expect(Object.keys(content).sort()).toEqual([
      'application/json',
      'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
      'application/vnd.sqlite3',
      'text/csv; charset=UTF-8',
    ])
    expect(content['application/json']?.schema).toEqual({
      $ref: '#/components/schemas/BatteryTransferDocument',
    })
    for (const mediaType of [
      'application/vnd.sqlite3',
      'text/csv; charset=UTF-8',
      'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    ]) {
      expect(content[mediaType]?.schema, mediaType).toMatchObject({ type: 'string', format: 'binary' })
    }
    for (const status of ['400', '401']) {
      expect(operation?.responses[status]?.content?.['application/json']?.schema, status)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    expect(operation?.responses['406']).toBeDefined()
    expect(operation?.responses['406']?.content).toBeUndefined()

    const document = openApi.components.schemas.BatteryTransferDocument
    expect(new Set(document.required)).toEqual(new Set(['formatVersion', 'batteries', 'charges']))
    expect(Object.keys(document.properties ?? {}).sort()).toEqual(['batteries', 'charges', 'formatVersion'])
    expectTypeOf<Schemas['BatteryTransferDocument']>().toEqualTypeOf<{
      formatVersion: number
      batteries: Schemas['BatteryTransferBattery'][]
      charges: Schemas['BatteryTransferCharge'][]
    }>()
    expectTypeOf<Schemas['BatteryTransferBattery']>().toEqualTypeOf<{
      key: string
      pilotKeys: string[]
      name: string
      cellCount: number
      capacity: number
      cRating: number | null
      chargeCRating: number | null
      maxDischargeCRating: number | null
      manufacturer: string | null
      batteryType: string | null
      weightGrams: number | null
      cycles: number | null
      purchaseDate: string | null
      status: 'ACTIVE' | 'RETIRED'
    }>()
    expectTypeOf<Schemas['BatteryTransferCharge']>().toEqualTypeOf<{
      key: string
      batteryKey: string
      chargedAt: string
      capacityCharged: number
      cellVoltages: number[]
      cellResistances: number[] | null
    }>()

    const validateDocument = validateComponent('BatteryTransferDocument')
    const validateBattery = validateComponent('BatteryTransferBattery')
    const validateCharge = validateComponent('BatteryTransferCharge')
    const battery = {
      key: 'battery-key', pilotKeys: ['pilot-b'], name: 'Synthetic pack', cellCount: 3,
      capacity: 2200, cRating: null, chargeCRating: null, maxDischargeCRating: null,
      manufacturer: null, batteryType: null, weightGrams: null, cycles: null,
      purchaseDate: null, status: 'ACTIVE',
    }
    const charge = {
      key: 'charge-key', batteryKey: 'battery-key', chargedAt: '2026-01-02T03:04:05Z',
      capacityCharged: 1800.25, cellVoltages: [3.7, 3.71, 3.72], cellResistances: null,
    }
    expect(validateBattery(battery)).toBe(true)
    expect(validateBattery({ ...battery, status: 'UNKNOWN' })).toBe(false)
    expect(validateBattery({ ...battery, cRating: 'not-a-number' })).toBe(false)
    expect(validateBattery({ ...battery, pilotKeys: null })).toBe(false)
    expect(validateCharge(charge)).toBe(true)
    expect(validateCharge({ ...charge, cellResistances: [0.001, 0.002, 0.003] })).toBe(true)
    expect(validateCharge({ ...charge, cellResistances: 'not-an-array' })).toBe(false)
    expect(validateDocument({ formatVersion: 1, batteries: [battery], charges: [charge] })).toBe(true)
    expect(validateDocument({ formatVersion: 1, batteries: [battery] })).toBe(false)

    const tracked = readFileSync(path.resolve(process.cwd(), 'src/api/schema.d.ts'), 'utf8')
    expect(tracked).toContain('BatteryTransferDocument')
    expect(tracked).toContain('exportBatteryData')
    const temporaryDirectory = mkdtempSync(path.join(os.tmpdir(), 'flightlog-schema-repeat-'))
    try {
      const output = path.join(temporaryDirectory, 'schema.d.ts')
      execFileSync(process.execPath, [
        'node_modules/openapi-typescript/bin/cli.js',
        '../contracts/openapi.yaml',
        '--default-non-nullable', 'false',
        '-o', output,
      ], { cwd: process.cwd(), stdio: 'pipe' })
      expect(readFileSync(output, 'utf8')).toBe(tracked)
    } finally {
      rmSync(temporaryDirectory, { recursive: true, force: true })
    }
  })


  it('validates the battery health response schemas and tracked declarations', () => {
    const operation = openApi.paths['/api/battery-health'].get
    expect(operation?.operationId).toBe('health')
    expect(operation?.parameters ?? []).toEqual([])
    expect(operation?.responses['200']?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/BatteryHealthResponse' })
    for (const status of ['400', '401']) {
      expect(operation?.responses[status]?.content?.['application/json']?.schema, status)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    expect(operation?.responses['403']).toBeUndefined()

    expectTypeOf<Schemas['BatteryHealthResponse']>().toEqualTypeOf<{
      batteries: Schemas['BatteryHealthBatteryResponse'][]
    }>()
    expectTypeOf<Schemas['BatteryHealthBatteryResponse']>().toEqualTypeOf<{
      id: number
      name: string
      cellCount: number
      capacity: number
      cycles: number | null
      status: 'ACTIVE' | 'RETIRED'
      pilots: Schemas['BatteryPilotResponse'][]
      charges: Schemas['ChargeResponse'][]
    }>()
    expectTypeOf<paths['/api/battery-health']['get']['responses'][200]['content']['application/json']>()
      .toEqualTypeOf<Schemas['BatteryHealthResponse']>()
    expectTypeOf<Schemas['ChargeResponse']>().toEqualTypeOf<{
      id: number
      batteryId: number
      chargedAt: string
      capacityCharged: number
      cellVoltages: number[]
      cellResistances: number[] | null
      healthScore: number | null
    }>()
    expectTypeOf<BatteryHealthSummaryResponse>().toEqualTypeOf<{
      score: number | null
      status: 'GOOD' | 'FAIR' | 'POOR' | 'UNKNOWN'
      trend: 'IMPROVING' | 'STABLE' | 'DECLINING' | 'UNKNOWN'
    }>()
    expectTypeOf<BatteryHealthStatus>().toEqualTypeOf<'GOOD' | 'FAIR' | 'POOR' | 'UNKNOWN'>()
    expectTypeOf<BatteryHealthTrend>().toEqualTypeOf<'IMPROVING' | 'STABLE' | 'DECLINING' | 'UNKNOWN'>()
    expectTypeOf<ChargeResponse['healthScore']>().toEqualTypeOf<number | null>()
    expectTypeOf<Schemas['BatteryPilotResponse']>().toEqualTypeOf<{ id: number; name: string }>()

    const healthSchema = openApi.components.schemas.BatteryHealthResponse
    expect(Object.keys(healthSchema.properties ?? {}).sort()).toEqual(['batteries'])
    expect([...(healthSchema.required ?? [])].sort()).toEqual(['batteries'])
    const batterySchema = openApi.components.schemas.BatteryHealthBatteryResponse
    const batteryFields = ['capacity', 'cellCount', 'charges', 'cycles', 'id', 'name', 'pilots', 'status']
    expect(Object.keys(batterySchema.properties ?? {}).sort()).toEqual(batteryFields)
    expect([...(batterySchema.required ?? [])].sort()).toEqual(batteryFields)

    const validateHealth = validateComponent('BatteryHealthResponse')
    const validateBattery = validateComponent('BatteryHealthBatteryResponse')
    const validateCharge = validateComponent('ChargeResponse')
    const charge = {
      id: 1, batteryId: 2, chargedAt: '2026-01-02T03:04:05Z', capacityCharged: 1800.25,
      cellVoltages: [3.7, 3.71, 3.72], cellResistances: null, healthScore: null,
    }
    const pack = {
      id: 2, name: 'Synthetic pack', cellCount: 3, capacity: 2200, cycles: null,
      status: 'ACTIVE', pilots: [{ id: 7, name: 'Synthetic pilot' }], charges: [charge],
    }
    expect(validateCharge(charge), 'null resistance and null health score').toBe(true)
    expect(validateCharge({ ...charge, cellResistances: [0.01, 0.02, 0.03] })).toBe(true)
    expect(validateCharge({ ...charge, cellResistances: [] })).toBe(false)
    expect(validateCharge({ ...charge, cellResistances: [0] })).toBe(false)
    expect(validateCharge({ ...charge, cellVoltages: null })).toBe(false)
    for (const score of [0, 50, 100]) {
      expect(validateCharge({ ...charge, healthScore: score }), `valid healthScore ${score}`).toBe(true)
    }
    for (const score of [-1, 101, 1.5, '86']) {
      expect(validateCharge({ ...charge, healthScore: score }), `invalid healthScore ${score}`).toBe(false)
    }
    const { healthScore: _healthScore, ...withoutHealthScore } = charge
    expect(validateCharge(withoutHealthScore), 'missing healthScore').toBe(false)

    const summarySchema = openApi.components.schemas.BatteryHealthSummaryResponse
    expect(Object.keys(summarySchema.properties ?? {}).sort()).toEqual(['score', 'status', 'trend'])
    expect([...(summarySchema.required ?? [])].sort()).toEqual(['score', 'status', 'trend'])
    expect(openApi.components.schemas.BatteryResponse.properties?.health).toMatchObject({
      $ref: '#/components/schemas/BatteryHealthSummaryResponse',
    })
    expect(openApi.components.schemas.BatteryResponse.required ?? []).toContain('health')
    expect(openApi.components.schemas.ChargeResponse.required ?? []).toContain('healthScore')
    expect(openApi.components.schemas.ChargeResponse.properties?.healthScore).toMatchObject({
      type: ['integer', 'null'], format: 'int32', minimum: 0, maximum: 100,
    })
    const validateSummary = validateComponent('BatteryHealthSummaryResponse')
    expect(validateSummary({ score: null, status: 'UNKNOWN', trend: 'UNKNOWN' })).toBe(true)
    for (const summary of [
      { score: null, status: 'GOOD', trend: 'STABLE' },
      { score: 0, status: 'GOOD', trend: 'IMPROVING' },
      { score: 100, status: 'FAIR', trend: 'DECLINING' },
      { score: 86, status: 'POOR', trend: 'UNKNOWN' },
    ]) {
      expect(validateSummary(summary), JSON.stringify(summary)).toBe(true)
    }
    for (const summary of [
      { score: 86, status: 'GOOD' },
      {},
      { score: -1, status: 'GOOD', trend: 'STABLE' },
      { score: 101, status: 'GOOD', trend: 'STABLE' },
      { score: 86.5, status: 'GOOD', trend: 'STABLE' },
      { score: 86, status: 'GREAT', trend: 'STABLE' },
      { score: 86, status: 'GOOD', trend: 'FALLING' },
      { score: 86, status: null, trend: 'STABLE' },
      { score: 86, status: 'GOOD', trend: null },
    ]) {
      expect(validateSummary(summary), JSON.stringify(summary)).toBe(false)
    }
    expect(validateBattery(pack), 'valid health battery with null cycles').toBe(true)
    expect(validateBattery({ ...pack, cycles: 0 })).toBe(true)
    expect(validateBattery({ ...pack, cycles: 2147483647 })).toBe(true)
    for (const cycles of [-1, 1.5, 2147483648]) {
      expect(validateBattery({ ...pack, cycles }), `invalid cycles ${cycles}`).toBe(false)
    }
    expect(validateBattery({ ...pack, cellCount: 0 })).toBe(false)
    expect(validateBattery({ ...pack, cellCount: 1.5 })).toBe(false)
    expect(validateBattery({ ...pack, capacity: 0 })).toBe(false)
    expect(validateBattery({ ...pack, capacity: 'not-a-number' })).toBe(false)
    expect(validateBattery({ ...pack, status: 'UNKNOWN' })).toBe(false)
    expect(validateBattery({ ...pack, pilots: null })).toBe(false)
    expect(validateBattery({ ...pack, charges: null })).toBe(false)
    expect(validateBattery({ ...pack, pilots: [{ id: 7 }] })).toBe(false)
    expect(validateBattery({ ...pack, pilots: [{ id: 7, name: null }] })).toBe(false)
    const { cycles: _cycles, ...withoutCycles } = pack
    expect(validateBattery(withoutCycles), 'missing cycles').toBe(false)
    const { pilots: _pilots, ...withoutPilots } = pack
    expect(validateBattery(withoutPilots), 'missing pilots').toBe(false)
    const { charges: _charges, ...withoutCharges } = pack
    expect(validateBattery(withoutCharges), 'missing charges').toBe(false)
    expect(validateHealth({ batteries: [pack] })).toBe(true)
    expect(validateHealth({})).toBe(false)
    expect(validateHealth({ batteries: null })).toBe(false)
    expect(validateHealth({ batteries: [withoutCycles] })).toBe(false)

    const tracked = readFileSync(path.resolve(process.cwd(), 'src/api/schema.d.ts'), 'utf8')
    expect(tracked).toContain('BatteryHealthResponse')
    expect(tracked).toContain('BatteryHealthBatteryResponse')
    expect(tracked).toContain('BatteryHealthSummaryResponse')
    expect(tracked).toContain('healthScore')
    expect(tracked).toContain('"/api/battery-health"')
    expect(tracked).toContain('get: operations["health"]')
    const declaredTypes = readFileSync(path.resolve(process.cwd(), 'src/api/types.ts'), 'utf8')
    expect(declaredTypes).toContain('export type BatteryHealthSummaryResponse')
    expect(declaredTypes).toContain('export type BatteryHealthStatus')
    expect(declaredTypes).toContain('export type BatteryHealthTrend')
    const temporaryDirectory = mkdtempSync(path.join(os.tmpdir(), 'flightlog-health-schema-repeat-'))
    try {
      const output = path.join(temporaryDirectory, 'schema.d.ts')
      execFileSync(process.execPath, [
        'node_modules/openapi-typescript/bin/cli.js',
        '../contracts/openapi.yaml',
        '--default-non-nullable', 'false',
        '-o', output,
      ], { cwd: process.cwd(), stdio: 'pipe' })
      expect(readFileSync(output, 'utf8')).toBe(tracked)
    } finally {
      rmSync(temporaryDirectory, { recursive: true, force: true })
    }
  })

  it('validates the flight statistics response schemas and tracked declarations', () => {
    type StatisticsResponse = Schemas['FlightStatisticsResponse']
    type StatisticsQuery =
      NonNullable<paths['/api/flight-statistics']['get']['parameters']['query']>
    expectTypeOf<StatisticsResponse['summary']['flightCount']>().toEqualTypeOf<number>()
    expectTypeOf<StatisticsResponse['durationDistribution']['histogram'][number]['maximumSeconds']>()
      .toEqualTypeOf<number | null>()
    expectTypeOf<StatisticsResponse['rankings']['airfields'][number]['airfieldId']>()
      .toEqualTypeOf<number | null>()
    expectTypeOf<StatisticsResponse['rankings']['airfields'][number]['name']>()
      .toEqualTypeOf<string | null>()
    expectTypeOf<StatisticsResponse['rankings']['pilots'][number]['name']>().toEqualTypeOf<string>()
    expectTypeOf<StatisticsResponse['batteryUsage']['averageBatteryPacksPerFlight']>().toEqualTypeOf<number>()
    expectTypeOf<StatisticsQuery['pilotId']>().toEqualTypeOf<number | undefined>()
    expectTypeOf<StatisticsQuery['fromDate']>().toEqualTypeOf<string | undefined>()

    const expectedProperties: Record<string, string[]> = {
      FlightStatisticsResponse: ['summary', 'timeline', 'durationDistribution', 'timePatterns', 'rankings',
        'batteryUsage', 'yearOverYear'],
      FlightStatisticsSummaryResponse: ['flightCount', 'totalDurationSeconds', 'averageDurationSeconds',
        'medianDurationSeconds', 'totalTakeoffs', 'totalLandings'],
      FlightStatisticsTimelineResponse: ['daily', 'monthly'],
      FlightStatisticsDayResponse: ['date', 'flights'],
      FlightStatisticsMonthResponse: ['year', 'month', 'flights', 'totalDurationSeconds'],
      FlightStatisticsDurationDistributionResponse: ['histogram', 'shortestDurationSeconds',
        'longestDurationSeconds', 'p10Seconds', 'p25Seconds', 'p50Seconds', 'p75Seconds', 'p90Seconds'],
      FlightStatisticsDurationBucketResponse: ['label', 'minimumSeconds', 'maximumSeconds', 'flights'],
      FlightStatisticsTimePatternsResponse: ['weekdays', 'hours', 'months'],
      FlightStatisticsPeriodResponse: ['key', 'flights', 'totalDurationSeconds'],
      FlightStatisticsRankingsResponse: ['pilots', 'models', 'airfields'],
      FlightStatisticsRankingResponse: ['id', 'name', 'flights', 'totalDurationSeconds'],
      FlightStatisticsAirfieldRankingResponse: ['airfieldId', 'name', 'flights', 'totalDurationSeconds'],
      FlightStatisticsBatteryUsageResponse: ['totalBatteryPacks', 'averageBatteryPacksPerFlight', 'batteries'],
      FlightStatisticsBatteryResponse: ['batteryId', 'name', 'flights', 'totalDurationSeconds'],
      FlightStatisticsYearOverYearResponse: ['years'],
      FlightStatisticsYearResponse: ['year', 'flights', 'totalDurationSeconds', 'months'],
    }
    const expectedNullable: Record<string, string[]> = {
      FlightStatisticsDurationBucketResponse: ['maximumSeconds'],
      FlightStatisticsAirfieldRankingResponse: ['airfieldId', 'name'],
    }
    for (const [name, properties] of Object.entries(expectedProperties)) {
      const schema = openApi.components.schemas[name]
      expect(schema, name).toBeDefined()
      expect(Object.keys(schema.properties ?? {}).sort(), name + ' properties')
        .toEqual([...properties].sort())
      expect([...(schema.required ?? [])].sort(), name + ' required')
        .toEqual([...properties].sort())
      const nullable = Object.entries(schema.properties ?? {})
        .filter(([, property]) => Array.isArray((property as { type?: unknown }).type)
          && ((property as { type: string[] }).type).includes('null'))
        .map(([field]) => field)
        .sort()
      expect(nullable, name + ' nullable').toEqual([...(expectedNullable[name] ?? [])].sort())
    }

    const summaryProperties = openApi.components.schemas.FlightStatisticsSummaryResponse.properties ?? {}
    for (const field of expectedProperties.FlightStatisticsSummaryResponse) {
      expect(summaryProperties[field]).toMatchObject({ type: 'integer', format: 'int64', minimum: 0 })
      expect(summaryProperties[field]).not.toHaveProperty('maximum')
    }
    expect(openApi.components.schemas.FlightStatisticsMonthResponse.properties?.month)
      .toMatchObject({ type: 'integer', format: 'int32', minimum: 1, maximum: 12 })
    expect(openApi.components.schemas.FlightStatisticsMonthResponse.properties?.year)
      .toMatchObject({ type: 'integer', format: 'int32', minimum: 1 })
    expect(openApi.components.schemas.FlightStatisticsYearResponse.properties?.year)
      .toMatchObject({ type: 'integer', format: 'int32', minimum: 1 })
    expect(openApi.components.schemas.FlightStatisticsDayResponse.properties?.date)
      .toMatchObject({ type: 'string', format: 'date' })
    const bucketProperties = openApi.components.schemas.FlightStatisticsDurationBucketResponse.properties ?? {}
    expect(bucketProperties.maximumSeconds).toEqual({
      type: ['integer', 'null'],
      format: 'int64',
      minimum: 0,
      description: 'Exclusive upper bound in seconds; null only for the final open-ended bucket.',
    })
    const airfieldProperties = openApi.components.schemas.FlightStatisticsAirfieldRankingResponse.properties ?? {}
    expect(airfieldProperties.airfieldId).toEqual({
      type: ['integer', 'null'],
      format: 'int64',
      description: 'Readable airfield ID; null only for the combined hidden-airfield entry.',
    })
    expect(airfieldProperties.name).toEqual({
      type: ['string', 'null'],
      description: 'Readable airfield name; null only for the combined hidden-airfield entry.',
    })
    expect(openApi.components.schemas.FlightStatisticsBatteryUsageResponse.properties
      ?.averageBatteryPacksPerFlight).toEqual({
      type: 'number',
      minimum: 0,
      description: 'Mean number of distinct batteries per matching flight, rounded half up to two decimal places; 0 when no flights match.',
    })
    const integerFields: Array<[string, string]> = [
      ['FlightStatisticsSummaryResponse', 'flightCount'],
      ['FlightStatisticsSummaryResponse', 'totalDurationSeconds'],
      ['FlightStatisticsSummaryResponse', 'averageDurationSeconds'],
      ['FlightStatisticsSummaryResponse', 'medianDurationSeconds'],
      ['FlightStatisticsSummaryResponse', 'totalTakeoffs'],
      ['FlightStatisticsSummaryResponse', 'totalLandings'],
      ['FlightStatisticsDayResponse', 'flights'],
      ['FlightStatisticsMonthResponse', 'flights'],
      ['FlightStatisticsMonthResponse', 'totalDurationSeconds'],
      ['FlightStatisticsDurationDistributionResponse', 'shortestDurationSeconds'],
      ['FlightStatisticsDurationDistributionResponse', 'longestDurationSeconds'],
      ['FlightStatisticsDurationDistributionResponse', 'p10Seconds'],
      ['FlightStatisticsDurationDistributionResponse', 'p25Seconds'],
      ['FlightStatisticsDurationDistributionResponse', 'p50Seconds'],
      ['FlightStatisticsDurationDistributionResponse', 'p75Seconds'],
      ['FlightStatisticsDurationDistributionResponse', 'p90Seconds'],
      ['FlightStatisticsDurationBucketResponse', 'minimumSeconds'],
      ['FlightStatisticsDurationBucketResponse', 'flights'],
      ['FlightStatisticsPeriodResponse', 'flights'],
      ['FlightStatisticsPeriodResponse', 'totalDurationSeconds'],
      ['FlightStatisticsRankingResponse', 'id'],
      ['FlightStatisticsRankingResponse', 'flights'],
      ['FlightStatisticsRankingResponse', 'totalDurationSeconds'],
      ['FlightStatisticsAirfieldRankingResponse', 'flights'],
      ['FlightStatisticsAirfieldRankingResponse', 'totalDurationSeconds'],
      ['FlightStatisticsBatteryUsageResponse', 'totalBatteryPacks'],
      ['FlightStatisticsBatteryResponse', 'batteryId'],
      ['FlightStatisticsBatteryResponse', 'flights'],
      ['FlightStatisticsBatteryResponse', 'totalDurationSeconds'],
      ['FlightStatisticsYearResponse', 'flights'],
      ['FlightStatisticsYearResponse', 'totalDurationSeconds'],
    ]
    for (const [schemaName, field] of integerFields) {
      const property = openApi.components.schemas[schemaName].properties?.[field]
      expect(property, schemaName + '.' + field).toMatchObject({
        type: 'integer', format: 'int64', minimum: 0,
      })
      expect(property, schemaName + '.' + field).not.toHaveProperty('maximum')
    }

    const statisticsOperation = openApi.paths['/api/flight-statistics'].get
    expect(statisticsOperation.operationId).toBe('getFlightStatistics')
    expect(statisticsOperation.summary).toBe('Get aggregated flight statistics')
    expect(statisticsOperation.description).toBe(
      'Returns headline totals, a flight timeline, duration distribution, time patterns, rankings, battery usage, '
      + 'and year-over-year statistics for the matching flights. All authenticated roles can read it; airfields the '
      + 'caller cannot read are grouped as one hidden entry in airfield rankings. The response is a single aggregate '
      + 'object and is not paginated.')
    expect(statisticsOperation.parameters.map((parameter) => parameter.name)).toEqual([
      'pilotId', 'modelId', 'airfieldId', 'batteryId', 'fromDate', 'toDate',
    ])
    for (const parameter of statisticsOperation.parameters) {
      expect(parameter.in).toBe('query')
      expect(parameter.required).toBe(false)
      expect(parameter.description).toBeTruthy()
      if (parameter.name.endsWith('Id')) {
        expect(parameter.schema).toMatchObject({ type: 'integer', format: 'int64' })
      } else {
        expect(parameter.schema).toMatchObject({ type: 'string', format: 'date' })
      }
    }
    expect(Object.keys(statisticsOperation.responses).sort()).toEqual(['200', '400', '401'])
    expect(statisticsOperation.responses['200'].content?.['application/json'].schema)
      .toEqual({ $ref: '#/components/schemas/FlightStatisticsResponse' })
    for (const status of ['400', '401']) {
      expect(statisticsOperation.responses[status].content?.['application/json'].schema)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }

    const bucket = (label: string, minimumSeconds: number, maximumSeconds: number | null, flights: number) => ({
      label, minimumSeconds, maximumSeconds, flights,
    })
    const period = (key: string) => ({ key, flights: 1, totalDurationSeconds: 60 })
    const monthEntry = (year: number, month: number, flights = 0, totalDurationSeconds = 0) => ({
      year, month, flights, totalDurationSeconds,
    })
    const validBucket = bucket('60 min or more', 3600, null, 1)
    const validAirfield = { airfieldId: null, name: null, flights: 1, totalDurationSeconds: 60 }
    const valid = {
      summary: { flightCount: 2, totalDurationSeconds: 120, averageDurationSeconds: 60,
        medianDurationSeconds: 60, totalTakeoffs: 2, totalLandings: 2 },
      timeline: { daily: [{ date: '2025-01-01', flights: 1 }], monthly: [monthEntry(2025, 1, 2, 120)] },
      durationDistribution: {
        histogram: [bucket('Under 1 min', 0, 60, 1), validBucket],
        shortestDurationSeconds: 30,
        longestDurationSeconds: 60,
        p10Seconds: 30,
        p25Seconds: 30,
        p50Seconds: 60,
        p75Seconds: 60,
        p90Seconds: 60,
      },
      timePatterns: { weekdays: [period('MONDAY')], hours: [period('0')], months: [period('1')] },
      rankings: {
        pilots: [{ id: 1, name: 'Pilot', flights: 1, totalDurationSeconds: 60 }],
        models: [{ id: 2, name: 'Model', flights: 1, totalDurationSeconds: 60 }],
        airfields: [{ airfieldId: 3, name: 'Field', flights: 1, totalDurationSeconds: 60 }, validAirfield],
      },
      batteryUsage: { totalBatteryPacks: 1, averageBatteryPacksPerFlight: 0.5,
        batteries: [{ batteryId: 4, name: 'Pack', flights: 1, totalDurationSeconds: 60 }] },
      yearOverYear: { years: [{ year: 2025, flights: 2, totalDurationSeconds: 120,
        months: Array.from({ length: 12 }, (_, index) => monthEntry(2025, index + 1, 2, 120)) }] },
    }
    const validateResponse = validateComponent('FlightStatisticsResponse')
    expect(validateResponse(valid), 'valid complete statistics response').toBe(true)
    expect(validateComponent('FlightStatisticsDurationBucketResponse')(validBucket)).toBe(true)
    expect(validateComponent('FlightStatisticsDurationBucketResponse')({ ...validBucket, maximumSeconds: 60 }))
      .toBe(true)
    expect(validateComponent('FlightStatisticsAirfieldRankingResponse')(validAirfield)).toBe(true)
    expect(validateComponent('FlightStatisticsAirfieldRankingResponse')({
      airfieldId: 3, name: 'Field', flights: 1, totalDurationSeconds: 60,
    })).toBe(true)

    const schemaInstances: Record<string, Record<string, unknown>> = {
      FlightStatisticsResponse: valid,
      FlightStatisticsSummaryResponse: valid.summary,
      FlightStatisticsTimelineResponse: valid.timeline,
      FlightStatisticsDayResponse: valid.timeline.daily[0],
      FlightStatisticsMonthResponse: valid.timeline.monthly[0],
      FlightStatisticsDurationDistributionResponse: valid.durationDistribution,
      FlightStatisticsDurationBucketResponse: valid.durationDistribution.histogram[0],
      FlightStatisticsTimePatternsResponse: valid.timePatterns,
      FlightStatisticsPeriodResponse: valid.timePatterns.weekdays[0],
      FlightStatisticsRankingsResponse: valid.rankings,
      FlightStatisticsRankingResponse: valid.rankings.pilots[0],
      FlightStatisticsAirfieldRankingResponse: validAirfield,
      FlightStatisticsBatteryUsageResponse: valid.batteryUsage,
      FlightStatisticsBatteryResponse: valid.batteryUsage.batteries[0],
      FlightStatisticsYearOverYearResponse: valid.yearOverYear,
      FlightStatisticsYearResponse: valid.yearOverYear.years[0],
    }
    for (const [schemaName, properties] of Object.entries(expectedProperties)) {
      const validate = validateComponent(schemaName)
      const instance = schemaInstances[schemaName]
      expect(validate(instance), schemaName + ' valid instance').toBe(true)
      const nullable = new Set(expectedNullable[schemaName] ?? [])
      for (const field of properties) {
        if (nullable.has(field)) continue
        expect(validate({ ...instance, [field]: null }), `${schemaName}.${field} must reject explicit null`)
          .toBe(false)
      }
    }

    const invalid: Array<[string, unknown]> = [
      ['missing summary', { ...valid, summary: undefined }],
      ['missing yearOverYear', { ...valid, yearOverYear: undefined }],
      ['null summary', { ...valid, summary: null }],
      ['null history', { ...valid, durationDistribution: { ...valid.durationDistribution, histogram: null } }],
      ['negative flightCount', { ...valid, summary: { ...valid.summary, flightCount: -1 } }],
      ['null flightCount', { ...valid, summary: { ...valid.summary, flightCount: null } }],
      ['fractional flightCount', { ...valid, summary: { ...valid.summary, flightCount: 1.5 } }],
      ['null totalDurationSeconds', { ...valid, summary: { ...valid.summary, totalDurationSeconds: null } }],
      ['negative duration percentile', { ...valid, durationDistribution: {
        ...valid.durationDistribution, p50Seconds: -2 } }],
      ['null date', { ...valid, timeline: { ...valid.timeline, daily: [
        { date: '2025-01-01', flights: null }] } }],
      ['invalid date', { ...valid, timeline: { ...valid.timeline, daily: [
        { date: '2025-02-30', flights: 1 }] } }],
      ['month 0', { ...valid, timeline: { ...valid.timeline, monthly: [monthEntry(2025, 0)] } }],
      ['month 13', { ...valid, timeline: { ...valid.timeline, monthly: [monthEntry(2025, 13)] } }],
      ['year 0', { ...valid, yearOverYear: { years: [{ ...valid.yearOverYear.years[0], year: 0 }] } }],
      ['null bucket label', { ...valid, durationDistribution: { ...valid.durationDistribution, histogram: [
        { ...validBucket, label: null }] } }],
      ['string maximumSeconds', { ...valid, durationDistribution: {
        ...valid.durationDistribution, histogram: [{ ...validBucket, maximumSeconds: '60' }] } }],
      ['null minimumSeconds', { ...valid, durationDistribution: {
        ...valid.durationDistribution, histogram: [{ ...validBucket, minimumSeconds: null }] } }],
      ['negative bucket flights', { ...valid, durationDistribution: {
        ...valid.durationDistribution, histogram: [{ ...validBucket, flights: -1 }] } }],
      ['null period key', { ...valid, timePatterns: { ...valid.timePatterns, weekdays: [
        { key: null, flights: 1, totalDurationSeconds: 60 }] } }],
      ['null pilot ranking id', { ...valid, rankings: { ...valid.rankings, pilots: [
        { id: null, name: 'Pilot', flights: 1, totalDurationSeconds: 60 }] } }],
      ['null pilot ranking name', { ...valid, rankings: { ...valid.rankings, pilots: [
        { id: 1, name: null, flights: 1, totalDurationSeconds: 60 }] } }],
      ['string airfieldId', { ...valid, rankings: { ...valid.rankings, airfields: [
        { ...validAirfield, airfieldId: '3' }] } }],
      ['null airfield flights', { ...valid, rankings: { ...valid.rankings, airfields: [
        { ...validAirfield, flights: null }] } }],
      ['null average battery packs', { ...valid, batteryUsage: {
        ...valid.batteryUsage, averageBatteryPacksPerFlight: null } }],
      ['negative average battery packs', { ...valid, batteryUsage: {
        ...valid.batteryUsage, averageBatteryPacksPerFlight: -0.01 } }],
      ['null battery name', { ...valid, batteryUsage: { ...valid.batteryUsage, batteries: [
        { batteryId: 4, name: null, flights: 1, totalDurationSeconds: 60 }] } }],
      ['null months array', { ...valid, yearOverYear: { years: [
        { ...valid.yearOverYear.years[0], months: null }] } }],
      ['null month number', { ...valid, yearOverYear: { years: [
        { ...valid.yearOverYear.years[0], months: [{ year: 2025, month: null, flights: 0,
          totalDurationSeconds: 0 }] }] } }],
    ]
    for (const [label, candidate] of invalid) {
      expect(validateResponse(candidate), label).toBe(false)
    }

    const tracked = readFileSync(path.resolve(process.cwd(), 'src/api/schema.d.ts'), 'utf8')
    for (const name of Object.keys(expectedProperties)) {
      expect(tracked).toContain(name)
    }
    expect(tracked).toContain('"/api/flight-statistics"')
    expect(tracked).toContain('get: operations["getFlightStatistics"]')
    const declaredTypes = readFileSync(path.resolve(process.cwd(), 'src/api/types.ts'), 'utf8')
    expect(declaredTypes).toContain('export type FlightStatisticsResponse')
    expect(declaredTypes).toContain('export type FlightStatisticsQuery')
    const temporaryDirectory = mkdtempSync(path.join(os.tmpdir(), 'flightlog-statistics-schema-repeat-'))
    try {
      const output = path.join(temporaryDirectory, 'schema.d.ts')
      execFileSync(process.execPath, [
        'node_modules/openapi-typescript/bin/cli.js',
        '../contracts/openapi.yaml',
        '--default-non-nullable', 'false',
        '-o', output,
      ], { cwd: process.cwd(), stdio: 'pipe' })
      expect(readFileSync(output, 'utf8')).toBe(tracked)
    } finally {
      rmSync(temporaryDirectory, { recursive: true, force: true })
    }
  })


  it('validates the flight-day response schema and tracked declarations', () => {
    type FlightDay = Schemas['FlightDayResponse']
    type FlightDayQuery = NonNullable<paths['/api/flight-days']['get']['parameters']['query']>
    expectTypeOf<FlightDay['date']>().toEqualTypeOf<string>()
    expectTypeOf<FlightDay['airfieldId']>().toEqualTypeOf<number | null>()
    expectTypeOf<FlightDay['airfieldName']>().toEqualTypeOf<string | null>()
    expectTypeOf<FlightDay['flightCount']>().toEqualTypeOf<number>()
    expectTypeOf<FlightDay['totalDurationSeconds']>().toEqualTypeOf<number>()
    expectTypeOf<FlightDay['firstTakeoffAt']>().toEqualTypeOf<string>()
    expectTypeOf<FlightDay['lastLandingAt']>().toEqualTypeOf<string>()
    expectTypeOf<FlightDayResponse>().toEqualTypeOf<FlightDay>()
    expectTypeOf<FlightDayListQuery>().toEqualTypeOf<FlightDayQuery>()
    expectTypeOf<FlightDayQuery>().toEqualTypeOf<{
      page?: number; size?: number; pilotId?: number; modelId?: number; airfieldId?: number;
      batteryId?: number; fromDate?: string; toDate?: string;
    }>()

    const schema = openApi.components.schemas.FlightDayResponse
    expect(schema).toBeDefined()
    const properties = (schema.properties ?? {}) as Record<string, Record<string, unknown>>
    const expectedProperties = [
      'date', 'airfieldId', 'airfieldName', 'flightCount', 'totalDurationSeconds',
      'firstTakeoffAt', 'lastLandingAt',
    ]
    expect(Object.keys(properties).sort()).toEqual([...expectedProperties].sort())
    expect([...(schema.required ?? [])].sort()).toEqual([...expectedProperties].sort())
    expect(properties.date).toEqual({
      type: 'string',
      format: 'date',
      description: 'UTC takeoff date shared by every flight in this flying-day group.',
    })
    expect(properties.airfieldId).toEqual({
      type: ['integer', 'null'],
      format: 'int64',
      description: 'Readable airfield ID for this flying-day group; null only for the combined '
        + 'hidden-airfield group on the same UTC date.',
    })
    expect(properties.airfieldName).toEqual({
      type: ['string', 'null'],
      description: 'Readable airfield name for this flying-day group; null only for the combined '
        + 'hidden-airfield group on the same UTC date.',
    })
    expect(properties.flightCount).toEqual({
      type: 'integer',
      format: 'int64',
      description: 'Number of matching flights in this UTC date and airfield group; each flight counts once '
        + 'regardless of batteries or takeoff/landing count, and the value is never 0 because a day without '
        + 'matching flights has no group.',
      minimum: 0,
    })
    expect(properties.totalDurationSeconds).toEqual({
      type: 'integer',
      format: 'int64',
      description: 'Sum of durationSeconds in seconds for matching flights in this UTC date and airfield group; '
        + 'each flight counts once regardless of batteries or takeoff/landing count, and the value is never 0 '
        + 'because every group has at least one flight.',
      minimum: 0,
    })
    expect(properties.firstTakeoffAt).toEqual({
      type: 'string',
      format: 'date-time',
      description: 'Earliest takeoffAt instant in UTC among the matching flights in this UTC date and airfield '
        + 'group; every group has at least one flight.',
    })
    expect(properties.lastLandingAt).toEqual({
      type: 'string',
      format: 'date-time',
      description: 'Latest takeoffAt plus durationSeconds instant in UTC among the matching flights in this UTC '
        + 'date and airfield group; every group has at least one flight.',
    })
    const nullable = Object.entries(properties)
      .filter(([, property]) => Array.isArray(property.type) && (property.type as string[]).includes('null'))
      .map(([field]) => field)
      .sort()
    expect(nullable).toEqual(['airfieldId', 'airfieldName'])

    const operation = openApi.paths['/api/flight-days'].get
    expect(operation.operationId).toBe('listFlightDays')
    expect(operation.summary).toBe('List flying-day summaries grouped by UTC takeoff date and airfield')
    expect(operation.description).toBe(
      'Returns one paginated page of flying-day summaries for the matching flights. Flights group by their UTC '
      + 'takeoff date and each airfield the caller can read; matching flights at airfields the caller cannot read '
      + 'combine into one hidden group per UTC date with null airfield identity. All authenticated roles can read '
      + 'it, and it writes no row or audit entry.')
    expect(operation.parameters.map((parameter) => [parameter.name, parameter.in, parameter.required]))
      .toEqual([
        ['pilotId', 'query', false], ['modelId', 'query', false], ['airfieldId', 'query', false],
        ['batteryId', 'query', false], ['fromDate', 'query', false], ['toDate', 'query', false],
        ['page', 'query', false], ['size', 'query', false],
      ])
    for (const parameter of operation.parameters) {
      expect(parameter.description, `${parameter.name} description`).toMatch(/\S/u)
      if (parameter.name.endsWith('Id')) {
        expect(parameter.schema, parameter.name).toMatchObject({ type: 'integer', format: 'int64' })
      } else if (parameter.name === 'fromDate' || parameter.name === 'toDate') {
        expect(parameter.schema, parameter.name).toMatchObject({ type: 'string', format: 'date' })
      }
    }
    expect(operation.parameters.find((parameter) => parameter.name === 'page')?.schema).toMatchObject({
      type: 'integer', format: 'int32', default: 0, minimum: 0,
    })
    expect(operation.parameters.find((parameter) => parameter.name === 'size')?.schema).toMatchObject({
      type: 'integer', format: 'int32', default: 20, minimum: 1, maximum: 100,
    })
    expect(Object.keys(operation.responses).sort()).toEqual(['200', '400', '401'])
    expect(operation.responses['200'].content?.['application/json'].schema)
      .toEqual({ $ref: '#/components/schemas/PageResponseFlightDayResponse' })
    for (const status of ['400', '401']) {
      expect(operation.responses[status].content?.['application/json'].schema)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    const pageSchema = openApi.components.schemas.PageResponseFlightDayResponse
    expect(pageSchema).toBeDefined()
    expect([...(pageSchema.required ?? [])].sort())
      .toEqual(['content', 'page', 'size', 'totalElements', 'totalPages'])

    const tracked = readFileSync(path.resolve(process.cwd(), 'src/api/schema.d.ts'), 'utf8')
    expect(tracked).toContain('"/api/flight-days"')
    expect(tracked).toContain('get: operations["listFlightDays"];')
    expect(tracked).toContain('FlightDayResponse: {')
    expect(tracked).toContain('PageResponseFlightDayResponse: {')
    const declaredTypes = readFileSync(path.resolve(process.cwd(), 'src/api/types.ts'), 'utf8')
    expect(declaredTypes).toContain('export type FlightDayResponse')
    expect(declaredTypes).toContain('export type FlightDayListQuery')
    const temporaryDirectory = mkdtempSync(path.join(os.tmpdir(), 'flightlog-flight-day-schema-repeat-'))
    try {
      const output = path.join(temporaryDirectory, 'schema.d.ts')
      execFileSync(process.execPath, [
        'node_modules/openapi-typescript/bin/cli.js',
        '../contracts/openapi.yaml',
        '--default-non-nullable', 'false',
        '-o', output,
      ], { cwd: process.cwd(), stdio: 'pipe' })
      expect(readFileSync(output, 'utf8')).toBe(tracked)
    } finally {
      rmSync(temporaryDirectory, { recursive: true, force: true })
    }
  })

  it('validates pilot and model statistics schemas and tracked declarations', () => {
    type PilotStats = Schemas['PilotStatisticsResponse']
    type ModelStats = Schemas['ModelStatisticsResponse']
    expectTypeOf<PilotStats['summary']['firstFlightDate']>().toEqualTypeOf<string | null>()
    expectTypeOf<PilotStats['activity']['busiestDay']>()
      .toEqualTypeOf<Schemas['FlightStatisticsDayResponse'] | null>()
    expectTypeOf<PilotStats['footprint']['mostUsedModel']>()
      .toEqualTypeOf<Schemas['FlightStatisticsRankingResponse'] | null>()
    expectTypeOf<PilotStats['footprint']['mostUsedAirfield']>()
      .toEqualTypeOf<Schemas['FlightStatisticsAirfieldRankingResponse'] | null>()
    expectTypeOf<ModelStats['summary']['pilotFlights'][number]['name']>().toEqualTypeOf<string>()
    expectTypeOf<ModelStats['activity']['lastMaintenanceDate']>().toEqualTypeOf<string | null>()
    expectTypeOf<paths['/api/pilots/{id}/statistics']['get']['responses'][200]['content']['application/json']>()
      .toEqualTypeOf<Schemas['PilotStatisticsResponse']>()
    expectTypeOf<paths['/api/models/{id}/statistics']['get']['responses'][200]['content']['application/json']>()
      .toEqualTypeOf<Schemas['ModelStatisticsResponse']>()
    expectTypeOf<NonNullable<paths['/api/models']['get']['parameters']['query']>['sort']>()
      .toEqualTypeOf<'flightCount' | 'totalDurationSeconds' | 'averageDurationSeconds' | 'usagePerPilot' | undefined>()
    expectTypeOf<NonNullable<paths['/api/models']['get']['parameters']['query']>['order']>()
      .toEqualTypeOf<'asc' | 'desc' | undefined>()

    const schemas = openApi.components.schemas
    const expectedProperties: Record<string, string[]> = {
      PilotStatisticsResponse: ['summary', 'activity', 'footprint'],
      PilotStatisticsSummaryResponse: ['averageDurationSeconds', 'firstFlightDate', 'lastFlightDate',
        'currentYear', 'currentYearFlightCount'],
      PilotStatisticsActivityResponse: ['monthly', 'daily', 'longestStreakDays', 'latestStreakDays', 'busiestDay'],
      PilotStatisticsFootprintResponse: ['distinctModelCount', 'distinctAirfieldCount', 'mostUsedModel',
        'mostUsedAirfield', 'totalTakeoffs', 'totalLandings'],
      ModelStatisticsResponse: ['summary', 'activity', 'footprint'],
      ModelStatisticsSummaryResponse: ['averageDurationSeconds', 'firstFlightDate', 'lastFlightDate',
        'pilotFlights'],
      ModelStatisticsActivityResponse: ['monthly', 'lastMaintenanceDate', 'flightsSinceLastMaintenance'],
      ModelStatisticsFootprintResponse: ['airfields', 'averageBatteryPacksPerFlight', 'averageTakeoffsPerFlight',
        'averageLandingsPerFlight'],
      ModelStatisticsPilotFlightsResponse: ['pilotId', 'name', 'flights'],
    }
    const expectedNullable: Record<string, string[]> = {
      PilotStatisticsSummaryResponse: ['firstFlightDate', 'lastFlightDate'],
      PilotStatisticsActivityResponse: ['busiestDay'],
      PilotStatisticsFootprintResponse: ['mostUsedModel', 'mostUsedAirfield'],
      ModelStatisticsSummaryResponse: ['firstFlightDate', 'lastFlightDate'],
      ModelStatisticsActivityResponse: ['lastMaintenanceDate'],
      FlightStatisticsAirfieldRankingResponse: ['airfieldId', 'name'],
    }
    const nullableOf = (schema: Record<string, unknown>) => Object.entries(
      (schema.properties ?? {}) as Record<string, Record<string, unknown>>,
    ).filter(([, property]) => {
      const typeNullable = Array.isArray(property.type) && property.type.includes('null')
      const branchNullable = ['anyOf', 'oneOf'].some((key) => Array.isArray(property[key])
        && (property[key] as Array<Record<string, unknown>>).some((branch) => branch.type === 'null'))
      return typeNullable || branchNullable
    }).map(([field]) => field).sort()
    for (const [name, properties] of Object.entries(expectedProperties)) {
      const schema = schemas[name]
      expect(schema, name).toBeDefined()
      expect(Object.keys(schema.properties ?? {}).sort(), name + ' properties')
        .toEqual([...properties].sort())
      expect([...(schema.required ?? [])].sort(), name + ' required').toEqual([...properties].sort())
      expect(nullableOf(schema), name + ' nullable').toEqual([...(expectedNullable[name] ?? [])].sort())
    }

    const expectedIntegerFields: Array<[string, string, 'int32' | 'int64', number]> = [
      ['PilotStatisticsSummaryResponse', 'averageDurationSeconds', 'int64', 0],
      ['PilotStatisticsSummaryResponse', 'currentYear', 'int32', 1],
      ['PilotStatisticsSummaryResponse', 'currentYearFlightCount', 'int64', 0],
      ['PilotStatisticsActivityResponse', 'longestStreakDays', 'int32', 0],
      ['PilotStatisticsActivityResponse', 'latestStreakDays', 'int32', 0],
      ['PilotStatisticsFootprintResponse', 'distinctModelCount', 'int64', 0],
      ['PilotStatisticsFootprintResponse', 'distinctAirfieldCount', 'int64', 0],
      ['PilotStatisticsFootprintResponse', 'totalTakeoffs', 'int64', 0],
      ['PilotStatisticsFootprintResponse', 'totalLandings', 'int64', 0],
      ['ModelStatisticsSummaryResponse', 'averageDurationSeconds', 'int64', 0],
      ['ModelStatisticsActivityResponse', 'flightsSinceLastMaintenance', 'int64', 0],
      ['ModelStatisticsPilotFlightsResponse', 'flights', 'int64', 0],
    ]
    for (const [schemaName, field, format, minimum] of expectedIntegerFields) {
      const property = schemas[schemaName].properties?.[field] as Record<string, unknown>
      expect(property, `${schemaName}.${field}`).toMatchObject({ type: 'integer', format, minimum })
      expect(property, `${schemaName}.${field}`).not.toHaveProperty('maximum')
      expect(property, `${schemaName}.${field}`).not.toHaveProperty('nullable')
    }
    const pilotIdProperty = schemas.ModelStatisticsPilotFlightsResponse.properties?.pilotId as Record<string, unknown>
    expect(pilotIdProperty).toMatchObject({ type: 'integer', format: 'int64' })
    expect(pilotIdProperty).not.toHaveProperty('minimum')
    expect(pilotIdProperty).not.toHaveProperty('maximum')
    for (const field of ['averageBatteryPacksPerFlight', 'averageTakeoffsPerFlight', 'averageLandingsPerFlight']) {
      const property = schemas.ModelStatisticsFootprintResponse.properties?.[field] as Record<string, unknown>
      expect(property).toMatchObject({ type: 'number', minimum: 0 })
      expect(property).not.toHaveProperty('format')
      expect(property).not.toHaveProperty('maximum')
      expect(property).not.toHaveProperty('nullable')
    }
    for (const field of ['firstFlightDate', 'lastFlightDate']) {
      expect(schemas.PilotStatisticsSummaryResponse.properties?.[field]).toMatchObject({
        type: ['string', 'null'], format: 'date',
      })
      expect(schemas.ModelStatisticsSummaryResponse.properties?.[field]).toMatchObject({
        type: ['string', 'null'], format: 'date',
      })
    }
    expect(schemas.ModelStatisticsActivityResponse.properties?.lastMaintenanceDate).toMatchObject({
      type: ['string', 'null'], format: 'date',
    })

    const refs: Array<[string, string, string]> = [
      ['PilotStatisticsResponse', 'summary', '#/components/schemas/PilotStatisticsSummaryResponse'],
      ['PilotStatisticsResponse', 'activity', '#/components/schemas/PilotStatisticsActivityResponse'],
      ['PilotStatisticsResponse', 'footprint', '#/components/schemas/PilotStatisticsFootprintResponse'],
      ['PilotStatisticsActivityResponse', 'monthly', '#/components/schemas/FlightStatisticsMonthResponse'],
      ['PilotStatisticsActivityResponse', 'daily', '#/components/schemas/FlightStatisticsDayResponse'],
      ['ModelStatisticsResponse', 'summary', '#/components/schemas/ModelStatisticsSummaryResponse'],
      ['ModelStatisticsResponse', 'activity', '#/components/schemas/ModelStatisticsActivityResponse'],
      ['ModelStatisticsResponse', 'footprint', '#/components/schemas/ModelStatisticsFootprintResponse'],
      ['ModelStatisticsSummaryResponse', 'pilotFlights',
        '#/components/schemas/ModelStatisticsPilotFlightsResponse'],
      ['ModelStatisticsActivityResponse', 'monthly', '#/components/schemas/FlightStatisticsMonthResponse'],
      ['ModelStatisticsFootprintResponse', 'airfields',
        '#/components/schemas/FlightStatisticsAirfieldRankingResponse'],
    ]
    for (const [schemaName, field, reference] of refs) {
      const property = schemas[schemaName].properties?.[field] as Record<string, unknown>
      expect(property, `${schemaName}.${field}`).not.toHaveProperty('properties')
      if (property.type === 'array') {
        expect((property.items as Record<string, unknown>).$ref, `${schemaName}.${field} items`).toBe(reference)
      } else {
        expect(property.$ref, `${schemaName}.${field} ref`).toBe(reference)
      }
    }
    const nullableObjectProperties: Array<[string, string, string]> = [
      ['PilotStatisticsActivityResponse', 'busiestDay', '#/components/schemas/FlightStatisticsDayResponse'],
      ['PilotStatisticsFootprintResponse', 'mostUsedModel', '#/components/schemas/FlightStatisticsRankingResponse'],
      ['PilotStatisticsFootprintResponse', 'mostUsedAirfield',
        '#/components/schemas/FlightStatisticsAirfieldRankingResponse'],
    ]
    for (const [schemaName, field, reference] of nullableObjectProperties) {
      const property = schemas[schemaName].properties?.[field] as Record<string, unknown>
      const branches = property.oneOf as Array<Record<string, unknown>> | undefined
      expect(Object.keys(property).sort(), `${schemaName}.${field} nullable oneOf keys`)
        .toEqual(['description', 'oneOf'])
      expect(Array.isArray(branches) && branches.length, `${schemaName}.${field} nullable oneOf`).toBe(2)
      expect(branches?.[0], `${schemaName}.${field} nullable ref branch`).toEqual({ $ref: reference })
      expect(branches?.[1], `${schemaName}.${field} nullable null branch`).toEqual({ type: 'null' })
      expect(property, `${schemaName}.${field} nullable oneOf shape`).not.toHaveProperty('$ref')
      expect(property, `${schemaName}.${field} nullable oneOf shape`).not.toHaveProperty('type')
      expect(property, `${schemaName}.${field} nullable oneOf shape`).not.toHaveProperty('properties')
      expect(property, `${schemaName}.${field} nullable oneOf shape`).not.toHaveProperty('required')
      expect(property, `${schemaName}.${field} nullable oneOf shape`).not.toHaveProperty('anyOf')
    }

    const month = { year: 2025, month: 1, flights: 1, totalDurationSeconds: 60 }
    const day = { date: '2025-01-01', flights: 1 }
    const period = { key: 'monday', flights: 1, totalDurationSeconds: 60 }
    const ranking = { id: 2, name: 'Model', flights: 1, totalDurationSeconds: 60 }
    const airfield = { airfieldId: 3, name: 'Field', flights: 1, totalDurationSeconds: 60 }
    const hiddenAirfield = { airfieldId: null, name: null, flights: 1, totalDurationSeconds: 60 }
    const pilotFlight = { pilotId: 1, name: 'Pilot', flights: 1 }
    const baseInstances: Record<string, Record<string, unknown>> = {
      PilotStatisticsResponse: {
        summary: { averageDurationSeconds: 60, firstFlightDate: '2025-01-01', lastFlightDate: '2025-01-01',
          currentYear: 2026, currentYearFlightCount: 0 },
        activity: { monthly: [month], daily: [day], longestStreakDays: 1, latestStreakDays: 1, busiestDay: day },
        footprint: { distinctModelCount: 1, distinctAirfieldCount: 1, mostUsedModel: ranking,
          mostUsedAirfield: airfield, totalTakeoffs: 1, totalLandings: 1 },
      },
      PilotStatisticsSummaryResponse: {
        averageDurationSeconds: 60, firstFlightDate: '2025-01-01', lastFlightDate: '2025-01-01',
        currentYear: 2026, currentYearFlightCount: 0,
      },
      PilotStatisticsActivityResponse: {
        monthly: [month], daily: [day], longestStreakDays: 1, latestStreakDays: 1, busiestDay: day,
      },
      PilotStatisticsFootprintResponse: {
        distinctModelCount: 1, distinctAirfieldCount: 1, mostUsedModel: ranking, mostUsedAirfield: airfield,
        totalTakeoffs: 1, totalLandings: 1,
      },
      ModelStatisticsResponse: {
        summary: { averageDurationSeconds: 60, firstFlightDate: '2025-01-01', lastFlightDate: '2025-01-01',
          pilotFlights: [pilotFlight] },
        activity: { monthly: [month], lastMaintenanceDate: '2025-01-01', flightsSinceLastMaintenance: 1 },
        footprint: { airfields: [airfield, hiddenAirfield], averageBatteryPacksPerFlight: 1.25,
          averageTakeoffsPerFlight: 1, averageLandingsPerFlight: 1 },
      },
      ModelStatisticsSummaryResponse: {
        averageDurationSeconds: 60, firstFlightDate: '2025-01-01', lastFlightDate: '2025-01-01',
        pilotFlights: [pilotFlight],
      },
      ModelStatisticsActivityResponse: {
        monthly: [month], lastMaintenanceDate: '2025-01-01', flightsSinceLastMaintenance: 1,
      },
      ModelStatisticsFootprintResponse: {
        airfields: [airfield, hiddenAirfield], averageBatteryPacksPerFlight: 1.25,
        averageTakeoffsPerFlight: 1, averageLandingsPerFlight: 1,
      },
      ModelStatisticsPilotFlightsResponse: pilotFlight,
      FlightStatisticsMonthResponse: month,
      FlightStatisticsDayResponse: day,
      FlightStatisticsRankingResponse: ranking,
      FlightStatisticsAirfieldRankingResponse: airfield,
      FlightStatisticsPeriodResponse: period,
    }
    for (const [name, base] of Object.entries(baseInstances)) {
      const validate = validateComponent(name)
      expect(validate(base), `${name} valid`).toBe(true)
      for (const field of expectedProperties[name] ?? Object.keys(base)) {
        const missing = { ...base }
        delete missing[field]
        expect(validate(missing), `${name} missing ${field}`).toBe(false)
        const nulled = { ...base, [field]: null }
        const nullable = (expectedNullable[name] ?? []).includes(field)
        expect(validate(nulled), `${name} null ${field}`).toBe(nullable)
      }
    }
    const validatePilotStats = validateComponent('PilotStatisticsResponse')
    const validateModelStats = validateComponent('ModelStatisticsResponse')
    const zeroPilot = {
      summary: { averageDurationSeconds: 0, firstFlightDate: null, lastFlightDate: null,
        currentYear: 2026, currentYearFlightCount: 0 },
      activity: { monthly: [], daily: [], longestStreakDays: 0, latestStreakDays: 0, busiestDay: null },
      footprint: { distinctModelCount: 0, distinctAirfieldCount: 0, mostUsedModel: null, mostUsedAirfield: null,
        totalTakeoffs: 0, totalLandings: 0 },
    }
    expect(validatePilotStats(zeroPilot), 'zero pilot statistics').toBe(true)
    const zeroModel = {
      summary: { averageDurationSeconds: 0, firstFlightDate: null, lastFlightDate: null,
        pilotFlights: [{ pilotId: 1, name: 'Pilot', flights: 0 }] },
      activity: { monthly: [], lastMaintenanceDate: null, flightsSinceLastMaintenance: 0 },
      footprint: { airfields: [], averageBatteryPacksPerFlight: 0, averageTakeoffsPerFlight: 0,
        averageLandingsPerFlight: 0 },
    }
    expect(validateModelStats(zeroModel), 'zero model statistics').toBe(true)
    expect(validateModelStats({ ...zeroModel, footprint: { ...zeroModel.footprint, airfields: [hiddenAirfield] } }),
      'hidden airfield statistics').toBe(true)

    const pilotInvalid: Array<[string, unknown]> = [
      ['negative average duration', { ...baseInstances.PilotStatisticsResponse,
        summary: { ...baseInstances.PilotStatisticsSummaryResponse, averageDurationSeconds: -1 } }],
      ['fractional average duration', { ...baseInstances.PilotStatisticsResponse,
        summary: { ...baseInstances.PilotStatisticsSummaryResponse, averageDurationSeconds: 1.5 } }],
      ['invalid first date', { ...baseInstances.PilotStatisticsResponse,
        summary: { ...baseInstances.PilotStatisticsSummaryResponse, firstFlightDate: '2025-02-30' } }],
      ['wrong date format', { ...baseInstances.PilotStatisticsResponse,
        summary: { ...baseInstances.PilotStatisticsSummaryResponse, firstFlightDate: '01/01/2025' } }],
      ['zero currentYear', { ...baseInstances.PilotStatisticsResponse,
        summary: { ...baseInstances.PilotStatisticsSummaryResponse, currentYear: 0 } }],
      ['fractional currentYear', { ...baseInstances.PilotStatisticsResponse,
        summary: { ...baseInstances.PilotStatisticsSummaryResponse, currentYear: 2026.5 } }],
      ['missing summary', { ...baseInstances.PilotStatisticsResponse, summary: undefined }],
      ['negative streak', { ...baseInstances.PilotStatisticsResponse,
        activity: { ...baseInstances.PilotStatisticsActivityResponse, longestStreakDays: -1 } }],
      ['negative distinct models', { ...baseInstances.PilotStatisticsResponse,
        footprint: { ...baseInstances.PilotStatisticsFootprintResponse, distinctModelCount: -1 } }],
      ['negative total takeoffs', { ...baseInstances.PilotStatisticsResponse,
        footprint: { ...baseInstances.PilotStatisticsFootprintResponse, totalTakeoffs: -1 } }],
      ['invalid busiest day', { ...baseInstances.PilotStatisticsResponse,
        activity: { ...baseInstances.PilotStatisticsActivityResponse,
          busiestDay: { date: '2025-13-01', flights: 1 } } }],
    ]
    for (const [label, candidate] of pilotInvalid) {
      expect(validatePilotStats(candidate), label).toBe(false)
    }
    const modelInvalid: Array<[string, unknown]> = [
      ['negative flights since maintenance', { ...baseInstances.ModelStatisticsResponse,
        activity: { ...baseInstances.ModelStatisticsActivityResponse, flightsSinceLastMaintenance: -1 } }],
      ['invalid maintenance date', { ...baseInstances.ModelStatisticsResponse,
        activity: { ...baseInstances.ModelStatisticsActivityResponse, lastMaintenanceDate: 'not-a-date' } }],
      ['negative battery ratio', { ...baseInstances.ModelStatisticsResponse,
        footprint: { ...baseInstances.ModelStatisticsFootprintResponse, averageBatteryPacksPerFlight: -0.01 } }],
      ['string takeoff ratio', { ...baseInstances.ModelStatisticsResponse,
        footprint: { ...baseInstances.ModelStatisticsFootprintResponse, averageTakeoffsPerFlight: '1' } }],
      ['negative pilot flights', { ...baseInstances.ModelStatisticsResponse,
        summary: { ...baseInstances.ModelStatisticsSummaryResponse,
          pilotFlights: [{ ...pilotFlight, flights: -1 }] } }],
      ['null pilot flight name', { ...baseInstances.ModelStatisticsResponse,
        summary: { ...baseInstances.ModelStatisticsSummaryResponse,
          pilotFlights: [{ ...pilotFlight, name: null }] } }],
      ['wrong airfield shape', { ...baseInstances.ModelStatisticsResponse,
        footprint: { ...baseInstances.ModelStatisticsFootprintResponse,
          airfields: [{ airfieldId: '3', name: 'Field', flights: 1, totalDurationSeconds: 60 }] } }],
      ['missing footprint', { ...baseInstances.ModelStatisticsResponse, footprint: undefined }],
    ]
    for (const [label, candidate] of modelInvalid) {
      expect(validateModelStats(candidate), label).toBe(false)
    }

    const tracked = readFileSync(path.resolve(process.cwd(), 'src/api/schema.d.ts'), 'utf8')
    for (const name of [...Object.keys(expectedProperties), 'FlightStatisticsMonthResponse',
      'FlightStatisticsDayResponse', 'FlightStatisticsRankingResponse',
      'FlightStatisticsAirfieldRankingResponse']) {
      expect(tracked, name).toContain(`${name}: {`)
    }
    expect(tracked).toContain('"/api/pilots/{id}/statistics"')
    expect(tracked).toContain('"/api/models/{id}/statistics"')
    expect(tracked).toContain('getPilotStatistics:')
    expect(tracked).toContain('getModelStatistics:')
    expect(tracked).toContain('lastFlightDate: string | null;')
    expect(tracked).toContain('sort?: "flightCount" | "totalDurationSeconds" | "averageDurationSeconds" | "lastFlightDate";')
    expect(tracked).toContain('sort?: "flightCount" | "totalDurationSeconds" | "averageDurationSeconds" | "usagePerPilot";')
    expect(tracked).toContain('order?: "asc" | "desc";')
    const temporaryDirectory = mkdtempSync(path.join(os.tmpdir(), 'flightlog-pilot-model-statistics-schema-repeat-'))
    try {
      const output = path.join(temporaryDirectory, 'schema.d.ts')
      execFileSync(process.execPath, [
        'node_modules/openapi-typescript/bin/cli.js',
        '../contracts/openapi.yaml',
        '--default-non-nullable', 'false',
        '-o', output,
      ], { cwd: process.cwd(), stdio: 'pipe' })
      expect(readFileSync(output, 'utf8')).toBe(tracked)
    } finally {
      rmSync(temporaryDirectory, { recursive: true, force: true })
    }
  })

  it('validates the weather suggestion response schema and tracked declarations', () => {
    type WeatherResponse = Schemas['WeatherSuggestionResponse']
    type WeatherQuery = NonNullable<paths['/api/weather/suggestion']['get']['parameters']['query']>
    expectTypeOf<WeatherResponse['available']>().toEqualTypeOf<boolean>()
    expectTypeOf<WeatherResponse['stationName']>().toEqualTypeOf<string | null>()
    expectTypeOf<WeatherResponse['observedAt']>().toEqualTypeOf<string | null>()
    expectTypeOf<WeatherResponse['temperatureCelsius']>().toEqualTypeOf<number | null>()
    expectTypeOf<WeatherResponse['windSpeedKmh']>().toEqualTypeOf<number | null>()
    expectTypeOf<WeatherResponse['windGustKmh']>().toEqualTypeOf<number | null>()
    expectTypeOf<WeatherResponse['windDirectionDegrees']>().toEqualTypeOf<number | null>()
    expectTypeOf<WeatherResponse['airPressureHpa']>().toEqualTypeOf<number | null>()
    expectTypeOf<WeatherResponse['humidityPercent']>().toEqualTypeOf<number | null>()
    expectTypeOf<WeatherResponse['sunDurationSeconds']>().toEqualTypeOf<number | null>()
    expectTypeOf<WeatherResponse['weatherCategory']>()
      .toEqualTypeOf<'SUNNY' | 'CLOUDY' | 'VERY_CLOUDY' | 'FOG' | null>()
    expectTypeOf<WeatherResponse['weatherCategoryStationName']>().toEqualTypeOf<string | null>()
    expectTypeOf<WeatherResponse['weatherCategoryObservedAt']>().toEqualTypeOf<string | null>()
    expectTypeOf<OptionalKeys<WeatherResponse>>().toEqualTypeOf<never>()
    expectTypeOf<WeatherQuery>().toEqualTypeOf<{ airfieldId: number; takeoffAt: string }>()
    expectTypeOf<keyof paths['/api/weather/suggestion']['get']['responses']>()
      .toEqualTypeOf<200 | 400 | 401 | 404>()

    const expectedProperties = [
      'available', 'stationName', 'observedAt', 'temperatureCelsius', 'windSpeedKmh', 'windGustKmh',
      'windDirectionDegrees', 'airPressureHpa', 'humidityPercent', 'sunDurationSeconds',
      'weatherCategory', 'weatherCategoryStationName', 'weatherCategoryObservedAt',
    ]
    const descriptions: Record<string, string> = {
      available:
        'True when at least one nearby active station provided a usable weather measurement or weather category; false when no suggestion is available, in which case every other property is null.',
      stationName:
        'Name of the selected active klima-v2-10min station, or null when no numeric weather measurement is available.',
      observedAt:
        'Observation timestamp of the klima-v2-10min measurement returned by the provider, or null when no numeric weather measurement is available.',
      temperatureCelsius:
        'Temperature in degrees Celsius rounded half up to one decimal place, or null when the provider has no value or no suggestion is available.',
      windSpeedKmh:
        'Wind speed in km/h converted from m/s and rounded half up to one decimal place, or null when the provider has no value or no suggestion is available.',
      windGustKmh:
        'Wind gust in km/h converted from m/s and rounded half up to one decimal place, or null when the provider has no value or no suggestion is available.',
      windDirectionDegrees:
        'Wind direction in whole degrees from 0 through 359 rounded half up, or null when the provider has no value or no suggestion is available.',
      airPressureHpa:
        'Air pressure in hPa rounded half up to one decimal place, or null when the provider has no value or no suggestion is available.',
      humidityPercent:
        'Relative humidity in percent rounded half up to one decimal place, or null when the provider has no value or no suggestion is available.',
      sunDurationSeconds:
        'Sunshine duration in whole seconds rounded half up, or null when the provider has no value or no suggestion is available.',
      weatherCategory:
        'Derived weather category from the nearest active SYNOP station: FOG when ww is 40 through 49, or when ww is missing and decoded VV visibility is below 1000 metres; otherwise SUNNY for 0 through 2 cloud eighths, CLOUDY for 3 through 6, and VERY_CLOUDY for 7 through 8; null when no category is available.',
      weatherCategoryStationName:
        'Name of the selected active SYNOP station that supplied weatherCategory, or null when weatherCategory is null.',
      weatherCategoryObservedAt:
        'SYNOP observation timestamp that supplied weatherCategory, or null when weatherCategory is null.',
    }
    const schema = openApi.components.schemas.WeatherSuggestionResponse
    expect(Object.keys(schema.properties ?? {}).sort()).toEqual([...expectedProperties].sort())
    expect([...(schema.required ?? [])].sort()).toEqual([...expectedProperties].sort())
    for (const field of expectedProperties) {
      expect(schema.properties?.[field], field).toMatchObject({ description: descriptions[field] })
    }
    expect(schema.properties?.available).toEqual({
      type: 'boolean', description: descriptions.available,
    })
    expect(schema.properties?.stationName).toEqual({
      type: ['string', 'null'], description: descriptions.stationName,
    })
    expect(schema.properties?.observedAt).toEqual({
      type: ['string', 'null'], format: 'date-time', description: descriptions.observedAt,
    })
    expect(schema.properties?.temperatureCelsius).toEqual({
      type: ['number', 'null'], description: descriptions.temperatureCelsius,
    })
    expect(schema.properties?.windSpeedKmh).toEqual({
      type: ['number', 'null'], description: descriptions.windSpeedKmh,
    })
    expect(schema.properties?.windGustKmh).toEqual({
      type: ['number', 'null'], description: descriptions.windGustKmh,
    })
    expect(schema.properties?.windDirectionDegrees).toEqual({
      type: ['integer', 'null'], format: 'int32', description: descriptions.windDirectionDegrees,
    })
    expect(schema.properties?.airPressureHpa).toEqual({
      type: ['number', 'null'], description: descriptions.airPressureHpa,
    })
    expect(schema.properties?.humidityPercent).toEqual({
      type: ['number', 'null'], description: descriptions.humidityPercent,
    })
    expect(schema.properties?.sunDurationSeconds).toEqual({
      type: ['integer', 'null'], format: 'int32', description: descriptions.sunDurationSeconds,
    })
    expect(schema.properties?.weatherCategory).toEqual({
      type: ['string', 'null'], enum: ['SUNNY', 'CLOUDY', 'VERY_CLOUDY', 'FOG', null],
      description: descriptions.weatherCategory,
    })
    expect(schema.properties?.weatherCategoryStationName).toEqual({
      type: ['string', 'null'], description: descriptions.weatherCategoryStationName,
    })
    expect(schema.properties?.weatherCategoryObservedAt).toEqual({
      type: ['string', 'null'], format: 'date-time', description: descriptions.weatherCategoryObservedAt,
    })

    const validate = validateComponent('WeatherSuggestionResponse')
    const valid = {
      available: true, stationName: 'Station One', observedAt: '2026-01-02T10:10:00+00:00',
      temperatureCelsius: 12.3, windSpeedKmh: 4.1, windGustKmh: null, windDirectionDegrees: 0,
      airPressureHpa: 1013.3, humidityPercent: 55.6, sunDurationSeconds: 124,
      weatherCategory: 'CLOUDY', weatherCategoryStationName: 'Synop Station',
      weatherCategoryObservedAt: '2026-01-02T10:00:00+00:00',
    }
    expect(validate(valid), 'complete suggestion').toBe(true)
    expect(validate({
      available: false, stationName: null, observedAt: null, temperatureCelsius: null,
      windSpeedKmh: null, windGustKmh: null, windDirectionDegrees: null, airPressureHpa: null,
      humidityPercent: null, sunDurationSeconds: null, weatherCategory: null,
      weatherCategoryStationName: null, weatherCategoryObservedAt: null,
    }), 'unavailable suggestion with explicit nulls').toBe(true)
    expect(validate({
      ...valid, stationName: null, observedAt: null, temperatureCelsius: null, windSpeedKmh: null,
      windGustKmh: null, windDirectionDegrees: null, airPressureHpa: null, humidityPercent: null,
      sunDurationSeconds: null, weatherCategory: 'FOG',
    }), 'category-only suggestion').toBe(true)
    const missingGust = { ...valid } as Record<string, unknown>
    delete missingGust.windGustKmh
    for (const [label, candidate] of [
      ['missing wind gust', missingGust],
      ['string available', { ...valid, available: 'true' }],
      ['null available', { ...valid, available: null }],
      ['invalid observedAt', { ...valid, observedAt: 'not-a-date' }],
      ['string station name', { ...valid, stationName: 4 }],
      ['fractional wind direction', { ...valid, windDirectionDegrees: 1.5 }],
      ['string wind direction', { ...valid, windDirectionDegrees: '0' }],
      ['fractional sun duration', { ...valid, sunDurationSeconds: 1.5 }],
      ['string sun duration', { ...valid, sunDurationSeconds: '1' }],
      ['string air pressure', { ...valid, airPressureHpa: '1013.3' }],
      ['string humidity', { ...valid, humidityPercent: '55.6' }],
      ['unknown weather category', { ...valid, weatherCategory: 'RAIN' }],
      ['numeric weather category', { ...valid, weatherCategory: 5 }],
      ['boolean weather category', { ...valid, weatherCategory: true }],
      ['numeric category station name', { ...valid, weatherCategoryStationName: 4 }],
      ['invalid category observedAt', { ...valid, weatherCategoryObservedAt: 'not-a-date' }],
    ] as Array<[string, unknown]>) {
      expect(validate(candidate), label).toBe(false)
    }

    const operation = openApi.paths['/api/weather/suggestion'].get
    expect(operation?.operationId).toBe('getWeatherSuggestion')
    expect(operation?.summary).toBe('Suggest flight weather from a nearby station')
    expect(operation?.description).toBe(
      'Returns a weather, wind, air pressure, humidity, sun duration, and weather category suggestion for a '
      + 'read-only airfield. The backend selects the nearest active GeoSphere Austria klima-v2-10min station '
      + 'within 50 km of the airfield coordinates and reads the closest 10-minute observation at the takeoff '
      + 'time, and selects the nearest active GeoSphere Austria SYNOP station within 50 km of the airfield '
      + 'coordinates and reads the closest hourly observation at the takeoff time to derive a weather category. '
      + '`ADMIN`, `PILOT`, and `VIEWER` callers may read it when they can read the airfield. Provider failures, '
      + 'missing stations, missing usable parameters, or malformed provider responses leave the affected values '
      + 'null; when no numeric value or category is available, `available` is false and every other property '
      + 'null. The user may overwrite every suggested value before saving.')
    expect(operation?.parameters.map((parameter) => parameter.name)).toEqual(['airfieldId', 'takeoffAt'])
    for (const parameter of operation?.parameters ?? []) {
      expect(parameter.in).toBe('query')
      expect(parameter.required).toBe(true)
    }
    expect(operation?.parameters[0]?.description).toBe(
      'Readable airfield identifier as a positive 64-bit integer. Missing, non-numeric, or non-positive text '
      + 'returns 400; an unknown airfield or an airfield the caller cannot read returns 404.')
    expect(operation?.parameters[0]?.schema).toEqual({
      type: 'integer', format: 'int64', minimum: 1,
    })
    expect(operation?.parameters[1]?.description).toBe(
      'Takeoff instant as an ISO-8601 date-time with offset. Missing or invalid text returns 400. The '
      + 'observation uses the 10-minute UTC boundary at or before this instant.')
    expect(operation?.parameters[1]?.schema).toEqual({ type: 'string', format: 'date-time' })
    expect(operation?.requestBody).toBeUndefined()
    expect(Object.keys(operation?.responses ?? {}).sort()).toEqual(['200', '400', '401', '404'])
    expect(operation?.responses['200']?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/WeatherSuggestionResponse' })
    for (const status of ['400', '401', '404']) {
      expect(operation?.responses[status]?.content?.['application/json']?.schema, status)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    expect(operation?.responses['403']).toBeUndefined()
    expect(operation?.responses['409']).toBeUndefined()

    const tracked = readFileSync(path.resolve(process.cwd(), 'src/api/schema.d.ts'), 'utf8')
    expect(tracked).toContain('WeatherSuggestionResponse: {')
    expect(tracked).toContain('"/api/weather/suggestion"')
    expect(tracked).toContain('get: operations["getWeatherSuggestion"]')
    expect(tracked).toContain('stationName: string | null;')
    expect(tracked).toContain('observedAt: string | null;')
    expect(tracked).toContain('windDirectionDegrees: number | null;')
    expect(tracked).toContain('airPressureHpa: number | null;')
    expect(tracked).toContain('humidityPercent: number | null;')
    expect(tracked).toContain('sunDurationSeconds: number | null;')
    expect(tracked).toContain('weatherCategory: "SUNNY" | "CLOUDY" | "VERY_CLOUDY" | "FOG" | null;')
    expect(tracked).toContain('weatherCategoryStationName: string | null;')
    expect(tracked).toContain('weatherCategoryObservedAt: string | null;')
    const declaredTypes = readFileSync(path.resolve(process.cwd(), 'src/api/types.ts'), 'utf8')
    expect(declaredTypes).toContain('export type WeatherSuggestionResponse')
    expect(declaredTypes).toContain('export type WeatherSuggestionQuery')
    const temporaryDirectory = mkdtempSync(path.join(os.tmpdir(), 'flightlog-weather-schema-repeat-'))
    try {
      const output = path.join(temporaryDirectory, 'schema.d.ts')
      execFileSync(process.execPath, [
        'node_modules/openapi-typescript/bin/cli.js',
        '../contracts/openapi.yaml',
        '--default-non-nullable', 'false',
        '-o', output,
      ], { cwd: process.cwd(), stdio: 'pipe' })
      expect(readFileSync(output, 'utf8')).toBe(tracked)
    } finally {
      rmSync(temporaryDirectory, { recursive: true, force: true })
    }
  })


  it('validates the airfield conditions response schemas and tracked declarations', () => {
    type ConditionsResponse = Schemas['AirfieldConditionsResponse']
    type ForecastEntry = Schemas['AirfieldForecastEntryResponse']
    type ConditionsQuery = NonNullable<
      paths['/api/weather/airfield-conditions']['get']['parameters']['query']
    >
    expectTypeOf<ConditionsResponse['available']>().toEqualTypeOf<boolean>()
    expectTypeOf<ConditionsResponse['timezone']>().toEqualTypeOf<string>()
    expectTypeOf<ConditionsResponse['stationName']>().toEqualTypeOf<string | null>()
    expectTypeOf<ConditionsResponse['observedAt']>().toEqualTypeOf<string | null>()
    expectTypeOf<ConditionsResponse['temperatureCelsius']>().toEqualTypeOf<number | null>()
    expectTypeOf<ConditionsResponse['windSpeedKmh']>().toEqualTypeOf<number | null>()
    expectTypeOf<ConditionsResponse['windGustKmh']>().toEqualTypeOf<number | null>()
    expectTypeOf<ConditionsResponse['windDirectionDegrees']>().toEqualTypeOf<number | null>()
    expectTypeOf<ConditionsResponse['airPressureHpa']>().toEqualTypeOf<number | null>()
    expectTypeOf<ConditionsResponse['humidityPercent']>().toEqualTypeOf<number | null>()
    expectTypeOf<ConditionsResponse['sunDurationSeconds']>().toEqualTypeOf<number | null>()
    expectTypeOf<ConditionsResponse['weatherCategory']>()
      .toEqualTypeOf<'SUNNY' | 'CLOUDY' | 'VERY_CLOUDY' | 'FOG' | null>()
    expectTypeOf<ConditionsResponse['weatherCategoryStationName']>().toEqualTypeOf<string | null>()
    expectTypeOf<ConditionsResponse['weatherCategoryObservedAt']>().toEqualTypeOf<string | null>()
    expectTypeOf<ConditionsResponse['forecast']>().toEqualTypeOf<ForecastEntry[]>()
    expectTypeOf<OptionalKeys<ConditionsResponse>>().toEqualTypeOf<never>()
    expectTypeOf<ForecastEntry['forecastAt']>().toEqualTypeOf<string>()
    expectTypeOf<ForecastEntry['temperatureCelsius']>().toEqualTypeOf<number | null>()
    expectTypeOf<ForecastEntry['windSpeedKmh']>().toEqualTypeOf<number | null>()
    expectTypeOf<ForecastEntry['windGustKmh']>().toEqualTypeOf<number | null>()
    expectTypeOf<ForecastEntry['windDirectionDegrees']>().toEqualTypeOf<number | null>()
    expectTypeOf<ForecastEntry['weatherCategory']>()
      .toEqualTypeOf<'SUNNY' | 'CLOUDY' | 'VERY_CLOUDY' | 'FOG' | null>()
    expectTypeOf<ForecastEntry['precipitationMm']>().toEqualTypeOf<number | null>()
    expectTypeOf<OptionalKeys<ForecastEntry>>().toEqualTypeOf<never>()
    expectTypeOf<ConditionsQuery>().toEqualTypeOf<{ airfieldId: number }>()
    expectTypeOf<keyof paths['/api/weather/airfield-conditions']['get']['responses']>()
      .toEqualTypeOf<200 | 400 | 401 | 404>()

    const conditionProperties = [
      'available', 'timezone', 'stationName', 'observedAt', 'temperatureCelsius', 'windSpeedKmh',
      'windGustKmh', 'windDirectionDegrees', 'airPressureHpa', 'humidityPercent', 'sunDurationSeconds',
      'weatherCategory', 'weatherCategoryStationName', 'weatherCategoryObservedAt', 'forecast',
    ]
    const conditionDescriptions: Record<string, string> = {
      available:
        'True when at least one current-condition measurement or the current weather category is available; false when every other current-condition property is null, while timezone and forecast stay unchanged.',
      timezone:
        'Preferred IANA timezone identifier of the caller used to display observation and forecast times, or UTC when no preference is stored.',
      stationName:
        'Name of the selected active klima-v2-10min station for the current numeric measurements, or null when no current numeric measurement is available.',
      observedAt:
        'Observation timestamp of the selected klima-v2-10min measurement, or null when no current numeric measurement is available.',
      temperatureCelsius:
        'Current temperature in degrees Celsius rounded half up to one decimal place, or null when the latest observation has no usable value.',
      windSpeedKmh:
        'Current wind speed in km/h converted from m/s and rounded half up to one decimal place, or null when the latest observation has no usable value.',
      windGustKmh:
        'Current wind gust in km/h converted from m/s and rounded half up to one decimal place, or null when the latest observation has no usable value.',
      windDirectionDegrees:
        'Current wind direction in whole degrees from 0 through 359 rounded half up, or null when the latest observation has no usable value.',
      airPressureHpa:
        'Current air pressure in hPa rounded half up to one decimal place, or null when the latest observation has no usable value.',
      humidityPercent:
        'Current relative humidity in percent rounded half up to one decimal place, or null when the latest observation has no usable value.',
      sunDurationSeconds:
        'Current sunshine duration in whole seconds rounded half up, or null when the latest observation has no usable value.',
      weatherCategory:
        'Current weather category from the nearest active SYNOP station: FOG when ww is 40 through 49, or when ww is missing and decoded VV visibility is below 1000 metres; otherwise SUNNY for 0 through 2 cloud eighths, CLOUDY for 3 through 6, and VERY_CLOUDY for 7 through 8; null when no category is available.',
      weatherCategoryStationName:
        'Name of the selected active SYNOP station that supplied weatherCategory, or null when weatherCategory is null.',
      weatherCategoryObservedAt:
        'SYNOP observation timestamp that supplied weatherCategory, or null when weatherCategory is null.',
      forecast:
        'Hourly point forecast for the nearest nwp-v2-1h-1km grid point for the next 12 hours in ascending time order; at most 12 entries, and an empty array when no usable forecast entry is available.',
    }
    const conditionsSchema = openApi.components.schemas.AirfieldConditionsResponse
    expect(Object.keys(conditionsSchema.properties ?? {})).toEqual(conditionProperties)
    expect([...(conditionsSchema.required ?? [])].sort()).toEqual([...conditionProperties].sort())
    for (const field of conditionProperties) {
      expect(conditionsSchema.properties?.[field], field)
        .toMatchObject({ description: conditionDescriptions[field] })
    }
    expect(conditionsSchema.properties?.available).toEqual({
      type: 'boolean', description: conditionDescriptions.available,
    })
    expect(conditionsSchema.properties?.timezone).toEqual({
      type: 'string', description: conditionDescriptions.timezone,
    })
    expect(conditionsSchema.properties?.stationName).toEqual({
      type: ['string', 'null'], description: conditionDescriptions.stationName,
    })
    expect(conditionsSchema.properties?.observedAt).toEqual({
      type: ['string', 'null'], format: 'date-time', description: conditionDescriptions.observedAt,
    })
    expect(conditionsSchema.properties?.temperatureCelsius).toEqual({
      type: ['number', 'null'], description: conditionDescriptions.temperatureCelsius,
    })
    expect(conditionsSchema.properties?.windSpeedKmh).toEqual({
      type: ['number', 'null'], description: conditionDescriptions.windSpeedKmh,
    })
    expect(conditionsSchema.properties?.windGustKmh).toEqual({
      type: ['number', 'null'], description: conditionDescriptions.windGustKmh,
    })
    expect(conditionsSchema.properties?.windDirectionDegrees).toEqual({
      type: ['integer', 'null'], format: 'int32', description: conditionDescriptions.windDirectionDegrees,
    })
    expect(conditionsSchema.properties?.airPressureHpa).toEqual({
      type: ['number', 'null'], description: conditionDescriptions.airPressureHpa,
    })
    expect(conditionsSchema.properties?.humidityPercent).toEqual({
      type: ['number', 'null'], description: conditionDescriptions.humidityPercent,
    })
    expect(conditionsSchema.properties?.sunDurationSeconds).toEqual({
      type: ['integer', 'null'], format: 'int32', description: conditionDescriptions.sunDurationSeconds,
    })
    expect(conditionsSchema.properties?.weatherCategory).toEqual({
      type: ['string', 'null'], enum: ['SUNNY', 'CLOUDY', 'VERY_CLOUDY', 'FOG', null],
      description: conditionDescriptions.weatherCategory,
    })
    expect(conditionsSchema.properties?.weatherCategoryStationName).toEqual({
      type: ['string', 'null'], description: conditionDescriptions.weatherCategoryStationName,
    })
    expect(conditionsSchema.properties?.weatherCategoryObservedAt).toEqual({
      type: ['string', 'null'], format: 'date-time', description: conditionDescriptions.weatherCategoryObservedAt,
    })
    expect(conditionsSchema.properties?.forecast).toEqual({
      type: 'array',
      description: conditionDescriptions.forecast,
      items: { $ref: '#/components/schemas/AirfieldForecastEntryResponse' },
    })

    const entryProperties = ['forecastAt', 'temperatureCelsius', 'windSpeedKmh', 'windGustKmh',
      'windDirectionDegrees', 'weatherCategory', 'precipitationMm']
    const entryDescriptions: Record<string, string> = {
      forecastAt: 'Forecast hour timestamp returned by the provider in ISO-8601 date-time text.',
      temperatureCelsius:
        'Forecast temperature in degrees Celsius rounded half up to one decimal place, or null when the provider has no usable value.',
      windSpeedKmh:
        'Forecast wind speed in km/h derived from the 10u and 10v components and rounded half up to one decimal place, or null when either component has no usable value.',
      windGustKmh:
        'Forecast wind gust in km/h converted from m/s and rounded half up to one decimal place, or null when the provider has no usable value.',
      windDirectionDegrees:
        'Forecast wind direction in whole degrees from 0 through 359 rounded half up, derived from the 10u and 10v components, or null when either component has no usable value or both are zero.',
      weatherCategory:
        'Forecast weather category derived from the provider total cloud cover tcc in percent mapped to cloud eighths: SUNNY for 0 through 2, CLOUDY for 3 through 6, and VERY_CLOUDY for 7 through 8; null when tcc is missing or outside 0 through 100. FOG is not derived because the forecast dataset has no visibility or present-weather signal.',
      precipitationMm:
        'Forecast precipitation in millimetres for the hour rounded half up to one decimal place, or null when the provider has no usable value.',
    }
    const entrySchema = openApi.components.schemas.AirfieldForecastEntryResponse
    expect(Object.keys(entrySchema.properties ?? {})).toEqual(entryProperties)
    expect([...(entrySchema.required ?? [])].sort()).toEqual([...entryProperties].sort())
    expect(entrySchema.properties?.forecastAt).toEqual({
      type: 'string', format: 'date-time', description: entryDescriptions.forecastAt,
    })
    expect(entrySchema.properties?.temperatureCelsius).toEqual({
      type: ['number', 'null'], description: entryDescriptions.temperatureCelsius,
    })
    expect(entrySchema.properties?.windSpeedKmh).toEqual({
      type: ['number', 'null'], description: entryDescriptions.windSpeedKmh,
    })
    expect(entrySchema.properties?.windGustKmh).toEqual({
      type: ['number', 'null'], description: entryDescriptions.windGustKmh,
    })
    expect(entrySchema.properties?.windDirectionDegrees).toEqual({
      type: ['integer', 'null'], format: 'int32', description: entryDescriptions.windDirectionDegrees,
    })
    expect(entrySchema.properties?.weatherCategory).toEqual({
      type: ['string', 'null'], enum: ['SUNNY', 'CLOUDY', 'VERY_CLOUDY', 'FOG', null],
      description: entryDescriptions.weatherCategory,
    })
    expect(entrySchema.properties?.precipitationMm).toEqual({
      type: ['number', 'null'], description: entryDescriptions.precipitationMm,
    })

    const validateConditions = validateComponent('AirfieldConditionsResponse')
    const entry = {
      forecastAt: '2026-01-02T11:00:00Z', temperatureCelsius: 11.1, windSpeedKmh: 18.0,
      windGustKmh: 27.0, windDirectionDegrees: 217, weatherCategory: 'VERY_CLOUDY', precipitationMm: 0.5,
    }
    const valid = {
      available: true, timezone: 'Europe/Vienna', stationName: 'Station One',
      observedAt: '2026-01-02T10:20:00Z', temperatureCelsius: 12.3, windSpeedKmh: 4.1,
      windGustKmh: 9.0, windDirectionDegrees: 0, airPressureHpa: 1013.3, humidityPercent: 55.6,
      sunDurationSeconds: 124, weatherCategory: 'CLOUDY', weatherCategoryStationName: 'Synop Station',
      weatherCategoryObservedAt: '2026-01-02T10:00:00Z', forecast: [entry],
    }
    expect(validateConditions(valid), 'complete conditions').toBe(true)
    expect(validateConditions({
      available: false, timezone: 'UTC', stationName: null, observedAt: null, temperatureCelsius: null,
      windSpeedKmh: null, windGustKmh: null, windDirectionDegrees: null, airPressureHpa: null,
      humidityPercent: null, sunDurationSeconds: null, weatherCategory: null,
      weatherCategoryStationName: null, weatherCategoryObservedAt: null, forecast: [],
    }), 'unavailable conditions with empty forecast').toBe(true)
    const missingTimezone = { ...valid } as Record<string, unknown>
    delete missingTimezone.timezone
    for (const [label, candidate] of [
      ['missing timezone', missingTimezone],
      ['null available', { ...valid, available: null }],
      ['null timezone', { ...valid, timezone: null }],
      ['invalid observedAt', { ...valid, observedAt: 'not-a-date' }],
      ['invalid category observedAt', { ...valid, weatherCategoryObservedAt: 'not-a-date' }],
      ['string temperature', { ...valid, temperatureCelsius: '12.3' }],
      ['fractional wind direction', { ...valid, windDirectionDegrees: 1.5 }],
      ['unknown weather category', { ...valid, weatherCategory: 'RAIN' }],
      ['non-array forecast', { ...valid, forecast: null }],
      ['invalid forecast entry', { ...valid, forecast: [{ ...entry, precipitationMm: '0.5' }] }],
      ['invalid forecast entry category', { ...valid, forecast: [{ ...entry, weatherCategory: 'RAIN' }] }],
    ] as Array<[string, unknown]>) {
      expect(validateConditions(candidate), label).toBe(false)
    }

    const validateEntry = validateComponent('AirfieldForecastEntryResponse')
    expect(validateEntry(entry), 'complete forecast entry').toBe(true)
    expect(validateEntry({
      forecastAt: '2026-01-02T11:00:00Z', temperatureCelsius: null, windSpeedKmh: null,
      windGustKmh: null, windDirectionDegrees: null, weatherCategory: null, precipitationMm: null,
    }), 'explicit null forecast entry').toBe(true)
    const missingForecastAt = { ...entry } as Record<string, unknown>
    delete missingForecastAt.forecastAt
    for (const [label, candidate] of [
      ['missing forecastAt', missingForecastAt],
      ['null forecastAt', { ...entry, forecastAt: null }],
      ['invalid forecastAt', { ...entry, forecastAt: 'not-a-date' }],
      ['unknown category', { ...entry, weatherCategory: 'RAIN' }],
      ['string precipitation', { ...entry, precipitationMm: '0.5' }],
    ] as Array<[string, unknown]>) {
      expect(validateEntry(candidate), label).toBe(false)
    }

    const operation = openApi.paths['/api/weather/airfield-conditions'].get
    expect(operation?.operationId).toBe('getAirfieldConditions')
    expect(operation?.summary).toBe('Show current airfield conditions and a 12-hour forecast')
    expect(operation?.description).toBe(
      'Returns current airfield conditions and a 12-hour hourly forecast for a read-only airfield. The backend '
      + 'selects the nearest active GeoSphere Austria klima-v2-10min station within 50 km of the airfield '
      + 'coordinates and reads the latest available 10-minute observation at or before the current time for the '
      + 'numeric measurements, selects the nearest active GeoSphere Austria SYNOP station within 50 km of the '
      + 'airfield coordinates and reads the latest available hourly observation at or before the current time to '
      + 'derive a weather category, and reads the hourly point forecast for the nearest `nwp-v2-1h-1km` grid '
      + 'point for the next 12 hours. `ADMIN`, `PILOT`, and `VIEWER` callers may read it when they can read the '
      + 'airfield. Provider failures, missing stations, missing usable parameters, or malformed provider '
      + 'responses leave the affected values null or the forecast array empty and never change the status. The '
      + 'endpoint reads no request body and writes no row, audit entry, or token.')
    expect(operation?.parameters.map((parameter) => parameter.name)).toEqual(['airfieldId'])
    expect(operation?.parameters[0]?.in).toBe('query')
    expect(operation?.parameters[0]?.required).toBe(true)
    expect(operation?.parameters[0]?.description).toBe(
      'Readable airfield identifier as a positive 64-bit integer. Missing, non-numeric, or non-positive text '
      + 'returns 400; an unknown airfield or an airfield the caller cannot read returns 404.')
    expect(operation?.parameters[0]?.schema).toEqual({
      type: 'integer', format: 'int64', minimum: 1,
    })
    expect(operation?.requestBody).toBeUndefined()
    expect(Object.keys(operation?.responses ?? {}).sort()).toEqual(['200', '400', '401', '404'])
    expect(operation?.responses['200']?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/AirfieldConditionsResponse' })
    for (const status of ['400', '401', '404']) {
      expect(operation?.responses[status]?.content?.['application/json']?.schema, status)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    expect(operation?.responses['403']).toBeUndefined()
    expect(operation?.responses['409']).toBeUndefined()

    const tracked = readFileSync(path.resolve(process.cwd(), 'src/api/schema.d.ts'), 'utf8')
    expect(tracked).toContain('AirfieldConditionsResponse: {')
    expect(tracked).toContain('AirfieldForecastEntryResponse: {')
    expect(tracked).toContain('"/api/weather/airfield-conditions"')
    expect(tracked).toContain('get: operations["getAirfieldConditions"]')
    const declaredTypes = readFileSync(path.resolve(process.cwd(), 'src/api/types.ts'), 'utf8')
    expect(declaredTypes).toContain('export type AirfieldConditionsResponse')
    expect(declaredTypes).toContain('export type AirfieldForecastEntryResponse')
    const temporaryDirectory = mkdtempSync(path.join(os.tmpdir(), 'flightlog-conditions-schema-repeat-'))
    try {
      const output = path.join(temporaryDirectory, 'schema.d.ts')
      execFileSync(process.execPath, [
        'node_modules/openapi-typescript/bin/cli.js',
        '../contracts/openapi.yaml',
        '--default-non-nullable', 'false',
        '-o', output,
      ], { cwd: process.cwd(), stdio: 'pipe' })
      expect(readFileSync(output, 'utf8')).toBe(tracked)
    } finally {
      rmSync(temporaryDirectory, { recursive: true, force: true })
    }
  })

  it('documents attachment operations, target types, pagination, and the generated response schema', () => {
    type AttachmentList = paths['/api/{entityType}/{entityId}/attachments']['get']
    type AttachmentUpload = paths['/api/{entityType}/{entityId}/attachments']['post']
    type AttachmentDownload = paths['/api/{entityType}/{entityId}/attachments/{attachmentId}']['get']
    type AttachmentDelete = paths['/api/{entityType}/{entityId}/attachments/{attachmentId}']['delete']
    expectTypeOf<AttachmentList['parameters']['path']>()
      .toEqualTypeOf<{ entityType: 'flights' | 'maintenance'; entityId: number }>()
    expectTypeOf<AttachmentList['parameters']['query']>()
      .toEqualTypeOf<{ page?: number; size?: number } | undefined>()
    expectTypeOf<AttachmentList['responses'][200]['content']['application/json']>()
      .toEqualTypeOf<Schemas['PageResponseAttachmentResponse']>()
    expectTypeOf<keyof AttachmentList['responses']>().toEqualTypeOf<200 | 400 | 401 | 404>()
    expectTypeOf<AttachmentUpload['parameters']['path']>()
      .toEqualTypeOf<{ entityType: 'flights' | 'maintenance'; entityId: number }>()
    expectTypeOf<AttachmentUpload['parameters']['query']>()
      .toEqualTypeOf<{ kind: 'PHOTO' | 'VIDEO' | 'TELEMETRY' }>()
    expectTypeOf<NonNullable<AttachmentUpload['requestBody']>['content']['multipart/form-data']>()
      .toEqualTypeOf<{ file: string }>()
    expectTypeOf<AttachmentUpload['responses'][201]['content']['application/json']>()
      .toEqualTypeOf<Schemas['AttachmentResponse']>()
    expectTypeOf<keyof AttachmentUpload['responses']>().toEqualTypeOf<201 | 400 | 401 | 403 | 404>()
    expectTypeOf<AttachmentDownload['responses'][200]['content']['image/png']>().toEqualTypeOf<string>()
    expectTypeOf<AttachmentDownload['responses'][200]['content']['application/octet-stream']>()
      .toEqualTypeOf<string>()
    expectTypeOf<keyof AttachmentDownload['responses']>().toEqualTypeOf<200 | 400 | 401 | 404>()
    expectTypeOf<AttachmentDelete['responses'][204]['content']>().toEqualTypeOf<undefined>()
    expectTypeOf<keyof AttachmentDelete['responses']>().toEqualTypeOf<204 | 400 | 401 | 403 | 404>()
    expectTypeOf<Schemas['AttachmentResponse']['kind']>().toEqualTypeOf<'PHOTO' | 'VIDEO' | 'TELEMETRY'>()
    expectTypeOf<Schemas['AttachmentResponse']['sizeBytes']>().toEqualTypeOf<number>()

    const responseSchema = openApi.components.schemas.AttachmentResponse
    expect(Object.keys(responseSchema.properties ?? {}).sort())
      .toEqual(['contentType', 'contentUrl', 'filename', 'id', 'kind', 'sizeBytes'])
    expect([...(responseSchema.required ?? [])].sort())
      .toEqual(['contentType', 'contentUrl', 'filename', 'id', 'kind', 'sizeBytes'])
    const validateAttachment = validateComponent('AttachmentResponse')
    const validAttachment = {
      id: 1,
      kind: 'PHOTO',
      filename: 'photo.png',
      contentType: 'image/png',
      sizeBytes: 1,
      contentUrl: '/api/flights/1/attachments/1',
    }
    expect(validateAttachment(validAttachment)).toBe(true)
    expect(validateAttachment({ ...validAttachment, kind: 'DOCUMENT' })).toBe(false)
    expect(validateAttachment({ ...validAttachment, sizeBytes: 0 })).toBe(false)
    expect(validateAttachment({ ...validAttachment, filename: '   ' })).toBe(false)
    expect(validateAttachment({ ...validAttachment, contentUrl: null })).toBe(false)
    const missingId = { ...validAttachment } as Partial<typeof validAttachment>
    delete missingId.id
    expect(validateAttachment(missingId)).toBe(false)

    const list = openApi.paths['/api/{entityType}/{entityId}/attachments'].get
    const upload = openApi.paths['/api/{entityType}/{entityId}/attachments'].post
    const download = openApi.paths['/api/{entityType}/{entityId}/attachments/{attachmentId}'].get
    const remove = openApi.paths['/api/{entityType}/{entityId}/attachments/{attachmentId}'].delete
    for (const operation of [list, upload, download, remove]) {
      const entityType = operation?.parameters.find((parameter) => parameter.name === 'entityType')
      expect(entityType?.in).toBe('path')
      expect(entityType?.required).toBe(true)
      expect(entityType?.schema).toEqual({ type: 'string', enum: ['flights', 'maintenance'] })
    }
    expect(list?.parameters.find((parameter) => parameter.name === 'page')?.schema)
      .toEqual({ type: 'integer', format: 'int32', default: 0, minimum: 0 })
    expect(list?.parameters.find((parameter) => parameter.name === 'size')?.schema)
      .toEqual({ type: 'integer', format: 'int32', default: 20, maximum: 100, minimum: 1 })
    expect(upload?.parameters.find((parameter) => parameter.name === 'kind')?.required).toBe(true)
    expect(upload?.parameters.find((parameter) => parameter.name === 'kind')?.schema)
      .toEqual({ type: 'string', enum: ['PHOTO', 'VIDEO', 'TELEMETRY'] })
    expect(list?.responses['200']?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/PageResponseAttachmentResponse' })
    expect(upload?.responses['201']?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/AttachmentResponse' })
    expect(download?.responses['200']?.content?.['image/png']?.schema)
      .toEqual({ type: 'string', format: 'binary' })
    expect(remove?.responses['204']?.content).toBeUndefined()
    expect(Object.keys(list?.responses ?? {}).sort()).toEqual(['200', '400', '401', '404'])
    expect(Object.keys(upload?.responses ?? {}).sort()).toEqual(['201', '400', '401', '403', '404'])
    expect(Object.keys(download?.responses ?? {}).sort()).toEqual(['200', '400', '401', '404'])
    expect(Object.keys(remove?.responses ?? {}).sort()).toEqual(['204', '400', '401', '403', '404'])

    const tracked = readFileSync(path.resolve(process.cwd(), 'src/api/schema.d.ts'), 'utf8')
    expect(tracked).toContain('AttachmentResponse: {')
    expect(tracked).toContain('"/api/{entityType}/{entityId}/attachments"')
    expect(tracked).toContain('"/api/{entityType}/{entityId}/attachments/{attachmentId}"')
    expect(tracked).toContain('get: operations["listAttachments"]')
    expect(tracked).toContain('post: operations["uploadAttachment"]')
    expect(tracked).toContain('get: operations["downloadAttachment"]')
    expect(tracked).toContain('delete: operations["deleteAttachment"]')
    const declaredTypes = readFileSync(path.resolve(process.cwd(), 'src/api/types.ts'), 'utf8')
    expect(declaredTypes).toContain('export type AttachmentResponse')
    expect(declaredTypes).toContain('export type AttachmentKind')
    const temporaryDirectory = mkdtempSync(path.join(os.tmpdir(), 'flightlog-attachment-schema-repeat-'))
    try {
      const output = path.join(temporaryDirectory, 'schema.d.ts')
      execFileSync(process.execPath, [
        'node_modules/openapi-typescript/bin/cli.js',
        '../contracts/openapi.yaml',
        '--default-non-nullable', 'false',
        '-o', output,
      ], { cwd: process.cwd(), stdio: 'pipe' })
      expect(readFileSync(output, 'utf8')).toBe(tracked)
    } finally {
      rmSync(temporaryDirectory, { recursive: true, force: true })
    }
  })

  it('documents the global search operation and exact response schemas', () => {
    type SearchOperation = paths['/api/search']['get']
    expectTypeOf<SearchOperation['parameters']['query']>().toEqualTypeOf<{ q: string }>()
    expectTypeOf<SearchOperation['responses'][200]['content']['application/json']>()
      .toEqualTypeOf<SearchResponseSchema>()
    expectTypeOf<keyof SearchOperation['responses']>().toEqualTypeOf<200 | 400 | 401>()
    expectTypeOf<SearchResponseSchema['query']>().toEqualTypeOf<string>()
    expectTypeOf<SearchResponseSchema['pilots']>().toEqualTypeOf<SearchResultResponseSchema[]>()
    expectTypeOf<SearchResponseSchema['models']>().toEqualTypeOf<SearchResultResponseSchema[]>()
    expectTypeOf<SearchResponseSchema['airfields']>().toEqualTypeOf<SearchResultResponseSchema[]>()
    expectTypeOf<SearchResponseSchema['flights']>().toEqualTypeOf<SearchResultResponseSchema[]>()
    expectTypeOf<SearchResponseSchema['batteries']>().toEqualTypeOf<SearchResultResponseSchema[]>()
    expectTypeOf<SearchResultResponseSchema['id']>().toEqualTypeOf<number>()
    expectTypeOf<SearchResultResponseSchema['label']>().toEqualTypeOf<string>()
    expectTypeOf<SearchResultResponseSchema['context']>().toEqualTypeOf<string>()

    const operation = openApi.paths['/api/search'].get
    expect(operation?.tags).toEqual(['Search'])
    expect(operation?.operationId).toBe('search')
    expect(operation?.summary).toBe('Search readable records')
    expect(operation?.description).toBe(
      'Returns grouped readable pilots, models, airfields, flights, and batteries matching the trimmed '
      + 'case-insensitive query, with at most 10 results per group and no pagination. Airfields the caller '
      + 'cannot read are excluded, and flight results never reveal hidden airfield identity. All authenticated '
      + 'roles can read it, and the read writes no row or audit entry.')
    expect(operation?.security).toEqual([{ bearerAuth: [] }])
    expect(operation?.parameters.map((parameter) => [parameter.name, parameter.in, parameter.required]))
      .toEqual([['q', 'query', true]])
    const parameter = operation?.parameters[0]
    expect(parameter?.description ?? '').toMatch(/\S/u)
    expect(parameter?.schema).toEqual({ type: 'string' })
    expect(parameter?.schema).not.toHaveProperty('format')
    expect(parameter?.schema).not.toHaveProperty('enum')
    expect(parameter?.schema).not.toHaveProperty('pattern')
    expect(parameter?.schema).not.toHaveProperty('allowableValues')
    expect(Object.keys(operation?.responses ?? {}).sort()).toEqual(['200', '400', '401'])
    expect(operation?.responses['200']?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/SearchResponse' })
    for (const status of ['400', '401']) {
      expect(operation?.responses[status]?.content?.['application/json']?.schema, status)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    expect(operation?.responses['403']).toBeUndefined()
    expect(operation?.responses['404']).toBeUndefined()
    expect(operation?.responses['409']).toBeUndefined()

    const searchSchema = openApi.components.schemas.SearchResponse
    expect(Object.keys(searchSchema.properties ?? {}).sort())
      .toEqual(['airfields', 'batteries', 'flights', 'models', 'pilots', 'query'])
    expect([...(searchSchema.required ?? [])].sort())
      .toEqual(['airfields', 'batteries', 'flights', 'models', 'pilots', 'query'])
    expect(searchSchema.properties?.query).toEqual({
      type: 'string',
      description: 'Trimmed search text used for this response.',
    })
    const groupDescriptions: Record<string, string> = {
      pilots: 'Up to 10 readable pilot matches ordered by name case-insensitive ascending, then ID ascending; empty when none match.',
      models: 'Up to 10 readable model matches ordered by name case-insensitive ascending, then ID ascending; empty when none match.',
      airfields: 'Up to 10 readable airfield matches ordered by name case-insensitive ascending, then ID ascending; empty when none match.',
      flights: 'Up to 10 visible flight matches ordered by takeoff time descending, then ID ascending; empty when none match. Hidden airfield names never match or appear.',
      batteries: 'Up to 10 readable battery matches ordered by name case-insensitive ascending, then ID ascending; empty when none match.',
    }
    for (const [group, description] of Object.entries(groupDescriptions)) {
      expect(searchSchema.properties?.[group], group).toEqual({
        type: 'array',
        description,
        items: { $ref: '#/components/schemas/SearchResultResponse' },
      })
    }

    const resultSchema = openApi.components.schemas.SearchResultResponse
    expect(Object.keys(resultSchema.properties ?? {}).sort()).toEqual(['context', 'id', 'label'])
    expect([...(resultSchema.required ?? [])].sort()).toEqual(['context', 'id', 'label'])
    expect(resultSchema.properties?.id).toEqual({
      type: 'integer',
      format: 'int64',
      description: 'Numeric record identifier for the result link.',
    })
    expect(resultSchema.properties?.label).toEqual({
      type: 'string',
      description: 'Primary display label for this result.',
    })
    expect(resultSchema.properties?.context).toEqual({
      type: 'string',
      description: 'Secondary display context for this result, or an empty string when none applies.',
    })

    const validateSearch = validateComponent('SearchResponse')
    const valid = {
      query: 'Dawn',
      pilots: [{ id: 1, label: 'Dawn Pilot', context: 'D-DAWN' }],
      models: [],
      airfields: [],
      flights: [],
      batteries: [],
    }
    expect(validateSearch(valid)).toBe(true)
    expect(validateSearch({ ...valid, query: 5 })).toBe(false)
    const missingGroups = { ...valid } as Partial<typeof valid>
    delete missingGroups.batteries
    expect(validateSearch(missingGroups)).toBe(false)
    expect(validateSearch({ ...valid, pilots: [{ id: 1, label: 'Dawn Pilot', context: null }] })).toBe(false)
    expect(validateSearch({ ...valid, pilots: [{ id: 1, label: 'Dawn Pilot' }] })).toBe(false)

    const tracked = readFileSync(path.resolve(process.cwd(), 'src/api/schema.d.ts'), 'utf8')
    expect(tracked).toContain('SearchResponse: {')
    expect(tracked).toContain('SearchResultResponse: {')
    expect(tracked).toContain('"/api/search"')
    expect(tracked).toContain('get: operations["search"]')
    const declaredTypes = readFileSync(path.resolve(process.cwd(), 'src/api/types.ts'), 'utf8')
    expect(declaredTypes).toContain('export type SearchResponse')
    expect(declaredTypes).toContain('export type SearchResultResponse')
    const temporaryDirectory = mkdtempSync(path.join(os.tmpdir(), 'flightlog-search-schema-repeat-'))
    try {
      const output = path.join(temporaryDirectory, 'schema.d.ts')
      execFileSync(process.execPath, [
        'node_modules/openapi-typescript/bin/cli.js',
        '../contracts/openapi.yaml',
        '--default-non-nullable', 'false',
        '-o', output,
      ], { cwd: process.cwd(), stdio: 'pipe' })
      expect(readFileSync(output, 'utf8')).toBe(tracked)
    } finally {
      rmSync(temporaryDirectory, { recursive: true, force: true })
    }
  })


  it('validates the flight weather backfill schemas and tracked declarations', () => {
    type Preview = Schemas['FlightWeatherBackfillPreviewResponse']
    type Apply = Schemas['FlightWeatherBackfillResponse']
    expectTypeOf<Preview['eligibleFlightCount']>().toEqualTypeOf<number>()
    expectTypeOf<Apply['candidateCount']>().toEqualTypeOf<number>()
    expectTypeOf<Apply['attemptedCount']>().toEqualTypeOf<number>()
    expectTypeOf<Apply['updatedCount']>().toEqualTypeOf<number>()
    expectTypeOf<Apply['skippedCount']>().toEqualTypeOf<number>()
    expectTypeOf<Apply['rateLimited']>().toEqualTypeOf<boolean>()
    expectTypeOf<OptionalKeys<Preview>>().toEqualTypeOf<never>()
    expectTypeOf<OptionalKeys<Apply>>().toEqualTypeOf<never>()
    expectTypeOf<keyof paths['/api/flights/weather-backfill/preview']['get']['responses']>()
      .toEqualTypeOf<200 | 400 | 401 | 403>()
    expectTypeOf<keyof paths['/api/flights/weather-backfill']['post']['responses']>()
      .toEqualTypeOf<200 | 400 | 401 | 403>()

    const previewDescription =
      'Number of flights with at least one missing weather or wind measurement field at the time of the request.'
    const applyDescriptions: Record<string, string> = {
      candidateCount: 'Number of eligible flights selected when the run started.',
      attemptedCount: 'Number of flights for which a weather suggestion request was started.',
      updatedCount: 'Number of flights where at least one missing weather or wind measurement field was filled.',
      skippedCount: 'Number of attempted flights left unchanged because no usable suggestion value was available.',
      rateLimited: 'True when the provider rate limit stopped the run before all candidates were attempted.',
    }
    const previewSchema = openApi.components.schemas.FlightWeatherBackfillPreviewResponse
    expect(Object.keys(previewSchema.properties ?? {})).toEqual(['eligibleFlightCount'])
    expect([...(previewSchema.required ?? [])]).toEqual(['eligibleFlightCount'])
    expect(previewSchema.properties?.eligibleFlightCount).toEqual({
      type: 'integer',
      format: 'int64',
      minimum: 0,
      description: previewDescription,
    })
    const validatePreview = validateComponent('FlightWeatherBackfillPreviewResponse')
    expect(validatePreview({ eligibleFlightCount: 0 }), 'zero eligible flights').toBe(true)
    expect(validatePreview({ eligibleFlightCount: 3 }), 'positive eligible flights').toBe(true)
    for (const [label, candidate] of [
      ['negative count', { eligibleFlightCount: -1 }],
      ['fractional count', { eligibleFlightCount: 1.5 }],
      ['string count', { eligibleFlightCount: '2' }],
      ['missing count', {}],
    ] as Array<[string, unknown]>) {
      expect(validatePreview(candidate), label).toBe(false)
    }

    const applySchema = openApi.components.schemas.FlightWeatherBackfillResponse
    const applyProperties = ['candidateCount', 'attemptedCount', 'updatedCount', 'skippedCount', 'rateLimited']
    expect(Object.keys(applySchema.properties ?? {}).sort()).toEqual([...applyProperties].sort())
    expect([...(applySchema.required ?? [])].sort()).toEqual([...applyProperties].sort())
    for (const field of ['candidateCount', 'attemptedCount', 'updatedCount', 'skippedCount']) {
      expect(applySchema.properties?.[field], field).toEqual({
        type: 'integer',
        format: 'int64',
        minimum: 0,
        description: applyDescriptions[field],
      })
    }
    expect(applySchema.properties?.rateLimited).toEqual({
      type: 'boolean',
      description: applyDescriptions.rateLimited,
    })
    const validateApply = validateComponent('FlightWeatherBackfillResponse')
    const valid = {
      candidateCount: 2,
      attemptedCount: 2,
      updatedCount: 1,
      skippedCount: 1,
      rateLimited: false,
    }
    expect(validateApply(valid), 'complete backfill result').toBe(true)
    expect(validateApply({ ...valid, rateLimited: true }), 'rate-limited result').toBe(true)
    const missingRateLimited = { ...valid } as Record<string, unknown>
    delete missingRateLimited.rateLimited
    for (const [label, candidate] of [
      ['missing rateLimited', missingRateLimited],
      ['negative candidate', { ...valid, candidateCount: -1 }],
      ['fractional attempted', { ...valid, attemptedCount: 1.5 }],
      ['string skipped', { ...valid, skippedCount: '1' }],
      ['string rateLimited', { ...valid, rateLimited: 'false' }],
      ['null rateLimited', { ...valid, rateLimited: null }],
    ] as Array<[string, unknown]>) {
      expect(validateApply(candidate), label).toBe(false)
    }

    const previewOperation = openApi.paths['/api/flights/weather-backfill/preview'].get
    expect(previewOperation?.operationId).toBe('previewFlightWeatherBackfill')
    expect(previewOperation?.tags).toEqual(['Flights'])
    expect(previewOperation?.summary).toBe('Preview missing flight weather values')
    expect(previewOperation?.description).toBe(
      'Returns the number of flights with at least one missing weather or wind measurement field. ADMIN only; '
      + 'reads no request body and writes no row, audit entry, or token.')
    expect(previewOperation?.requestBody).toBeUndefined()
    expect(previewOperation?.parameters).toBeUndefined()
    expect(Object.keys(previewOperation?.responses ?? {}).sort()).toEqual(['200', '400', '401', '403'])
    expect(previewOperation?.responses['200']?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/FlightWeatherBackfillPreviewResponse' })
    for (const status of ['400', '401', '403']) {
      expect(previewOperation?.responses[status]?.content?.['application/json']?.schema, status)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    expect(previewOperation?.responses['404']).toBeUndefined()
    expect(previewOperation?.responses['409']).toBeUndefined()

    const applyOperation = openApi.paths['/api/flights/weather-backfill'].post
    expect(applyOperation?.operationId).toBe('applyFlightWeatherBackfill')
    expect(applyOperation?.tags).toEqual(['Flights'])
    expect(applyOperation?.summary).toBe('Fill missing flight weather values')
    expect(applyOperation?.description).toBe(
      'Fills only null weather and wind measurement fields on eligible flights from GeoSphere Austria '
      + 'suggestions. ADMIN only; existing non-null values, the free-text weather field, and all other flight '
      + 'fields stay unchanged. Stops without further provider calls when a provider rate limit response is '
      + 'received and reports partial counts.')
    expect(applyOperation?.requestBody).toBeUndefined()
    expect(applyOperation?.parameters).toBeUndefined()
    expect(Object.keys(applyOperation?.responses ?? {}).sort()).toEqual(['200', '400', '401', '403'])
    expect(applyOperation?.responses['200']?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/FlightWeatherBackfillResponse' })
    for (const status of ['400', '401', '403']) {
      expect(applyOperation?.responses[status]?.content?.['application/json']?.schema, status)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    expect(applyOperation?.responses['404']).toBeUndefined()
    expect(applyOperation?.responses['409']).toBeUndefined()

    const tracked = readFileSync(path.resolve(process.cwd(), 'src/api/schema.d.ts'), 'utf8')
    expect(tracked).toContain('FlightWeatherBackfillPreviewResponse: {')
    expect(tracked).toContain('FlightWeatherBackfillResponse: {')
    expect(tracked).toContain('"/api/flights/weather-backfill/preview"')
    expect(tracked).toContain('"/api/flights/weather-backfill"')
    expect(tracked).toContain('get: operations["previewFlightWeatherBackfill"]')
    expect(tracked).toContain('post: operations["applyFlightWeatherBackfill"]')
    expect(tracked).toContain('eligibleFlightCount: number;')
    expect(tracked).toContain('rateLimited: boolean;')
    const declaredTypes = readFileSync(path.resolve(process.cwd(), 'src/api/types.ts'), 'utf8')
    expect(declaredTypes).toContain('export type FlightWeatherBackfillPreviewResponse')
    expect(declaredTypes).toContain('export type FlightWeatherBackfillResponse')
    const temporaryDirectory = mkdtempSync(path.join(os.tmpdir(), 'flightlog-weather-backfill-schema-repeat-'))
    try {
      const output = path.join(temporaryDirectory, 'schema.d.ts')
      execFileSync(process.execPath, [
        'node_modules/openapi-typescript/bin/cli.js',
        '../contracts/openapi.yaml',
        '--default-non-nullable', 'false',
        '-o', output,
      ], { cwd: process.cwd(), stdio: 'pipe' })
      expect(readFileSync(output, 'utf8')).toBe(tracked)
    } finally {
      rmSync(temporaryDirectory, { recursive: true, force: true })
    }
  })

})


describe('saved views generated contract types', () => {
  it('documents saved-view operations, query, request, response types, and exact schema property sets', () => {
    const listOperation = openApi.paths['/api/saved-views'].get
    expect(listOperation?.operationId).toBe('listSavedViews')
    expect(listOperation?.tags).toEqual(['Saved views'])
    expect(listOperation?.summary).toBe('List my saved views')
    expect(listOperation?.description).toMatch(/private saved views/u)
    expect(listOperation?.description).toMatch(/kind/u)
    expect(listOperation?.description).toMatch(/ordered/u)
    expect(listOperation?.description).toMatch(/read-only/u)
    expect(listOperation?.parameters.map((parameter) => [parameter.name, parameter.in, parameter.required]))
      .toEqual([['kind', 'query', false], ['page', 'query', false], ['size', 'query', false]])
    const kindParameter = listOperation?.parameters[0]
    expect(kindParameter?.schema).toEqual({
      type: 'string', enum: ['PILOTS', 'MODELS', 'AIRFIELDS', 'FLIGHTS', 'BATTERIES', 'STATISTICS'],
    })
    expect(listOperation?.parameters[1]?.schema).toMatchObject({
      type: 'integer', format: 'int32', minimum: 0, default: 0,
    })
    expect(listOperation?.parameters[2]?.schema).toMatchObject({
      type: 'integer', format: 'int32', minimum: 1, maximum: 100, default: 20,
    })
    expect(Object.keys(listOperation?.responses ?? {}).sort()).toEqual(['200', '400', '401'])
    expect(listOperation?.responses['200']?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/PageResponseSavedViewResponse' })
    for (const status of ['400', '401']) {
      expect(listOperation?.responses[status]?.content?.['application/json']?.schema, status)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    expect(listOperation?.responses['403']).toBeUndefined()
    expect(listOperation?.responses['404']).toBeUndefined()
    expect(listOperation?.responses['409']).toBeUndefined()

    const createOperation = openApi.paths['/api/saved-views'].post
    expect(createOperation?.operationId).toBe('createSavedView')
    expect(createOperation?.tags).toEqual(['Saved views'])
    expect(createOperation?.summary).toBe('Create a saved view')
    expect(createOperation?.description).toMatch(/private saved view/u)
    expect(createOperation?.description).toMatch(/no audit entry/u)
    expect(createOperation?.requestBody?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/SavedViewRequest' })
    expect(Object.keys(createOperation?.responses ?? {}).sort()).toEqual(['201', '400', '401', '409'])
    expect(createOperation?.responses['201']?.content?.['application/json']?.schema)
      .toEqual({ $ref: '#/components/schemas/SavedViewResponse' })
    for (const status of ['400', '401', '409']) {
      expect(createOperation?.responses[status]?.content?.['application/json']?.schema, status)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    expect(createOperation?.responses['403']).toBeUndefined()
    expect(createOperation?.responses['404']).toBeUndefined()

    const deleteOperation = openApi.paths['/api/saved-views/{id}'].delete
    expect(deleteOperation?.operationId).toBe('deleteSavedView')
    expect(deleteOperation?.tags).toEqual(['Saved views'])
    expect(deleteOperation?.summary).toBe('Delete a saved view')
    expect(deleteOperation?.description).toMatch(/private|owned by the authenticated caller/u)
    expect(deleteOperation?.description).toMatch(/no audit entry/u)
    expect(Object.keys(deleteOperation?.responses ?? {}).sort()).toEqual(['204', '400', '401', '404'])
    expect(deleteOperation?.responses['204']?.content).toBeUndefined()
    for (const status of ['400', '401', '404']) {
      expect(deleteOperation?.responses[status]?.content?.['application/json']?.schema, status)
        .toEqual({ $ref: '#/components/schemas/ApiErrorResponse' })
    }
    expect(deleteOperation?.responses['403']).toBeUndefined()
    expect(deleteOperation?.responses['409']).toBeUndefined()

    const responseSchema = openApi.components.schemas.SavedViewResponse
    expect(Object.keys(responseSchema.properties ?? {}).sort()).toEqual(['filters', 'id', 'kind', 'name'])
    expect([...(responseSchema.required ?? [])].sort()).toEqual(['filters', 'id', 'kind', 'name'])
    const responseProperties = responseSchema.properties as Record<string, Record<string, unknown>>
    expect(responseProperties.id).toEqual({
      type: 'integer', format: 'int64', description: 'Numeric identifier of this saved view.',
    })
    expect(responseProperties.kind).toEqual({
      type: 'string', enum: ['PILOTS', 'MODELS', 'AIRFIELDS', 'FLIGHTS', 'BATTERIES', 'STATISTICS'],
      description: 'View type this saved filter set applies to.',
    })
    expect(responseProperties.name).toEqual({ type: 'string', description: 'Trimmed saved-view name.' })
    expect(responseProperties.filters).toEqual({
      type: 'object', additionalProperties: { type: 'string' },
      description: 'Object mapping view-specific filter keys to trimmed nonblank string values; blank values are omitted.',
    })

    const requestSchema = openApi.components.schemas.SavedViewRequest
    expect(Object.keys(requestSchema.properties ?? {}).sort()).toEqual(['filters', 'kind', 'name'])
    expect([...(requestSchema.required ?? [])].sort()).toEqual(['filters', 'kind', 'name'])
    const requestProperties = requestSchema.properties as Record<string, Record<string, unknown>>
    expect(requestProperties.kind).toEqual({
      type: 'string', enum: ['PILOTS', 'MODELS', 'AIRFIELDS', 'FLIGHTS', 'BATTERIES', 'STATISTICS'],
      description: 'View type this saved filter set applies to.',
    })
    expect(requestProperties.name).toEqual({
      type: 'string', minLength: 1, maxLength: 80, description: 'Trimmed saved-view name.',
    })
    expect(requestProperties.filters).toEqual({
      type: 'object', additionalProperties: { type: 'string' },
      description: 'Object mapping allowed view-specific filter keys to string values; keys must be supported by the selected kind, values are trimmed and blank values are omitted, and unknown keys or non-string values return 400.',
    })

    const pagedSchema = openApi.components.schemas.PageResponseSavedViewResponse
    expect(Object.keys(pagedSchema.properties ?? {}).sort())
      .toEqual(['content', 'page', 'size', 'totalElements', 'totalPages'])
    expect([...(pagedSchema.required ?? [])].sort())
      .toEqual(['content', 'page', 'size', 'totalElements', 'totalPages'])

    expectTypeOf<SavedViewKind>()
      .toEqualTypeOf<'PILOTS' | 'MODELS' | 'AIRFIELDS' | 'FLIGHTS' | 'BATTERIES' | 'STATISTICS'>()
    expectTypeOf<SavedViewListQuery>()
      .toEqualTypeOf<NonNullable<paths['/api/saved-views']['get']['parameters']['query']>>()
    expectTypeOf<SavedViewListQuery>().toEqualTypeOf<{
      kind?: 'PILOTS' | 'MODELS' | 'AIRFIELDS' | 'FLIGHTS' | 'BATTERIES' | 'STATISTICS'; page?: number; size?: number;
    }>()
    expectTypeOf<SavedViewRequest>().toEqualTypeOf<components['schemas']['SavedViewRequest']>()
    expectTypeOf<SavedViewRequest>().toEqualTypeOf<{
      kind: 'PILOTS' | 'MODELS' | 'AIRFIELDS' | 'FLIGHTS' | 'BATTERIES' | 'STATISTICS';
      name: string; filters: { [key: string]: string };
    }>()
    expectTypeOf<SavedViewResponse>().toEqualTypeOf<components['schemas']['SavedViewResponse']>()
    expectTypeOf<SavedViewResponse>().toEqualTypeOf<{
      id: number;
      kind: 'PILOTS' | 'MODELS' | 'AIRFIELDS' | 'FLIGHTS' | 'BATTERIES' | 'STATISTICS';
      name: string; filters: { [key: string]: string };
    }>()
    expectTypeOf<keyof paths['/api/saved-views/{id}']['delete']['responses']>()
      .toEqualTypeOf<204 | 400 | 401 | 404>()

    const tracked = readFileSync(path.resolve(process.cwd(), 'src/api/schema.d.ts'), 'utf8')
    expect(tracked).toContain('SavedViewRequest: {')
    expect(tracked).toContain('SavedViewResponse: {')
    expect(tracked).toContain('PageResponseSavedViewResponse: {')
    expect(tracked).toContain('listSavedViews: {')
    expect(tracked).toContain('createSavedView: {')
    expect(tracked).toContain('deleteSavedView: {')
    expect(tracked).toContain('"/api/saved-views"')
    expect(tracked).toContain('"/api/saved-views/{id}"')
    const declaredTypes = readFileSync(path.resolve(process.cwd(), 'src/api/types.ts'), 'utf8')
    expect(declaredTypes).toContain('export type SavedViewKind')
    expect(declaredTypes).toContain('export type SavedViewListQuery')
    expect(declaredTypes).toContain('export type SavedViewRequest')
    expect(declaredTypes).toContain('export type SavedViewResponse')
    const temporaryDirectory = mkdtempSync(path.join(os.tmpdir(), 'flightlog-saved-view-schema-repeat-'))
    try {
      const output = path.join(temporaryDirectory, 'schema.d.ts')
      execFileSync(process.execPath, [
        'node_modules/openapi-typescript/bin/cli.js',
        '../contracts/openapi.yaml',
        '--default-non-nullable', 'false',
        '-o', output,
      ], { cwd: process.cwd(), stdio: 'pipe' })
      expect(readFileSync(output, 'utf8')).toBe(tracked)
    } finally {
      rmSync(temporaryDirectory, { recursive: true, force: true })
    }
  })

  it('types and validates user preference schemas', () => {
    expectTypeOf<UserPreferencesResponse>().toEqualTypeOf<{
      theme: 'LIGHT' | 'DARK' | 'SYSTEM'
      timezone: string
    }>()
    expectTypeOf<UserPreferencesRequest>().toEqualTypeOf<{
      theme: 'LIGHT' | 'DARK' | 'SYSTEM'
      timezone: string
    }>()
    expectTypeOf<ThemePreference>().toEqualTypeOf<'LIGHT' | 'DARK' | 'SYSTEM'>()

    const responseSchema = openApi.components.schemas.UserPreferencesResponse
    const requestSchema = openApi.components.schemas.UserPreferencesRequest
    expect(Object.keys(responseSchema.properties ?? {})).toEqual(['theme', 'timezone'])
    expect(Object.keys(requestSchema.properties ?? {})).toEqual(['theme', 'timezone'])
    expect(responseSchema.required).toEqual(['theme', 'timezone'])
    expect(requestSchema.required).toEqual(['theme', 'timezone'])
    const responseProperties = responseSchema.properties as Record<string, Record<string, unknown>>
    const requestProperties = requestSchema.properties as Record<string, Record<string, unknown>>
    expect(responseProperties.theme).toMatchObject({
      type: 'string',
      enum: ['LIGHT', 'DARK', 'SYSTEM'],
      description: 'Preferred color theme; SYSTEM follows the operating system theme and is the default.',
    })
    expect(responseProperties.timezone).toMatchObject({
      type: 'string',
      description: 'Preferred IANA timezone identifier; UTC is the default.',
    })
    expect(requestProperties.theme).toMatchObject({
      type: 'string',
      enum: ['LIGHT', 'DARK', 'SYSTEM'],
      description: 'Theme preference: LIGHT, DARK, or SYSTEM.',
    })
    expect(requestProperties.timezone).toMatchObject({
      type: 'string',
      minLength: 1,
      maxLength: 64,
      description: 'Trimmed IANA timezone identifier from the Java ZoneId available set, at most 64 characters; blank, unknown, or offset-only values return 400.',
    })
    expect(requestProperties.timezone).not.toHaveProperty('format')
    expect(requestProperties.timezone).not.toHaveProperty('pattern')
    expect(responseProperties.timezone).not.toHaveProperty('format')

    const validateResponse = validateComponent('UserPreferencesResponse')
    expect(validateResponse({ theme: 'DARK', timezone: 'Europe/Vienna' })).toBe(true)
    expect(validateResponse({ theme: 'SYSTEM', timezone: 'UTC' })).toBe(true)
    expect(validateResponse({ theme: 'NEON', timezone: 'UTC' })).toBe(false)
    expect(validateResponse({ theme: null, timezone: 'UTC' })).toBe(false)
    expect(validateResponse({ theme: 'DARK' })).toBe(false)
    const validateRequest = validateComponent('UserPreferencesRequest')
    expect(validateRequest({ theme: 'LIGHT', timezone: 'UTC' })).toBe(true)
    expect(validateRequest({ theme: 'LIGHT', timezone: 'A'.repeat(64) })).toBe(true)
    expect(validateRequest({ theme: 'LIGHT', timezone: '' })).toBe(false)
    expect(validateRequest({ theme: 'LIGHT', timezone: 'A'.repeat(65) })).toBe(false)
    expect(validateRequest({ theme: 'LIGHT', timezone: null })).toBe(false)
    expect(validateRequest({ theme: 'LIGHT' })).toBe(false)
    expect(validateRequest({ timezone: 'UTC' })).toBe(false)
  })
})
