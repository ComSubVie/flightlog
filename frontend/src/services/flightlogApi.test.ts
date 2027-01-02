import { afterEach, describe, expect, expectTypeOf, it, vi } from 'vitest'
import type { components, operations, paths } from '../api/schema'
import type {
  AirfieldListQuery, AirfieldListSort, AttachmentKind, AttachmentResponse, BatteryImportCommitQuery,
  BatteryImportQuery, BatteryListQuery,
  BatteryListSort, BatteryTransferExportQuery, FlightDayListQuery, FlightDayResponse, FlightFilters,
  FlightListQuery, FlightStatisticsQuery, FlightStatisticsResponse, FlightTransferExportQuery,
  FlightWeatherBackfillPreviewResponse, FlightWeatherBackfillResponse, ModelListQuery,
  ModelStatisticsResponse,
  PageResponse, PilotListQuery, PilotStatisticsResponse, SavedViewKind, SavedViewListQuery, SavedViewRequest,
  SavedViewResponse, SearchResponse, ThemePreference, UserPreferencesRequest, UserPreferencesResponse,
  AirfieldConditionsResponse, WeatherSuggestionQuery, WeatherSuggestionResponse,
} from '../api/types'
import { flightlogApi } from './flightlogApi'

const supportedEntityTypes = ['pilots', 'models', 'airfields', 'flights', 'batteries', 'maintenance'] as const
const completeBackupJson = JSON.stringify({
  formatVersion: 1,
  users: [],
  pilots: [],
  models: [],
  batteries: [],
  airfields: [],
  flights: [],
  charges: [],
  maintenanceEntries: [],
  modelImages: [],
  pilotImages: [],
  comments: [],
  auditEntries: [],
  historicalTargets: [],
})

describe('association and activity request contracts', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('uses generated association and entity path types', () => {
    expectTypeOf<Parameters<typeof flightlogApi.models.addPilot>[1]>()
      .toEqualTypeOf<components['schemas']['ModelPilotRequest']>()
    expectTypeOf<Parameters<typeof flightlogApi.airfields.addShare>[1]>()
      .toEqualTypeOf<number>()
    expectTypeOf<Parameters<typeof flightlogApi.airfields.addShare>[1]>()
      .toEqualTypeOf<components['schemas']['AirfieldShareRequest']['pilotId']>()
    expectTypeOf<Parameters<typeof flightlogApi.comments.list>[0]>()
      .toEqualTypeOf<operations['comments']['parameters']['path']['entityType']>()
    expectTypeOf<(typeof supportedEntityTypes)[number]>()
      .toEqualTypeOf<operations['comments']['parameters']['path']['entityType']>()
    expectTypeOf<Parameters<typeof flightlogApi.comments.add>[0]>()
      .toEqualTypeOf<operations['addComment']['parameters']['path']['entityType']>()
    expectTypeOf<Parameters<typeof flightlogApi.audit.list>[0]>()
      .toEqualTypeOf<operations['audit']['parameters']['path']['entityType']>()
    expectTypeOf<Parameters<typeof flightlogApi.comments.list>[0]>()
      .not.toEqualTypeOf<string>()
    expectTypeOf<Parameters<typeof flightlogApi.comments.add>[0]>()
      .not.toEqualTypeOf<string>()
    expectTypeOf<Parameters<typeof flightlogApi.audit.list>[0]>()
      .not.toEqualTypeOf<string>()
    expectTypeOf<Parameters<typeof flightlogApi.comments.list>[0]>()
      .toEqualTypeOf<Parameters<typeof flightlogApi.comments.add>[0]>()
    expectTypeOf<Parameters<typeof flightlogApi.comments.list>[0]>()
      .toEqualTypeOf<Parameters<typeof flightlogApi.audit.list>[0]>()
  })

  it('posts the same model association and airfield share bodies', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response('{}', { status: 200 }))
      .mockResolvedValueOnce(new Response('{}', { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    await flightlogApi.models.addPilot(12, { pilotId: 34 })
    await flightlogApi.airfields.addShare(56, 78)

    expect(fetchMock).toHaveBeenCalledTimes(2)
    expect(fetchMock.mock.calls[0][0]).toBe('/api/models/12/pilots')
    expect(fetchMock.mock.calls[0][1].method).toBe('POST')
    expect(fetchMock.mock.calls[0][1].body).toBe('{"pilotId":34}')
    expect((fetchMock.mock.calls[0][1].headers as Headers).get('Content-Type')).toBe('application/json')
    expect(fetchMock.mock.calls[1][0]).toBe('/api/airfields/56/shares')
    expect(fetchMock.mock.calls[1][1].method).toBe('POST')
    expect(fetchMock.mock.calls[1][1].body).toBe('{"pilotId":78}')
    expect((fetchMock.mock.calls[1][1].headers as Headers).get('Content-Type')).toBe('application/json')
  })

  it.each(supportedEntityTypes)(
    'preserves comment and audit requests for %s',
    async (entityType) => {
      const fetchMock = vi.fn().mockImplementation(() => Promise.resolve(new Response('{}', { status: 200 })))
      vi.stubGlobal('fetch', fetchMock)

      await flightlogApi.comments.list(entityType, 42, 3)
      await flightlogApi.comments.add(entityType, 42, { text: 'Synthetic note' })
      await flightlogApi.audit.list(entityType, 42)

      expect(fetchMock).toHaveBeenCalledTimes(3)
      expect(fetchMock.mock.calls[0][0]).toBe(`/api/${entityType}/42/comments?page=3&size=20`)
      expect(fetchMock.mock.calls[0][1].method ?? 'GET').toBe('GET')
      expect(fetchMock.mock.calls[1][0]).toBe(`/api/${entityType}/42/comments`)
      expect(fetchMock.mock.calls[1][1].method).toBe('POST')
      expect(fetchMock.mock.calls[1][1].body).toBe('{"text":"Synthetic note"}')
      expect((fetchMock.mock.calls[1][1].headers as Headers).get('Content-Type')).toBe('application/json')
      expect(fetchMock.mock.calls[2][0]).toBe(`/api/${entityType}/42/audit?page=0&size=20`)
      expect(fetchMock.mock.calls[2][1].method ?? 'GET').toBe('GET')
    },
  )
})

describe('flight list query contract', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('uses the generated operation query type for flight filters', () => {
    expectTypeOf<FlightFilters>().toEqualTypeOf<paths['/api/flights']['get']['parameters']['query']>()
    expectTypeOf<FlightListQuery>().toEqualTypeOf<NonNullable<FlightFilters>>()
    expectTypeOf<FlightListQuery['sort']>()
      .toEqualTypeOf<NonNullable<paths['/api/flights']['get']['parameters']['query']>['sort']>()
    expectTypeOf<FlightListQuery['sort']>()
      .toEqualTypeOf<'pilotName' | 'modelName' | 'takeoffAt' | 'durationSeconds' | 'takeoffLandingCount' | undefined>()
    expectTypeOf<NonNullable<FlightListQuery['sort']>>()
      .toEqualTypeOf<'pilotName' | 'modelName' | 'takeoffAt' | 'durationSeconds' | 'takeoffLandingCount'>()
    expectTypeOf<NonNullable<FlightListQuery['sort']>>().not.toEqualTypeOf<string>()
    expectTypeOf<FlightListQuery['order']>().toEqualTypeOf<'asc' | 'desc' | undefined>()
    expectTypeOf<NonNullable<FlightListQuery['order']>>().not.toEqualTypeOf<string>()
    expectTypeOf<FlightTransferExportQuery>()
      .toEqualTypeOf<operations['export']['parameters']['query']>()
  })

  it('serializes flight sort and order only when provided', async () => {
    const emptyPage = { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }
    const fetchMock = vi.fn().mockImplementation(() =>
      Promise.resolve(new Response(JSON.stringify(emptyPage), { status: 200 })))
    vi.stubGlobal('fetch', fetchMock)

    await flightlogApi.flights.list()
    await flightlogApi.flights.list({ page: 2, size: 10, sort: 'takeoffAt', order: 'asc' })
    await flightlogApi.flights.list({})
    await flightlogApi.flights.list({ sort: 'pilotName' })
    await flightlogApi.flights.list({ order: 'desc' })
    await flightlogApi.flights.list({ search: '  Dawn  ' })
    await flightlogApi.flights.list({ search: '   ' })
    await flightlogApi.flights.list({ search: 'Dawn', sort: 'takeoffAt', order: 'desc' })

    expect(fetchMock.mock.calls.map((call) => call[0])).toEqual([
      '/api/flights?page=0&size=20',
      '/api/flights?page=2&size=10&sort=takeoffAt&order=asc',
      '/api/flights?page=0&size=20',
      '/api/flights?page=0&size=20&sort=pilotName',
      '/api/flights?page=0&size=20&order=desc',
      '/api/flights?page=0&size=20&search=Dawn',
      '/api/flights?page=0&size=20',
      '/api/flights?page=0&size=20&search=Dawn&sort=takeoffAt&order=desc',
    ])
    expect(fetchMock.mock.calls.every((call) => (call[1].method ?? 'GET') === 'GET')).toBe(true)
  })

  describe('flight-day list query contract', () => {
    afterEach(() => vi.unstubAllGlobals())

    it('uses the generated flight-day query and response types', () => {
      expectTypeOf<FlightDayListQuery>()
        .toEqualTypeOf<NonNullable<paths['/api/flight-days']['get']['parameters']['query']>>()
      expectTypeOf<FlightDayResponse>().toEqualTypeOf<components['schemas']['FlightDayResponse']>()
      expectTypeOf<FlightDayListQuery>().toEqualTypeOf<{
        page?: number; size?: number; pilotId?: number; modelId?: number; airfieldId?: number;
        batteryId?: number; fromDate?: string; toDate?: string;
      }>()
    })

    it('serializes exact query keys and omits blank filters', async () => {
      const emptyPage = { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }
      const fetchMock = vi.fn().mockImplementation(() =>
        Promise.resolve(new Response(JSON.stringify(emptyPage), { status: 200 })))
      vi.stubGlobal('fetch', fetchMock)

      await flightlogApi.flightDays.list()
      await flightlogApi.flightDays.list({
        page: 2, size: 50, pilotId: 1, modelId: 2, airfieldId: 3, batteryId: 4,
        fromDate: '2026-12-01', toDate: '2026-12-31',
      })
      await flightlogApi.flightDays.list({
        pilotId: undefined, fromDate: ' 2026-12-01 ', toDate: '   ', airfieldId: undefined,
      })

      expect(fetchMock.mock.calls.map((call) => call[0])).toEqual([
        '/api/flight-days?page=0&size=20',
        '/api/flight-days?page=2&size=50&pilotId=1&modelId=2&airfieldId=3&batteryId=4'
          + '&fromDate=2026-12-01&toDate=2026-12-31',
        '/api/flight-days?page=0&size=20&fromDate=2026-12-01',
      ])
      expect(fetchMock.mock.calls.every((call) => (call[1].method ?? 'GET') === 'GET')).toBe(true)
    })
  })

  describe('flight export and reference requests', () => {
    afterEach(() => vi.unstubAllGlobals())

    it('uses the selected format Accept type and forwards all export filters without page slicing', async () => {
      const fetchMock = vi.fn().mockResolvedValue(new Response('', {
        status: 200,
        headers: { 'Content-Disposition': 'attachment; filename="flight-history.csv"' },
      }))
      vi.stubGlobal('fetch', fetchMock)
      await flightlogApi.flightTransfers.export({
        format: 'csv', bom: true, pilotId: 5, modelId: 6, airfieldId: 7, batteryId: 8,
        fromDate: '2026-01-02', toDate: '2026-01-03',
      })
      const requestUrl = new URL(fetchMock.mock.calls[0][0] as string, 'http://localhost')
      expect(requestUrl.pathname).toBe('/api/flight-transfers/export')
      expect(Object.fromEntries(requestUrl.searchParams)).toEqual({
        format: 'csv', bom: 'true', pilotId: '5', modelId: '6', airfieldId: '7',
        batteryId: '8', fromDate: '2026-01-02', toDate: '2026-01-03',
      })
      expect((fetchMock.mock.calls[0][1].headers as Headers).get('Accept')).toBe('text/csv; charset=UTF-8')
      expect(requestUrl.searchParams.has('page')).toBe(false)
    })

    it('requests XLSX and paginates stable references with generated query declarations', async () => {
      const fetchMock = vi.fn()
        .mockResolvedValueOnce(new Response('', {
          status: 200,
          headers: { 'Content-Disposition': 'attachment; filename="flight-history.xlsx"' },
        }))
        .mockResolvedValueOnce(new Response('{"content":[],"page":1,"size":10,"totalElements":0,"totalPages":0}', {
          status: 200,
        }))
      vi.stubGlobal('fetch', fetchMock)
      await flightlogApi.flightTransfers.export({ format: 'xlsx', pilotId: 4 })
      const references = await flightlogApi.flightTransfers.references({ kind: 'pilot', page: 1, size: 10 })
      expect((fetchMock.mock.calls[0][1].headers as Headers).get('Accept'))
        .toBe('application/vnd.openxmlformats-officedocument.spreadsheetml.sheet')
      const referenceUrl = new URL(fetchMock.mock.calls[1][0] as string, 'http://localhost')
      expect(referenceUrl.pathname).toBe('/api/flight-transfers/references')
      expect(Object.fromEntries(referenceUrl.searchParams)).toEqual({ kind: 'pilot', page: '1', size: '10' })
      expect(references.page).toBe(1)
    })
  })

  describe('battery export requests', () => {
    afterEach(() => vi.unstubAllGlobals())

    it('uses the generated battery export query type', () => {
      expectTypeOf<BatteryTransferExportQuery>()
        .toEqualTypeOf<operations['exportBatteryData']['parameters']['query']>()
      expectTypeOf<BatteryTransferExportQuery['format']>()
        .toEqualTypeOf<'json' | 'sqlite' | 'csv' | 'xlsx'>()
      expectTypeOf<BatteryTransferExportQuery['bom']>().toEqualTypeOf<boolean | undefined>()
    })

    it.each([
      ['json', { format: 'json' as const }, { format: 'json' }, 'application/json'],
      ['sqlite', { format: 'sqlite' as const }, { format: 'sqlite' }, 'application/vnd.sqlite3'],
      ['csv', { format: 'csv' as const, bom: true }, { format: 'csv', bom: 'true' },
        'text/csv; charset=UTF-8'],
      ['xlsx', { format: 'xlsx' as const }, { format: 'xlsx' },
        'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'],
    ] as const)('uses %s Accept media type and sends only format and BOM query', async (
      format, query, expectedQuery, accept,
    ) => {
      const fetchMock = vi.fn().mockResolvedValue(new Response('', {
        status: 200,
        headers: { 'Content-Disposition': `attachment; filename="battery-data.${format}"` },
      }))
      vi.stubGlobal('fetch', fetchMock)
      const result = await flightlogApi.batteryTransfers.export(query)
      const requestUrl = new URL(fetchMock.mock.calls[0][0] as string, 'http://localhost')
      expect(requestUrl.pathname).toBe('/api/battery-transfers/export')
      expect(Object.fromEntries(requestUrl.searchParams)).toEqual(expectedQuery)
      expect([...requestUrl.searchParams.keys()].sort()).toEqual(Object.keys(expectedQuery).sort())
      expect((fetchMock.mock.calls[0][1].headers as Headers).get('Accept')).toBe(accept)
      expect(result.filename).toBe(`battery-data.${format}`)
    })

    it('defaults an omitted CSV BOM to false and omits BOM for non-CSV formats', async () => {
      const fetchMock = vi.fn()
        .mockResolvedValueOnce(new Response('', {
          status: 200,
          headers: { 'Content-Disposition': 'attachment; filename="battery-data.csv"' },
        }))
        .mockResolvedValueOnce(new Response('', {
          status: 200,
          headers: { 'Content-Disposition': 'attachment; filename="battery-data.json"' },
        }))
      vi.stubGlobal('fetch', fetchMock)
      await flightlogApi.batteryTransfers.export({ format: 'csv' })
      await flightlogApi.batteryTransfers.export({ format: 'json', bom: true })
      const csvUrl = new URL(fetchMock.mock.calls[0][0] as string, 'http://localhost')
      const jsonUrl = new URL(fetchMock.mock.calls[1][0] as string, 'http://localhost')
      expect(Object.fromEntries(csvUrl.searchParams)).toEqual({ format: 'csv', bom: 'false' })
      expect(Object.fromEntries(jsonUrl.searchParams)).toEqual({ format: 'json' })
    })
  })

  describe('battery import requests', () => {
    afterEach(() => vi.unstubAllGlobals())

    it('uses the generated battery import query types', () => {
      expectTypeOf<BatteryImportQuery>()
        .toEqualTypeOf<operations['previewBatteryImport']['parameters']['query']>()
      expectTypeOf<BatteryImportCommitQuery>()
        .toEqualTypeOf<operations['importBatteryData']['parameters']['query']>()
      expectTypeOf<BatteryImportQuery['format']>().toEqualTypeOf<'json' | 'sqlite'>()
      expectTypeOf<BatteryImportQuery['defaultPilotIds']>().toEqualTypeOf<number[]>()
      expectTypeOf<BatteryImportCommitQuery['previewToken']>().toEqualTypeOf<string>()
    })

    it('previews with repeated default pilot IDs and an optional raw assignments part', async () => {
      const fetchMock = vi.fn()
        .mockResolvedValueOnce(new Response(JSON.stringify({
          previewToken: 'preview-token',
          counts: { batteries: { create: 1, update: 0, noOp: 0 }, charges: { create: 0, update: 0, noOp: 0 } },
          batteries: [],
        }), { status: 200 }))
        .mockResolvedValueOnce(new Response(JSON.stringify({
          previewToken: 'second-token',
          counts: { batteries: { create: 0, update: 0, noOp: 1 }, charges: { create: 0, update: 0, noOp: 0 } },
          batteries: [],
        }), { status: 200 }))
      vi.stubGlobal('fetch', fetchMock)
      const file = new File(['{"formatVersion":1}'], 'batteries.json', { type: 'application/json' })
      const preview = await flightlogApi.batteryTransfers.previewImport(file, 'json', [7, 3])
      expect(preview.previewToken).toBe('preview-token')
      const firstUrl = new URL(fetchMock.mock.calls[0][0] as string, 'http://localhost')
      expect(firstUrl.pathname).toBe('/api/battery-transfers/preview')
      expect(firstUrl.searchParams.get('format')).toBe('json')
      expect(firstUrl.searchParams.getAll('defaultPilotIds')).toEqual(['7', '3'])
      expect(firstUrl.searchParams.has('previewToken')).toBe(false)
      const firstBody = fetchMock.mock.calls[0][1]?.body as FormData
      expect(firstBody.get('file')).toBe(file)
      expect(firstBody.has('assignments')).toBe(false)

      await flightlogApi.batteryTransfers.previewImport(file, 'sqlite', [7], { 'battery-a': [9, 8] })
      const secondUrl = new URL(fetchMock.mock.calls[1][0] as string, 'http://localhost')
      expect(secondUrl.searchParams.get('format')).toBe('sqlite')
      expect(secondUrl.searchParams.getAll('defaultPilotIds')).toEqual(['7'])
      const secondBody = fetchMock.mock.calls[1][1]?.body as FormData
      expect(secondBody.get('assignments')).toBe('{"battery-a":[9,8]}')
    })

    it('imports with previewToken, default pilot IDs, and assignments', async () => {
      const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({
        counts: { batteries: { create: 1, update: 2, noOp: 3 }, charges: { create: 4, update: 0, noOp: 1 } },
      }), { status: 200 }))
      vi.stubGlobal('fetch', fetchMock)
      const file = new File(['sqlite'], 'batteries.sqlite', { type: 'application/vnd.sqlite3' })
      const result = await flightlogApi.batteryTransfers.import(
        file, 'sqlite', 'preview-token', [4, 6], { 'battery-a': [5] })
      expect(result.counts.batteries.update).toBe(2)
      const requestUrl = new URL(fetchMock.mock.calls[0][0] as string, 'http://localhost')
      expect(requestUrl.pathname).toBe('/api/battery-transfers/import')
      expect(requestUrl.searchParams.get('format')).toBe('sqlite')
      expect(requestUrl.searchParams.getAll('defaultPilotIds')).toEqual(['4', '6'])
      expect(requestUrl.searchParams.get('previewToken')).toBe('preview-token')
      const body = fetchMock.mock.calls[0][1]?.body as FormData
      expect(body.get('file')).toBe(file)
      expect(body.get('assignments')).toBe('{"battery-a":[5]}')
      expect(fetchMock.mock.calls[0][1]?.method).toBe('POST')
    })
  })

  it('sends supported query keys individually and preserves pagination defaults', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response('{}', { status: 200 }))
      .mockResolvedValueOnce(new Response('{}', { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    await flightlogApi.flights.list({
      pilotId: 1,
      modelId: 2,
      airfieldId: 3,
      batteryId: 4,
      fromDate: '2026-01-02',
      toDate: '2026-02-03',
      page: 3,
      size: 40,
    })

    const requestUrl = new URL(fetchMock.mock.calls[0][0] as string, 'http://localhost')
    expect([...requestUrl.searchParams.keys()].sort()).toEqual([
      'airfieldId', 'batteryId', 'fromDate', 'modelId', 'page', 'pilotId', 'size', 'toDate',
    ])
    expect(Object.fromEntries(requestUrl.searchParams)).toEqual({
      pilotId: '1',
      modelId: '2',
      airfieldId: '3',
      batteryId: '4',
      fromDate: '2026-01-02',
      toDate: '2026-02-03',
      page: '3',
      size: '40',
    })

    await flightlogApi.flights.list()

    const defaultUrl = new URL(fetchMock.mock.calls[1][0] as string, 'http://localhost')
    expect(Object.fromEntries(defaultUrl.searchParams)).toEqual({ page: '0', size: '20' })
  })

  it('deletes one flight with DELETE and returns the bodyless void result', async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response(null, { status: 204 }))
    vi.stubGlobal('fetch', fetchMock)

    const result = await flightlogApi.flights.delete(42)

    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(fetchMock.mock.calls[0][0]).toBe('/api/flights/42')
    expect(fetchMock.mock.calls[0][1].method).toBe('DELETE')
    expect(result).toBeUndefined()
    expectTypeOf<Parameters<typeof flightlogApi.flights.delete>[0]>().toEqualTypeOf<number>()
    expectTypeOf<Awaited<ReturnType<typeof flightlogApi.flights.delete>>>().toEqualTypeOf<void>()
  })
})

describe('JSON merge multipart request contract', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('uses the generated query and multipart parameter types', () => {
    expectTypeOf<Parameters<typeof flightlogApi.dataTransfer.previewMerge>[1]>()
      .toEqualTypeOf<NonNullable<operations['preview']['parameters']['query']>['mode']>()
    expectTypeOf<Parameters<typeof flightlogApi.dataTransfer.previewMerge>[1]>()
      .not.toEqualTypeOf<string>()
    expectTypeOf<NonNullable<Parameters<typeof flightlogApi.dataTransfer.previewMerge>[1]>>()
      .toEqualTypeOf<NonNullable<NonNullable<operations['preview']['parameters']['query']>['mode']>>()
    expectTypeOf<NonNullable<Parameters<typeof flightlogApi.dataTransfer.previewMerge>[1]>>()
      .not.toEqualTypeOf<string>()
    expectTypeOf<Parameters<typeof flightlogApi.dataTransfer.importMerge>[1]>()
      .toEqualTypeOf<NonNullable<operations['importBackup']['parameters']['query']['mode']>>()
    expectTypeOf<Parameters<typeof flightlogApi.dataTransfer.importMerge>[1]>()
      .not.toEqualTypeOf<string>()
    expectTypeOf<NonNullable<operations['preview']['requestBody']>['content']['multipart/form-data']>()
      .toEqualTypeOf<{ file: string }>()
  })

  describe('flight-history import multipart request contract', () => {
    afterEach(() => vi.unstubAllGlobals())

    it('uses generated format, mode, scope, confirmation, token, and multipart file declarations', () => {
      type PreviewQuery = operations['previewFlightImport']['parameters']['query']
      type ImportQuery = operations['importFlights']['parameters']['query']
      type PreviewParameters = Parameters<typeof flightlogApi.flightTransfers.previewImport>
      type ImportParameters = Parameters<typeof flightlogApi.flightTransfers.import>
      type PreviewOptions = NonNullable<PreviewParameters[2]>
      type ImportOptions = NonNullable<ImportParameters[3]>

      expectTypeOf<PreviewParameters[1]>().toEqualTypeOf<PreviewQuery['format']>()
      expectTypeOf<PreviewParameters[1]>().not.toEqualTypeOf<string>()
      expectTypeOf<ImportParameters[1]>().toEqualTypeOf<ImportQuery['format']>()
      expectTypeOf<ImportParameters[1]>().not.toEqualTypeOf<string>()
      expectTypeOf<ImportParameters[2]>().toEqualTypeOf<ImportQuery['previewToken']>()
      expectTypeOf<PreviewParameters[2]>().toEqualTypeOf<Omit<PreviewQuery, 'format'> | undefined>()
      expectTypeOf<ImportParameters[3]>().toEqualTypeOf<Omit<ImportQuery, 'format' | 'previewToken'> | undefined>()
      expectTypeOf<PreviewOptions['mode']>().toEqualTypeOf<PreviewQuery['mode']>()
      expectTypeOf<NonNullable<PreviewOptions['mode']>>().toEqualTypeOf<NonNullable<PreviewQuery['mode']>>()
      expectTypeOf<NonNullable<PreviewOptions['mode']>>().not.toEqualTypeOf<string>()
      expectTypeOf<ImportOptions['mode']>().toEqualTypeOf<ImportQuery['mode']>()
      expectTypeOf<NonNullable<ImportOptions['mode']>>().toEqualTypeOf<NonNullable<ImportQuery['mode']>>()
      expectTypeOf<NonNullable<ImportOptions['mode']>>().not.toEqualTypeOf<string>()
      expectTypeOf<operations['previewFlightImport']['parameters']['query']>()
        .toEqualTypeOf<{
          format: 'csv' | 'xlsx'; mode?: 'merge' | 'replace'
          pilotKeys?: string[]; fromDate?: string; toDate?: string
        }>()
      expectTypeOf<operations['importFlights']['parameters']['query']>()
        .toEqualTypeOf<{
          format: 'csv' | 'xlsx'; mode?: 'merge' | 'replace'; previewToken: string
          pilotKeys?: string[]; fromDate?: string; toDate?: string; confirmReplace?: boolean
        }>()
      expectTypeOf<NonNullable<operations['previewFlightImport']['requestBody']>['content']['multipart/form-data']>()
        .toEqualTypeOf<{ file: string }>()
    })

    it('sends format and preview token as query parameters with only the file in multipart data', async () => {
      const fetchMock = vi.fn()
        .mockResolvedValueOnce(new Response('{"previewToken":"token","mode":"merge","scope":null,"flights":{"create":0,"update":0,"noOp":1,"remove":0}}', {
          status: 200,
        }))
        .mockResolvedValueOnce(new Response('{"flights":{"create":0,"update":0,"noOp":1,"remove":0}}', { status: 200 }))
      vi.stubGlobal('fetch', fetchMock)
      const file = new File(['synthetic'], 'flight-history.csv', { type: 'text/csv' })

      await flightlogApi.flightTransfers.previewImport(file, 'csv')
      await flightlogApi.flightTransfers.import(file, 'xlsx', 'opaque-preview-token')

      const previewUrl = new URL(fetchMock.mock.calls[0][0] as string, 'http://localhost')
      const previewBody = fetchMock.mock.calls[0][1]?.body as FormData
      expect(previewUrl.pathname).toBe('/api/flight-transfers/preview')
      expect(Object.fromEntries(previewUrl.searchParams)).toEqual({ format: 'csv', mode: 'merge' })
      expect(fetchMock.mock.calls[0][1].method).toBe('POST')
      expect([...previewBody.keys()]).toEqual(['file'])
      expect(previewBody.get('file')).toBe(file)

      const importUrl = new URL(fetchMock.mock.calls[1][0] as string, 'http://localhost')
      const importBody = fetchMock.mock.calls[1][1]?.body as FormData
      expect(importUrl.pathname).toBe('/api/flight-transfers/import')
      expect(Object.fromEntries(importUrl.searchParams)).toEqual({
        format: 'xlsx', mode: 'merge', previewToken: 'opaque-preview-token',
      })
      expect(fetchMock.mock.calls[1][1].method).toBe('POST')
      expect([...importBody.keys()]).toEqual(['file'])
      expect(importBody.get('file')).toBe(file)
    })

    it('repeats stable pilot keys and sends inclusive dates and separate replace confirmation', async () => {
      const fetchMock = vi.fn()
        .mockResolvedValueOnce(new Response('{"previewToken":"replace-token","mode":"replace","scope":{"pilotKeys":["p-a","p-b"],"fromDate":"2026-03-01","toDate":"2026-03-31"},"flights":{"create":1,"update":2,"noOp":3,"remove":4}}', { status: 200 }))
        .mockResolvedValueOnce(new Response('{"flights":{"create":1,"update":2,"noOp":3,"remove":4}}', { status: 200 }))
      vi.stubGlobal('fetch', fetchMock)
      const file = new File(['header'], 'replacement.csv', { type: 'text/csv' })
      const options = {
        mode: 'replace' as const, pilotKeys: ['p-a', 'p&b', 'p-a'],
        fromDate: '2026-03-01', toDate: '2026-03-31',
      }

      await flightlogApi.flightTransfers.previewImport(file, 'csv', options)
      await flightlogApi.flightTransfers.import(file, 'csv', 'replace-token', {
        ...options, confirmReplace: true,
      })

      const previewUrl = new URL(fetchMock.mock.calls[0][0] as string, 'http://localhost')
      const importUrl = new URL(fetchMock.mock.calls[1][0] as string, 'http://localhost')
      expect(previewUrl.searchParams.getAll('pilotKeys')).toEqual(['p-a', 'p&b', 'p-a'])
      expect(importUrl.searchParams.getAll('pilotKeys')).toEqual(['p-a', 'p&b', 'p-a'])
      expect([...previewUrl.searchParams]).toEqual([
        ['format', 'csv'], ['mode', 'replace'],
        ['pilotKeys', 'p-a'], ['pilotKeys', 'p&b'], ['pilotKeys', 'p-a'],
        ['fromDate', '2026-03-01'], ['toDate', '2026-03-31'],
      ])
      expect([...importUrl.searchParams]).toEqual([
        ['format', 'csv'], ['mode', 'replace'], ['previewToken', 'replace-token'],
        ['pilotKeys', 'p-a'], ['pilotKeys', 'p&b'], ['pilotKeys', 'p-a'],
        ['fromDate', '2026-03-01'], ['toDate', '2026-03-31'], ['confirmReplace', 'true'],
      ])
      expect(previewUrl.searchParams.get('fromDate')).toBe('2026-03-01')
      expect(previewUrl.searchParams.get('toDate')).toBe('2026-03-31')
      expect(importUrl.searchParams.get('confirmReplace')).toBe('true')
    })

    it('omits empty optional values and a false replacement confirmation', async () => {
      const fetchMock = vi.fn().mockResolvedValueOnce(new Response('{}', { status: 200 }))
      vi.stubGlobal('fetch', fetchMock)
      const file = new File(['header'], 'flight-history.csv', { type: 'text/csv' })

      await flightlogApi.flightTransfers.import(file, 'csv', '', {
        pilotKeys: [], fromDate: '', toDate: '', confirmReplace: false,
      })

      const importUrl = new URL(fetchMock.mock.calls[0][0] as string, 'http://localhost')
      expect([...importUrl.searchParams]).toEqual([['format', 'csv'], ['mode', 'merge']])
      expect((fetchMock.mock.calls[0][1].body as FormData).get('file')).toBe(file)
    })
  })

  it('describes and calls the pilot image endpoints with multipart and binary contracts', async () => {
    expectTypeOf<components['schemas']['PilotResponse']['imageUrl']>().toEqualTypeOf<string>()
    expectTypeOf<components['schemas']['BackupDocument']['pilotImages']>()
      .toEqualTypeOf<components['schemas']['PilotImageRecord'][]>()
    expectTypeOf<components['schemas']['PilotImageRecord']>().toEqualTypeOf<{
      key: string; pilotKey: string; imageBase64: string;
    }>()
    expectTypeOf<paths['/api/pilots/{id}/image']['put']['requestBody']>()
      .toEqualTypeOf<{ content: { 'multipart/form-data': { file: string } } } | undefined>()
    expectTypeOf<paths['/api/pilots/{id}/image']['get']['responses'][200]['content']>()
      .toEqualTypeOf<{ 'image/png': string; 'image/svg+xml': string }>()
    expectTypeOf<Parameters<typeof flightlogApi.pilots.uploadImage>>()
      .toEqualTypeOf<[id: number, file: File]>()
    expectTypeOf<ReturnType<typeof flightlogApi.pilots.removeManager>>()
      .toEqualTypeOf<Promise<components['schemas']['PilotResponse']>>()

    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response('{"imageUrl":"/api/pilots/4/image"}', { status: 200 }))
      .mockResolvedValueOnce(new Response('{"imageUrl":"/api/pilots/4/image"}', { status: 200 }))
      .mockResolvedValueOnce(new Response(new Blob(['svg'], { type: 'image/svg+xml' }), { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)
    const file = new File(['png'], 'pilot.png', { type: 'image/png' })

    await flightlogApi.pilots.uploadImage(4, file)
    await flightlogApi.pilots.removeImage(4)
    await flightlogApi.pilots.image('/api/pilots/4/image')

    expect(fetchMock.mock.calls[0][0]).toBe('/api/pilots/4/image')
    expect(fetchMock.mock.calls[0][1].method).toBe('PUT')
    expect((fetchMock.mock.calls[0][1].body as FormData).get('file')).toBe(file)
    expect(fetchMock.mock.calls[1][0]).toBe('/api/pilots/4/image')
    expect(fetchMock.mock.calls[1][1].method).toBe('DELETE')
    expect(fetchMock.mock.calls[2][0]).toBe('/api/pilots/4/image')
    expect(fetchMock.mock.calls[2][1].method ?? 'GET').toBe('GET')
  })

  it('sends mode and previewToken as generated query parameters and only file in multipart data', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response('{}', { status: 200 }))
      .mockResolvedValueOnce(new Response('{}', { status: 200 }))
      .mockResolvedValueOnce(new Response('{}', { status: 200 }))
      .mockResolvedValueOnce(new Response('{}', { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)
    const file = new File([completeBackupJson], 'backup.json', { type: 'application/json' })
    const backup = new File([completeBackupJson], 'replacement.json', { type: 'application/json' })

    await flightlogApi.dataTransfer.previewMerge(file)
    await flightlogApi.dataTransfer.importMerge(file, 'merge', 'opaque-token')
    await flightlogApi.dataTransfer.previewMerge(backup, 'replace')
    await flightlogApi.dataTransfer.importMerge(backup, 'replace', 'replace-token', true)

    const previewUrl = new URL(fetchMock.mock.calls[0][0] as string, 'http://localhost')
    const previewBody = fetchMock.mock.calls[0][1]?.body as FormData
    expect(previewUrl.pathname).toBe('/api/data-transfers/backup/preview')
    expect(Object.fromEntries(previewUrl.searchParams)).toEqual({ mode: 'merge' })
    expect([...previewBody.keys()]).toEqual(['file'])
    expect(previewBody.get('file')).toBe(file)

    const importUrl = new URL(fetchMock.mock.calls[1][0] as string, 'http://localhost')
    const importBody = fetchMock.mock.calls[1][1]?.body as FormData
    expect(importUrl.pathname).toBe('/api/data-transfers/backup/import')
    expect(Object.fromEntries(importUrl.searchParams)).toEqual({
      mode: 'merge',
      previewToken: 'opaque-token',
    })
    expect([...importBody.keys()]).toEqual(['file'])
    expect(importBody.get('file')).toBe(file)

    const replacePreviewUrl = new URL(fetchMock.mock.calls[2][0] as string, 'http://localhost')
    expect(Object.fromEntries(replacePreviewUrl.searchParams)).toEqual({ mode: 'replace' })
    const replacePreviewBody = fetchMock.mock.calls[2][1]?.body as FormData
    expect(replacePreviewBody.get('file')).toBe(backup)
    const replaceImportUrl = new URL(fetchMock.mock.calls[3][0] as string, 'http://localhost')
    expect(Object.fromEntries(replaceImportUrl.searchParams)).toEqual({
      mode: 'replace',
      previewToken: 'replace-token',
      confirmReplace: 'true',
    })
    const backupPreviewBody = fetchMock.mock.calls[3][1]?.body as FormData
    expect(backupPreviewBody.get('file')).toBe(backup)
  })
})

describe('battery list query contract', () => {
  afterEach(() => vi.unstubAllGlobals())

  const emptyPage = { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }

  it('uses the generated battery list query type for the optional name filter', () => {
    expectTypeOf<BatteryListQuery>()
      .toEqualTypeOf<NonNullable<paths['/api/batteries']['get']['parameters']['query']>>()
    expectTypeOf<BatteryListQuery['name']>().toEqualTypeOf<string | undefined>()
    expectTypeOf<BatteryListQuery['sort']>().toEqualTypeOf<BatteryListSort | undefined>()
    expectTypeOf<BatteryListQuery['sort']>()
      .toEqualTypeOf<NonNullable<paths['/api/batteries']['get']['parameters']['query']>['sort']>()
    expectTypeOf<NonNullable<BatteryListQuery['sort']>>()
      .toEqualTypeOf<'name' | 'cellCount' | 'capacity' | 'cycles' | 'healthScore' | 'status'>()
    expectTypeOf<NonNullable<BatteryListQuery['sort']>>().not.toEqualTypeOf<string>()
    expectTypeOf<BatteryListQuery['order']>().toEqualTypeOf<'asc' | 'desc' | undefined>()
    expectTypeOf<NonNullable<BatteryListQuery['order']>>().not.toEqualTypeOf<string>()
  })

  it('encodes page, size, and a nonblank name and omits blank names', async () => {
    const fetchMock = vi.fn().mockImplementation(() =>
      Promise.resolve(new Response(JSON.stringify(emptyPage), { status: 200 })))
    vi.stubGlobal('fetch', fetchMock)

    await flightlogApi.batteries.list()
    await flightlogApi.batteries.list(2, 50)
    await flightlogApi.batteries.list(1, 20, '  AlphA  ')
    await flightlogApi.batteries.list(0, 20, '   ')

    expect(fetchMock.mock.calls.map((call) => call[0])).toEqual([
      '/api/batteries?page=0&size=20',
      '/api/batteries?page=2&size=50',
      '/api/batteries?page=1&size=20&name=AlphA',
      '/api/batteries?page=0&size=20',
    ])
    expect(fetchMock.mock.calls.every((call) => (call[1].method ?? 'GET') === 'GET')).toBe(true)
  })

  it('serializes battery sort and order only when provided', async () => {
    const fetchMock = vi.fn().mockImplementation(() =>
      Promise.resolve(new Response(JSON.stringify(emptyPage), { status: 200 })))
    vi.stubGlobal('fetch', fetchMock)

    await flightlogApi.batteries.list()
    await flightlogApi.batteries.list(1, 15, ' Pack ', { sort: ' capacity ', order: ' asc ' })
    await flightlogApi.batteries.list(0, 20, '   ', { sort: '   ', order: '' })
    await flightlogApi.batteries.list(0, 20, undefined, { sort: 'healthScore' })
    await flightlogApi.batteries.list(0, 20, undefined, { order: 'desc' })

    expect(fetchMock.mock.calls.map((call) => call[0])).toEqual([
      '/api/batteries?page=0&size=20',
      '/api/batteries?page=1&size=15&name=Pack&sort=capacity&order=asc',
      '/api/batteries?page=0&size=20',
      '/api/batteries?page=0&size=20&sort=healthScore',
      '/api/batteries?page=0&size=20&order=desc',
    ])
    expect(fetchMock.mock.calls.every((call) => (call[1].method ?? 'GET') === 'GET')).toBe(true)
  })
})

describe('airfield list query contract', () => {
  afterEach(() => vi.unstubAllGlobals())

  const emptyPage = { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }

  it('uses the generated airfield list query type and serializes sort and order only when provided', async () => {
    expectTypeOf<AirfieldListQuery>()
      .toEqualTypeOf<NonNullable<paths['/api/airfields']['get']['parameters']['query']>>()
    expectTypeOf<AirfieldListQuery['sort']>().toEqualTypeOf<AirfieldListSort | undefined>()
    expectTypeOf<AirfieldListQuery['sort']>()
      .toEqualTypeOf<NonNullable<paths['/api/airfields']['get']['parameters']['query']>['sort']>()
    expectTypeOf<NonNullable<AirfieldListQuery['sort']>>()
      .toEqualTypeOf<'name' | 'latitude' | 'longitude' | 'elevationMeters' | 'visibility' | 'madbId' | 'flightCount' | 'lastFlightDate'>()
    expectTypeOf<NonNullable<AirfieldListQuery['sort']>>().not.toEqualTypeOf<string>()
    expectTypeOf<AirfieldListQuery['order']>().toEqualTypeOf<'asc' | 'desc' | undefined>()
    expectTypeOf<NonNullable<AirfieldListQuery['order']>>().not.toEqualTypeOf<string>()
    const fetchMock = vi.fn().mockImplementation(() =>
      Promise.resolve(new Response(JSON.stringify(emptyPage), { status: 200 })))
    vi.stubGlobal('fetch', fetchMock)

    await flightlogApi.airfields.list()
    await flightlogApi.airfields.list(2, 10, 7, { sort: ' latitude ', order: ' desc ' })
    await flightlogApi.airfields.list(0, 20, undefined, { sort: '\t', order: '' })
    await flightlogApi.airfields.list(0, 20, undefined, { sort: 'name' })
    await flightlogApi.airfields.list(0, 20, undefined, { order: 'asc' })
    await flightlogApi.airfields.list(0, 20, undefined, { search: '  Field  ' })
    await flightlogApi.airfields.list(0, 20, undefined, { search: '   ' })
    await flightlogApi.airfields.list(2, 10, 7, { search: 'Field', sort: ' name ', order: ' desc ' })

    expect(fetchMock.mock.calls.map((call) => call[0])).toEqual([
      '/api/airfields?page=0&size=20',
      '/api/airfields?page=2&size=10&pilotId=7&sort=latitude&order=desc',
      '/api/airfields?page=0&size=20',
      '/api/airfields?page=0&size=20&sort=name',
      '/api/airfields?page=0&size=20&order=asc',
      '/api/airfields?page=0&size=20&search=Field',
      '/api/airfields?page=0&size=20',
      '/api/airfields?page=2&size=10&pilotId=7&search=Field&sort=name&order=desc',
    ])
    expect(fetchMock.mock.calls.every((call) => (call[1].method ?? 'GET') === 'GET')).toBe(true)
  })
})

describe('model list query contract', () => {
  afterEach(() => vi.unstubAllGlobals())

  const emptyPage = { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }

  it('uses the generated model list query type for the seven model filters and sort keys', () => {
    expectTypeOf<ModelListQuery>()
      .toEqualTypeOf<NonNullable<paths['/api/models']['get']['parameters']['query']>>()
    expectTypeOf<Pick<ModelListQuery,
      'name' | 'type' | 'status' | 'minSizeMm' | 'maxSizeMm' | 'minWeightGrams' | 'maxWeightGrams'
    >>().toEqualTypeOf<{
      name?: string; type?: 'PLANE' | 'HELICOPTER' | 'DRONE' | 'OTHER';
      status?: 'BUILDING' | 'READY' | 'MAINTENANCE_NEEDED' | 'CRASHED' | 'RETIRED';
      minSizeMm?: number; maxSizeMm?: number; minWeightGrams?: number; maxWeightGrams?: number;
    }>()
    expectTypeOf<ModelListQuery['sort']>()
      .toEqualTypeOf<'flightCount' | 'totalDurationSeconds' | 'averageDurationSeconds' | 'usagePerPilot' | undefined>()
    expectTypeOf<ModelListQuery['order']>().toEqualTypeOf<'asc' | 'desc' | undefined>()
    expectTypeOf<PilotListQuery>()
      .toEqualTypeOf<NonNullable<paths['/api/pilots']['get']['parameters']['query']>>()
    expectTypeOf<PilotListQuery['sort']>()
      .toEqualTypeOf<'flightCount' | 'totalDurationSeconds' | 'averageDurationSeconds' | 'lastFlightDate' | undefined>()
    expectTypeOf<PilotListQuery['order']>().toEqualTypeOf<'asc' | 'desc' | undefined>()
  })

  it('keeps existing positional callers and encodes only nonblank model filters', async () => {
    const fetchMock = vi.fn().mockImplementation(() =>
      Promise.resolve(new Response(JSON.stringify(emptyPage), { status: 200 })))
    vi.stubGlobal('fetch', fetchMock)

    await flightlogApi.models.list()
    await flightlogApi.models.list(2, 50)
    await flightlogApi.models.list(1, 20, 7)
    await flightlogApi.models.list(0, 20, undefined, {
      name: '  Alpha  ', type: 'DRONE', status: 'MAINTENANCE_NEEDED',
      minSizeMm: ' 1200 ', maxSizeMm: '1300', minWeightGrams: ' 1234.5 ', maxWeightGrams: '2000',
    })
    await flightlogApi.models.list(0, 20, undefined, {
      name: '   ', type: undefined, status: '', minSizeMm: '  ', maxSizeMm: undefined,
      minWeightGrams: '\t', maxWeightGrams: '',
    })

    expect(fetchMock.mock.calls.slice(0, 3).map((call) => call[0])).toEqual([
      '/api/models?page=0&size=20',
      '/api/models?page=2&size=50',
      '/api/models?page=1&size=20&pilotId=7',
    ])
    const filteredUrl = new URL(fetchMock.mock.calls[3][0] as string, 'http://localhost')
    expect(filteredUrl.pathname).toBe('/api/models')
    expect(Object.fromEntries(filteredUrl.searchParams)).toEqual({
      page: '0', size: '20', name: 'Alpha', type: 'DRONE', status: 'MAINTENANCE_NEEDED',
      minSizeMm: '1200', maxSizeMm: '1300', minWeightGrams: '1234.5', maxWeightGrams: '2000',
    })
    expect(fetchMock.mock.calls[4][0]).toBe('/api/models?page=0&size=20')
    expect(fetchMock.mock.calls.every((call) => (call[1].method ?? 'GET') === 'GET')).toBe(true)
  })

  it('encodes trimmed model sort and order with existing filters and omits blank values', async () => {
    const fetchMock = vi.fn().mockImplementation(() =>
      Promise.resolve(new Response(JSON.stringify(emptyPage), { status: 200 })))
    vi.stubGlobal('fetch', fetchMock)

    await flightlogApi.models.list(0, 20, 7, {
      name: '  Alpha  ', status: 'READY', sort: ' usagePerPilot ', order: ' asc ',
    })
    await flightlogApi.models.list(1, 10, undefined, { sort: '   ', order: '' })
    await flightlogApi.models.list(0, 20, undefined, { sort: 'flightCount', order: undefined })

    const sorted = new URL(fetchMock.mock.calls[0][0] as string, 'http://localhost')
    expect(sorted.pathname).toBe('/api/models')
    expect(Object.fromEntries(sorted.searchParams)).toEqual({
      page: '0', size: '20', pilotId: '7', name: 'Alpha', status: 'READY',
      sort: 'usagePerPilot', order: 'asc',
    })
    expect(fetchMock.mock.calls[1][0]).toBe('/api/models?page=1&size=10')
    expect(fetchMock.mock.calls[2][0]).toBe('/api/models?page=0&size=20&sort=flightCount')
  })

  it('forwards invalid numeric model filter text without local numeric validation', async () => {
    const fetchMock = vi.fn().mockImplementation(() =>
      Promise.resolve(new Response(JSON.stringify(emptyPage), { status: 200 })))
    vi.stubGlobal('fetch', fetchMock)

    await flightlogApi.models.list(0, 20, undefined, {
      minSizeMm: '1.5', maxSizeMm: 'abc', minWeightGrams: '0', maxWeightGrams: '-4.2',
    })

    const requestUrl = new URL(fetchMock.mock.calls[0][0] as string, 'http://localhost')
    expect(requestUrl.pathname).toBe('/api/models')
    expect(Object.fromEntries(requestUrl.searchParams)).toEqual({
      page: '0', size: '20', minSizeMm: '1.5', maxSizeMm: 'abc', minWeightGrams: '0', maxWeightGrams: '-4.2',
    })
  })
})

describe('battery health request contract', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('requests GET /api/battery-health and returns the generated response type', async () => {
    expectTypeOf<ReturnType<typeof flightlogApi.batteries.health>>()
      .toEqualTypeOf<Promise<components['schemas']['BatteryHealthResponse']>>()
    expectTypeOf<paths['/api/battery-health']['get']['responses'][200]['content']['application/json']>()
      .toEqualTypeOf<components['schemas']['BatteryHealthResponse']>()
    const fetchMock = vi.fn().mockResolvedValueOnce(new Response(JSON.stringify({
      batteries: [{
        id: 4, name: 'Synthetic pack', cellCount: 2, capacity: 1800, cycles: null,
        status: 'ACTIVE', pilots: [{ id: 7, name: 'Synthetic pilot' }],
        charges: [{
          id: 9, batteryId: 4, chargedAt: '2026-01-02T10:00:00Z', capacityCharged: 900,
          cellVoltages: [3.7, 3.8], cellResistances: null,
        }],
      }],
    }), { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    const result = await flightlogApi.batteries.health()

    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(fetchMock.mock.calls[0][0]).toBe('/api/battery-health')
    expect(fetchMock.mock.calls[0][1].method ?? 'GET').toBe('GET')
    expect((fetchMock.mock.calls[0][1].headers as Headers).get('Accept')).toBe('application/json')
    expect(result.batteries[0].name).toBe('Synthetic pack')
    expect(result.batteries[0].cycles).toBeNull()
    expect(result.batteries[0].charges[0].cellResistances).toBeNull()
  })
})

describe('statistics client', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('requests statistics with no query string when filters are omitted or blank', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response('{}', { status: 200 }))
      .mockResolvedValueOnce(new Response('{}', { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    await flightlogApi.statistics.get()
    await flightlogApi.statistics.get({ pilotId: undefined, modelId: undefined, airfieldId: undefined,
      batteryId: undefined, fromDate: '', toDate: '   ' })

    expect(fetchMock).toHaveBeenCalledTimes(2)
    expect(fetchMock.mock.calls[0][0]).toBe('/api/flight-statistics')
    expect(fetchMock.mock.calls[1][0]).toBe('/api/flight-statistics')
    expect(fetchMock.mock.calls[0][1].method).toBeUndefined()
  })

  it('encodes each nonblank filter with the exact query key and no page or size', async () => {
    const fetchMock = vi.fn().mockImplementation(() => Promise.resolve(new Response('{}', { status: 200 })))
    vi.stubGlobal('fetch', fetchMock)

    const filters: FlightStatisticsQuery = {
      pilotId: 1,
      modelId: 2,
      airfieldId: 3,
      batteryId: 4,
      fromDate: '2025-01-01',
      toDate: '2025-01-02',
    }
    await flightlogApi.statistics.get(filters)
    const url = new URL(String(fetchMock.mock.calls[0][0]), 'http://localhost')
    expect(url.pathname).toBe('/api/flight-statistics')
    expect(url.searchParams.get('pilotId')).toBe('1')
    expect(url.searchParams.get('modelId')).toBe('2')
    expect(url.searchParams.get('airfieldId')).toBe('3')
    expect(url.searchParams.get('batteryId')).toBe('4')
    expect(url.searchParams.get('fromDate')).toBe('2025-01-01')
    expect(url.searchParams.get('toDate')).toBe('2025-01-02')
    expect([...url.searchParams.keys()]).toEqual([
      'pilotId', 'modelId', 'airfieldId', 'batteryId', 'fromDate', 'toDate',
    ])
    expect(url.searchParams.has('page')).toBe(false)
    expect(url.searchParams.has('size')).toBe(false)

    await flightlogApi.statistics.get({ pilotId: 7, fromDate: '  ', toDate: undefined })
    expect(fetchMock.mock.calls[1][0]).toBe('/api/flight-statistics?pilotId=7')
  })

  it('returns the generated response type', () => {
    expectTypeOf<Awaited<ReturnType<typeof flightlogApi.statistics.get>>>()
      .toEqualTypeOf<FlightStatisticsResponse>()
    expectTypeOf<Parameters<typeof flightlogApi.statistics.get>[0]>()
      .toEqualTypeOf<FlightStatisticsQuery | undefined>()
  })
})


describe('pilot list query contract', () => {
  afterEach(() => vi.unstubAllGlobals())

  const emptyPage = { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 }

  it('keeps existing pilot list callers and encodes only nonblank sort and order values', async () => {
    const fetchMock = vi.fn().mockImplementation(() =>
      Promise.resolve(new Response(JSON.stringify(emptyPage), { status: 200 })))
    vi.stubGlobal('fetch', fetchMock)

    await flightlogApi.pilots.list()
    await flightlogApi.pilots.list(1)
    await flightlogApi.pilots.list(2, 50)
    await flightlogApi.pilots.list(1, 20, { sort: ' lastFlightDate ', order: ' asc ' })
    await flightlogApi.pilots.list(0, 20, { sort: '   ', order: '' })
    await flightlogApi.pilots.list(0, 20, { sort: 'flightCount', order: undefined })
    await flightlogApi.pilots.list(0, 20, { search: '  Alpha  ' })
    await flightlogApi.pilots.list(0, 20, { search: '   ' })
    await flightlogApi.pilots.list(0, 20, { search: 'Alpha', sort: ' flightCount ', order: ' asc ' })

    expect(fetchMock.mock.calls.map((call) => call[0])).toEqual([
      '/api/pilots?page=0&size=20',
      '/api/pilots?page=1&size=20',
      '/api/pilots?page=2&size=50',
      '/api/pilots?page=1&size=20&sort=lastFlightDate&order=asc',
      '/api/pilots?page=0&size=20',
      '/api/pilots?page=0&size=20&sort=flightCount',
      '/api/pilots?page=0&size=20&search=Alpha',
      '/api/pilots?page=0&size=20',
      '/api/pilots?page=0&size=20&search=Alpha&sort=flightCount&order=asc',
    ])
    expect(fetchMock.mock.calls.every((call) => (call[1].method ?? 'GET') === 'GET')).toBe(true)
  })
})

describe('pilot and model statistics client', () => {
  afterEach(() => vi.unstubAllGlobals())

  const pilotStatistics = {
    summary: {
      averageDurationSeconds: 60, firstFlightDate: '2025-01-01', lastFlightDate: '2025-01-01',
      currentYear: 2026, currentYearFlightCount: 0,
    },
    activity: {
      monthly: [{ year: 2025, month: 1, flights: 1, totalDurationSeconds: 60 }],
      daily: [{ date: '2025-01-01', flights: 1 }], longestStreakDays: 1, latestStreakDays: 1,
      busiestDay: { date: '2025-01-01', flights: 1 },
    },
    footprint: {
      distinctModelCount: 1, distinctAirfieldCount: 1,
      mostUsedModel: { id: 2, name: 'Synthetic model', flights: 1, totalDurationSeconds: 60 },
      mostUsedAirfield: { airfieldId: 3, name: 'Synthetic field', flights: 1, totalDurationSeconds: 60 },
      totalTakeoffs: 1, totalLandings: 1,
    },
  }
  const modelStatistics = {
    summary: {
      averageDurationSeconds: 60, firstFlightDate: '2025-01-01', lastFlightDate: '2025-01-01',
      pilotFlights: [{ pilotId: 1, name: 'Synthetic pilot', flights: 1 }],
    },
    activity: { monthly: [], lastMaintenanceDate: null, flightsSinceLastMaintenance: 1 },
    footprint: {
      airfields: [], averageBatteryPacksPerFlight: 1.25, averageTakeoffsPerFlight: 1,
      averageLandingsPerFlight: 1,
    },
  }

  it('requests pilot and model statistics by ID and returns typed responses', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response(JSON.stringify(pilotStatistics), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify(modelStatistics), { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    const pilotResult = await flightlogApi.pilots.statistics(7)
    const modelResult = await flightlogApi.models.statistics(8)

    expect(fetchMock.mock.calls.map((call) => call[0])).toEqual([
      '/api/pilots/7/statistics', '/api/models/8/statistics',
    ])
    expect(fetchMock.mock.calls.every((call) => (call[1].method ?? 'GET') === 'GET')).toBe(true)
    expectTypeOf(pilotResult).toEqualTypeOf<PilotStatisticsResponse>()
    expectTypeOf(modelResult).toEqualTypeOf<ModelStatisticsResponse>()
    expect(pilotResult.footprint.mostUsedModel?.id).toBe(2)
    expect(modelResult.summary.pilotFlights[0].name).toBe('Synthetic pilot')
  })
})

describe('global search client', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('requests GET /api/search with the exact q parameter and returns the generated response type', async () => {
    const response: SearchResponse = {
      query: 'Dawn',
      pilots: [{ id: 7, label: 'Dawn Pilot', context: 'D-DAWN' }],
      models: [],
      airfields: [],
      flights: [],
      batteries: [],
    }
    const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify(response), { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    const result = await flightlogApi.search.query('Dawn')

    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(fetchMock.mock.calls[0][0]).toBe('/api/search?q=Dawn')
    expect(fetchMock.mock.calls[0][1].method ?? 'GET').toBe('GET')
    const url = new URL(String(fetchMock.mock.calls[0][0]), 'http://localhost')
    expect([...url.searchParams.entries()]).toEqual([['q', 'Dawn']])
    expectTypeOf(result).toEqualTypeOf<SearchResponse>()
    expectTypeOf<Parameters<typeof flightlogApi.search.query>[0]>().toEqualTypeOf<string>()
    expect(result.pilots[0]?.label).toBe('Dawn Pilot')
  })
})

describe('weather suggestion client', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('requests GET /api/weather/suggestion with encoded query parameters and a typed response', async () => {
    const response: WeatherSuggestionResponse = {
      available: true, stationName: 'Station One', observedAt: '2026-01-02T10:10:00+00:00',
      temperatureCelsius: 12.3, windSpeedKmh: 4.1, windGustKmh: null, windDirectionDegrees: 0,
      airPressureHpa: 1013.3, humidityPercent: 55.6, sunDurationSeconds: 124,
      weatherCategory: 'CLOUDY', weatherCategoryStationName: 'Synop Station',
      weatherCategoryObservedAt: '2026-01-02T10:00:00+00:00',
    }
    const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify(response), { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    const suggestion = await flightlogApi.weather.suggestion({
      airfieldId: 12, takeoffAt: '2026-01-02T10:15:00+02:00',
    })

    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(fetchMock.mock.calls[0][0]).toBe(
      '/api/weather/suggestion?airfieldId=12&takeoffAt=2026-01-02T10%3A15%3A00%2B02%3A00')
    const url = new URL(String(fetchMock.mock.calls[0][0]), 'http://localhost')
    expect([...url.searchParams.entries()]).toEqual([
      ['airfieldId', '12'], ['takeoffAt', '2026-01-02T10:15:00+02:00'],
    ])
    expect(fetchMock.mock.calls[0][1].method ?? 'GET').toBe('GET')
    expectTypeOf(suggestion).toEqualTypeOf<WeatherSuggestionResponse>()
    expectTypeOf<Parameters<typeof flightlogApi.weather.suggestion>[0]>()
      .toEqualTypeOf<WeatherSuggestionQuery>()
    expectTypeOf<Parameters<typeof flightlogApi.weather.suggestion>[0]>()
      .toEqualTypeOf<{ airfieldId: number; takeoffAt: string }>()
    expect(suggestion.temperatureCelsius).toBe(12.3)
    expect(suggestion.windGustKmh).toBeNull()
    expect(suggestion.airPressureHpa).toBe(1013.3)
    expect(suggestion.humidityPercent).toBe(55.6)
    expect(suggestion.sunDurationSeconds).toBe(124)
    expect(suggestion.weatherCategory).toBe('CLOUDY')
    expect(suggestion.weatherCategoryStationName).toBe('Synop Station')
    expect(suggestion.weatherCategoryObservedAt).toBe('2026-01-02T10:00:00+00:00')
  })
})

describe('airfield conditions client', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('requests GET /api/weather/airfield-conditions with the airfield query and typed response', async () => {
    const response: AirfieldConditionsResponse = {
      available: true, timezone: 'UTC', stationName: 'Station One', observedAt: '2026-01-02T10:20:00Z',
      temperatureCelsius: 12.3, windSpeedKmh: 4.1, windGustKmh: 9.0, windDirectionDegrees: 0,
      airPressureHpa: 1013.3, humidityPercent: 55.6, sunDurationSeconds: 124,
      weatherCategory: 'CLOUDY', weatherCategoryStationName: 'Synop Station',
      weatherCategoryObservedAt: '2026-01-02T10:00:00Z',
      forecast: [{
        forecastAt: '2026-01-02T11:00:00Z', temperatureCelsius: 11.1, windSpeedKmh: 18.0,
        windGustKmh: 27.0, windDirectionDegrees: 217, weatherCategory: 'VERY_CLOUDY', precipitationMm: 0.5,
      }],
    }
    const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify(response), { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    const conditions = await flightlogApi.weather.airfieldConditions({ airfieldId: 12 })

    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(fetchMock.mock.calls[0][0]).toBe('/api/weather/airfield-conditions?airfieldId=12')
    expect(fetchMock.mock.calls[0][1].method ?? 'GET').toBe('GET')
    expect(fetchMock.mock.calls[0][1].body).toBeUndefined()
    expectTypeOf(conditions).toEqualTypeOf<AirfieldConditionsResponse>()
    expectTypeOf<Parameters<typeof flightlogApi.weather.airfieldConditions>[0]>()
      .toEqualTypeOf<{ airfieldId: number }>()
    expect(conditions.timezone).toBe('UTC')
    expect(conditions.forecast[0].forecastAt).toBe('2026-01-02T11:00:00Z')
  })
})

describe('flight weather backfill client', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('requests preview and apply with exact methods, no request body, and typed responses', async () => {
    const preview: FlightWeatherBackfillPreviewResponse = { eligibleFlightCount: 3 }
    const apply: FlightWeatherBackfillResponse = {
      candidateCount: 3,
      attemptedCount: 3,
      updatedCount: 2,
      skippedCount: 1,
      rateLimited: false,
    }
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response(JSON.stringify(preview), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify(apply), { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)

    const previewResult = await flightlogApi.weather.backfillPreview()
    const applyResult = await flightlogApi.weather.backfill()

    expect(fetchMock).toHaveBeenCalledTimes(2)
    expect(fetchMock.mock.calls[0][0]).toBe('/api/flights/weather-backfill/preview')
    expect(fetchMock.mock.calls[0][1].method ?? 'GET').toBe('GET')
    expect(fetchMock.mock.calls[0][1].body).toBeUndefined()
    expect(fetchMock.mock.calls[1][0]).toBe('/api/flights/weather-backfill')
    expect(fetchMock.mock.calls[1][1].method).toBe('POST')
    expect(fetchMock.mock.calls[1][1].body).toBeUndefined()
    expectTypeOf(previewResult).toEqualTypeOf<FlightWeatherBackfillPreviewResponse>()
    expectTypeOf(applyResult).toEqualTypeOf<FlightWeatherBackfillResponse>()
    expectTypeOf<FlightWeatherBackfillPreviewResponse>()
      .toEqualTypeOf<components['schemas']['FlightWeatherBackfillPreviewResponse']>()
    expectTypeOf<FlightWeatherBackfillResponse>()
      .toEqualTypeOf<components['schemas']['FlightWeatherBackfillResponse']>()
    expectTypeOf<FlightWeatherBackfillPreviewResponse['eligibleFlightCount']>().toEqualTypeOf<number>()
    expectTypeOf<FlightWeatherBackfillResponse['rateLimited']>().toEqualTypeOf<boolean>()
    expect(previewResult.eligibleFlightCount).toBe(3)
    expect(applyResult.updatedCount).toBe(2)
    expect(applyResult.skippedCount).toBe(1)
  })
})

describe('attachment client', () => {
  afterEach(() => vi.unstubAllGlobals())

  const attachmentRecord: AttachmentResponse = {
    id: 4,
    kind: 'PHOTO',
    filename: 'photo.png',
    contentType: 'image/png',
    sizeBytes: 1024,
    contentUrl: '/api/flights/12/attachments/4',
  }

  it('lists attachment pages with generated entity path types', async () => {
    const page = { content: [attachmentRecord], page: 0, size: 20, totalElements: 1, totalPages: 1 }
    const fetchMock = vi.fn().mockImplementation(() =>
      Promise.resolve(new Response(JSON.stringify(page), { status: 200 })))
    vi.stubGlobal('fetch', fetchMock)

    const first = await flightlogApi.attachments.list('flights', 12)
    await flightlogApi.attachments.list('maintenance', 13, 2, 50)

    expect(fetchMock.mock.calls.map((call) => call[0])).toEqual([
      '/api/flights/12/attachments?page=0&size=20',
      '/api/maintenance/13/attachments?page=2&size=50',
    ])
    expect(fetchMock.mock.calls.every((call) => (call[1].method ?? 'GET') === 'GET')).toBe(true)
    expect(first.content[0]?.filename).toBe('photo.png')
    expectTypeOf<Parameters<typeof flightlogApi.attachments.list>[0]>()
      .toEqualTypeOf<operations['listAttachments']['parameters']['path']['entityType']>()
    expectTypeOf<Parameters<typeof flightlogApi.attachments.list>[0]>()
      .toEqualTypeOf<'flights' | 'maintenance'>()
    expectTypeOf<Parameters<typeof flightlogApi.attachments.list>[0]>().not.toEqualTypeOf<string>()
    expectTypeOf<AttachmentResponse>().toEqualTypeOf<components['schemas']['AttachmentResponse']>()
    expectTypeOf<AttachmentKind>().toEqualTypeOf<'PHOTO' | 'VIDEO' | 'TELEMETRY'>()
  })

  it('uploads one multipart file with the selected kind query', async () => {
    const fetchMock = vi.fn().mockResolvedValue(
      new Response(JSON.stringify(attachmentRecord), { status: 201 }))
    vi.stubGlobal('fetch', fetchMock)
    const file = new File(['png'], 'photo.png', { type: 'image/png' })

    const result = await flightlogApi.attachments.upload('flights', 12, 'PHOTO', file)

    expect(fetchMock).toHaveBeenCalledTimes(1)
    expect(fetchMock.mock.calls[0][0]).toBe('/api/flights/12/attachments?kind=PHOTO')
    const init = fetchMock.mock.calls[0][1] as RequestInit
    expect(init.method).toBe('POST')
    expect(init.body).toBeInstanceOf(FormData)
    expect((init.body as FormData).get('file')).toBe(file)
    expect((init.headers as Headers).get('Content-Type')).toBeNull()
    expect((init.headers as Headers).get('Accept')).toBe('application/json')
    expect(result.id).toBe(4)
    expectTypeOf<Parameters<typeof flightlogApi.attachments.upload>[2]>()
      .toEqualTypeOf<AttachmentKind>()
  })

  it('deletes attachments and fetches authenticated content bytes', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(new Response('raw bytes', { status: 200, headers: { 'Content-Type': 'text/plain' } }))
    vi.stubGlobal('fetch', fetchMock)

    const removed = await flightlogApi.attachments.remove('maintenance', 13, 4)
    const content = await flightlogApi.attachments.content('/api/maintenance/13/attachments/4')

    expect(removed).toBeUndefined()
    expect(fetchMock.mock.calls[0][0]).toBe('/api/maintenance/13/attachments/4')
    expect(fetchMock.mock.calls[0][1].method).toBe('DELETE')
    expect(fetchMock.mock.calls[1][0]).toBe('/api/maintenance/13/attachments/4')
    expect(fetchMock.mock.calls[1][1].method ?? 'GET').toBe('GET')
    expect((fetchMock.mock.calls[1][1].headers as Headers).get('Accept')).toBe('image/*')
    expect(await content.text()).toBe('raw bytes')
  })
})

describe('saved views client', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('lists saved views with exact query keys and omits blank kinds', async () => {
    const page = {
      content: [{
        id: 1, kind: 'PILOTS', name: 'Alpha', filters: { search: 'Alpha' },
      }],
      page: 0, size: 20, totalElements: 1, totalPages: 1,
    }
    const fetchMock = vi.fn().mockImplementation(() =>
      Promise.resolve(new Response(JSON.stringify(page), { status: 200 })))
    vi.stubGlobal('fetch', fetchMock)

    const first = await flightlogApi.savedViews.list('PILOTS', 2, 50)
    await flightlogApi.savedViews.list('', 1, 20)
    await flightlogApi.savedViews.list('   ', 0, 20)
    await flightlogApi.savedViews.list(undefined, 3, 30)

    expect(fetchMock.mock.calls.map((call) => call[0])).toEqual([
      '/api/saved-views?kind=PILOTS&page=2&size=50',
      '/api/saved-views?page=1&size=20',
      '/api/saved-views?page=0&size=20',
      '/api/saved-views?page=3&size=30',
    ])
    expect(fetchMock.mock.calls.every((call) => (call[1].method ?? 'GET') === 'GET')).toBe(true)
    expect(first.content[0]?.name).toBe('Alpha')
    expectTypeOf<SavedViewKind>()
      .toEqualTypeOf<'PILOTS' | 'MODELS' | 'AIRFIELDS' | 'FLIGHTS' | 'BATTERIES' | 'STATISTICS'>()
    expectTypeOf<SavedViewListQuery>()
      .toEqualTypeOf<NonNullable<operations['listSavedViews']['parameters']['query']>>()
    expectTypeOf<SavedViewListQuery>().toEqualTypeOf<{
      kind?: 'PILOTS' | 'MODELS' | 'AIRFIELDS' | 'FLIGHTS' | 'BATTERIES' | 'STATISTICS'; page?: number; size?: number;
    }>()
    expectTypeOf(first).toEqualTypeOf<PageResponse<SavedViewResponse>>()
    expectTypeOf<SavedViewResponse>().toEqualTypeOf<components['schemas']['SavedViewResponse']>()
  })

  it('creates one saved view with the generated request body and deletes by ID', async () => {
    const created: SavedViewResponse = {
      id: 7, kind: 'STATISTICS', name: 'Stats view', filters: { pilotId: '5' },
    }
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response(JSON.stringify(created), { status: 201 }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
    vi.stubGlobal('fetch', fetchMock)
    const request: SavedViewRequest = {
      kind: 'STATISTICS', name: 'Stats view', filters: { pilotId: '5' },
    }

    const result = await flightlogApi.savedViews.create(request)
    const removed = await flightlogApi.savedViews.remove(7)

    expect(fetchMock).toHaveBeenCalledTimes(2)
    expect(fetchMock.mock.calls[0][0]).toBe('/api/saved-views')
    expect(fetchMock.mock.calls[0][1].method).toBe('POST')
    expect(fetchMock.mock.calls[0][1].body).toBe(
      '{"kind":"STATISTICS","name":"Stats view","filters":{"pilotId":"5"}}')
    expect((fetchMock.mock.calls[0][1].headers as Headers).get('Content-Type')).toBe('application/json')
    expect(fetchMock.mock.calls[1][0]).toBe('/api/saved-views/7')
    expect(fetchMock.mock.calls[1][1].method).toBe('DELETE')
    expect(fetchMock.mock.calls[1][1].body).toBeUndefined()
    expect(result.id).toBe(7)
    expect(removed).toBeUndefined()
    expectTypeOf<Parameters<typeof flightlogApi.savedViews.create>[0]>()
      .toEqualTypeOf<SavedViewRequest>()
    expectTypeOf<Parameters<typeof flightlogApi.savedViews.create>[0]>()
      .toEqualTypeOf<components['schemas']['SavedViewRequest']>()
    expectTypeOf(result).toEqualTypeOf<SavedViewResponse>()
    expectTypeOf<Parameters<typeof flightlogApi.savedViews.remove>[0]>().toEqualTypeOf<number>()
  })
})

describe('preferences request contracts', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('uses generated preference types and exact routes', async () => {
    expectTypeOf<Parameters<typeof flightlogApi.preferences.update>[0]>()
      .toEqualTypeOf<UserPreferencesRequest>()
    expectTypeOf<Awaited<ReturnType<typeof flightlogApi.preferences.get>>>()
      .toEqualTypeOf<UserPreferencesResponse>()
    expectTypeOf<UserPreferencesResponse['theme']>().toEqualTypeOf<ThemePreference>()
    expectTypeOf<ThemePreference>().toEqualTypeOf<'LIGHT' | 'DARK' | 'SYSTEM'>()

    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response(JSON.stringify({ theme: 'DARK', timezone: 'Europe/Vienna' }), {
        status: 200,
      }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ theme: 'LIGHT', timezone: 'UTC' }), {
        status: 200,
      }))
    vi.stubGlobal('fetch', fetchMock)
    await flightlogApi.preferences.get()
    await flightlogApi.preferences.update({ theme: 'LIGHT', timezone: 'UTC' })
    expect(fetchMock).toHaveBeenCalledTimes(2)
    expect(fetchMock.mock.calls[0][0]).toBe('/api/me/preferences')
    expect(fetchMock.mock.calls[0][1].method ?? 'GET').toBe('GET')
    expect(fetchMock.mock.calls[1][0]).toBe('/api/me/preferences')
    expect(fetchMock.mock.calls[1][1].method).toBe('PUT')
    expect(fetchMock.mock.calls[1][1].body).toBe('{"theme":"LIGHT","timezone":"UTC"}')
    expect((fetchMock.mock.calls[1][1].headers as Headers).get('Content-Type')).toBe('application/json')
  })
})
