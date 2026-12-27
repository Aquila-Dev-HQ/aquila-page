import { mount } from '@vue/test-utils'
import { afterEach, describe, expect, it } from 'vitest'
import type { FieldView, RecordValue, RecordView } from '../plugin-api'
import BlockDialog from './BlockDialog.vue'
import { EntryForm, UButton, UModal } from './testStubs'

const f = (key: string, required = false) => ({ key, label: key, type: 'text', required, options: null }) as unknown as FieldView
const type: RecordView = { name: 'hero', label: 'Hero', fields: [f('slot'), f('source'), f('heading', true), f('text')] }
const records = { hero: type }
const form = { title: 'A page' }
const hero = (heading: string): RecordValue => Object.freeze({ _type: 'hero', _id: 'a', slot: 'content', source: 'r', heading, text: '' })

let mounted: ReturnType<typeof mount> | undefined
afterEach(() => mounted?.unmount())

function open(record: RecordValue, errors: Record<string, string> = {}, of = type) {
  window.AquilaAdmin = { version: 2, components: { EntryForm } } as unknown as typeof window.AquilaAdmin
  const w = mount(BlockDialog, {
    props: { open: true, title: 'Edit Hero', type: of, record, errors, records, form, place: document.body },
    global: { components: { UButton, UModal } },
    attachTo: document.body,
  })
  mounted = w
  const field = (key: string) => w.get(`[data-key="${key}"]`)
  return { w, field, entryForm: () => w.getComponent(EntryForm), press: (name: string) => w.get(`[data-test="${name}"]`).trigger('click') }
}

describe('BlockDialog', () => {
  it('shows the fields of the block, without its slot and row, in the place of the list', () => {
    const { w, entryForm } = open(hero('Hi'))
    expect(w.findAll('[data-key]').map((e) => e.attributes('data-key'))).toEqual(['heading', 'text'])
    expect(w.get('h2').text()).toBe('Edit Hero')
    // The type and path are how the admin finds an editor that a module registered for a field inside a block.
    expect(entryForm().props()).toMatchObject({ typeApiId: 'page', path: 'blocks', records, form, record: hero('Hi'), modelValue: hero('Hi') })
  })

  it('starts in the first field, not at its close button', () => {
    const { field } = open(hero('Hi'))
    expect(document.activeElement).toBe(field('heading').get('input').element)
  })

  it('hands over the changed block on Save and closes', async () => {
    const { w, field, entryForm, press } = open(hero('Hi'))
    await field('heading').get('input').setValue('Hello')
    expect(entryForm().props('record')).toMatchObject({ heading: 'Hello' })
    await press('save-block')
    expect(w.emitted('save')).toEqual([[{ ...hero('Hello') }]])
    expect(w.emitted('update:open')).toEqual([[false]])
  })

  it.each(['cancel-block', 'escape'])('hands over nothing on %s', async (how) => {
    const { w, field, press } = open(hero('Hi'))
    await field('heading').get('input').setValue('Hello')
    await press(how)
    expect(w.emitted('save')).toBeUndefined()
    expect(w.emitted('update:open')).toEqual([[false]])
  })

  it('stays open while a required field is empty', async () => {
    const { w, field, press } = open(hero(''))
    expect(field('heading').text()).toBe('')
    await press('save-block')
    expect(field('heading').text()).toContain('Required')
    expect(w.emitted('save')).toBeUndefined()
    expect(w.emitted('update:open')).toBeUndefined()

    await field('heading').get('input').setValue('Hello')
    await press('save-block')
    expect(w.emitted('save')).toHaveLength(1)
  })

  it('shows the messages of the server beside the fields, and still saves', async () => {
    const { w, field, press } = open(hero('Hi'), { heading: 'too long', 'text[0].x': 'worse', '': 'is odd' })
    expect(field('heading').text()).toContain('too long')
    expect(field('text').text()).toContain('{"[0].x":"worse"}')
    expect(w.get('[data-test="block-errors"]').text()).toBe('is odd')
    await press('save-block')
    expect(w.emitted('save')).toHaveLength(1)
  })

  it('drops the messages of the server inside a field that has changed when Save block checks again', async () => {
    const { w, field, entryForm, press } = open(hero(''), { 'text[0].x': 'worse', text: 'is odd' })
    const shown = entryForm().props('nested')
    // The admin's list keeps a message with its record by itself, as long as it is not handed the messages anew.
    await field('text').get('input').setValue('reordered')
    expect(entryForm().props('nested')).toBe(shown)

    await press('save-block')
    expect(field('heading').text()).toContain('Required')
    expect(field('text').text()).toContain('is odd')
    expect(field('text').text()).not.toContain('worse')
    expect(w.emitted('save')).toBeUndefined()
  })

  it('keeps those inside a field that has not changed', async () => {
    const { field, press } = open(hero(''), { 'text[0].x': 'worse' })
    await press('save-block')
    expect(field('text').text()).toContain('worse')
  })

  it('says so when the block has nothing to fill in', () => {
    const { w } = open(hero(''), {}, { ...type, fields: [f('slot'), f('source')] })
    expect(w.text()).toContain('nothing to fill in')
  })
})
