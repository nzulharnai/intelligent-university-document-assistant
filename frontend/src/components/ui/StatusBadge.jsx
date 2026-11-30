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
 * teacher); {@code label} replaces them (e.g. a score, «Через 2 дня»). {@code late} adds the alarm clock and
 * «с опозданием» for screen readers and the tooltip, without changing the colour.
 */
export default function StatusBadge({
  status, audience = 'student', label, late = false, size = 'sm', title, className = '', ...props
}) {
  const Icon = ICONS[status]
  if (!Icon) return null
  const text = label ?? statusLabel(status, audience)
  return (
    <span
      className={`${badgeClass(`status-${status}`, size)} ${className}`}
      title={title ?? (late ? `${text}, ${LATE_LABEL}` : undefined)}
      {...props}
    >
      <Icon aria-hidden="true" />
      {text}
      {late && (
        <>
          <AlarmClock aria-hidden="true" />
          <span className="sr-only">, {LATE_LABEL}</span>
        </>
      )}
    </span>
  )
}
