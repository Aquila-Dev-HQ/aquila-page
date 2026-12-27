<script setup lang="ts">
// The dialog in which an author fills in one block. It works on a copy: only Save hands it over, and nothing is sent to
// the server before the page itself is saved. Each opening is a new instance (BlocksEditor gives it a new key).
//
// The U... components are the admin app's, found by name at runtime, so nothing imports them.
import { computed, nextTick, shallowRef, useTemplateRef } from 'vue'
import type { RecordValue, RecordView } from '../plugin-api'
import { contentOf, missingIn, sortByField, withoutMoved } from './blocks'

const props = defineProps<{
  open: boolean
  title: string
  /** The block's class. */
  type: RecordView
  record: RecordValue
  /** The server's messages about this block, by the path inside it. */
  errors: Record<string, string>
  records: Record<string, RecordView>
  /** The values of the whole page, for the editors in the dialog. */
  form: Readonly<Record<string, unknown>>
  /** The element to draw the dialog in. */
  place: HTMLElement
}>()
const emit = defineEmits<{
  'update:open': [open: boolean]
  save: [record: RecordValue]
  /** The dialog has gone from the screen. Prevent the event's default to put the focus somewhere yourself. */
  closed: [event: Event]
}>()
const { EntryForm } = window.AquilaAdmin.components

const content = computed(() => contentOf(props.type))
const sections = computed(() => [{ label: null, keys: content.value.fields.map((field) => field.key) }])

const draft = shallowRef(props.record)
// Set only when there is something new to show. The admin's list looks up the positions in the messages each time it is
// handed them, and then keeps each with its record while the author moves records about.
const shownErrors = shallowRef(sortByField(content.value, props.errors))

const body = useTemplateRef<HTMLElement>('body')
async function save() {
  // Only what is certainly wrong. All other rules are the server's, and are checked when the page is saved.
  const missing = missingIn(content.value, draft.value, props.records)
  if (Object.keys(missing).length) {
    shownErrors.value = sortByField(content.value, { ...withoutMoved(props.errors, props.record, draft.value), ...missing })
    await nextTick()
    body.value?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
    return
  }
  emit('save', draft.value)
  emit('update:open', false)
}

// Handed to the admin's dialog. It has room for the rich-text editor's toolbar, and a click beside it doesn't close it:
// that would throw away what was typed.
const dialog = {
  style: 'max-width: 48rem',
  onInteractOutside: (event: Event) => event.preventDefault(),
  onOpenAutoFocus: (event: Event) => {
    // Otherwise the focus starts at the first button, which is the one that closes.
    const first = body.value?.querySelector<HTMLElement>('input, textarea, [contenteditable="true"]')
    if (!first) return
    event.preventDefault()
    first.focus()
  },
  onCloseAutoFocus: (event: Event) => emit('closed', event),
}
</script>

<template>
  <UModal :open="open" :title="title" :content="dialog" :portal="place" @update:open="emit('update:open', $event)">
    <template #body>
      <div ref="body">
        <ul v-if="shownErrors.own.length" class="errors" data-test="block-errors">
          <li v-for="message in shownErrors.own" :key="message">{{ message }}</li>
        </ul>
        <p v-if="!content.fields.length">This block has nothing to fill in.</p>
        <!-- The type and path tell the form where it is, so it finds an editor that a module registered for a field
             inside a block, such as ('page', 'blocks.heading'). -->
        <EntryForm
          type-api-id="page"
          path="blocks"
          :model-value="draft"
          :record="draft"
          :fields="content.fields"
          :sections="sections"
          :records="records"
          :form="form"
          :errors="shownErrors.byField"
          :nested="shownErrors.nested"
          @update:model-value="draft = $event"
        />
      </div>
    </template>
    <template #footer>
      <UButton label="Cancel" color="neutral" variant="outline" data-test="cancel-block" @click="emit('update:open', false)" />
      <UButton label="Save block" data-test="save-block" @click="save" />
    </template>
  </UModal>
</template>

<style scoped>
.errors {
  margin-bottom: 1rem;
  font-size: 0.875rem;
  color: var(--ui-error, #c00);
}
</style>
