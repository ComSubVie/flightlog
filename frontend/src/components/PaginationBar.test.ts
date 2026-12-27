import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import PaginationBar from './PaginationBar.vue'

type PagerProps = { page: number; totalPages: number; totalElements: number }

function mountPager({ page, totalPages, totalElements }: PagerProps) {
  return mount(PaginationBar, { props: { page, totalPages, totalElements } })
}

function normalizeText(value: string): string {
  return value.replace(/\s+/g, ' ').trim()
}

function numberedButtons(wrapper: ReturnType<typeof mountPager>) {
  return wrapper.findAll('.pager-pages button')
}

function ellipsisItems(wrapper: ReturnType<typeof mountPager>) {
  return wrapper.findAll('.pager-ellipsis')
}

function pageNumber(button: { attributes: (name: string) => string | undefined }): number {
  const label = button.attributes('aria-label') ?? ''
  const match = /^Page (\d+)$/u.exec(label)
  if (!match) throw new Error(`Unexpected numbered page control label: ${label}`)
  return Number(match[1])
}

function assertArrowControls(
  wrapper: ReturnType<typeof mountPager>,
  { previousDisabled, nextDisabled }: { previousDisabled: boolean; nextDisabled: boolean },
) {
  const previous = wrapper.find('button[aria-label="Previous page"]')
  const next = wrapper.find('button[aria-label="Next page"]')
  expect(previous.exists()).toBe(true)
  expect(next.exists()).toBe(true)
  expect(previous.attributes('aria-label')).toBe('Previous page')
  expect(next.attributes('aria-label')).toBe('Next page')
  expect((previous.element as HTMLButtonElement).disabled).toBe(previousDisabled)
  expect((next.element as HTMLButtonElement).disabled).toBe(nextDisabled)
  return { previous, next }
}

function assertNumberedControls(
  wrapper: ReturnType<typeof mountPager>,
  totalPages: number,
  expectedLabels: number[],
  currentPage: number,
) {
  const buttons = numberedButtons(wrapper)
  expect(buttons.map((button) => pageNumber(button))).toEqual(expectedLabels)
  expect(buttons.length).toBeLessThanOrEqual(7)
  for (const button of buttons) {
    const value = pageNumber(button)
    expect(value).toBeGreaterThanOrEqual(1)
    expect(value).toBeLessThanOrEqual(totalPages)
    expect(button.element.tagName).toBe('BUTTON')
    expect(button.attributes('type')).toBe('button')
    expect(normalizeText(button.text())).toBe(String(value))
  }
  const ellipses = ellipsisItems(wrapper)
  expect(ellipses.length).toBeLessThanOrEqual(2)
  for (const ellipsis of ellipses) {
    expect(ellipsis.element.tagName).not.toBe('BUTTON')
    expect(ellipsis.attributes('tabindex')).toBeUndefined()
    expect(normalizeText(ellipsis.text())).toBe('…')
  }
  const current = buttons.find((button) => button.attributes('aria-current') === 'page')
  expect(current).toBeDefined()
  expect(pageNumber(current!)).toBe(currentPage)
  expect((current!.element as HTMLButtonElement).disabled).toBe(true)
  for (const button of buttons) {
    if (button !== current) {
      expect(button.attributes('aria-current')).toBeUndefined()
      expect((button.element as HTMLButtonElement).disabled).toBe(false)
    }
  }
  return { buttons, current: current!, ellipses }
}

async function expectNoEmittedChange(wrapper: ReturnType<typeof mountPager>, action: () => Promise<void>) {
  const before = wrapper.emitted('change')?.length ?? 0
  await action()
  expect(wrapper.emitted('change')?.length ?? 0).toBe(before)
}

async function expectEmittedChanges(wrapper: ReturnType<typeof mountPager>, targetPage: number, expected: number) {
  const button = numberedButtons(wrapper).find((candidate) => pageNumber(candidate) === targetPage)
  if (!button) throw new Error(`Missing numbered page control Page ${targetPage}.`)
  const before = wrapper.emitted('change')?.length ?? 0
  await button.trigger('click')
  const emitted = wrapper.emitted('change') ?? []
  expect(emitted.length).toBe(before + 1)
  expect(emitted.at(-1)).toEqual([expected])
}

describe('pagination-bar-component', () => {
  it('renders the bounded first-page window for 39 pages and emits zero-based targets', async () => {
    const wrapper = mountPager({ page: 0, totalPages: 39, totalElements: 780 })
    const text = normalizeText(wrapper.find('.pager').text())
    expect(text).toContain('PAGE 1 OF 39')
    expect(text).toContain('· 780 RECORDS')

    const { buttons, current, ellipses } = assertNumberedControls(wrapper, 39, [1, 2, 3, 39], 1)
    expect(ellipses).toHaveLength(1)
    expect(current.attributes('aria-label')).toBe('Page 1')
    expect(current.attributes('aria-current')).toBe('page')
    expect(current.classes()).toContain('pager-page-current')
    assertArrowControls(wrapper, { previousDisabled: true, nextDisabled: false })

    await expectNoEmittedChange(wrapper, () => current.trigger('click'))
    for (const ellipsis of ellipses) {
      await expectNoEmittedChange(wrapper, () => ellipsis.trigger('click'))
    }
    await expectEmittedChanges(wrapper, 3, 2)
    await expectEmittedChanges(wrapper, 39, 38)
    await expectEmittedChanges(wrapper, 2, 1)
    expect(buttons).toHaveLength(4)
  })

  it('renders the middle window for page 20 of 39 with two ellipses and all change payloads', async () => {
    const wrapper = mountPager({ page: 19, totalPages: 39, totalElements: 780 })
    expect(normalizeText(wrapper.find('.pager').text())).toContain('PAGE 20 OF 39')

    const { buttons, current, ellipses } = assertNumberedControls(
      wrapper, 39, [1, 18, 19, 20, 21, 22, 39], 20,
    )
    expect(ellipses).toHaveLength(2)
    expect(current.attributes('aria-label')).toBe('Page 20')
    const { previous, next } = assertArrowControls(wrapper, { previousDisabled: false, nextDisabled: false })

    await expectNoEmittedChange(wrapper, () => current.trigger('click'))
    for (const ellipsis of ellipses) {
      await expectNoEmittedChange(wrapper, () => ellipsis.trigger('click'))
    }
    await previous.trigger('click')
    expect((wrapper.emitted('change') ?? []).at(-1)).toEqual([18])
    await next.trigger('click')
    expect((wrapper.emitted('change') ?? []).at(-1)).toEqual([20])
    for (const button of buttons) {
      if (button === current) continue
      const value = pageNumber(button)
      await expectEmittedChanges(wrapper, value, value - 1)
    }
  })

  it('renders the last window for page 39 of 39 and disables Next', async () => {
    const wrapper = mountPager({ page: 38, totalPages: 39, totalElements: 780 })
    expect(normalizeText(wrapper.find('.pager').text())).toContain('PAGE 39 OF 39')

    const { current, ellipses } = assertNumberedControls(wrapper, 39, [1, 37, 38, 39], 39)
    expect(ellipses).toHaveLength(1)
    expect(current.attributes('aria-label')).toBe('Page 39')
    const { previous } = assertArrowControls(wrapper, { previousDisabled: false, nextDisabled: true })
    await previous.trigger('click')
    expect((wrapper.emitted('change') ?? []).at(-1)).toEqual([37])
  })

  it('renders all page numbers for two or seven pages without ellipses', async () => {
    const two = mountPager({ page: 0, totalPages: 2, totalElements: 21 })
    assertNumberedControls(two, 2, [1, 2], 1)
    expect(ellipsisItems(two)).toHaveLength(0)
    expect(normalizeText(two.find('.pager').text())).toContain('PAGE 1 OF 2')
    assertArrowControls(two, { previousDisabled: true, nextDisabled: false })

    const seven = mountPager({ page: 3, totalPages: 7, totalElements: 140 })
    assertNumberedControls(seven, 7, [1, 2, 3, 4, 5, 6, 7], 4)
    expect(ellipsisItems(seven)).toHaveLength(0)
    expect(normalizeText(seven.find('.pager').text())).toContain('PAGE 4 OF 7')
    assertArrowControls(seven, { previousDisabled: false, nextDisabled: false })
  })

  it('renders no numbered controls and disables both arrows for one page', () => {
    const wrapper = mountPager({ page: 0, totalPages: 1, totalElements: 3 })
    expect(numberedButtons(wrapper)).toHaveLength(0)
    expect(ellipsisItems(wrapper)).toHaveLength(0)
    expect(normalizeText(wrapper.find('.pager').text())).toContain('PAGE 1 OF 1')
    expect(normalizeText(wrapper.find('.pager').text())).toContain('· 3 RECORDS')
    assertArrowControls(wrapper, { previousDisabled: true, nextDisabled: true })
  })
})
