const WIDTHS = {
  // Reading pages: notifications.
  narrow: 'max-w-3xl',
  // One column of cards: «Мои задачи».
  medium: 'max-w-4xl',
  // Most pages; the same width as the navbar, so the content lines up with the logo.
  default: 'max-w-6xl',
  // Wide tables only: «Журнал действий», «Силлабусы».
  wide: 'max-w-7xl',
}

const SPACING = {
  // Lists and overviews (dashboard, courses, calendar...).
  default: 'py-8 sm:py-10',
  // Pages under a back link: a course, a document, grading, notifications.
  compact: 'py-6 sm:py-8',
}

/**
 * The page's <main>: centred, the side padding of the navbar (px-4, sm:px-6), one of four widths and two vertical
 * paddings. Other props (id, aria-*, ...) go to the <main>.
 */
export default function PageContainer({ width = 'default', spacing = 'default', className = '', children, ...props }) {
  return (
    <main className={`mx-auto px-4 sm:px-6 ${WIDTHS[width] ?? WIDTHS.default} ${SPACING[spacing] ?? SPACING.default} ${className}`} {...props}>
      {children}
    </main>
  )
}
