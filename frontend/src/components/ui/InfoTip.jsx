import { useEffect, useId, useRef, useState } from 'react'
import { Info } from 'lucide-react'
import { focusRing } from './styles'

const TIP_WIDTH = 256 // px, w-64
const SCREEN_MARGIN = 16 // px kept free at both screen edges

/**
 * ⓘ with a short hint instead of a paragraph on the page. The hint opens on hover, on keyboard focus and on a tap
 * (touch screens have no hover), closes on Escape, on leaving and on a tap outside. The button is named by
 * {@code label} («Подсказка: тип документа»); the hint is its description (aria-describedby), so screen readers read
 * it on focus. Keep {@code text} to one or two short sentences. The hint starts at the icon ({@code align} left) or
 * ends at it (right) and is moved, when it opens, so that it stays on the screen (a 375 px phone included). Position
 * the ⓘ itself with a wrapper, not with {@code className}: its root is the hint's positioning box.
 */
export default function InfoTip({ label, text, align = 'left', className = '' }) {
  const [open, setOpen] = useState(false)
  const [tipStyle, setTipStyle] = useState(null)
  const tipId = useId()
  const rootRef = useRef(null)

  // Where the hint goes, relative to the ⓘ, so that it fits between the screen margins.
  const place = () => {
    const box = rootRef.current?.getBoundingClientRect()
    if (!box) return
    const width = Math.min(TIP_WIDTH, window.innerWidth - 2 * SCREEN_MARGIN)
    const wanted = align === 'right' ? box.right - width : box.left
    const left = Math.min(Math.max(wanted, SCREEN_MARGIN), window.innerWidth - SCREEN_MARGIN - width)
    setTipStyle({ width, left: left - box.left })
  }
  const show = () => {
    place()
    setOpen(true)
  }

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
      onMouseEnter={show}
      onMouseLeave={() => setOpen(false)}
    >
      <button
        type="button"
        aria-label={label}
        aria-describedby={tipId}
        aria-expanded={open}
        onClick={() => (open ? setOpen(false) : show())}
        onFocus={show}
        onBlur={() => setOpen(false)}
        className={`inline-flex h-5 w-5 items-center justify-center rounded-full text-fg-muted transition-colors hover:text-primary-fg ${focusRing}`}
      >
        <Info className="h-4 w-4" aria-hidden="true" />
      </button>
      <span
        id={tipId}
        role="tooltip"
        style={tipStyle ?? { width: TIP_WIDTH, ...(align === 'right' ? { right: 0 } : { left: 0 }) }}
        className={`absolute top-full z-50 mt-1.5 rounded-control border border-line bg-surface px-3 py-2 text-left text-sm font-normal text-fg shadow-card ${
          open ? '' : 'hidden'
        }`}
      >
        {text}
      </span>
    </span>
  )
}
