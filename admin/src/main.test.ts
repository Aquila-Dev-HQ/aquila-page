import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import AllowedBlocksEditor from './AllowedBlocksEditor.vue'
import BlocksEditor from './BlocksEditor.vue'
import SlotsEditor from './SlotsEditor.vue'

const registerScreen = vi.fn()
const registerFieldEditor = vi.fn()

/** Runs the bundle's entry against an admin app with this version of the interface. */
async function load(version: number) {
  window.AquilaAdmin = { version, registerScreen, registerFieldEditor } as unknown as typeof window.AquilaAdmin
  await import('./main')
}

beforeEach(() => vi.resetModules())
afterEach(() => vi.restoreAllMocks())

it('registers the editors of a template and of a page, and no screen', async () => {
  registerFieldEditor.mockClear()
  await load(2)

  expect(registerFieldEditor.mock.calls.map(([type, path]) => [type, path])).toEqual([
    ['page-template', 'slots'],
    ['page-template', 'slots.blocks'],
    ['page', 'blocks'],
  ])
  const [slots, allowed, blocks] = registerFieldEditor.mock.calls.map(([, , def]) => def)
  expect(slots.component.__name).toBe(SlotsEditor.__name)
  expect(allowed.component.__name).toBe(AllowedBlocksEditor.__name)
  expect(blocks.component.__name).toBe(BlocksEditor.__name)
  expect([slots.empty(), allowed.empty(), blocks.empty()]).toEqual([[], [], []])
  expect(registerScreen).not.toHaveBeenCalled()
})

it('registers nothing on an admin app that is too old, and says so once', async () => {
  registerFieldEditor.mockClear()
  const error = vi.spyOn(console, 'error').mockImplementation(() => {})
  await load(1)

  expect(registerFieldEditor).not.toHaveBeenCalled()
  expect(registerScreen).not.toHaveBeenCalled()
  expect(error).toHaveBeenCalledExactlyOnceWith(expect.stringContaining('newer aquila-cms'))
})
