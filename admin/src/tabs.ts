// The rules of a form's tabs, without anything on the screen. They know only of fields, so that any form can use them.
import type { FieldView } from '../plugin-api'

export interface FormTab {
  name: string
  label: string
  keys: string[]
}

/**
 * The tabs to draw for these fields: [] when there is at most one. A field in no tab joins the first; a key that is no
 * field is dropped; a tab left empty is dropped. Anything that is not a list counts as no tabs.
 */
export function tabsFor(fields: FieldView[], tabs: FormTab[] | undefined): FormTab[] {
  // The tabs come from the server, and an answer of another shape must not take the form down.
  if (!Array.isArray(tabs) || !tabs.length) return []
  // The server and the fields can disagree while a new version is being deployed, and no field may get lost.
  const known = new Set(fields.map((field) => field.key))
  const placed = new Set(tabs.flatMap((tab) => tab.keys))
  const rest = fields.map((field) => field.key).filter((key) => !placed.has(key))
  const filled = tabs
    .map((tab, i) => ({ ...tab, keys: [...tab.keys.filter((key) => known.has(key)), ...(i === 0 ? rest : [])] }))
    .filter((tab) => tab.keys.length)
  return filled.length > 1 ? filled : []
}

/** The names of the tabs that hold a field with a message, own or nested. */
export function tabsWithErrors(tabs: FormTab[], byField: Record<string, string>, nested: Record<string, Record<string, string>>): string[] {
  return tabs.filter((tab) => tab.keys.some((key) => key in byField || Object.keys(nested[key] ?? {}).length)).map((tab) => tab.name)
}

/**
 * The name of the tab to show: the first that is marked, or else the one that is showing, or else the first. Undefined
 * without tabs.
 */
export function tabToShow(tabs: FormTab[], marked: string[], showing?: string): string | undefined {
  return tabs.find((tab) => marked.includes(tab.name))?.name ?? showing ?? tabs[0]?.name
}
