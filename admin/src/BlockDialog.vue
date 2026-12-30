<script setup lang="ts">
// The dialog in which an author fills in one block. It works on a copy: only Save hands it over, and nothing is sent to
// the server before the page itself is saved. Each opening is a new instance (BlocksEditor gives it a new key).
//
// The U... components are the admin app's, found by name at runtime, so nothing imports them.
import { computed, nextTick, ref, shallowRef, useTemplateRef, watch, type FunctionalComponent } from 'vue'
import type { RecordValue, RecordView } from '../plugin-api'
import { contentOf, missingIn, sortByField, withoutMoved } from './blocks'
import FormTabs from './FormTabs.vue'
import { tabsFor, tabsWithErrors, type FormTab } from './tabs'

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
  /** The block's tabs, when it has more than one. */
  tabs?: FormTab[]
}>()
const emit = defineEmits<{
  'update:open': [open: boolean]
  save: [record: RecordValue]
  /** The dialog has gone from the screen. Prevent the event's default to put the focus somewhere yourself. */
  closed: [event: Event]
}>()
const { EntryForm } = window.AquilaAdmin.components

const content = computed(() => contentOf(props.type))
const draft = shallowRef(props.record)
// Set only when there is something new to show. The admin's list looks up the positions in the messages each time it is
// handed them, and then keeps each with its record while the author moves records about.
const shownErrors = shallowRef(sortByField(content.value, props.errors))
/** The messages in `shownErrors`, unsorted, and the block whose positions they name. */
let shown = { errors: props.errors, at: props.record }
function show(errors: Record<string, string>) {
  shown = { errors, at: draft.value }
  shownErrors.value = sortByField(content.value, errors)
}

// ---- tabs
const bar = computed(() => tabsFor(content.value.fields, props.tabs))
const marked = computed(() => tabsWithErrors(bar.value, shownErrors.value.byField, shownErrors.value.nested))
/** The name of the tab that was asked for; until then it is the first with an error, or else the first. */
const chosen = ref<string>()
const active = computed(() => bar.value.find((tab) => tab.name === (chosen.value ?? marked.value[0])) ?? bar.value[0])
const sections = computed(() => [{ label: null, keys: active.value?.keys ?? content.value.fields.map((field) => field.key) }])
// The admin's form draws the fields of a tab anew each time it is shown, and its list then looks up the positions in the
// messages again. So those inside a value that has changed meanwhile would land on the wrong record.
watch(
  () => active.value?.name,
  () => {
    const left = withoutMoved(shown.errors, shown.at, draft.value)
    if (Object.keys(left).length < Object.keys(shown.errors).length) show(left)
  },
)
/** Without tabs the form stands by itself. */
const Bare: FunctionalComponent = (_, { slots }) => slots.default?.()

const body = useTemplateRef<HTMLElement>('body')
async function save() {
  // Only what is certainly wrong. All other rules are the server's, and are checked when the page is saved.
  const missing = missingIn(content.value, draft.value, props.records)
  if (Object.keys(missing).length) {
    show({ ...withoutMoved(props.errors, props.record, draft.value), ...missing })
    // To where something is missing: a message of the server elsewhere does not stop the Save.
    const { byField, nested } = sortByField(content.value, missing)
    chosen.value = tabsWithErrors(bar.value, byField, nested)[0] ?? chosen.value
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
    // With tabs the form opens on the tab of an error, and the focus goes to the field that is wrong.
    const wrong = bar.value.length ? body.value?.querySelector<HTMLElement>('[aria-invalid="true"]') : null
    const first = wrong ?? body.value?.querySelector<HTMLElement>('input, textarea, [contenteditable="true"]')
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
        <component
          :is="bar.length ? FormTabs : Bare"
          v-bind="bar.length ? { tabs: bar, marked, modelValue: active.name, 'onUpdate:modelValue': (name: string) => (chosen = name) } : {}"
        >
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
        </component>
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
