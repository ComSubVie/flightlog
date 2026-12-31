<template>
  <FormField label="Image" :field-id="inputId" :error="localError || error" class="form-field-full"
    :hint="hint">
    <div class="image-field">
      <img v-if="previewUrl" class="image-preview" :src="previewUrl" alt="Selected image preview" data-testid="image-preview" />
      <ModelImage v-else-if="currentUrl" :src="currentUrl" :version="version" :alt="currentAlt" size="lg" />
      <span v-else class="image-placeholder" role="img" :aria-label="placeholderAlt"><ImageOff :size="28" /></span>
      <div class="image-controls">
        <input :id="inputId" ref="input" class="form-control" type="file" accept="image/jpeg,image/png" @change="choose" />
        <button v-if="showReset" class="button button-secondary" type="button" :disabled="busy" @click="reset">
          <RotateCcw :size="14" /> {{ resetLabel }}
        </button>
      </div>
    </div>
  </FormField>
</template>

<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import { ImageOff, RotateCcw } from '@lucide/vue'
import FormField from '../../components/FormField.vue'
import ModelImage from '../../components/ModelImage.vue'
import { validateModelImage } from './modelImage'

const props = withDefaults(defineProps<{ inputId: string; modelValue: File | null; currentUrl?: string; version?: number;
  showReset?: boolean; busy?: boolean; error?: string; hint?: string; currentAlt?: string;
  placeholderAlt?: string; resetLabel?: string }>(), {
  hint: 'Optional JPEG or PNG up to 5 MiB. Without an image, a default for the selected type is shown.',
  currentAlt: 'Current model image',
  placeholderAlt: 'Default image for the selected type',
  resetLabel: 'Restore default image',
})
const emit = defineEmits<{ 'update:modelValue': [file: File | null]; reset: [] }>()
const input = ref<HTMLInputElement | null>(null)
const previewUrl = ref('')
const localError = ref('')

function clearPreview(): void {
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value)
  previewUrl.value = ''
}

function choose(event: Event): void {
  const file = (event.target as HTMLInputElement).files?.[0] ?? null
  localError.value = file ? validateModelImage(file) : ''
  if (localError.value) {
    if (input.value) input.value.value = ''
    emit('update:modelValue', null)
    return
  }
  emit('update:modelValue', file)
}

function reset(): void {
  localError.value = ''
  if (input.value) input.value.value = ''
  emit('update:modelValue', null)
  emit('reset')
}

watch(() => props.modelValue, (file) => {
  clearPreview()
  if (file) previewUrl.value = URL.createObjectURL(file)
  else if (input.value) input.value.value = ''
}, { immediate: true })
onBeforeUnmount(clearPreview)
</script>

<style scoped>
.image-field { display: flex; flex-wrap: wrap; align-items: center; gap: 14px; }
.image-preview, .image-placeholder { display: grid; width: 112px; height: 112px; flex: 0 0 auto; place-items: center; object-fit: cover; color: var(--c-8b998e); background: var(--c-eef2ec); border: 1px solid var(--c-dfe7dc); border-radius: 4px; }
.image-controls { display: grid; min-width: 220px; flex: 1; gap: 9px; }
</style>
