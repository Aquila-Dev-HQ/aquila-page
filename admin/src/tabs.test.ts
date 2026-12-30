import { describe, expect, it } from 'vitest'
import type { FieldView } from '../plugin-api'
import { tabsFor, tabsWithErrors, tabToShow, type FormTab } from './tabs'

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

describe('tabsFor with an answer that is no list', () => {
  it.each([null, {}, 'Content', 5])('gives no tabs for %j', (answer) => {
    expect(tabsFor(fields('a', 'b'), answer as unknown as FormTab[])).toEqual([])
  })
})

describe('tabToShow', () => {
  const tabs = [tab('Content', 'a'), tab('Style', 'b'), tab('Extra', 'c')]

  it('is the first tab when none is marked', () => {
    expect(tabToShow(tabs, [])).toBe('Content')
  })

  it('is the first marked tab, in the order of the bar', () => {
    expect(tabToShow(tabs, ['Extra', 'Style'])).toBe('Style')
  })

  it('leaves the tab that is showing for a marked one only', () => {
    expect(tabToShow(tabs, ['Style'], 'Extra')).toBe('Style')
    expect(tabToShow(tabs, [], 'Extra')).toBe('Extra')
  })

  it('is nothing without tabs', () => {
    expect(tabToShow([], [])).toBeUndefined()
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
