// What the admin app offers a module's bundle, on window.AquilaAdmin: adding screens, and replacing the editor of a
// field. A module's tsconfig.json includes this file by relative path, or a copy of it, so it imports nothing but Vue's
// types.
//
// A module builds its bundle with Vite in library mode, as one classic script ("iife") with `vue` left out and mapped
// to AquilaAdmin.vue: the bundle then runs on the admin app's own copy of Vue, not a second one.
//
// Its templates can use these components by name: UTable, UCard, UBadge, UButton, UAlert and, since version 2, UModal,
// UDropdownMenu, UFormField, UInput, USelect, UIcon.
//
// Version 2 only adds to version 1, so a bundle written for version 1 runs unchanged. A bundle that needs the new parts
// checks `AquilaAdmin.version >= 2` first.
import type { Component } from 'vue'

/** A screen a bundle adds: a route under the admin layout and an item in the sidebar, after "Media". */
export interface AdminScreen {
  /** The route below /cms/admin/, with no leading slash, for example `my-module/things`. */
  path: string
  label: string
  /** A Lucide icon name such as `i-lucide-layout-template`. */
  icon?: string
  component: Component
}

// ---- Since version 2: the editor of a field

export type FieldType =
  | 'text'
  | 'longText'
  | 'richText'
  | 'number'
  | 'boolean'
  | 'date'
  | 'dateTime'
  | 'select'
  | 'tags'
  | 'media'
  | 'mediaList'
  | 'link'
  | 'links'
  | 'repeater'

/** A field of a content type or of a record class, as declared in Java. */
export interface FieldView {
  key: string
  label: string
  help: string | null
  type: FieldType
  required: boolean
  listed: boolean
  searchable: boolean
  filterable: boolean
  /** Depends on `type`. For a repeater: `{ records: string[], mixed: boolean }`, the names of the classes it may hold. */
  options: Record<string, unknown> | null
}

/** A group of fields in a form. The group of a type's own fields has no label. */
export interface SectionView {
  label: string | null
  keys: string[]
}

/** A class of the records a repeater field holds. */
export interface RecordView {
  name: string
  label: string
  fields: FieldView[]
}

/**
 * One record of a repeater field: its values by field key, beside `_type` (the name of its class) and `_id`.
 *
 * With `_unknown` the server could not read it: its class is gone or, when there is a `_reason`, a stored value no
 * longer fits. Keep such a record in the list exactly as it is, or leave it out to remove it.
 */
export interface RecordValue {
  _type: string
  _id?: string
  _unknown?: true
  _reason?: string
  [key: string]: unknown
}

/**
 * The props every editor is given. It reports a change by emitting `update:modelValue` with the whole new value, and
 * never changes a prop.
 *
 * Declare ALL of them in the component (`field`, `modelValue`, `error`, `errors`, `records`, `form`, `record`), also
 * those it has no use for: Vue writes a prop that is not declared onto the component's root HTML element, as an attribute.
 */
export interface FieldEditorProps<Value = unknown> {
  field: FieldView
  modelValue: Value
  /** The message about the field itself. The form already shows it below the editor. */
  error?: string
  /** The messages about something inside the value, by path below the field, such as `[1].heading`. The editor shows these. */
  errors?: Record<string, string>
  /** The record classes of the content type, by name. */
  records: Record<string, RecordView>
  /** The current values of the whole item's form, also inside a record; for an editor that depends on another field. Read-only. */
  form: Readonly<Record<string, unknown>>
  /**
   * The current values of the record the field is in, with its `_type` and `_id`; absent for a field of the item
   * itself. In a list that mixes record classes, `record._type` tells which one this is. Read-only.
   */
  record?: Readonly<RecordValue>
}

/**
 * The place of a field in a content type. `path` is the field's key or, for a field inside records, the keys on the way
 * to it joined by dots: `sections` is the type's own field, `sections.links` the `links` field of every record in
 * `sections`. It holds no record class and no position.
 */
export interface FieldPlace {
  typeApiId: string
  path: string
}

export interface FieldEditorDef {
  /** Takes FieldEditorProps and emits `update:modelValue`. */
  component: Component
  /** The value for a new item or record, and for one that has none stored. */
  empty: (field: FieldView) => unknown
  /**
   * Converts the value to what the API expects when the item is saved. Leave it out when the editor keeps the value in
   * the shape it was given: the conversion of the field's kind is then used, for a repeater at every depth. One of your
   * own for a repeater calls `records.recordToRequest(record, records[record._type], records, place)` for each record.
   */
  toRequest?: (value: unknown, field: FieldView, records: Record<string, RecordView>, place?: FieldPlace) => unknown
}

/**
 * The props of `components.EntryForm`. It emits `update:modelValue` with a new object when a field changes.
 *
 * An editor that draws the records of a list itself passes the content type and the path it was registered for, here as
 * `typeApiId` and `path`, and to `records.emptyRecord` as `{ typeApiId, path }`. Without them nothing fails, but the
 * editors that modules registered for fields inside those records are passed over: the form draws the default ones, and
 * a new record gets the default empty values, which may not be what the registered editor expects.
 */
export interface EntryFormProps {
  fields: FieldView[]
  /** Which fields to show, in which order. For the fields of a record: `[{ label: null, keys: [...] }]`. */
  sections: SectionView[]
  /** The values by field key: an item's form, or one record. */
  modelValue: Record<string, unknown>
  /** The message about each field itself, by field key. */
  errors?: Record<string, string>
  /** The messages about something inside a field's value: by field key, then by path below the field. */
  nested?: Record<string, Record<string, string>>
  /** The editor's own `records` prop. */
  records: Record<string, RecordView>
  /** The editor's own `form` prop. Without it, `modelValue` counts as the whole item. */
  form?: Readonly<Record<string, unknown>>
  /** The record whose fields these are: the same object as `modelValue`. The editors get it as their `record`. */
  record?: Readonly<RecordValue>
  /** The content type. Without it the form uses no editors registered with `registerFieldEditor`. */
  typeApiId?: string
  /** For the form of a record: the path of the list it is in, such as `sections`. Leave it out for the item's own fields. */
  path?: string
}

export interface AquilaAdminInterface {
  /** The version of this interface. */
  version: 2
  /** The admin app's Vue. */
  vue: typeof import('vue')
  /** The admin's own API function, for paths below /cms/api/admin: same session, CSRF token and re-login. */
  api: <T>(method: 'GET' | 'POST' | 'PUT' | 'DELETE', path: string, body?: unknown) => Promise<T>
  /** A path that is already taken is refused and logged to the console. */
  registerScreen: (screen: AdminScreen) => void

  /**
   * Since version 2. Replaces the editor of one field of one content type. `fieldPath` is the `path` of FieldPlace, so
   * `registerFieldEditor('post', 'sections.links', …)` replaces only the list inside each section, while `sections`
   * keeps the default editor. A second editor for the same field is refused and logged to the console.
   */
  registerFieldEditor: (typeApiId: string, fieldPath: string, def: FieldEditorDef) => void
  /** Since version 2. Parts of the admin's own form, to draw inside an editor. */
  components: {
    /** Draws the editors for a list of fields and an object with their values. Takes EntryFormProps. */
    EntryForm: Component
    /**
     * The default editor of a repeater field, so an editor can wrap it and add to it. Takes FieldEditorProps: pass on
     * the editor's own. It reports changes as every editor does, so pass its `update:modelValue` on as your own too, or
     * nothing the user does in the list reaches the form. It finds the editors registered for fields inside its records
     * by itself.
     */
    RepeaterField: Component
  }
  /**
   * Since version 2. What the default editor does with records. `place` is the place of the list the record belongs to;
   * without it, editors registered for fields inside the record are not asked for their empty value or conversion.
   */
  records: {
    /** A new record of the class, with an `_id` and each field's empty value. */
    emptyRecord: (type: RecordView, place?: FieldPlace) => RecordValue
    /**
     * Turns a record into what the API expects, with the records nested in it. `type` is its class, undefined when that
     * is gone; `records` are all classes. A record that could not be read is returned as it came.
     */
    recordToRequest: (
      value: RecordValue,
      type: RecordView | undefined,
      records: Record<string, RecordView>,
      place?: FieldPlace,
    ) => RecordValue
    /** A few words that tell the record apart, for a heading: its first text that is not empty, or ''. */
    recordSummary: (value: Record<string, unknown>, type: RecordView) => string
    /** An id for a record made without `emptyRecord`. */
    newRecordId: () => string
  }
}

declare global {
  interface Window {
    AquilaAdmin: AquilaAdminInterface
  }
}
