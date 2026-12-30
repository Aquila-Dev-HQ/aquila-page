<script setup lang="ts">
// The blocks of a page, under the slots of its template: adding and editing in a dialog, reordering within a slot, and
// removing. It takes the place of the admin's list of cards, which knows nothing of slots. The page's own Save sends it
// all; nothing here does.
//
// A page in the trash is shown inert (nothing in the form reacts), and an editor is not told so: the lines can be read
// there, but not opened.
//
// The U... components are the admin app's, found by name at runtime, so nothing imports them.
import { computed, onMounted, onUnmounted, ref, shallowRef, useTemplateRef, watch } from 'vue'
import type { FieldEditorProps, RecordValue, RecordView } from '../plugin-api'
import BlockDialog from './BlockDialog.vue'
import {
  addBlock,
  contentOf,
  errorsFor,
  groupBlocks,
  moveWithinSlot,
  sortByField,
  withoutMoved,
  type AllowedRow,
  type PlacedBlock,
  type SlotGroup,
  type TemplateData,
} from './blocks'
import { keyOf, moveByButton, startDrag } from './records'
import type { FormTab } from './tabs'

const props = defineProps<FieldEditorProps<RecordValue[] | null>>()
const emit = defineEmits<{ 'update:modelValue': [value: RecordValue[]] }>()
const admin = window.AquilaAdmin

/** Where this editor is registered (main.ts); the admin wants to know when it makes a record. */
const PLACE = { typeApiId: 'page', path: 'blocks' }

const blocks = computed(() => props.modelValue ?? [])
const key = (block: RecordValue) => keyOf(block, props.records)

// ---- the template
const template = shallowRef<TemplateData | null>(null)
const status = ref<'none' | 'loading' | 'ready' | 'failed'>('none')
const problem = ref('')
const attempt = ref(0)
// The form holds a link: the template's id and title. Its slots are asked for.
const templateId = computed(() => (props.form.template as { id: number } | null | undefined)?.id)
watch(
  [templateId, attempt],
  async ([id], _, onCleanup) => {
    // The author may choose another template before the answer is in. The clean-up runs when the watch starts again, so
    // an answer or a failure that comes after that is left alone.
    let superseded = false
    onCleanup(() => (superseded = true))
    template.value = null
    if (id === undefined) {
      status.value = 'none'
      return
    }
    status.value = 'loading'
    try {
      const item = await admin.api<{ data: TemplateData }>('GET', `/types/page-template/items/${id}`)
      if (superseded) return
      template.value = item.data
      status.value = 'ready'
    } catch (e) {
      if (superseded) return
      const detail = (e as { detail?: string }).detail
      problem.value = `Could not load the template${detail ? `: ${detail}` : ''}`
      status.value = 'failed'
    }
  },
  { immediate: true },
)

// ---- the tabs of the dialogs
/** By the name of the block's class; a class with one tab is not in it. */
const tabs = shallowRef<Record<string, FormTab[]>>({})
// No dialog waits for this: without the answer it shows all fields in one list.
onMounted(async () => {
  try {
    // An answer without a body is undefined.
    const answer = await admin.api<Record<string, FormTab[]> | null | undefined>('GET', '/page/block-tabs')
    tabs.value = answer ?? {}
  } catch (e) {
    console.error('Could not load the tabs of the blocks', e)
  }
})

// ---- the groups
/** A slot, or without a key the blocks that are in none of the template's slots. */
type Group = Omit<SlotGroup, 'key'> & { key: string | null }
const groups = computed((): Group[] => {
  if (status.value === 'loading') return [] // the blocks would all seem to be in no slot for a moment
  const { slots, notShown } = groupBlocks(blocks.value, template.value, props.records)
  if (!notShown.length) return slots
  return [...slots, { key: null, label: template.value ? 'Not shown by this template' : 'Blocks on this page', rows: [], blocks: notShown }]
})

const typeOf = (block: RecordValue): RecordView | undefined => props.records[block._type]
function summaryOf({ block, unknown }: PlacedBlock): string {
  const text = unknown ? '' : admin.records.recordSummary(block, contentOf(typeOf(block)!))
  return text && `"${text}"`
}
function unreadText(block: RecordValue): string {
  if (!block._reason) return `Unknown type ${block._type}`
  return `${typeOf(block)?.label ?? block._type} can't be read: ${block._reason}`
}

// ---- errors
const blockErrors = shallowRef(new Map<string, Record<string, string>>())
const otherErrors = shallowRef<string[]>([])
// The server names a block by its position in the list that was sent. The blocks may move before the next save, so the
// positions are looked up once, when the errors arrive.
watch(
  () => props.errors,
  (errors) => {
    const byBlock = new Map<string, Record<string, string>>()
    blocks.value.forEach((block, i) => {
      const own = errorsFor(errors, i)
      if (Object.keys(own).length) byBlock.set(key(block), own)
    })
    blockErrors.value = byBlock
    otherErrors.value = Object.entries(errors ?? {})
      .filter(([path]) => !blocks.value[Number(/^\[(\d+)\]/.exec(path)?.[1])])
      .map(([path, message]) => `${path}: ${message}`)
  },
  { immediate: true },
)
/** After an edit: leaves out the messages that may now point at the wrong record inside the block. */
function forgetMoved(before: RecordValue, after: RecordValue) {
  const errors = blockErrors.value.get(key(before))
  if (!errors) return
  const left = withoutMoved(errors, before, after)
  const next = new Map(blockErrors.value)
  if (Object.keys(left).length) next.set(key(before), left)
  else next.delete(key(before))
  blockErrors.value = next
}
/** The messages that the dialog has no field for. The others only mark the line. */
function ownErrors({ block, unknown }: PlacedBlock): string[] {
  const type = unknown ? undefined : contentOf(typeOf(block)!)
  return sortByField(type, blockErrors.value.get(key(block)) ?? {}).own
}

// ---- the dialogs
// The admin's dialog gives the focus back to what had it before, which may be a menu item or a line that is gone by
// then. So each dialog says itself where the focus goes.
const root = useTemplateRef<HTMLElement>('root')
let focusAfter: () => HTMLElement | null | undefined = () => null
function closed(event: Event) {
  event.preventDefault()
  focusAfter()?.focus()
}
const find = (test: string, within: Element | null | undefined = root.value) => within?.querySelector<HTMLElement>(`[data-test="${test}"]`)
const elementOf = (test: string, dataKey: string) =>
  [...(root.value?.querySelectorAll<HTMLElement>(`[data-test="${test}"]`) ?? [])].find((element) => element.dataset.key === dataKey)

interface Editing {
  /** A new number for each opening, so that the dialog starts anew. */
  id: number
  title: string
  type: RecordView
  record: RecordValue
  errors: Record<string, string>
  save: (record: RecordValue) => void
}
// Kept after closing, while the dialog fades out.
const editing = shallowRef<Editing>()
const dialogOpen = ref(false)

// A dialog is normally drawn at the end of the document, and what comes later there covers what comes before. The
// admin's media picker and its "Session expired" dialog are put there when the app starts, so they would open behind
// this one, out of reach. Its own place, right behind the app, is above the page and below those two.
const dialogPlace = document.createElement('div')
onUnmounted(() => dialogPlace.remove())
function openDialog(what: Omit<Editing, 'id'>) {
  let app: HTMLElement = root.value!
  while (app.parentElement && app.parentElement !== document.body) app = app.parentElement
  app.after(dialogPlace)
  editing.value = { ...what, id: (editing.value?.id ?? 0) + 1 }
  dialogOpen.value = true
}

function add(slotKey: string, row: AllowedRow) {
  const type = props.records[row.block]
  focusAfter = () => find('add-block', elementOf('slot', slotKey))
  openDialog({
    title: `Add ${row.name}`,
    type,
    record: admin.records.emptyRecord(type, PLACE),
    errors: {},
    save(record) {
      emit('update:modelValue', addBlock(blocks.value, slotKey, row, record))
      focusAfter = () => find('edit', elementOf('page-block', key(record)))
    },
  })
}

function edit({ block, index, name }: PlacedBlock) {
  focusAfter = () => find('edit', elementOf('page-block', key(block)))
  openDialog({
    title: `Edit ${name}`,
    type: typeOf(block)!,
    record: block,
    errors: blockErrors.value.get(key(block)) ?? {},
    save(record) {
      emit('update:modelValue', blocks.value.map((other, i) => (i === index ? record : other)))
      forgetMoved(block, record)
    },
  })
}

const removing = shallowRef<{ placed: PlacedBlock; slotKey: string | null; position: number }>()
const removeOpen = ref(false)
function askRemove(placed: PlacedBlock, slotKey: string | null, position: number) {
  focusAfter = () => find('remove', elementOf('page-block', key(placed.block)))
  removing.value = { placed, slotKey, position }
  removeOpen.value = true
}
function remove() {
  const { placed, slotKey, position } = removing.value!
  emit('update:modelValue', blocks.value.filter((_, i) => i !== placed.index))
  removeOpen.value = false
  // Keyboard users continue at the line that took its place, or else at the slot's Add.
  focusAfter = () => {
    const group = elementOf('slot', slotKey ?? '')
    const lines = [...(group?.querySelectorAll('[data-test="page-block"]') ?? [])]
    return (lines.length ? find('remove', lines[Math.min(position, lines.length - 1)]) : null) ?? find('add-block', group) ?? find('add-block')
  }
}

// ---- reordering within a slot
function move(slotKey: string, from: number, to: number) {
  emit('update:modelValue', moveWithinSlot(blocks.value, slotKey, from, to))
}
// Drag events bubble up from everything in a line. Only a drag that started at one of this editor's own handles sets
// dragged, and it can only be dropped in its own slot.
const dragged = ref<{ slotKey: string; position: number } | null>(null)
function grab(event: DragEvent, slotKey: string, position: number) {
  startDrag(event, '[data-test="page-block"]')
  dragged.value = { slotKey, position }
}
function dragOver(event: DragEvent, slotKey: string | null) {
  if (dragged.value && dragged.value.slotKey === slotKey) event.preventDefault()
}
function drop(event: DragEvent, slotKey: string | null, to: number) {
  const from = dragged.value
  if (!from || from.slotKey !== slotKey) return
  event.preventDefault()
  dragged.value = null
  if (from.position !== to) move(from.slotKey, from.position, to)
}
</script>

<template>
  <div ref="root" role="group" :aria-label="field.label">
    <p v-if="status === 'none'" class="note">Choose a template to add blocks.</p>
    <p v-else-if="status === 'loading'" class="note">Loading the template…</p>
    <div v-else-if="status === 'failed'" class="failed">
      <UAlert color="error" variant="subtle" :title="problem" />
      <UButton label="Try again" size="sm" color="neutral" variant="outline" data-test="retry" @click="attempt++" />
    </div>
    <p v-else-if="!template?.slots?.length" class="note">This template has no slots.</p>

    <section v-for="group in groups" :key="group.key ?? ''" :data-key="group.key ?? ''" class="slot" data-test="slot">
      <div class="head">
        <h3>{{ group.label }}</h3>
        <UDropdownMenu
          v-if="group.key !== null && group.rows.length"
          :items="group.rows.map((row) => ({ label: row.name, onSelect: () => add(group.key!, row) }))"
          :content="{ align: 'end' }"
        >
          <UButton icon="i-lucide-plus" label="Add block" :aria-label="`Add block to ${group.label}`" size="sm" color="neutral" variant="outline" data-test="add-block" />
        </UDropdownMenu>
      </div>
      <p v-if="group.key !== null && !group.rows.length" class="note">The template allows no blocks here.</p>
      <p v-else-if="!group.blocks.length" class="note">No blocks yet</p>

      <div
        v-for="(placed, i) in group.blocks"
        :key="key(placed.block)"
        :data-key="key(placed.block)"
        role="group"
        :aria-label="placed.unknown ? unreadText(placed.block) : `${placed.name} ${summaryOf(placed)}`.trim()"
        class="block"
        :class="{ dragged: dragged?.slotKey === group.key && dragged?.position === i }"
        data-test="page-block"
        @dragover="dragOver($event, group.key)"
        @drop="drop($event, group.key, i)"
      >
        <div class="line">
          <p v-if="placed.unknown" class="text unread">{{ unreadText(placed.block) }}</p>
          <template v-else>
            <!-- Not for the keyboard: the move buttons do the same there. -->
            <span
              v-if="group.key !== null"
              draggable="true"
              title="Drag to reorder"
              aria-hidden="true"
              class="handle"
              data-test="drag-handle"
              @dragstart="grab($event, group.key, i)"
              @dragend="dragged = null"
            >
              <UIcon name="i-lucide-grip-vertical" />
            </span>
            <span class="text" data-test="heading"><span class="name">{{ placed.name }}</span> <span class="summary">{{ summaryOf(placed) }}</span></span>
          </template>
          <span v-if="placed.rowGone && !placed.unknown" class="mark" data-test="row-gone">No longer offered in this slot</span>
          <span v-if="blockErrors.has(key(placed.block))" class="mark error" data-test="has-errors">Has errors</span>
          <span class="buttons">
            <template v-if="group.key !== null && !placed.unknown">
              <UButton
                icon="i-lucide-arrow-up" size="xs" color="neutral" variant="ghost" aria-label="Move up" :disabled="i === 0"
                @click="moveByButton($event, -1, () => move(group.key!, i, i - 1))"
              />
              <UButton
                icon="i-lucide-arrow-down" size="xs" color="neutral" variant="ghost" aria-label="Move down" :disabled="i === group.blocks.length - 1"
                @click="moveByButton($event, 1, () => move(group.key!, i, i + 1))"
              />
            </template>
            <UButton v-if="!placed.unknown" icon="i-lucide-pencil" size="xs" color="neutral" variant="ghost" aria-label="Edit" data-test="edit" @click="edit(placed)" />
            <UButton icon="i-lucide-x" size="xs" color="neutral" variant="ghost" aria-label="Remove" data-test="remove" @click="askRemove(placed, group.key, i)" />
          </span>
        </div>
        <ul v-if="ownErrors(placed).length" class="errors" data-test="own-errors">
          <li v-for="message in ownErrors(placed)" :key="message">{{ message }}</li>
        </ul>
      </div>
    </section>

    <ul v-if="otherErrors.length" class="errors" data-test="other-errors">
      <li v-for="message in otherErrors" :key="message">{{ message }}</li>
    </ul>

    <BlockDialog
      v-if="editing"
      :key="editing.id"
      v-model:open="dialogOpen"
      :title="editing.title"
      :type="editing.type"
      :record="editing.record"
      :errors="editing.errors"
      :records="records"
      :form="form"
      :place="dialogPlace"
      :tabs="tabs[editing.type.name]"
      @save="editing.save"
      @closed="closed"
    />
    <UModal
      v-model:open="removeOpen"
      title="Remove this block?"
      :description="removing && `${removing.placed.name} ${summaryOf(removing.placed)}`.trim()"
      :content="{ onCloseAutoFocus: closed }"
    >
      <template #footer>
        <UButton label="Cancel" color="neutral" variant="outline" data-test="cancel-remove" @click="removeOpen = false" />
        <UButton label="Remove" color="error" data-test="confirm-remove" @click="remove" />
      </template>
    </UModal>
  </div>
</template>

<!-- The admin's Tailwind classes are not part of what a module may use. The --ui-... colours are Nuxt UI's, which follow
     the dark mode; each has a fallback in case the admin stops offering them. -->
<style scoped>
.slot + .slot {
  margin-top: 1.25rem;
}
.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 1.75rem;
}
.head h3 {
  font-size: 0.875rem;
  font-weight: 600;
}
.note,
.summary,
.handle {
  color: var(--ui-text-muted, #777);
}
.note {
  font-size: 0.875rem;
}
.failed {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 0.5rem;
  margin-bottom: 0.75rem;
}
.block {
  margin-top: 0.5rem;
  padding: 0.25rem 0.5rem;
  border: 1px solid var(--ui-border, #ddd);
  border-radius: 0.375rem;
}
.dragged {
  opacity: 0.5;
}
.line {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.25rem 0.75rem;
}
.handle {
  display: flex;
  cursor: grab;
}
.text {
  flex: 1 1 12rem;
  min-width: 0;
  font-size: 0.875rem;
  overflow-wrap: anywhere;
}
.name {
  font-weight: 500;
}
.mark {
  font-size: 0.75rem;
  color: var(--ui-warning, #b45309);
}
.mark.error,
.errors {
  color: var(--ui-error, #c00);
}
.errors {
  font-size: 0.875rem;
}
.buttons {
  display: flex;
  margin-left: auto;
}
</style>
