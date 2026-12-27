<script setup lang="ts">
// The slots of a template: the admin's own list of records, and below it what does not match the chosen template file.
// The hints only warn, so a template can be set up before its file is finished.
//
// UAlert is the admin app's component, found by name at runtime, so nothing imports it.
import { computed, ref, watch } from 'vue'
import type { FieldEditorProps, RecordValue } from '../plugin-api'
import { slotHints } from './slotHints'

/** What the server's TemplateFilesAdminController sends for each file. */
interface TemplateFile {
  view: string
  slots: string[]
}

const props = defineProps<FieldEditorProps<RecordValue[] | null>>()
const emit = defineEmits<{ 'update:modelValue': [value: RecordValue[]] }>()
const { RepeaterField } = window.AquilaAdmin.components

const files = ref<TemplateFile[]>([])
const failed = ref(false)

// Asked again for every choice of a file: the server reads the files anew each time, so a developer who has just added
// a slot tag sees it without reloading the admin. So the answers may differ, and only the one to the latest question
// counts: the clean-up runs when the watch starts again, and an answer or a failure that comes after that is left alone.
watch(
  () => props.form.file,
  async (file, _, onCleanup) => {
    let superseded = false
    onCleanup(() => (superseded = true))
    if (!file) return
    try {
      const answer = await window.AquilaAdmin.api<TemplateFile[]>('GET', '/page/template-files')
      if (superseded) return
      files.value = answer
      failed.value = false
    } catch {
      if (!superseded) failed.value = true
    }
  },
  { immediate: true },
)

const hints = computed(() => {
  if (!props.form.file) return []
  if (failed.value) return ['Could not load the template files, so the slots are not compared with the file.']
  // No such file: it is gone, or the first answer is not in yet. A list of every slot would only be noise.
  const chosen = files.value.find((file) => file.view === props.form.file)
  if (!chosen) return []
  return slotHints(chosen.slots, (props.modelValue ?? []).map((slot) => (typeof slot.key === 'string' ? slot.key : '')))
})
</script>

<template>
  <div>
    <!-- It finds the editor of the blocks inside each slot by itself: see main.ts. -->
    <RepeaterField v-bind="props" @update:model-value="emit('update:modelValue', $event)" />
    <UAlert v-for="hint in hints" :key="hint" class="hint" color="warning" variant="subtle" icon="i-lucide-triangle-alert" :title="hint" />
  </div>
</template>

<!-- The admin's Tailwind classes are not part of what a module may use, so the editors bring their own few rules. -->
<style scoped>
.hint {
  margin-top: 0.5rem;
}
</style>
