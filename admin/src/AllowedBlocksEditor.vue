<script setup lang="ts">
// The blocks a slot allows, as a compact table: choosing a block type adds a row, and each row is one line with the
// type, the name and the CSS class that blocks added from it get. It takes the place of the admin's list of cards, which
// would add an empty card with the type still to be chosen.
//
// The U... components are the admin app's, found by name at runtime, so nothing imports them.
import { computed, nextTick, ref, shallowRef, useTemplateRef, watch } from 'vue'
import type { FieldEditorProps, FieldView, RecordValue } from '../plugin-api'
import { isUnread as unreadIn, keyOf as keyIn, moveByButton, startDrag } from './records'

const props = defineProps<FieldEditorProps<RecordValue[] | null>>()
const emit = defineEmits<{ 'update:modelValue': [value: RecordValue[]] }>()

/** Where this editor is registered (main.ts); the admin wants to know when it makes a record. */
const PLACE = { typeApiId: 'page-template', path: 'slots.blocks' }

const rows = computed(() => props.modelValue ?? [])

// ---- the row's class, as the server describes it
const rowType = computed(() => props.records[(props.field.options?.records as string[])[0]])
const fieldOf = (key: string) => rowType.value.fields.find((f) => f.key === key)
/** The fields with an input in the row. */
const inputs = computed(() => ['name', 'cssClass'].map(fieldOf).filter((f): f is FieldView => !!f))
const maxLength = (field: FieldView) => (field.options?.maxLength as number | undefined) ?? undefined

const blockTypes = computed(() => {
  const { values = [], labels = {} } = (fieldOf('block')?.options ?? {}) as { values?: string[]; labels?: Record<string, string> }
  return new Map(values.map((value) => [value, labels[value] ?? value]))
})
const choices = computed(() => [...blockTypes.value].map(([block, label]) => ({ label, onSelect: () => add(block) })))
const labelOf = (row: RecordValue) => blockTypes.value.get(String(row.block)) ?? `${row.block ?? ''} (no longer available)`.trim()

const isUnread = (row: RecordValue) => unreadIn(row, props.records)
const keyOf = (row: RecordValue) => keyIn(row, props.records)

// ---- errors
interface RowErrors {
  /** Beside an input, by field key. */
  byInput: Record<string, string>
  /** All others, below the row. */
  own: string[]
}
const rowErrors = shallowRef(new Map<string, RowErrors>())
const otherErrors = shallowRef<string[]>([])
// The server names a row by its position in the list that was sent. The rows may move before the next save, so the
// positions are looked up once, when the errors arrive.
watch(
  () => props.errors,
  (errors) => {
    const byRow = new Map<string, RowErrors>()
    const other: string[] = []
    for (const [path, message] of Object.entries(errors ?? {})) {
      const [, index, key] = /^\[(\d+)\]\.?(.*)$/.exec(path) ?? []
      const row = rows.value[Number(index)]
      if (!row) {
        other.push(`${path}: ${message}`)
        continue
      }
      const found = byRow.get(keyOf(row)) ?? { byInput: {}, own: [] }
      byRow.set(keyOf(row), found)
      if (!isUnread(row) && inputs.value.some((f) => f.key === key)) found.byInput[key] = message
      // The block has no input, but its label is all the row starts with: no need to name the field.
      else found.own.push(!key || key === 'block' ? message : `${key}: ${message}`)
    }
    rowErrors.value = byRow
    otherErrors.value = other
  },
  { immediate: true },
)

// ---- changing the list
const root = useTemplateRef<HTMLElement>('root')
const list = useTemplateRef<HTMLElement>('list')

function add(block: string) {
  emit('update:modelValue', [...rows.value, { ...window.AquilaAdmin.records.emptyRecord(rowType.value, PLACE), block }])
}

function set(index: number, key: string, value: unknown) {
  emit('update:modelValue', rows.value.map((row, i) => (i === index ? { ...row, [key]: String(value ?? '') } : row)))
}

function move(from: number, to: number) {
  const next = [...rows.value]
  const [moved] = next.splice(from, 1)
  next.splice(to, 0, moved)
  emit('update:modelValue', next)
}

async function remove(index: number) {
  emit('update:modelValue', rows.value.filter((_, i) => i !== index))
  await nextTick()
  // The pressed button is gone; keyboard users continue at the row that took its place, or at Add.
  const next = list.value?.children[Math.min(index, rows.value.length - 1)]
  const button = next?.querySelector<HTMLElement>('[data-test="remove"]') ?? root.value?.querySelector<HTMLElement>('button')
  button?.focus()
}

// Drag events bubble up from everything in a row, such as text dropped in an input. Only a drag that started at one of
// this table's own handles sets dragFrom; everything else is left alone.
const dragFrom = ref<number | null>(null)
function grab(event: DragEvent, index: number) {
  startDrag(event, '[data-test="allowed-block"]')
  dragFrom.value = index
}
function dragOver(event: DragEvent) {
  if (dragFrom.value !== null) event.preventDefault()
}
function drop(event: DragEvent, to: number) {
  const from = dragFrom.value
  if (from === null) return
  event.preventDefault()
  dragFrom.value = null
  if (from !== to) move(from, to)
}
</script>

<template>
  <div ref="root" role="group" :aria-label="field.label">
    <div class="add">
      <UDropdownMenu :items="choices" :content="{ align: 'end' }">
        <UButton icon="i-lucide-plus" label="Add" size="sm" color="neutral" variant="outline" data-test="add" />
      </UDropdownMenu>
    </div>
    <div ref="list">
      <div
        v-for="(row, i) in rows"
        :key="keyOf(row)"
        role="group"
        :aria-label="isUnread(row) ? 'Unreadable row' : labelOf(row)"
        class="row"
        :class="{ dragged: dragFrom === i }"
        data-test="allowed-block"
        @dragover="dragOver"
        @drop="drop($event, i)"
      >
        <div class="line">
          <p v-if="isUnread(row)" class="unread">{{ row._reason ? `Can't be read: ${row._reason}` : `Unknown type ${row._type}` }}</p>
          <template v-else>
            <span draggable="true" title="Drag to reorder" aria-hidden="true" class="handle" data-test="drag-handle" @dragstart="grab($event, i)" @dragend="dragFrom = null">
              <UIcon name="i-lucide-grip-vertical" />
            </span>
            <!-- The handle is for the mouse only. Removing a row and adding it again is no way to move it: the new row
                 has another id, so blocks already placed would lose their name and class. -->
            <span class="moves">
              <UButton icon="i-lucide-arrow-up" size="xs" color="neutral" variant="ghost" aria-label="Move up" :disabled="i === 0" @click="moveByButton($event, -1, () => move(i, i - 1))" />
              <UButton icon="i-lucide-arrow-down" size="xs" color="neutral" variant="ghost" aria-label="Move down" :disabled="i === rows.length - 1" @click="moveByButton($event, 1, () => move(i, i + 1))" />
            </span>
            <span class="block" data-test="block">{{ labelOf(row) }}</span>
            <!-- Each input has a form field of its own: it would otherwise take the id and the error of the one around this whole table. -->
            <UFormField v-for="f in inputs" :key="f.key" :label="f.label" :error="rowErrors.get(keyOf(row))?.byInput[f.key]" orientation="horizontal" class="input">
              <UInput
                :model-value="(row[f.key] as string | null) ?? ''"
                :maxlength="maxLength(f)"
                :placeholder="f.key === 'name' ? blockTypes.get(String(row.block)) : undefined"
                size="sm"
                class="text"
                @update:model-value="set(i, f.key, $event)"
              />
            </UFormField>
          </template>
          <UButton icon="i-lucide-x" size="xs" color="neutral" variant="ghost" class="remove" aria-label="Remove" data-test="remove" @click="remove(i)" />
        </div>
        <ul v-if="rowErrors.get(keyOf(row))?.own.length" class="errors" data-test="row-errors">
          <li v-for="message in rowErrors.get(keyOf(row))!.own" :key="message">{{ message }}</li>
        </ul>
      </div>
    </div>
    <ul v-if="otherErrors.length" class="errors" data-test="other-errors">
      <li v-for="message in otherErrors" :key="message">{{ message }}</li>
    </ul>
  </div>
</template>

<!-- The admin's Tailwind classes are not part of what a module may use. The --ui-... colours are Nuxt UI's, which follow
     the dark mode; each has a fallback in case the admin stops offering them. -->
<style scoped>
.add {
  display: flex;
  justify-content: flex-end;
}
.row {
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
  align-items: flex-start; /* an error below an input makes only that part of the line higher */
  gap: 0.25rem 0.75rem;
}
/* As high as an input, so that everything lines up with the first line of the row. */
.handle,
.moves,
.block,
.unread {
  display: flex;
  align-items: center;
  min-height: 1.75rem;
}
.handle {
  cursor: grab;
  color: var(--ui-text-muted, #777);
}
.block,
.unread {
  flex: 1 1 7rem;
  min-width: 0;
  overflow-wrap: anywhere;
  font-size: 0.875rem;
}
.block {
  font-weight: 500;
}
.input {
  flex: 2 1 12rem;
  min-width: 0;
}
/* The part of the form field that holds the input: as wide as the label leaves it. */
.input > :deep(:last-child) {
  flex: 1;
  min-width: 0;
}
.text {
  width: 100%;
}
.remove {
  margin-top: 0.125rem;
}
.errors {
  font-size: 0.875rem;
  color: var(--ui-error, #c00);
}
</style>
