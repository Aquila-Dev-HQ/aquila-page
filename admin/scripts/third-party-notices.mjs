// Writes the notices file for the npm libraries that the built admin files contain, and fails the build when one of
// them has a licence that is not in ALLOWED below, or does not say what its licence is.
//
// Run by the Maven build after "npm run build", from the folder that holds package-lock.json:
//   node scripts/third-party-notices.mjs <list from bundled-packages.mjs> <file to write>
//
// It lists the packages that the build found in the built files, and also every package in package-lock.json that is not
// marked "dev": the "dependencies" of package.json and everything they need in turn. So it can name a package that no
// built file uses.
//
// What it can miss: a development-only package that is reached only through another package's stylesheet, or only by
// "url(...)" in a style; what a web worker imports; and the short helper code that build tools write into their output.
//
// A package that does not say what its licence is can get one in licence-overrides.json beside this script, for one
// exact version, with the evidence for it and the whole licence text, which is kept in a file ("textFile").
import { existsSync, mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { dirname, join } from 'node:path'

const ALLOWED = [
  'MIT', 'Apache-2.0', 'BSD-2-Clause', 'BSD-3-Clause', 'ISC', '0BSD', 'CC0-1.0', 'Unlicense', 'BlueOak-1.0.0',
  'Python-2.0', 'CC-BY-4.0', 'MPL-2.0',
]

const FROM_REPOSITORY = "licence taken from the project's repository; the package declares none"

const [bundledList, output] = process.argv.slice(2)
if (!output) fail('Usage: node scripts/third-party-notices.mjs <list from bundled-packages.mjs> <file to write>')
if (!existsSync(bundledList)) fail(`${bundledList} is missing; "npm run build" writes it`)

const packages = JSON.parse(readFileSync('package-lock.json', 'utf8')).packages
const bundled = JSON.parse(readFileSync(bundledList, 'utf8'))
const unknown = bundled.filter((path) => !packages[path])
if (unknown.length > 0) fail(`In the built files, but not in package-lock.json: ${unknown.join(', ')}`)

// The same version can be installed in more than one place; it is listed once.
const libraries = new Map()
for (const [path, entry] of Object.entries(packages)) {
  if (path === '' || (entry.dev && !bundled.includes(path))) continue
  const name = entry.name ?? path.slice(path.lastIndexOf('node_modules/') + 'node_modules/'.length)
  const id = `${name} ${entry.version}`
  const known = libraries.get(id)
  if (!known) libraries.set(id, { id, licence: entry.license, texts: licenceTexts(path) })
  else if (known.texts.length === 0) known.texts = licenceTexts(path)
}
const sorted = [...libraries.values()].sort((a, b) => (a.id < b.id ? -1 : 1))

const overridesFile = new URL('licence-overrides.json', import.meta.url)
const overrides = existsSync(overridesFile) ? JSON.parse(readFileSync(overridesFile, 'utf8')) : []
for (const { name, version, licence, evidence, textFile } of overrides) {
  const library = libraries.get(`${name} ${version}`)
  if (!library) fail(`licence-overrides.json names ${name} ${version}, which is no longer in the jar; remove or renew it`)
  if (library.licence) fail(`licence-overrides.json names ${name} ${version}, but the package now declares ${library.licence}`)
  if (!licence || !evidence || !textFile) {
    fail(`licence-overrides.json must give "licence", "evidence" and "textFile" for ${name} ${version}`)
  }
  const file = new URL(textFile, import.meta.url)
  const text = existsSync(file) ? readFileSync(file, 'utf8').trim() : ''
  if (!text) fail(`${textFile}, the licence text of ${name} ${version}, is missing or empty`)
  Object.assign(library, { licence, overridden: true, texts: [...library.texts, `${evidence}\n\n${text}`] })
}

const refused = sorted.filter(({ licence }) => !ALLOWED.includes(licence))
if (refused.length > 0) {
  fail([
    'These libraries would go into the jar, but their licence is not one we have agreed to:',
    ...refused.map(({ id, licence }) => `  ${id}: ${licence ?? 'package-lock.json names no licence'}`),
    `Agreed licences: ${ALLOWED.join(', ')}`,
  ].join('\n'))
}

mkdirSync(dirname(output), { recursive: true })
writeFileSync(output, sorted.length === 0 ? none() : notices())

function fail(message) {
  console.error(message)
  process.exit(1)
}

function none() {
  return 'THIRD-PARTY NOTICES\n\nThe JavaScript files in this jar contain no third-party libraries.\n'
}

function notices() {
  // Many packages share one text word for word, so each text is written once, under the names it belongs to.
  const byText = new Map()
  for (const { id, texts } of sorted) {
    for (const text of texts) byText.set(text, [...(byText.get(text) ?? []), id])
  }
  return [
    'THIRD-PARTY NOTICES',
    '',
    'The JavaScript and CSS files in this jar were built from these libraries. Each has its own licence,',
    'named after the colon. The texts that the libraries ship follow the list.',
    '',
    ...sorted.map(({ id, licence, overridden }) => `- ${id}: ${licence}${overridden ? ` (${FROM_REPOSITORY})` : ''}`),
    '',
    'LICENCE TEXTS',
    ...[...byText].flatMap(([text, ids]) => ['', '='.repeat(80), ...ids, '-'.repeat(80), text]),
    '',
  ].join('\n')
}

/** The licence and notice files of an installed package; none for one that is only for another operating system. */
function licenceTexts(path) {
  if (!existsSync(path)) return []
  return readdirSync(path)
    .filter((file) => /^(licen[cs]e|copying|notice)([.-].*)?$/i.test(file))
    .sort()
    .map((file) => readFileSync(join(path, file), 'utf8').replaceAll('\r\n', '\n').trim())
}
