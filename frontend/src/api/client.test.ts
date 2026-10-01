import { afterEach, describe, expect, it, vi } from 'vitest'
import { http } from './client'

describe('http uploads and image downloads', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('sends multipart bodies without forcing a JSON content type', async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response('{"id":1}', { status: 200 }))
    vi.stubGlobal('fetch', fetchMock)
    const body = new FormData()
    body.append('file', new File(['x'], 'a.png', { type: 'image/png' }))

    await http.upload('/api/models/1/image', body)

    const [path, init] = fetchMock.mock.calls[0]
    expect(path).toBe('/api/models/1/image')
    expect(init.method).toBe('PUT')
    expect(init.body).toBe(body)
    expect((init.headers as Headers).has('Content-Type')).toBe(false)
  })

  it('requests images as blobs and reports API errors', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response(new Blob(['png'], { type: 'image/png' }), { status: 200 }))
      .mockResolvedValueOnce(new Response('{"message":"Model not found"}', { status: 404 }))
    vi.stubGlobal('fetch', fetchMock)

    expect(await http.blob('/api/models/1/image')).toBeInstanceOf(Blob)
    expect((fetchMock.mock.calls[0][1].headers as Headers).get('Accept')).toBe('image/*')
    await expect(http.blob('/api/models/2/image')).rejects.toMatchObject({ status: 404, message: 'Model not found' })
  })
})
