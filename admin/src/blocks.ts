// The rules of a page's blocks, without anything on the screen. A page holds one flat list; each block carries the key
// of its slot (`slot`) and the id of the row, in the template's list of allowed blocks, that it was added from
// (`source`). No function here changes what it is given.
import { toRaw } from 'vue'
import type { FieldView, RecordValue, RecordView } from '../plugin-api'
import { isUnread } from './records'

type Records = Record<string, RecordView>

/** The part of a template that matters here, as the admin API sends it in an item's `data`. */
export interface TemplateData {
  slots?: RecordValue[] | null
}

/** A row of a slot's allowed blocks that a block can be added from. */
export interface AllowedRow {
  id: string
  /** The name of the block's class. */
  block: string
  /** What the author sees: the row's name, or else the block's label. */
  name: string
}

export interface PlacedBlock {
  /** Its position in the page's whole list, which is also how the server names it in an error. */
  index: number
  block: RecordValue
  /** The name of the row it came from, or else the block's label. */
  name: string
  /** The slot no longer offers the row it came from. It is still drawn, without the row's CSS class. */
  rowGone: boolean
  /** It could not be read, or its class is gone: it can only be removed. */
  unknown: boolean
}

export interface SlotGroup {
  key: string
  label: string
  rows: AllowedRow[]
  blocks: PlacedBlock[]
}

/**
 * The page's blocks under the slots of its template, and those whose slot the template doesn't have. The latter stay on
 * the page, so that they are back when the template is switched back.
 */
export function groupBlocks(
  blocks: RecordValue[],
  template: TemplateData | null,
  records: Records,
): { slots: SlotGroup[]; notShown: PlacedBlock[] } {
  const readable = (list: unknown) => ((list as RecordValue[] | null | undefined) ?? []).filter((record) => !record._unknown)
  const labelOf = (type: unknown) => records[String(type)]?.label ?? String(type ?? '')
  const place = (block: RecordValue, index: number, rows?: RecordValue[]): PlacedBlock => {
    const row = rows?.find((r) => r._id === block.source)
    return {
      index,
      block,
      name: (row?.name as string | null) || labelOf(block._type),
      rowGone: rows !== undefined && !row,
      unknown: isUnread(block, records),
    }
  }

  const slots = readable(template?.slots).map((slot): SlotGroup => {
    const rows = readable(slot.blocks)
    return {
      key: String(slot.key),
      label: (slot.label as string | null) || String(slot.key),
      rows: rows
        .filter((row) => records[String(row.block)]) // a class that is gone has no fields to fill in
        .map((row) => ({ id: row._id!, block: String(row.block), name: (row.name as string | null) || labelOf(row.block) })),
      blocks: blocks.flatMap((block, i) => (block.slot === slot.key ? [place(block, i, rows)] : [])),
    }
  })
  const keys = new Set<unknown>(slots.map((slot) => slot.key))
  return { slots, notShown: blocks.flatMap((block, i) => (keys.has(block.slot) ? [] : [place(block, i)])) }
}

/** Moves a block among those of its slot; `from` and `to` count only these. All other blocks keep their position. */
export function moveWithinSlot(blocks: RecordValue[], slotKey: string, from: number, to: number): RecordValue[] {
  const own = blocks.filter((block) => block.slot === slotKey)
  const [moved] = own.splice(from, 1)
  own.splice(to, 0, moved)
  // The slot's places in the list stay the same; its blocks fill them in their new order.
  return blocks.map((block) => (block.slot === slotKey ? own.shift()! : block))
}

/** Adds a new block, made from `row`, after the last one of its slot. */
export function addBlock(blocks: RecordValue[], slotKey: string, row: AllowedRow, record: RecordValue): RecordValue[] {
  const last = blocks.map((block) => block.slot).lastIndexOf(slotKey)
  const at = last === -1 ? blocks.length : last + 1
  return [...blocks.slice(0, at), { ...record, slot: slotKey, source: row.id }, ...blocks.slice(at)]
}

/** A block's class without `slot` and `source`, which the editor sets and the author never sees. */
export function contentOf(type: RecordView): RecordView {
  return { ...type, fields: type.fields.filter((field) => field.key !== 'slot' && field.key !== 'source') }
}

/** The messages about the block at `index`, by the path inside it; '' is the block itself. */
export function errorsFor(errors: Record<string, string> | undefined, index: number): Record<string, string> {
  const start = `[${index}]`
  return Object.fromEntries(
    Object.entries(errors ?? {})
      .filter(([path]) => path.startsWith(start))
      .map(([path, message]) => [path.slice(start.length).replace(/^\./, ''), message]),
  )
}

/** A block's messages, sorted by what shows them. */
export interface BlockErrors {
  /** About a field itself, by field key: the admin's form shows it beside the field. */
  byField: Record<string, string>
  /** About something inside a field's value, by field key and then by the rest of the path: for the field's editor. */
  nested: Record<string, Record<string, string>>
  /** All others, which no field shows. */
  own: string[]
}

/** Sorts the messages of `errorsFor` for a form that shows the fields of `type`; without a type, none has a field. */
export function sortByField(type: RecordView | undefined, errors: Record<string, string>): BlockErrors {
  const sorted: BlockErrors = { byField: {}, nested: {}, own: [] }
  for (const [path, message] of Object.entries(errors)) {
    const field = type?.fields.find(({ key }) => path === key || path.startsWith(`${key}[`))
    if (!field) sorted.own.push(path ? `${path}: ${message}` : message)
    else if (path === field.key) sorted.byField[path] = message
    else (sorted.nested[field.key] ??= {})[path.slice(field.key.length)] = message
  }
  return sorted
}

/**
 * A block's messages without those about a position inside a field, such as `images[1].file`, whose value is another in
 * `after` than in `before`: the author may have moved the records in it, and the message would land on the wrong one.
 */
export function withoutMoved(
  errors: Record<string, string>,
  before: Record<string, unknown>,
  after: Record<string, unknown>,
): Record<string, string> {
  return Object.fromEntries(
    Object.entries(errors).filter(([path]) => {
      const key = /^([^.[]+)\[/.exec(path)?.[1]
      // toRaw: the form's values come wrapped by Vue, and a wrapped list is not === to the list itself.
      return key === undefined || toRaw(before[key]) === toRaw(after[key])
    }),
  )
}

/**
 * A message for each required field without a value, also in the records inside, with the paths the server would use.
 *
 * It looks at the value as the form holds it, before the `toRequest` of the field's editor. So an editor that a module
 * registers for a field inside a block, and that keeps `null` or '' for something `toRequest` turns into a real value,
 * is refused here when the field is required. Such an editor should hold another value.
 */
export function missingIn(type: RecordView, record: Record<string, unknown>, records: Records): Record<string, string> {
  const missing: Record<string, string> = {}
  for (const field of type.fields) {
    const value = record[field.key]
    if (field.required && isEmpty(value)) missing[field.key] = 'Required'
    if (!isRepeater(field)) continue
    for (const [i, inner] of ((value as RecordValue[] | null) ?? []).entries()) {
      if (isUnread(inner, records)) continue
      for (const [path, message] of Object.entries(missingIn(records[inner._type], inner, records))) {
        missing[`${field.key}[${i}].${path}`] = message
      }
    }
  }
  return missing
}

const isRepeater = (field: FieldView) => field.type === 'repeater'
// An empty list is not "empty": `required` also stands for @NotNull, which it satisfies. Where it does not (@NotEmpty), the
// server says so when the page is saved.
const isEmpty = (value: unknown) => value === null || value === undefined || (typeof value === 'string' && value.trim() === '')
