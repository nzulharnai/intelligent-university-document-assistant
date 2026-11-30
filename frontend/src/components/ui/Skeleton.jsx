/**
 * Loading placeholder with a sky-tinted shimmer (static with prefers-reduced-motion). Size it with className
 * (h-4 w-32...). Hidden from screen readers: the surrounding block announces the loading state.
 */
export default function Skeleton({ className = '', rounded = 'rounded-md' }) {
  return <span aria-hidden="true" className={`skeleton animate-shimmer block ${rounded} ${className}`} />
}

/** A few text-like lines of decreasing width. */
export function SkeletonLines({ lines = 3, className = '' }) {
  const widths = ['w-full', 'w-11/12', 'w-4/5', 'w-2/3', 'w-1/2']
  return (
    <div className={`space-y-2 ${className}`} aria-hidden="true">
      {Array.from({ length: lines }, (_, index) => (
        <Skeleton key={index} className={`h-3.5 ${widths[index % widths.length]}`} />
      ))}
    </div>
  )
}

/**
 * A list still loading: {@code rows} rows of an icon tile and two text lines, announced once as «Загрузка…». The
 * placeholder of the course tabs (materials, assignments, students); pad it with className.
 */
export function SkeletonList({ rows = 3, className = '' }) {
  return (
    <div role="status" className={`space-y-3 ${className}`}>
      <span className="sr-only">Загрузка…</span>
      {Array.from({ length: rows }, (_, index) => (
        <div key={index} className="flex items-center gap-3">
          <Skeleton className="h-9 w-9 shrink-0" rounded="rounded-control" />
          <SkeletonLines lines={2} className="flex-1" />
        </div>
      ))}
    </div>
  )
}
