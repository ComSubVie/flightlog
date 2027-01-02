import { http } from '../api/client'
import type { components } from '../api/schema'
import type { operations } from '../api/schema'
import type {
  AirfieldConditionsResponse,
  AirfieldListSort,
  AirfieldRequest,
  AirfieldResponse,
  AttachmentKind,
  AttachmentResponse,
  AuditResponse,
  AuthResponse,
  BatteryHealthResponse,
  BatteryListQuery,
  BatteryListSort,
  BatteryPilotRequest,
  BatteryRequest,
  BatteryResponse,
  BatteryTransferExportQuery,
  BatteryUpdateRequest,
  ChargeRequest,
  ChargeResponse,
  CommentRequest,
  CommentResponse,
  FlightFilters,
  FlightDayListQuery,
  FlightDayResponse,
  FlightListSort,
  FlightReferenceKind,
  FlightReferenceResponse,
  FlightRequest,
  FlightResponse,
  FlightStatisticsQuery,
  FlightStatisticsResponse,
  FlightTransferExportQuery,
  FlightTransferReferenceQuery,
  FlightWeatherBackfillPreviewResponse,
  FlightWeatherBackfillResponse,
  LoginRequest,
  MaintenanceRequest,
  MaintenanceResponse,
  ManagerAssignmentRequest,
  ModelListQuery,
  ModelPilotRequest,
  ModelListSort,
  ModelRequest,
  ModelResponse,
  ModelStatisticsResponse,
  ModelStatusRequest,
  ModelUpdateRequest,
  PageResponse,
  ListSortOrder,
  PilotListSort,
  PilotRequest,
  PilotResponse,
  PilotStatisticsResponse,
  RegisterRequest,
  RoleChangeRequest,
  SavedViewKind,
  SavedViewRequest,
  SavedViewResponse,
  SearchResponse,
  UserPreferencesRequest,
  UserPreferencesResponse,
  UserResponse,
  UserUpdateRequest,
  WeatherSuggestionQuery,
  WeatherSuggestionResponse,
} from '../api/types'

type BackupPreviewMode = NonNullable<
  NonNullable<operations['preview']['parameters']['query']>['mode']
>
type BackupImportMode = NonNullable<operations['importBackup']['parameters']['query']['mode']>
type AirfieldShareRequest = components['schemas']['AirfieldShareRequest']
type FlightImportPreviewQuery = operations['previewFlightImport']['parameters']['query']
type FlightImportQuery = operations['importFlights']['parameters']['query']
type FlightImportQueryValues = Omit<FlightImportQuery, 'mode' | 'previewToken'>
  & Required<Pick<FlightImportQuery, 'mode'>>
  & Partial<Pick<FlightImportQuery, 'previewToken'>>
type BatteryImportFormat = operations['previewBatteryImport']['parameters']['query']['format']
type CommentEntityType = operations['comments']['parameters']['path']['entityType']
type AddCommentEntityType = operations['addComment']['parameters']['path']['entityType']
type AuditEntityType = operations['audit']['parameters']['path']['entityType']
type AttachmentEntityType = operations['listAttachments']['parameters']['path']['entityType']

export type BackupDocument = components['schemas']['BackupDocument']
export type AirfieldShareResponse = components['schemas']['AirfieldShareResponse']
export type BackupMergePreviewResponse = components['schemas']['BackupMergePreviewResponse']
export type BackupMergeImportResponse = components['schemas']['BackupMergeImportResponse']
export type FlightImportPreviewResponse = components['schemas']['FlightImportPreviewResponse']
export type FlightImportResponse = components['schemas']['FlightImportResponse']
export type BatteryImportPreviewResponse = components['schemas']['BatteryImportPreviewResponse']
export type BatteryImportResponse = components['schemas']['BatteryImportResponse']
export const BACKUP_FORMAT_VERSION: BackupDocument['formatVersion'] = 1

const BATTERY_TRANSFER_MEDIA_TYPES: Record<BatteryTransferExportQuery['format'], string> = {
  json: 'application/json',
  sqlite: 'application/vnd.sqlite3',
  csv: 'text/csv; charset=UTF-8',
  xlsx: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
}

const pageQuery = (page = 0, size = 20) => http.queryString({ page, size })

const MODEL_LIST_FILTER_KEYS = [
  'name', 'type', 'status', 'minSizeMm', 'maxSizeMm', 'minWeightGrams', 'maxWeightGrams', 'sort', 'order',
] as const
type ModelListFilterKey = (typeof MODEL_LIST_FILTER_KEYS)[number]
type ListSortFilterValues = {
  sort?: PilotListSort | ModelListSort | FlightListSort | BatteryListSort | AirfieldListSort | string | undefined
  order?: ListSortOrder | string | undefined
  search?: string | undefined
}
type ModelListFilterValues = {
  [K in ModelListFilterKey]?: ModelListQuery[K] | string | undefined
}

function listSortFilters(filters: ListSortFilterValues = {}): Record<string, string | undefined> {
  const encoded: Record<string, string | undefined> = {}
  for (const key of ['sort', 'order'] as const) {
    const value = filters[key]
    const trimmed = typeof value === 'string' ? value.trim() : value
    if (trimmed === undefined || trimmed === '') continue
    encoded[key] = trimmed
  }
  return encoded
}

function registerListFilters(filters: ListSortFilterValues = {}): Record<string, string | undefined> {
  const encoded: Record<string, string | undefined> = {}
  const search = typeof filters.search === 'string' ? filters.search.trim() : undefined
  if (search) encoded.search = search
  return { ...encoded, ...listSortFilters(filters) }
}

function modelListFilters(filters: ModelListFilterValues = {}): Record<string, string | number | undefined> {
  const encoded: Record<string, string | number | undefined> = {}
  for (const key of MODEL_LIST_FILTER_KEYS) {
    const value = filters[key] as string | number | undefined
    const trimmed = typeof value === 'string' ? value.trim() : value
    if (trimmed === undefined || trimmed === '') continue
    encoded[key] = trimmed
  }
  return encoded
}

const STATISTICS_FILTER_KEYS = [
  'pilotId', 'modelId', 'airfieldId', 'batteryId', 'fromDate', 'toDate',
] as const

function statisticsQuery(filters: FlightStatisticsQuery): Record<string, string | number | undefined> {
  const encoded: Record<string, string | number | undefined> = {}
  for (const key of STATISTICS_FILTER_KEYS) {
    const value = filters[key] as string | number | undefined
    const trimmed = typeof value === 'string' ? value.trim() : value
    if (trimmed === undefined || trimmed === '') continue
    encoded[key] = trimmed
  }
  return encoded
}

const FLIGHT_DAY_FILTER_KEYS = [
  'pilotId', 'modelId', 'airfieldId', 'batteryId', 'fromDate', 'toDate',
] as const

function flightDayQuery(filters: FlightDayListQuery = {}): Record<string, string | number | undefined> {
  const encoded: Record<string, string | number | undefined> = {
    page: filters.page ?? 0,
    size: filters.size ?? 20,
  }
  for (const key of FLIGHT_DAY_FILTER_KEYS) {
    const value = filters[key] as string | number | undefined
    const trimmed = typeof value === 'string' ? value.trim() : value
    if (trimmed === undefined || trimmed === '') continue
    encoded[key] = trimmed
  }
  return encoded
}

function flightImportQuery(values: FlightImportQueryValues): string {
  const query = new URLSearchParams({ format: values.format, mode: values.mode })
  if (values.previewToken) query.set('previewToken', values.previewToken)
  values.pilotKeys?.forEach((key) => query.append('pilotKeys', key))
  if (values.fromDate) query.set('fromDate', values.fromDate)
  if (values.toDate) query.set('toDate', values.toDate)
  if (values.confirmReplace) query.set('confirmReplace', 'true')
  return `?${query.toString()}`
}

function batteryImportQuery(format: BatteryImportFormat, defaultPilotIds: number[],
  previewToken?: string): string {
  const query = new URLSearchParams({ format })
  defaultPilotIds.forEach((id) => query.append('defaultPilotIds', String(id)))
  if (previewToken) query.set('previewToken', previewToken)
  return `?${query.toString()}`
}

function batteryImportBody(file: File, assignments: Record<string, number[]> = {}): FormData {
  const body = new FormData()
  body.append('file', file)
  if (Object.keys(assignments).length > 0) body.append('assignments', JSON.stringify(assignments))
  return body
}

export const flightlogApi = {
  login: (data: LoginRequest) => http.post<AuthResponse>('/api/auth/login', data),
  register: (data: RegisterRequest) => http.post<AuthResponse>('/api/auth/register', data),

  preferences: {
    get: () => http.get<UserPreferencesResponse>('/api/me/preferences'),
    update: (data: UserPreferencesRequest) => http.put<UserPreferencesResponse>('/api/me/preferences', data),
  },

  search: {
    query: (q: string) => http.get<SearchResponse>(`/api/search${http.queryString({ q })}`),
  },

  savedViews: {
    list: (kind?: SavedViewKind | string, page = 0, size = 20) => {
      const trimmedKind = typeof kind === 'string' ? kind.trim() : undefined
      return http.get<PageResponse<SavedViewResponse>>(
        `/api/saved-views${http.queryString({ kind: trimmedKind || undefined, page, size })}`,
      )
    },
    create: (data: SavedViewRequest) => http.post<SavedViewResponse>('/api/saved-views', data),
    remove: (id: number) => http.delete<void>(`/api/saved-views/${id}`),
  },

  pilots: {
    list: (page = 0, size = 20, filters: ListSortFilterValues = {}) =>
      http.get<PageResponse<PilotResponse>>(
        `/api/pilots${http.queryString({ page, size, ...registerListFilters(filters) })}`,
      ),
    get: (id: number) => http.get<PilotResponse>(`/api/pilots/${id}`),
    statistics: (id: number) => http.get<PilotStatisticsResponse>(`/api/pilots/${id}/statistics`),
    create: (data: PilotRequest) => http.post<PilotResponse>('/api/pilots', data),
    update: (id: number, data: PilotRequest) => http.put<PilotResponse>(`/api/pilots/${id}`, data),
    addManager: (id: number, data: ManagerAssignmentRequest) =>
      http.post<PilotResponse>(`/api/pilots/${id}/managers`, data),
    removeManager: (id: number, userId: number) =>
      http.delete<PilotResponse>(`/api/pilots/${id}/managers/${userId}`),
    uploadImage: (id: number, file: File) => {
      const body = new FormData()
      body.append('file', file)
      return http.upload<PilotResponse>(`/api/pilots/${id}/image`, body)
    },
    removeImage: (id: number) => http.delete<PilotResponse>(`/api/pilots/${id}/image`),
    image: (imageUrl: string) => http.blob(imageUrl),
  },

  models: {
    list: (page = 0, size = 20, pilotId?: number, filters: ModelListFilterValues = {}) =>
      http.get<PageResponse<ModelResponse>>(
        `/api/models${http.queryString({ page, size, pilotId, ...modelListFilters(filters) })}`,
      ),
    get: (id: number) => http.get<ModelResponse>(`/api/models/${id}`),
    statistics: (id: number) => http.get<ModelStatisticsResponse>(`/api/models/${id}/statistics`),
    create: (data: ModelRequest) => http.post<ModelResponse>('/api/models', data),
    update: (id: number, data: ModelUpdateRequest) => http.put<ModelResponse>(`/api/models/${id}`, data),
    addPilot: (id: number, data: ModelPilotRequest) =>
      http.post<ModelResponse>(`/api/models/${id}/pilots`, data),
    removePilot: (id: number, pilotId: number) => http.delete<void>(`/api/models/${id}/pilots/${pilotId}`),
    setStatus: (id: number, data: ModelStatusRequest) => http.patch<ModelResponse>(`/api/models/${id}/status`, data),
    uploadImage: (id: number, file: File) => {
      const body = new FormData()
      body.append('file', file)
      return http.upload<ModelResponse>(`/api/models/${id}/image`, body)
    },
    removeImage: (id: number) => http.delete<ModelResponse>(`/api/models/${id}/image`),
    image: (imageUrl: string) => http.blob(imageUrl),
    maintenance: (modelId: number, page = 0) => http.get<PageResponse<MaintenanceResponse>>(
      `/api/models/${modelId}/maintenance${pageQuery(page)}`),
    addMaintenance: (modelId: number, data: MaintenanceRequest) =>
      http.post<MaintenanceResponse>(`/api/models/${modelId}/maintenance`, data),
    correctMaintenance: (id: number, data: MaintenanceRequest) =>
      http.put<MaintenanceResponse>(`/api/maintenance/${id}`, data),
  },

  airfields: {
    list: (page = 0, size = 20, pilotId?: number, filters: ListSortFilterValues = {}) =>
      http.get<PageResponse<AirfieldResponse>>(
        `/api/airfields${http.queryString({ page, size, pilotId, ...registerListFilters(filters) })}`),
    get: (id: number) => http.get<AirfieldResponse>(`/api/airfields/${id}`),
    create: (data: AirfieldRequest) => http.post<AirfieldResponse>('/api/airfields', data),
    update: (id: number, data: AirfieldRequest) => http.put<AirfieldResponse>(`/api/airfields/${id}`, data),
    shares: (id: number, page = 0, size = 20) =>
      http.get<PageResponse<AirfieldShareResponse>>(`/api/airfields/${id}/shares${pageQuery(page, size)}`),
    addShare: (id: number, pilotId: number) => {
      const body: AirfieldShareRequest = { pilotId }
      return http.post<AirfieldShareResponse>(`/api/airfields/${id}/shares`, body)
    },
    removeShare: (id: number, pilotId: number) =>
      http.delete<void>(`/api/airfields/${id}/shares/${pilotId}`),
  },

  flights: {
    list: (filters: FlightFilters = {}) => {
      const { sort, order, search: rawSearch, ...rest } = filters ?? {}
      const search = typeof rawSearch === 'string' ? rawSearch.trim() : undefined
      const query = {
        ...rest,
        page: rest.page ?? 0,
        size: rest.size ?? 20,
        search: search || undefined,
        ...listSortFilters({ sort, order }),
      }
      return http.get<PageResponse<FlightResponse>>(`/api/flights${http.queryString(query)}`)
    },
    get: (id: number) => http.get<FlightResponse>(`/api/flights/${id}`),
    create: (data: FlightRequest) => http.post<FlightResponse>('/api/flights', data),
    correct: (id: number, data: FlightRequest) => http.put<FlightResponse>(`/api/flights/${id}`, data),
    delete: (id: number) => http.delete<void>(`/api/flights/${id}`),
  },

  flightDays: {
    list: (filters: FlightDayListQuery = {}) =>
      http.get<PageResponse<FlightDayResponse>>(`/api/flight-days${http.queryString(flightDayQuery(filters))}`),
  },

  statistics: {
    get: (filters: FlightStatisticsQuery = {}) =>
      http.get<FlightStatisticsResponse>(
        `/api/flight-statistics${http.queryString(statisticsQuery(filters))}`),
  },

  weather: {
    suggestion: ({ airfieldId, takeoffAt }: WeatherSuggestionQuery) =>
      http.get<WeatherSuggestionResponse>(
        `/api/weather/suggestion${http.queryString({ airfieldId, takeoffAt })}`),
    airfieldConditions: ({ airfieldId }: { airfieldId: number }) =>
      http.get<AirfieldConditionsResponse>(
        `/api/weather/airfield-conditions${http.queryString({ airfieldId })}`),
    backfillPreview: () =>
      http.get<FlightWeatherBackfillPreviewResponse>('/api/flights/weather-backfill/preview'),
    backfill: () =>
      http.post<FlightWeatherBackfillResponse>('/api/flights/weather-backfill'),
  },

  flightTransfers: {
    export: (query: FlightTransferExportQuery) => {
      const accept = query.format === 'csv'
        ? 'text/csv; charset=UTF-8'
        : 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
      return http.download(
        `/api/flight-transfers/export${http.queryString(query)}`,
        accept,
      )
    },
    references: (query: FlightTransferReferenceQuery) =>
      http.get<PageResponse<FlightReferenceResponse>>(
        `/api/flight-transfers/references${http.queryString(query)}`,
      ),
    previewImport: (
      file: File,
      format: FlightImportPreviewQuery['format'],
      options: Omit<FlightImportPreviewQuery, 'format'> = {},
    ) => {
      const body = new FormData()
      body.append('file', file)
      return http.postMultipart<FlightImportPreviewResponse>(
        `/api/flight-transfers/preview${flightImportQuery({
          format, mode: options.mode ?? 'merge', pilotKeys: options.pilotKeys,
          fromDate: options.fromDate, toDate: options.toDate,
        })}`, body)
    },
    import: (
      file: File,
      format: FlightImportQuery['format'],
      previewToken: FlightImportQuery['previewToken'],
      options: Omit<FlightImportQuery, 'format' | 'previewToken'> = {},
    ) => {
      const body = new FormData()
      body.append('file', file)
      return http.postMultipart<FlightImportResponse>(
        `/api/flight-transfers/import${flightImportQuery({
          format, mode: options.mode ?? 'merge', previewToken, pilotKeys: options.pilotKeys,
          fromDate: options.fromDate, toDate: options.toDate,
          confirmReplace: options.confirmReplace,
        })}`, body)
    },
    referenceKinds: ['pilot', 'model', 'airfield', 'battery'] as const satisfies readonly FlightReferenceKind[],
  },

  batteryTransfers: {
    export: (query: BatteryTransferExportQuery) => {
      const values = query.format === 'csv'
        ? { format: query.format, bom: query.bom ?? false }
        : { format: query.format }
      return http.download(
        `/api/battery-transfers/export${http.queryString(values)}`,
        BATTERY_TRANSFER_MEDIA_TYPES[query.format],
      )
    },
    previewImport: (file: File, format: BatteryImportFormat, defaultPilotIds: number[],
      assignments: Record<string, number[]> = {}) => http.postMultipart<BatteryImportPreviewResponse>(
        `/api/battery-transfers/preview${batteryImportQuery(format, defaultPilotIds)}`,
        batteryImportBody(file, assignments),
      ),
    import: (file: File, format: BatteryImportFormat, previewToken: string, defaultPilotIds: number[],
      assignments: Record<string, number[]> = {}) => http.postMultipart<BatteryImportResponse>(
        `/api/battery-transfers/import${batteryImportQuery(format, defaultPilotIds, previewToken)}`,
        batteryImportBody(file, assignments),
      ),
  },

  batteries: {
    list: (page = 0, size = 20, name?: BatteryListQuery['name'], filters: ListSortFilterValues = {}) => {
      const trimmedName = name?.trim()
      return http.get<PageResponse<BatteryResponse>>(
        `/api/batteries${http.queryString({
          page, size, name: trimmedName || undefined, ...listSortFilters(filters),
        })}`,
      )
    },
    get: (id: number) => http.get<BatteryResponse>(`/api/batteries/${id}`),
    create: (data: BatteryRequest) => http.post<BatteryResponse>('/api/batteries', data),
    update: (id: number, data: BatteryUpdateRequest) => http.put<BatteryResponse>(`/api/batteries/${id}`, data),
    addPilot: (id: number, data: BatteryPilotRequest) =>
      http.post<BatteryResponse>(`/api/batteries/${id}/pilots`, data),
    removePilot: (id: number, pilotId: number) =>
      http.delete<void>(`/api/batteries/${id}/pilots/${pilotId}`),
    charges: (id: number, page = 0) => http.get<PageResponse<ChargeResponse>>(
      `/api/batteries/${id}/charges${pageQuery(page)}`),
    charge: (id: number, data: ChargeRequest) => http.post<ChargeResponse>(`/api/batteries/${id}/charges`, data),
    retire: (id: number) => http.post<void>(`/api/batteries/${id}/retire`),
    health: () => http.get<BatteryHealthResponse>('/api/battery-health'),
  },

  users: {
    list: (page = 0) => http.get<PageResponse<UserResponse>>(`/api/users${pageQuery(page)}`),
    changeRole: (id: number, data: RoleChangeRequest) => http.patch<UserResponse>(`/api/users/${id}/role`, data),
    update: (id: number, data: UserUpdateRequest) => http.put<UserResponse>(`/api/users/${id}`, data),
    delete: (id: number) => http.delete<void>(`/api/users/${id}`),
  },

  dataTransfer: {
    backup: () => http.download('/api/data-transfers/backup'),
    previewMerge: (file: File, mode: BackupPreviewMode = 'merge') => {
      const body = new FormData()
      body.append('file', file)
      const query = http.queryString({ mode })
      return http.postMultipart<BackupMergePreviewResponse>(
        `/api/data-transfers/backup/preview${query}`, body)
    },
    importMerge: (file: File, mode: BackupImportMode, previewToken: string, confirmReplace = false) => {
      const body = new FormData()
      body.append('file', file)
      const query = http.queryString({
        mode, previewToken, confirmReplace: confirmReplace ? 'true' : undefined,
      })
      return http.postMultipart<BackupMergeImportResponse>(
        `/api/data-transfers/backup/import${query}`, body)
    },
  },

  comments: {
    list: (type: CommentEntityType, id: number, page = 0) => http.get<PageResponse<CommentResponse>>(
      `/api/${type}/${id}/comments${pageQuery(page)}`),
    add: (type: AddCommentEntityType, id: number, data: CommentRequest) =>
      http.post<CommentResponse>(`/api/${type}/${id}/comments`, data),
  },
  attachments: {
    list: (entityType: AttachmentEntityType, entityId: number, page = 0, size = 20) =>
      http.get<PageResponse<AttachmentResponse>>(
        `/api/${entityType}/${entityId}/attachments${pageQuery(page, size)}`,
      ),
    upload: (entityType: AttachmentEntityType, entityId: number, kind: AttachmentKind, file: File) => {
      const body = new FormData()
      body.append('file', file)
      return http.postMultipart<AttachmentResponse>(
        `/api/${entityType}/${entityId}/attachments${http.queryString({ kind })}`,
        body,
      )
    },
    remove: (entityType: AttachmentEntityType, entityId: number, attachmentId: number) =>
      http.delete<void>(`/api/${entityType}/${entityId}/attachments/${attachmentId}`),
    content: (contentUrl: string) => http.blob(contentUrl),
  },
  audit: {
    list: (type: AuditEntityType, id: number, page = 0) => http.get<PageResponse<AuditResponse>>(
      `/api/${type}/${id}/audit${pageQuery(page)}`),
  },
}