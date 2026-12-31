<template>
  <div class="page-enter">
    <header class="page-heading">
      <div><span class="eyebrow">ADMINISTRATION / ACCESS</span><h1>Users & access</h1>
        <p>Manage account names, login identifiers, roles, and pilot-manager assignments.</p></div>
    </header>

    <AsyncState :busy="busy" :error="error" :empty="users.length === 0" empty-title="No user accounts"
      empty-message="Registered club accounts will appear here." @retry="load">
      <section class="admin-section">
        <div class="section-band"><div><span>ACCOUNTS / ROLE CONTROL</span><h2>Member accounts</h2></div><span>{{ userTotal }} USERS</span></div>
        <div class="table-shell">
          <div class="table-scroll">
            <table class="data-table">
              <thead><tr><th>MEMBER</th><th>ACCOUNT ID</th><th>ROLE</th><th>ACCESS</th><th>ACTIONS</th></tr></thead>
              <tbody>
                <tr v-for="user in users" :key="user.id">
                  <td>
                    <span class="table-primary">{{ user.name }}</span>
                    <span class="table-secondary">{{ user.username }}</span>
                    <span class="table-secondary" :class="{ 'muted-secondary': !user.email }">{{ user.email || 'No email' }}</span>
                  </td>
                  <td><span class="mono">{{ String(user.id).padStart(4, '0') }}</span></td>
                  <td><span class="status-chip" :class="roleClass(user.role)">{{ user.role }}</span></td>
                  <td><select :value="user.role" class="filter-select role-select" :aria-label="`Change role for ${user.username}`" :disabled="savingUserId === user.id" @change="changeRole(user.id, $event)">
                    <option v-for="role in roles" :key="role" :value="role">{{ role }}</option>
                  </select></td>
                  <td class="row-actions">
                    <button class="button button-secondary button-small" type="button" :aria-label="`Edit account ${user.username}`" @click="openEdit(user, $event)"><Pencil :size="14" /> Edit</button>
                    <button class="button button-danger button-small" type="button" :aria-label="`Delete account ${user.username}`" @click="confirmDelete(user, $event)"><Trash2 :size="14" /> Delete</button>
                  </td>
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
            <div class="assignment-pilot"><ModelImage :src="String(pilot.imageUrl ?? '')" :alt="`${pilot.name} image`"
                :version="pilotImageVersion" size="avatar" />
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

    <div v-if="editing" class="modal-backdrop" @keydown.esc="cancelEdit">
      <section class="modal-panel account-editor" role="dialog" aria-modal="true" aria-labelledby="account-editor-title">
        <div class="modal-heading"><div><span class="eyebrow">ACCOUNT / EDIT</span><h2 id="account-editor-title">Edit account</h2></div>
          <button class="icon-button" type="button" aria-label="Close account editor" @click="cancelEdit"><X :size="18" /></button></div>
        <form class="modal-body account-form" novalidate @submit.prevent="saveEdit">
          <label class="field-label" for="edit-name">Name</label>
          <input id="edit-name" v-model.trim="draft.name" class="text-input" :class="{ 'input-invalid': editFieldErrors.name }" maxlength="120" required :aria-invalid="Boolean(editFieldErrors.name)" />
          <span v-if="editFieldErrors.name" class="field-error">{{ editFieldErrors.name }}</span>

          <label class="field-label" for="edit-username">Username</label>
          <input id="edit-username" v-model.trim="draft.username" class="text-input" :class="{ 'input-invalid': editFieldErrors.username }" minlength="3" maxlength="64" required :aria-invalid="Boolean(editFieldErrors.username)" />
          <span v-if="editFieldErrors.username" class="field-error">{{ editFieldErrors.username }}</span>

          <label class="field-label" for="edit-email">Email</label>
          <input id="edit-email" v-model.trim="draft.email" type="email" class="text-input" :class="{ 'input-invalid': editFieldErrors.email }" maxlength="254" placeholder="Leave blank for no email" :aria-invalid="Boolean(editFieldErrors.email)" />
          <span v-if="editFieldErrors.email" class="field-error">{{ editFieldErrors.email }}</span>

          <label class="field-label" for="edit-role">Role</label>
          <select id="edit-role" v-model="draft.role" class="filter-select" aria-label="Edit account role">
            <option v-for="role in roles" :key="role" :value="role">{{ role }}</option>
          </select>
          <span v-if="editFieldErrors.role" class="field-error">{{ editFieldErrors.role }}</span>

          <label class="field-label" for="edit-password">New password</label>
          <input id="edit-password" v-model="draft.password" type="password" class="text-input" :class="{ 'input-invalid': editFieldErrors.password }" autocomplete="new-password" maxlength="100" placeholder="Leave blank to keep the current password" :aria-invalid="Boolean(editFieldErrors.password)" />
          <span v-if="editFieldErrors.password" class="field-error">{{ editFieldErrors.password }}</span>
          <p class="field-hint">Use 8 to 100 characters and at most 72 UTF-8 bytes when changing the password. A blank field leaves the password unchanged.</p>

          <div v-if="editError" class="form-error" role="alert">{{ editError }}</div>
          <div class="modal-actions">
            <button class="button button-secondary" type="button" @click="cancelEdit">Cancel</button>
            <button class="button button-primary" type="submit" :disabled="editSaving"><LoaderCircle v-if="editSaving" class="spin" :size="16" /> Save changes</button>
          </div>
        </form>
      </section>
    </div>

    <div v-if="deleting" class="modal-backdrop" @keydown.esc="cancelDelete">
      <section class="modal-panel account-confirm" role="alertdialog" aria-modal="true" aria-labelledby="delete-title" aria-describedby="delete-description">
        <div class="modal-heading"><div><span class="eyebrow">ACCOUNT / DELETE</span><h2 id="delete-title">Delete account?</h2></div></div>
        <div class="modal-body">
          <p id="delete-description">Delete <strong>{{ deleting.name }}</strong> ({{ deleting.username }})? Pilot profiles, flights, comments, and history are kept; manager assignments are removed. This cannot be undone.</p>
          <div v-if="deleteError" class="form-error" role="alert">{{ deleteError }}</div>
          <div class="modal-actions">
            <button class="button button-secondary" type="button" @click="cancelDelete">Cancel</button>
            <button class="button button-danger" type="button" :disabled="deleteSaving" @click="executeDelete"><LoaderCircle v-if="deleteSaving" class="spin" :size="16" /> Delete account</button>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { CircleAlert, LoaderCircle, Pencil, Trash2, UserPlus, X } from '@lucide/vue'
import AsyncState from '../../components/AsyncState.vue'
import ModelImage from '../../components/ModelImage.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import { ApiError } from '../../api/client'
import type { PilotResponse, UserResponse, UserRole } from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'
import { useAuthStore } from '../../stores/auth'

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
const pilotImageVersion = ref(0)

const auth = useAuthStore()
const router = useRouter()
const editing = ref<UserResponse | null>(null)
const deleting = ref<UserResponse | null>(null)
const draft = reactive({ name: '', username: '', email: '', role: 'PILOT' as UserRole, password: '' })
const editFieldErrors = reactive<Record<string, string>>({})
const editError = ref('')
const deleteError = ref('')
const editSaving = ref(false)
const deleteSaving = ref(false)
let editInvoker: HTMLButtonElement | null = null
let deleteInvoker: HTMLButtonElement | null = null

async function load(): Promise<void> {
  busy.value = true
  error.value = ''
  try {
    const [userResult, pilotResult] = await Promise.all([
      flightlogApi.users.list(userPage.value), flightlogApi.pilots.list(pilotPage.value),
    ])
    users.value = userResult.content
    pilots.value = pilotResult.content
    pilotImageVersion.value++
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

function openEdit(user: UserResponse, event: Event): void {
  editInvoker = event.currentTarget as HTMLButtonElement
  editing.value = user
  draft.name = user.name ?? ''
  draft.username = user.username ?? ''
  draft.email = user.email ?? ''
  draft.role = user.role ?? 'PILOT'
  draft.password = ''
  Object.keys(editFieldErrors).forEach((key) => delete editFieldErrors[key])
  editError.value = ''
  nextTick(() => (document.querySelector('#edit-name') as HTMLInputElement | null)?.focus())
}

function cancelEdit(): void {
  editing.value = null
  editInvoker?.focus()
  editInvoker = null
}

function sessionWillChange(): boolean {
  const original = editing.value
  if (!original) return false
  return draft.username !== (original.username ?? '')
    || draft.email !== (original.email ?? '')
    || draft.role !== (original.role ?? 'PILOT')
    || draft.password.trim().length > 0
}

async function saveEdit(): Promise<void> {
  const user = editing.value
  if (!user?.id) return
  editError.value = ''
  Object.keys(editFieldErrors).forEach((key) => delete editFieldErrors[key])
  if (draft.name.length < 1) editFieldErrors.name = 'Enter a display name.'
  if (!/^[A-Za-z0-9._-]{3,64}$/.test(draft.username)) {
    editFieldErrors.username = 'Use 3 to 64 letters, digits, dots, underscores, or hyphens.'
  }
  if (draft.email && !/^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(draft.email)) {
    editFieldErrors.email = 'Enter a valid email address or leave it blank.'
  }
  if (Object.keys(editFieldErrors).length > 0) return

  editSaving.value = true
  try {
    const changedIdentity = sessionWillChange()
    await flightlogApi.users.update(user.id, {
      name: draft.name, username: draft.username, email: draft.email || null,
      role: draft.role, password: draft.password,
    })
    const selfChanged = auth.session?.userId === user.id && changedIdentity
    editing.value = null
    await load()
    if (selfChanged) {
      auth.clearSession()
      await router.push({ name: 'login' })
    } else {
      editInvoker?.focus()
    }
  } catch (cause) {
    if (cause instanceof ApiError) {
      Object.assign(editFieldErrors, cause.fieldErrors)
      editError.value = cause.message
    } else {
      editError.value = 'Unable to save this account.'
    }
  } finally {
    editSaving.value = false
  }
}

function confirmDelete(user: UserResponse, event: Event): void {
  deleteInvoker = event.currentTarget as HTMLButtonElement
  deleting.value = user
  deleteError.value = ''
  nextTick(() => (document.querySelector('.account-confirm button.button-secondary') as HTMLButtonElement | null)?.focus())
}

function cancelDelete(): void {
  deleting.value = null
  deleteInvoker?.focus()
  deleteInvoker = null
}

async function executeDelete(): Promise<void> {
  const user = deleting.value
  if (!user?.id) return
  deleteSaving.value = true
  deleteError.value = ''
  try {
    await flightlogApi.users.delete(user.id)
    const selfDeleted = auth.session?.userId === user.id
    deleting.value = null
    if (selfDeleted) {
      auth.clearSession()
      await router.push({ name: 'login' })
    } else {
      await load()
      deleteInvoker?.focus()
    }
  } catch (cause) {
    deleteError.value = cause instanceof ApiError ? cause.message : 'Unable to delete this account.'
  } finally {
    deleteSaving.value = false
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
.assignment-list { overflow: hidden; background: var(--surface); border: 1px solid var(--c-dfe4dc); border-radius: 5px; }
.assignment-row { display: grid; grid-template-columns: minmax(170px, 1.1fr) minmax(170px, 1fr) minmax(185px, .9fr); align-items: center; gap: 15px; min-height: 69px; padding: 10px 15px; border-bottom: 1px solid var(--c-edf0ec); }
.assignment-row:last-child { border-bottom: 0; }
.assignment-pilot { display: flex; min-width: 0; align-items: center; gap: 10px; }
.assignment-pilot div { display: grid; min-width: 0; gap: 3px; }
.assignment-pilot strong { overflow: hidden; color: var(--c-3c4a40); font-size: 11px; text-overflow: ellipsis; white-space: nowrap; }
.assignment-pilot small { color: var(--c-99a49b); font-size: 9px; }
.assigned-managers { display: flex; flex-wrap: wrap; gap: 6px; }
.assigned-managers .manager-tag { display: inline-flex; align-items: center; gap: 3px; padding: 1px 3px 1px 8px; color: var(--c-617367); background: var(--c-f0f3ee); border: 1px solid var(--c-e1e8df); border-radius: 4px; font-size: 9px; }
.manager-tag .icon-button { width: 23px; height: 23px; color: var(--c-8b998f); }
.unassigned-mark { color: var(--c-a98151); font-family: 'DM Mono', monospace; font-size: 8px; }
.assign-control { display: flex; justify-content: flex-end; gap: 5px; }
.assign-control select { min-width: 0; flex: 1; }
.assign-button { color: var(--c-58745e); border: 1px solid var(--c-dfe4dc); }
.assign-button:hover { color: var(--c-35483a); background: var(--c-edf2eb); }
.assign-button:disabled { color: var(--c-b9c2bb); cursor: default; }
.table-primary { display: block; }
.muted-secondary { color: var(--c-b3bcb4); }
.row-actions { display: flex; gap: 6px; }
.button-small { min-height: 30px; padding: 0 9px; font-size: 10px; }
.button-danger { color: var(--danger-text); background: var(--danger-bg-strong); }
.button-danger:hover { background: var(--c-9d3f2f); }
.modal-panel.account-editor, .modal-panel.account-confirm { width: min(520px, 100%); }
.modal-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 10px; padding: 18px 22px 0; }
.modal-heading h2 { margin-top: 4px; }
.account-form { display: grid; }
.account-form .field-label { margin-top: 2px; }
.text-input { min-height: 40px; padding: 0 11px; color: var(--c-39483e); background: var(--surface); border: 1px solid var(--c-d7ddd4); border-radius: 4px; font-size: 12px; }
.text-input.input-invalid { border-color: var(--c-cf6a55); background: var(--c-fff6f3); }
.input-invalid { border-color: var(--c-cf6a55); }
.modal-actions { display: flex; justify-content: flex-end; gap: 8px; margin-top: 4px; }
@media (max-width: 780px) { .assignment-row { grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 10px; } .assignment-pilot { grid-column: 1 / -1; } .assign-control { grid-column: 1 / -1; } }
</style>