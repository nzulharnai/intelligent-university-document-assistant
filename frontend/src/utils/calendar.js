// US-21: the deadline calendar's month grid and colours, without React so the unit tests run them in plain Node.
//
// Deadlines come from the backend as LocalDateTime ("2026-12-15T23:59:00"): the app's wall-clock time, which is
// also how they are placed and compared here (see utils/dates.js).

import { isSoon } from './status.js'

export const MONTHS = ['Январь', 'Февраль', 'Март', 'Апрель', 'Май', 'Июнь', 'Июль', 'Август', 'Сентябрь', 'Октябрь',
  'Ноябрь', 'Декабрь']
export const WEEKDAYS = ['Пн', 'Вт', 'Ср', 'Чт', 'Пт', 'Сб', 'Вс']
// «Скоро» is the shared rule of utils/status.js (due within SOON_DAYS calendar days), as in «Мои задачи».
export { SOON_DAYS } from './status.js'

const pad = (number) => String(number).padStart(2, '0')

/** yyyy-mm-dd of a Date's local calendar day. */
export const isoDate = (date) => `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`

/** The day of a backend deadline, yyyy-mm-dd. */
export const dayOf = (deadline) => deadline.slice(0, 10)

/** A backend deadline as a local Date of the same wall-clock time. */
export function deadlineDate(deadline) {
  const [, y, mo, d, h = 0, mi = 0] = /^(\d{4})-(\d{2})-(\d{2})(?:T(\d{2}):(\d{2}))?/.exec(deadline) ?? []
  return new Date(+y, +mo - 1, +d, +h, +mi)
}

/**
 * The month's grid, Monday first: whole weeks from the Monday on or before the 1st to the Sunday on or after the last
 * day (4 to 6 rows). Each cell is { iso, day, inMonth }.
 */
export function monthGrid(year, month) {
  const first = new Date(year, month, 1)
  const start = new Date(year, month, 1 - ((first.getDay() + 6) % 7))
  const last = new Date(year, month + 1, 0)
  const end = new Date(year, month + 1, (7 - ((last.getDay() + 6) % 7)) - 1)
  const weeks = []
  for (let day = start; day <= end; day = new Date(day.getFullYear(), day.getMonth(), day.getDate() + 1)) {
    if ((day.getDay() + 6) % 7 === 0) weeks.push([])
    weeks.at(-1).push({ iso: isoDate(day), day: day.getDate(), inMonth: day.getMonth() === month })
  }
  return weeks
}

/** The first and last day of the grid of the month, yyyy-mm-dd: what GET /calendar is asked for. */
export function gridRange(year, month) {
  const weeks = monthGrid(year, month)
  return { from: weeks[0][0].iso, to: weeks.at(-1).at(-1).iso }
}

/** The month {@code delta} months from {year, month}. */
export function shiftMonth({ year, month }, delta) {
  const date = new Date(year, month + delta, 1)
  return { year: date.getFullYear(), month: date.getMonth() }
}

/** Events by day (yyyy-mm-dd), each day by deadline as the backend sorted them. */
export function groupByDay(events) {
  const days = new Map()
  for (const event of events) {
    const key = dayOf(event.deadline)
    if (!days.has(key)) days.set(key, [])
    days.get(key).push(event)
  }
  return days
}

/**
 * The colour of a deadline, one of the shared states (utils/status.js) or 'past': 'overdue' (red), 'soon' (yellow:
 * due within SOON_DAYS calendar days, still to do), 'submitted' (blue), 'graded' (green), 'upcoming' (grey) and
 * 'past' (grey, nothing to do any more). A student's own state decides; in the teacher's view everybody having handed
 * in is 'submitted', else the time left.
 */
export function toneOf(event, now = new Date()) {
  const due = deadlineDate(event.deadline)
  const timeLeft = () => (isSoon(due, now) ? 'soon' : 'upcoming')
  if (event.status) {
    if (event.status === 'OVERDUE') return 'overdue'
    if (event.status === 'GRADED') return 'graded'
    if (event.status === 'SUBMITTED') return 'submitted'
    if (due < now) return 'past'
    return timeLeft()
  }
  if (event.studentCount > 0 && event.submittedCount >= event.studentCount) return 'submitted'
  if (due < now) return 'past'
  return timeLeft()
}

/** The most urgent tone of a day's events, for the dot of a compact cell. */
export function dayTone(events, now = new Date()) {
  const order = ['overdue', 'soon', 'upcoming', 'submitted', 'graded', 'past']
  const tones = events.map((event) => toneOf(event, now))
  return order.find((tone) => tones.includes(tone)) ?? null
}

/** What a student's state reads as. */
export function statusLabel(event) {
  switch (event.status) {
    case 'GRADED': return 'Оценено'
    case 'SUBMITTED': return event.late ? 'Сдано с опозданием' : 'Сдано'
    case 'OVERDUE': return 'Просрочено'
    case 'NOT_SUBMITTED': return 'Не сдано'
    default: return null
  }
}

/** «сдали N из M» for the teacher's view. */
export const progressLabel = (event) => `сдали ${event.submittedCount ?? 0} из ${event.studentCount ?? 0}`

/** «CSS 305» or, without a code, the course title. */
export const courseLabel = (event) => event.courseCode?.trim() || event.courseTitle

/** HH:mm of a deadline. */
export const timeOf = (deadline) => deadline.slice(11, 16)
