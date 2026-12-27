// A Vite plugin that writes down which npm packages went into the files Vite built, as a JSON list of their folders
// ("node_modules/vue"), for third-party-notices.mjs. It asks the build itself, so a package counts however package.json
// declares it. One that is marked "external" is not in the built files and not in the list.
import { mkdirSync, writeFileSync } from 'node:fs'
import { dirname, relative, resolve } from 'node:path'

export function recordBundledPackages(file) {
  let root
  const styles = new Set()
  return {
    name: 'record-bundled-packages',
    enforce: 'pre',
    apply: 'build',
    configResolved(config) {
      root = config.root
    },
    // Vite copies what a stylesheet imports into it without making it a module, so those packages are read from the text.
    transform(code, id) {
      if (!/\.(css|scss|sass|less|styl|pcss|postcss)($|\?)/.test(id)) return
      for (const [, name] of code.matchAll(/@(?:import|use|forward|plugin)\s+(?:url\()?["']((?:@[\w.-]+\/)?[\w-][\w.-]*)(?=["'/])/g)) {
        styles.add(`node_modules/${name}`)
      }
    },
    generateBundle() {
      const folders = [...this.getModuleIds()]
        .map((source) => source.replace(/^\0/, '').replaceAll('\\', '/').match(/^.*\/node_modules\/(@[^/]+\/)?[^/]+(?=\/)/)?.[0])
        .filter((folder) => folder !== undefined)
        .map((folder) => relative(root, folder).replaceAll('\\', '/'))
      const output = resolve(root, file)
      mkdirSync(dirname(output), { recursive: true })
      writeFileSync(output, JSON.stringify([...new Set([...folders, ...styles])].sort(), null, 2) + '\n')
    },
  }
}
