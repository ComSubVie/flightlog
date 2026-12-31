import { mount } from '@vue/test-utils'
import { nextTick } from 'vue'
import { describe, expect, it } from 'vitest'
import { positionChartTooltip } from '../../components/chartTooltip'
import FlightTimeline from './FlightTimeline.vue'
import { FLIGHT_STATISTICS_CHART_DESCRIPTIONS, FLIGHT_STATISTICS_CHART_TITLES, type StatisticsTimeline } from './flightStatistics'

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
  const descriptions: Record<string, string> = {
    [FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap]: FLIGHT_STATISTICS_CHART_DESCRIPTIONS.calendarHeatmap,
    [FLIGHT_STATISTICS_CHART_TITLES.monthlyFlights]: FLIGHT_STATISTICS_CHART_DESCRIPTIONS.monthlyFlights,
    [FLIGHT_STATISTICS_CHART_TITLES.monthlyFlightHours]: FLIGHT_STATISTICS_CHART_DESCRIPTIONS.monthlyFlightHours,
  }
  expect(description).toBe(descriptions[title])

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

function tooltipState(figure: ReturnType<typeof figureByTitle>) {
  const tooltip = figure.get('.chart-tooltip')
  return {
    hidden: tooltip.attributes('hidden') !== undefined,
    heading: tooltip.find('.chart-tooltip-heading').exists() ? tooltip.get('.chart-tooltip-heading').text() : '',
    rows: tooltip.findAll('.chart-tooltip-row').map((row) => ({
      label: row.get('dt').text(),
      value: row.get('dd').text(),
    })),
  }
}

async function emitPointer(element: Element, type: 'pointerenter' | 'pointerleave') {
  element.dispatchEvent(new Event(type))
  await nextTick()
}

async function emitFocus(element: Element) {
  element.dispatchEvent(new FocusEvent('focus'))
  await nextTick()
}

async function emitBlur(element: Element) {
  element.dispatchEvent(new FocusEvent('blur'))
  await nextTick()
}

async function emitKey(element: Element, key: string) {
  element.dispatchEvent(new KeyboardEvent('keydown', { key, bubbles: true, cancelable: true }))
  await nextTick()
}

async function emitEscape() {
  document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }))
  await nextTick()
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
      ['2023-12', '1', '1h 00m'],
      ['2024-01', '2', '1m 40s'],
    ])
    expect(monthlyFlights.findAll('svg .chart-axis-label').map((label) => label.text()))
      .toEqual(expect.arrayContaining(['Flights', 'Month (preferred timezone)']))

    const monthlyHours = figureByTitle(wrapper, 'Monthly flight hours')
    expect(monthlyHours.findAll('table thead th').map((header) => header.text()))
      .toEqual(['Month', 'Flights', 'Flight hours'])
    expect(textRows(monthlyHours)).toEqual([
      ['2023-12', '1', '1.0 h'],
      ['2024-01', '2', '0.0 h'],
    ])
    expect(monthlyHours.findAll('svg .chart-axis-label').map((label) => label.text()))
      .toEqual(expect.arrayContaining(['Flight hours', 'Month (preferred timezone)']))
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

  it('chart-tooltip-component-heatmap-bars', async () => {
    const arrowTimeline: StatisticsTimeline = {
      daily: Array.from({ length: 10 }, (_, index) => ({
        date: `2024-01-${String(index + 1).padStart(2, '0')}`,
        flights: index + 1,
      })),
      monthly: [
        { year: 2023, month: 12, flights: 1, totalDurationSeconds: 3600 },
        { year: 2024, month: 1, flights: 10, totalDurationSeconds: 100 },
      ],
    }
    const wrapper = mountTimeline(arrowTimeline)
    const heatmap = figureByTitle(wrapper, 'Flight calendar heatmap')

    const tooltip = heatmap.get('.chart-tooltip')
    expect(tooltip.attributes('hidden')).toBeDefined()
    expect(tooltip.attributes('style')).toContain('pointer-events: none')
    expect(tooltip.findAll('button, input, select, textarea, a, [tabindex]')).toHaveLength(0)
    expect(heatmap.findAll('svg title')).toHaveLength(1)
    expect(heatmap.get('svg > title').text()).toBe('Flight calendar heatmap')
    expect(heatmap.get('svg > desc').text().trim().length).toBeGreaterThan(0)
    expect(heatmap.findAll('svg rect title, svg rect.heatmap-cell title')).toHaveLength(0)

    const grid = heatmap.get('svg .heatmap-grid')
    const cells = heatmap.findAll('svg rect.heatmap-cell')
    expect(grid.attributes('tabindex')).toBe('0')
    expect(grid.attributes('role')).toBe('img')
    expect(heatmap.findAll('svg [tabindex]')).toHaveLength(1)
    expect(cells).toHaveLength(10)
    expect(cells.every((cell) => cell.attributes('tabindex') === undefined)).toBe(true)
    const tableRows = heatmap.findAll('tbody tr').map((row) =>
      [...row.findAll('th, td')].map((cell) => cell.text()))
    expect(tableRows[0]).toEqual(['2024-01-01', '1'])
    expect(tableRows[7]).toEqual(['2024-01-08', '8'])

    await emitFocus(grid.element)
    let content = tooltipState(heatmap)
    expect(content.hidden).toBe(false)
    expect(content.heading).toBe(tableRows[0][0])
    expect(content.rows).toEqual([{ label: 'Flights', value: tableRows[0][1] }])
    expect(grid.attributes('aria-label')).toBe('2024-01-01, Flights: 1')
    expect(heatmap.find('.chart-focus-ring').exists()).toBe(true)

    await emitKey(grid.element, 'ArrowRight')
    content = tooltipState(heatmap)
    expect(content.heading).toBe(tableRows[1][0])
    expect(content.rows).toEqual([{ label: 'Flights', value: tableRows[1][1] }])
    expect(grid.attributes('aria-label')).toBe('2024-01-02, Flights: 2')
    expect(heatmap.find('.chart-focus-ring').attributes('x'))
      .toBe(String(Number(cells[1].attributes('x')) - 1))

    await emitKey(grid.element, 'ArrowLeft')
    expect(tooltipState(heatmap).heading).toBe(tableRows[0][0])

    await emitKey(grid.element, 'ArrowDown')
    content = tooltipState(heatmap)
    expect(content.heading).toBe(tableRows[7][0])
    expect(content.rows).toEqual([{ label: 'Flights', value: tableRows[7][1] }])
    expect(grid.attributes('aria-label')).toBe('2024-01-08, Flights: 8')
    expect(heatmap.find('.chart-focus-ring').attributes('x'))
      .toBe(String(Number(cells[7].attributes('x')) - 1))

    await emitKey(grid.element, 'ArrowUp')
    expect(tooltipState(heatmap).heading).toBe(tableRows[0][0])

    const activeBeforeEscape = document.activeElement
    await emitEscape()
    expect(tooltipState(heatmap).hidden).toBe(true)
    expect(document.activeElement).toBe(activeBeforeEscape)
    expect(heatmap.find('.chart-focus-ring').exists()).toBe(true)
    await emitKey(grid.element, 'ArrowRight')
    expect(grid.attributes('aria-label')).toBe('2024-01-02, Flights: 2')
    expect(tooltipState(heatmap).hidden).toBe(true)

    await emitBlur(grid.element)
    expect(heatmap.find('.chart-focus-ring').exists()).toBe(false)

    const hoverCell = cells[4].element
    await emitPointer(hoverCell, 'pointerenter')
    content = tooltipState(heatmap)
    expect(content.hidden).toBe(false)
    expect(content.heading).toBe(tableRows[4][0])
    expect(content.rows).toEqual([{ label: 'Flights', value: tableRows[4][1] }])
    expect(heatmap.find('.chart-focus-ring').exists()).toBe(false)
    await emitPointer(hoverCell, 'pointerleave')
    expect(tooltipState(heatmap).hidden).toBe(true)

    for (const [title, expectedHeading] of [
      ['Monthly flights', '2024-01'],
      ['Monthly flight hours', '2023-12'],
    ] as const) {
      const figure = figureByTitle(wrapper, title)
      const bar = figure.findAll('svg rect.chart-bar')
        .find((candidate) => candidate.attributes('data-key') === expectedHeading)!
      expect(bar).toBeDefined()
      expect(figure.findAll('svg title')).toHaveLength(1)
      expect(figure.findAll('svg rect title')).toHaveLength(0)
      const legend = figure.get('.chart-legend-item span:not(.legend-marker)').text()
      const rows = new Map(figure.findAll('tbody tr').map((row) => {
        const values = [...row.findAll('th, td')].map((cell) => cell.text())
        return [values[0], values]
      }))
      const headers = figure.findAll('thead th').map((cell) => cell.text())
      const tableRow = rows.get(expectedHeading)!
      expect(tableRow).toBeDefined()
      expect(bar.attributes('tabindex')).toBe('0')
      expect(bar.attributes('role')).toBe('img')
      expect(figure.findAll('svg [tabindex]')).toHaveLength(2)

      const checkTooltip = () => {
        const tip = tooltipState(figure)
        expect(tip.hidden).toBe(false)
        expect(tip.heading).toBe(tableRow[0])
        expect(tip.rows).toHaveLength(1)
        expect(tip.rows[0].label).toBe(legend)
        const columnIndex = headers.indexOf(tip.rows[0].label)
        expect(columnIndex).toBeGreaterThan(0)
        expect(tip.rows[0].value).toBe(tableRow[columnIndex])
        return tip
      }

      await emitPointer(bar.element, 'pointerenter')
      const hoverTip = checkTooltip()
      expect(bar.attributes('aria-label'))
        .toBe(`${tableRow[0]}, ${legend}: ${tableRow[headers.indexOf(legend)]}`)
      await emitPointer(bar.element, 'pointerleave')
      expect(tooltipState(figure).hidden).toBe(true)

      expect(figure.find('.chart-focus-ring').exists()).toBe(false)
      await emitFocus(bar.element)
      checkTooltip()
      expect(figure.find('.chart-focus-ring').exists()).toBe(true)
      expect(hoverTip.rows).toEqual(tooltipState(figure).rows)
      await emitEscape()
      expect(tooltipState(figure).hidden).toBe(true)
      expect(figure.find('.chart-focus-ring').exists()).toBe(true)
      await emitBlur(bar.element)
      expect(figure.find('.chart-focus-ring').exists()).toBe(false)
      expect(tooltipState(figure).hidden).toBe(true)

      const otherBar = figure.findAll('svg rect.chart-bar')
        .find((candidate) => candidate !== bar)!
      await emitPointer(otherBar.element, 'pointerenter')
      expect(tooltipState(figure).hidden).toBe(false)
      await emitPointer(otherBar.element, 'pointerleave')
      expect(tooltipState(figure).hidden).toBe(true)
    }

    const canvas = { width: 300, height: 200 }
    const tooltipSize = { width: 120, height: 40 }
    for (const anchor of [
      { left: 10, top: 10, width: 20, height: 20 },
      { left: 270, top: 150, width: 20, height: 20 },
      { left: 0, top: 0, width: 20, height: 20 },
      { left: 140, top: 90, width: 20, height: 20 },
    ]) {
      const position = positionChartTooltip({ canvas, tooltip: tooltipSize, anchor })
      expect(position.left).toBeGreaterThanOrEqual(0)
      expect(position.top).toBeGreaterThanOrEqual(0)
      expect(position.left + tooltipSize.width).toBeLessThanOrEqual(canvas.width)
      expect(position.top + tooltipSize.height).toBeLessThanOrEqual(canvas.height)
    }

    const heatmapCanvas = figureByTitle(wrapper, 'Flight calendar heatmap').get('.chart-canvas')
    expect(Number.parseFloat((heatmapCanvas.element as HTMLElement).style.minHeight))
      .toBeGreaterThanOrEqual(48)

    const shortCanvas = { width: 300, height: 30 }
    const shortPosition = positionChartTooltip({
      canvas: shortCanvas,
      tooltip: tooltipSize,
      anchor: { left: 140, top: 10, width: 20, height: 20 },
    })
    expect(shortPosition.left).toBeGreaterThanOrEqual(0)
    expect(shortPosition.left + tooltipSize.width).toBeLessThanOrEqual(shortCanvas.width)
    expect(shortPosition.top).toBe(0)

    const heatmapCanvasSize = { width: 300, height: 52 }
    const heatmapTooltipSize = { width: 120, height: 47 }
    for (const anchor of [
      { left: 0, top: 0, width: 20, height: 2 },
      { left: 280, top: 10, width: 20, height: 2 },
    ]) {
      const position = positionChartTooltip({
        canvas: heatmapCanvasSize,
        tooltip: heatmapTooltipSize,
        anchor,
      })
      expect(position.left).toBeGreaterThanOrEqual(0)
      expect(position.top).toBeGreaterThanOrEqual(0)
      expect(position.left + heatmapTooltipSize.width).toBeLessThanOrEqual(heatmapCanvasSize.width)
      expect(position.top + heatmapTooltipSize.height).toBeLessThanOrEqual(heatmapCanvasSize.height)
    }

    const emptyWrapper = mountTimeline(emptyTimeline)
    for (const title of [FLIGHT_STATISTICS_CHART_TITLES.calendarHeatmap,
      FLIGHT_STATISTICS_CHART_TITLES.monthlyFlights, FLIGHT_STATISTICS_CHART_TITLES.monthlyFlightHours]) {
      const figure = figureByTitle(emptyWrapper, title)
      expect(figure.findAll('svg [tabindex]')).toHaveLength(0)
      expect(tooltipState(figure).hidden).toBe(true)
      expect(figure.find('.chart-focus-ring').exists()).toBe(false)
    }
  })
})
