import { test } from 'node:test'
import assert from 'node:assert/strict'
import { dayTone, gridRange, groupByDay, monthGrid, progressLabel, shiftMonth, statusLabel, toneOf } from './calendar.js'

test('the month grid starts on Monday and covers whole weeks', () => {
  const weeks = monthGrid(2026, 11) // December 2026: Tuesday 1st .. Thursday 31st.
  assert.equal(weeks[0][0].iso, '2026-11-30')
  assert.equal(weeks[0][0].inMonth, false)
  assert.equal(weeks[0][1].iso, '2026-12-01')
  assert.equal(weeks.at(-1).at(-1).iso, '2027-01-03')
  assert.ok(weeks.every((week) => week.length === 7))
  assert.equal(weeks.flat().filter((cell) => cell.inMonth).length, 31)
  assert.deepEqual(gridRange(2026, 11), { from: '2026-11-30', to: '2027-01-03' })
  // February 2027 starts on a Monday and ends on a Sunday: exactly 4 weeks.
  assert.equal(monthGrid(2027, 1).length, 4)
})

test('months shift across years', () => {
  assert.deepEqual(shiftMonth({ year: 2026, month: 11 }, 1), { year: 2027, month: 0 })
  assert.deepEqual(shiftMonth({ year: 2026, month: 0 }, -1), { year: 2025, month: 11 })
})

test('tones: the shared states — overdue, soon (3 calendar days), submitted, graded, upcoming; past', () => {
  const now = new Date(2026, 10, 30, 12, 0)
  assert.equal(toneOf({ deadline: '2026-11-28T23:59:00', status: 'OVERDUE' }, now), 'overdue')
  assert.equal(toneOf({ deadline: '2026-12-01T10:00:00', status: 'SUBMITTED' }, now), 'submitted')
  assert.equal(toneOf({ deadline: '2026-11-20T10:00:00', status: 'GRADED' }, now), 'graded')
  assert.equal(toneOf({ deadline: '2026-12-03T12:00:00', status: 'NOT_SUBMITTED' }, now), 'soon')
  // Calendar days, as in «Мои задачи»: the whole third day ahead is «скоро» (it used to be 72 hours).
  assert.equal(toneOf({ deadline: '2026-12-03T23:59:00', status: 'NOT_SUBMITTED' }, now), 'soon')
  assert.equal(toneOf({ deadline: '2026-12-04T00:00:00', status: 'NOT_SUBMITTED' }, now), 'upcoming')
  assert.equal(toneOf({ deadline: '2026-11-01T10:00:00', status: 'NOT_SUBMITTED' }, now), 'past')
  // The teacher's view: everybody handed in is «submitted».
  assert.equal(toneOf({ deadline: '2026-12-01T10:00:00', submittedCount: 2, studentCount: 2 }, now), 'submitted')
  assert.equal(toneOf({ deadline: '2026-12-01T10:00:00', submittedCount: 1, studentCount: 2 }, now), 'soon')
  assert.equal(toneOf({ deadline: '2026-11-01T10:00:00', submittedCount: 1, studentCount: 2 }, now), 'past')
  assert.equal(dayTone([
    { deadline: '2026-12-01T10:00:00', status: 'SUBMITTED' },
    { deadline: '2026-12-01T18:00:00', status: 'NOT_SUBMITTED' },
  ], now), 'soon')
  assert.equal(dayTone([
    { deadline: '2026-12-01T10:00:00', status: 'GRADED' },
    { deadline: '2026-12-01T18:00:00', status: 'SUBMITTED' },
  ], now), 'submitted')
})

test('labels and grouping', () => {
  assert.equal(statusLabel({ status: 'SUBMITTED', late: true }), 'Сдано с опозданием')
  assert.equal(statusLabel({ status: 'OVERDUE' }), 'Просрочено')
  assert.equal(progressLabel({ submittedCount: 3, studentCount: 25 }), 'сдали 3 из 25')
  const days = groupByDay([{ deadline: '2026-12-01T10:00:00' }, { deadline: '2026-12-01T18:00:00' },
    { deadline: '2026-12-02T09:00:00' }])
  assert.deepEqual([...days.keys()], ['2026-12-01', '2026-12-02'])
  assert.equal(days.get('2026-12-01').length, 2)
})
