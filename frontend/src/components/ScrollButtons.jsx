import { useCallback, useEffect, useState } from 'react'
import { useLocation } from 'react-router-dom'
import { ArrowDown, ArrowUp } from 'lucide-react'

// Floating "Наверх" / "Вниз" in the bottom right corner of every page, only when the page is longer than two screens:
// "Наверх" once the user has scrolled down, "Вниз" until the end is reached. Elements marked data-scroll-avoid (the
// AI chat's input) push the buttons up instead of being covered; prefers-reduced-motion jumps without the animation.

const MARGIN = 16 // px from the window's edges, as the toasts
const BUTTON_ZONE = 120 // px: the buttons' column, measured from the right edge

function reducedMotion() {
  return typeof window.matchMedia === 'function' && window.matchMedia('(prefers-reduced-motion: reduce)').matches
}

function measure() {
  const page = document.documentElement
  const height = Math.max(page.scrollHeight, document.body?.scrollHeight ?? 0)
  const viewport = window.innerHeight
  const y = window.scrollY
  // How far the buttons must rise so as not to cover a marked element in their column near the bottom.
  let lift = 0
  document.querySelectorAll('[data-scroll-avoid]').forEach((element) => {
    const rect = element.getBoundingClientRect()
    const inColumn = rect.right > window.innerWidth - BUTTON_ZONE && rect.left < window.innerWidth
    const nearBottom = rect.bottom > viewport - BUTTON_ZONE && rect.top < viewport
    if (rect.width > 0 && inColumn && nearBottom) lift = Math.max(lift, viewport - rect.top)
  })
  return {
    long: height > viewport * 2,
    up: y > viewport / 2,
    down: y + viewport < height - 8,
    lift: Math.min(lift, viewport / 2),
  }
}

export default function ScrollButtons() {
  const location = useLocation()
  const [state, setState] = useState({ long: false, up: false, down: false, lift: 0 })

  const update = useCallback(() => setState((current) => {
    const next = measure()
    return Object.keys(next).every((key) => next[key] === current[key]) ? current : next
  }), [])

  useEffect(() => {
    let frame = 0
    const schedule = () => {
      cancelAnimationFrame(frame)
      frame = requestAnimationFrame(update)
    }
    schedule()
    window.addEventListener('scroll', schedule, { passive: true })
    window.addEventListener('resize', schedule)
    // Pages grow as their lists load: watch the body's size too.
    const observer = typeof ResizeObserver === 'function' ? new ResizeObserver(schedule) : null
    observer?.observe(document.body)
    return () => {
      cancelAnimationFrame(frame)
      window.removeEventListener('scroll', schedule)
      window.removeEventListener('resize', schedule)
      observer?.disconnect()
    }
  }, [update, location.pathname, location.search])

  if (!state.long || (!state.up && !state.down)) return null

  const go = (top) => window.scrollTo({ top, behavior: reducedMotion() ? 'auto' : 'smooth' })
  const buttonClass = 'flex h-11 w-11 items-center justify-center rounded-full border border-line bg-surface text-fg-secondary shadow-card transition hover:border-primary/40 hover:text-primary-fg focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary focus-visible:ring-offset-2 focus-visible:ring-offset-surface motion-reduce:transition-none'

  return (
    <div
      className="fixed right-4 z-40 flex flex-col gap-2 print:hidden sm:right-6"
      style={{ bottom: MARGIN + state.lift }}
    >
      {state.up && (
        <button type="button" onClick={() => go(0)} className={buttonClass} aria-label="Наверх" title="Наверх">
          <ArrowUp className="h-5 w-5" aria-hidden="true" />
        </button>
      )}
      {state.down && (
        <button
          type="button"
          onClick={() => go(document.documentElement.scrollHeight)}
          className={buttonClass}
          aria-label="Вниз"
          title="Вниз"
        >
          <ArrowDown className="h-5 w-5" aria-hidden="true" />
        </button>
      )}
    </div>
  )
}
