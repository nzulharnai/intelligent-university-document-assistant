const TONES = {
  neutral: 'bg-page-alt text-fg-muted',
  warning: 'bg-warning-soft text-warning',
  danger: 'bg-danger-soft text-danger-fg',
}

/**
 * A whole page that only says something: «Курс не найден», «Нет доступа к документу», «Доступ запрещён», an invite
 * link that failed. An icon in a tinted circle ({@code tone}: neutral, warning, danger), an optional {@code eyebrow}
 * line («Ошибка 403»), the title as the page's h1 (or {@code as}), the explanation and at most one or two actions.
 * Distinct from EmptyState (an empty list inside a page) and ErrorState (a block that failed to load).
 */
export default function PageMessage({
  icon: Icon, tone = 'neutral', eyebrow, title, as: Heading = 'h1', description, actions, className = '',
}) {
  return (
    <div className={`mx-auto mt-16 flex max-w-md flex-col items-center text-center ${className}`}>
      {Icon && (
        <span className={`flex h-12 w-12 items-center justify-center rounded-full ${TONES[tone] ?? TONES.neutral}`}>
          <Icon className="h-6 w-6" aria-hidden="true" />
        </span>
      )}
      {eyebrow && <p className="mt-4 text-small font-semibold uppercase tracking-wide text-fg-muted">{eyebrow}</p>}
      <Heading className={`${eyebrow ? 'mt-1' : 'mt-3'} text-section text-fg`}>{title}</Heading>
      {description && <p className="mt-1.5 text-sm text-fg-muted">{description}</p>}
      {actions && <div className="mt-5 flex flex-wrap justify-center gap-2">{actions}</div>}
    </div>
  )
}
