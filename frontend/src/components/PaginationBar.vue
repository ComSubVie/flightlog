<template>
  <div ref="pagerRoot" class="pager" aria-label="Pagination">
    <span>PAGE {{ page + 1 }} OF {{ Math.max(totalPages, 1) }} <span class="pager-total">· {{ totalElements }} RECORDS</span></span>
    <div v-if="pageItems.length > 0" class="pager-pages" role="group" aria-label="Page numbers">
      <template v-for="item in pageItems" :key="item.key">
        <span v-if="item.type === 'ellipsis'" class="pager-ellipsis" aria-hidden="true">…</span>
        <button v-else-if="item.page === currentPage" class="pager-page pager-page-current" type="button"
          :aria-label="`Page ${item.page}`" aria-current="page" disabled>{{ item.page }}</button>
        <button v-else class="pager-page" type="button" :aria-label="`Page ${item.page}`"
          @click="selectPage(item.page - 1)">{{ item.page }}</button>
      </template>
    </div>
    <div class="pager-actions">
      <button class="icon-button" type="button" aria-label="Previous page" :disabled="page <= 0" @click="$emit('change', page - 1)">
        <ChevronLeft :size="17" />
      </button>
      <button class="icon-button" type="button" aria-label="Next page" :disabled="page + 1 >= totalPages" @click="$emit('change', page + 1)">
        <ChevronRight :size="17" />
      </button>
    </div>
  </div>
</template>

<script lang="ts">
type PagerFocusIntent = { page: number; expiresAt: number }
let pagerFocusIntent: PagerFocusIntent | null = null
let pagerFocusTimer: ReturnType<typeof setTimeout> | null = null

function pagerFocusTarget(root: Element): HTMLElement | null {
  return root.querySelector<HTMLElement>(
    '.pager-actions button:not(:disabled), .pager-pages button:not(:disabled)',
  )
}

function pagerFocusStep(): void {
  pagerFocusTimer = null
  const intent = pagerFocusIntent
  if (!intent) return
  if (Date.now() >= intent.expiresAt) {
    pagerFocusIntent = null
    return
  }
  const active = document.activeElement
  if (
    active instanceof HTMLElement
    && active !== document.body
    && active !== document.documentElement
    && !active.closest('.pager')
  ) {
    pagerFocusIntent = null
    return
  }
  const currentLabel = `Page ${intent.page + 1}`
  const root = [...document.querySelectorAll('.pager')].find((pager) =>
    pager.querySelector('.pager-pages button[aria-current="page"]')?.getAttribute('aria-label')
      === currentLabel)
  if (root && !(active instanceof HTMLElement && root.contains(active))) {
    pagerFocusTarget(root)?.focus()
  }
  pagerFocusTimer = setTimeout(pagerFocusStep, 50)
}

function requestPagerFocusRestore(page: number): void {
  pagerFocusIntent = { page, expiresAt: Date.now() + 3000 }
  if (pagerFocusTimer === null) pagerFocusTimer = setTimeout(pagerFocusStep, 0)
}
</script>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ChevronLeft, ChevronRight } from '@lucide/vue'

const props = defineProps<{ page: number; totalPages: number; totalElements: number }>()
const emit = defineEmits<{ change: [page: number] }>()
const pagerRoot = ref<HTMLElement | null>(null)

function selectPage(target: number): void {
  if (pagerRoot.value?.isConnected) requestPagerFocusRestore(target)
  emit('change', target)
}

type PageItem =
  | { type: 'page'; page: number; key: string }
  | { type: 'ellipsis'; key: string }

const currentPage = computed(() => Math.min(Math.max(props.page + 1, 1), Math.max(props.totalPages, 1)))

const pageItems = computed<PageItem[]>(() => {
  const total = props.totalPages
  if (total <= 1) return []
  let numbers: number[]
  if (total <= 7) {
    numbers = Array.from({ length: total }, (_, index) => index + 1)
  } else {
    const start = Math.max(1, currentPage.value - 2)
    const end = Math.min(total, currentPage.value + 2)
    const pages = new Set<number>([1, total])
    for (let value = start; value <= end; value += 1) pages.add(value)
    numbers = [...pages].sort((left, right) => left - right)
  }
  const items: PageItem[] = []
  numbers.forEach((value, index) => {
    const previous = numbers[index - 1]
    if (previous !== undefined && value - previous > 1) {
      items.push({ type: 'ellipsis', key: `ellipsis-${previous}-${value}` })
    }
    items.push({ type: 'page', page: value, key: `page-${value}` })
  })
  return items
})
</script>

<style scoped>
.pager-total { color: var(--c-a3ada5); }
:global(.table-scroll:has(~ .pager)) { position: relative; }
.pager-pages { display: flex; min-width: 0; flex-wrap: wrap; align-items: center; justify-content: center; gap: 4px; }
.pager-page { display: inline-grid; min-width: 26px; height: 30px; padding: 0 6px; place-items: center; color: var(--c-596b5e); background: var(--surface); border: 1px solid var(--c-e0e5de); border-radius: 4px; font-family: inherit; font-size: 10px; line-height: 1; cursor: pointer; }
.pager-page:hover { color: var(--c-25322b); border-color: var(--c-b6c2b8); }
.pager-page-current,
.pager-page-current:hover { color: var(--inverse-text); background: var(--c-24352d); border-color: var(--c-24352d); cursor: default; }
.pager-ellipsis { display: inline-grid; min-width: 18px; height: 30px; place-items: center; color: var(--c-869189); }
</style>