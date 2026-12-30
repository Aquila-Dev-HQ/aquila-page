import { mount } from '@vue/test-utils'
import { afterEach, describe, expect, it } from 'vitest'
import type { FieldView, RecordValue, RecordView } from '../plugin-api'
import BlockDialog from './BlockDialog.vue'
import type { FormTab } from './tabs'
import { EntryForm, UButton, UModal } from './testStubs'

const f = (key: string, required = false) => ({ key, label: key, type: 'text', required, options: null }) as unknown as FieldView
const type: RecordView = { name: 'hero', label: 'Hero', fields: [f('slot'), f('source'), f('heading', true), f('text')] }
const records = { hero: type }
const form = { title: 'A page' }
const hero = (heading: string): RecordValue => Object.freeze({ _type: 'hero', _id: 'a', slot: 'content', source: 'r', heading, text: '' })

let mounted: ReturnType<typeof mount> | undefined
afterEach(() => mounted?.unmount())

function open(record: RecordValue, errors: Record<string, string> = {}, of = type, tabs?: FormTab[]) {
  window.AquilaAdmin = { version: 2, components: { EntryForm } } as unknown as typeof window.AquilaAdmin
  const w = mount(BlockDialog, {
    props: { open: true, title: 'Edit Hero', type: of, record, errors, records, form, place: document.body, tabs },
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

describe('BlockDialog with tabs', () => {
  const tabbed: RecordView = { name: 'card', label: 'Card', fields: [f('slot'), f('source'), f('heading'), f('list'), f('variant', true)] }
  const tabs: FormTab[] = [
    { name: 'Content', label: 'Content', keys: ['heading', 'list'] },
    { name: 'Style', label: 'Style', keys: ['variant'] },
  ]
  const card = (variant = 'dark'): RecordValue => Object.freeze({ _type: 'card', _id: 'c', slot: 'content', source: 'r', heading: 'Hi', list: '', variant })

  function openTabbed(record = card(), errors: Record<string, string> = {}) {
    const dialog = open(record, errors, tabbed, tabs)
    const buttons = () => dialog.w.findAll('[data-test="form-tab"]')
    return {
      ...dialog,
      /** The keys each tab's form was given. */
      forms: () => dialog.w.findAllComponents(EntryForm).map((form) => form.props('sections')[0].keys),
      /** The keys of the fields in panels that are not hidden. */
      shown: () => dialog.w.findAll('[role="tabpanel"]:not([hidden]) [data-key]').map((e) => e.attributes('data-key')),
      active: () => buttons().filter((b) => b.attributes('aria-selected') === 'true').map((b) => b.text()),
      marked: () => buttons().filter((b) => b.find('[data-test="form-tab-error"]').exists()).map((b) => b.text().replace(' has errors', '')),
      go: (name: string) => buttons().find((b) => b.text().startsWith(name))!.trigger('click'),
    }
  }

  it('draws no bar without tabs', () => {
    const { w, entryForm } = open(card(), {}, tabbed, [tabs[0]])
    expect(w.find('[data-test="form-tabs"]').exists()).toBe(false)
    expect(entryForm().props('sections')[0].keys).toEqual(['heading', 'list', 'variant'])
  })

  it('withoutTabsFromTheServerEveryFieldIsShown', () => {
    const { w, entryForm } = open(card(), {}, tabbed, undefined)
    expect(w.find('[data-test="form-tabs"]').exists()).toBe(false)
    expect(entryForm().props('sections')[0].keys).toEqual(['heading', 'list', 'variant'])
  })

  it('names the bar for screen readers', () => {
    expect(openTabbed().w.get('[role="tablist"]').attributes('aria-label')).toBe('Sections of this block')
  })

  it('shows only the fields of the active tab', async () => {
    const { forms, shown, active, go } = openTabbed()
    expect(forms()).toEqual([['heading', 'list'], ['variant']])
    expect(active()).toEqual(['Content'])
    expect(shown()).toEqual(['heading', 'list'])
    await go('Style')
    expect(active()).toEqual(['Style'])
    expect(shown()).toEqual(['variant'])
  })

  it('keeps what was typed on another tab', async () => {
    const { w, field, go, press } = openTabbed()
    await field('heading').get('input').setValue('Hello')
    await go('Style')
    await field('variant').get('input').setValue('light')
    await go('Content')
    expect((field('heading').get('input').element as HTMLInputElement).value).toBe('Hello')
    await press('save-block')
    expect(w.emitted('save')).toEqual([[{ ...card('light'), heading: 'Hello' }]])
  })

  it('keeps a tab\'s fields mounted when another tab is shown', async () => {
    const { field, go } = openTabbed()
    // A new element would mean the form was drawn anew, losing what its editors hold, such as the undo history.
    const before = field('heading').get('input').element
    await go('Style')
    await go('Content')
    expect(field('heading').get('input').element).toBe(before)
  })

  it('keeps a tab\'s mark after the tab is left', async () => {
    const { field, marked, go } = openTabbed(card(), { variant: 'x', 'list[0].title': 'y' })
    await field('list').get('input').setValue('reordered')
    await go('Style')
    await go('Content')
    expect(marked()).toEqual(['Content', 'Style'])
    expect(field('list').text()).toContain('y')
  })

  it('ignores tabs that arrive after it has opened', async () => {
    const { w, field } = open(card(), {}, tabbed)
    const focused = field('list').get('input').element as HTMLInputElement
    focused.focus()
    await w.setProps({ tabs })
    expect(w.find('[data-test="form-tabs"]').exists()).toBe(false)
    expect(document.activeElement).toBe(focused)
  })

  it('focuses a field of the tab that is showing', () => {
    // The message is inside a list, so no input is marked invalid and the first one of the panel is taken.
    const reversed = [tabs[1], tabs[0]]
    const { field } = open(card(), { 'list[0].title': 'y' }, tabbed, reversed)
    expect(document.activeElement).toBe(field('heading').get('input').element)
  })

  it('opensOnTheFirstTabWithAnError', () => {
    const { field, active } = openTabbed(card(), { variant: 'x' })
    expect(active()).toEqual(['Style has errors'])
    expect(document.activeElement).toBe(field('variant').get('input').element)
  })

  it('marksEveryTabThatHoldsAnError', () => {
    const { marked, active } = openTabbed(card(), { variant: 'x', 'list[0].title': 'y' })
    expect(marked()).toEqual(['Content', 'Style'])
    expect(active()).toEqual(['Content has errors'])
  })

  it('goes to the tab of a missing required field on Save', async () => {
    const { w, field, active, marked, press } = openTabbed(card(''), { heading: 'too long' })
    await press('save-block')
    expect(w.emitted('save')).toBeUndefined()
    expect(w.emitted('update:open')).toBeUndefined()
    // Not the tab of the server's message, which does not stop the Save.
    expect(active()).toEqual(['Style has errors'])
    expect(marked()).toEqual(['Content', 'Style'])
    const invalid = field('variant').get('[aria-invalid="true"]')
    expect(document.activeElement).toBe(invalid.element)
  })

  it('keeps messages about the block itself above the bar', () => {
    const { w, marked } = openTabbed(card(), { '': 'is odd' })
    const about = w.get('[data-test="block-errors"]')
    expect(about.text()).toBe('is odd')
    expect(about.element.compareDocumentPosition(w.get('[data-test="form-tabs"]').element)).toBe(Node.DOCUMENT_POSITION_FOLLOWING)
    expect(marked()).toEqual([])
  })

  it('focuses the first input when it opens without errors, as before', () => {
    const { field } = openTabbed()
    expect(document.activeElement).toBe(field('heading').get('input').element)
  })
})
