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
function open(marked: string[] = []) {
  const active = ref('Content')
  const emitted: string[] = []
  const w = mount(
    () =>
      h(
        FormTabs,
        { tabs, marked, modelValue: active.value, 'onUpdate:modelValue': (name: string) => emitted.push((active.value = name)) },
        { default: () => h('p', `panel of ${active.value}`) },
      ),
    { attachTo: document.body },
  )
  mounted = w
  const buttons = () => w.findAll('[data-test="form-tab"]')
  return { w, emitted, buttons }
}

describe('FormTabs', () => {
  it('shows the labels and selects the active tab', () => {
    const { w, buttons } = open()
    expect(w.get('[data-test="form-tabs"]').attributes('role')).toBe('tablist')
    expect(buttons().map((b) => b.text())).toEqual(['The content', 'The style', 'The rest'])
    expect(buttons().map((b) => [b.attributes('role'), b.attributes('type')])).toEqual(Array(3).fill(['tab', 'button']))
    expect(buttons().map((b) => b.attributes('aria-selected'))).toEqual(['true', 'false', 'false'])
    expect(buttons().map((b) => b.attributes('tabindex'))).toEqual(['0', '-1', '-1'])
    expect(w.get('[role="tabpanel"]').text()).toBe('panel of Content')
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

  it('marks the tabs it is told to', () => {
    const { buttons } = open(['Style'])
    expect(buttons().map((b) => b.find('[data-test="form-tab-error"]').exists())).toEqual([false, true, false])
    expect(buttons()[1].get('[data-test="form-tab-error"]').text()).toBe('has errors')
    expect(buttons()[1].find('[data-test="form-tab-error"] [aria-hidden="true"]').exists()).toBe(true)
  })

  it('ties the panel to its tab', async () => {
    const { w, buttons } = open()
    const panel = () => w.get('[role="tabpanel"]')
    expect(buttons().map((b) => b.attributes('aria-controls'))).toEqual(Array(3).fill(panel().attributes('id')))
    expect(panel().attributes('aria-labelledby')).toBe(buttons()[0].attributes('id'))
    await buttons()[2].trigger('click')
    expect(panel().attributes('aria-labelledby')).toBe(buttons()[2].attributes('id'))
  })
})
