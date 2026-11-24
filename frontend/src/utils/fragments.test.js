import { test } from 'node:test'
import assert from 'node:assert/strict'
import { fragmentLink, fragmentParams, parseQuoteRange } from './fragments.js'

const source = { documentId: 7, startOffset: 100, endOffset: 400 }

test('a link without a confirmed quote selects the fragment only', () => {
  assert.equal(fragmentLink(source), '/documents/7?tab=text&from=100&to=400')
  assert.equal(fragmentParams({ ...source, quoteVerified: false, quoteStart: 120, quoteEnd: 150 }).qfrom, undefined)
})

test('a confirmed quote adds its range', () => {
  assert.equal(fragmentLink({ ...source, quoteVerified: true, quoteStart: 120, quoteEnd: 150 }),
    '/documents/7?tab=text&from=100&to=400&qfrom=120&qto=150')
})

test('the quote range must be numbers inside the fragment', () => {
  const range = { from: 100, to: 400 }
  const params = (qfrom, qto) => new URLSearchParams({ qfrom, qto })
  assert.deepEqual(parseQuoteRange(params('120', '150'), range), { from: 120, to: 150 })
  assert.equal(parseQuoteRange(params('50', '150'), range), null)
  assert.equal(parseQuoteRange(params('120', '500'), range), null)
  assert.equal(parseQuoteRange(params('abc', '150'), range), null)
  assert.equal(parseQuoteRange(new URLSearchParams(), range), null)
  assert.equal(parseQuoteRange(params('120', '150'), null), null)
})
