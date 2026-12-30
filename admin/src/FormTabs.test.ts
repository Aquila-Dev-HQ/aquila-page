import { mount } from '@vue/test-utils'
import { afterEach, describe, expect, it } from 'vitest'
import { h, ref } from 'vue'
import FormTabs from './FormTabs.vue'

const tabs = [
  { name: 'Content', label: 'The content', keys: ['a'] },
  { name: 'Style', label: 'The style', keys: ['b'] },
  { name: 'Extra', label: 'The rest', keys: ['c'] },
]

let mounted: ReturnType<typeof mount> | undefined
afterEach(() => mounted?.unmount())

/** Draws the bar in a parent that holds the active tab, as the dialog does. */
function open(marked: string[] = [], label?: string) {
  const active = ref('Content')
  const emitted: string[] = []
  const w = mount(
    () =>
      h(
        FormTabs,
        { tabs, marked, label, modelValue: active.value, 'onUpdate:modelValue': (name: string) => emitted.push((active.value = name)) },
        { default: ({ tab }: { tab: { name: string } }) => h('p', `panel of ${tab.name}`) },
      ),
    { attachTo: document.body },
  )
  mounted = w
  const buttons = () => w.findAll('[data-test="form-tab"]')
  const panels = () => w.findAll('[role="tabpanel"]')
  /** The text of the panels that are not hidden. */
  const showing = () => panels().filter((p) => p.attributes('hidden') === undefined).map((p) => p.text())
  return { w, emitted, buttons, panels, showing }
}

describe('FormTabs', () => {
  it('shows the labels and selects the active tab', () => {
    const { w, buttons, showing } = open()
    expect(w.get('[data-test="form-tabs"]').attributes('role')).toBe('tablist')
    expect(buttons().map((b) => b.text())).toEqual(['The content', 'The style', 'The rest'])
    expect(buttons().map((b) => [b.attributes('role'), b.attributes('type')])).toEqual(Array(3).fill(['tab', 'button']))
    expect(buttons().map((b) => b.attributes('aria-selected'))).toEqual(['true', 'false', 'false'])
    expect(buttons().map((b) => b.attributes('tabindex'))).toEqual(['0', '-1', '-1'])
    expect(showing()).toEqual(['panel of Content'])
  })

  it('emits the name of a clicked tab', async () => {
    const { emitted, buttons } = open()
    await buttons()[1].trigger('click')
    expect(emitted).toEqual(['Style'])
    expect(buttons().map((b) => b.attributes('aria-selected'))).toEqual(['false', 'true', 'false'])
  })

  it('moves with the arrow keys, Home and End, and wraps', async () => {
    const { emitted, buttons } = open()
    const press = async (from: number, key: string, to: number) => {
      await buttons()[from].trigger('keydown', { key })
      expect(document.activeElement).toBe(buttons()[to].element)
      expect(buttons()[to].attributes('tabindex')).toBe('0')
    }
    await press(0, 'ArrowRight', 1)
    await press(1, 'End', 2)
    await press(2, 'ArrowRight', 0)
    await press(0, 'ArrowLeft', 2)
    await press(2, 'Home', 0)
    expect(emitted).toEqual(['Style', 'Extra', 'Content', 'Extra', 'Content'])
    // Other keys, such as Tab, are left to the browser.
    await buttons()[0].trigger('keydown', { key: 'Tab' })
    expect(emitted).toHaveLength(5)
  })

  it.each(['altKey', 'ctrlKey', 'metaKey'])('leaves an arrow key with %s to the browser', async (modifier) => {
    const { emitted, buttons } = open()
    // Alt and the left arrow, for one, is the browser's Back.
    const event = new KeyboardEvent('keydown', { key: 'ArrowLeft', [modifier]: true, bubbles: true, cancelable: true })
    buttons()[0].element.dispatchEvent(event)
    expect(event.defaultPrevented).toBe(false)
    expect(emitted).toEqual([])
  })

  it('names the bar when it is given a label', () => {
    expect(open([], 'Parts of the form').w.get('[role="tablist"]').attributes('aria-label')).toBe('Parts of the form')
    mounted!.unmount()
    expect(open().w.get('[role="tablist"]').attributes('aria-label')).toBeUndefined()
  })

  it('marks the tabs it is told to', () => {
    const { buttons } = open(['Style'])
    expect(buttons().map((b) => b.find('[data-test="form-tab-error"]').exists())).toEqual([false, true, false])
    expect(buttons()[1].get('[data-test="form-tab-error"]').text()).toBe('has errors')
    expect(buttons()[1].find('[data-test="form-tab-error"] [aria-hidden="true"]').exists()).toBe(true)
  })

  it('ties the panel to its tab', () => {
    const { buttons, panels } = open()
    expect(buttons().map((b) => b.attributes('aria-controls'))).toEqual(panels().map((p) => p.attributes('id')))
    expect(panels().map((p) => p.attributes('aria-labelledby'))).toEqual(buttons().map((b) => b.attributes('id')))
    expect(new Set(panels().map((p) => p.attributes('id'))).size).toBe(3)
  })

  it('keeps every panel mounted and hides the inactive ones', async () => {
    const { buttons, panels, showing } = open()
    expect(panels().map((p) => p.text())).toEqual(['panel of Content', 'panel of Style', 'panel of Extra'])
    expect(panels().map((p) => p.attributes('hidden') !== undefined)).toEqual([false, true, true])
    await buttons()[1].trigger('click')
    expect(showing()).toEqual(['panel of Style'])
    expect(panels()).toHaveLength(3)
  })
})
