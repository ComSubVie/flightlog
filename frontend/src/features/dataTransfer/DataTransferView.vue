<template>
  <section class="page-enter data-transfer-view" aria-labelledby="data-transfer-title">
    <header class="page-heading">
      <div>
        <p class="eyebrow">ADMINISTRATION</p>
        <h1 id="data-transfer-title" ref="heading">Data transfer</h1>
        <p class="page-description">{{ pageDescription }}</p>
      </div>
    </header>

    <section class="data-transfer-part flight-transfers-part" aria-labelledby="flight-transfers-title">
      <div class="section-band">
        <div>
          <span>FLIGHT HISTORY / TRANSFER</span>
          <h2 id="flight-transfers-title">Flight transfers</h2>
        </div>
      </div>

      <section class="section-card flight-export-controls" aria-labelledby="flight-export-title">
      <div>
        <p class="eyebrow">FLIGHT EXPORT</p>
        <h2 id="flight-export-title">Export flight history</h2>
        <p>Download every readable flight across all pages. No flight filters are applied.</p>
      </div>
      <div class="button-row export-actions">
        <label class="form-field" for="flight-export-format">
          <span>Export format</span>
          <select id="flight-export-format" v-model="exportFormat" class="filter-select">
            <option value="csv">CSV</option>
            <option value="xlsx">XLSX</option>
          </select>
        </label>
        <label v-if="exportFormat === 'csv'" class="export-bom">
          <input v-model="exportBom" type="checkbox" />
          Include UTF-8 BOM
        </label>
        <button class="button button-secondary" type="button" :disabled="exportBusy" @click="exportFlights">
          {{ exportBusy ? 'Preparing export…' : 'Export flights' }}
        </button>
      </div>
      <span v-if="exportBusy" class="sr-only" role="status">Preparing flight export</span>
      <span v-if="exportStatus" class="sr-only" role="status">{{ exportStatus }}</span>
      <p v-if="exportError" class="export-error" role="alert">{{ exportError }}</p>
    </section>

    <template v-if="canImportFlights">
      <button ref="importInvoker" class="button button-secondary" type="button" @click="openFlightImport">Import flights</button>
      <section v-if="importOpen" class="section-card flight-import" aria-labelledby="flight-import-title">
        <h2 id="flight-import-title">Import flight history</h2>
        <p>Merge is the default: matching keys are updated, missing keys are created, and other flights remain unchanged.</p>
        <label class="form-field" for="flight-import-mode">
          <span>Import mode</span>
          <select id="flight-import-mode" v-model="flightImportMode" :disabled="flightImportBusy">
            <option value="merge">Merge</option>
            <option value="replace">Replace scoped history</option>
          </select>
        </label>
        <template v-if="flightImportMode === 'replace'">
          <p class="replace-warning" role="note">Replace removes existing flights in the selected pilot/date scope when they are absent from this file. Matching flights keep their IDs and linked history; flight-only import never changes cycles or other records.</p>
          <fieldset class="pilot-scope" :disabled="flightImportBusy">
            <legend>Managed pilots to replace</legend>
            <p v-if="replacePilotsLoading" class="inline-state" role="status">Loading writable pilots…</p>
            <p v-else-if="replacePilotsError" class="inline-state state-error" role="alert">{{ replacePilotsError }}</p>
            <p v-else-if="replacePilotOptions.length === 0" class="inline-state">No writable pilots are available.</p>
            <label v-for="option in replacePilotOptions" :key="option.key" class="pilot-scope-option">
              <input type="checkbox" :value="option.key" :checked="replacePilotKeys.includes(option.key)"
                :disabled="!option.usable" @change="toggleReplacePilot(option.key, $event)">
              <span>{{ option.label }}</span>
              <span v-if="option.ambiguous" class="scope-option-state">Ambiguous choice</span>
              <span v-else-if="!option.writeEligible" class="scope-option-state">Read only</span>
            </label>
          </fieldset>
          <div class="date-scope">
            <label class="form-field" for="flight-replace-from">
              <span>From date (inclusive, UTC)</span>
              <input id="flight-replace-from" v-model="replaceFromDate" type="date" :disabled="flightImportBusy">
            </label>
            <label class="form-field" for="flight-replace-to">
              <span>To date (inclusive, UTC)</span>
              <input id="flight-replace-to" v-model="replaceToDate" type="date" :disabled="flightImportBusy">
            </label>
          </div>
        </template>
        <label class="form-field" for="flight-import-format">
          <span>File format</span>
          <select id="flight-import-format" v-model="flightImportFormat" :disabled="flightImportBusy">
            <option value="csv">CSV</option>
            <option value="xlsx">XLSX</option>
          </select>
        </label>
        <label class="form-field" for="flight-import-file">
          <span>Flight history file</span>
          <input id="flight-import-file" ref="flightImportFileInput" class="transfer-file-input" type="file" :accept="flightImportFormat === 'csv' ? '.csv,text/csv' : '.xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'"
            :disabled="flightImportBusy" @change="selectFlightImportFile">
        </label>
        <p v-if="flightImportBusy" class="inline-state" role="status" aria-live="polite">
          {{ flightImportPhase === 'preview' ? 'Validating import without changing flights…' : flightImportMode === 'replace' ? 'Replacing scoped flights…' : 'Merging flights…' }}
        </p>
        <p v-if="flightImportError" class="inline-state state-error" role="alert">{{ flightImportError }}</p>
        <div v-if="flightImportPreview" class="preview-result">
          <p>No changes have been made. This {{ flightImportPreview.mode }} preview will create {{ flightImportPreview.flights.create }}, update
            {{ flightImportPreview.flights.update }}, remove {{ flightImportPreview.flights.remove }}, and leave {{ flightImportPreview.flights.noOp }} matching flights unchanged.</p>
          <p v-if="flightImportPreview.scope" class="scope-summary">Scope: {{ replaceScopeSummary(flightImportPreview.scope) }}</p>
          <label v-if="flightImportPreview.mode === 'replace'" class="replace-confirm">
            <input v-model="replaceConfirmed" type="checkbox" :disabled="flightImportBusy">
            I understand that the previewed scoped flights absent from the file will be removed.
          </label>
          <div class="button-row">
            <button class="button button-primary" type="button"
              :disabled="flightImportBusy || (flightImportPreview.mode === 'replace' && !replaceConfirmed)"
              @click="submitFlightImport">{{ flightImportPreview.mode === 'replace' ? 'Confirm replacement' : 'Import merge' }}</button>
            <button class="button button-secondary" type="button" :disabled="flightImportBusy" @click="cancelFlightImport">Cancel</button>
          </div>
        </div>
        <div v-else class="button-row">
          <button class="button button-primary" type="button" :disabled="flightImportBusy || !canPreviewFlightImport" @click="previewFlightImport">
            {{ flightImportBusy && flightImportPhase === 'preview' ? 'Previewing…' : `Preview ${flightImportMode === 'replace' ? 'replacement' : 'merge'}` }}
          </button>
          <button class="button button-secondary" type="button" :disabled="flightImportBusy" @click="cancelFlightImport">Cancel</button>
        </div>
      </section>
      <p v-if="flightImportSuccess" class="inline-state state-success" role="status" aria-live="polite">{{ flightImportSuccess }}</p>
    </template>
    </section>

    <section class="data-transfer-part battery-transfers-part" aria-labelledby="battery-transfers-title">
      <div class="section-band">
        <div>
          <span>BATTERY DATA / TRANSFER</span>
          <h2 id="battery-transfers-title">Battery transfers</h2>
        </div>
      </div>

      <section class="section-card battery-export-controls" aria-labelledby="battery-export-title">
      <div>
        <p class="eyebrow">BATTERY EXPORT</p>
        <h2 id="battery-export-title">Export battery data</h2>
        <p>Download every battery and its complete charge history across all pages. No battery filters are applied.</p>
      </div>
      <div class="button-row export-actions">
        <label class="form-field" for="battery-export-format">
          <span>Export format</span>
          <select id="battery-export-format" v-model="batteryExportFormat" class="filter-select">
            <option value="sqlite">SQLite</option>
            <option value="json">JSON</option>
            <option value="csv">CSV</option>
            <option value="xlsx">XLSX</option>
          </select>
        </label>
        <label v-if="batteryExportFormat === 'csv'" class="battery-export-bom export-bom">
          <input v-model="batteryExportBom" type="checkbox" />
          Include UTF-8 BOM
        </label>
        <button class="button button-secondary" type="button" :disabled="batteryExportBusy" @click="exportBatteries">
          {{ batteryExportBusy ? 'Preparing export…' : 'Export batteries' }}
        </button>
      </div>
      <span v-if="batteryExportBusy" class="sr-only" role="status">Preparing battery export</span>
      <span v-if="batteryExportStatus" class="sr-only" role="status">{{ batteryExportStatus }}</span>
      <p v-if="batteryExportError" class="export-error" role="alert">{{ batteryExportError }}</p>
    </section>

    <template v-if="canImportBatteries">
      <button ref="batteryImportInvoker" class="button button-secondary" type="button" @click="openBatteryImport">Import batteries</button>
      <section v-if="batteryImportOpen" class="section-card battery-import" aria-labelledby="battery-import-title">
        <h2 id="battery-import-title">Import battery data</h2>
        <p>Merge is the only mode: matching keys are updated, missing keys are created, and other batteries and charges remain unchanged. Selected pilots are added to existing associations and are never removed.</p>
        <label class="form-field" for="battery-import-format">
          <span>File format</span>
          <select id="battery-import-format" v-model="batteryImportFormat" :disabled="batteryImportBusy">
            <option value="json">JSON</option>
            <option value="sqlite">SQLite</option>
          </select>
        </label>
        <label class="form-field" for="battery-import-file">
          <span>Battery data file</span>
          <input id="battery-import-file" ref="batteryImportFileInput" class="transfer-file-input" type="file"
            :accept="batteryImportFormat === 'json' ? '.json,application/json' : '.sqlite,application/vnd.sqlite3'"
            :disabled="batteryImportBusy" @change="selectBatteryImportFile">
        </label>
        <fieldset class="pilot-scope battery-import-pilots" :disabled="batteryImportBusy">
          <legend>Default pilots</legend>
          <p v-if="batteryPilotsLoading" class="inline-state" role="status">Loading writable pilots…</p>
          <p v-else-if="batteryPilotsError" class="inline-state state-error" role="alert">{{ batteryPilotsError }}</p>
          <p v-else-if="batteryPilotOptions.length === 0" class="inline-state">No writable pilots are available.</p>
          <label v-for="option in batteryPilotOptions" :key="option.id" class="pilot-scope-option">
            <input type="checkbox" :value="option.id" :checked="batteryImportDefaultPilotIds.includes(option.id)"
              :disabled="!option.usable" @change="toggleBatteryDefaultPilot(option.id, $event)">
            <span>{{ option.label }}</span>
            <span v-if="option.ambiguous" class="scope-option-state">Ambiguous choice</span>
            <span v-else-if="!option.writable" class="scope-option-state">Read only</span>
          </label>
        </fieldset>
        <p v-if="batteryImportBusy" class="inline-state" role="status" aria-live="polite">
          {{ batteryImportPhase === 'preview' ? 'Validating battery import without changing data…' : 'Merging batteries and charges…' }}
        </p>
        <p v-if="batteryImportError" class="inline-state state-error" role="alert">{{ batteryImportError }}</p>
        <div v-if="batteryImportPreview" class="preview-result">
          <p>No changes have been made. This merge preview will create {{ batteryImportPreview.counts.batteries.create }}, update {{ batteryImportPreview.counts.batteries.update }}, and leave {{ batteryImportPreview.counts.batteries.noOp }} batteries unchanged; create {{ batteryImportPreview.counts.charges.create }}, update {{ batteryImportPreview.counts.charges.update }}, and leave {{ batteryImportPreview.counts.charges.noOp }} charges unchanged.</p>
          <p>Leave a selector empty to use the default pilots. A selected override replaces the default pilots for that battery and is added to its existing associations.</p>
          <p v-if="batteryImportStale" class="inline-state battery-stale-status" role="status" aria-live="polite">Battery overrides changed. Select Preview merge to refresh the preview before importing.</p>
          <div class="table-shell preview-table-shell">
            <div class="table-scroll">
              <table class="data-table preview-table battery-preview-table">
                <caption>Incoming batteries, current pilot associations, and per-battery overrides</caption>
                <thead><tr><th scope="col">Battery</th><th scope="col">Action</th><th scope="col">Current pilots</th></tr></thead>
                <tbody>
                  <tr v-for="battery in batteryImportPreview.batteries" :key="battery.key">
                    <th scope="row">{{ battery.name }}</th>
                    <td>{{ battery.action }}</td>
                    <td>
                      <div class="battery-current-pilots">
                        <span class="battery-current-pilots-names">{{ battery.existingPilots.length ? battery.existingPilots.map((pilot) => pilot.name).join(', ') : 'None' }}</span>
                        <label class="form-field battery-override-field" :for="`battery-override-${battery.key}`">
                          <span class="battery-override-label">Override pilots</span>
                          <select :id="`battery-override-${battery.key}`" class="battery-override-select" multiple
                            v-model="batteryImportOverrides[battery.key]" :disabled="batteryImportBusy"
                            :aria-label="`Override pilots for ${battery.name}`">
                            <option v-for="option in batteryPilotOptions" :key="option.id" :value="option.id" :disabled="!option.usable">{{ option.label }}</option>
                          </select>
                        </label>
                      </div>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
          <div class="button-row">
            <button ref="batteryPreviewButton" class="button button-primary" type="button" :disabled="batteryImportBusy" @click="previewBatteryImport">
              {{ batteryImportBusy && batteryImportPhase === 'preview' ? 'Previewing…' : 'Preview merge' }}
            </button>
            <button class="button button-primary" type="button" :disabled="batteryImportBusy || batteryImportStale" @click="submitBatteryImport">Import merge</button>
            <button class="button button-secondary" type="button" :disabled="batteryImportBusy" @click="cancelBatteryImport">Cancel</button>
          </div>
        </div>
        <div v-else class="button-row">
          <button ref="batteryPreviewButton" class="button button-primary" type="button" :disabled="batteryImportBusy || !canPreviewBatteryImport" @click="previewBatteryImport">
            {{ batteryImportBusy && batteryImportPhase === 'preview' ? 'Previewing…' : 'Preview merge' }}
          </button>
          <button class="button button-secondary" type="button" :disabled="batteryImportBusy" @click="cancelBatteryImport">Cancel</button>
        </div>
      </section>
      <p v-if="batteryImportSuccess" class="inline-state state-success" role="status" aria-live="polite">{{ batteryImportSuccess }}</p>
    </template>
    </section>

    <section v-if="isAdmin" class="data-transfer-part global-backup-part" aria-labelledby="global-backup-title">
      <div class="section-band">
        <div>
          <span>ADMINISTRATION / COMPLETE SNAPSHOT</span>
          <h2 id="global-backup-title">Global backup</h2>
        </div>
      </div>

      <section class="section-card backup-warning" aria-labelledby="backup-warning-title">
        <div>
          <h2 id="backup-warning-title">Sensitive backup file</h2>
          <p>This download contains stored password hashes and private history. Keep it secure and delete it when it is no longer needed.</p>
          <p>Complete JSON snapshot, format version {{ BACKUP_FORMAT_VERSION }}. Only complete version-1 backups are accepted for import.</p>
        </div>
        <button class="button button-primary" type="button" :disabled="loading || mergeBusy" @click="downloadBackup">
          <span>{{ loading ? 'Preparing download…' : 'Download JSON backup' }}</span>
        </button>
      </section>

      <p v-if="loading" class="inline-state backup-status" role="status" aria-live="polite">
        Preparing a complete backup. This may take a moment.
      </p>
      <div v-else-if="error && !mergeBusy" class="inline-state state-error backup-status" role="alert">
        {{ error }}
        <button class="button button-secondary" type="button" @click="downloadBackup">Retry download</button>
      </div>
      <p v-else-if="success" class="inline-state state-success backup-status" role="status" aria-live="polite">
        Backup download started: <strong>{{ success }}</strong>
      </p>

      <section class="section-card backup-import" aria-labelledby="backup-import-title">
        <div>
          <p class="eyebrow">JSON IMPORT</p>
          <h2 id="backup-import-title">Preview and import a version-1 backup</h2>
          <p>In Merge mode, matching records update by stable key, incoming relationships are replaced, and records missing from the file remain unchanged.</p>
          <p>Versioned backups preserve password hashes, history, images, and historical target metadata. Merge is the default and preserves records missing from the file.</p>
        </div>

        <label class="form-field" for="backup-file">
          <span>Version-1 backup file</span>
          <input id="backup-file" class="transfer-file-input" type="file" accept=".json,application/json"
            :disabled="mergeBusy && operationKind === 'import'" @change="onFileChange">
        </label>

        <label class="form-field" for="backup-mode">
          <span>Import mode</span>
          <select id="backup-mode" v-model="mode" :disabled="mergeBusy && operationKind === 'import'">
            <option value="merge">Merge</option>
            <option value="replace">Replace all application data</option>
          </select>
        </label>

        <div v-if="mode === 'replace'" class="rounded-md border border-amber-500 bg-amber-50 p-4 text-amber-950" role="note">
          <strong>Destructive Replace:</strong> this replaces all accounts, credentials, records, associations, images, comments, audits, and histories with the selected file. All current sessions, including yours, will be invalidated; sign in again with an administrator account from the restored backup.
        </div>

        <div class="button-row">
          <button ref="previewButton" class="button button-primary" type="button"
            :disabled="mergeBusy || loading || !selectedFile" @click="previewMerge">
            {{ mergeBusy && operationKind === 'preview' ? 'Validating preview…' : `Preview ${mode}` }}
          </button>
        </div>

        <p v-if="mergeBusy" class="inline-state" role="status" aria-live="polite">
          {{ operationKind === 'preview' ? `Validating the selected file for ${operationMode} without changing data…` : `Applying the validated ${operationMode}…` }}
        </p>
        <p v-if="mergeError" class="inline-state state-error" role="alert">{{ mergeError }}</p>
        <div v-if="importSuccess" ref="successStatus" class="success-summary" role="status" aria-live="polite" tabindex="-1">
          <h3>{{ successTitle }} completed</h3>
          <div class="table-shell success-summary-table">
            <div class="table-scroll">
              <table class="data-table">
                <thead>
                  <tr><th scope="col">Collection</th><th scope="col">Create</th><th scope="col">Update</th><th scope="col">Unchanged</th></tr>
                </thead>
                <tbody>
                  <tr v-for="entry in importEntries" :key="entry.name">
                    <th scope="row">{{ entry.name }}</th>
                    <td>{{ entry.create }}</td>
                    <td>{{ entry.update }}</td>
                    <td>{{ entry.noOp }}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          </div>
        </div>

        <section v-if="preview" class="preview-result" aria-labelledby="merge-preview-title">
          <h3 id="merge-preview-title">Validated {{ mode }} preview</h3>
          <p>No data has been changed. {{ mode === 'replace' ? 'This file will become the complete application state.' : 'Import this same file to apply the preview.' }}</p>
          <div class="table-shell preview-table-shell">
            <div class="table-scroll">
              <table v-if="mode === 'replace'" class="data-table preview-table">
                <caption>Exact records currently stored and incoming from this file</caption>
                <thead><tr><th scope="col">Collection</th><th scope="col">Existing records removed</th><th scope="col">Incoming records restored</th></tr></thead>
                <tbody><tr v-for="name in collectionNames" :key="name">
                  <th scope="row">{{ name }}</th>
                  <td>{{ preview.replacement?.[name]?.existing ?? 0 }}</td>
                  <td>{{ preview.replacement?.[name]?.incoming ?? 0 }}</td>
                </tr></tbody>
              </table>
              <table v-else class="data-table preview-table">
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
            </div>
          </div>
          <label v-if="mode === 'replace'" class="form-field destructive-confirmation">
            <input v-model="confirmReplace" type="checkbox" :disabled="mergeBusy">
            <span>I understand this will replace all existing data and require everyone to sign in again.</span>
          </label>
          <div class="button-row">
            <button class="button button-primary" type="button" :disabled="mergeBusy || (mode === 'replace' && !confirmReplace)"
              @click="importMerge">{{ mode === 'replace' ? 'Confirm replacement' : 'Import merge' }}</button>
            <button class="button button-secondary" type="button" :disabled="mergeBusy" @click="cancelPreview">Cancel</button>
          </div>
        </section>
      </section>
    </section>
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '../../api/client'
import type { FlightReferenceResponse, PilotResponse } from '../../api/types'
import { BACKUP_FORMAT_VERSION, flightlogApi, type BackupMergeImportResponse, type BackupMergePreviewResponse, type BatteryImportPreviewResponse } from '../../services/flightlogApi'
import { fetchAllPages } from '../resources/resourcePaging'
import { useAuthStore } from '../../stores/auth'

type ReplacePilotOption = FlightReferenceResponse & {
  label: string
  ambiguous: boolean
  usable: boolean
}

type BatteryPilotOption = PilotResponse & {
  label: string
  ambiguous: boolean
  writable: boolean
  usable: boolean
}

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()
const isAdmin = computed(() => auth.hasRole('ADMIN'))
const canImportFlights = computed(() => auth.hasRole('ADMIN', 'PILOT'))
const canImportBatteries = computed(() => auth.hasRole('ADMIN', 'PILOT'))
const pageDescription = computed(() => {
  if (isAdmin.value) return 'Export flight or battery data, import flight or battery data, or download and import a complete version-1 JSON backup.'
  if (canImportFlights.value) return 'Export flight and battery data or import flight or battery data.'
  return 'Export flight and battery data.'
})
const loading = ref(false)
const error = ref('')
const success = ref('')
const selectedFile = ref<File | null>(null)
const previewButton = ref<HTMLButtonElement | null>(null)
const successStatus = ref<HTMLElement | null>(null)
const preview = ref<BackupMergePreviewResponse | null>(null)
const mode = ref<'merge' | 'replace'>('merge')
const mergeBusy = ref(false)
const operationKind = ref<'preview' | 'import' | ''>('')
const operationMode = ref<'merge' | 'replace'>('merge')
const mergeError = ref('')
const importSuccess = ref(false)
const importEntries = ref<Array<{ name: string; create: number; update: number; noOp: number }>>([])
const successTitle = ref('Merge')
const confirmReplace = ref(false)
const collectionNames = ['users', 'pilots', 'models', 'batteries', 'airfields', 'flights',
  'charges', 'maintenanceEntries', 'modelImages', 'pilotImages', 'comments', 'auditEntries', 'historicalTargets']

const exportFormat = ref<'csv' | 'xlsx'>('csv')
const exportBom = ref(false)
const exportBusy = ref(false)
const exportStatus = ref('')
const exportError = ref('')

type BatteryExportFormat = 'sqlite' | 'json' | 'csv' | 'xlsx'
const batteryExportFormat = ref<BatteryExportFormat>('sqlite')
const batteryExportBom = ref(false)
const batteryExportBusy = ref(false)
const batteryExportStatus = ref('')
const batteryExportError = ref('')

const importInvoker = ref<HTMLButtonElement | null>(null)
const importOpen = ref(false)
const flightImportMode = ref<'merge' | 'replace'>('merge')
const flightImportFormat = ref<'csv' | 'xlsx'>('csv')
const replacePilotKeys = ref<string[]>([])
const replaceFromDate = ref('')
const replaceToDate = ref('')
const replaceConfirmed = ref(false)
const flightImportFileInput = ref<HTMLInputElement | null>(null)
const flightImportFile = ref<File | null>(null)
const flightImportBusy = ref(false)
const flightImportPhase = ref<'preview' | 'import' | ''>('')
const flightImportPreview = ref<Awaited<ReturnType<typeof flightlogApi.flightTransfers.previewImport>> | null>(null)
const flightImportError = ref('')
const flightImportSuccess = ref('')
const replacePilotReferences = ref<FlightReferenceResponse[]>([])
const replacePilotsLoading = ref(false)
const replacePilotsError = ref('')

type BatteryImportFormat = 'json' | 'sqlite'
const batteryImportInvoker = ref<HTMLButtonElement | null>(null)
const batteryPreviewButton = ref<HTMLButtonElement | null>(null)
const batteryImportOpen = ref(false)
const batteryImportFormat = ref<BatteryImportFormat>('json')
const batteryImportFileInput = ref<HTMLInputElement | null>(null)
const batteryImportFile = ref<File | null>(null)
const batteryImportDefaultPilotIds = ref<number[]>([])
const batteryImportOverrides = ref<Record<string, number[]>>({})
const batteryImportBatteries = ref<BatteryImportPreviewResponse['batteries']>([])
const batteryImportPreview = ref<BatteryImportPreviewResponse | null>(null)
const batteryImportStale = ref(false)
const batteryImportBusy = ref(false)
const batteryImportPhase = ref<'preview' | 'import' | ''>('')
const batteryImportError = ref('')
const batteryImportSuccess = ref('')
const batteryPilotReferences = ref<PilotResponse[]>([])
const batteryPilotsLoading = ref(false)
const batteryPilotsError = ref('')

const batteryPilotOptions = computed<BatteryPilotOption[]>(() => {
  const labels = batteryPilotReferences.value.map((pilot) =>
    `${pilot.name}${pilot.registration ? ` · ${pilot.registration}` : ''}`)
  const counts = new Map<string, number>()
  labels.forEach((label) => counts.set(label, (counts.get(label) ?? 0) + 1))
  return batteryPilotReferences.value.map((pilot, index) => {
    const label = labels[index]
    const ambiguous = (counts.get(label) ?? 0) > 1
    const userId = auth.session?.userId
    const writable = auth.role === 'ADMIN'
      || (userId != null && pilot.managerIds.includes(userId))
    return { ...pilot, label, ambiguous, writable, usable: writable && !ambiguous }
  })
})

const canPreviewBatteryImport = computed(() => Boolean(batteryImportFile.value)
  && batteryImportDefaultPilotIds.value.length > 0
  && !batteryPilotsLoading.value && !batteryPilotsError.value)

function batteryOverrideSignature(): string {
  return JSON.stringify(Object.entries(batteryImportOverrides.value)
    .filter(([, ids]) => (ids?.length ?? 0) > 0)
    .map(([key, ids]) => [key, [...ids].sort((left, right) => left - right)])
    .sort((left, right) => String(left[0]).localeCompare(String(right[0]))))
}

const replacePilotOptions = computed<ReplacePilotOption[]>(() => {
  const labels = replacePilotReferences.value.map((pilot) =>
    `${pilot.name}${pilot.context ? ` · ${pilot.context}` : ''}`)
  const counts = new Map<string, number>()
  labels.forEach((label) => counts.set(label, (counts.get(label) ?? 0) + 1))
  return replacePilotReferences.value.map((pilot, index) => {
    const label = labels[index]
    const ambiguous = (counts.get(label) ?? 0) > 1
    return { ...pilot, label, ambiguous, usable: pilot.writeEligible && !ambiguous }
  })
})
const canPreviewFlightImport = computed(() => Boolean(flightImportFile.value)
  && (flightImportMode.value === 'merge' || (replacePilotKeys.value.length > 0
    && !replacePilotsLoading.value && !replacePilotsError.value
    && !(replaceFromDate.value && replaceToDate.value && replaceFromDate.value > replaceToDate.value))))

let mounted = true
let downloadOperation = 0
let mergeOperation = 0
let exportOperation = 0
let batteryExportOperation = 0
let flightImportOperation = 0
let batteryImportOperation = 0
let batteryPilotOperation = 0

watch(() => route.fullPath, () => {
  clearFlightExport()
  clearBatteryExport()
  invalidateFlightPreview()
  invalidateBatteryPreview(true)
  importOpen.value = false
  batteryImportOpen.value = false
})

watch(() => [
  flightImportMode.value, flightImportFormat.value, replacePilotKeys.value.slice().sort().join('\u0000'),
  replaceFromDate.value, replaceToDate.value,
], () => {
  if (importOpen.value) invalidateFlightPreview()
}, { flush: 'sync' })

watch(() => [
  batteryImportFormat.value,
  batteryImportDefaultPilotIds.value.slice().sort((left, right) => left - right).join('\u0000'),
].join('\u0001'), () => {
  if (batteryImportOpen.value) invalidateBatteryPreview()
}, { flush: 'sync' })

watch(batteryOverrideSignature, () => {
  if (batteryImportOpen.value && batteryImportPreview.value) batteryImportStale.value = true
})

watch(() => [auth.username, auth.role, auth.session?.userId], () => {
  invalidatePreview()
  invalidateFlightPreview()
  invalidateBatteryPreview(true)
  if (!canImportFlights.value) importOpen.value = false
  if (!canImportBatteries.value) batteryImportOpen.value = false
})

watch(mode, () => invalidatePreview())

watch(canImportFlights, (can) => {
  if (can) void loadReplacePilotReferences()
  else importOpen.value = false
})

watch(canImportBatteries, (can) => {
  if (can) void loadBatteryImportPilots()
  else batteryImportOpen.value = false
})

onMounted(() => {
  if (canImportFlights.value) void loadReplacePilotReferences()
  if (canImportBatteries.value) void loadBatteryImportPilots()
})

onBeforeUnmount(() => {
  mounted = false
  downloadOperation += 1
  mergeOperation += 1
  exportOperation += 1
  batteryExportOperation += 1
  flightImportOperation += 1
  batteryImportOperation += 1
  batteryPilotOperation += 1
})

async function downloadBackup(): Promise<void> {
  if (!isAdmin.value || loading.value) return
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

function clearFlightExport(): void {
  exportOperation += 1
  exportBusy.value = false
  exportError.value = ''
  exportStatus.value = ''
}

async function exportFlights(): Promise<void> {
  if (exportBusy.value) return
  const currentOperation = ++exportOperation
  const expectedRoute = route.fullPath
  exportBusy.value = true
  exportError.value = ''
  exportStatus.value = ''
  try {
    const result = await flightlogApi.flightTransfers.export({
      format: exportFormat.value,
      bom: exportFormat.value === 'csv' ? exportBom.value : false,
    })
    if (!mounted || currentOperation !== exportOperation || route.fullPath !== expectedRoute) return
    const objectUrl = URL.createObjectURL(result.blob)
    const link = document.createElement('a')
    link.href = objectUrl
    link.download = result.filename
    link.style.display = 'none'
    document.body.append(link)
    link.click()
    link.remove()
    URL.revokeObjectURL(objectUrl)
    exportStatus.value = `Saved ${result.filename}`
  } catch (caught) {
    if (mounted && currentOperation === exportOperation && route.fullPath === expectedRoute) {
      exportError.value = caught instanceof ApiError ? caught.message : 'Unable to export flights.'
    }
  } finally {
    if (mounted && currentOperation === exportOperation) exportBusy.value = false
  }
}

function clearBatteryExport(): void {
  batteryExportOperation += 1
  batteryExportBusy.value = false
  batteryExportError.value = ''
  batteryExportStatus.value = ''
}

async function exportBatteries(): Promise<void> {
  if (batteryExportBusy.value) return
  const currentOperation = ++batteryExportOperation
  const expectedRoute = route.fullPath
  batteryExportBusy.value = true
  batteryExportError.value = ''
  batteryExportStatus.value = ''
  try {
    const result = await flightlogApi.batteryTransfers.export({
      format: batteryExportFormat.value,
      bom: batteryExportFormat.value === 'csv' ? batteryExportBom.value : false,
    })
    if (!mounted || currentOperation !== batteryExportOperation || route.fullPath !== expectedRoute) return
    const objectUrl = URL.createObjectURL(result.blob)
    const link = document.createElement('a')
    link.href = objectUrl
    link.download = result.filename
    link.style.display = 'none'
    document.body.append(link)
    link.click()
    link.remove()
    URL.revokeObjectURL(objectUrl)
    batteryExportStatus.value = `Saved ${result.filename}`
  } catch (caught) {
    if (mounted && currentOperation === batteryExportOperation && route.fullPath === expectedRoute) {
      batteryExportError.value = caught instanceof ApiError ? caught.message : 'Unable to export batteries.'
    }
  } finally {
    if (mounted && currentOperation === batteryExportOperation) batteryExportBusy.value = false
  }
}

function openFlightImport(): void {
  if (!importOpen.value) {
    flightImportFile.value = null
    flightImportMode.value = 'merge'
    replacePilotKeys.value = []
    replaceFromDate.value = ''
    replaceToDate.value = ''
    replaceConfirmed.value = false
    if (flightImportFileInput.value) flightImportFileInput.value.value = ''
    invalidateFlightPreview()
  }
  importOpen.value = true
  flightImportError.value = ''
  flightImportSuccess.value = ''
}

function invalidateFlightPreview(): void {
  flightImportOperation += 1
  flightImportPreview.value = null
  flightImportError.value = ''
  flightImportSuccess.value = ''
  flightImportBusy.value = false
  flightImportPhase.value = ''
  replaceConfirmed.value = false
}

function selectFlightImportFile(event: Event): void {
  const target = event.currentTarget
  flightImportFile.value = target instanceof HTMLInputElement ? target.files?.[0] ?? null : null
  invalidateFlightPreview()
}

async function loadReplacePilotReferences(): Promise<void> {
  if (!canImportFlights.value) return
  replacePilotsLoading.value = true
  replacePilotsError.value = ''
  try {
    const references = await fetchAllPages((page) =>
      flightlogApi.flightTransfers.references({ kind: 'pilot', page, size: 20 }))
    if (!mounted || !canImportFlights.value) return
    replacePilotReferences.value = references
  } catch (cause) {
    if (!mounted || !canImportFlights.value) return
    replacePilotReferences.value = []
    replacePilotsError.value = cause instanceof ApiError ? cause.message : 'Unable to load writable pilots.'
  } finally {
    if (mounted) replacePilotsLoading.value = false
  }
}

async function previewFlightImport(): Promise<void> {
  const file = flightImportFile.value
  if (!file || flightImportBusy.value) return
  const generation = ++flightImportOperation
  const format = flightImportFormat.value
  const selectedMode = flightImportMode.value
  const options = flightImportOptions()
  const expectedRoute = route.fullPath
  flightImportBusy.value = true
  flightImportPhase.value = 'preview'
  flightImportError.value = ''
  try {
    const result = await flightlogApi.flightTransfers.previewImport(file, format, options)
    if (!mounted || generation !== flightImportOperation || route.fullPath !== expectedRoute
      || flightImportFile.value !== file || flightImportFormat.value !== format
      || flightImportMode.value !== selectedMode || !canImportFlights.value) return
    flightImportPreview.value = result
  } catch (cause) {
    if (mounted && generation === flightImportOperation && route.fullPath === expectedRoute
      && flightImportFile.value === file) {
      flightImportError.value = cause instanceof ApiError ? cause.message : 'Flight import preview failed. Please retry.'
    }
  } finally {
    if (mounted && generation === flightImportOperation) {
      flightImportBusy.value = false
      flightImportPhase.value = ''
    }
  }
}

async function submitFlightImport(): Promise<void> {
  const file = flightImportFile.value
  const preview = flightImportPreview.value
  if (!file || !preview || flightImportBusy.value) return
  const generation = ++flightImportOperation
  const format = flightImportFormat.value
  const selectedMode = flightImportMode.value
  const options = flightImportOptions()
  const expectedRoute = route.fullPath
  flightImportBusy.value = true
  flightImportPhase.value = 'import'
  flightImportError.value = ''
  flightImportSuccess.value = ''
  try {
    const result = await flightlogApi.flightTransfers.import(file, format, preview.previewToken, {
      ...options, confirmReplace: selectedMode === 'replace' && replaceConfirmed.value,
    })
    if (!mounted || generation !== flightImportOperation || route.fullPath !== expectedRoute
      || flightImportFile.value !== file || flightImportPreview.value !== preview
      || flightImportFormat.value !== format || flightImportMode.value !== selectedMode
      || !canImportFlights.value) return
    flightImportSuccess.value = `${selectedMode === 'replace' ? 'Replacement' : 'Merge'} complete: ${result.flights.create} created, ${result.flights.update} updated, ${result.flights.remove} removed, ${result.flights.noOp} unchanged.`
    importOpen.value = false
    flightImportPreview.value = null
    void nextTick(() => {
      if (mounted && generation === flightImportOperation) importInvoker.value?.focus()
    })
  } catch (cause) {
    if (mounted && generation === flightImportOperation && route.fullPath === expectedRoute
      && flightImportFile.value === file) {
      flightImportError.value = cause instanceof ApiError ? cause.message : 'Flight import failed. Please retry.'
      if (cause instanceof ApiError && cause.status === 409) flightImportPreview.value = null
    }
  } finally {
    if (mounted && generation === flightImportOperation) {
      flightImportBusy.value = false
      flightImportPhase.value = ''
    }
  }
}

function cancelFlightImport(): void {
  if (flightImportBusy.value) return
  invalidateFlightPreview()
  flightImportFile.value = null
  flightImportMode.value = 'merge'
  replacePilotKeys.value = []
  replaceFromDate.value = ''
  replaceToDate.value = ''
  if (flightImportFileInput.value) flightImportFileInput.value.value = ''
  importOpen.value = false
  void nextTick(() => importInvoker.value?.focus())
}

function flightImportOptions() {
  return flightImportMode.value === 'replace' ? {
    mode: 'replace' as const,
    pilotKeys: [...replacePilotKeys.value].sort(),
    fromDate: replaceFromDate.value || undefined,
    toDate: replaceToDate.value || undefined,
  } : { mode: 'merge' as const }
}

function toggleReplacePilot(key: string, event: Event): void {
  const checked = (event.currentTarget as HTMLInputElement).checked
  replacePilotKeys.value = checked
    ? [...new Set([...replacePilotKeys.value, key])]
    : replacePilotKeys.value.filter((selected) => selected !== key)
}

function replaceScopeSummary(scope: { pilotKeys: string[]; fromDate?: string | null; toDate?: string | null }): string {
  const names = scope.pilotKeys.map((key) => replacePilotOptions.value.find((pilot) => pilot.key === key)?.label ?? 'Unavailable pilot')
  const dates = scope.fromDate || scope.toDate
    ? `${scope.fromDate || 'any date'} through ${scope.toDate || 'any date'} UTC (inclusive)`
    : 'all history'
  return `${names.join(', ')}; ${dates}`
}

function invalidatePreview(): void {
  mergeOperation += 1
  mergeBusy.value = false
  operationKind.value = ''
  preview.value = null
  confirmReplace.value = false
  mergeError.value = ''
  importSuccess.value = false
  importEntries.value = []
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

function finishImport(result: BackupMergeImportResponse, selectedMode: string): void {
  preview.value = null
  importSuccess.value = true
  successTitle.value = selectedMode === 'replace' ? 'Replacement' : 'Merge'
  importEntries.value = collectionNames.map((name) => {
    const counts = result.collections[name] ?? { create: 0, update: 0, noOp: 0 }
    return { name, create: counts.create, update: counts.update, noOp: counts.noOp }
  })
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

function openBatteryImport(): void {
  if (!batteryImportOpen.value) {
    batteryImportFile.value = null
    batteryImportFormat.value = 'json'
    batteryImportDefaultPilotIds.value = []
    batteryImportOverrides.value = {}
    batteryImportBatteries.value = []
    if (batteryImportFileInput.value) batteryImportFileInput.value.value = ''
    invalidateBatteryPreview(true)
  }
  batteryImportOpen.value = true
  batteryImportError.value = ''
  batteryImportSuccess.value = ''
}

function invalidateBatteryPreview(clearBatteries = false): void {
  batteryImportOperation += 1
  batteryImportPreview.value = null
  batteryImportStale.value = false
  batteryImportError.value = ''
  batteryImportSuccess.value = ''
  batteryImportBusy.value = false
  batteryImportPhase.value = ''
  if (clearBatteries) batteryImportBatteries.value = []
}

function selectBatteryImportFile(event: Event): void {
  const target = event.currentTarget
  batteryImportFile.value = target instanceof HTMLInputElement ? target.files?.[0] ?? null : null
  batteryImportOverrides.value = {}
  invalidateBatteryPreview(true)
}

function toggleBatteryDefaultPilot(id: number, event: Event): void {
  const checked = (event.currentTarget as HTMLInputElement).checked
  batteryImportDefaultPilotIds.value = checked
    ? [...new Set([...batteryImportDefaultPilotIds.value, id])]
    : batteryImportDefaultPilotIds.value.filter((selected) => selected !== id)
}

async function loadBatteryImportPilots(): Promise<void> {
  if (!canImportBatteries.value) return
  const generation = ++batteryPilotOperation
  batteryPilotsLoading.value = true
  batteryPilotsError.value = ''
  try {
    const pilots = await fetchAllPages((page) => flightlogApi.pilots.list(page))
    if (!mounted || generation !== batteryPilotOperation || !canImportBatteries.value) return
    batteryPilotReferences.value = pilots
  } catch (cause) {
    if (!mounted || generation !== batteryPilotOperation || !canImportBatteries.value) return
    batteryPilotReferences.value = []
    batteryPilotsError.value = cause instanceof ApiError ? cause.message : 'Unable to load writable pilots.'
  } finally {
    if (mounted && generation === batteryPilotOperation) batteryPilotsLoading.value = false
  }
}

function batteryImportAssignments(): Record<string, number[]> {
  const result: Record<string, number[]> = {}
  for (const battery of batteryImportBatteries.value) {
    const ids = [...new Set(batteryImportOverrides.value[battery.key] ?? [])]
      .sort((left, right) => left - right)
    if (ids.length > 0) result[battery.key] = ids
  }
  return result
}

function sortedDefaultPilotIds(): number[] {
  return [...new Set(batteryImportDefaultPilotIds.value)].sort((left, right) => left - right)
}

async function previewBatteryImport(): Promise<void> {
  const file = batteryImportFile.value
  if (!file || batteryImportBusy.value || !canPreviewBatteryImport.value) return
  const generation = ++batteryImportOperation
  const format = batteryImportFormat.value
  const defaults = sortedDefaultPilotIds()
  const assignments = batteryImportAssignments()
  const signature = JSON.stringify(assignments)
  const expectedRoute = route.fullPath
  batteryImportBusy.value = true
  batteryImportPhase.value = 'preview'
  batteryImportError.value = ''
  batteryImportSuccess.value = ''
  try {
    const result = await flightlogApi.batteryTransfers.previewImport(file, format, defaults, assignments)
    if (!mounted || generation !== batteryImportOperation || route.fullPath !== expectedRoute
      || batteryImportFile.value !== file || batteryImportFormat.value !== format
      || sortedDefaultPilotIds().join('\u0000') !== defaults.join('\u0000')
      || JSON.stringify(batteryImportAssignments()) !== signature || !canImportBatteries.value) return
    batteryImportPreview.value = result
    batteryImportBatteries.value = result.batteries
    batteryImportStale.value = false
    const overrides = { ...batteryImportOverrides.value }
    for (const battery of result.batteries) {
      overrides[battery.key] ??= []
    }
    batteryImportOverrides.value = overrides
    void nextTick(() => {
      if (mounted && generation === batteryImportOperation) batteryPreviewButton.value?.focus()
    })
  } catch (cause) {
    if (mounted && generation === batteryImportOperation && route.fullPath === expectedRoute
      && batteryImportFile.value === file) {
      batteryImportError.value = cause instanceof ApiError
        ? cause.message : 'Battery import preview failed. Please retry.'
    }
  } finally {
    if (mounted && generation === batteryImportOperation) {
      batteryImportBusy.value = false
      batteryImportPhase.value = ''
    }
  }
}

async function submitBatteryImport(): Promise<void> {
  const file = batteryImportFile.value
  const preview = batteryImportPreview.value
  if (!file || !preview || batteryImportBusy.value || batteryImportStale.value) return
  const generation = ++batteryImportOperation
  const format = batteryImportFormat.value
  const defaults = sortedDefaultPilotIds()
  const assignments = batteryImportAssignments()
  const expectedRoute = route.fullPath
  batteryImportBusy.value = true
  batteryImportPhase.value = 'import'
  batteryImportError.value = ''
  batteryImportSuccess.value = ''
  try {
    const result = await flightlogApi.batteryTransfers.import(
      file, format, preview.previewToken, defaults, assignments)
    if (!mounted || generation !== batteryImportOperation || route.fullPath !== expectedRoute
      || batteryImportFile.value !== file || batteryImportPreview.value !== preview
      || batteryImportFormat.value !== format || !canImportBatteries.value) return
    const batteries = result.counts.batteries
    const charges = result.counts.charges
    batteryImportSuccess.value = `Battery merge complete: ${batteries.create} batteries created, ${batteries.update} updated, ${batteries.noOp} unchanged; ${charges.create} charges created, ${charges.update} updated, ${charges.noOp} unchanged.`
    batteryImportPreview.value = null
    batteryImportBatteries.value = []
    batteryImportStale.value = false
    batteryImportOpen.value = false
    void nextTick(() => {
      if (mounted && generation === batteryImportOperation) batteryImportInvoker.value?.focus()
    })
  } catch (cause) {
    if (mounted && generation === batteryImportOperation && route.fullPath === expectedRoute
      && batteryImportFile.value === file) {
      batteryImportError.value = cause instanceof ApiError ? cause.message : 'Battery import failed. Please retry.'
      if (cause instanceof ApiError && cause.status === 409) {
        batteryImportPreview.value = null
        batteryImportStale.value = false
      }
    }
  } finally {
    if (mounted && generation === batteryImportOperation) {
      batteryImportBusy.value = false
      batteryImportPhase.value = ''
    }
  }
}

function cancelBatteryImport(): void {
  if (batteryImportBusy.value) return
  invalidateBatteryPreview(true)
  batteryImportFile.value = null
  batteryImportFormat.value = 'json'
  batteryImportDefaultPilotIds.value = []
  batteryImportOverrides.value = {}
  if (batteryImportFileInput.value) batteryImportFileInput.value.value = ''
  batteryImportOpen.value = false
  void nextTick(() => batteryImportInvoker.value?.focus())
}

function requestError(caught: unknown, fallback: string): string {
  return caught instanceof ApiError ? caught.message : fallback
}
</script>

<style scoped>
.data-transfer-part { min-width: 0; margin-bottom: 28px; }
.data-transfer-part:last-child { margin-bottom: 0; }
.data-transfer-part > .section-band { margin: 0 0 11px; }
.data-transfer-part > .section-band h2 { margin-top: 5px; }
.section-card { min-width: 0; padding: 17px; background: var(--surface); border: 1px solid var(--c-dfe4dc); border-radius: 5px; }
.section-card h2 { margin: 0; color: var(--c-35443a); font-family: 'Barlow Condensed', sans-serif; font-size: 22px; font-weight: 600; }
.flight-export-controls, .battery-export-controls { display: grid; gap: 12px; }
.flight-export-controls > div:first-child, .battery-export-controls > div:first-child { display: grid; gap: 5px; }
.flight-export-controls p, .battery-export-controls p, .flight-import p, .backup-warning p, .backup-import p, .preview-result p { margin: 0; }
.flight-export-controls > div > p, .battery-export-controls > div > p, .backup-warning > div > p, .backup-import > div:first-child > p {
  color: var(--c-536158);
  font-size: 12px;
  line-height: 1.6;
}
.button-row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.export-actions { align-items: end; }
.export-actions .form-field { display: grid; gap: 5px; }
.export-bom { display: inline-flex; align-items: center; gap: 5px; color: var(--c-536158); font-size: 11px; padding-bottom: 10px; }
.export-error { margin: 0; color: var(--c-a34938); font-size: 12px; }
.flight-transfers-part > .button, .battery-transfers-part > .button { margin-top: 14px; }
.flight-transfers-part > .inline-state, .battery-transfers-part > .inline-state { margin-top: 12px; }
.flight-import, .battery-import { display: grid; gap: 12px; margin-top: 12px; margin-bottom: 16px; }
.flight-import .form-field, .battery-import .form-field, .backup-import .form-field { display: grid; gap: 5px; min-width: 0; max-width: 420px; }
.form-field input, .form-field select { min-width: 0; max-width: 100%; }
.transfer-file-input {
  box-sizing: border-box;
  width: 100%;
  min-height: 40px;
  padding: 9px 11px;
  color: var(--c-26352b);
  background: var(--surface);
  border: 1px solid var(--c-dce3dc);
  border-radius: 4px;
  font-family: inherit;
  font-size: 12px;
  line-height: 1.5;
  cursor: pointer;
}
.transfer-file-input::file-selector-button {
  margin-right: 10px;
  padding: 6px 12px;
  color: var(--c-39483e);
  background: var(--c-f0f2ed);
  border: 1px solid var(--c-bdc8be);
  border-radius: 4px;
  font-family: inherit;
  font-size: 12px;
  font-weight: 700;
  cursor: pointer;
}
.transfer-file-input:hover::file-selector-button { background: var(--c-e7ece6); }
.transfer-file-input:focus { border-color: var(--c-86a18b); outline: 3px solid var(--c-rgba-rgb821159614); }
.transfer-file-input:disabled { cursor: wait; opacity: .65; }
.transfer-file-input:disabled::file-selector-button { cursor: wait; }
.battery-stale-status { color: var(--c-a56532); background: var(--c-fff0dc); border-color: var(--c-efddc3); }
.battery-current-pilots { display: grid; gap: 6px; min-width: 0; }
.battery-current-pilots-names { overflow-wrap: anywhere; }
.battery-override-field { gap: 4px; max-width: 320px; }
.battery-override-label { color: var(--c-516057); font-size: 11px; font-weight: 700; }
.battery-override-select {
  display: block;
  width: 100%;
  min-width: 0;
  min-height: 92px;
  padding: 6px;
  color: var(--c-26352b);
  background: var(--surface);
  border: 1px solid var(--c-dce3dc);
  border-radius: 4px;
  font-family: inherit;
  font-size: 12px;
  line-height: 1.5;
}
.battery-override-select option { padding: 5px 7px; }
.battery-override-select:focus { border-color: var(--c-86a18b); outline: 3px solid var(--c-rgba-rgb821159614); }
.battery-override-select:disabled { cursor: wait; opacity: .65; }
@media (max-width: 680px) {
  .battery-import .battery-preview-table { min-width: 0; }
  .battery-override-field { max-width: none; }
}
.replace-warning { padding: 10px 12px; border-left: 3px solid var(--c-d45d3d); border-radius: 4px; background: var(--c-fbf3ef); color: var(--c-713e2e); font-size: 11px; line-height: 1.5; }
.pilot-scope { display: grid; gap: 8px; max-height: 220px; overflow: auto; border: 1px solid var(--c-dfe4dc); border-radius: 5px; padding: 12px; }
.pilot-scope legend { padding: 0 5px; font-weight: 700; }
.pilot-scope-option { display: flex; align-items: center; gap: 8px; }
.scope-option-state { color: var(--c-7a5141); font-size: 11px; }
.date-scope { display: flex; gap: 12px; flex-wrap: wrap; }
.scope-summary { color: var(--c-35443a); font-weight: 600; }
.replace-confirm { display: flex; gap: 8px; align-items: flex-start; color: var(--c-713e2e); font-size: 11px; line-height: 1.5; }
.inline-state {
  margin: 0;
  padding: 11px 13px;
  color: var(--c-536158);
  background: var(--c-f6f8f5);
  border: 1px solid var(--c-dfe4dc);
  border-radius: 4px;
  font-size: 11px;
  line-height: 1.5;
}
.inline-state.state-error {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  color: var(--c-a34938);
  background: var(--c-fff0eb);
  border-color: var(--c-f1d2c8);
}
.inline-state.state-success { color: var(--c-356147); background: var(--c-eef5ee); border-color: var(--c-d4e3d5); }
.backup-warning {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  background: var(--c-fffaf4);
  border-color: var(--c-efddc3);
}
.backup-warning > div { display: grid; flex: 1 1 320px; gap: 6px; min-width: 0; }
.backup-import { display: grid; gap: 12px; margin-top: 14px; }
.backup-import > div:first-child { display: grid; gap: 5px; }
.backup-status { margin-top: 12px; }
.preview-result {
  display: grid;
  gap: 12px;
  min-width: 0;
  padding: 15px;
  background: var(--c-fafbf9);
  border: 1px solid var(--c-e3e8e1);
  border-radius: 5px;
}
.preview-result h3 { margin: 0; color: var(--c-35443a); font-family: 'Barlow Condensed', sans-serif; font-size: 20px; font-weight: 600; }
.preview-result > p { color: var(--c-536158); font-size: 12px; line-height: 1.6; }
.preview-result > .scope-summary { color: var(--c-35443a); }
.preview-result .table-shell, .success-summary .table-shell { min-width: 0; }
.preview-table caption {
  padding: 12px 16px;
  color: var(--c-536158);
  background: var(--surface);
  border-bottom: 1px solid var(--c-e8ebe6);
  font-size: 11px;
  line-height: 1.5;
  text-align: left;
  caption-side: top;
}
.preview-table tbody th, .success-summary-table tbody th {
  height: 59px;
  padding: 8px 16px;
  color: var(--c-536158);
  background: transparent;
  border-bottom: 1px solid var(--c-edf0ec);
  font-family: 'Manrope', sans-serif;
  font-size: 12px;
  font-weight: 400;
  text-align: left;
  text-transform: none;
  white-space: normal;
}
.preview-table tbody tr:last-child th, .success-summary-table tbody tr:last-child th { border-bottom: 0; }
.preview-table tbody tr:hover th, .success-summary-table tbody tr:hover th { background: var(--c-fbfcfa); }
.backup-import .destructive-confirmation {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  max-width: none;
  padding: 11px 12px;
  color: var(--c-713e2e);
  background: var(--c-fff6f1);
  border: 1px solid var(--c-f1d2c8);
  border-radius: 4px;
  font-size: 11px;
  line-height: 1.5;
}
.success-summary {
  display: grid;
  gap: 10px;
  min-width: 0;
  margin: 0;
  padding: 15px;
  color: var(--c-356147);
  background: var(--c-f4f9f4);
  border: 1px solid var(--c-d4e3d5);
  border-radius: 5px;
}
.success-summary h3 { margin: 0; color: var(--c-2f553e); font-family: 'Barlow Condensed', sans-serif; font-size: 20px; font-weight: 600; }
.success-summary-table { background: var(--surface); }
</style>
