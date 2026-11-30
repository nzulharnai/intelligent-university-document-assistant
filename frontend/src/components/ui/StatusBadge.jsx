import { AlarmClock, AlertTriangle, Award, CalendarClock, FileCheck2, Hourglass } from 'lucide-react'
import { badgeClass } from './styles'
import { LATE_LABEL, statusLabel } from '../../utils/status'

// Each state has its own icon, so the colour is never the only signal. The alarm clock is kept for «с опозданием».
const ICONS = {
  overdue: AlertTriangle,
  soon: Hourglass,
  submitted: FileCheck2,
  graded: Award,
  upcoming: CalendarClock,
}

/**
 * The badge of a task / deadline state (utils/status.js): overdue, soon, submitted, graded, upcoming - one colour
 * and icon per state on every page. {@code audience} picks the words («Сдано» for the student, «Ждёт оценки» for the
 * teacher); {@code label} replaces them (e.g. a score, «Через 2 дня»). {@code late} puts the alarm clock in
 * place of the icon and says «с опозданием» to screen readers and in the tooltip (unless the label already does),
 * without changing the colour.
 */
export default function StatusBadge({
  status, audience = 'student', label, late = false, size = 'sm', title, className = '', ...props
}) {
  if (!ICONS[status]) return null
  // Late: the alarm clock takes the place of the state's icon (as in TaskStateBadge); the colour stays.
  const Icon = late ? AlarmClock : ICONS[status]
  const text = label ?? statusLabel(status, audience)
  const lateMark = late && !String(text).includes(LATE_LABEL)
  return (
    <span
      className={`${badgeClass(`status-${status}`, size)} ${className}`}
      title={title ?? (lateMark ? `${text}, ${LATE_LABEL}` : undefined)}
      {...props}
    >
      <Icon aria-hidden="true" />
      {text}
      {lateMark && <span className="sr-only">, {LATE_LABEL}</span>}
    </span>
  )
}
