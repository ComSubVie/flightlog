import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useAuthStore } from '../stores/auth'

declare module 'vue-router' {
  interface RouteMeta {
    public?: boolean
    admin?: boolean
    resource?: string
  }
}

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('../features/auth/AuthView.vue'),
    meta: { public: true },
  },
  {
    path: '/register',
    name: 'register',
    component: () => import('../features/auth/AuthView.vue'),
    meta: { public: true },
  },
  {
    path: '/',
    component: () => import('../layouts/AppLayout.vue'),
    children: [
      { path: '', name: 'dashboard', component: () => import('../features/dashboard/DashboardView.vue') },
      { path: 'search', name: 'search', component: () => import('../features/search/SearchView.vue') },
      { path: 'pilots', name: 'pilots', component: () => import('../features/resources/ResourceListView.vue'), meta: { resource: 'pilots' } },
      { path: 'pilots/:id', name: 'pilot-detail', component: () => import('../features/resources/ResourceDetailView.vue'), meta: { resource: 'pilots' } },
      { path: 'models', name: 'models', component: () => import('../features/resources/ResourceListView.vue'), meta: { resource: 'models' } },
      { path: 'models/:id', name: 'model-detail', component: () => import('../features/resources/ResourceDetailView.vue'), meta: { resource: 'models' } },
      { path: 'airfields', name: 'airfields', component: () => import('../features/resources/ResourceListView.vue'), meta: { resource: 'airfields' } },
      { path: 'airfields/:id', name: 'airfield-detail', component: () => import('../features/resources/ResourceDetailView.vue'), meta: { resource: 'airfields' } },
      { path: 'flights', name: 'flights', component: () => import('../features/resources/ResourceListView.vue'), meta: { resource: 'flights' } },
      { path: 'flights/:id', name: 'flight-detail', component: () => import('../features/resources/ResourceDetailView.vue'), meta: { resource: 'flights' } },
      { path: 'calendar', name: 'calendar', component: () => import('../features/calendar/CalendarView.vue') },
      { path: 'batteries', name: 'batteries', component: () => import('../features/resources/ResourceListView.vue'), meta: { resource: 'batteries' } },
      { path: 'batteries/:id', name: 'battery-detail', component: () => import('../features/resources/ResourceDetailView.vue'), meta: { resource: 'batteries' } },
      { path: 'statistics', name: 'statistics', component: () => import('../features/statistics/StatisticsView.vue') },
      { path: 'users', name: 'users', component: () => import('../features/users/UserManagementView.vue'), meta: { admin: true } },
      { path: 'data-transfer', name: 'data-transfer', component: () => import('../features/dataTransfer/DataTransferView.vue') },
      { path: 'preferences', name: 'preferences', component: () => import('../features/preferences/PreferencesView.vue') },
    ],
  },
]

export const router = createRouter({ history: createWebHistory(), routes })

router.beforeEach((to) => {
  const auth = useAuthStore()
  auth.restore()
  if (to.meta.public) return auth.isAuthenticated ? { name: 'dashboard' } : true
  if (!auth.isAuthenticated) return { name: 'login', query: { redirect: to.fullPath } }
  if (to.meta.admin && !auth.hasRole('ADMIN')) return { name: 'dashboard' }
  return true
})