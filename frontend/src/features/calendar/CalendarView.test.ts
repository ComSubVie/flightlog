import { flushPromises, mount } from '@vue/test-utils'
import { defineComponent, h } from 'vue'
import { RouterView, createMemoryHistory, createRouter, useRoute } from 'vue-router'
import { readFileSync } from 'node:fs'
import path from 'node:path'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../api/client'
import type { FlightDayResponse, PageResponse } from '../../api/types'
import { router as appRouter } from '../../router'

const mocks = vi.hoisted(() => ({
  list: vi.fn(),
}))

vi.mock('../../services/flightlogApi', () => ({
  flightlogApi: {
    flightDays: { list: mocks.list },
  },
}))

import CalendarView from './CalendarView.vue'
import {
  WEEKDAY_HEADINGS,
  currentUtcMonth,
  emptyMonthMessage,
  flyingDayRows,
  formatMonthKey,
  monthBounds,
  monthLabel,
  type CalendarMonth,
} from './calendar'

type Deferred<T> = {
  promise: Promise<T>
  resolve: (value: T) => void
  reject: (error: unknown) => void
}

function deferred<T>(): Deferred<T> {
  let resolve!: (value: T) => void
  let reject!: (error: unknown) => void
  const promise = new Promise<T>((res, rej) => {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

function pageOf<T>(content: T[], totalPages = 1, page = 0, totalElements = content.length): PageResponse<T> {
  return { content, page, size: 20, totalElements, totalPages }
}

function group(overrides: Partial<FlightDayResponse> = {}): FlightDayResponse {
  return {
    date: '2026-12-05',
    airfieldId: 7,
    airfieldName: 'Alpha Field',
    flightCount: 1,
    totalDurationSeconds: 1800,
    firstTakeoffAt: '2026-12-05T10:00:00Z',
    lastLandingAt: '2026-12-05T10:30:00Z',
    ...overrides,
  }
}

const GROUPS: FlightDayResponse[] = [
  group({
    date: '2026-12-20', airfieldId: 9, airfieldName: 'Bravo Field',
    flightCount: 1, totalDurationSeconds: 1800,
  }),
  group({
    date: '2026-12-05', airfieldId: 7, airfieldName: 'Alpha Field',
    flightCount: 2, totalDurationSeconds: 3600,
  }),
  group({
    date: '2026-12-05', airfieldId: null, airfieldName: null,
    flightCount: 1, totalDurationSeconds: 1800,
  }),
]

const mounted: Array<{ unmount: () => void }> = []
function track<T extends { unmount: () => void }>(wrapper: T): T {
  mounted.push(wrapper)
  return wrapper
}

const FlightsProbe = defineComponent({
  name: 'FlightsProbe',
  setup() {
    const route = useRoute()
    return () => h('p', { class: 'flights-probe' }, route.fullPath)
  },
})

const RouterRoot = defineComponent({
  name: 'RouterRoot',
  setup: () => () => h(RouterView),
})

function buildRouter() {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/calendar', name: 'calendar', component: CalendarView },
      { path: '/flights', name: 'flights', component: FlightsProbe },
    ],
  })
}

async function mountAt(url: string) {
  const router = buildRouter()
  await router.push(url)
  await router.isReady()
  const wrapper = track(mount(RouterRoot, { global: { plugins: [router] } }))
  await flushPromises()
  return { router, wrapper }
}

function button(wrapper: ReturnType<typeof mount>, text: string) {
  const match = wrapper.findAll('button').find((item) => item.text() === text)
  if (!match) throw new Error(`Missing button ${text}`)
  return match
}

function dayCell(wrapper: ReturnType<typeof mount>, date: string) {
  const cell = wrapper.findAll('[role="gridcell"]').find((item) => item.attributes('data-date') === date)
  if (!cell) throw new Error(`Missing day cell ${date}`)
  return cell
}

function queryOf(href: string | undefined) {
  const url = new URL(href ?? '', 'http://localhost')
  return { pathname: url.pathname, query: Object.fromEntries(url.searchParams) }
}

function rowTexts(wrapper: ReturnType<typeof mount>) {
  return wrapper.findAll('.flying-day-row').map((row) => row.text().replace(/\s+/gu, ' ').trim())
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.stubGlobal('fetch', vi.fn())
  mocks.list.mockResolvedValue(pageOf(GROUPS))
})

afterEach(() => {
  mounted.splice(0).forEach((wrapper) => wrapper.unmount())
  vi.unstubAllGlobals()
})

describe('Calendar route and initial month state', () => {
  it('defines the authenticated calendar route as a child of the app layout', () => {
    const resolved = appRouter.resolve('/calendar')
    expect(resolved.name).toBe('calendar')
    expect(resolved.path).toBe('/calendar')
    expect(resolved.matched).toHaveLength(2)
  })

  it('renders the heading, UTC note, controls, month grid, and accessible day cells', async () => {
    const { router, wrapper } = await mountAt('/calendar?month=2026-12')
    expect(router.currentRoute.value.name).toBe('calendar')
    expect(wrapper.get('h1').text()).toBe('Calendar')
    expect(wrapper.get('.calendar-utc-note').text()).toBe('Dates use UTC.')
    expect(wrapper.get('.calendar-month-label').text()).toBe('December 2026')
    expect(wrapper.findAll('.calendar-month-controls button').map((item) => item.text()))
      .toEqual(['Previous month', 'Next month', 'Today'])
    expect(mocks.list).toHaveBeenCalledTimes(1)
    expect(mocks.list).toHaveBeenCalledWith({
      page: 0, fromDate: '2026-12-01', toDate: '2026-12-31',
    })

    expect(wrapper.findAll('.calendar-grid thead th').map((heading) => heading.text()))
      .toEqual([...WEEKDAY_HEADINGS])
    expect(wrapper.findAll('.calendar-blank-cell')).toHaveLength(4)
    const cells = wrapper.findAll('[role="gridcell"]')
    expect(cells).toHaveLength(31)
    expect(dayCell(wrapper, '2026-12-05').attributes('aria-label'))
      .toBe('December 5, 2026: 3 flights, 1h 30m')
    expect(dayCell(wrapper, '2026-12-06').attributes('aria-label'))
      .toBe('December 6, 2026: no flights')
    const activeLink = dayCell(wrapper, '2026-12-05').get('a')
    expect(queryOf(activeLink.attributes('href'))).toEqual({
      pathname: '/flights',
      query: { fromDate: '2026-12-05', toDate: '2026-12-05' },
    })
    expect(activeLink.text().replace(/\s+/gu, ' ').trim()).toBe('5 3 flights · 1h 30m')
    expect(dayCell(wrapper, '2026-12-06').find('a').exists()).toBe(false)
    expect(wrapper.findAll('.calendar-blank-cell a')).toHaveLength(0)
    expect(wrapper.get('#flying-days-heading').text()).toBe('Flying days')
  })

  it('lists flying-day rows in API order with readable and hidden links', async () => {
    const { wrapper } = await mountAt('/calendar?month=2026-12')
    expect(rowTexts(wrapper)).toEqual([
      '2026-12-20 Bravo Field 1 flight 30m 00s',
      '2026-12-05 Alpha Field 2 flights 1h 00m',
      '2026-12-05 Hidden airfield 1 flight 30m 00s',
    ])
    const links = wrapper.findAll('.flying-day-link')
    expect(queryOf(links[0].attributes('href'))).toEqual({
      pathname: '/flights',
      query: { fromDate: '2026-12-20', toDate: '2026-12-20', airfieldId: '9' },
    })
    expect(queryOf(links[1].attributes('href'))).toEqual({
      pathname: '/flights',
      query: { fromDate: '2026-12-05', toDate: '2026-12-05', airfieldId: '7' },
    })
    expect(queryOf(links[2].attributes('href'))).toEqual({
      pathname: '/flights',
      query: { fromDate: '2026-12-05', toDate: '2026-12-05' },
    })
    expect(links[2].attributes('href')).not.toContain('airfieldId')
    expect(links[2].text()).toContain('Hidden airfield')
    expect(links[2].text()).not.toContain('Alpha Field')
    expect(wrapper.findAll('a[href]').every((link) => (link.attributes('href') ?? '').startsWith('/flights')))
      .toBe(true)
  })

  it('navigates day and flying-day links to the filtered flight register', async () => {
    const { router, wrapper } = await mountAt('/calendar?month=2026-12')
    await dayCell(wrapper, '2026-12-05').get('a').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.name).toBe('flights')
    expect(router.currentRoute.value.query).toEqual({ fromDate: '2026-12-05', toDate: '2026-12-05' })
    expect(wrapper.get('.flights-probe').text()).toBe('/flights?fromDate=2026-12-05&toDate=2026-12-05')
  })
})

describe('Calendar month navigation and loading', () => {
  it('restores a valid month query and uses the current UTC month for absent or invalid values', async () => {
    mocks.list.mockResolvedValue(pageOf([]))
    const february = await mountAt('/calendar?month=2025-02')
    expect(february.wrapper.get('.calendar-month-label').text()).toBe('February 2025')
    expect(mocks.list).toHaveBeenCalledWith({
      page: 0, fromDate: '2025-02-01', toDate: '2025-02-28',
    })
    february.wrapper.unmount()
    mounted.pop()

    const now = new Date()
    const expected: CalendarMonth = { year: now.getUTCFullYear(), month: now.getUTCMonth() + 1 }
    for (const url of ['/calendar', '/calendar?month=2025-13', '/calendar?month=bad']) {
      vi.resetAllMocks()
      mocks.list.mockResolvedValue(pageOf([]))
      const both = await mountAt(url)
      expect(both.wrapper.get('.calendar-month-label').text()).toBe(monthLabel(expected))
      expect(mocks.list).toHaveBeenCalledWith({
        page: 0, ...monthBounds(expected),
      })
      both.wrapper.unmount()
      mounted.pop()
    }
  })

  it('navigates previous, next, and today with router.replace and one request per month', async () => {
    mocks.list.mockResolvedValue(pageOf([]))
    const { router, wrapper } = await mountAt('/calendar?month=2026-12')
    await button(wrapper, 'Next month').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.query.month).toBe('2027-01')
    expect(wrapper.get('.calendar-month-label').text()).toBe('January 2027')
    expect(mocks.list).toHaveBeenLastCalledWith({
      page: 0, fromDate: '2027-01-01', toDate: '2027-01-31',
    })
    expect(mocks.list.mock.calls.filter((call) => call[0].fromDate === '2027-01-01')).toHaveLength(1)

    await button(wrapper, 'Previous month').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.query.month).toBe('2026-12')
    expect(wrapper.get('.calendar-month-label').text()).toBe('December 2026')
    expect(mocks.list).toHaveBeenLastCalledWith({
      page: 0, fromDate: '2026-12-01', toDate: '2026-12-31',
    })

    await button(wrapper, 'Today').trigger('click')
    await flushPromises()
    const expectedToday = currentUtcMonth()
    expect(router.currentRoute.value.query.month).toBe(formatMonthKey(expectedToday))
    expect(wrapper.get('.calendar-month-label').text()).toBe(monthLabel(expectedToday))
    expect(mocks.list).toHaveBeenLastCalledWith({ page: 0, ...monthBounds(expectedToday) })
  })

  it('restores the month and loads it again after browser Back and forward navigation', async () => {
    mocks.list.mockResolvedValue(pageOf([]))
    const { router, wrapper } = await mountAt('/calendar?month=2026-12')
    await router.push('/calendar?month=2027-01')
    await flushPromises()
    expect(wrapper.get('.calendar-month-label').text()).toBe('January 2027')
    expect(mocks.list).toHaveBeenLastCalledWith({
      page: 0, fromDate: '2027-01-01', toDate: '2027-01-31',
    })
    router.back()
    await flushPromises()
    await flushPromises()
    expect(router.currentRoute.value.query.month).toBe('2026-12')
    expect(wrapper.get('.calendar-month-label').text()).toBe('December 2026')
    expect(mocks.list).toHaveBeenLastCalledWith({
      page: 0, fromDate: '2026-12-01', toDate: '2026-12-31',
    })
  })

  it('loads every page of the visible month with the existing fetchAllPages helper', async () => {
    const many = Array.from({ length: 25 }, (_, index) => group({
      date: '2026-12-05',
      airfieldId: 100 + index,
      airfieldName: `Field ${index + 1}`,
      flightCount: 1,
      totalDurationSeconds: 60,
    }))
    const pages: PageResponse<FlightDayResponse>[] = [
      pageOf(many.slice(0, 20), 2, 0, 25),
      pageOf(many.slice(20), 2, 1, 25),
    ]
    mocks.list.mockImplementation((filters: { page?: number }) => Promise.resolve(
      pages[filters.page ?? 0] ?? pageOf([], 2, 1, 25),
    ))
    const { wrapper } = await mountAt('/calendar?month=2026-12')
    expect(mocks.list.mock.calls.map((call) => call[0])).toEqual([
      { page: 0, fromDate: '2026-12-01', toDate: '2026-12-31' },
      { page: 1, fromDate: '2026-12-01', toDate: '2026-12-31' },
    ])
    expect(wrapper.findAll('.flying-day-row')).toHaveLength(25)
    expect(wrapper.get('#flying-days-heading').text()).toBe('Flying days')
  })

  it('shows the loading state while the month request is pending', async () => {
    const pending = deferred<PageResponse<FlightDayResponse>>()
    mocks.list.mockReturnValue(pending.promise)
    const { wrapper } = await mountAt('/calendar?month=2026-12')
    const loading = wrapper.get('.calendar-loading')
    expect(loading.text()).toBe('Loading calendar…')
    expect(loading.attributes('role')).toBe('status')
    expect(wrapper.find('table.calendar-grid').exists()).toBe(false)
    expect(wrapper.find('#flying-days-heading').exists()).toBe(false)
    pending.resolve(pageOf(GROUPS))
    await flushPromises()
    expect(wrapper.find('.calendar-loading').exists()).toBe(false)
    expect(wrapper.find('table.calendar-grid').exists()).toBe(true)
  })

  it('shows the empty-month message when the month has no groups', async () => {
    mocks.list.mockResolvedValue(pageOf([]))
    const { wrapper } = await mountAt('/calendar?month=2026-12')
    const empty = wrapper.get('.calendar-empty')
    expect(empty.text()).toBe(emptyMonthMessage({ year: 2026, month: 12 }))
    expect(empty.text()).toBe('No flights in December 2026.')
    expect(empty.attributes('role')).toBe('status')
    expect(wrapper.find('#flying-days-heading').exists()).toBe(false)
    expect(wrapper.findAll('[role="gridcell"][aria-label$=": no flights"]')).toHaveLength(31)
  })
})

describe('Calendar errors, retry, and stale results', () => {
  it('shows the server error with Retry and repeats the active month', async () => {
    mocks.list.mockRejectedValueOnce(new ApiError(500, 'Calendar failed.'))
    const { wrapper } = await mountAt('/calendar?month=2026-12')
    const alert = wrapper.get('[role="alert"]')
    expect(alert.text()).toContain('Calendar failed.')
    expect(wrapper.findAll('button').map((item) => item.text()))
      .toEqual(['Previous month', 'Next month', 'Today', 'Retry'])
    await button(wrapper, 'Retry').trigger('click')
    await flushPromises()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(mocks.list).toHaveBeenCalledTimes(2)
    expect(mocks.list).toHaveBeenLastCalledWith({
      page: 0, fromDate: '2026-12-01', toDate: '2026-12-31',
    })
    expect(dayCell(wrapper, '2026-12-05').attributes('aria-label'))
      .toBe('December 5, 2026: 3 flights, 1h 30m')
  })

  it('keeps month controls usable during error states', async () => {
    mocks.list.mockRejectedValueOnce(new ApiError(500, 'Calendar failed.'))
    mocks.list.mockResolvedValueOnce(pageOf([group({ date: '2027-01-05' })]))
    const { router, wrapper } = await mountAt('/calendar?month=2026-12')
    expect(wrapper.get('[role="alert"]').text()).toContain('Calendar failed.')
    const next = button(wrapper, 'Next month')
    expect(next.attributes('disabled')).toBeUndefined()
    await next.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.query.month).toBe('2027-01')
    expect(wrapper.get('.calendar-month-label').text()).toBe('January 2027')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(mocks.list).toHaveBeenLastCalledWith({
      page: 0, fromDate: '2027-01-01', toDate: '2027-01-31',
    })
  })

  it('ignores stale results and errors from earlier months and after unmount', async () => {
    const queue: Deferred<PageResponse<FlightDayResponse>>[] = []
    mocks.list.mockImplementation(() => {
      const pending = deferred<PageResponse<FlightDayResponse>>()
      queue.push(pending)
      return pending.promise
    })
    const { wrapper } = await mountAt('/calendar?month=2026-12')
    expect(queue).toHaveLength(1)
    const december = queue[0]
    await button(wrapper, 'Next month').trigger('click')
    await flushPromises()
    expect(queue).toHaveLength(2)
    const january = queue[1]
    january.resolve(pageOf([group({ date: '2027-01-05', airfieldName: 'January Field' })]))
    await flushPromises()
    expect(rowTexts(wrapper)).toEqual(['2027-01-05 January Field 1 flight 30m 00s'])

    december.resolve(pageOf([group({ date: '2026-12-05', airfieldName: 'December Field' })]))
    await flushPromises()
    expect(rowTexts(wrapper)).toEqual(['2027-01-05 January Field 1 flight 30m 00s'])

    await button(wrapper, 'Previous month').trigger('click')
    await flushPromises()
    expect(queue).toHaveLength(3)
    const older = queue[2]
    await button(wrapper, 'Next month').trigger('click')
    await flushPromises()
    expect(queue).toHaveLength(4)
    const newer = queue[3]
    newer.resolve(pageOf([]))
    await flushPromises()
    older.reject(new ApiError(500, 'Stale failure'))
    await flushPromises()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(wrapper.get('.calendar-empty').text()).toBe('No flights in January 2027.')

    const second = await mountAt('/calendar?month=2026-12')
    expect(queue).toHaveLength(5)
    const late = queue[4]
    second.wrapper.unmount()
    const index = mounted.indexOf(second.wrapper)
    if (index >= 0) mounted.splice(index, 1)
    late.reject(new ApiError(500, 'Late unmount failure'))
    await flushPromises()
    expect(second.wrapper.find('[role="alert"]').exists()).toBe(false)
  })
})

describe('Calendar accessibility, read-only behavior, and layout', () => {
  it('orders keyboard focus through month controls, active days, and flying-day rows', async () => {
    const { wrapper } = await mountAt('/calendar?month=2026-12')
    const focusable = wrapper.findAll('button, a[href]')
    expect(focusable.slice(0, 3).map((item) => item.text()))
      .toEqual(['Previous month', 'Next month', 'Today'])
    expect(focusable.slice(3).map((item) => queryOf(item.attributes('href')))).toEqual([
      { pathname: '/flights', query: { fromDate: '2026-12-05', toDate: '2026-12-05' } },
      { pathname: '/flights', query: { fromDate: '2026-12-20', toDate: '2026-12-20' } },
      { pathname: '/flights', query: { fromDate: '2026-12-20', toDate: '2026-12-20', airfieldId: '9' } },
      { pathname: '/flights', query: { fromDate: '2026-12-05', toDate: '2026-12-05', airfieldId: '7' } },
      { pathname: '/flights', query: { fromDate: '2026-12-05', toDate: '2026-12-05' } },
    ])
    expect(wrapper.findAll('[tabindex]')).toHaveLength(0)
  })

  it('is read-only and requests no mutation endpoint', async () => {
    const { wrapper } = await mountAt('/calendar?month=2026-12')
    expect(wrapper.findAll('form, input, select, textarea')).toHaveLength(0)
    expect(wrapper.findAll('button').map((item) => item.text()))
      .toEqual(['Previous month', 'Next month', 'Today'])
    for (const forbidden of ['Create', 'Edit', 'Delete', 'Import', 'Export', 'Charge', 'Retire', 'Correct']) {
      expect(wrapper.findAll('button').some((item) => item.text().includes(forbidden))).toBe(false)
    }
    expect(fetch).not.toHaveBeenCalled()
  })

  it('uses overflow-safe layout rules for desktop and narrow viewports', () => {
    const source = readFileSync(path.resolve(process.cwd(), 'src/features/calendar/CalendarView.vue'), 'utf8')
    expect(source).toContain('.calendar-page { min-width: 0; }')
    expect(source).toContain('.calendar-month-controls { display: flex; flex-wrap: wrap;')
    expect(source).toContain('.calendar-grid-shell { max-width: 100%; min-width: 0; overflow: hidden; }')
    expect(source).toContain('.calendar-grid { width: 100%; max-width: 100%; table-layout: fixed;')
    expect(source).toContain('overflow-wrap: anywhere;')
    expect(source).toContain('@media (max-width: 680px)')
  })

  it('keeps flying-day row helpers aligned with rendered month bounds', async () => {
    const { wrapper } = await mountAt('/calendar?month=2026-12')
    const rows = flyingDayRows(GROUPS)
    expect(wrapper.findAll('.flying-day-link')).toHaveLength(rows.length)
    expect(rows[2].to.query).toEqual({ fromDate: '2026-12-05', toDate: '2026-12-05' })
  })
})
