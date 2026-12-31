<template>
  <div class="page-enter search-page">
    <header class="page-heading">
      <div>
        <span class="eyebrow">FLIGHT OPERATIONS / SEARCH</span>
        <h1>Search</h1>
        <p>Search readable pilots, models, airfields, flights, and batteries.</p>
      </div>
    </header>

    <form class="filter-row search-page-form" role="search" aria-label="Search FlightLog"
      @submit.prevent="submitPageSearch">
      <label class="field-label search-page-label" for="global-search-page-input">Search FlightLog</label>
      <input id="global-search-page-input" v-model="searchInput" class="filter-input search-page-input"
        type="text" placeholder="Search FlightLog" />
      <button class="button button-primary search-page-submit" type="submit">Search</button>
    </form>

    <p v-if="!activeQuery" class="search-prompt inline-state" role="status">Enter a search term.</p>
    <template v-else>
      <p v-if="busy" class="search-loading inline-state" role="status">Loading search results…</p>
      <div v-else-if="error" class="search-error inline-state state-error" role="alert">
        <p>{{ error }}</p>
        <button class="button button-secondary" type="button" @click="retrySearch">Retry</button>
      </div>
      <template v-else-if="results">
        <p class="search-note">Showing up to 10 matches per group.</p>
        <p v-if="allGroupsEmpty" class="search-empty inline-state" role="status">No results match your search.</p>
        <template v-else>
          <section v-for="group in visibleGroups" :key="group.key" class="search-group"
            :aria-labelledby="`search-group-${group.key}`">
            <div class="section-band">
              <h2 :id="`search-group-${group.key}`">{{ group.title }}</h2>
            </div>
            <ul class="search-result-list">
              <li v-for="item in group.items" :key="`${group.key}-${item.id}`" class="search-result-item">
                <RouterLink class="search-result-link" :to="{ name: group.route, params: { id: item.id } }">
                  <span class="search-result-label">{{ item.label }}</span>
                  <span v-if="hasContext(item.context)" class="search-result-context">{{ item.context }}</span>
                </RouterLink>
              </li>
            </ul>
          </section>
        </template>
      </template>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ApiError } from '../../api/client'
import type { SearchResponse } from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'

const groups = [
  { key: 'pilots', title: 'Pilots', route: 'pilot-detail' },
  { key: 'models', title: 'Models', route: 'model-detail' },
  { key: 'airfields', title: 'Airfields', route: 'airfield-detail' },
  { key: 'flights', title: 'Flights', route: 'flight-detail' },
  { key: 'batteries', title: 'Batteries', route: 'battery-detail' },
] as const

const route = useRoute()
const router = useRouter()
const searchInput = ref('')
const activeQuery = ref('')
const results = ref<SearchResponse | null>(null)
const busy = ref(false)
const error = ref('')
let generation = 0
let active = true

function routeQuery(): string {
  const raw = route.query.q
  return typeof raw === 'string' ? raw.trim() : ''
}

function cancelSearch(): void {
  generation++
  busy.value = false
  error.value = ''
  results.value = null
}

async function load(query: string): Promise<void> {
  const requestGeneration = ++generation
  const isCurrent = () => active && requestGeneration === generation && activeQuery.value === query
  busy.value = true
  error.value = ''
  results.value = null
  try {
    const response = await flightlogApi.search.query(query)
    if (!isCurrent()) return
    results.value = response
  } catch (cause) {
    if (!isCurrent()) return
    error.value = cause instanceof ApiError ? cause.message : 'Unable to search records.'
  } finally {
    if (active && requestGeneration === generation) busy.value = false
  }
}

function applyRouteQuery(): void {
  const next = routeQuery()
  searchInput.value = next
  if (next === activeQuery.value) return
  activeQuery.value = next
  if (next === '') {
    cancelSearch()
    return
  }
  void load(next)
}

function submitPageSearch(): void {
  const next = searchInput.value.trim()
  searchInput.value = next
  const current = activeQuery.value
  if (next === '') {
    if (current !== '') {
      cancelSearch()
      activeQuery.value = ''
    } else {
      cancelSearch()
    }
    void router.replace({ query: {} })
    return
  }
  void router.replace({ query: { q: next } })
  if (next === current) {
    void load(next)
  }
}

function retrySearch(): void {
  if (activeQuery.value === '') return
  void load(activeQuery.value)
}

function hasContext(context: string): boolean {
  return typeof context === 'string' && context.trim().length > 0
}

const visibleGroups = computed(() => {
  const value = results.value
  if (!value) return []
  return groups
    .map((group) => ({ ...group, items: value[group.key] }))
    .filter((group) => group.items.length > 0)
})

const allGroupsEmpty = computed(() => {
  const value = results.value
  if (!value) return false
  return groups.every((group) => value[group.key].length === 0)
})

onMounted(() => {
  applyRouteQuery()
})

onBeforeUnmount(() => {
  active = false
  generation++
})

watch(() => route.query.q, () => {
  applyRouteQuery()
})
</script>

<style scoped>
.search-page { min-width: 0; }
.search-page-form { align-items: center; gap: 8px; margin-bottom: 18px; min-width: 0; }
.search-page-label { white-space: nowrap; }
.search-page-input { flex: 1 1 220px; min-width: 0; }
.search-page-submit { flex: 0 0 auto; }
.search-prompt, .search-loading, .search-empty { margin: 0; color: var(--c-7d8980); font-size: 12px; }
.search-error { display: flex; flex-wrap: wrap; align-items: center; gap: 12px; margin: 0 0 14px; padding: 12px 14px; color: var(--c-a34938); background: var(--surface); border: 1px solid var(--c-dfe4dc); border-radius: 4px; font-size: 12px; }
.search-error p { margin: 0; }
.search-note { margin: 0 0 14px; color: var(--c-7d8980); font-size: 12px; }
.search-group { display: grid; min-width: 0; gap: 10px; margin-bottom: 22px; }
.search-group h2 { margin: 0; color: var(--c-35443a); font-family: 'Barlow Condensed', sans-serif; font-size: 24px; font-weight: 600; }
.search-result-list { display: grid; gap: 8px; margin: 0; padding: 0; list-style: none; min-width: 0; }
.search-result-item { min-width: 0; }
.search-result-link { display: grid; gap: 3px; padding: 10px 12px; background: var(--surface); border: 1px solid var(--c-dfe4dc); border-radius: 4px; min-width: 0; }
.search-result-link:hover { border-color: var(--c-bdc8be); }
.search-result-label { color: var(--c-2f4637); font-size: 12px; font-weight: 700; overflow-wrap: anywhere; }
.search-result-context { color: var(--c-8b978d); font-size: 11px; overflow-wrap: anywhere; }
@media (max-width: 680px) {
  .search-page-form { align-items: stretch; flex-direction: column; }
  .search-page-input { flex: 0 0 auto; width: 100%; box-sizing: border-box; }
  .search-page-submit { width: 100%; }
}
</style>
