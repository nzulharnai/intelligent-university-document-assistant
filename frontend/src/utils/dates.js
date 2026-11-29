// The one place that formats dates for the UI (ru-RU).
//
// The backend sends LocalDateTime without an offset ("2026-10-12T18:00:00"): that is already the wall-clock time of the
// app's time zone (the server's), so it is shown as is, never shifted by the viewer's browser zone. A value that does
// carry a zone (an ISO string with "Z"/"+05:00", a Date, a timestamp) is converted to VITE_APP_TIME_ZONE, or to the
// browser's zone when that is not set.

// import.meta.env exists under Vite only; the unit tests run these helpers in plain Node.
const APP_TIME_ZONE = import.meta.env?.VITE_APP_TIME_ZONE || undefined

const LOCAL_DATE_TIME = /^(\d{4})-(\d{2})-(\d{2})(?:[T ](\d{2}):(\d{2})(?::(\d{2})(?:\.\d+)?)?)?$/

const options = {
  dateTime: { dateStyle: 'medium', timeStyle: 'short' },
  date: { dateStyle: 'medium' },
}
const formatters = new Map()

function formatter(kind, timeZone) {
  const key = `${kind}|${timeZone ?? ''}`
  if (!formatters.has(key)) formatters.set(key, new Intl.DateTimeFormat('ru-RU', { ...options[kind], timeZone }))
  return formatters.get(key)
}

function format(value, kind) {
  if (value === null || value === undefined || value === '') return '—'
  const local = typeof value === 'string' ? LOCAL_DATE_TIME.exec(value) : null
  if (local) {
    // Wall-clock fields formatted in UTC come out unchanged, whatever zone the browser is in.
    const [, y, mo, d, h = 0, mi = 0, s = 0] = local
    return formatter(kind, 'UTC').format(new Date(Date.UTC(+y, +mo - 1, +d, +h, +mi, +s)))
  }
  const date = value instanceof Date ? value : new Date(value)
  return Number.isNaN(date.getTime()) ? '—' : formatter(kind, APP_TIME_ZONE).format(date)
}

/** "12 окт. 2026 г., 18:00"; "—" for an empty value. */
export const formatDateTime = (value) => format(value, 'dateTime')

/** "12 окт. 2026 г."; "—" for an empty value. */
export const formatDate = (value) => format(value, 'date')

const pad = (number) => String(number).padStart(2, '0')

/**
 * "29.11.2026 17:35" (the journal of actions, US-19); "—" for an empty value. A backend LocalDateTime is taken as the
 * app's wall-clock time like everywhere here, so the browser's zone never shifts it.
 */
export function formatDateTimeNumeric(value) {
  if (value === null || value === undefined || value === '') return '—'
  const local = typeof value === 'string' ? LOCAL_DATE_TIME.exec(value) : null
  if (local) {
    const [, y, mo, d, h = '00', mi = '00'] = local
    return `${d}.${mo}.${y} ${h}:${mi}`
  }
  const date = value instanceof Date ? value : new Date(value)
  if (Number.isNaN(date.getTime())) return '—'
  return `${pad(date.getDate())}.${pad(date.getMonth() + 1)}.${date.getFullYear()} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

/** A calendar day as yyyy-mm-dd in the browser's zone, for date inputs and day filters; {@code daysBack} before today. */
export function isoDay(daysBack = 0, from = new Date()) {
  const day = new Date(from.getFullYear(), from.getMonth(), from.getDate() - daysBack)
  return `${day.getFullYear()}-${pad(day.getMonth() + 1)}-${pad(day.getDate())}`
}
