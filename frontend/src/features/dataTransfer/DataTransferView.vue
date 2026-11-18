<template>
  <section class="page-enter data-transfer-view" aria-labelledby="data-transfer-title">
    <header class="page-heading">
      <div>
        <p class="eyebrow">ADMINISTRATION</p>
        <h1 id="data-transfer-title" ref="heading">Data transfer</h1>
        <p class="page-description">Download a complete JSON backup or preview a merge or replacement from a backup or legacy seed file.</p>
      </div>
    </header>

    <section class="section-card backup-warning" aria-labelledby="backup-warning-title">
      <div>
        <h2 id="backup-warning-title">Sensitive backup file</h2>
        <p>This download contains stored password hashes and private history. Keep it secure and delete it when it is no longer needed.</p>
        <p>Complete JSON snapshot, format version {{ BACKUP_FORMAT_VERSION }}. Versioned backups and legacy seed files can both be previewed and merged.</p>
      </div>
      <button class="button-primary" type="button" :disabled="loading || mergeBusy" @click="downloadBackup">
        <span>{{ loading ? 'Preparing download…' : 'Download JSON backup' }}</span>
      </button>
    </section>

    <p v-if="loading" class="inline-state" role="status" aria-live="polite">
      Preparing a complete backup. This may take a moment.
    </p>
    <div v-else-if="error && !mergeBusy" class="inline-state state-error" role="alert">
      {{ error }}
      <button class="button-secondary" type="button" @click="downloadBackup">Retry download</button>
    </div>
    <p v-else-if="success" class="inline-state state-success" role="status" aria-live="polite">
      Backup download started: <strong>{{ success }}</strong>
    </p>

    <section class="section-card legacy-import" aria-labelledby="legacy-import-title">
      <div>
        <p class="eyebrow">JSON IMPORT</p>
        <h2 id="legacy-import-title">Preview and import JSON</h2>
        <p>Choose a complete version-1 backup or an unversioned legacy seed file. In Merge mode, matching records update by stable key, incoming relationships are replaced, and records missing from the file remain unchanged.</p>
        <p>Versioned backups preserve password hashes, history, images, and historical target metadata. Merge is the default and preserves records missing from the file.</p>
      </div>

      <label class="form-field" for="legacy-seed-file">
        <span>Backup or legacy JSON file</span>
        <input id="legacy-seed-file" type="file" accept=".json,application/json"
          :disabled="mergeBusy && operationKind === 'import'" @change="onFileChange">
      </label>

      <label class="form-field" for="legacy-seed-mode">
        <span>Import mode</span>
        <select id="legacy-seed-mode" v-model="mode" :disabled="mergeBusy && operationKind === 'import'">
          <option value="merge">Merge</option>
          <option value="replace">Replace all application data</option>
        </select>
      </label>

      <div v-if="mode === 'replace'" class="rounded-md border border-amber-500 bg-amber-50 p-4 text-amber-950" role="note">
        <strong>Destructive Replace:</strong> this replaces all accounts, credentials, records, associations, images, comments, audits, and histories with the selected file. All current sessions, including yours, will be invalidated; sign in again with an administrator account from the restored backup.
      </div>

      <div class="button-row">
        <button ref="previewButton" class="button-primary" type="button"
          :disabled="mergeBusy || loading || !selectedFile" @click="previewMerge">
          {{ mergeBusy && operationKind === 'preview' ? 'Validating preview…' : `Preview ${mode}` }}
        </button>
      </div>

      <p v-if="mergeBusy" class="inline-state" role="status" aria-live="polite">
        {{ operationKind === 'preview' ? `Validating the selected file for ${operationMode} without changing data…` : `Applying the validated ${operationMode}…` }}
      </p>
      <p v-if="mergeError" class="inline-state state-error" role="alert">{{ mergeError }}</p>
      <p v-if="importSuccess" ref="successStatus" class="inline-state state-success" role="status" aria-live="polite" tabindex="-1">
        {{ successTitle }} completed. The server reports {{ importSummary }}.
      </p>

      <section v-if="preview" class="preview-result" aria-labelledby="merge-preview-title">
        <h3 id="merge-preview-title">Validated {{ mode }} preview</h3>
        <p>No data has been changed. {{ mode === 'replace' ? 'This file will become the complete application state.' : 'Import this same file to apply the preview.' }}</p>
        <table v-if="mode === 'replace'">
          <caption>Exact records currently stored and incoming from this file</caption>
          <thead><tr><th scope="col">Collection</th><th scope="col">Existing records removed</th><th scope="col">Incoming records restored</th></tr></thead>
          <tbody><tr v-for="name in collectionNames" :key="name">
            <th scope="row">{{ name }}</th>
            <td>{{ preview.replacement?.[name]?.existing ?? 0 }}</td>
            <td>{{ preview.replacement?.[name]?.incoming ?? 0 }}</td>
          </tr></tbody>
        </table>
        <table v-else>
          <caption>Exact records to create, update, or leave unchanged</caption>
          <thead>
            <tr><th scope="col">Collection</th><th scope="col">Create</th><th scope="col">Update</th><th scope="col">No change</th></tr>
          </thead>
          <tbody>
            <tr v-for="name in collectionNames" :key="name">
              <th scope="row">{{ name }}</th>
              <td>{{ preview.collections[name]?.create ?? 0 }}</td>
              <td>{{ preview.collections[name]?.update ?? 0 }}</td>
              <td>{{ preview.collections[name]?.noOp ?? 0 }}</td>
            </tr>
          </tbody>
        </table>
        <label v-if="mode === 'replace'" class="form-field destructive-confirmation">
          <input v-model="confirmReplace" type="checkbox" :disabled="mergeBusy">
          <span>I understand this will replace all existing data and require everyone to sign in again.</span>
        </label>
        <div class="button-row">
          <button class="button-primary" type="button" :disabled="mergeBusy || (mode === 'replace' && !confirmReplace)"
            @click="importMerge">{{ mode === 'replace' ? 'Confirm replacement' : 'Import merge' }}</button>
          <button class="button-secondary" type="button" :disabled="mergeBusy" @click="cancelPreview">Cancel</button>
        </div>
      </section>
    </section>
  </section>
</template>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ApiError } from '../../api/client'
import { BACKUP_FORMAT_VERSION, flightlogApi, type LegacyMergeImportResponse, type LegacyMergePreviewResponse } from '../../services/flightlogApi'
import { useAuthStore } from '../../stores/auth'

const auth = useAuthStore()
const router = useRouter()
const loading = ref(false)
const error = ref('')
const success = ref('')
const selectedFile = ref<File | null>(null)
const previewButton = ref<HTMLButtonElement | null>(null)
const successStatus = ref<HTMLElement | null>(null)
const preview = ref<LegacyMergePreviewResponse | null>(null)
const mode = ref<'merge' | 'replace'>('merge')
const mergeBusy = ref(false)
const operationKind = ref<'preview' | 'import' | ''>('')
const operationMode = ref<'merge' | 'replace'>('merge')
const mergeError = ref('')
const importSuccess = ref(false)
const importSummary = ref('')
const successTitle = ref('Merge')
const confirmReplace = ref(false)
const collectionNames = ['users', 'pilots', 'models', 'batteries', 'airfields', 'flights',
  'charges', 'maintenanceEntries', 'modelImages', 'comments', 'auditEntries', 'historicalTargets']
let mounted = true
let downloadOperation = 0
let mergeOperation = 0

onBeforeUnmount(() => {
  mounted = false
  downloadOperation += 1
  mergeOperation += 1
})

watch(() => [auth.username, auth.role, auth.session?.userId, mode.value], () => invalidatePreview())

async function downloadBackup(): Promise<void> {
  if (loading.value) return
  const currentOperation = ++downloadOperation
  loading.value = true
  error.value = ''
  success.value = ''
  try {
    const result = await flightlogApi.dataTransfer.backup()
    if (!mounted || currentOperation !== downloadOperation) return
    const url = URL.createObjectURL(result.blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = result.filename
    anchor.hidden = true
    document.body.append(anchor)
    anchor.click()
    anchor.remove()
    window.setTimeout(() => URL.revokeObjectURL(url), 0)
    success.value = result.filename
  } catch (caught) {
    if (!mounted || currentOperation !== downloadOperation) return
    error.value = caught instanceof ApiError
      ? `Backup download failed: ${caught.message}`
      : 'Backup download failed. Please retry.'
  } finally {
    if (mounted && currentOperation === downloadOperation) loading.value = false
  }
}

function invalidatePreview(): void {
  mergeOperation += 1
  mergeBusy.value = false
  operationKind.value = ''
  preview.value = null
  confirmReplace.value = false
  mergeError.value = ''
  importSuccess.value = false
}

function onFileChange(event: Event): void {
  invalidatePreview()
  const input = event.currentTarget
  selectedFile.value = input instanceof HTMLInputElement ? input.files?.[0] ?? null : null
}

async function previewMerge(): Promise<void> {
  const file = selectedFile.value
  if (!file || mergeBusy.value) return
  const selectedMode = mode.value
  const currentOperation = ++mergeOperation
  mergeBusy.value = true
  operationKind.value = 'preview'
  operationMode.value = selectedMode
  mergeError.value = ''
  importSuccess.value = false
  try {
    const result = await flightlogApi.dataTransfer.previewMerge(file, selectedMode)
    if (!mounted || currentOperation !== mergeOperation || selectedFile.value !== file || mode.value !== selectedMode) return
    preview.value = result
  } catch (caught) {
    if (!mounted || currentOperation !== mergeOperation || selectedFile.value !== file) return
    mergeError.value = requestError(caught, `JSON ${selectedMode} preview failed. Please retry.`)
  } finally {
    if (mounted && currentOperation === mergeOperation) {
      mergeBusy.value = false
      operationKind.value = ''
    }
  }
}

async function importMerge(): Promise<void> {
  const file = selectedFile.value
  const currentPreview = preview.value
  const selectedMode = mode.value
  if (!file || !currentPreview || mergeBusy.value || (selectedMode === 'replace' && !confirmReplace.value)) return
  const currentOperation = ++mergeOperation
  mergeBusy.value = true
  operationKind.value = 'import'
  operationMode.value = selectedMode
  mergeError.value = ''
  importSuccess.value = false
  try {
    const result = selectedMode === 'replace'
      ? await flightlogApi.dataTransfer.importMerge(file, selectedMode, currentPreview.previewToken, true)
      : await flightlogApi.dataTransfer.importMerge(file, selectedMode, currentPreview.previewToken)
    if (!mounted || currentOperation !== mergeOperation || selectedFile.value !== file
      || preview.value !== currentPreview || mode.value !== selectedMode) return
    finishImport(result, selectedMode)
  } catch (caught) {
    if (!mounted || currentOperation !== mergeOperation || selectedFile.value !== file) return
    if (caught instanceof ApiError && caught.status === 401) {
      auth.clearSession(true)
      void router.replace({ name: 'login', query: { redirect: '/data-transfer' } })
      return
    }
    mergeError.value = requestError(caught, `JSON ${selectedMode} failed. Please retry.`)
    if (caught instanceof ApiError && caught.status === 409) {
      preview.value = null
      confirmReplace.value = false
    }
  } finally {
    if (mounted && currentOperation === mergeOperation) {
      mergeBusy.value = false
      operationKind.value = ''
    }
  }
}

function finishImport(result: LegacyMergeImportResponse, selectedMode: string): void {
  preview.value = null
  importSuccess.value = true
  successTitle.value = selectedMode === 'replace' ? 'Replacement' : 'Merge'
  importSummary.value = collectionNames.map((name) => {
    const counts = result.collections[name] ?? { create: 0, update: 0, noOp: 0 }
    return `${name}: ${counts.create} created, ${counts.update} updated, ${counts.noOp} unchanged`
  }).join('; ')
  if (result.currentUserMustReauthenticate) {
    auth.clearSession(true)
    void router.replace({ name: 'login', query: { redirect: '/data-transfer' } })
    return
  }
  void nextTick(() => successStatus.value?.focus())
}

function cancelPreview(): void {
  invalidatePreview()
  void nextTick(() => previewButton.value?.focus())
}

function requestError(caught: unknown, fallback: string): string {
  return caught instanceof ApiError ? caught.message : fallback
}
</script>
