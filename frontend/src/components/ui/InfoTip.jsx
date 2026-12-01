import { useEffect, useId, useRef, useState } from 'react'
import { Info } from 'lucide-react'
import { focusRing } from './styles'

const ALIGN = { left: 'left-0', right: 'right-0' }

/**
 * ⓘ with a short hint instead of a paragraph on the page. The hint opens on hover, on keyboard focus and on a tap
 * (touch screens have no hover), closes on Escape, on leaving and on a tap outside. The button is named by
 * {@code label} («Подсказка: тип документа»); the hint is its description (aria-describedby), so screen readers read
 * it on focus. Keep {@code text} to one or two short sentences.
 */
export default function InfoTip({ label, text, align = 'left', className = '' }) {
  const [open, setOpen] = useState(false)
  const tipId = useId()
  const rootRef = useRef(null)

  useEffect(() => {
    if (!open) return undefined
    const onKeyDown = (event) => {
      if (event.key === 'Escape') setOpen(false)
    }
    const onPointerDown = (event) => {
      if (!rootRef.current?.contains(event.target)) setOpen(false)
    }
    document.addEventListener('keydown', onKeyDown)
    document.addEventListener('pointerdown', onPointerDown)
    return () => {
      document.removeEventListener('keydown', onKeyDown)
      document.removeEventListener('pointerdown', onPointerDown)
    }
  }, [open])

  return (
    <span
      ref={rootRef}
      className={`relative inline-flex align-middle ${className}`}
      onMouseEnter={() => setOpen(true)}
      onMouseLeave={() => setOpen(false)}
    >
      <button
        type="button"
        aria-label={label}
        aria-describedby={tipId}
        aria-expanded={open}
        onClick={() => setOpen((value) => !value)}
        onFocus={() => setOpen(true)}
        onBlur={() => setOpen(false)}
        className={`inline-flex h-5 w-5 items-center justify-center rounded-full text-fg-muted transition-colors hover:text-primary-fg ${focusRing}`}
      >
        <Info className="h-4 w-4" aria-hidden="true" />
      </button>
      <span
        id={tipId}
        role="tooltip"
        className={`absolute top-full z-50 mt-1.5 w-64 max-w-[calc(100vw-2rem)] rounded-control border border-line bg-surface px-3 py-2 text-left text-sm font-normal text-fg shadow-card ${
          ALIGN[align] ?? ALIGN.left
        } ${open ? '' : 'hidden'}`}
      >
        {text}
      </span>
    </span>
  )
}
