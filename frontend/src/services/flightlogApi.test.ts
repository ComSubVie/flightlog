import { afterEach, describe, expect, expectTypeOf, it, vi } from 'vitest'
import type { operations, paths } from '../api/schema'
import type { FlightFilters, FlightTransferExportQuery } from '../api/types'
import { flightlogApi } from './flightlogApi'

describe('flight list query contract', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('uses the generated operation query type for flight filters', () => {
    expectTypeOf<FlightFilters>().toEqualTypeOf<paths['/api/flights']['get']['parameters']['query']>()
    expectTypeOf<FlightTransferExportQuery>()
      .toEqualTypeOf<operations['export']['parameters']['query']>()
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
})

describe('JSON merge multipart request contract', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('uses the generated query and multipart parameter types', () => {
    expectTypeOf<NonNullable<operations['preview']['parameters']['query']>>()
      .toEqualTypeOf<{ mode?: string }>()
    expectTypeOf<operations['importLegacy']['parameters']['query']>()
      .toEqualTypeOf<{ mode?: string; previewToken: string; confirmReplace?: boolean }>()
    expectTypeOf<NonNullable<operations['preview']['requestBody']>['content']['multipart/form-data']>()
      .toEqualTypeOf<{ file: string }>()
  })

  describe('flight-history import multipart request contract', () => {
    afterEach(() => vi.unstubAllGlobals())

    it('uses generated format, merge-mode, token, and multipart file declarations', () => {
      expectTypeOf<operations['previewFlightImport']['parameters']['query']>()
        .toEqualTypeOf<{ format: 'csv' | 'xlsx'; mode?: 'merge' }>()
      expectTypeOf<operations['importFlights']['parameters']['query']>()
        .toEqualTypeOf<{ format: 'csv' | 'xlsx'; mode?: 'merge'; previewToken: string }>()
      expectTypeOf<NonNullable<operations['previewFlightImport']['requestBody']>['content']['multipart/form-data']>()
        .toEqualTypeOf<{ file: string }>()
    })

    it('sends format and preview token as query parameters with only the file in multipart data', async () => {
      const fetchMock = vi.fn()
        .mockResolvedValueOnce(new Response('{"previewToken":"token","flights":{"create":0,"update":0,"noOp":1}}', {
          status: 200,
        }))
        .mockResolvedValueOnce(new Response('{"flights":{"create":0,"update":0,"noOp":1}}', { status: 200 }))
      vi.stubGlobal('fetch', fetchMock)
      const file = new File(['synthetic'], 'flight-history.csv', { type: 'text/csv' })

      await flightlogApi.flightTransfers.previewImport(file, 'csv')
      await flightlogApi.flightTransfers.import(file, 'xlsx', 'opaque-preview-token')

      const previewUrl = new URL(fetchMock.mock.calls[0][0] as string, 'http://localhost')
      const previewBody = fetchMock.mock.calls[0][1]?.body as FormData
      expect(previewUrl.pathname).toBe('/api/flight-transfers/preview')
      expect(Object.fromEntries(previewUrl.searchParams)).toEqual({ format: 'csv', mode: 'merge' })
      expect([...previewBody.keys()]).toEqual(['file'])
      expect(previewBody.get('file')).toBe(file)

      const importUrl = new URL(fetchMock.mock.calls[1][0] as string, 'http://localhost')
      expect(importUrl.pathname).toBe('/api/flight-transfers/import')
      expect(Object.fromEntries(importUrl.searchParams)).toEqual({
        format: 'xlsx', mode: 'merge', previewToken: 'opaque-preview-token',
      })
    })
  })

  it('sends mode and previewToken as generated query parameters and only file in multipart data', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response('{}', { status: 200 }))
      .mockResolvedValueOnce(new Response('{}', { status: 200 }))
      .mockResolvedValueOnce(new Response('{}', { status: 200 }))
      .mockResolvedValueOnce(new Response('{}', { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)
    const file = new File(['{"users":[]}'], 'legacy.json', { type: 'application/json' })
    const backup = new File(['{"formatVersion":1,"users":[]}'], 'backup.json', { type: 'application/json' })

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
