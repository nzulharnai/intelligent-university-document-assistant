// One look per task / deadline state everywhere: «Мои задачи», the dashboard, the calendar, the gradebook and the
// grading page. Five states, one colour each (tokens --color-status-* in index.css, classes in ui/styles.js):
//   overdue   red     nothing handed in and the deadline has passed
//   soon      yellow  nothing handed in, the deadline is today or within SOON_DAYS calendar days
//   submitted blue    handed in, no grade yet («Сдано» for the student, «Ждёт оценки» for the teacher)
//   graded    green   graded
//   upcoming  grey    nothing handed in, the deadline is further away (or there is none)
// A late hand-in keeps the colour of its state and only adds the alarm-clock mark (StatusBadge `late`).
// Plain JavaScript without React, so `node --test` covers it.

export const STATUS_KEYS = ['overdue', 'soon', 'submitted', 'graded', 'upcoming']

/** A deadline this many calendar days ahead (today = 0) or less is «скоро». */
export const SOON_DAYS = 3

const LABELS = {
  overdue: { student: 'Просрочено', teacher: 'Просрочено' },
  soon: { student: 'Скоро', teacher: 'Скоро' },
  submitted: { student: 'Сдано', teacher: 'Ждёт оценки' },
  graded: { student: 'Оценено', teacher: 'Оценено' },
  upcoming: { student: 'Впереди', teacher: 'Впереди' },
}

/** The words of a state for the student (default) or the teacher; null for an unknown key. */
export function statusLabel(key, audience = 'student') {
  const labels = LABELS[key]
  if (!labels) return null
  return labels[audience] ?? labels.student
}

/** Added to the label for screen readers and tooltips when the work was handed in after the deadline. */
export const LATE_LABEL = 'с опозданием'

const DAY_MS = 24 * 60 * 60 * 1000

const toDate = (value) => (value instanceof Date ? value : new Date(value))

/**
 * Calendar days from the day of {@code now} to the day of {@code deadline} as local wall-clock days: 0 today,
 * 1 tomorrow, negative for past days. The backend sends local date-times without a zone, which Date reads as local.
 */
export function calendarDaysUntil(deadline, now = new Date()) {
  const start = toDate(now)
  const end = toDate(deadline)
  const startDay = new Date(start.getFullYear(), start.getMonth(), start.getDate())
  const endDay = new Date(end.getFullYear(), end.getMonth(), end.getDate())
  return Math.round((endDay.getTime() - startDay.getTime()) / DAY_MS)
}

/** Not passed yet and due today or within SOON_DAYS calendar days. */
export function isSoon(deadline, now = new Date()) {
  if (!deadline) return false
  const due = toDate(deadline)
  const current = toDate(now)
  return due.getTime() >= current.getTime() && calendarDaysUntil(due, current) <= SOON_DAYS
}

/** The state of work with nothing handed in, by its deadline alone: overdue, soon or upcoming. */
export function deadlineStatus(deadline, now = new Date()) {
  if (!deadline) return 'upcoming'
  if (toDate(deadline).getTime() < toDate(now).getTime()) return 'overdue'
  return isSoon(deadline, now) ? 'soon' : 'upcoming'
}

/**
 * The state of one piece of work from what the API sends. {@code status} is a task status (PENDING, IN_PROGRESS,
 * SUBMITTED, GRADED, COMPLETED), a calendar status (NOT_SUBMITTED, SUBMITTED, GRADED, OVERDUE) or a gradebook cell
 * (NOT_SUBMITTED, SUBMITTED, GRADED, LATE). The server's OVERDUE / LATE wins; {@code excused} (assignment closed, or
 * the deadline passed before the student enrolled) is never overdue or soon: upcoming.
 */
export function statusOf({ status, deadline = null, excused = false } = {}, now = new Date()) {
  if (status === 'GRADED') return 'graded'
  if (status === 'SUBMITTED' || status === 'COMPLETED') return 'submitted'
  if (status === 'OVERDUE' || status === 'LATE') return 'overdue'
  if (excused) return 'upcoming'
  return deadlineStatus(deadline, now)
}
