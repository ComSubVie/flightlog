<template>
  <div v-if="busy" class="async-state" role="status" aria-live="polite">
    <div class="async-state-inner"><div class="async-symbol"><LoaderCircle class="spin" :size="20" /></div>
      <h3>Loading records</h3><p>Fetching the latest flight log data.</p></div>
  </div>
  <div v-else-if="error" class="async-state" role="alert">
    <div class="async-state-inner"><div class="async-symbol async-symbol-error"><CircleAlert :size="20" /></div>
      <h3>Could not load records</h3><p>{{ error }}</p>
      <button class="button button-secondary" type="button" @click="$emit('retry')"><RotateCw :size="15" /> Try again</button>
    </div>
  </div>
  <div v-else-if="empty" class="async-state">
    <div class="async-state-inner"><div class="async-symbol"><Inbox :size="20" /></div>
      <h3>{{ emptyTitle }}</h3><p>{{ emptyMessage }}</p><slot name="empty-action" /></div>
  </div>
  <slot v-else />
</template>

<script setup lang="ts">
import { CircleAlert, Inbox, LoaderCircle, RotateCw } from '@lucide/vue'

withDefaults(defineProps<{
  busy?: boolean
  error?: string
  empty?: boolean
  emptyTitle?: string
  emptyMessage?: string
}>(), {
  busy: false,
  error: '',
  empty: false,
  emptyTitle: 'No records yet',
  emptyMessage: 'Records will appear here when they have been added.',
})

defineEmits<{ retry: [] }>()
</script>

<style scoped>
.async-symbol-error { color: var(--c-b4513d); background: var(--c-f9e9e3); }
</style>