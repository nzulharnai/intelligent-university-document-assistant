import test from 'node:test'
import assert from 'node:assert/strict'
import {
  STATUS_KEYS, calendarDaysUntil, deadlineStatus, isSoon, statusLabel, statusOf,
} from './status.js'

const now = new Date(2026, 10, 30, 12, 0) // 30.11.2026 12:00 local

test('five states, each with a label; submitted reads differently for the teacher', () => {
  assert.deepEqual(STATUS_KEYS, ['overdue', 'soon', 'submitted', 'graded', 'upcoming'])
  for (const key of STATUS_KEYS) assert.ok(statusLabel(key))
  assert.equal(statusLabel('submitted'), 'Сдано')
  assert.equal(statusLabel('submitted', 'teacher'), 'Ждёт оценки')
  assert.equal(statusLabel('graded', 'teacher'), 'Оценено')
  assert.equal(statusLabel('nope'), null)
})

test('calendar days count local days, not 24-hour periods', () => {
  assert.equal(calendarDaysUntil('2026-11-30T23:59:00', now), 0)
  assert.equal(calendarDaysUntil('2026-12-01T00:01:00', now), 1)
  assert.equal(calendarDaysUntil('2026-12-03T23:59:00', now), 3)
  assert.equal(calendarDaysUntil('2026-11-29T23:59:00', now), -1)
})

test('soon: from now to the end of the third calendar day ahead', () => {
  assert.equal(isSoon('2026-11-30T12:00:00', now), true, 'at the deadline itself')
  assert.equal(isSoon('2026-12-03T23:59:00', now), true)
  assert.equal(isSoon('2026-12-04T00:00:00', now), false)
  assert.equal(isSoon('2026-11-30T11:59:00', now), false, 'already passed')
  assert.equal(isSoon(null, now), false)
})

test('deadline alone: overdue, soon, upcoming', () => {
  assert.equal(deadlineStatus('2026-11-28T23:59:00', now), 'overdue')
  assert.equal(deadlineStatus('2026-12-02T10:00:00', now), 'soon')
  assert.equal(deadlineStatus('2026-12-12T23:59:00', now), 'upcoming')
  assert.equal(deadlineStatus(null, now), 'upcoming')
})

test('handed-in and graded work ignores the deadline; the server decides overdue', () => {
  const past = '2026-11-20T23:59:00'
  assert.equal(statusOf({ status: 'GRADED', deadline: past }, now), 'graded')
  assert.equal(statusOf({ status: 'SUBMITTED', deadline: past }, now), 'submitted')
  assert.equal(statusOf({ status: 'COMPLETED', deadline: past }, now), 'submitted')
  assert.equal(statusOf({ status: 'OVERDUE', deadline: past }, now), 'overdue')
  assert.equal(statusOf({ status: 'LATE', deadline: past }, now), 'overdue')
  assert.equal(statusOf({ status: 'PENDING', deadline: past }, now), 'overdue')
  assert.equal(statusOf({ status: 'NOT_SUBMITTED', deadline: '2026-12-01T10:00:00' }, now), 'soon')
  assert.equal(statusOf({ status: 'IN_PROGRESS', deadline: '2026-12-20T10:00:00' }, now), 'upcoming')
})

test('excused work (closed, or due before the student enrolled) is never overdue or soon', () => {
  assert.equal(statusOf({ status: 'PENDING', deadline: '2026-11-20T23:59:00', excused: true }, now), 'upcoming')
  assert.equal(statusOf({ status: 'PENDING', deadline: '2026-12-01T10:00:00', excused: true }, now), 'upcoming')
  assert.equal(statusOf({ status: 'SUBMITTED', excused: true }, now), 'submitted')
})
