/**
 * A course's code («INF210») as a small blue tag, the same in the course list, on the course page, on the dashboard
 * and in the calendar. Renders nothing without a code.
 */
export default function CourseCode({ code, className = '', ...props }) {
  if (!code) return null
  return (
    <span
      className={`shrink-0 rounded-chip bg-primary-soft px-1.5 py-0.5 text-caption font-bold tabular-nums text-primary-fg ${className}`}
      {...props}
    >
      {code}
    </span>
  )
}
