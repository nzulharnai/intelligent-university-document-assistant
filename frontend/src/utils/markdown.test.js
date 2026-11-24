// Run with `npm test` (Node's built-in test runner, no extra dependencies).
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { parseInline, parseMarkdown } from './markdown.js'

const text = (value) => ({ type: 'text', text: value })

test('paragraphs are split by blank lines, single newlines stay inside', () => {
  assert.deepEqual(parseMarkdown('Первая строка\nвторая\n\nНовый абзац'), [
    { type: 'paragraph', text: 'Первая строка\nвторая' },
    { type: 'paragraph', text: 'Новый абзац' },
  ])
})

test('a bulleted list with "-" and "*" markers', () => {
  const [list] = parseMarkdown('- один\n- два\n* три')
  assert.equal(list.type, 'list')
  assert.equal(list.ordered, false)
  assert.deepEqual(list.items.map((item) => item.text), ['один', 'два', 'три'])
})

test('a numbered list keeps its first number', () => {
  const [list] = parseMarkdown('3. третий\n4. четвёртый')
  assert.equal(list.ordered, true)
  assert.equal(list.start, 3)
  assert.equal(list.items.length, 2)
})

test('a list right after a paragraph line starts a list', () => {
  const blocks = parseMarkdown('Сроки:\n- лабораторная 1\n- лабораторная 2')
  assert.equal(blocks[0].type, 'paragraph')
  assert.equal(blocks[1].type, 'list')
  assert.equal(blocks[1].items.length, 2)
})

test('one level of nesting; deeper items join the nested list', () => {
  const [list] = parseMarkdown('1. Лабораторные\n   - лаб 1\n   - лаб 2\n       - деталь\n2. Экзамен')
  assert.equal(list.items.length, 2)
  assert.deepEqual(list.items[0].children.items.map((item) => item.text), ['лаб 1', 'лаб 2', 'деталь'])
  assert.equal(list.items[1].children, null)
})

test('a loose list (blank lines between items) stays one list', () => {
  const blocks = parseMarkdown('- один\n\n- два\n\nПосле списка')
  assert.equal(blocks.length, 2)
  assert.equal(blocks[0].items.length, 2)
  assert.equal(blocks[1].type, 'paragraph')
})

test('continuation lines belong to the item', () => {
  const [list] = parseMarkdown('- начало\n  продолжение')
  assert.equal(list.items[0].text, 'начало\nпродолжение')
})

test('headings', () => {
  assert.deepEqual(parseMarkdown('## Сроки сдачи ##'), [{ type: 'heading', level: 2, text: 'Сроки сдачи' }])
  assert.equal(parseMarkdown('#хэштег')[0].type, 'paragraph')
})

test('fenced code keeps its lines as they are', () => {
  assert.deepEqual(parseMarkdown('```sql\nSELECT *\n  FROM t;\n```\nдальше'), [
    { type: 'code', lang: 'sql', text: 'SELECT *\n  FROM t;' },
    { type: 'paragraph', text: 'дальше' },
  ])
})

test('an unclosed fence runs to the end', () => {
  assert.deepEqual(parseMarkdown('```\nкод'), [{ type: 'code', lang: null, text: 'код' }])
})

test('a horizontal rule', () => {
  assert.equal(parseMarkdown('---')[0].type, 'rule')
})

test('bold, italic and inline code', () => {
  assert.deepEqual(parseInline('**Срок:** 20.12 и *важно* и `SELECT 1`'), [
    { type: 'strong', children: [text('Срок:')] },
    text(' 20.12 и '),
    { type: 'em', children: [text('важно')] },
    text(' и '),
    { type: 'code', text: 'SELECT 1' },
  ])
  assert.deepEqual(parseInline('_курсив_'), [{ type: 'em', children: [text('курсив')] }])
})

test('bold may hold italic', () => {
  assert.deepEqual(parseInline('**жирный *курсив* текст**'), [
    { type: 'strong', children: [text('жирный '), { type: 'em', children: [text('курсив')] }, text(' текст')] },
  ])
})

test('lone or spaced asterisks are text', () => {
  assert.deepEqual(parseInline('2 * 3 * 4'), [text('2 * 3 * 4')])
  assert.deepEqual(parseInline('**не закрыто'), [text('**не закрыто')])
})

test('underscores inside words are not emphasis', () => {
  assert.deepEqual(parseInline('my_file_name'), [text('my_file_name')])
})

test('citations are kept whole, even with underscores or asterisks inside', () => {
  assert.deepEqual(parseInline('см. [lab_2_task.pdf, фрагмент 3] и [1, 2]'), [
    text('см. [lab_2_task.pdf, фрагмент 3] и [1, 2]'),
  ])
  assert.deepEqual(parseInline('**Срок [задание 2]**'), [
    { type: 'strong', children: [text('Срок [задание 2]')] },
  ])
})

test('HTML stays text', () => {
  assert.deepEqual(parseInline('<b>x</b><script>alert(1)</script>'), [text('<b>x</b><script>alert(1)</script>')])
  assert.equal(parseMarkdown('<img src=x onerror=alert(1)>')[0].type, 'paragraph')
})

test('backslash escapes', () => {
  assert.deepEqual(parseInline('\\*не курсив\\*'), [text('*не курсив*')])
})

test('code spans are not parsed for emphasis', () => {
  assert.deepEqual(parseInline('`**x**`'), [{ type: 'code', text: '**x**' }])
})

test('empty and missing text', () => {
  assert.deepEqual(parseMarkdown(''), [])
  assert.deepEqual(parseMarkdown(null), [])
  assert.deepEqual(parseInline(undefined), [])
})
