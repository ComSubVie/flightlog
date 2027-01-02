import type { components, paths } from './schema'

export type ApiSchemas = components
export type LoginRequest = components['schemas']['LoginRequest']
export type RegisterRequest = components['schemas']['RegisterRequest']
export type AuthResponse = components['schemas']['AuthResponse']
export type UserResponse = components['schemas']['UserResponse']
export type UserUpdateRequest = components['schemas']['UserUpdateRequest']
export type RoleChangeRequest = components['schemas']['RoleChangeRequest']
export type PilotRequest = components['schemas']['PilotRequest']
export type PilotResponse = components['schemas']['PilotResponse']
export type ManagerAssignmentRequest = components['schemas']['ManagerAssignmentRequest']
export type ModelRequest = components['schemas']['ModelRequest']
export type ModelUpdateRequest = components['schemas']['ModelUpdateRequest']
export type ModelPilotRequest = components['schemas']['ModelPilotRequest']
export type ModelPilotResponse = components['schemas']['ModelPilotResponse']
export type ModelStatusRequest = components['schemas']['ModelStatusRequest']
export type ModelResponse = components['schemas']['ModelResponse']
export type AirfieldRequest = components['schemas']['AirfieldRequest']
export type AirfieldResponse = components['schemas']['AirfieldResponse']
export type FlightRequest = components['schemas']['FlightRequest']
export type FlightResponse = components['schemas']['FlightResponse']
export type FlightDayResponse = components['schemas']['FlightDayResponse']
export type BatteryRequest = components['schemas']['BatteryRequest']
export type BatteryUpdateRequest = components['schemas']['BatteryUpdateRequest']
export type BatteryPilotRequest = components['schemas']['BatteryPilotRequest']
export type BatteryPilotResponse = components['schemas']['BatteryPilotResponse']
export type BatteryResponse = components['schemas']['BatteryResponse']
export type ChargeRequest = components['schemas']['ChargeRequest']
export type ChargeResponse = components['schemas']['ChargeResponse']
export type BatteryHealthBatteryResponse = components['schemas']['BatteryHealthBatteryResponse']
export type BatteryHealthResponse = components['schemas']['BatteryHealthResponse']
export type BatteryHealthSummaryResponse = components['schemas']['BatteryHealthSummaryResponse']
export type BatteryHealthStatus = BatteryHealthSummaryResponse['status']
export type BatteryHealthTrend = BatteryHealthSummaryResponse['trend']
export type MaintenanceRequest = components['schemas']['MaintenanceRequest']
export type MaintenanceResponse = components['schemas']['MaintenanceResponse']
export type CommentRequest = components['schemas']['CommentRequest']
export type CommentResponse = components['schemas']['CommentResponse']
export type AuditResponse = components['schemas']['AuditResponse']
export type AttachmentResponse = components['schemas']['AttachmentResponse']
export type AttachmentKind = NonNullable<AttachmentResponse['kind']>
export type ModelStatus = NonNullable<ModelResponse['status']>
export type ModelType = ModelRequest['type']
export type BatteryStatus = NonNullable<BatteryResponse['status']>
export type UserRole = NonNullable<AuthResponse['role']>
export type SearchResultResponse = components['schemas']['SearchResultResponse']
export type SearchResponse = components['schemas']['SearchResponse']
export type UserPreferencesResponse = components['schemas']['UserPreferencesResponse']
export type UserPreferencesRequest = components['schemas']['UserPreferencesRequest']
export type ThemePreference = UserPreferencesResponse['theme']

export type PageResponse<T> = Omit<Required<components['schemas']['PageResponsePilotResponse']>, 'content'> & {
  content: T[]
}

export type FlightFilters = paths['/api/flights']['get']['parameters']['query']
export type FlightListQuery = NonNullable<FlightFilters>
export type FlightListSort = NonNullable<FlightListQuery['sort']>
export type FlightDayListQuery = NonNullable<paths['/api/flight-days']['get']['parameters']['query']>
export type FlightStatisticsResponse = components['schemas']['FlightStatisticsResponse']
export type FlightStatisticsQuery = NonNullable<paths['/api/flight-statistics']['get']['parameters']['query']>
export type WeatherSuggestionResponse = components['schemas']['WeatherSuggestionResponse']
export type AirfieldConditionsResponse = components['schemas']['AirfieldConditionsResponse']
export type AirfieldForecastEntryResponse = components['schemas']['AirfieldForecastEntryResponse']
export type FlightWeatherBackfillPreviewResponse = components['schemas']['FlightWeatherBackfillPreviewResponse']
export type FlightWeatherBackfillResponse = components['schemas']['FlightWeatherBackfillResponse']
export type WeatherSuggestionQuery =
  NonNullable<paths['/api/weather/suggestion']['get']['parameters']['query']>
export type PilotStatisticsResponse = components['schemas']['PilotStatisticsResponse']
export type PilotStatisticsSummaryResponse = components['schemas']['PilotStatisticsSummaryResponse']
export type PilotStatisticsActivityResponse = components['schemas']['PilotStatisticsActivityResponse']
export type PilotStatisticsFootprintResponse = components['schemas']['PilotStatisticsFootprintResponse']
export type ModelStatisticsResponse = components['schemas']['ModelStatisticsResponse']
export type ModelStatisticsSummaryResponse = components['schemas']['ModelStatisticsSummaryResponse']
export type ModelStatisticsPilotFlightsResponse = components['schemas']['ModelStatisticsPilotFlightsResponse']
export type ModelStatisticsActivityResponse = components['schemas']['ModelStatisticsActivityResponse']
export type ModelStatisticsFootprintResponse = components['schemas']['ModelStatisticsFootprintResponse']
export type BatteryListQuery = NonNullable<paths['/api/batteries']['get']['parameters']['query']>
export type BatteryListSort = NonNullable<BatteryListQuery['sort']>
export type AirfieldListQuery = NonNullable<paths['/api/airfields']['get']['parameters']['query']>
export type AirfieldListSort = NonNullable<AirfieldListQuery['sort']>
export type PilotListQuery = NonNullable<paths['/api/pilots']['get']['parameters']['query']>
export type PilotListSort = NonNullable<PilotListQuery['sort']>
export type ModelListQuery = NonNullable<paths['/api/models']['get']['parameters']['query']>
export type ModelListSort = NonNullable<ModelListQuery['sort']>
export type ListSortOrder = NonNullable<PilotListQuery['order']>
export type FlightTransferExportQuery =
  paths['/api/flight-transfers/export']['get']['parameters']['query']
export type FlightTransferReferenceQuery =
  paths['/api/flight-transfers/references']['get']['parameters']['query']
export type BatteryTransferExportQuery =
  paths['/api/battery-transfers/export']['get']['parameters']['query']
export type BatteryImportQuery =
  paths['/api/battery-transfers/preview']['post']['parameters']['query']
export type BatteryImportCommitQuery =
  paths['/api/battery-transfers/import']['post']['parameters']['query']
export type FlightReferenceResponse = components['schemas']['FlightReferenceResponse']
export type FlightReferenceKind = FlightTransferReferenceQuery['kind']
export type SavedViewResponse = components['schemas']['SavedViewResponse']
export type SavedViewRequest = components['schemas']['SavedViewRequest']
export type SavedViewKind = SavedViewResponse['kind']
export type SavedViewListQuery = NonNullable<paths['/api/saved-views']['get']['parameters']['query']>