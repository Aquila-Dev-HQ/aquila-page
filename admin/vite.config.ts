import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'
import { recordBundledPackages } from './scripts/bundled-packages.mjs'

// Builds this module's screens for the admin app (see plugin-api.d.ts): one classic script, loaded
// with a <script> tag, that runs on the admin app's own Vue.
export default defineConfig({
  plugins: [vue(), recordBundledPackages('../target/bundled-packages.json')],
  build: {
    // Written straight into the Maven module's classes folder, so the jar picks it up where an AdminPlugin("page")
    // bean is looked for. Vite empties this folder only, not the rest of target/classes.
    outDir: '../target/classes/META-INF/resources/cms/admin/plugins/page',
    emptyOutDir: true,
    // Library mode: no index.html, just the entry. "iife" wraps it in a function, so nothing leaks into the page.
    // A stylesheet, if a component ever has styles of its own, is written beside it as plugin.css.
    lib: {
      entry: 'src/main.ts',
      formats: ['iife'],
      name: 'AquilaPageAdmin',
      fileName: () => 'plugin.js',
      cssFileName: 'plugin',
    },
    rolldownOptions: {
      // "vue" is left out of the file; its imports read from window.AquilaAdmin.vue instead. A second copy of Vue
      // would not share the admin app's router, components or reactivity.
      external: ['vue'],
      output: { globals: { vue: 'AquilaAdmin.vue' } },
    },
  },
  test: {
    environment: 'jsdom',
  },
})
