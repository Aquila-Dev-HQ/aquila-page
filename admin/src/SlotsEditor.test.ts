import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, h, reactive } from 'vue'
import type { FieldView, RecordValue } from '../plugin-api'
import SlotsEditor from './SlotsEditor.vue'
import { UAlert } from './testStubs'

const field = { key: 'slots', label: 'Slots', type: 'repeater', options: { records: ['template-slot'], mixed: false } } as unknown as FieldView
const records = { 'template-slot': { name: 'template-slot', label: 'Template slot', fields: [] } }
const slot = (key: unknown): RecordValue => ({ _type: 'template-slot', _id: `id-${key}`, key, blocks: [] })

// Stand-ins for the admin's own components. This list only keeps what it was given and lets a test report a change.
const RepeaterField = defineComponent({
  inheritAttrs: false,
  props: ['field', 'modelValue', 'error', 'errors', 'records', 'form', 'record'],
  emits: ['update:modelValue'],
  setup: () => () => h('div', { 'data-test': 'repeater' }),
})

const api = vi.fn()
const FILES = [
  { view: 'pages/content', slots: ['content', 'sidebar'] },
  { view: 'pages/landing', slots: ['hero'] },
  { view: 'pages/plain', slots: [] },
]

/** Draws the editor in a parent that holds the values, as the template's form does. */
async function open(file: unknown, slots: unknown, errors?: Record<string, string>) {
  window.AquilaAdmin = { version: 2, api, components: { RepeaterField } } as unknown as typeof window.AquilaAdmin
  const state = reactive({ form: { file } as Record<string, unknown>, slots })
  const w = mount(
    () =>
      h(SlotsEditor, {
        field, records, errors, error: 'about the list', form: state.form, modelValue: state.slots as RecordValue[],
        'onUpdate:modelValue': (v: RecordValue[]) => (state.slots = v),
      }),
    { global: { components: { UAlert } } },
  )
  await flushPromises()
  return { w, state, repeater: () => w.getComponent(RepeaterField), hints: () => w.findAll('[role="alert"]').map((a) => a.text()) }
}

afterEach(() => api.mockReset())

describe('SlotsEditor', () => {
  it('draws the default list with its own props and passes a change on', async () => {
    api.mockResolvedValue(FILES)
    const errors = { '[0].key': 'must not be blank' }
    const { state, repeater, w } = await open('pages/landing', [slot('hero')], errors)

    expect(repeater().props()).toMatchObject({
      field, records, errors, error: 'about the list', form: { file: 'pages/landing' }, modelValue: [slot('hero')],
    })
    repeater().vm.$emit('update:modelValue', [slot('hero'), slot('footer')])
    expect(state.slots).toEqual([slot('hero'), slot('footer')])
    // Nothing the editor was given ends up as an HTML attribute.
    expect((w.element as Element).getAttributeNames().filter((name: string) => !name.startsWith('data-v-') && name !== 'class')).toEqual([])
  })

  it('compares the slots with those of the chosen file', async () => {
    api.mockResolvedValue(FILES)
    const { hints, w } = await open('pages/content', [slot('content'), slot('footer')])

    expect(api).toHaveBeenCalledExactlyOnceWith('GET', '/page/template-files')
    expect(hints()).toEqual([
      'This file has a slot "sidebar" with no slot set up here.',
      'The slot "footer" is not in this file.',
    ])
    expect(w.get('[role="alert"]').attributes('data-color')).toBe('warning')
  })

  it('follows a change of the file, reading the files again', async () => {
    api.mockResolvedValue(FILES)
    const { state, hints } = await open('pages/landing', [slot('hero')])
    expect(hints()).toEqual([])

    // The developer has added a slot to the file since the form was opened.
    api.mockResolvedValue([{ view: 'pages/content', slots: ['content', 'new'] }])
    state.form = { file: 'pages/content' }
    await flushPromises()

    expect(hints()).toEqual([
      'This file has a slot "content" with no slot set up here.',
      'This file has a slot "new" with no slot set up here.',
      'The slot "hero" is not in this file.',
    ])
  })

  it('follows a change of the keys', async () => {
    api.mockResolvedValue(FILES)
    const { repeater, hints } = await open('pages/landing', [slot('')])
    expect(hints()).toEqual(['This file has a slot "hero" with no slot set up here.'])

    repeater().vm.$emit('update:modelValue', [slot('hero')])
    await flushPromises()
    expect(hints()).toEqual([])
    expect(api).toHaveBeenCalledTimes(1)
  })

  it('has no hints while no file is chosen, and none about a file that is gone', async () => {
    api.mockResolvedValue(FILES)
    const { state, hints } = await open(null, [slot('content')])
    expect(hints()).toEqual([])
    expect(api).not.toHaveBeenCalled()

    state.form = { file: 'pages/deleted' }
    await flushPromises()
    expect(hints()).toEqual([])
  })

  it('copes with a value that is null and a key that is not text', async () => {
    api.mockResolvedValue(FILES)
    expect((await open('pages/plain', null)).hints()).toEqual([])
    expect((await open('pages/plain', [slot(null)])).hints()).toEqual([])
  })

  it('says so when the files cannot be loaded, and keeps the list usable', async () => {
    api.mockRejectedValueOnce(new Error('x')).mockResolvedValue(FILES)
    const { state, repeater, hints } = await open('pages/landing', [slot('hero')])
    expect(repeater().props('modelValue')).toEqual([slot('hero')])
    expect(hints()).toEqual(['Could not load the template files, so the slots are not compared with the file.'])

    state.form = { file: 'pages/plain' }
    await flushPromises()
    expect(hints()).toEqual(['The slot "hero" is not in this file.'])
  })

  it.each(['answer', 'failure'])('ignores an older %s that comes after a newer answer', async (late) => {
    let settle = () => {}
    api.mockImplementationOnce(() => new Promise((resolve, reject) => {
      settle = () => (late === 'answer' ? resolve([{ view: 'pages/plain', slots: ['old'] }]) : reject(new Error('late')))
    })).mockResolvedValue(FILES)
    const { state, hints } = await open('pages/landing', [slot('hero')])
    state.form = { file: 'pages/plain' }
    await flushPromises()
    settle()
    await flushPromises()
    expect(hints()).toEqual(['The slot "hero" is not in this file.'])
  })
})
