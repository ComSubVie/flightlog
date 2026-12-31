<template>
  <div class="workspace-frame">
    <button v-if="menuOpen" class="mobile-scrim" aria-label="Close navigation" @click="menuOpen = false" />
    <aside class="sidebar" :class="{ 'sidebar-open': menuOpen }">
      <RouterLink class="brand-lockup" to="/" @click="menuOpen = false">
        <span class="brand-mark"><Plane :size="19" :stroke-width="2.3" /></span>
        <span class="brand-name">Flight<span>Log</span></span>
      </RouterLink>

      <div class="club-label"><span class="signal-dot" /> FLIGHT OPERATIONS</div>
      <nav class="primary-nav" aria-label="Main navigation">
        <RouterLink class="nav-link" :to="{ name: 'dashboard' }" @click="menuOpen = false">
          <LayoutDashboard :size="18" /> <span>Overview</span>
        </RouterLink>
        <RouterLink class="nav-link" :to="{ name: 'search' }" @click="menuOpen = false">
          <Search :size="18" /> <span>Search</span>
        </RouterLink>
        <div class="nav-group-label">FLIGHT LOG</div>
        <RouterLink v-for="item in resourceLinks" :key="item.name" class="nav-link" :to="{ name: item.name }"
          @click="menuOpen = false">
          <component :is="item.icon" :size="18" /> <span>{{ item.label }}</span>
        </RouterLink>
        <div class="nav-group-label nav-group-spaced">ADMINISTRATION</div>
        <RouterLink v-if="auth.hasRole('ADMIN')" class="nav-link" :to="{ name: 'users' }" @click="menuOpen = false">
          <UsersRound :size="18" /> <span>Users & access</span>
        </RouterLink>
        <RouterLink class="nav-link" :to="{ name: 'data-transfer' }" @click="menuOpen = false">
          <Download :size="18" /> <span>Data transfer</span>
        </RouterLink>
        <RouterLink class="nav-link" to="/preferences" @click="menuOpen = false">
          <Settings :size="18" /> <span>Preferences</span>
        </RouterLink>
      </nav>

      <div class="sidebar-footer">
        <div class="account-avatar">{{ initials }}</div>
        <div class="account-copy">
          <strong>{{ auth.username }}</strong>
          <span>{{ auth.role }}</span>
        </div>
        <button class="icon-button account-logout" aria-label="Sign out" title="Sign out" @click="signOut">
          <LogOut :size="17" />
        </button>
      </div>
      <div
        class="mt-2 truncate px-1 pb-1 font-mono text-[10px] text-[#9aab9e]"
        role="note"
        :aria-label="`${buildMetadataLabel}: ${buildMetadata.value}`"
        :title="`${buildMetadataLabel}: ${buildMetadata.value}`"
        data-testid="build-metadata"
      >
        {{ buildMetadataLabel }}: <span>{{ buildMetadata.value }}</span>
      </div>
    </aside>

    <div class="workspace-main">
      <header class="topbar">
        <button class="icon-button mobile-menu-button" aria-label="Open navigation" @click="menuOpen = true">
          <Menu :size="20" />
        </button>
        <div class="breadcrumbs"><span>FlightLog</span><span class="crumb-slash">/</span><strong>{{ pageLabel }}</strong></div>
        <form class="topbar-search" role="search" aria-label="Global search" @submit.prevent="submitGlobalSearch">
          <label class="sr-only" for="global-search-input">Search FlightLog</label>
          <input id="global-search-input" v-model="globalSearchInput" class="filter-input topbar-search-input"
            type="text" placeholder="Search FlightLog" />
          <button class="button button-secondary topbar-search-submit" type="submit">Search</button>
        </form>
        <div class="topbar-right">
          <span class="live-status"><span class="signal-dot" /> ALL SYSTEMS READY</span>
          <span class="topbar-date">{{ today }}</span>
        </div>
      </header>
      <main class="workspace-content">
        <div v-if="auth.expired" class="session-notice" role="alert">
          <span>Your session expired. Sign in to continue.</span>
          <RouterLink to="/login">Sign in</RouterLink>
        </div>
        <RouterView v-slot="{ Component, route }">
          <!-- Statistics, Calendar, and Search load state from the route query, so a query change must keep the mounted view. -->
          <component :is="Component" :key="route.name === 'statistics' || route.name === 'calendar' || route.name === 'search' ? route.path : route.fullPath" />
        </RouterView>
      </main>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'
import {
  BatteryCharging,
  CalendarDays,
  ChartColumn,
  Download,
  LayoutDashboard,
  LogOut,
  MapPinned,
  Menu,
  Plane,
  Search,
  Settings,
  UsersRound,
  Wrench,
} from '@lucide/vue'
import { useAuthStore } from '../stores/auth'
import { usePreferencesStore } from '../stores/preferences'
import { buildMetadata } from '../buildMetadata'

const auth = useAuthStore()
const preferences = usePreferencesStore()
const buildMetadataLabel = computed(() => (buildMetadata.kind === 'version' ? 'Version' : 'Build'))
const route = useRoute()
const router = useRouter()
const menuOpen = ref(false)
const globalSearchInput = ref('')
const resourceLinks = [
  { name: 'pilots', label: 'Pilots', icon: UsersRound },
  { name: 'models', label: 'Models', icon: Plane },
  { name: 'airfields', label: 'Airfields', icon: MapPinned },
  { name: 'flights', label: 'Flights', icon: Wrench },
  { name: 'calendar', label: 'Calendar', icon: CalendarDays },
  { name: 'batteries', label: 'Batteries', icon: BatteryCharging },
  { name: 'statistics', label: 'Statistics', icon: ChartColumn },
]
const labels: Record<string, string> = {
  dashboard: 'Overview', search: 'Search', pilots: 'Pilots', 'pilot-detail': 'Pilot profile', models: 'Models',
  'model-detail': 'Model record', airfields: 'Airfields', 'airfield-detail': 'Airfield record',
  flights: 'Flights', 'flight-detail': 'Flight record', calendar: 'Calendar', batteries: 'Batteries',
  'battery-detail': 'Battery record', statistics: 'Statistics', users: 'Users & access',
  'data-transfer': 'Data transfer', preferences: 'Preferences',
}
const pageLabel = computed(() => labels[String(route.name)] ?? 'Flight operations')
const today = new Intl.DateTimeFormat('en', { weekday: 'short', month: 'short', day: 'numeric' }).format(new Date())
const initials = computed(() => auth.username.slice(0, 2).toUpperCase())

function onSessionExpired(): void {
  auth.clearSession(true)
}

function signOut(): void {
  auth.clearSession()
  router.push({ name: 'login' })
}

function submitGlobalSearch(): void {
  const trimmed = globalSearchInput.value.trim()
  globalSearchInput.value = trimmed
  if (trimmed) {
    router.push({ path: '/search', query: { q: trimmed } })
  } else {
    router.push({ path: '/search' })
  }
}

async function loadPreferences(): Promise<void> {
  await preferences.load()
  preferences.applyTheme()
}

onMounted(() => {
  window.addEventListener('flightlog:session-expired', onSessionExpired)
  void loadPreferences()
})
onBeforeUnmount(() => {
  window.removeEventListener('flightlog:session-expired', onSessionExpired)
  preferences.reset()
})
</script>