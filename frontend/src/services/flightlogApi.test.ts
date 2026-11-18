import { afterEach, describe, expect, expectTypeOf, it, vi } from 'vitest'
import type { operations, paths } from '../api/schema'
import type { FlightFilters } from '../api/types'
import { flightlogApi } from './flightlogApi'

describe('flight list query contract', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('uses the generated operation query type for flight filters', () => {
    expectTypeOf<FlightFilters>().toEqualTypeOf<paths['/api/flights']['get']['parameters']['query']>()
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
