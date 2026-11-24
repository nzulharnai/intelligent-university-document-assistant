import { test } from 'node:test'
import assert from 'node:assert/strict'
import { middleTruncate } from './fileNames.js'

test('short names stay as they are', () => {
  assert.equal(middleTruncate('lab.docx'), 'lab.docx')
  assert.equal(middleTruncate(null), '')
})

test('long names keep the start and the extension', () => {
  const short = middleTruncate('Силлабус INF210 Базы данных и проектирование систем.docx', 30)
  assert.ok(short.length <= 30, short)
  assert.ok(short.startsWith('Силлабус'), short)
  assert.ok(short.endsWith('.docx'), short)
  assert.ok(short.includes('…'), short)
})

test('a name without an extension is cut in the middle too', () => {
  const short = middleTruncate('a'.repeat(30) + 'END', 20)
  assert.equal(short.length, 20)
  assert.ok(short.endsWith('END'))
})

test('a very long "extension" is not treated as one', () => {
  const short = middleTruncate('report.version-with-a-long-suffix-text', 20)
  assert.ok(short.length <= 20)
})
