import { describe, expect, it } from 'vitest'
import { reactive } from 'vue'
import type { FieldView, RecordValue, RecordView } from '../plugin-api'
import { addBlock, contentOf, errorsFor, groupBlocks, missingIn, moveWithinSlot, sortByField, withoutMoved, type TemplateData } from './blocks'

const f = (key: string, type = 'text', required = false, options: FieldView['options'] = null) => ({ key, label: key, type, required, options }) as unknown as FieldView
const own = [f('slot'), f('source')]
const records: Record<string, RecordView> = {
  hero: { name: 'hero', label: 'Hero', fields: [...own, f('heading', 'text', true), f('image', 'media')] },
  gallery: { name: 'gallery', label: 'Gallery', fields: [...own, f('images', 'repeater', false, { records: ['picture'], mixed: false })] },
  picture: { name: 'picture', label: 'Picture', fields: [f('file', 'media', true), f('caption')] },
}
const block = (id: string, slot: string, source = 'r1', _type = 'hero'): RecordValue => ({ _type, _id: id, slot, source, heading: id })
const row = (_id: string, block: string, name: string | null = null) => ({ _type: 'allowed-block', _id, block, name })
const slot = (key: string, label: string | null, blocks: RecordValue[] | null): RecordValue => ({ _type: 'template-slot', _id: `s-${key}`, key, label, blocks })
const template: TemplateData = {
  slots: [slot('content', 'Main content', [row('r1', 'hero', 'Large banner'), row('r2', 'hero')]), slot('sidebar', null, null)],
}
const ids = (blocks: RecordValue[]) => blocks.map((b) => b._id)

describe('groupBlocks', () => {
  it('puts the blocks under their slots, in the order of the list', () => {
    const { slots, notShown } = groupBlocks([block('a', 'sidebar'), block('b', 'content'), block('c', 'sidebar'), block('d', 'content')], template, records)
    expect(slots.map((s) => [s.key, s.label, s.blocks.map((b) => [b.index, b.block._id])])).toEqual([
      ['content', 'Main content', [[1, 'b'], [3, 'd']]],
      ['sidebar', 'sidebar', [[0, 'a'], [2, 'c']]],
    ])
    expect(notShown).toEqual([])
  })

  it('names a block after its row, or after its type when the row has no name', () => {
    const { slots } = groupBlocks([block('a', 'content', 'r1'), block('b', 'content', 'r2')], template, records)
    expect(slots[0].blocks).toMatchObject([
      { name: 'Large banner', rowGone: false, unknown: false },
      { name: 'Hero', rowGone: false, unknown: false },
    ])
  })

  it('marks a block whose row is gone and names it after its type', () => {
    const { slots } = groupBlocks([block('a', 'content', 'gone')], template, records)
    expect(slots[0].blocks).toMatchObject([{ name: 'Hero', rowGone: true }])
  })

  it('keeps a block whose slot the template lacks, and shows it again when the template is switched back', () => {
    const blocks = [block('a', 'content'), block('b', 'sidebar')]
    const other = groupBlocks(blocks, { slots: [slot('content', null, [])] }, records)
    expect(other.slots[0].blocks.map((b) => b.block._id)).toEqual(['a'])
    expect(other.notShown).toMatchObject([{ index: 1, name: 'Hero', rowGone: false }])
    expect(other.notShown[0].block).toBe(blocks[1])
    expect(groupBlocks(blocks, template, records).notShown).toEqual([])
  })

  it('shows nothing in a slot without a template or with one that has no slots', () => {
    for (const none of [null, {}, { slots: null }]) {
      const { slots, notShown } = groupBlocks([block('a', 'content')], none, records)
      expect(slots).toEqual([])
      expect(notShown).toHaveLength(1)
    }
  })

  it('marks a block that could not be read, or whose type is gone', () => {
    const unread = { ...block('a', 'content'), _unknown: true as const, _reason: 'heading: 5 is not text' }
    const { slots } = groupBlocks([unread, block('b', 'content', 'r1', 'quote')], template, records)
    expect(slots[0].blocks.map((b) => b.unknown)).toEqual([true, true])
    expect(slots[0].blocks[0].block).toBe(unread)
  })

  it('offers the rows by name, without those that cannot be added', () => {
    const { slots } = groupBlocks([], {
      slots: [
        slot('content', null, [row('r1', 'hero', 'Large banner'), row('r2', 'hero'), row('r3', 'quote'), { _type: 'allowed-block', _unknown: true, block: 'hero' }]),
        { _type: 'template-slot', _unknown: true, key: 'x' },
      ],
    }, records)
    expect(slots).toHaveLength(1)
    expect(slots[0].rows).toEqual([{ id: 'r1', block: 'hero', name: 'Large banner' }, { id: 'r2', block: 'hero', name: 'Hero' }])
  })
})

describe('changing the list', () => {
  const blocks = Object.freeze([block('a', 'content'), block('x', 'sidebar'), block('b', 'content'), block('y', 'old'), block('c', 'content')]) as RecordValue[]

  it('moves a block among those of its slot only', () => {
    expect(ids(moveWithinSlot(blocks, 'content', 0, 2))).toEqual(['b', 'x', 'c', 'y', 'a'])
    expect(ids(moveWithinSlot(blocks, 'content', 2, 1))).toEqual(['a', 'x', 'c', 'y', 'b'])
    expect(moveWithinSlot(blocks, 'content', 0, 1)[0]).toBe(blocks[2])
  })

  it('adds a block after the last one of its slot, with the slot and the row it came from', () => {
    const hero = { id: 'r2', block: 'hero', name: 'Hero' }
    const made = { _type: 'hero', _id: 'n', slot: '', source: '', heading: 'Hi' }
    const added = addBlock(blocks, 'sidebar', hero, made)
    expect(ids(added)).toEqual(['a', 'x', 'n', 'b', 'y', 'c'])
    expect(added[2]).toEqual({ _type: 'hero', _id: 'n', slot: 'sidebar', source: 'r2', heading: 'Hi' })
    expect(ids(addBlock(blocks, 'empty', hero, made)).at(-1)).toBe('n')
    expect(made.slot).toBe('')
  })
})

describe('errors', () => {
  it('finds those of one block, by the path inside it', () => {
    const errors = { '[3].heading': 'too long', '[3].images[0].file': 'gone', '[3]': 'odd', '[30].heading': 'x', '[1].heading': 'y' }
    expect(errorsFor(errors, 3)).toEqual({ heading: 'too long', 'images[0].file': 'gone', '': 'odd' })
    expect(errorsFor(errors, 0)).toEqual({})
    expect(errorsFor(undefined, 0)).toEqual({})
  })

  it('sorts them by the field that shows them', () => {
    const { byField, nested, own } = sortByField(contentOf(records.gallery), {
      images: 'too many', 'images[0].file': 'gone', '': 'is odd', slot: 'is wrong', imagesize: 'unknown',
    })
    expect(byField).toEqual({ images: 'too many' })
    expect(nested).toEqual({ images: { '[0].file': 'gone' } })
    expect(own).toEqual(['is odd', 'slot: is wrong', 'imagesize: unknown'])
  })

  it('finds the required fields left empty, in nested records too', () => {
    expect(Object.keys(missingIn(records.hero, { heading: ' ' }, records))).toEqual(['heading'])
    expect(missingIn(records.hero, { heading: 'x' }, records)).toEqual({})
    const images = [{ _type: 'picture', file: { id: 1 } }, { _type: 'picture', file: null }, { _type: 'picture', _unknown: true }, { _type: 'gone' }]
    expect(Object.keys(missingIn(records.gallery, { images }, records))).toEqual(['images[1].file'])
  })

  it('leaves an empty list to the server, which accepts it in a field that only has to be there', () => {
    const inner: RecordView = { name: 'inner', label: 'Inner', fields: [f('tags', 'tags', true)] }
    const outer: RecordView = { name: 'outer', label: 'Outer', fields: [f('tags', 'tags', true), f('items', 'repeater', true)] }
    expect(missingIn(outer, { tags: [], items: [] }, { inner })).toEqual({})
    expect(missingIn(outer, { tags: [], items: [{ _type: 'inner', tags: [] }] }, { inner })).toEqual({})
  })

  it('drops those about a position inside a field that has changed', () => {
    const before = reactive({ images: [{ _id: 'x' }, { _id: 'y' }], links: [{ _id: 'z' }], heading: 'a' })
    const after = { ...before, images: [before.images[1], before.images[0]], heading: 'b' }
    const errors = { images: 'too many', 'images[1].file': 'gone', 'links[0].url': 'wrong', heading: 'too long', '': 'odd' }
    expect(withoutMoved(errors, before, after)).toEqual({ images: 'too many', 'links[0].url': 'wrong', heading: 'too long', '': 'odd' })
    expect(withoutMoved(errors, before, { ...before })).toEqual(errors)
  })
})

it('leaves the slot and the row out of what an author edits', () => {
  expect(contentOf(records.hero).fields.map((x) => x.key)).toEqual(['heading', 'image'])
})
