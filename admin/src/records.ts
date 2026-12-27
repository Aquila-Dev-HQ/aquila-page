// What the module's two lists of records have in common.
import { nextTick, toRaw } from 'vue'
import type { RecordValue, RecordView } from '../plugin-api'

/** The server could not read the record. It must stay in its list exactly as it is, or be removed. */
export function isUnread(record: RecordValue, records: Record<string, RecordView>): boolean {
  return record._unknown === true || !records[record._type]
}

const unreadKeys = new WeakMap<object, string>()
let unreadCount = 0

/**
 * What a list keeps its errors by, so that they follow a record that moves: the record's id. A record that could not be
 * read may have none, or one that another has too; it is never edited, so the object itself stands for it. (The
 * admin's own list does the same.)
 */
export function keyOf(record: RecordValue, records: Record<string, RecordView>): string {
  if (record._id && !isUnread(record, records)) return record._id
  const object = toRaw(record)
  if (!unreadKeys.has(object)) unreadKeys.set(object, `unread-${++unreadCount}`)
  return unreadKeys.get(object)!
}

/**
 * Moves a row with its "up" (-1) or "down" (1) button and keeps the focus on it: the browser drops the focus of an
 * element that changes place, and of a button that becomes disabled. The two buttons must be next to each other.
 */
export async function moveByButton(event: MouseEvent, by: -1 | 1, move: () => void): Promise<void> {
  const pressed = event.currentTarget as HTMLButtonElement
  const other = (by === -1 ? pressed.nextElementSibling : pressed.previousElementSibling) as HTMLElement
  move()
  await nextTick()
  if (pressed.disabled) other.focus()
  else pressed.focus()
}

/** Prepares a drag that starts at a row's handle. */
export function startDrag(event: DragEvent, rowSelector: string): void {
  const data = event.dataTransfer
  const row = (event.currentTarget as HTMLElement).closest(rowSelector)
  if (!data || !row) return
  data.effectAllowed = 'move'
  data.setData('application/x-aquila-page-row', '') // some browsers start no drag without data
  data.setDragImage(row, 16, 16) // the whole row, not just its handle
}
