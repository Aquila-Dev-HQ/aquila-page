import { describe, expect, it } from 'vitest'
import { slotHints } from './slotHints'

describe('slotHints', () => {
  it('names a slot of the file that is not set up', () => {
    expect(slotHints(['content', 'sidebar'], ['content'])).toEqual([
      'This file has a slot "sidebar" with no slot set up here.',
    ])
  })

  it('names a slot that the file does not have', () => {
    expect(slotHints(['content'], ['content', 'footer'])).toEqual(['The slot "footer" is not in this file.'])
  })

  it('gives both kinds, those of the file first', () => {
    expect(slotHints(['content', 'sidebar'], ['footer', 'content'])).toEqual([
      'This file has a slot "sidebar" with no slot set up here.',
      'The slot "footer" is not in this file.',
    ])
  })

  it('has nothing to say when the two agree, in whatever order, or when both are empty', () => {
    expect(slotHints(['content', 'sidebar'], ['sidebar', 'content'])).toEqual([])
    expect(slotHints([], [])).toEqual([])
  })

  it('leaves out a slot whose key is not filled in yet, and names a repeated key once', () => {
    expect(slotHints([], ['', 'footer', 'footer'])).toEqual(['The slot "footer" is not in this file.'])
  })
})
