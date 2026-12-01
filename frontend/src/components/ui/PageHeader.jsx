import { subtitleClass } from './styles'

/**
 * Page title block: an optional icon tile, the h1 (24/32 below sm, 28/34 semibold from sm up), a subtitle (16 px, subtitleClass) and actions on the right
 * (they wrap under the title on narrow screens). {@code children} goes under the subtitle (badges, meta line).
 */
export default function PageHeader({ icon: Icon, title, subtitle, actions, children, className = '' }) {
  return (
    <div className={`flex flex-wrap items-start justify-between gap-4 ${className}`}>
      <div className="flex min-w-0 items-start gap-3">
        {Icon && (
          <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-control bg-primary-soft text-primary">
            <Icon className="h-5 w-5" aria-hidden="true" />
          </span>
        )}
        <div className="min-w-0">
          <h1 className="break-words text-title-mobile text-fg sm:text-title">{title}</h1>
          {subtitle && <p className={`mt-1 ${subtitleClass}`}>{subtitle}</p>}
          {children}
        </div>
      </div>
      {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
    </div>
  )
}
