import { test } from 'node:test'
import assert from 'node:assert/strict'
import { formatDateTimeNumeric, isoDay } from './dates.js'

test('a backend date-time is shown as dd.mm.yyyy hh:mm without shifting it', () => {
  assert.equal(formatDateTimeNumeric('2026-11-29T17:35:27.123456'), '29.11.2026 17:35')
  assert.equal(formatDateTimeNumeric('2026-01-05T08:03:00'), '05.01.2026 08:03')
  assert.equal(formatDateTimeNumeric(null), '—')
  assert.equal(formatDateTimeNumeric('not a date'), '—')
})

test('isoDay counts days back from the given day', () => {
  const day = new Date(2026, 2, 1, 12, 0)
  assert.equal(isoDay(0, day), '2026-03-01')
  assert.equal(isoDay(6, day), '2026-02-23')
})
