import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { CalendarDays, ChevronLeft, ChevronRight, Download, Link2, Loader2 } from 'lucide-react'
import api, { describeError } from '../api/axios'
import { useToast } from '../context/ToastContext'
import CalendarSubscribeDialog from '../components/CalendarSubscribeDialog'
import ErrorState from '../components/ErrorState'
import Navbar from '../components/Navbar'
import PageContainer from '../components/ui/PageContainer'
import Button from '../components/ui/Button'
import Card from '../components/ui/Card'
import EmptyState from '../components/ui/EmptyState'
import PageHeader from '../components/ui/PageHeader'
import StatusBadge from '../components/ui/StatusBadge'
import { STATUS_DOT } from '../components/ui/styles'
import { fileNameFromDisposition } from '../utils/gradebook'
import {
  MONTHS, SOON_DAYS, WEEKDAYS, courseLabel, dayTone, gridRange, groupByDay, isoDate, monthGrid, progressLabel,
  shiftMonth, statusLabel, timeOf, toneOf,
} from '../utils/calendar'

// Grid chips and dots in the shared status colours (utils/status.js); «past» is grey like «впереди», on the page tint.
const CHIP = {
  overdue: 'bg-status-overdue-soft text-status-overdue-fg border-status-overdue/30',
  soon: 'bg-status-soon-soft text-status-soon-fg border-status-soon/30',
  submitted: 'bg-status-submitted-soft text-status-submitted-fg border-status-submitted/30',
  graded: 'bg-status-graded-soft text-status-graded-fg border-status-graded/30',
  upcoming: 'bg-status-upcoming-soft text-status-upcoming-fg border-line',
  past: 'bg-page-alt text-fg-muted border-line',
}
const DOT = { ...STATUS_DOT, past: STATUS_DOT.upcoming }
// The student sees their own states; the teacher only time left and «все сдали».
const LEGEND = {
  student: [
    ['overdue', 'Просрочено'], ['soon', `Скоро (до ${SOON_DAYS} дней)`], ['submitted', 'Сдано'], ['graded', 'Оценено'],
    ['upcoming', 'Впереди'],
  ],
  teacher: [['soon', `Скоро (до ${SOON_DAYS} дней)`], ['submitted', 'Все сдали'], ['upcoming', 'Впереди']],
}
const CHIPS_PER_DAY = 2

const todayMonth = () => {
  const now = new Date()
  return { year: now.getFullYear(), month: now.getMonth() }
}

/** «понедельник, 1 декабря» of a yyyy-mm-dd day. */
const dayTitle = (iso) => {
  const [y, m, d] = iso.split('-').map(Number)
  return new Intl.DateTimeFormat('ru-RU', { weekday: 'long', day: 'numeric', month: 'long' })
    .format(new Date(y, m - 1, d))
}

/**
 * US-21 «Календарь»: the month's deadlines. A student sees their own tasks coloured by the shared states (просрочено
 * red, скоро yellow, сдано blue, оценено green, впереди grey), a teacher the assignments of their courses with «сдали N из M». A click on a day lists its
 * deadlines with links; below 640 px the grid gives way to a list by date. «Скачать .ics» and «Подписка» put the
 * same deadlines into Google Calendar or any other calendar app.
 */
export default function CalendarPage() {
  const { notifyError } = useToast()
  const [shown, setShown] = useState(todayMonth)
  // The answer to one request ({ key, data } or { key, error }); it counts only while its key is the current one.
  const [result, setResult] = useState(null)
  const [attempt, setAttempt] = useState(0)
  const [selected, setSelected] = useState(() => isoDate(new Date()))
  const [subscribing, setSubscribing] = useState(false)
  const [downloading, setDownloading] = useState(false)

  const { from, to } = gridRange(shown.year, shown.month)
  const key = `${from}|${to}|${attempt}`

  useEffect(() => {
    let cancelled = false
    api.get('/calendar', { params: { from, to } })
      .then(({ data: response }) => !cancelled && setResult({ key, data: response }))
      .catch((err) => !cancelled && setResult({ key, error: describeError(err).message }))
    return () => {
      cancelled = true
    }
  }, [from, to, key])

  const current = result?.key === key ? result : null
  const error = current?.error ?? null
  const data = current?.data ?? (result?.data || null)
  const loading = !current
  const events = useMemo(() => (loading ? [] : data?.events ?? []), [data, loading])
  const byDay = useMemo(() => groupByDay(events), [events])
  const weeks = monthGrid(shown.year, shown.month)
  const today = isoDate(new Date())
  const teacher = data?.view === 'TEACHER'
  const monthPrefix = `${shown.year}-${String(shown.month + 1).padStart(2, '0')}`
  const monthDays = [...byDay.keys()].filter((day) => day.startsWith(monthPrefix))

  const go = (delta) => setShown((current) => shiftMonth(current, delta))
  const goToday = () => {
    setShown(todayMonth())
    setSelected(today)
  }

  const download = async () => {
    setDownloading(true)
    try {
      const response = await api.get('/calendar.ics', { responseType: 'blob', timeout: 0 })
      const url = URL.createObjectURL(response.data)
      const link = document.createElement('a')
      link.href = url
      link.download = fileNameFromDisposition(response.headers['content-disposition'], 'unidocs-deadlines.ics')
      document.body.appendChild(link)
      link.click()
      link.remove()
      URL.revokeObjectURL(url)
    } catch (err) {
      notifyError(err)
    } finally {
      setDownloading(false)
    }
  }

  const selectedEvents = byDay.get(selected) ?? []

  return (
    <div className="min-h-screen bg-page">
      <Navbar />
      <PageContainer>
        <PageHeader
          icon={CalendarDays}
          title="Календарь"
          subtitle={teacher ? 'Сроки сдачи заданий ваших курсов и сколько студентов уже сдали' : 'Сроки сдачи заданий ваших курсов'}
          actions={(
            <>
              <Button variant="secondary" icon={Download} loading={downloading} onClick={download}>Скачать .ics</Button>
              <Button variant="secondary" icon={Link2} onClick={() => setSubscribing(true)}>Подписка</Button>
            </>
          )}
        />

        <Card className="mt-6" padded={false}>
          <div className="flex flex-wrap items-center justify-between gap-3 border-b border-line-subtle px-4 py-3 sm:px-6">
            <div className="flex items-center gap-1">
              <Button variant="ghost" size="sm" iconOnly icon={ChevronLeft} onClick={() => go(-1)} aria-label="Предыдущий месяц" />
              <h2 className="min-w-40 text-center text-base font-semibold text-fg" aria-live="polite">
                {MONTHS[shown.month]} {shown.year}
              </h2>
              <Button variant="ghost" size="sm" iconOnly icon={ChevronRight} onClick={() => go(1)} aria-label="Следующий месяц" />
              <Button variant="outline" size="sm" onClick={goToday} className="ml-2">Сегодня</Button>
              {loading && <Loader2 className="ml-2 h-4 w-4 animate-spin text-primary" aria-label="Загрузка" />}
            </div>
            <ul className="flex flex-wrap gap-x-4 gap-y-1 text-small text-fg-secondary" aria-label="Обозначения">
              {LEGEND[teacher ? 'teacher' : 'student'].map(([tone, label]) => (
                <li key={tone} className="flex items-center gap-1.5">
                  <span className={`h-2.5 w-2.5 rounded-full ${DOT[tone]}`} aria-hidden="true" /> {label}
                </li>
              ))}
            </ul>
          </div>

          {error ? (
            <div className="p-6"><ErrorState title="Не удалось загрузить календарь" message={error} onRetry={() => setAttempt((n) => n + 1)} /></div>
          ) : (
            <>
              {/* 640 px and up: the month grid. */}
              <div className="hidden sm:block" role="grid" aria-label={`${MONTHS[shown.month]} ${shown.year}`}>
                <div role="row" className="grid grid-cols-7 border-b border-line-subtle bg-page-alt text-center text-xs font-semibold uppercase tracking-wide text-fg-muted">
                  {WEEKDAYS.map((name) => <div key={name} role="columnheader" className="py-2">{name}</div>)}
                </div>
                {weeks.map((week) => (
                  <div key={week[0].iso} role="row" className="grid grid-cols-7 border-b border-line-subtle last:border-b-0">
                    {week.map((cell) => {
                      const dayEvents = byDay.get(cell.iso) ?? []
                      const isSelected = cell.iso === selected
                      return (
                        <button
                          key={cell.iso}
                          type="button"
                          role="gridcell"
                          aria-selected={isSelected}
                          aria-label={`${dayTitle(cell.iso)}${dayEvents.length ? `, сроков сдачи: ${dayEvents.length}` : ''}`}
                          onClick={() => setSelected(cell.iso)}
                          className={`flex min-h-24 flex-col gap-1 border-r border-line-subtle p-1.5 text-left align-top transition-colors last:border-r-0 hover:bg-page focus-visible:relative focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-primary ${
                            cell.inMonth ? '' : 'bg-page-alt/60 text-fg-muted'
                          } ${isSelected ? '!bg-primary-soft/60' : ''}`}
                        >
                          <span className={`flex h-6 w-6 items-center justify-center rounded-full text-xs font-semibold ${
                            cell.iso === today ? 'bg-primary text-on-primary' : cell.inMonth ? 'text-fg' : 'text-fg-muted'
                          }`}>
                            {cell.day}
                          </span>
                          {dayEvents.slice(0, CHIPS_PER_DAY).map((event) => (
                            <span
                              key={event.assignmentId}
                              title={`${courseLabel(event)}: ${event.title}`}
                              className={`truncate rounded-chip border px-1.5 py-0.5 text-micro font-medium ${CHIP[toneOf(event)]}`}
                            >
                              {timeOf(event.deadline)} {event.title}
                            </span>
                          ))}
                          {dayEvents.length > CHIPS_PER_DAY && (
                            <span className="flex items-center gap-1 px-1 text-micro font-medium text-fg-secondary">
                              <span className={`h-1.5 w-1.5 rounded-full ${DOT[dayTone(dayEvents.slice(CHIPS_PER_DAY))]}`} aria-hidden="true" />
                              ещё {dayEvents.length - CHIPS_PER_DAY}
                            </span>
                          )}
                        </button>
                      )
                    })}
                  </div>
                ))}
              </div>

              {/* Below 640 px: the month's deadlines as a list by date. */}
              <div className="sm:hidden">
                {!loading && monthDays.length === 0 ? (
                  <div className="p-4"><EmptyState compact icon={CalendarDays} title="В этом месяце сроков сдачи нет" /></div>
                ) : (
                  <ul className="divide-y divide-line-subtle">
                    {monthDays.map((day) => (
                      <li key={day} className="px-4 py-3">
                        <p className={`text-sm font-semibold first-letter:uppercase ${day === today ? 'text-primary-fg' : 'text-fg'}`}>
                          {dayTitle(day)}{day === today && ' · сегодня'}
                        </p>
                        <EventList events={byDay.get(day)} teacher={teacher} />
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            </>
          )}
        </Card>

        {/* The selected day (grid only; the list already shows every day). */}
        {!error && (
          <Card
            className="mt-4 hidden sm:block"
            title={<span className="first-letter:uppercase">{dayTitle(selected)}</span>}
            icon={CalendarDays}
            aria-live="polite"
          >
            {loading ? (
              <p className="flex items-center gap-2 text-sm text-fg-muted"><Loader2 className="h-4 w-4 animate-spin" /> Загрузка…</p>
            ) : selectedEvents.length === 0 ? (
              <p className="text-sm text-fg-muted">
                {monthDays.length === 0 ? 'В этом месяце сроков сдачи нет.' : 'В этот день сроков сдачи нет.'}
              </p>
            ) : (
              <EventList events={selectedEvents} teacher={teacher} />
            )}
          </Card>
        )}
      </PageContainer>
      {subscribing && <CalendarSubscribeDialog onClose={() => setSubscribing(false)} />}
    </div>
  )
}

/** A day's deadlines: time, course, title (a link to the assignment) and the state or «сдали N из M». */
function EventList({ events, teacher }) {
  return (
    <ul className="mt-2 space-y-2">
      {events.map((event) => {
        const tone = toneOf(event)
        return (
          <li key={event.assignmentId}>
            <Link
              to={event.link}
              className="flex items-start gap-3 rounded-control border border-line-subtle px-3 py-2 transition-colors hover:bg-page-alt focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
            >
              <span className={`mt-1.5 h-2.5 w-2.5 shrink-0 rounded-full ${DOT[tone]}`} aria-hidden="true" />
              <span className="min-w-0 flex-1">
                <span className="block truncate text-sm font-medium text-fg">{event.title}</span>
                <span className="block text-small text-fg-muted">
                  {timeOf(event.deadline)} · {courseLabel(event)}
                  {event.assignmentStatus === 'CLOSED' && ' · задание закрыто'}
                </span>
              </span>
              <StatusBadge
                status={tone === 'past' ? 'upcoming' : tone}
                size="md"
                late={!teacher && event.late}
                label={teacher ? progressLabel(event) : tone === 'soon' ? 'Скоро' : statusLabel(event)}
              />
            </Link>
          </li>
        )
      })}
    </ul>
  )
}
