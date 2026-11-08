import { afterEach, describe, expect, expectTypeOf, it, vi } from 'vitest'
import type { paths } from '../api/schema'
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
