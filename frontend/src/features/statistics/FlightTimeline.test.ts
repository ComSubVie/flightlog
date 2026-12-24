import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import FlightTimeline from './FlightTimeline.vue'
import { FLIGHT_STATISTICS_CHART_TITLES, type StatisticsTimeline } from './flightStatistics'

const timeline: StatisticsTimeline = {
  daily: [
    { date: '2024-01-01', flights: 2 },
    { date: '2024-01-02', flights: 0 },
    { date: '2024-01-03', flights: 1 },
  ],
  monthly: [
    { year: 2023, month: 12, flights: 1, totalDurationSeconds: 3600 },
    { year: 2024, month: 1, flights: 2, totalDurationSeconds: 100 },
  ],
}

const emptyTimeline: StatisticsTimeline = { daily: [], monthly: [] }

function mountTimeline(value: StatisticsTimeline = timeline) {
  return mount(FlightTimeline, { props: { timeline: value } })
}

function figureByTitle(wrapper: ReturnType<typeof mountTimeline>, title: string) {
  const figure = wrapper.findAll('figure.statistics-chart')
    .find((item) => item.attributes('data-chart-title') === title)
  if (!figure) throw new Error(`Missing chart figure ${title}`)
  return figure
}

function assertChartFigure(wrapper: ReturnType<typeof mountTimeline>, title: string, legend: string) {
  const figure = figureByTitle(wrapper, title)
  expect(figure.get('figcaption').text()).toBe(title)
  const captionId = figure.attributes('aria-labelledby')
  expect(captionId).toBeTruthy()
  expect(figure.get(`#${captionId}`).text()).toBe(title)

  const legendList = figure.get('.chart-legend')
  expect(legendList.attributes('aria-label')).toBe(`Legend for ${title}`)
  const legendItems = legendList.findAll('.chart-legend-item')
  expect(legendItems.map((item) => item.attributes('data-series'))).toEqual([legend])
  expect(legendItems.map((item) => item.get('span:not(.legend-marker)').text())).toEqual([legend])

  const svg = figure.get('svg')
  expect(svg.attributes('role')).toBe('img')
  const labelledBy = (svg.attributes('aria-labelledby') ?? '').split(' ')
  expect(labelledBy).toHaveLength(2)
  expect(figure.get(`#${labelledBy[0]}`).element.tagName.toLowerCase()).toBe('title')
  expect(figure.get(`#${labelledBy[0]}`).text()).toBe(title)
  const description = figure.get(`#${labelledBy[1]}`).text()
  expect(description.trim().length).toBeGreaterThan(0)

  expect(figure.get('details summary').text()).toBe(`Show data table for ${title}`)
  const table = figure.get('table')
  expect(table.attributes('aria-label')).toBe(`${title} data table`)
  expect(table.get('caption').text()).toBe(`${title} data`)
  return figure
}

function textRows(figure: ReturnType<typeof figureByTitle>) {
  return figure.findAll('tbody tr').map((row) => [...row.findAll('th, td')].map((cell) => cell.text()))
}

function expectNoNonFiniteSvgGeometry(figure: ReturnType<typeof figureByTitle>) {
  const attributes = figure.findAll('svg *').flatMap((element) =>
    Object.values(element.attributes()).map(String))
  for (const value of attributes) {
    expect(value).not.toContain('NaN')
    expect(value).not.toContain('Infinity')
  }
  for (const attribute of ['x', 'y', 'width', 'height']) {
    for (const element of figure.findAll('svg [data-date], svg [data-key]')) {
      const value = element.attributes(attribute)
      if (value !== undefined) expect(Number.isFinite(Number(value)), `${attribute}=${value}`).toBe(true)
    }
  }
}

describe('FlightTimeline shared F2 component', () => {
  it('renders the three exact chart titles with accessible figures, legends, and tables', () => {
    const wrapper = mountTimeline()
    expect(wrapper.findAll('figure.statistics-chart')).toHaveLength(3)
    expect(wrapper.findAll('figure.statistics-chart').map((figure) => figure.attributes('data-chart-title')))
      .toEqual([
        FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap,
        FLIGHT_STATISTICS_CHART_TITLES.monthlyFlights,
        FLIGHT_STATISTICS_CHART_TITLES.monthlyFlightHours,
      ])
    const heatmap = assertChartFigure(wrapper, 'Flight calendar heatmap', 'Flights per day')
    assertChartFigure(wrapper, 'Monthly flights', 'Flights')
    assertChartFigure(wrapper, 'Monthly flight hours', 'Flight hours')
    expect(heatmap.findAll('table thead th').map((header) => header.text())).toEqual(['Date', 'Flights'])
  })

  it('renders YYYY-MM-DD daily rows and YYYY-MM monthly rows with flights and one-decimal hours', () => {
    const wrapper = mountTimeline()
    const heatmap = figureByTitle(wrapper, 'Flight calendar heatmap')
    expect(heatmap.findAll('svg rect[data-date]').map((cell) => cell.attributes('data-date')))
      .toEqual(['2024-01-01', '2024-01-02', '2024-01-03'])
    expect(heatmap.findAll('svg rect[data-date]').map((cell) => cell.attributes('data-flights')))
      .toEqual(['2', '0', '1'])
    expect(textRows(heatmap)).toEqual([
      ['2024-01-01', '2'],
      ['2024-01-02', '0'],
      ['2024-01-03', '1'],
    ])

    const monthlyFlights = figureByTitle(wrapper, 'Monthly flights')
    expect(monthlyFlights.findAll('table thead th').map((header) => header.text()))
      .toEqual(['Month', 'Flights', 'Flight time'])
    expect(textRows(monthlyFlights)).toEqual([
      ['2023-12', '1', '60m 00s'],
      ['2024-01', '2', '1m 40s'],
    ])
    expect(monthlyFlights.findAll('svg .chart-axis-label').map((label) => label.text()))
      .toEqual(expect.arrayContaining(['Flights', 'Month (UTC)']))

    const monthlyHours = figureByTitle(wrapper, 'Monthly flight hours')
    expect(monthlyHours.findAll('table thead th').map((header) => header.text()))
      .toEqual(['Month', 'Flights', 'Flight hours'])
    expect(textRows(monthlyHours)).toEqual([
      ['2023-12', '1', '1.0 h'],
      ['2024-01', '2', '0.0 h'],
    ])
    expect(monthlyHours.findAll('svg .chart-axis-label').map((label) => label.text()))
      .toEqual(expect.arrayContaining(['Flight hours', 'Month (UTC)']))
    expect(monthlyFlights.findAll('svg rect.chart-bar')).toHaveLength(2)
    expect(monthlyHours.findAll('svg rect.chart-bar')).toHaveLength(2)
  })

  it('shows the chart empty state on every chart for an empty timeline without marks or rows', () => {
    const wrapper = mountTimeline(emptyTimeline)
    for (const title of [FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap,
      FLIGHT_STATISTICS_CHART_TITLES.monthlyFlights, FLIGHT_STATISTICS_CHART_TITLES.monthlyFlightHours]) {
      const figure = figureByTitle(wrapper, title)
      const empty = figure.get('.chart-empty')
      expect(empty.attributes('role')).toBe('status')
      expect(empty.text()).toBe('No values are available for this chart.')
      expect(figure.findAll('svg rect')).toHaveLength(0)
      expect(figure.findAll('tbody tr')).toHaveLength(0)
    }
  })

  it('keeps finite geometry for single-day, single-month, and equal-range data', () => {
    const single = mountTimeline({
      daily: [{ date: '2025-01-08', flights: 4 }],
      monthly: [{ year: 2025, month: 1, flights: 4, totalDurationSeconds: 3600 }],
    })
    for (const title of [FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap,
      FLIGHT_STATISTICS_CHART_TITLES.monthlyFlights, FLIGHT_STATISTICS_CHART_TITLES.monthlyFlightHours]) {
      expectNoNonFiniteSvgGeometry(figureByTitle(single, title))
    }
    const equal = mountTimeline({
      daily: [{ date: '2025-01-06', flights: 2 }, { date: '2025-01-07', flights: 2 }],
      monthly: [
        { year: 2025, month: 1, flights: 2, totalDurationSeconds: 3600 },
        { year: 2025, month: 2, flights: 2, totalDurationSeconds: 3600 },
      ],
    })
    for (const title of [FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap,
      FLIGHT_STATISTICS_CHART_TITLES.monthlyFlights, FLIGHT_STATISTICS_CHART_TITLES.monthlyFlightHours]) {
      expectNoNonFiniteSvgGeometry(figureByTitle(equal, title))
    }
    expect(figureByTitle(equal, 'Monthly flight hours').findAll('svg rect.chart-bar')).toHaveLength(2)
  })
})
