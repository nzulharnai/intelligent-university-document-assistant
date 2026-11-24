import { useRef } from 'react'

/**
 * Tabs of the course page (WAI-ARIA tabs with automatic activation): the arrow keys, Home and End move between
 * them; the panels are rendered by the page with {@link tabPanelProps}.
 *
 * @param tabs     [{ id, label, icon }]
 * @param active   the id of the selected tab
 * @param onSelect (id) => void
 */
export default function CourseTabs({ tabs, active, onSelect, label }) {
  const refs = useRef({})

  const move = (event, index) => {
    const last = tabs.length - 1
    const next = {
      ArrowRight: index === last ? 0 : index + 1,
      ArrowLeft: index === 0 ? last : index - 1,
      Home: 0,
      End: last,
    }[event.key]
    if (next === undefined) return
    event.preventDefault()
    const id = tabs[next].id
    onSelect(id)
    refs.current[id]?.focus()
  }

  return (
    <div className="-mx-4 overflow-x-auto px-4 sm:mx-0 sm:px-0">
      <div role="tablist" aria-label={label} className="flex min-w-max gap-1 border-b border-line">
        {tabs.map((tab, index) => {
          const selected = tab.id === active
          const Icon = tab.icon
          return (
            <button
              key={tab.id}
              ref={(element) => { refs.current[tab.id] = element }}
              type="button"
              role="tab"
              id={`course-tab-${tab.id}`}
              aria-selected={selected}
              aria-controls={`course-panel-${tab.id}`}
              tabIndex={selected ? 0 : -1}
              onClick={() => onSelect(tab.id)}
              onKeyDown={(event) => move(event, index)}
              className={`-mb-px inline-flex min-h-11 items-center gap-2 whitespace-nowrap rounded-t-control border-b-2 px-3 text-sm font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-primary sm:px-4 ${
                selected
                  ? 'border-primary text-primary-fg'
                  : 'border-transparent text-fg-muted hover:border-line-strong hover:text-fg'
              }`}
            >
              {Icon && <Icon className="h-4 w-4" aria-hidden="true" />}
              {tab.label}
            </button>
          )
        })}
      </div>
    </div>
  )
}

/** Props of the panel of tab {@code id}. */
// eslint-disable-next-line react-refresh/only-export-components
export function tabPanelProps(id, active) {
  return {
    role: 'tabpanel',
    id: `course-panel-${id}`,
    'aria-labelledby': `course-tab-${id}`,
    hidden: id !== active,
    tabIndex: 0,
    className: 'mt-6 space-y-6 focus-visible:outline-none',
  }
}
