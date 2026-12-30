import type { FlightDayResponse } from '../../api/types'
import { formatDuration, formatFlightCountPhrase } from '../statistics/flightStatistics'

export type CalendarMonth = { year: number; month: number }

export type CalendarDaySummary = { flightCount: number; totalDurationSeconds: number }

export type CalendarDayGroup = Pick<
  FlightDayResponse,
  'date' | 'airfieldId' | 'airfieldName' | 'flightCount' | 'totalDurationSeconds'
>

export type CalendarGridCell =
  | { kind: 'blank'; key: string }
  | {
    kind: 'day'
    key: string
    day: number
    date: string
    summary: CalendarDaySummary | null
    hasFlights: boolean
    flightCountLabel: string
    duration: string
    accessibleName: string
    linkQuery: { fromDate: string; toDate: string }
  }

export type FlyingDayRow = {
  key: string
  date: string
  airfieldLabel: string
  flightCount: number
  flightCountLabel: string
  duration: string
  hidden: boolean
  label: string
  to: { name: 'flights'; query: Record<string, string> }
}

export const WEEKDAY_HEADINGS = [
  'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday',
] as const

const MONTH_NAMES = [
  'January', 'February', 'March', 'April', 'May', 'June',
  'July', 'August', 'September', 'October', 'November', 'December',
] as const

const MONTH_PATTERN = /^(\d{4})-(\d{2})$/

function pad2(value: number): string {
  return String(value).padStart(2, '0')
}

function pad4(value: number): string {
  return String(value).padStart(4, '0')
}

export function isLeapYear(year: number): boolean {
  return year % 4 === 0 && (year % 100 !== 0 || year % 400 === 0)
}

export function daysInMonth(year: number, month: number): number {
  if (month === 2) return isLeapYear(year) ? 29 : 28
  if ([4, 6, 9, 11].includes(month)) return 30
  return 31
}

export function parseMonth(value: unknown): CalendarMonth | null {
  if (typeof value !== 'string') return null
  const match = MONTH_PATTERN.exec(value)
  if (!match) return null
  const year = Number(match[1])
  const month = Number(match[2])
  if (year < 1 || month < 1 || month > 12) return null
  return { year, month }
}

export function formatMonthKey(month: CalendarMonth): string {
  return `${pad4(month.year)}-${pad2(month.month)}`
}

export function monthLabel(month: CalendarMonth): string {
  return `${MONTH_NAMES[month.month - 1]} ${pad4(month.year)}`
}

export function currentUtcMonth(now: Date = new Date()): CalendarMonth {
  return { year: now.getUTCFullYear(), month: now.getUTCMonth() + 1 }
}

export function sameMonth(left: CalendarMonth, right: CalendarMonth): boolean {
  return left.year === right.year && left.month === right.month
}

export function shiftMonth(month: CalendarMonth, delta: number): CalendarMonth {
  const index = month.year * 12 + (month.month - 1) + delta
  const year = Math.floor(index / 12)
  const monthIndex = index - year * 12
  return { year, month: monthIndex + 1 }
}

export function monthBounds(month: CalendarMonth): { fromDate: string; toDate: string } {
  const prefix = formatMonthKey(month)
  return {
    fromDate: `${prefix}-01`,
    toDate: `${prefix}-${pad2(daysInMonth(month.year, month.month))}`,
  }
}

function utcDayOfWeek(year: number, month: number, day: number): number {
  const date = new Date(0)
  date.setUTCHours(0, 0, 0, 0)
  date.setUTCFullYear(year, month - 1, day)
  return date.getUTCDay()
}

export function dateLabel(date: string): string {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(date)
  if (!match) return date
  const year = Number(match[1])
  const month = Number(match[2])
  const day = Number(match[3])
  return `${MONTH_NAMES[month - 1]} ${day}, ${pad4(year)}`
}

export function summarizeDays(groups: readonly CalendarDayGroup[]): Map<string, CalendarDaySummary> {
  const summaries = new Map<string, CalendarDaySummary>()
  for (const group of groups) {
    const current = summaries.get(group.date) ?? { flightCount: 0, totalDurationSeconds: 0 }
    summaries.set(group.date, {
      flightCount: current.flightCount + group.flightCount,
      totalDurationSeconds: current.totalDurationSeconds + group.totalDurationSeconds,
    })
  }
  return summaries
}

export function dayLinkQuery(date: string): { fromDate: string; toDate: string } {
  return { fromDate: date, toDate: date }
}

export function dayAccessibleName(date: string, summary: CalendarDaySummary | null): string {
  const label = dateLabel(date)
  if (!summary || summary.flightCount <= 0) return `${label}: no flights`
  return `${label}: ${formatFlightCountPhrase(summary.flightCount)}, ${formatDuration(summary.totalDurationSeconds)}`
}

export function monthGrid(
  month: CalendarMonth,
  groups: readonly CalendarDayGroup[] = [],
): CalendarGridCell[][] {
  const summaries = summarizeDays(groups)
  const leadingBlanks = (utcDayOfWeek(month.year, month.month, 1) + 6) % 7
  const totalDays = daysInMonth(month.year, month.month)
  const cells: CalendarGridCell[] = []
  for (let index = 0; index < leadingBlanks; index++) {
    cells.push({ kind: 'blank', key: `leading-${index}` })
  }
  for (let day = 1; day <= totalDays; day++) {
    const date = `${formatMonthKey(month)}-${pad2(day)}`
    const summary = summaries.get(date) ?? null
    const hasFlights = Boolean(summary && summary.flightCount > 0)
    cells.push({
      kind: 'day',
      key: date,
      day,
      date,
      summary,
      hasFlights,
      flightCountLabel: hasFlights && summary ? formatFlightCountPhrase(summary.flightCount) : '',
      duration: hasFlights && summary ? formatDuration(summary.totalDurationSeconds) : '',
      accessibleName: dayAccessibleName(date, summary),
      linkQuery: dayLinkQuery(date),
    })
  }
  const trailingBlanks = (7 - (cells.length % 7)) % 7
  for (let index = 0; index < trailingBlanks; index++) {
    cells.push({ kind: 'blank', key: `trailing-${index}` })
  }
  const weeks: CalendarGridCell[][] = []
  for (let index = 0; index < cells.length; index += 7) {
    weeks.push(cells.slice(index, index + 7))
  }
  return weeks
}

export function flyingDayRows(groups: readonly CalendarDayGroup[]): FlyingDayRow[] {
  return groups.map((group, index) => {
    const airfieldName = group.airfieldName
    const hidden = group.airfieldId == null || airfieldName == null
    const airfieldLabel = hidden || airfieldName == null ? 'Hidden airfield' : airfieldName
    const flightCountLabel = formatFlightCountPhrase(group.flightCount)
    const duration = formatDuration(group.totalDurationSeconds)
    const query: Record<string, string> = hidden
      ? { fromDate: group.date, toDate: group.date }
      : { fromDate: group.date, toDate: group.date, airfieldId: String(group.airfieldId) }
    return {
      key: `${group.date}-${hidden ? 'hidden' : group.airfieldId}-${index}`,
      date: group.date,
      airfieldLabel,
      flightCount: group.flightCount,
      flightCountLabel,
      duration,
      hidden,
      label: `${group.date} ${airfieldLabel} ${flightCountLabel} ${duration}`,
      to: { name: 'flights', query },
    }
  })
}

export function emptyMonthMessage(month: CalendarMonth): string {
  return `No flights in ${monthLabel(month)}.`
}
