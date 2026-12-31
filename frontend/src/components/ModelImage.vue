<template>
  <span class="model-image" :class="`model-image-${size}`" data-testid="model-image">
    <img v-if="objectUrl" :src="objectUrl" :alt="alt" />
    <span v-else class="model-image-fallback" role="img" :aria-label="alt"><ImageOff :size="size === 'lg' ? 28 : 16" /></span>
  </span>
</template>

<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import { ImageOff } from '@lucide/vue'
import { flightlogApi } from '../services/flightlogApi'

const props = withDefaults(defineProps<{ src?: string; alt: string; version?: number; size?: 'sm' | 'lg' | 'avatar' }>(),
  { src: undefined, version: 0, size: 'sm' })
const objectUrl = ref('')
let requestId = 0

function release(): void {
  if (objectUrl.value) URL.revokeObjectURL(objectUrl.value)
  objectUrl.value = ''
}

async function load(): Promise<void> {
  const current = ++requestId
  if (!props.src) {
    release()
    return
  }
  try {
    const blob = props.src.startsWith('/api/pilots/')
      ? await flightlogApi.pilots.image(props.src)
      : await flightlogApi.models.image(props.src)
    const url = URL.createObjectURL(blob)
    if (current !== requestId) {
      URL.revokeObjectURL(url)
      return
    }
    release()
    objectUrl.value = url
  } catch {
    if (current === requestId) release()
  }
}

watch(() => [props.src, props.version], load, { immediate: true })
onBeforeUnmount(() => {
  requestId++
  release()
})
</script>

<style scoped>
.model-image { display: inline-grid; flex: 0 0 auto; overflow: hidden; place-items: center; background: var(--c-eef2ec); border: 1px solid var(--c-dfe7dc); border-radius: 4px; }
.model-image-sm { width: 40px; height: 40px; }
.model-image-lg { width: 112px; height: 112px; }
.model-image-avatar { width: 32px; height: 32px; border-radius: 50%; }
.model-image img { width: 100%; height: 100%; object-fit: cover; }
.model-image-fallback { display: grid; width: 100%; height: 100%; place-items: center; color: var(--c-8b998e); }
</style>
