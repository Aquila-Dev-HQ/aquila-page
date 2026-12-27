import type { Plugin } from 'vite'

/** Writes the folders of the npm packages in the built files to `file`, a path from the folder of vite.config.ts. */
export function recordBundledPackages(file: string): Plugin
