// The entry of this module's admin bundle. The admin app loads the built script with a <script> tag before it starts its
// router, and hands over window.AquilaAdmin (see ../plugin-api.d.ts).
import AllowedBlocksEditor from './AllowedBlocksEditor.vue'
import BlocksEditor from './BlocksEditor.vue'
import SlotsEditor from './SlotsEditor.vue'

const admin = window.AquilaAdmin

// The first version could only add screens. Without this check the bundle would stop at a function that isn't there.
if (admin.version < 2) {
  console.error(
    `aquila-page needs a newer aquila-cms: it adds editors to the admin's forms, which takes version 2 of ` +
      `window.AquilaAdmin, and this is version ${admin.version}. Its editors were not added.`,
  )
} else {
  admin.registerFieldEditor('page-template', 'slots', { component: SlotsEditor, empty: () => [] })
  // The list of blocks inside each slot.
  admin.registerFieldEditor('page-template', 'slots.blocks', { component: AllowedBlocksEditor, empty: () => [] })
  // Every page, also a site's own page class: it keeps the type's name.
  admin.registerFieldEditor('page', 'blocks', { component: BlocksEditor, empty: () => [] })
}
