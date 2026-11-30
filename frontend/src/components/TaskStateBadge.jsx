import { AlarmClock, Award, CalendarX2, CheckCircle2, Circle, CircleDot, FileCheck2, Lock } from 'lucide-react'
import { TASK_STATUS_LABELS } from '../constants/documents'
import { LATE_LABEL } from '../utils/status'
import Badge from './ui/Badge'

// Colour per task status from the shared states (utils/status.js): not handed in yet is grey (the student's own
// «Не начато» / «В работе» differ by icon), handed in is blue, graded is green.
const STATUS_STYLES = {
  PENDING: { tone: 'status-upcoming', icon: Circle },
  IN_PROGRESS: { tone: 'status-upcoming', icon: CircleDot },
  SUBMITTED: { tone: 'status-submitted', icon: FileCheck2 },
  GRADED: { tone: 'status-graded', icon: Award },
  COMPLETED: { tone: 'status-graded', icon: CheckCircle2 },
}

// The teacher reads the same states by what they mean for them.
const TEACHER_LABELS = {
  PENDING: 'Не сдано',
  IN_PROGRESS: 'Не сдано',
  SUBMITTED: 'Ждёт оценки',
}

// Nothing handed in, but not overdue either (utils/tasks deadlineExcuse): neutral chips, each with its own icon.
const EXCUSE_STYLES = {
  CLOSED: { tone: 'status-upcoming', icon: Lock, label: 'Задание закрыто' },
  BEFORE_ENROLLMENT: { tone: 'status-upcoming', icon: CalendarX2, label: 'Срок истёк до записи на курс' },
}

/**
 * Look of a task's state: { tone, icon, label, late }, or null for a status that is not a task status (e.g. an
 * assignment's ACTIVE/CLOSED). Work handed in after the deadline keeps its colour and gets the alarm clock
 * ({@code late: true}); the student reads a late hand-in waiting for a grade as «Сдано с опозданием». {@code excuse}
 * ('CLOSED' / 'BEFORE_ENROLLMENT' from deadlineExcuse) gives «Задание закрыто» / «Срок истёк до записи на курс».
 * {@code audience} 'teacher' says «Не сдано» / «Ждёт оценки» instead of the student's own words.
 */
// eslint-disable-next-line react-refresh/only-export-components
export function taskState(status, late = false, excuse = null, audience = 'student') {
  if (STATUS_STYLES[status] && EXCUSE_STYLES[excuse]) return { ...EXCUSE_STYLES[excuse], late: false }
  const style = STATUS_STYLES[status]
  if (!style) return null
  const handedInLate = late && (status === 'SUBMITTED' || status === 'GRADED')
  let label = (audience === 'teacher' && TEACHER_LABELS[status]) || TASK_STATUS_LABELS[status]
  if (handedInLate && status === 'SUBMITTED' && audience !== 'teacher') label = 'Сдано с опозданием'
  return { ...style, label, late: handedInLate }
}

/**
 * The task's state chip (icon + colour + words, see taskState). A late hand-in shows the alarm clock and says
 * «с опозданием» to screen readers; {@code title} is an optional tooltip.
 */
export default function TaskStateBadge({ status, late = false, excuse = null, audience = 'student', size, title, className = '' }) {
  const state = taskState(status, late, excuse, audience)
  if (!state) return null
  const lateMark = state.late && !state.label.includes(LATE_LABEL)
  return (
    <Badge
      tone={state.tone}
      icon={state.late ? AlarmClock : state.icon}
      size={size}
      title={title ?? (lateMark ? `${state.label}, ${LATE_LABEL}` : undefined)}
      className={className}
    >
      {state.label}
      {lateMark && <span className="sr-only">, {LATE_LABEL}</span>}
    </Badge>
  )
}
