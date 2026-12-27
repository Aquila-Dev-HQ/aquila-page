/**
 * What does not match between the slots written in a template file and the keys of the slots set up in the CMS, as
 * sentences for the template's form. `fileSlots` are the names in the file's slot tags.
 */
export function slotHints(fileSlots: string[], keys: string[]): string[] {
  const inFile = new Set(fileSlots)
  // A slot that was just added has no key yet. Two with the same key are the server's to refuse; one hint will do.
  const setUp = new Set(keys.filter((key) => key !== ''))
  return [
    ...[...inFile].filter((name) => !setUp.has(name)).map((name) => `This file has a slot "${name}" with no slot set up here.`),
    ...[...setUp].filter((key) => !inFile.has(key)).map((key) => `The slot "${key}" is not in this file.`),
  ]
}
