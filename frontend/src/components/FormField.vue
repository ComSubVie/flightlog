<template>
  <div class="form-field" :class="$attrs.class">
    <label class="field-label" :for="fieldId">{{ label }}<span v-if="required" class="required-mark"> *</span></label>
    <slot />
    <span v-if="error" class="field-error">{{ error }}</span>
    <span v-else-if="hint" class="field-hint">{{ hint }}</span>
  </div>
</template>

<script setup lang="ts">
defineOptions({ inheritAttrs: false })
defineProps<{ label: string; fieldId: string; error?: string; hint?: string; required?: boolean }>()
</script>

<style scoped>
.required-mark { color: var(--c-d75d3d); }
</style>