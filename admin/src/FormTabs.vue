<script setup lang="ts">
// A bar of tabs above the part of a form that belongs to the chosen one. The admin offers modules no tab component.
// It only says which tab was chosen; what the panel shows is up to the parent.
import { useId, useTemplateRef } from 'vue'
import type { FormTab } from './tabs'

const props = defineProps<{
  tabs: FormTab[]
  /** The names of the tabs that hold an error. */
  marked: string[]
  /** The name of the active tab. */
  modelValue: string
}>()
const emit = defineEmits<{ 'update:modelValue': [name: string] }>()

const id = useId()
const tabId = (index: number) => `${id}-tab-${index}`
const activeIndex = () => props.tabs.findIndex((tab) => tab.name === props.modelValue)

const bar = useTemplateRef<HTMLElement>('bar')
/** The keys of the tabs pattern: the arrows move and wrap, Home and End go to the ends, and the focus follows. */
function move(event: KeyboardEvent, from: number) {
  const count = props.tabs.length
  const to = { ArrowLeft: (from + count - 1) % count, ArrowRight: (from + 1) % count, Home: 0, End: count - 1 }[event.key]
  if (to === undefined) return
  event.preventDefault()
  emit('update:modelValue', props.tabs[to].name)
  bar.value?.querySelectorAll<HTMLElement>('[role="tab"]')[to].focus()
}
</script>

<template>
  <div>
    <div ref="bar" role="tablist" class="bar" data-test="form-tabs">
      <button
        v-for="(tab, i) in tabs"
        :id="tabId(i)"
        :key="tab.name"
        type="button"
        role="tab"
        class="tab"
        data-test="form-tab"
        :aria-selected="tab.name === modelValue"
        :aria-controls="`${id}-panel`"
        :tabindex="tab.name === modelValue ? 0 : -1"
        @click="emit('update:modelValue', tab.name)"
        @keydown="move($event, i)"
      >
        {{ tab.label }}
        <span v-if="marked.includes(tab.name)" class="error" data-test="form-tab-error">
          <span class="dot" aria-hidden="true"></span>
          <span class="for-readers">has errors</span>
        </span>
      </button>
    </div>
    <div :id="`${id}-panel`" role="tabpanel" :aria-labelledby="tabId(activeIndex())">
      <slot />
    </div>
  </div>
</template>

<!-- The --ui-... colours are Nuxt UI's, which follow the dark mode; each has a fallback in case the admin stops offering
     them. -->
<style scoped>
.bar {
  display: flex;
  flex-wrap: wrap;
  gap: 0 0.25rem;
  margin-bottom: 1rem;
  border-bottom: 1px solid var(--ui-border, #ddd);
}
.tab {
  display: flex;
  align-items: center;
  gap: 0.375rem;
  padding: 0.5rem 0.75rem;
  margin-bottom: -1px;
  border-bottom: 2px solid transparent;
  font-size: 0.875rem;
  font-weight: 500;
  color: var(--ui-text-muted, #777);
  cursor: pointer;
}
.tab[aria-selected='true'] {
  border-bottom-color: var(--ui-primary, #2563eb);
  color: var(--ui-text-highlighted, inherit);
}
.error {
  display: flex;
}
.dot {
  width: 0.5rem;
  height: 0.5rem;
  border-radius: 50%;
  background: var(--ui-error, #c00);
}
.for-readers {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
}
</style>
