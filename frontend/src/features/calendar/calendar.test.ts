import { describe, expect, it } from 'vitest'
import {
  WEEKDAY_HEADINGS,
  currentUtcMonth,
  dateLabel,
  dayAccessibleName,
  dayLinkQuery,
  daysInMonth,
  emptyMonthMessage,
  flyingDayRows,
  formatMonthKey,
  isLeapYear,
  monthBounds,
  monthGrid,
  monthLabel,
  parseMonth,
  shiftMonth,
  summarizeDays,
  type CalendarDayGroup,
} from './calendar'

describe('calendar month parsing and formatting', () => {
  it('parses exact YYYY-MM values within month limits', () => {
    expect(parseMonth('2026-12')).toEqual({ year: 2026, month: 12 })
    expect(parseMonth('2024-02')).toEqual({ year: 2024, month: 2 })
    expect(parseMonth('2026-01')).toEqual({ year: 2026, month: 1 })
    for (const invalid of [
      '2026-00', '2026-13', '2026-1', '2026-012', '26-12', '2026-12-01', '2026/12',
      'abcd-ef', '0000-01', '', ' 2026-12', '2026-12 ', null, undefined, 202612, ['2026-12'],
    ]) {
      expect(parseMonth(invalid), `parseMonth(${JSON.stringify(invalid)})`).toBeNull()
    }
  })

  it('formats month keys, labels, and bounds including leap years', () => {
    expect(formatMonthKey({ year: 2026, month: 1 })).toBe('2026-01')
    expect(formatMonthKey({ year: 2026, month: 12 })).toBe('2026-12')
    expect(monthLabel({ year: 2026, month: 12 })).toBe('December 2026')
    expect(monthLabel({ year: 2024, month: 2 })).toBe('February 2024')
    expect(isLeapYear(2024)).toBe(true)
    expect(isLeapYear(2028)).toBe(true)
    expect(isLeapYear(2000)).toBe(true)
    expect(isLeapYear(1900)).toBe(false)
    expect(isLeapYear(2026)).toBe(false)
    expect(daysInMonth(2024, 2)).toBe(29)
    expect(daysInMonth(2026, 2)).toBe(28)
    expect(daysInMonth(2026, 4)).toBe(30)
    expect(daysInMonth(2026, 12)).toBe(31)
    expect(monthBounds({ year: 2024, month: 2 })).toEqual({ fromDate: '2024-02-01', toDate: '2024-02-29' })
    expect(monthBounds({ year: 2026, month: 2 })).toEqual({ fromDate: '2026-02-01', toDate: '2026-02-28' })
    expect(monthBounds({ year: 2026, month: 12 })).toEqual({ fromDate: '2026-12-01', toDate: '2026-12-31' })
  })

  it('derives the current UTC month and shifts across year boundaries', () => {
    expect(currentUtcMonth(new Date('2026-12-31T23:59:59Z'))).toEqual({ year: 2026, month: 12 })
    expect(currentUtcMonth(new Date('2027-01-01T00:00:00Z'))).toEqual({ year: 2027, month: 1 })
    expect(shiftMonth({ year: 2026, month: 1 }, -1)).toEqual({ year: 2025, month: 12 })
    expect(shiftMonth({ year: 2026, month: 12 }, 1)).toEqual({ year: 2027, month: 1 })
    expect(shiftMonth({ year: 2024, month: 2 }, 1)).toEqual({ year: 2024, month: 3 })
    expect(shiftMonth({ year: 2026, month: 6 }, -12)).toEqual({ year: 2025, month: 6 })
  })
})

describe('calendar grid and day aggregation', () => {
  const groups: CalendarDayGroup[] = [
    {
      date: '2026-12-05', airfieldId: 7, airfieldName: 'Alpha Field',
      flightCount: 2, totalDurationSeconds: 3600,
    },
    {
      date: '2026-12-05', airfieldId: null, airfieldName: null,
      flightCount: 1, totalDurationSeconds: 1800,
    },
    {
      date: '2026-12-20', airfieldId: 9, airfieldName: 'Bravo Field',
      flightCount: 1, totalDurationSeconds: 1800,
    },
  ]

  it('uses full Monday-first weekday headings and leading and trailing blanks', () => {
    expect(WEEKDAY_HEADINGS).toEqual([
      'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday',
    ])
    const weeks = monthGrid({ year: 2026, month: 12 })
    expect(weeks.every((week) => week.length === 7)).toBe(true)
    const cells = weeks.flat()
    expect(cells[0]).toMatchObject({ kind: 'blank' })
    const days = cells.filter((cell) => cell.kind === 'day')
    expect(days).toHaveLength(31)
    expect(days[0]).toMatchObject({ kind: 'day', day: 1, date: '2026-12-01' })
    expect(days[30]).toMatchObject({ kind: 'day', day: 31, date: '2026-12-31' })
    expect(cells.slice(-3).every((cell) => cell.kind === 'blank')).toBe(true)
    expect(cells.filter((cell) => cell.kind === 'blank')).toHaveLength(4)

    const sundayFirstWeek = monthGrid({ year: 2026, month: 2 })
    expect(sundayFirstWeek.flat().slice(0, 6).every((cell) => cell.kind === 'blank')).toBe(true)
    expect(sundayFirstWeek.flat()[6]).toMatchObject({ kind: 'day', day: 1, date: '2026-02-01' })
  })

  it('aggregates every readable and hidden group on one date and names each day cell', () => {
    const summaries = summarizeDays(groups)
    expect(summaries.get('2026-12-05')).toEqual({ flightCount: 3, totalDurationSeconds: 5400 })
    expect(summaries.get('2026-12-20')).toEqual({ flightCount: 1, totalDurationSeconds: 1800 })
    expect(summaries.get('2026-12-06')).toBeUndefined()

    const weekCells = monthGrid({ year: 2026, month: 12 }, groups).flat()
    const fifth = weekCells.find((cell) => cell.kind === 'day' && cell.date === '2026-12-05')
    expect(fifth).toMatchObject({
      hasFlights: true,
      flightCountLabel: '3 flights',
      duration: '1h 30m',
      accessibleName: 'December 5, 2026: 3 flights, 1h 30m',
      linkQuery: { fromDate: '2026-12-05', toDate: '2026-12-05' },
    })
    const sixth = weekCells.find((cell) => cell.kind === 'day' && cell.date === '2026-12-06')
    expect(sixth).toMatchObject({
      hasFlights: false,
      flightCountLabel: '',
      duration: '',
      accessibleName: 'December 6, 2026: no flights',
    })
    const twentieth = weekCells.find((cell) => cell.kind === 'day' && cell.date === '2026-12-20')
    expect(twentieth).toMatchObject({
      accessibleName: 'December 20, 2026: 1 flight, 30m 00s',
    })
  })

  it('formats day labels, exact day link queries, and empty-month messages', () => {
    expect(dateLabel('2026-12-05')).toBe('December 5, 2026')
    expect(dayAccessibleName('2026-12-05', null)).toBe('December 5, 2026: no flights')
    expect(dayAccessibleName('2026-12-05', { flightCount: 1, totalDurationSeconds: 1800 }))
      .toBe('December 5, 2026: 1 flight, 30m 00s')
    expect(dayLinkQuery('2026-12-05')).toEqual({ fromDate: '2026-12-05', toDate: '2026-12-05' })
    expect(Object.keys(dayLinkQuery('2026-12-05'))).toEqual(['fromDate', 'toDate'])
    expect(emptyMonthMessage({ year: 2026, month: 12 })).toBe('No flights in December 2026.')
  })
})

describe('calendar flying-day rows', () => {
  it('keeps API order and builds readable and hidden row labels and links', () => {
    const rows = flyingDayRows([
      {
        date: '2026-12-05', airfieldId: 7, airfieldName: 'Alpha Field',
        flightCount: 2, totalDurationSeconds: 3600,
      },
      {
        date: '2026-12-05', airfieldId: null, airfieldName: null,
        flightCount: 1, totalDurationSeconds: 1800,
      },
      {
        date: '2026-12-04', airfieldId: 3, airfieldName: 'Bravo Field',
        flightCount: 1, totalDurationSeconds: 1800,
      },
    ])
    expect(rows.map((row) => row.date)).toEqual(['2026-12-05', '2026-12-05', '2026-12-04'])
    expect(rows[0]).toMatchObject({
      airfieldLabel: 'Alpha Field',
      flightCount: 2,
      flightCountLabel: '2 flights',
      duration: '1h 00m',
      hidden: false,
      label: '2026-12-05 Alpha Field 2 flights 1h 00m',
      to: {
        name: 'flights',
        query: { fromDate: '2026-12-05', toDate: '2026-12-05', airfieldId: '7' },
      },
    })
    expect(rows[1]).toMatchObject({
      airfieldLabel: 'Hidden airfield',
      flightCount: 1,
      flightCountLabel: '1 flight',
      duration: '30m 00s',
      hidden: true,
      label: '2026-12-05 Hidden airfield 1 flight 30m 00s',
      to: {
        name: 'flights',
        query: { fromDate: '2026-12-05', toDate: '2026-12-05' },
      },
    })
    expect(Object.keys(rows[1].to.query).sort()).toEqual(['fromDate', 'toDate'])
    expect(rows[2].to.query).toEqual({ fromDate: '2026-12-04', toDate: '2026-12-04', airfieldId: '3' })
  })
})
