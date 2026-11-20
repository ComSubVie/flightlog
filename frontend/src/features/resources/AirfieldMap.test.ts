import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import AirfieldMap from './AirfieldMap.vue'

let lastObserver: { disconnect: ReturnType<typeof vi.fn> } | undefined
let resizeCallback: ResizeObserverCallback | undefined
const originalGetBoundingClientRect = HTMLElement.prototype.getBoundingClientRect

class TestResizeObserver {
  disconnect = vi.fn()

  constructor(callback: ResizeObserverCallback) {
    resizeCallback = callback
    lastObserver = this
  }

  observe(): void {}
}

afterEach(() => {
  HTMLElement.prototype.getBoundingClientRect = originalGetBoundingClientRect
  vi.unstubAllGlobals()
  lastObserver = undefined
  resizeCallback = undefined
})

describe('shared airfield map', () => {
  it('reports tile failure, blocks selection on the failed center tile, retries the same cacheable URL, and cleans up', async () => {
    vi.stubGlobal('ResizeObserver', TestResizeObserver)
    vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(function (this: HTMLElement) {
      if (this.classList.contains('map-viewport')) {
        return { x: 0, y: 0, left: 0, top: 0, right: 800, bottom: 420, width: 800, height: 420,
          toJSON: () => ({}) } as DOMRect
      }
      return originalGetBoundingClientRect.call(this)
    })
    const wrapper = mount(AirfieldMap, {
      props: { picker: true, label: 'Synthetic airfield map' },
    })
    await flushPromises()
    const viewport = wrapper.get('.map-viewport')
    const centerTile = wrapper.findAll('img.map-tile').find((tile) =>
      tile.attributes('src') === 'https://tile.openstreetmap.org/1/1/0.png')
    expect(centerTile).toBeDefined()
    expect(centerTile?.attributes('referrerpolicy')).toBe('origin')
    expect(centerTile?.attributes('src')).not.toContain('?')
    expect(wrapper.get('.map-state').text()).toContain('Loading OpenStreetMap')

    const setPointerCapture = vi.fn()
    const hasPointerCapture = vi.fn(() => true)
    const releasePointerCapture = vi.fn()
    Object.defineProperties(viewport.element, {
      setPointerCapture: { value: setPointerCapture },
      hasPointerCapture: { value: hasPointerCapture },
      releasePointerCapture: { value: releasePointerCapture },
    })
    await centerTile?.trigger('error')
    await flushPromises()
    expect(wrapper.get('.map-state').text()).toContain('Map imagery failed')
    await viewport.trigger('pointerdown', { pointerId: 1, button: 0, clientX: 400, clientY: 210 })
    await viewport.trigger('pointerup', { pointerId: 1, button: 0, clientX: 400, clientY: 210 })
    expect(wrapper.emitted('select-point')).toBeUndefined()
    expect(setPointerCapture).toHaveBeenCalledWith(1)
    expect(releasePointerCapture).toHaveBeenCalledWith(1)

    await wrapper.get('button.map-retry').trigger('click')
    await flushPromises()
    const retriedCenter = wrapper.findAll('img.map-tile').find((tile) =>
      tile.attributes('src') === 'https://tile.openstreetmap.org/1/1/0.png')
    expect(retriedCenter).toBeDefined()
    expect(retriedCenter?.attributes('src')).toBe('https://tile.openstreetmap.org/1/1/0.png')
    await retriedCenter?.trigger('load')
    await flushPromises()
    const selectCenter = wrapper.get('.map-picker-actions button')
    expect(selectCenter.attributes('disabled')).toBeUndefined()
    await selectCenter.trigger('click')
    expect(wrapper.emitted('select-point')).toHaveLength(1)
    expect(wrapper.get('a.map-attribution').attributes('href')).toBe('https://www.openstreetmap.org/copyright')
    expect(wrapper.text()).toContain('OpenStreetMap receives the viewed tile area')
    wrapper.unmount()
    expect(lastObserver?.disconnect).toHaveBeenCalledOnce()
  })

  it('does not put airfield identity or point coordinates in tile URLs', async () => {
    vi.stubGlobal('ResizeObserver', TestResizeObserver)
    vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(function (this: HTMLElement) {
      if (this.classList.contains('map-viewport')) {
        return { x: 0, y: 0, left: 0, top: 0, right: 500, bottom: 300, width: 500, height: 300,
          toJSON: () => ({}) } as DOMRect
      }
      return originalGetBoundingClientRect.call(this)
    })
    const wrapper = mount(AirfieldMap, {
      props: { points: [{ id: 901, name: 'Private Synthetic Field', latitude: 40.1, longitude: -71.2 }] },
    })
    await flushPromises()
    const urls = wrapper.findAll('img.map-tile').map((tile) => tile.attributes('src') ?? '')
    expect(urls.length).toBeGreaterThan(0)
    expect(urls.every((url) => /^https:\/\/tile\.openstreetmap\.org\/\d{1,2}\/\d+\/\d+\.png$/u.test(url))).toBe(true)
    expect(urls.every((url) => !url.includes('901') && !url.includes('Private')
      && !url.includes('40.1') && !url.includes('-71.2'))).toBe(true)
    wrapper.unmount()
  })

  it('ignores deferred tile completions and resize after disposal without launching more imagery', async () => {
    vi.stubGlobal('ResizeObserver', TestResizeObserver)
    vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockReturnValue({
      x: 0, y: 0, left: 0, top: 0, right: 500, bottom: 300, width: 500, height: 300,
      toJSON: () => ({}),
    } as DOMRect)
    const wrapper = mount(AirfieldMap, { props: { picker: true }, attachTo: document.body })
    await flushPromises()
    const tiles = wrapper.findAll('img.map-tile').map((tile) => tile.element)
    expect(tiles.length).toBeGreaterThan(1)
    const state = wrapper.get('.map-state').element
    const before = state.textContent
    const setAttribute = vi.spyOn(Element.prototype, 'setAttribute')
    wrapper.unmount()
    const calls = setAttribute.mock.calls.length
    tiles[0].dispatchEvent(new Event('load'))
    tiles[1].dispatchEvent(new Event('error'))
    resizeCallback?.([], {} as ResizeObserver)
    await flushPromises()
    expect(state.textContent).toBe(before)
    expect(setAttribute.mock.calls.slice(calls).filter(([name]) => name === 'src')).toHaveLength(0)
    expect(wrapper.emitted('select-point')).toBeUndefined()
    expect(lastObserver?.disconnect).toHaveBeenCalledOnce()
    setAttribute.mockRestore()
  })

  it('updates projected marker positions on viewport resize and removes the window listener on disposal', async () => {
    vi.stubGlobal('ResizeObserver', TestResizeObserver)
    let width = 500
    vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(() => ({
      x: 0, y: 0, left: 0, top: 0, right: width, bottom: 300, width, height: 300,
      toJSON: () => ({}),
    }) as DOMRect)
    const removeListener = vi.spyOn(window, 'removeEventListener')
    const wrapper = mount(AirfieldMap, {
      props: { candidate: { latitude: 20, longitude: 0 }, picker: true },
    })
    await flushPromises()
    expect(wrapper.get('.map-candidate').attributes('style')).toContain('left: 250px')
    width = 700
    window.dispatchEvent(new Event('resize'))
    await flushPromises()
    expect(wrapper.get('.map-candidate').attributes('style')).toContain('left: 350px')
    wrapper.unmount()
    expect(removeListener).toHaveBeenCalledWith('resize', expect.any(Function))
    removeListener.mockRestore()
  })
})
