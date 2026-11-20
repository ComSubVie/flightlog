import type { PageResponse } from '../../api/types'

export async function fetchAllPages<T>(
  loadPage: (page: number) => Promise<PageResponse<T>>,
): Promise<T[]> {
  const first = await loadPage(0)
  const content = [...first.content]
  for (let page = 1; page < first.totalPages; page++) {
    content.push(...(await loadPage(page)).content)
  }
  return content
}
