import type { SavedViewKind, SavedViewRequest, SavedViewResponse } from '../../api/types'

export type SavedViewResourceKind = 'pilots' | 'models' | 'airfields' | 'flights' | 'batteries'

export const savedViewKindByResource: Record<SavedViewResourceKind, SavedViewKind> = {
  pilots: 'PILOTS',
  models: 'MODELS',
  airfields: 'AIRFIELDS',
  flights: 'FLIGHTS',
  batteries: 'BATTERIES',
}

export const savedViewFilterKeys: Record<SavedViewKind, readonly string[]> = {
  PILOTS: ['search', 'sort', 'order'],
  MODELS: ['name', 'type', 'status', 'minSizeMm', 'maxSizeMm', 'minWeightGrams', 'maxWeightGrams', 'sort', 'order'],
  AIRFIELDS: ['search', 'sort', 'order'],
  FLIGHTS: ['search', 'pilotId', 'modelId', 'airfieldId', 'batteryId', 'fromDate', 'toDate', 'sort', 'order'],
  BATTERIES: ['name', 'sort', 'order'],
  STATISTICS: ['pilotId', 'modelId', 'airfieldId', 'batteryId', 'fromDate', 'toDate'],
}

export function savedViewKindForResource(resource: SavedViewResourceKind): SavedViewKind {
  return savedViewKindByResource[resource]
}

export function activeSavedViewFilters(
  kind: SavedViewKind,
  query: Record<string, unknown>,
): Record<string, string> {
  const filters: Record<string, string> = {}
  for (const key of savedViewFilterKeys[kind]) {
    const raw = query[key]
    if (typeof raw !== 'string') continue
    const trimmed = raw.trim()
    if (trimmed === '') continue
    filters[key] = trimmed
  }
  return filters
}

export function buildSavedViewRequest(
  kind: SavedViewKind,
  name: string,
  query: Record<string, unknown>,
): SavedViewRequest {
  return { kind, name: name.trim(), filters: activeSavedViewFilters(kind, query) }
}

export function savedViewRouteQuery(
  view: Pick<SavedViewResponse, 'kind' | 'filters'>,
): Record<string, string> {
  const query: Record<string, string> = {}
  for (const key of savedViewFilterKeys[view.kind]) {
    const raw = view.filters[key]
    if (typeof raw !== 'string') continue
    const trimmed = raw.trim()
    if (trimmed === '') continue
    query[key] = trimmed
  }
  return query
}

export function sortSavedViews(views: SavedViewResponse[]): SavedViewResponse[] {
  return [...views].sort((left, right) => {
    const leftName = left.name.toLowerCase()
    const rightName = right.name.toLowerCase()
    if (leftName < rightName) return -1
    if (leftName > rightName) return 1
    return left.id - right.id
  })
}

const savedViewsCache = new Map<string, SavedViewResponse[]>()
const savedViewSelections = new Map<string, number>()

function cacheKey(userId: number, kind: SavedViewKind): string {
  return `${userId}:${kind}`
}

export function getCachedSavedViews(userId: number, kind: SavedViewKind): SavedViewResponse[] | undefined {
  const views = savedViewsCache.get(cacheKey(userId, kind))
  return views ? sortSavedViews(views) : undefined
}

export function setCachedSavedViews(userId: number, kind: SavedViewKind, views: SavedViewResponse[]): void {
  savedViewsCache.set(cacheKey(userId, kind), sortSavedViews(views))
}

export function upsertCachedSavedView(userId: number, kind: SavedViewKind, view: SavedViewResponse): void {
  const key = cacheKey(userId, kind)
  const views = savedViewsCache.get(key)
  if (!views) return
  savedViewsCache.set(key, sortSavedViews([...views.filter((item) => item.id !== view.id), view]))
}

export function deleteCachedSavedView(userId: number, kind: SavedViewKind, id: number): void {
  const key = cacheKey(userId, kind)
  const views = savedViewsCache.get(key)
  if (!views) return
  savedViewsCache.set(key, views.filter((item) => item.id !== id))
}

export function getSelectedSavedViewId(userId: number, kind: SavedViewKind): number | undefined {
  return savedViewSelections.get(cacheKey(userId, kind))
}

export function setSelectedSavedViewId(userId: number, kind: SavedViewKind, id: number | undefined): void {
  const key = cacheKey(userId, kind)
  if (id === undefined) savedViewSelections.delete(key)
  else savedViewSelections.set(key, id)
}

export function clearSavedViewsCache(): void {
  savedViewsCache.clear()
  savedViewSelections.clear()
}
