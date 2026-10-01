export type ResourceKind = 'pilots' | 'models' | 'airfields' | 'flights' | 'batteries'

export const resourceLabels: Record<ResourceKind, { singular: string; plural: string; eyebrow: string }> = {
  pilots: { singular: 'pilot', plural: 'Pilots', eyebrow: 'PEOPLE / PROFILES' },
  models: { singular: 'model', plural: 'Models', eyebrow: 'AIRCRAFT / REGISTER' },
  airfields: { singular: 'airfield', plural: 'Airfields', eyebrow: 'LOCATIONS / SHARED DATA' },
  flights: { singular: 'flight', plural: 'Flights', eyebrow: 'OPERATIONS / FLIGHT LOG' },
  batteries: { singular: 'battery', plural: 'Batteries', eyebrow: 'POWER / INVENTORY' },
}

export const detailRouteNames: Record<ResourceKind, string> = {
  pilots: 'pilot-detail', models: 'model-detail', airfields: 'airfield-detail',
  flights: 'flight-detail', batteries: 'battery-detail',
}