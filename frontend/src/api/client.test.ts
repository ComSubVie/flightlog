import { afterEach, describe, expect, it, vi } from 'vitest'
import { http } from './client'

describe('http uploads and image downloads', () => {
  afterEach(() => {
    vi.unstubAllGlobals()
    localStorage.removeItem('flightlog.session')
  })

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
      .mockResolvedValueOnce(new Response(new TextEncoder().encode('png'), { status: 200, headers: { 'Content-Type': 'image/png' } }))
      .mockResolvedValueOnce(new Response('{"message":"Model not found"}', { status: 404 }))
    vi.stubGlobal('fetch', fetchMock)

    const image = await http.blob('/api/models/1/image')
    expect(image.type).toBe('image/png')
    expect(image.size).toBe(3)
    expect((fetchMock.mock.calls[0][1].headers as Headers).get('Accept')).toBe('image/*')
    await expect(http.blob('/api/models/2/image')).rejects.toMatchObject({ status: 404, message: 'Model not found' })
  })

  it('uses shared authenticated JSON download handling and accepts only a safe attachment filename', async () => {
    localStorage.setItem('flightlog.session', JSON.stringify({ token: 'synthetic-browser-token' }))
    const response = new Response('', {
      status: 200,
      headers: { 'Content-Disposition': 'attachment; filename="flightlog-backup-20261117T132200Z.json"' },
    })
    const responseBlob = new Blob(['{"formatVersion":1}'], { type: 'application/json' })
    const readBlob = vi.spyOn(response, 'blob').mockResolvedValue(responseBlob)
    const fetchMock = vi.fn().mockResolvedValue(response)
    vi.stubGlobal('fetch', fetchMock)

    const result = await http.download('/api/data-transfers/backup')

    expect(result.filename).toBe('flightlog-backup-20261117T132200Z.json')
    expect(result.blob).toBe(responseBlob)
    expect(readBlob).toHaveBeenCalledOnce()
    const headers = fetchMock.mock.calls[0][1].headers as Headers
    expect(headers.get('Accept')).toBe('application/json')
    expect(headers.get('Authorization')).toBe('Bearer synthetic-browser-token')
  })

  it('rejects unsafe or missing attachment filenames', async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response('{}', {
      status: 200,
      headers: { 'Content-Disposition': 'attachment; filename="../private.json"' },
    }))
    vi.stubGlobal('fetch', fetchMock)

    await expect(http.download('/api/data-transfers/backup'))
      .rejects.toMatchObject({ message: 'The server did not provide a safe attachment filename.' })
  })
})
