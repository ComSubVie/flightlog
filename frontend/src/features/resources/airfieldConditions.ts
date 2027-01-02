export function conditionValue(value: number | string | null | undefined, unit: string): string {
  return value == null ? '—' : `${value} ${unit}`
}

export function conditionDegrees(value: number | string | null | undefined): string {
  return value == null ? '—' : `${value}°`
}

const WEATHER_CATEGORY_LABELS: Record<string, string> = {
  SUNNY: 'Sunny', CLOUDY: 'Cloudy', VERY_CLOUDY: 'Very cloudy', FOG: 'Fog',
}

export function weatherCategoryText(category: string | null | undefined): string {
  return category ? WEATHER_CATEGORY_LABELS[category] ?? '—' : '—'
}

export function formatConditionTime(
  value: string | null | undefined,
  timezone: string | null | undefined,
): string {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.valueOf())) return value
  const options: Intl.DateTimeFormatOptions = { dateStyle: 'medium', timeStyle: 'short' }
  try {
    return new Intl.DateTimeFormat('en', { ...options, timeZone: timezone || 'UTC' }).format(date)
  } catch {
    return new Intl.DateTimeFormat('en', { ...options, timeZone: 'UTC' }).format(date)
  }
}
