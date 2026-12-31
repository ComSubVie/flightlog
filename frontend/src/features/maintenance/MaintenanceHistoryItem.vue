<template>
  <article class="maintenance-entry">
    <div class="maintenance-row">
      <CalendarDays :size="16" />
      <div><strong>{{ formatDate(entry.date) }}</strong><span>{{ entry.testEntry ? 'Test entry' : 'Service record' }}</span></div>
      <button class="button button-quiet notes-toggle" type="button" :aria-expanded="expanded" @click="toggle">
        <MessageSquare :size="14" /> Notes & audit
      </button>
      <button v-if="canCorrect" class="button button-quiet" type="button" @click="$emit('correct', entry)"><Pencil :size="13" /> Correct</button>
    </div>

    <div v-if="expanded" class="history-details">
      <AsyncState :busy="busy" :error="error" :empty="comments.length + audit.length === 0" empty-title="No entry notes" empty-message="Comments and changes for this maintenance record are kept here." @retry="loadDetails">
        <div class="entry-activity">
          <div v-for="comment in comments" :key="`comment-${comment.id}`" class="entry-event">
            <MessageSquare :size="13" /><div><strong>{{ comment.authorUsername }}</strong><span>{{ comment.text }}</span><time>{{ formatDate(comment.createdAt) }}</time></div>
          </div>
          <div v-for="event in audit" :key="`audit-${event.id}`" class="entry-event entry-audit">
            <History :size="13" /><div><strong>{{ humanize(event.action) }}</strong><span>{{ event.summary ?? 'No summary' }} · {{ event.actorUsername ?? 'Unknown actor' }}</span><time>{{ formatDate(event.createdAt) }}</time></div>
          </div>
        </div>
      </AsyncState>
      <div class="entry-pagers">
        <PaginationBar v-if="commentPageData && commentPageData.totalPages > 1" :page="commentPage" :total-pages="commentPageData.totalPages" :total-elements="commentPageData.totalElements" @change="loadComments($event)" />
        <PaginationBar v-if="auditPageData && auditPageData.totalPages > 1" :page="auditPage" :total-pages="auditPageData.totalPages" :total-elements="auditPageData.totalElements" @change="loadAudit($event)" />
      </div>
      <form class="entry-comment" @submit.prevent="addComment">
        <label class="sr-only" :for="`maintenance-comment-${entry.id}`">Add a comment to this maintenance entry</label>
        <input :id="`maintenance-comment-${entry.id}`" v-model.trim="draft" class="form-control" maxlength="2000" placeholder="Add a note" required />
        <button class="button button-secondary" type="submit" :disabled="!draft || saving"><Send :size="14" /> Add</button>
      </form>
      <p v-if="actionError" class="field-error" role="alert">{{ actionError }}</p>
      <AttachmentSection target-type="maintenance" :target-id="Number(entry.id)" :can-manage="canManage" />
    </div>
  </article>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { CalendarDays, History, MessageSquare, Pencil, Send } from '@lucide/vue'
import AsyncState from '../../components/AsyncState.vue'
import PaginationBar from '../../components/PaginationBar.vue'
import AttachmentSection from '../attachments/AttachmentSection.vue'
import { ApiError } from '../../api/client'
import type { AuditResponse, CommentResponse, MaintenanceResponse, PageResponse } from '../../api/types'
import { flightlogApi } from '../../services/flightlogApi'

const props = defineProps<{ entry: MaintenanceResponse; canCorrect: boolean; canManage: boolean }>()
defineEmits<{ correct: [entry: MaintenanceResponse] }>()
const expanded = ref(false)
const busy = ref(false)
const saving = ref(false)
const error = ref('')
const actionError = ref('')
const draft = ref('')
const comments = ref<CommentResponse[]>([])
const audit = ref<AuditResponse[]>([])
const commentPage = ref(0)
const auditPage = ref(0)
const commentPageData = ref<PageResponse<CommentResponse> | null>(null)
const auditPageData = ref<PageResponse<AuditResponse> | null>(null)

function formatDate(value?: string): string {
  if (!value) return '—'
  return new Intl.DateTimeFormat('en', { dateStyle: 'medium', ...(value.includes('T') ? { timeStyle: 'short' as const } : {}) }).format(new Date(value))
}

function humanize(value?: string): string {
  return (value ?? 'Unknown event').replaceAll('_', ' ').toLowerCase().replace(/(^| )\w/g, (letter) => letter.toUpperCase())
}

async function toggle(): Promise<void> {
  expanded.value = !expanded.value
  if (expanded.value && comments.value.length === 0 && audit.value.length === 0) await loadDetails()
}

async function loadDetails(): Promise<void> {
  busy.value = true
  error.value = ''
  try {
    await Promise.all([loadComments(), loadAudit()])
  } catch (cause) {
    error.value = cause instanceof ApiError ? cause.message : 'Unable to load maintenance history.'
  } finally {
    busy.value = false
  }
}

async function loadComments(page = commentPage.value): Promise<void> {
  commentPage.value = page
  commentPageData.value = await flightlogApi.comments.list('maintenance', Number(props.entry.id), page)
  comments.value = commentPageData.value.content
}

async function loadAudit(page = auditPage.value): Promise<void> {
  auditPage.value = page
  auditPageData.value = await flightlogApi.audit.list('maintenance', Number(props.entry.id), page)
  audit.value = auditPageData.value.content
}

async function addComment(): Promise<void> {
  if (!draft.value) return
  saving.value = true
  actionError.value = ''
  try {
    await flightlogApi.comments.add('maintenance', Number(props.entry.id), { text: draft.value })
    draft.value = ''
    await Promise.all([loadComments(0), loadAudit(0)])
  } catch (cause) {
    actionError.value = cause instanceof ApiError ? cause.message : 'Unable to add comment.'
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.maintenance-entry { border-bottom: 1px solid var(--c-edf0ec); }
.maintenance-entry:last-child { border-bottom: 0; }
.maintenance-row { display: flex; min-height: 50px; align-items: center; gap: 12px; color: var(--c-73847a); }
.maintenance-row > div { display: grid; gap: 3px; flex: 1; }
.maintenance-row strong { color: var(--c-3f5045); font-size: 11px; }
.maintenance-row span { color: var(--c-96a198); font-size: 9px; }
.notes-toggle { white-space: nowrap; }
.history-details { display: grid; gap: 9px; padding: 12px; background: var(--c-f7f9f5); border: 1px solid var(--c-e8ede6); border-radius: 4px; }
.entry-activity { display: grid; gap: 9px; }
.entry-event { display: flex; gap: 9px; color: var(--c-72847a); }
.entry-event > div { display: grid; gap: 3px; }
.entry-event strong { color: var(--c-47584c); font-size: 10px; }
.entry-event span { color: var(--c-7d8b81); font-size: 10px; }
.entry-event time { color: var(--c-9ba69d); font-family: 'DM Mono', monospace; font-size: 8px; }
.entry-audit { color: var(--c-719278); }
.entry-pagers { display: grid; }
.entry-pagers :deep(.pager) { padding: 6px 0; border-top: 0; }
.entry-comment { display: flex; gap: 7px; }
.entry-comment .form-control { min-height: 34px; }
.entry-comment .button { min-height: 34px; }
@media (max-width: 580px) { .maintenance-row { align-items: flex-start; flex-wrap: wrap; padding: 10px 0; } .maintenance-row > div { min-width: 55%; } .notes-toggle { margin-left: 26px; } }
</style>