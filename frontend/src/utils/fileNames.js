// Long file names are shortened in the middle, keeping the start and the extension: "Силлабус INF210…данных.docx".
// The full name goes into a tooltip (components/FileName.jsx).

const ELLIPSIS = '…'

/** {@code name} cut in the middle to at most {@code max} characters, the extension (up to 8 characters) kept. */
export function middleTruncate(name, max = 40) {
  const text = String(name ?? '')
  if (text.length <= max) return text
  const dot = text.lastIndexOf('.')
  const extension = dot > 0 && text.length - dot <= 9 ? text.slice(dot) : ''
  const base = extension ? text.slice(0, dot) : text
  const room = Math.max(max - extension.length - ELLIPSIS.length, 2)
  const head = Math.ceil(room * 0.6)
  const tail = room - head
  return `${base.slice(0, head).trimEnd()}${ELLIPSIS}${tail > 0 ? base.slice(-tail).trimStart() : ''}${extension}`
}
