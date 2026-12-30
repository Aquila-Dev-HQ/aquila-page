import { describe, expect, it } from 'vitest'
import type { FieldView } from '../plugin-api'
import { tabsFor, tabsWithErrors, type FormTab } from './tabs'

const fields = (...keys: string[]) => keys.map((key) => ({ key }) as FieldView)
const tab = (name: string, ...keys: string[]): FormTab => ({ name, label: name, keys })

describe('tabsFor', () => {
  it('gives no tabs for one tab or none', () => {
    expect(tabsFor(fields('a'), undefined)).toEqual([])
    expect(tabsFor(fields('a'), [])).toEqual([])
    expect(tabsFor(fields('a'), [tab('Content', 'a')])).toEqual([])
  })

  it('keeps the order and the keys', () => {
    const tabs = [tab('Content', 'c', 'a'), tab('Style', 'b')]
    expect(tabsFor(fields('a', 'b', 'c'), tabs)).toEqual(tabs)
  })

  it('aFieldInNoTabGoesToTheFirst', () => {
    expect(tabsFor(fields('a', 'new', 'b'), [tab('Content', 'a'), tab('Style', 'b')])).toEqual([tab('Content', 'a', 'new'), tab('Style', 'b')])
  })

  it('aKeyThatIsNoFieldIsIgnored', () => {
    expect(tabsFor(fields('a', 'b'), [tab('Content', 'a', 'gone'), tab('Style', 'b')])).toEqual([tab('Content', 'a'), tab('Style', 'b')])
  })

  it('drops a tab that is left empty', () => {
    expect(tabsFor(fields('a', 'b'), [tab('Content', 'a'), tab('Old', 'gone'), tab('Style', 'b')])).toEqual([tab('Content', 'a'), tab('Style', 'b')])
    // One tab left is no choice.
    expect(tabsFor(fields('a'), [tab('Content', 'a'), tab('Style', 'gone')])).toEqual([])
  })
})

describe('tabsWithErrors', () => {
  const tabs = [tab('Content', 'heading'), tab('Cards', 'cards'), tab('Style', 'variant')]

  it('marks a tab for a message on its field', () => {
    expect(tabsWithErrors(tabs, {}, {})).toEqual([])
    expect(tabsWithErrors(tabs, { variant: 'x', heading: 'y' }, {})).toEqual(['Content', 'Style'])
  })

  it('marksATabForAnErrorInsideAList', () => {
    expect(tabsWithErrors(tabs, {}, { cards: { '[0].title': 'x' } })).toEqual(['Cards'])
  })
})
