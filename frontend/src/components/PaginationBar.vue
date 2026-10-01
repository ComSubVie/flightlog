<template>
  <div class="pager" aria-label="Pagination">
    <span>PAGE {{ page + 1 }} OF {{ Math.max(totalPages, 1) }} <span class="pager-total">· {{ totalElements }} RECORDS</span></span>
    <div class="pager-actions">
      <button class="icon-button" type="button" aria-label="Previous page" :disabled="page <= 0" @click="$emit('change', page - 1)">
        <ChevronLeft :size="17" />
      </button>
      <button class="icon-button" type="button" aria-label="Next page" :disabled="page + 1 >= totalPages" @click="$emit('change', page + 1)">
        <ChevronRight :size="17" />
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ChevronLeft, ChevronRight } from '@lucide/vue'

defineProps<{ page: number; totalPages: number; totalElements: number }>()
defineEmits<{ change: [page: number] }>()
</script>

<style scoped>
.pager-total { color: #a3ada5; }
</style>