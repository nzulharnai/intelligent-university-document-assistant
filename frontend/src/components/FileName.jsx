import { middleTruncate } from '../utils/fileNames'

/**
 * A file name shortened in the middle with its extension kept; the full name is the tooltip and what a screen
 * reader reads.
 */
export default function FileName({ name, max = 40, className = '' }) {
  const short = middleTruncate(name, max)
  if (short === name) return <span className={className}>{name}</span>
  return (
    <span className={className} title={name}>
      <span aria-hidden="true">{short}</span>
      <span className="sr-only">{name}</span>
    </span>
  )
}
