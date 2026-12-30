// Stand-ins for the admin's own components, for the tests: as little as the editors need of each.
import { defineComponent, h, onMounted, watch, type PropType } from 'vue'

export const UDropdownMenu = defineComponent({
  props: { items: { type: Array as PropType<{ label: string; onSelect: () => void }[]>, default: () => [] } },
  setup: (props, { slots }) => () =>
    h('div', [slots.default?.(), ...props.items.map((i) => h('button', { 'data-test': 'choice', onClick: i.onSelect }, i.label))]),
})

export const UButton = defineComponent({ props: ['label', 'icon'], setup: (props) => () => h('button', { type: 'button' }, props.label) })

export const UIcon = defineComponent({ props: ['name'], setup: () => () => h('span') })

export const UAlert = defineComponent({
  props: { title: { type: String, default: '' }, color: { type: String, default: '' } },
  setup: (props) => () => h('div', { role: 'alert', 'data-color': props.color }, props.title),
})

/** Drawn in place. Like the real one, it says when it is gone, so that the editor can put the focus back. */
export const UModal = defineComponent({
  props: { open: Boolean, title: String, description: String, content: Object, portal: null },
  emits: ['update:open'],
  setup(props, { slots, emit }) {
    watch(() => props.open, (open) => { if (!open) props.content?.onCloseAutoFocus?.(new Event('close', { cancelable: true })) }, { flush: 'post' })
    const opened = () => props.content?.onOpenAutoFocus?.(new Event('open', { cancelable: true }))
    watch(() => props.open, (open) => { if (open) opened() }, { flush: 'post' })
    onMounted(() => { if (props.open) opened() })
    return () =>
      props.open
        ? h('div', { role: 'dialog' }, [
            h('h2', props.title),
            h('p', props.description),
            slots.body?.(),
            slots.footer?.(),
            h('button', { 'data-test': 'escape', onClick: () => emit('update:open', false) }),
          ])
        : null
  },
})

/** One text input per field that is to be shown, with its messages. A field with a message is marked invalid, as the admin does. */
export const EntryForm = defineComponent({
  inheritAttrs: false,
  props: ['fields', 'sections', 'modelValue', 'errors', 'nested', 'records', 'form', 'record', 'typeApiId', 'path'],
  emits: ['update:modelValue'],
  setup: (props, { emit }) => () =>
    h('div', props.sections[0].keys.map((key: string) =>
      h('label', { key, 'data-key': key }, [
        h('input', { value: props.modelValue[key], 'aria-invalid': props.errors?.[key] ? 'true' : undefined, onInput: (e: Event) => emit('update:modelValue', { ...props.modelValue, [key]: (e.target as HTMLInputElement).value }) }),
        props.errors?.[key],
        JSON.stringify(props.nested?.[key]),
      ]),
    )),
})
