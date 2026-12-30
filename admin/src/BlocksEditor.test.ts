import { flushPromises, mount, type DOMWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { h, reactive } from 'vue'
import type { FieldView, RecordValue, RecordView } from '../plugin-api'
import BlockDialog from './BlockDialog.vue'
import BlocksEditor from './BlocksEditor.vue'
import { EntryForm, UAlert, UButton, UDropdownMenu, UIcon, UModal } from './testStubs'

const f = (key: string, required = false) => ({ key, label: key, type: 'text', required, options: null }) as unknown as FieldView
const field = { key: 'blocks', label: 'Blocks', type: 'repeater', options: { records: ['hero', 'rich-text'], mixed: true } } as unknown as FieldView
const own = [f('slot'), f('source')]
const records: Record<string, RecordView> = {
  hero: { name: 'hero', label: 'Hero', fields: [...own, f('heading', true)] },
  'rich-text': { name: 'rich-text', label: 'Rich text', fields: [...own, f('text')] },
}
const hero = (_id: string, slot = 'content', source = 'r1'): RecordValue => ({ _type: 'hero', _id, slot, source, heading: `Heading ${_id}` })

const row = (_id: string, block: string, name = '') => ({ _type: 'allowed-block', _id, block, name, cssClass: '' })
const slot = (key: string, label: string, blocks: object[]) => ({ _type: 'template-slot', _id: key, key, label, blocks })
/** The admin's answers for the templates, by id. */
const TEMPLATES: Record<number, object> = {
  1: { id: 1, data: { slots: [slot('content', 'Main content', [row('r1', 'hero', 'Large banner'), row('r2', 'rich-text')]), slot('sidebar', '', [row('r3', 'hero')])] } },
  2: { id: 2, data: { slots: [slot('content', '', [])] } },
  3: { id: 3, data: { slots: null } },
}
const link = (id: number) => ({ id, title: `Template ${id}`, slug: null })

const api = vi.fn()
/** The tabs are asked for apart from the templates, so that `api` counts only the latter. */
const tabsApi = vi.fn()
const emptyRecord = vi.fn((type: RecordView): RecordValue => ({ _type: type.name, _id: 'new', ...Object.fromEntries(type.fields.map((x) => [x.key, ''])) }))
const recordSummary = (value: Record<string, unknown>, type: RecordView) => String(type.fields.map((x) => value[x.key]).find(Boolean) ?? '')

let mounted: ReturnType<typeof mount> | undefined
beforeEach(() => {
  tabsApi.mockImplementation(async () => ({}))
})
afterEach(() => {
  mounted?.unmount()
  vi.clearAllMocks()
})

/** Draws the editor in a parent that holds the values, as the page's form does. */
async function open(template: unknown, blocks: unknown, errors?: Record<string, string>, answer = async (_: string, path: string): Promise<unknown> => TEMPLATES[Number(path.split('/').pop())]) {
  api.mockImplementation(answer)
  const route = (method: string, path: string) => (path === '/page/block-tabs' ? tabsApi : api)(method, path)
  window.AquilaAdmin = { version: 2, api: route, components: { EntryForm }, records: { emptyRecord, recordSummary } } as unknown as typeof window.AquilaAdmin
  const state = reactive({ form: { template } as Record<string, unknown>, blocks, errors }) as {
    form: Record<string, unknown>; blocks: RecordValue[]; errors?: Record<string, string>
  }
  const w = mount(
    () =>
      h(BlocksEditor, {
        field, records, record: undefined, error: undefined, errors: state.errors, form: state.form, modelValue: state.blocks,
        'onUpdate:modelValue': (v: RecordValue[]) => (state.blocks = v),
      }),
    { attachTo: document.body, global: { components: { UAlert, UButton, UDropdownMenu, UIcon, UModal } } },
  )
  mounted = w
  await flushPromises()
  const groups = () => w.findAll('[data-test="slot"]')
  const lines = () => w.findAll('[data-test="page-block"]')
  return {
    w, state, groups, lines,
    ids: () => state.blocks.map((b) => b._id),
    /** Each group's heading with the text of its lines. */
    shown: () => groups().map((g) => [g.get('h3').text(), ...g.findAll('[data-test="heading"]').map((l) => l.text())]),
    dialog: () => w.find('[role="dialog"]'),
    press: async (name: string, within: DOMWrapper<Element> = w as unknown as DOMWrapper<Element>) => {
      await within.get(`[data-test="${name}"]`).trigger('click')
      await flushPromises()
    },
  }
}

describe('the groups', () => {
  it('asks for a template first', async () => {
    const { w, groups } = await open(null, [])
    expect(w.text()).toBe('Choose a template to add blocks.')
    expect(groups()).toHaveLength(0)
    expect(api).not.toHaveBeenCalled()
  })

  it('lists the blocks under the slots of the template, with name and summary', async () => {
    const { w, shown, groups } = await open(link(1), [hero('a'), hero('b', 'sidebar', 'r3'), hero('c', 'content', 'gone')])
    expect(api).toHaveBeenCalledExactlyOnceWith('GET', '/types/page-template/items/1')
    expect(shown()).toEqual([
      ['Main content', 'Large banner "Heading a"', 'Hero "Heading c"'],
      ['sidebar', 'Hero "Heading b"'],
    ])
    expect(groups()[0].findAll('[data-test="row-gone"]').map((e) => e.text())).toEqual(['No longer offered in this slot'])
    expect(groups()[1].find('[data-test="row-gone"]').exists()).toBe(false)
    // Nothing the editor was given ends up as an HTML attribute.
    expect((w.element as Element).getAttributeNames().filter((n) => !n.startsWith('data-v-')).sort()).toEqual(['aria-label', 'role'])
  })

  it('regroups when the template is switched, losing nothing', async () => {
    const { state, shown } = await open(link(1), [hero('a'), hero('b', 'sidebar', 'r3')])
    const before = shown()
    state.form = { template: link(2) }
    await flushPromises()
    expect(shown()).toEqual([['content', 'Hero "Heading a"'], ['Not shown by this template', 'Hero "Heading b"']])
    expect(state.blocks).toEqual([hero('a'), hero('b', 'sidebar', 'r3')])

    state.form = { template: link(1) }
    await flushPromises()
    expect(shown()).toEqual(before)
  })

  it('asks once for a template, whatever else changes in the form', async () => {
    const { state } = await open(link(1), [])
    state.form = { template: { ...link(1) }, title: 'x' }
    await flushPromises()
    expect(api).toHaveBeenCalledTimes(1)
  })

  it('says so for a template without slots, a slot without blocks, and one that allows none', async () => {
    expect((await open(link(3), null)).w.text()).toBe('This template has no slots.')
    mounted!.unmount()
    expect((await open(link(1), [])).groups()[0].text()).toContain('No blocks yet')
    mounted!.unmount()
    const { groups } = await open(link(2), [])
    expect(groups()[0].text()).toContain('allows no blocks')
    expect(groups()[0].find('[data-test="add-block"]').exists()).toBe(false)
  })

  it.each(['answer', 'failure'])('ignores a late %s about a template that is no longer chosen', async (late) => {
    let settle = () => {}
    const { state, shown, w } = await open(link(1), [], undefined, (_, path) =>
      path.endsWith('/1')
        ? new Promise((resolve, reject) => (settle = () => (late === 'answer' ? resolve(TEMPLATES[1]) : reject(new Error('late')))))
        : Promise.resolve(TEMPLATES[2]))
    state.form = { template: link(2) }
    await flushPromises()
    settle()
    await flushPromises()
    expect(shown()).toEqual([['content']])
    expect(w.find('[role="alert"]').exists()).toBe(false)
  })

  it('says so when the template cannot be loaded, keeps the blocks editable, and tries again', async () => {
    let broken = true
    const { w, shown, press } = await open(link(1), [hero('a')], undefined, async () => {
      if (broken) throw Object.assign(new Error('x'), { detail: 'Not found' })
      return TEMPLATES[1]
    })
    expect(w.get('[role="alert"]').text()).toBe('Could not load the template: Not found')
    expect(shown()).toEqual([['Blocks on this page', 'Hero "Heading a"']])
    broken = false
    await press('retry')
    expect(shown()[0]).toEqual(['Main content', 'Large banner "Heading a"'])
    expect(w.find('[role="alert"]').exists()).toBe(false)
  })
})

describe('adding, editing and removing', () => {
  it('adds a block through the dialog', async () => {
    const { w, state, groups, dialog, press, shown } = await open(link(1), [hero('a'), hero('b', 'sidebar', 'r3')])
    expect(groups()[0].findAll('[data-test="choice"]').map((c) => c.text())).toEqual(['Large banner', 'Rich text'])
    await press('choice', groups()[0])
    expect(dialog().get('h2').text()).toBe('Add Large banner')
    expect(emptyRecord).toHaveBeenCalledWith(records.hero, { typeApiId: 'page', path: 'blocks' })
    expect(state.blocks).toHaveLength(2)

    await dialog().get('input').setValue('Welcome')
    await press('save-block')
    expect(dialog().exists()).toBe(false)
    expect(state.blocks).toEqual([hero('a'), { _type: 'hero', _id: 'new', slot: 'content', source: 'r1', heading: 'Welcome' }, hero('b', 'sidebar', 'r3')])
    expect(shown()[0]).toEqual(['Main content', 'Large banner "Heading a"', 'Large banner "Welcome"'])
    expect(document.activeElement).toBe(w.findAll('[data-test="edit"]')[1].element)
  })

  it('opens the dialog above the page but below the dialogs of the admin itself', async () => {
    const { w, groups, press } = await open(link(1), [])
    // The admin's media picker is in the document from the start, behind the app.
    const picker = document.body.appendChild(document.createElement('div'))
    await press('choice', groups()[0])
    const place = w.findAllComponents(UModal).find((m) => m.props('open'))!.props('portal') as HTMLElement
    expect(w.element.compareDocumentPosition(place)).toBe(Node.DOCUMENT_POSITION_FOLLOWING)
    expect(place.compareDocumentPosition(picker)).toBe(Node.DOCUMENT_POSITION_FOLLOWING)

    w.unmount()
    mounted = undefined
    expect(place.isConnected).toBe(false)
    picker.remove()
  })

  it('adds nothing when the dialog is cancelled', async () => {
    const { state, groups, dialog, press } = await open(link(1), null)
    await press('choice', groups()[1])
    await dialog().get('input').setValue('Welcome')
    await press('cancel-block')
    expect(dialog().exists()).toBe(false)
    expect(state.blocks).toBeNull()
    expect(document.activeElement).toBe(groups()[1].get('[data-test="add-block"]').element)
  })

  it('edits a block in its place, leaving the given list alone', async () => {
    const given = Object.freeze([Object.freeze(hero('a')), Object.freeze(hero('b', 'sidebar')), Object.freeze(hero('c'))])
    const { state, lines, dialog, press } = await open(link(1), given)
    await press('edit', lines()[1])
    expect(dialog().get('h2').text()).toBe('Edit Large banner')
    await dialog().get('input').setValue('Changed')
    await press('save-block')
    expect(state.blocks).toEqual([hero('a'), hero('b', 'sidebar'), { ...hero('c'), heading: 'Changed' }])
    expect(document.activeElement).toBe(lines()[1].get('[data-test="edit"]').element)
  })

  it('asks before it removes a block', async () => {
    const { ids, lines, dialog, press } = await open(link(1), [hero('a'), hero('b'), hero('c')])
    await press('remove', lines()[1])
    expect(dialog().text()).toContain('Heading b')
    await press('cancel-remove')
    expect(ids()).toEqual(['a', 'b', 'c'])

    await press('remove', lines()[1])
    await press('confirm-remove')
    expect(ids()).toEqual(['a', 'c'])
    expect(document.activeElement).toBe(lines()[1].get('[data-test="remove"]').element)
  })

  it('lets a block that is not shown be edited and removed, but not moved', async () => {
    const { state, groups, dialog, press } = await open(link(2), [hero('a', 'sidebar')])
    const hidden = groups()[1]
    expect(hidden.find('[data-test="drag-handle"]').exists()).toBe(false)
    expect(hidden.find('[aria-label="Move up"]').exists()).toBe(false)
    await press('edit', hidden)
    await dialog().get('input').setValue('Repaired')
    await press('save-block')
    expect(state.blocks).toEqual([{ ...hero('a', 'sidebar'), heading: 'Repaired' }])
    await press('remove', hidden)
    await press('confirm-remove')
    expect(state.blocks).toEqual([])
  })

  it('keeps a block that could not be read as it is, and only lets it be removed', async () => {
    const unread: RecordValue = Object.freeze({ _type: 'hero', _id: 'u', _unknown: true as const, _reason: 'heading: 5 is not text', slot: 'content', heading: 5 })
    const gone: RecordValue = Object.freeze({ _type: 'quote', _unknown: true as const, slot: 'content' })
    const { state, lines, press } = await open(link(1), [hero('a'), unread, gone, hero('b')])
    expect(lines()[1].text()).toContain("Hero can't be read: heading: 5 is not text")
    expect(lines()[2].text()).toContain('Unknown type quote')
    expect(lines()[1].find('[data-test="edit"]').exists()).toBe(false)
    expect(lines()[1].find('[data-test="drag-handle"]').exists()).toBe(false)

    await lines()[0].get('[aria-label="Move down"]').trigger('click')
    expect(state.blocks).toEqual([unread, hero('a'), gone, hero('b')])
    await press('remove', lines()[2])
    await press('confirm-remove')
    expect(state.blocks).toEqual([unread, hero('a'), hero('b')])
  })
})

describe('reordering', () => {
  const list = () => [hero('a'), hero('x', 'sidebar', 'r3'), hero('b'), hero('c')]

  it('moves a block within its slot with the buttons, which keep the focus', async () => {
    const { ids, groups } = await open(link(1), list())
    const button = (line: number, name: string) => groups()[0].findAll(`[aria-label="${name}"]`)[line]
    expect([0, 1, 2].map((i) => button(i, 'Move up').attributes('disabled') !== undefined)).toEqual([true, false, false])
    expect([0, 1, 2].map((i) => button(i, 'Move down').attributes('disabled') !== undefined)).toEqual([false, false, true])

    ;(button(1, 'Move down').element as HTMLElement).focus()
    await button(1, 'Move down').trigger('click')
    await flushPromises()
    expect(ids()).toEqual(['a', 'x', 'c', 'b'])
    // It is last now, so its "down" is disabled and "up" takes over.
    expect(document.activeElement).toBe(button(2, 'Move up').element)
  })

  it('moves a block within its slot by dragging, and not to another slot', async () => {
    const { ids, groups } = await open(link(1), list())
    const line = (group: number, i: number) => groups()[group].findAll('[data-test="page-block"]')[i]
    await line(0, 0).get('[data-test="drag-handle"]').trigger('dragstart')
    await line(1, 0).trigger('drop')
    expect(ids()).toEqual(['a', 'x', 'b', 'c'])
    await line(0, 2).trigger('drop')
    expect(ids()).toEqual(['b', 'x', 'c', 'a'])
    // The drag is over: another drop does nothing.
    await line(0, 0).trigger('drop')
    expect(ids()).toEqual(['b', 'x', 'c', 'a'])
  })
})

describe('messages of the server', () => {
  it('marks the line of the block, and shows the message in its dialog', async () => {
    const { lines, dialog, press } = await open(link(1), [hero('a'), hero('b')], { '[1].heading': 'too long' })
    expect(lines().map((l) => l.find('[data-test="has-errors"]').exists())).toEqual([false, true])
    await press('edit', lines()[1])
    expect(dialog().text()).toContain('too long')
    await press('cancel-block')
    await press('edit', lines()[0])
    expect(dialog().text()).not.toContain('too long')
  })

  it('marks a block that is not shown too', async () => {
    const { groups } = await open(link(2), [hero('a', 'sidebar')], { '[0].heading': 'too long' })
    expect(groups()[1].find('[data-test="has-errors"]').exists()).toBe(true)
  })

  it('keeps a message with its block when the blocks move, until the next save', async () => {
    const { lines, state } = await open(link(1), [hero('a'), hero('b')], { '[1].heading': 'too long' })
    const marked = () => lines().map((l) => l.find('[data-test="has-errors"]').exists())
    await lines()[1].get('[aria-label="Move up"]').trigger('click')
    expect(marked()).toEqual([true, false])
    state.errors = undefined
    await flushPromises()
    expect(marked()).toEqual([false, false])
  })

  it('does not show a message inside a field again after that field was changed and saved', async () => {
    const { lines, dialog, press } = await open(link(1), [hero('a')], { '[0].heading[1].x': 'worse', '[0].heading': 'is odd' })
    await press('edit', lines()[0])
    expect(dialog().text()).toContain('worse')
    await dialog().get('input').setValue('reordered')
    await press('cancel-block')
    await press('edit', lines()[0])
    expect(dialog().text()).toContain('worse')

    await dialog().get('input').setValue('reordered')
    await press('save-block')
    await press('edit', lines()[0])
    expect(dialog().text()).not.toContain('worse')
    expect(dialog().text()).toContain('is odd')
  })

  it('shows what no field of the dialog can: about the block, or about no block', async () => {
    const { w, lines } = await open(link(1), [hero('a')], { '[0]': 'is odd', '[0].slot': 'is wrong', '[7].heading': 'lost' })
    expect(lines()[0].findAll('[data-test="own-errors"] li').map((e) => e.text())).toEqual(['is odd', 'slot: is wrong'])
    expect(w.get('[data-test="other-errors"]').text()).toBe('[7].heading: lost')
  })
})

describe('the tabs of a block', () => {
  const tabs = { hero: [{ name: 'Content', label: 'Content', keys: ['heading'] }] }

  it('asks for the tabs once and hands the dialog those of its block', async () => {
    tabsApi.mockImplementation(async () => tabs)
    const { w, groups, lines, press } = await open(link(1), [hero('a')])
    const given = () => w.getComponent(BlockDialog).props('tabs')

    await press('edit', lines()[0])
    expect(given()).toEqual(tabs.hero)
    await press('cancel-block')
    await press('choice', groups()[0])
    expect(given()).toEqual(tabs.hero)
    await press('cancel-block')
    // A block with one tab is not in the answer.
    await groups()[0].findAll('[data-test="choice"]')[1].trigger('click')
    expect(given()).toBeUndefined()

    expect(tabsApi).toHaveBeenCalledExactlyOnceWith('GET', '/page/block-tabs')
  })

  // An answer without a body reaches the editor as undefined.
  it.each([null, undefined])('opens the dialog without tabs when the answer is %s', async (answer) => {
    tabsApi.mockResolvedValue(answer)
    const { w, lines, dialog, press } = await open(link(1), [hero('a')])
    await press('edit', lines()[0])
    expect(dialog().exists()).toBe(true)
    expect(w.getComponent(BlockDialog).props('tabs')).toBeUndefined()
  })

  it('opens the dialog without tabs when the request fails', async () => {
    const logged = vi.spyOn(console, 'error').mockImplementation(() => {})
    tabsApi.mockRejectedValue(new Error('gone'))
    const { w, lines, dialog, press } = await open(link(1), [hero('a')])
    await press('edit', lines()[0])
    expect(dialog().exists()).toBe(true)
    expect(w.getComponent(BlockDialog).props('tabs')).toBeUndefined()
    expect(logged).toHaveBeenCalledOnce()
    logged.mockRestore()
  })
})
