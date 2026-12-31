import { afterEach, describe, expect, it } from 'vitest'
import type { SavedViewKind, SavedViewResponse } from '../../api/types'
import {
  activeSavedViewFilters,
  buildSavedViewRequest,
  clearSavedViewsCache,
  deleteCachedSavedView,
  getCachedSavedViews,
  getSelectedSavedViewId,
  savedViewFilterKeys,
  savedViewKindByResource,
  savedViewKindForResource,
  savedViewRouteQuery,
  setCachedSavedViews,
  setSelectedSavedViewId,
  sortSavedViews,
  upsertCachedSavedView,
} from './savedViews'

const allowedByKind: Record<SavedViewKind, string[]> = {
  PILOTS: ['search', 'sort', 'order'],
  MODELS: ['name', 'type', 'status', 'minSizeMm', 'maxSizeMm', 'minWeightGrams', 'maxWeightGrams', 'sort', 'order'],
  AIRFIELDS: ['search', 'sort', 'order'],
  FLIGHTS: ['search', 'pilotId', 'modelId', 'airfieldId', 'batteryId', 'fromDate', 'toDate', 'sort', 'order'],
  BATTERIES: ['name', 'sort', 'order'],
  STATISTICS: ['pilotId', 'modelId', 'airfieldId', 'batteryId', 'fromDate', 'toDate'],
}

function savedView(overrides: Partial<SavedViewResponse> = {}): SavedViewResponse {
  return {
    id: 1,
    kind: 'PILOTS',
    name: 'Alpha view',
    filters: { search: 'Alpha' },
    ...overrides,
  }
}

afterEach(() => {
  clearSavedViewsCache()
})

describe('saved view helpers', () => {
  it('maps every register resource to its exact saved-view kind', () => {
    expect(savedViewKindForResource('pilots')).toBe('PILOTS')
    expect(savedViewKindForResource('models')).toBe('MODELS')
    expect(savedViewKindForResource('airfields')).toBe('AIRFIELDS')
    expect(savedViewKindForResource('flights')).toBe('FLIGHTS')
    expect(savedViewKindForResource('batteries')).toBe('BATTERIES')
    expect(savedViewKindByResource).toEqual({
      pilots: 'PILOTS', models: 'MODELS', airfields: 'AIRFIELDS',
      flights: 'FLIGHTS', batteries: 'BATTERIES',
    })
  })

  it.each(Object.keys(allowedByKind) as SavedViewKind[])(
    'selects only allowed active filter and sort keys for %s',
    (kind) => {
      expect([...savedViewFilterKeys[kind]]).toEqual(allowedByKind[kind])
      const query: Record<string, unknown> = {
        page: '4',
        size: '50',
        view: 'map',
        create: '1',
        copyFrom: '9',
        unrelated: 'ignored',
      }
      for (const key of allowedByKind[kind]) {
        query[key] = `  ${key}-value  `
      }
      query.search = kind === 'PILOTS' || kind === 'AIRFIELDS' || kind === 'FLIGHTS' ? '  Search text  ' : 'excluded'
      if (allowedByKind[kind].includes('search')) query.search = '  Search text  '
      const filters = activeSavedViewFilters(kind, query)
      expect(filters).toEqual(Object.fromEntries(
        allowedByKind[kind].map((key) => [key, key === 'search' ? 'Search text' : `${key}-value`]),
      ))
      expect(filters).not.toHaveProperty('page')
      expect(filters).not.toHaveProperty('size')
      expect(filters).not.toHaveProperty('view')
      expect(filters).not.toHaveProperty('create')
      expect(filters).not.toHaveProperty('copyFrom')
      expect(filters).not.toHaveProperty('unrelated')
    },
  )

  it('drops blank, array, and non-string route values and trims kept values', () => {
    const filters = activeSavedViewFilters('FLIGHTS', {
      search: '   ',
      pilotId: ' 7 ',
      modelId: ['8', '9'],
      airfieldId: null,
      batteryId: '  12  ',
      fromDate: '\t',
      toDate: ' 2026-02-01 ',
      sort: ' takeoffAt ',
      order: '',
      page: '2',
    })
    expect(filters).toEqual({
      pilotId: '7', batteryId: '12', toDate: '2026-02-01', sort: 'takeoffAt',
    })
  })

  it('builds the create request from the active query with a trimmed name', () => {
    expect(buildSavedViewRequest('MODELS', '  Ridge filters  ', {
      name: '  Ridge  ', type: 'PLANE', status: '   ', page: '3', view: 'map', extra: 'x',
    })).toEqual({
      kind: 'MODELS',
      name: 'Ridge filters',
      filters: { name: 'Ridge', type: 'PLANE' },
    })
    expect(buildSavedViewRequest('STATISTICS', '  Statistics view  ', {
      pilotId: ' 5 ', modelId: ' ', sort: 'takeoffAt', order: 'asc', page: '0', view: 'map',
    })).toEqual({
      kind: 'STATISTICS',
      name: 'Statistics view',
      filters: { pilotId: '5' },
    })
  })

  it('applies only the saved allowed filters without page or unrelated keys', () => {
    const filters = savedViewRouteQuery({
      kind: 'STATISTICS',
      filters: {
        pilotId: ' 5 ',
        airfieldId: ' 9 ',
        search: 'not allowed',
        sort: 'not allowed',
        page: '3',
        view: 'map',
        blank: '   ',
      },
    })
    expect(filters).toEqual({ pilotId: '5', airfieldId: '9' })
    expect(savedViewRouteQuery({
      kind: 'PILOTS',
      filters: { search: '  Alpha  ', sort: ' flightCount ', order: ' ASC ', page: '2', view: 'map' },
    })).toEqual({ search: 'Alpha', sort: 'flightCount', order: 'ASC' })
  })

  it('sorts views by case-insensitive name ascending and then ID ascending', () => {
    const views = [
      savedView({ id: 4, name: 'beta' }),
      savedView({ id: 3, name: 'Alpha' }),
      savedView({ id: 2, name: 'tie' }),
      savedView({ id: 1, name: 'TIE' }),
      savedView({ id: 5, name: 'Gamma' }),
    ]
    expect(sortSavedViews(views).map((view) => view.id)).toEqual([3, 4, 5, 1, 2])
    expect(views.map((view) => view.id)).toEqual([4, 3, 2, 1, 5])
  })

  it('caches views and selections by user and kind and updates after mutations', () => {
    const kind: SavedViewKind = 'BATTERIES'
    expect(getCachedSavedViews(1, kind)).toBeUndefined()
    setCachedSavedViews(1, kind, [savedView({ id: 2, kind, name: 'Beta' }),
      savedView({ id: 1, kind, name: 'Alpha' })])
    expect(getCachedSavedViews(1, kind)?.map((view) => view.id)).toEqual([1, 2])
    expect(getCachedSavedViews(2, kind)).toBeUndefined()
    expect(getCachedSavedViews(1, 'PILOTS')).toBeUndefined()

    upsertCachedSavedView(1, kind, savedView({ id: 3, kind, name: 'alpha' }))
    expect(getCachedSavedViews(1, kind)?.map((view) => view.name)).toEqual(['Alpha', 'alpha', 'Beta'])
    deleteCachedSavedView(1, kind, 2)
    expect(getCachedSavedViews(1, kind)?.map((view) => view.id)).toEqual([1, 3])

    expect(getSelectedSavedViewId(1, kind)).toBeUndefined()
    setSelectedSavedViewId(1, kind, 3)
    expect(getSelectedSavedViewId(1, kind)).toBe(3)
    expect(getSelectedSavedViewId(2, kind)).toBeUndefined()
    setSelectedSavedViewId(1, kind, undefined)
    expect(getSelectedSavedViewId(1, kind)).toBeUndefined()

    clearSavedViewsCache()
    expect(getCachedSavedViews(1, kind)).toBeUndefined()
  })
})
