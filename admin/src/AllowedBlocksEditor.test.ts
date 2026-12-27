import { flushPromises, mount, type DOMWrapper } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, h, reactive } from 'vue'
import type { FieldPlace, FieldView, RecordValue, RecordView } from '../plugin-api'
import AllowedBlocksEditor from './AllowedBlocksEditor.vue'
import { UButton, UDropdownMenu, UIcon } from './testStubs'

const f = (key: string, label: string, type: string, options: FieldView['options'] = null) =>
  ({ key, label, help: null, type, required: false, listed: false, searchable: false, filterable: false, options }) as FieldView

const field = f('blocks', 'Blocks allowed in this slot', 'repeater', { records: ['allowed-block'], mixed: false })
const records: Record<string, RecordView> = {
  'allowed-block': {
    name: 'allowed-block',
    label: 'Allowed block',
    fields: [
      f('block', 'Block', 'select', { values: ['hero', 'rich-text'], labels: { hero: 'Hero', 'rich-text': 'Rich text' } }),
      f('name', 'Name', 'text', { maxLength: 200 }),
      f('cssClass', 'CSS class', 'text', { maxLength: 200 }),
    ],
  },
}
const row = (id: string, block = 'hero', name = '', cssClass = ''): RecordValue => ({ _type: 'allowed-block', _id: id, block, name, cssClass })

// Stand-ins for the admin's own components: as little as the editor needs of each.
const UFormField = defineComponent({
  props: ['label', 'error', 'orientation'],
  setup: (props, { slots }) => () => h('div', [h('label', [props.label, slots.default?.()]), props.error && h('p', { 'data-test': 'error' }, props.error)]),
})
const UInput = defineComponent({
  props: ['modelValue'],
  emits: ['update:modelValue'],
  setup: (props, { emit }) => () =>
    h('input', { value: props.modelValue, onInput: (e: Event) => emit('update:modelValue', (e.target as HTMLInputElement).value) }),
})

let made = 0
const emptyRecord = vi.fn((type: RecordView, _place?: FieldPlace): RecordValue => ({ ...row(`new-${++made}`), _type: type.name, block: null }))

let mounted: ReturnType<typeof mount> | undefined
afterEach(() => {
  mounted?.unmount()
  emptyRecord.mockClear()
})

/** Draws the editor in a parent that feeds each new list back, as the form does. */
function open(modelValue: unknown, errors?: Record<string, string>) {
  window.AquilaAdmin = { version: 2, records: { emptyRecord } } as unknown as typeof window.AquilaAdmin
  const state = reactive({ rows: modelValue, errors }) as { rows: RecordValue[]; errors?: Record<string, string> }
  const w = mount(
    () =>
      h(AllowedBlocksEditor, {
        field, records, form: {}, record: { _type: 'template-slot', _id: 's' }, error: undefined, errors: state.errors, modelValue: state.rows,
        'onUpdate:modelValue': (v: RecordValue[]) => (state.rows = v),
      }),
    { attachTo: document.body, global: { components: { UButton, UDropdownMenu, UFormField, UIcon, UInput } } },
  )
  mounted = w
  const rows = () => w.findAll('[data-test="allowed-block"]')
  return { w, state, rows, ids: () => state.rows.map((r) => r._id) }
}

const label = (r: DOMWrapper<Element>) => r.get('[data-test="block"]').text()
const input = (r: DOMWrapper<Element>, name: string) => r.findAll('label').find((l) => l.text().startsWith(name))!.get('input')
const errorsIn = (r: DOMWrapper<Element>) => r.findAll('[data-test="error"]').map((e) => e.text())
const handle = (r: DOMWrapper<Element>) => r.get('[data-test="drag-handle"]')

describe('AllowedBlocksEditor', () => {
  it('shows a row per allowed block, with its label, name and class', () => {
    const { rows, w } = open([row('a', 'hero', 'Large banner', 'banner-lg'), row('b', 'rich-text')])
    expect(rows().map(label)).toEqual(['Hero', 'Rich text'])
    expect(input(rows()[0], 'Name').element.value).toBe('Large banner')
    expect(input(rows()[0], 'CSS class').element.value).toBe('banner-lg')
    // A row without a name is offered under the block's own label.
    expect(input(rows()[1], 'Name').attributes()).toMatchObject({ placeholder: 'Rich text', maxlength: '200' })
    expect(w.get('[role="group"]').attributes('aria-label')).toBe('Blocks allowed in this slot')
    expect(w.get('[role="group"]').attributes()).not.toHaveProperty('records')
  })

  it('adds a row for the chosen block, with an id of its own', async () => {
    const { w, state } = open([row('a')])
    const choices = w.findAll('[data-test="choice"]')
    expect(choices.map((c) => c.text())).toEqual(['Hero', 'Rich text'])

    await choices[1].trigger('click')
    // The same block may be there more than once.
    await w.findAll('[data-test="choice"]')[1].trigger('click')

    expect(state.rows).toMatchObject([{ _id: 'a', block: 'hero' }, { block: 'rich-text', _type: 'allowed-block' }, { block: 'rich-text' }])
    expect(new Set(state.rows.map((r) => r._id)).size).toBe(3)
    expect(emptyRecord).toHaveBeenCalledWith(records['allowed-block'], { typeApiId: 'page-template', path: 'slots.blocks' })
  })

  it('adds the first row to a value that is null', async () => {
    const { w, state } = open(null)
    await w.findAll('[data-test="choice"]')[0].trigger('click')
    expect(state.rows).toMatchObject([{ block: 'hero' }])
  })

  it('edits the name and the class, leaving the given list alone', async () => {
    const given = Object.freeze([Object.freeze(row('a')), Object.freeze(row('b'))])
    const { rows, state } = open(given)
    await input(rows()[1], 'Name').setValue('Small banner')
    await input(rows()[1], 'CSS class').setValue('banner-sm')
    expect(state.rows).toEqual([row('a'), row('b', 'hero', 'Small banner', 'banner-sm')])
  })

  it('removes a row and moves the focus to the one that took its place', async () => {
    const { rows, ids } = open([row('a'), row('b'), row('c')])
    await rows()[1].get('[data-test="remove"]').trigger('click')
    await flushPromises()
    expect(ids()).toEqual(['a', 'c'])
    expect(document.activeElement).toBe(rows()[1].get('[data-test="remove"]').element)
  })

  it('reorders by dragging a row by its handle', async () => {
    const { rows, ids } = open([row('a'), row('b'), row('c')])
    await handle(rows()[0]).trigger('dragstart')
    await rows()[2].trigger('dragover')
    await rows()[2].trigger('drop')
    expect(ids()).toEqual(['b', 'c', 'a'])
  })

  it('reorders with the buttons, keeping the ids and the focus', async () => {
    const { rows, ids } = open([row('a'), row('b'), row('c')])
    const button = (i: number, name: string) => rows()[i].get(`[aria-label="${name}"]`)
    const disabled = (name: string) => rows().map((_, i) => button(i, name).attributes('disabled') !== undefined)
    expect(disabled('Move up')).toEqual([true, false, false])
    expect(disabled('Move down')).toEqual([false, false, true])

    ;(button(0, 'Move down').element as HTMLElement).focus()
    await button(0, 'Move down').trigger('click')
    await flushPromises()
    expect(ids()).toEqual(['b', 'a', 'c'])
    expect(document.activeElement).toBe(button(1, 'Move down').element)

    await button(1, 'Move up').trigger('click')
    await flushPromises()
    expect(ids()).toEqual(['a', 'b', 'c'])
    // It is first now, so its "up" is disabled and "down" takes over.
    expect(document.activeElement).toBe(button(0, 'Move down').element)
  })

  it('leaves other drags alone, and one that was given up', async () => {
    const { rows, ids } = open([row('a'), row('b')])
    const over = new Event('dragover', { bubbles: true, cancelable: true })
    rows()[1].element.dispatchEvent(over)
    expect(over.defaultPrevented).toBe(false)
    await rows()[1].trigger('drop')

    await handle(rows()[0]).trigger('dragstart')
    await handle(rows()[0]).trigger('dragend')
    await rows()[1].trigger('drop')
    expect(ids()).toEqual(['a', 'b'])
  })

  it('shows an error beside the input it belongs to', () => {
    const { rows } = open([row('a'), row('b')], { '[1].cssClass': 'may only hold letters' })
    expect(errorsIn(rows()[0])).toEqual([])
    const [name, css] = rows()[1].findAll('label').map((l) => l.element.parentElement!)
    expect(name.textContent).not.toContain('may only hold')
    expect(css.textContent).toContain('may only hold letters')
  })

  it('keeps an error with its row when the rows move, until the next save', async () => {
    const { rows, state } = open([row('a'), row('b')], { '[1].cssClass': 'wrong' })
    await rows()[0].get('[data-test="remove"]').trigger('click')
    expect(rows().map(errorsIn)).toEqual([['wrong']])
    state.errors = undefined
    await flushPromises()
    expect(rows().map(errorsIn)).toEqual([[]])
  })

  it('shows every other error too: about the block, the row, or something it has no input for', () => {
    const { w, rows } = open([row('a')], { '[0].block': 'is not an option', '[0]': 'is odd', '[0].other': 'is wrong', '[7].name': 'too long' })
    expect(rows()[0].findAll('[data-test="row-errors"] li').map((e) => e.text())).toEqual(['is not an option', 'is odd', 'other: is wrong'])
    expect(w.get('[data-test="other-errors"]').text()).toBe('[7].name: too long')
  })

  it('marks a block type that is no longer in the code', () => {
    const { rows } = open([row('a', 'quote')])
    expect(label(rows()[0])).toBe('quote (no longer available)')
  })

  it('keeps a row that could not be read as it is, and lets it be removed', async () => {
    const unread: RecordValue = { _type: 'allowed-block', _id: 'u', _unknown: true, _reason: 'name: 5 is not text', name: 5 }
    const gone: RecordValue = { _type: 'old-row', _unknown: true }
    const { rows, state } = open([row('a'), unread, gone])
    expect(rows()[1].text()).toContain("Can't be read: name: 5 is not text")
    expect(rows()[2].text()).toContain('Unknown type old-row')
    expect(rows()[1].find('input').exists()).toBe(false)
    expect(rows()[1].find('[aria-label="Move up"]').exists()).toBe(false)

    await input(rows()[0], 'Name').setValue('X')
    expect(state.rows.slice(1)).toEqual([unread, gone])
    await rows()[1].get('[data-test="remove"]').trigger('click')
    expect(state.rows).toEqual([row('a', 'hero', 'X'), gone])
  })
})
