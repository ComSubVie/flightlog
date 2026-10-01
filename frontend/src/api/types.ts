import type { components } from './schema'

export type ApiSchemas = components
export type LoginRequest = components['schemas']['LoginRequest']
export type RegisterRequest = components['schemas']['RegisterRequest']
export type AuthResponse = components['schemas']['AuthResponse']
export type UserResponse = Pick<AuthResponse, 'username' | 'role'> & { id: number }
export type RoleChangeRequest = components['schemas']['RoleChangeRequest']
export type PilotRequest = components['schemas']['PilotRequest']
export type PilotResponse = components['schemas']['PilotResponse']
export type ManagerAssignmentRequest = components['schemas']['ManagerAssignmentRequest']
export type ModelRequest = components['schemas']['ModelRequest']
export type ModelStatusRequest = components['schemas']['ModelStatusRequest']
export type ModelResponse = components['schemas']['ModelResponse']
export type AirfieldRequest = components['schemas']['AirfieldRequest']
export type AirfieldResponse = components['schemas']['AirfieldResponse']
export type FlightRequest = components['schemas']['FlightRequest']
export type FlightResponse = components['schemas']['FlightResponse']
export type BatteryRequest = components['schemas']['BatteryRequest']
export type BatteryResponse = components['schemas']['BatteryResponse']
export type ChargeRequest = components['schemas']['ChargeRequest']
export type ChargeResponse = components['schemas']['ChargeResponse']
export type MaintenanceRequest = components['schemas']['MaintenanceRequest']
export type MaintenanceResponse = components['schemas']['MaintenanceResponse']
export type CommentRequest = components['schemas']['CommentRequest']
export type CommentResponse = components['schemas']['CommentResponse']
export interface AuditResponse {
  id: number
  actorUsername: string
  action: string
  summary: string
  createdAt: string
}
export type ModelStatus = NonNullable<ModelResponse['status']>
export type BatteryStatus = NonNullable<BatteryResponse['status']>
export type UserRole = NonNullable<AuthResponse['role']>

export interface PageResponse<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface FlightFilters {
  pilotId?: number
  modelId?: number
  airfieldId?: number
  batteryId?: number
  fromDate?: string
  toDate?: string
  page?: number
  size?: number
}