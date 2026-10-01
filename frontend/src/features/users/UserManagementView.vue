<template>
  <div class="page-enter">
    <header class="page-heading">
      <div><span class="eyebrow">ADMINISTRATION / ACCESS</span><h1>Users & access</h1>
        <p>Manage account roles and assign pilot managers to club profiles.</p></div>
    </header>

    <AsyncState :busy="busy" :error="error" :empty="users.length === 0" empty-title="No user accounts"
      empty-message="Registered club accounts will appear here." @retry="load">
      <section class="admin-section">
        <div class="section-band"><div><span>ACCOUNTS / ROLE CONTROL</span><h2>Member accounts</h2></div><span>{{ userTotal }} USERS</span></div>
        <div class="table-shell">
          <div class="table-scroll">
            <table class="data-table">
              <thead><tr><th>MEMBER</th><th>ACCOUNT ID</th><th>ROLE</th><th>ACCESS</th></tr></thead>
              <tbody>
                <tr v-for="user in users" :key="user.id">
                  <td><span class="table-primary">{{ user.username }}</span></td>
                  <td><span class="mono">{{ String(user.id).padStart(4, '0') }}</span></td>
                  <td><span class="status-chip" :class="roleClass(user.role)">{{ user.role }}</span></td>
                  <td><select :value="user.role" class="filter-select role-select" :aria-label="`Change role for ${user.username}`" :disabled="savingUserId === user.id" @change="changeRole(user.id, $event)">
                    <option v-for="role in roles" :key="role" :value="role">{{ role }}</option>
                  </select></td>
                </tr>
              </tbody>
            </table>
          </div>
          <PaginationBar :page="userPage" :total-pages="userPages" :total-elements="userTotal" @change="changeUserPage" />
        </div>
      </section>

      <section class="admin-section">
        <div class="section-band"><div><span>PILOT PROFILES / ASSIGNMENTS</span><h2>Manager assignments</h2></div><span>{{ pilotTotal }} PROFILES</span></div>
        <div class="assignment-list">
          <article v-for="pilot in pilots" :key="pilot.id" class="assignment-row">
            <div class="assignment-pilot"><span class="pilot-monogram">{{ pilot.name?.slice(0, 1).toUpperCase() }}</span>
              <div><strong>{{ pilot.name }}</strong><small>{{ pilot.registration || 'No registration' }}</small></div></div>
            <div class="assigned-managers">
              <span v-for="managerId in pilot.managerIds" :key="managerId" class="manager-tag">
                {{ usernameById.get(managerId) ?? `User #${managerId}` }}
                <button class="icon-button" type="button" :aria-label="`Remove ${usernameById.get(managerId) ?? 'manager'}`" @click="removeManager(pilot, managerId)"><X :size="13" /></button>
              </span>
              <span v-if="!pilot.managerIds?.length" class="unassigned-mark">UNASSIGNED</span>
            </div>
            <div class="assign-control">
              <select v-model.number="selectedManagers[pilot.id ?? 0]" class="filter-select" :aria-label="`Select manager for ${pilot.name}`">
                <option :value="0" disabled>Add manager</option>
                <option v-for="user in eligibleManagers(pilot)" :key="user.id" :value="user.id">{{ user.username }}</option>
              </select>
              <button class="icon-button assign-button" type="button" :disabled="!selectedManagers[pilot.id ?? 0]" :aria-label="`Assign manager to ${pilot.name}`" @click="addManager(pilot)"><UserPlus :size="16" /></button>
            </div>
          </article>
          <div v-if="pilots.length === 0" class="empty-state"><strong>No pilot profiles on this page</strong>Use the pilots register to create one.</div>
        </div>
        <PaginationBar :page="pilotPage" :total-pages="pilotPages" :total-elements="pilotTotal" @change="changePilotPage" />
      </section>
      <p v-if="actionError" class="inline-error" role="alert"><CircleAlert :size="16" /> {{ actionError }}</p>
    </AsyncState>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { CircleAlert, UserPlus, X } from '@lucide/vue'
import AsyncState from '../../components/AsyncState.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import { ApiError } from '../../api/client'
import type { PilotResponse, UserResponse, UserRole } from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'

const roles: UserRole[] = ['ADMIN', 'PILOT', 'VIEWER']
const users = ref<UserResponse[]>([])
const pilots = ref<PilotResponse[]>([])
const userPage = ref(0)
const userPages = ref(0)
const userTotal = ref(0)
const pilotPage = ref(0)
const pilotPages = ref(0)
const pilotTotal = ref(0)
const selectedManagers = reactive<Record<number, number>>({})
const busy = ref(true)
const error = ref('')
const actionError = ref('')
const savingUserId = ref<number | null>(null)
const usernameById = computed(() => new Map(users.value.map((user) => [user.id ?? 0, user.username ?? 'Unknown user'])))

async function load(): Promise<void> {
  busy.value = true
  error.value = ''
  try {
    const [userResult, pilotResult] = await Promise.all([
      flightlogApi.users.list(userPage.value), flightlogApi.pilots.list(pilotPage.value),
    ])
    users.value = userResult.content
    pilots.value = pilotResult.content
    userPages.value = userResult.totalPages
    userTotal.value = userResult.totalElements
    pilotPages.value = pilotResult.totalPages
    pilotTotal.value = pilotResult.totalElements
    pilots.value.forEach((pilot) => {
      if (pilot.id !== undefined && selectedManagers[pilot.id] === undefined) selectedManagers[pilot.id] = 0
    })
  } catch (cause) {
    error.value = cause instanceof ApiError ? cause.message : 'Unable to load user and pilot records.'
  } finally {
    busy.value = false
  }
}

function eligibleManagers(pilot: PilotResponse): UserResponse[] {
  return users.value.filter((user) => user.role === 'PILOT' && !pilot.managerIds?.includes(user.id ?? -1))
}

function roleClass(role?: string): string {
  if (role === 'ADMIN') return 'status-warning'
  if (role === 'VIEWER') return 'status-neutral'
  return ''
}

async function changeRole(userId: number | undefined, event: Event): Promise<void> {
  if (userId === undefined) return
  savingUserId.value = userId
  actionError.value = ''
  const role = (event.target as HTMLSelectElement).value as UserRole
  try {
    await flightlogApi.users.changeRole(userId, { role })
    await load()
  } catch (cause) {
    actionError.value = cause instanceof ApiError ? cause.message : 'Unable to change account role.'
    await load()
  } finally {
    savingUserId.value = null
  }
}

async function addManager(pilot: PilotResponse): Promise<void> {
  const pilotId = pilot.id
  const userId = pilotId === undefined ? 0 : selectedManagers[pilotId]
  if (!pilotId || !userId) return
  actionError.value = ''
  try {
    await flightlogApi.pilots.addManager(pilotId, { userId })
    selectedManagers[pilotId] = 0
    await load()
  } catch (cause) {
    actionError.value = cause instanceof ApiError ? cause.message : 'Unable to assign this manager.'
  }
}

async function removeManager(pilot: PilotResponse, userId: number): Promise<void> {
  if (!pilot.id) return
  actionError.value = ''
  try {
    await flightlogApi.pilots.removeManager(pilot.id, userId)
    await load()
  } catch (cause) {
    actionError.value = cause instanceof ApiError ? cause.message : 'Unable to remove this manager.'
  }
}

function changeUserPage(page: number): void { userPage.value = page; load() }
function changePilotPage(page: number): void { pilotPage.value = page; load() }
onMounted(load)
</script>

<style scoped>
.admin-section { margin-bottom: 28px; }
.admin-section .section-band { margin: 0 0 11px; }
.admin-section .section-band h2 { margin-top: 5px; }
.role-select { min-width: 125px; }
.assignment-list { overflow: hidden; background: #fff; border: 1px solid #dfe4dc; border-radius: 5px; }
.assignment-row { display: grid; grid-template-columns: minmax(170px, 1.1fr) minmax(170px, 1fr) minmax(185px, .9fr); align-items: center; gap: 15px; min-height: 69px; padding: 10px 15px; border-bottom: 1px solid #edf0ec; }
.assignment-row:last-child { border-bottom: 0; }
.assignment-pilot { display: flex; min-width: 0; align-items: center; gap: 10px; }
.pilot-monogram { display: grid; width: 32px; height: 32px; flex: 0 0 32px; place-items: center; color: #48614d; background: #e9efe7; border-radius: 50%; font-family: 'DM Mono', monospace; font-size: 12px; }
.assignment-pilot div { display: grid; min-width: 0; gap: 3px; }
.assignment-pilot strong { overflow: hidden; color: #3c4a40; font-size: 11px; text-overflow: ellipsis; white-space: nowrap; }
.assignment-pilot small { color: #99a49b; font-size: 9px; }
.assigned-managers { display: flex; flex-wrap: wrap; gap: 6px; }
.assigned-managers .manager-tag { display: inline-flex; align-items: center; gap: 3px; padding: 1px 3px 1px 8px; color: #617367; background: #f0f3ee; border: 1px solid #e1e8df; border-radius: 4px; font-size: 9px; }
.manager-tag .icon-button { width: 23px; height: 23px; color: #8b998f; }
.unassigned-mark { color: #a98151; font-family: 'DM Mono', monospace; font-size: 8px; }
.assign-control { display: flex; justify-content: flex-end; gap: 5px; }
.assign-control select { min-width: 0; flex: 1; }
.assign-button { color: #58745e; border: 1px solid #dfe4dc; }
.assign-button:hover { color: #35483a; background: #edf2eb; }
.assign-button:disabled { color: #b9c2bb; cursor: default; }
@media (max-width: 780px) { .assignment-row { grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 10px; } .assignment-pilot { grid-column: 1 / -1; } .assign-control { grid-column: 1 / -1; } }
</style>