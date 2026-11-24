// A small, safe Markdown reader for AI answers: it builds plain data (no HTML strings), which MarkdownText renders
// as React elements, so any HTML in an answer is shown as text. Supported: paragraphs, "-"/"*"/"+" and "1." lists
// with one level of nesting, headings (#..######), fenced code blocks, a horizontal rule, **bold**, *italic*,
// _italic_, `inline code` and backslash escapes. Bracketed text ("[1]", "[file_2.pdf, фрагмент 3]") is never parsed
// for emphasis, so citations reach the renderer whole.

const FENCE = /^ {0,3}(`{3,}|~{3,})\s*([\w+-]*)\s*$/
const HEADING = /^ {0,3}(#{1,6})\s+(.*?)\s*#*\s*$/
const RULE = /^ {0,3}([-*_])(?:\s*\1){2,}\s*$/
const LIST_ITEM = /^(\s*)([-*+•]|\d{1,3}[.)])\s+(.*)$/
const BRACKETED = /^\[[^[\]\n]{1,300}\]/
const ESCAPABLE = /[\\`*_[\]#+\-.!()>~|{}]/

function indentWidth(spaces) {
  return spaces.replace(/\t/g, '    ').length
}

function listItem(line) {
  const match = LIST_ITEM.exec(line)
  if (!match) return null
  const marker = match[2]
  const ordered = /\d/.test(marker)
  return {
    indent: indentWidth(match[1]),
    ordered,
    start: ordered ? Number.parseInt(marker, 10) : null,
    text: match[3],
  }
}

function isBlank(line) {
  return line.trim() === ''
}

/** Blocks of {@code text}: paragraph, heading, list, code, rule. */
export function parseMarkdown(text) {
  const lines = String(text ?? '').replace(/\r\n?/g, '\n').split('\n')
  const blocks = []
  let i = 0

  while (i < lines.length) {
    const line = lines[i]
    if (isBlank(line)) {
      i += 1
      continue
    }

    const fence = FENCE.exec(line)
    if (fence) {
      const closing = fence[1]
      const body = []
      i += 1
      const isClosing = (candidate) => {
        const trimmed = candidate.trim()
        return trimmed.length >= closing.length && [...trimmed].every((c) => c === closing[0])
      }
      while (i < lines.length && !isClosing(lines[i])) {
        body.push(lines[i])
        i += 1
      }
      i += 1 // the closing fence (or past the end when it is missing)
      blocks.push({ type: 'code', lang: fence[2] || null, text: body.join('\n') })
      continue
    }

    const heading = HEADING.exec(line)
    if (heading) {
      blocks.push({ type: 'heading', level: heading[1].length, text: heading[2] })
      i += 1
      continue
    }

    if (RULE.exec(line) && !listItem(line)) {
      blocks.push({ type: 'rule' })
      i += 1
      continue
    }

    if (listItem(line)) {
      const parsed = parseList(lines, i)
      blocks.push(parsed.block)
      i = parsed.next
      continue
    }

    // A paragraph: until a blank line or the start of another block.
    const body = [line.trim()]
    i += 1
    while (i < lines.length && !isBlank(lines[i]) && !FENCE.exec(lines[i]) && !HEADING.exec(lines[i])
      && !listItem(lines[i]) && !RULE.exec(lines[i])) {
      body.push(lines[i].trim())
      i += 1
    }
    blocks.push({ type: 'paragraph', text: body.join('\n') })
  }
  return blocks
}

/**
 * A list starting at {@code start}: items of the first item's kind and indent; more-indented items become one nested
 * list per item (deeper levels join that nested list); other lines continue the current item.
 */
function parseList(lines, start) {
  const first = listItem(lines[start])
  const block = { type: 'list', ordered: first.ordered, start: first.start ?? 1, items: [] }
  const baseIndent = first.indent
  let i = start

  while (i < lines.length) {
    const line = lines[i]
    if (isBlank(line)) {
      // A blank line ends the list unless an item of this list (or a nested one) follows.
      let next = i + 1
      while (next < lines.length && isBlank(lines[next])) next += 1
      const following = next < lines.length ? listItem(lines[next]) : null
      if (!following || following.indent < baseIndent
        || (following.indent === baseIndent && following.ordered !== block.ordered)) break
      i = next
      continue
    }

    const item = listItem(line)
    if (item && item.indent <= baseIndent + 1) {
      if (item.ordered !== block.ordered || item.indent < baseIndent) break
      block.items.push({ text: item.text, children: null })
      i += 1
      continue
    }

    const current = block.items[block.items.length - 1]
    if (item) {
      // Nested: one level is kept; a deeper item joins the same nested list.
      if (!current.children || current.children.ordered !== item.ordered) {
        current.children = { type: 'list', ordered: item.ordered, start: item.start ?? 1, items: [] }
      }
      current.children.items.push({ text: item.text, children: null })
      i += 1
      continue
    }

    // Not an item: a heading, a fence or a rule ends the list; anything else continues the last item's text.
    if (FENCE.exec(line) || HEADING.exec(line) || RULE.exec(line)) break
    const target = current.children ? current.children.items[current.children.items.length - 1] : current
    target.text += `\n${line.trim()}`
    i += 1
  }
  return { block, next: i }
}

function isWordChar(char) {
  return Boolean(char) && /[\p{L}\p{N}]/u.test(char)
}

function isSpace(char) {
  return !char || /\s/.test(char)
}

/**
 * Where the closing {@code delimiter} of an emphasis opened before {@code from} is, or -1. Code spans and bracketed
 * text are skipped; a single "*" does not close on "**".
 */
function findClose(text, from, delimiter) {
  let i = from
  while (i < text.length) {
    const char = text[i]
    if (char === '\\') {
      i += 2
      continue
    }
    if (char === '`') {
      const run = /^`+/.exec(text.slice(i))[0]
      const end = text.indexOf(run, i + run.length)
      if (end > 0) {
        i = end + run.length
        continue
      }
    }
    if (char === '[') {
      const bracket = BRACKETED.exec(text.slice(i))
      if (bracket) {
        i += bracket[0].length
        continue
      }
    }
    if (text.startsWith(delimiter, i) && !isSpace(text[i - 1])) {
      const single = delimiter.length === 1
      const doubled = single && (text[i + 1] === delimiter || text[i - 1] === delimiter)
      const underscoreOk = delimiter[0] !== '_' || !isWordChar(text[i + delimiter.length])
      if (!doubled && underscoreOk) return i
    }
    i += 1
  }
  return -1
}

function pushText(nodes, text) {
  if (!text) return
  const last = nodes[nodes.length - 1]
  if (last && last.type === 'text') last.text += text
  else nodes.push({ type: 'text', text })
}

/** Inline nodes of one block's text: text, strong, em, code. */
export function parseInline(text) {
  const source = String(text ?? '')
  const nodes = []
  let i = 0
  while (i < source.length) {
    const char = source[i]

    if (char === '\\' && ESCAPABLE.test(source[i + 1] ?? '')) {
      pushText(nodes, source[i + 1])
      i += 2
      continue
    }

    if (char === '`') {
      const run = /^`+/.exec(source.slice(i))[0]
      const end = source.indexOf(run, i + run.length)
      if (end > 0) {
        const code = source.slice(i + run.length, end)
        nodes.push({ type: 'code', text: code.length > 2 && code.startsWith(' ') && code.endsWith(' ') ? code.slice(1, -1) : code })
        i = end + run.length
        continue
      }
      pushText(nodes, run)
      i += run.length
      continue
    }

    if (char === '[') {
      const bracket = BRACKETED.exec(source.slice(i))
      if (bracket) {
        pushText(nodes, bracket[0])
        i += bracket[0].length
        continue
      }
    }

    if (char === '*' || char === '_') {
      const double = source[i + 1] === char
      const delimiter = double ? char + char : char
      const after = source[i + delimiter.length]
      const leftOk = char !== '_' || !isWordChar(source[i - 1])
      if (leftOk && !isSpace(after) && after !== char) {
        const close = findClose(source, i + delimiter.length, delimiter)
        if (close > i + delimiter.length) {
          const inner = source.slice(i + delimiter.length, close)
          nodes.push({ type: double ? 'strong' : 'em', children: parseInline(inner) })
          i = close + delimiter.length
          continue
        }
      }
      pushText(nodes, delimiter)
      i += delimiter.length
      continue
    }

    pushText(nodes, char)
    i += 1
  }
  return nodes
}
