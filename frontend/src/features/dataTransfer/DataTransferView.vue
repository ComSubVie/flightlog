<template>
  <section class="page-enter data-transfer-view" aria-labelledby="data-transfer-title">
    <header class="page-heading">
      <div>
        <p class="eyebrow">ADMINISTRATION</p>
        <h1 id="data-transfer-title">Data transfer</h1>
        <p class="page-description">Create a complete JSON backup of FlightLog business data and history.</p>
      </div>
    </header>

    <section class="section-card backup-warning" aria-labelledby="backup-warning-title">
      <div>
        <h2 id="backup-warning-title">Sensitive backup file</h2>
        <p>
          This download contains stored password hashes and private history. Keep it secure and delete it when it is no longer
          needed.
        </p>
        <p>Complete JSON snapshot, format version {{ BACKUP_FORMAT_VERSION }}.</p>
      </div>
      <button class="button-primary" type="button" :disabled="loading" @click="downloadBackup">
        <span>{{ loading ? 'Preparing download…' : 'Download JSON backup' }}</span>
      </button>
    </section>

    <p v-if="loading" class="inline-state" role="status" aria-live="polite">
      Preparing a complete backup. This may take a moment.
    </p>
    <div v-else-if="error" class="inline-state state-error" role="alert">
      {{ error }}
      <button class="button-secondary" type="button" @click="downloadBackup">Retry download</button>
    </div>
    <p v-else-if="success" class="inline-state state-success" role="status" aria-live="polite">
      Backup download started: <strong>{{ success }}</strong>
    </p>
  </section>
</template>

<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'
import { ApiError } from '../../api/client'
import { BACKUP_FORMAT_VERSION, flightlogApi } from '../../services/flightlogApi'

const loading = ref(false)
const error = ref('')
const success = ref('')
let mounted = true
let operation = 0

onBeforeUnmount(() => {
  mounted = false
  operation += 1
})

async function downloadBackup(): Promise<void> {
  if (loading.value) return
  const currentOperation = ++operation
  loading.value = true
  error.value = ''
  success.value = ''
  try {
    const result = await flightlogApi.dataTransfer.backup()
    if (!mounted || currentOperation !== operation) return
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
    if (!mounted || currentOperation !== operation) return
    error.value = caught instanceof ApiError
      ? `Backup download failed: ${caught.message}`
      : 'Backup download failed. Please retry.'
  } finally {
    if (mounted && currentOperation === operation) loading.value = false
  }
}
</script>
