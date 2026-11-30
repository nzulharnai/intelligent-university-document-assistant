import { useCallback, useEffect, useMemo, useState } from 'react'
import { ChevronLeft, ChevronRight, Download, FileSearch, ScrollText, ShieldAlert, ShieldCheck } from 'lucide-react'
import api, { getErrorMessage } from '../api/axios'
import { useToast } from '../context/ToastContext'
import Navbar from '../components/Navbar'
import PageContainer from '../components/ui/PageContainer'
import ErrorState from '../components/ErrorState'
import SearchSelect from '../components/SearchSelect'
import PageHeader from '../components/ui/PageHeader'
import Button from '../components/ui/Button'
import Badge from '../components/ui/Badge'
import EmptyState from '../components/ui/EmptyState'
import Skeleton from '../components/ui/Skeleton'
import { controlClass, tableHeadClass, tableRowClass } from '../components/ui/styles'
import { formatDateTimeNumeric, isoDay } from '../utils/dates'
import { pluralRu } from '../utils/plural'

const PAGE_SIZE = 25
const ACTOR_DEBOUNCE_MS = 400
const ALL_COURSES = { value: '', label: 'Все курсы' }
const PERIODS = [
  { value: 'today', label: 'Сегодня' },
  { value: 'week', label: '7 дней' },
  { value: 'custom', label: 'Свой диапазон' },
]

/** The request's filters: from / to as yyyy-mm-dd (both inclusive), empty values left out. */
function filterParams({ period, from, to, actor, action, course }) {
  const params = {}
  if (period === 'today') {
    params.from = isoDay(0)
    params.to = isoDay(0)
  } else if (period === 'week') {
    params.from = isoDay(6)
    params.to = isoDay(0)
  } else {
    if (from) params.from = from
    if (to) params.to = to
  }
  if (actor.trim().length >= 2) params.actor = actor.trim()
  if (action) params.action = action
  if (course?.value) params.courseId = course.value
  return params
}

const INITIAL_FILTERS = { period: 'week', from: isoDay(6), to: isoDay(0), actor: '', action: '', course: ALL_COURSES }

/**
 * US-19 «Журнал действий» for the dean's office (ADMIN; App.jsx guards the route, the API checks again). Who did
 * what, when, to which object and in which course, newest first; filters by period, user, action and course; a
 * check of the hash chain and a CSV download for Excel. Action names come from GET /admin/audit/actions: the one
 * dictionary is on the server (AuditActions), the table shows its actionLabel.
 */
export default function AuditPage() {
  const { notifyError } = useToast()
  const [filters, setFilters] = useState(INITIAL_FILTERS)
  const [actorInput, setActorInput] = useState('')
  const [page, setPage] = useState(0)
  const [result, setResult] = useState(null)
  const [error, setError] = useState(null)
  const [loading, setLoading] = useState(true)
  const [actions, setActions] = useState([])
  const [verify, setVerify] = useState(null)
  const [verifying, setVerifying] = useState(false)
  const [exporting, setExporting] = useState(false)
  const [attempt, setAttempt] = useState(0)

  const params = useMemo(() => filterParams(filters), [filters])
  const rangeInvalid = filters.period === 'custom' && filters.from && filters.to && filters.from > filters.to

  // The e-mail filter waits until typing pauses, so the journal is not re-read on every key.
  useEffect(() => {
    const timer = setTimeout(() => {
      setFilters((current) => (current.actor === actorInput ? current : { ...current, actor: actorInput }))
      setPage(0)
    }, ACTOR_DEBOUNCE_MS)
    return () => clearTimeout(timer)
  }, [actorInput])

  useEffect(() => {
    api.get('/admin/audit/actions')
      .then(({ data }) => setActions(data))
      .catch(() => setActions([]))
  }, [])

  useEffect(() => {
    if (rangeInvalid) return undefined
    let cancelled = false
    api.get('/admin/audit', { params: { ...params, page, size: PAGE_SIZE } })
      .then(({ data }) => {
        if (!cancelled) {
          setResult(data)
          setError(null)
        }
      })
      .catch((err) => {
        if (!cancelled) setError(err)
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [params, page, attempt, rangeInvalid])

  const change = (patch) => {
    setLoading(true)
    setPage(0)
    setFilters((current) => ({ ...current, ...patch }))
  }

  const goTo = (number) => {
    setLoading(true)
    setPage(number)
  }

  const reset = () => {
    setActorInput('')
    change(INITIAL_FILTERS)
  }

  const fetchCourses = useCallback((term) => api.get('/courses', { params: { size: 20, ...(term ? { q: term } : {}) } })
    .then(({ data }) => {
      const courses = data.content.map((item) => ({
        value: String(item.id),
        label: item.code ? `${item.code} · ${item.title}` : item.title,
      }))
      return term ? courses : [ALL_COURSES, ...courses]
    }), [])

  const runVerify = async () => {
    setVerifying(true)
    try {
      const { data } = await api.get('/admin/audit/verify', { timeout: 0 })
      setVerify(data)
    } catch (err) {
      notifyError(err)
    } finally {
      setVerifying(false)
    }
  }

  const downloadCsv = async () => {
    setExporting(true)
    try {
      const { data } = await api.get('/admin/audit/export', { params, responseType: 'blob', timeout: 0 })
      const url = URL.createObjectURL(data)
      const link = document.createElement('a')
      link.href = url
      link.download = `audit-${isoDay(0)}.csv`
      document.body.appendChild(link)
      link.click()
      link.remove()
      URL.revokeObjectURL(url)
    } catch (err) {
      notifyError(err)
    } finally {
      setExporting(false)
    }
  }

  const forbidden = error?.response?.status === 403
  const rows = result?.content ?? []

  return (
    <div className="min-h-screen bg-page">
      <Navbar />
      <PageContainer width="wide">
        <PageHeader
          icon={ScrollText}
          title="Журнал действий"
          subtitle="Кто, что и когда сделал в системе. Записи нельзя изменить или удалить."
          actions={(
            <>
              <Button variant="outline" icon={ShieldCheck} loading={verifying} onClick={runVerify} disabled={forbidden}>
                Проверить целостность
              </Button>
              <Button icon={Download} loading={exporting} onClick={downloadCsv} disabled={forbidden || rangeInvalid}>
                Скачать CSV
              </Button>
            </>
          )}
        >
          {verify && (
            <div className="mt-3" role="status">
              {verify.ok ? (
                <Badge tone="success" size="md" icon={ShieldCheck}>
                  Журнал цел, проверено {verify.checked} {pluralRu(verify.checked, 'запись', 'записи', 'записей')}
                </Badge>
              ) : (
                <Badge tone="danger" size="md" icon={ShieldAlert}>
                  Нарушение на записи #{verify.brokenAtId} (до неё проверено {verify.checked})
                </Badge>
              )}
            </div>
          )}
        </PageHeader>

        {forbidden ? (
          <ErrorState className="mt-8" title="Нет доступа" message="Журнал действий доступен только деканату." />
        ) : (
          <>
            <section aria-label="Фильтры" className="mt-8 grid gap-3 rounded-card border border-line bg-surface p-4 shadow-card md:grid-cols-2 xl:grid-cols-4">
              <fieldset className="min-w-0">
                <legend className="mb-1.5 text-small font-medium text-fg-secondary">Период</legend>
                <div className="flex flex-wrap gap-1.5" role="radiogroup" aria-label="Период">
                  {PERIODS.map((option) => (
                    <button
                      key={option.value}
                      type="button"
                      role="radio"
                      aria-checked={filters.period === option.value}
                      onClick={() => change({ period: option.value })}
                      className={`rounded-full px-3 py-1.5 text-small font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary focus-visible:ring-offset-2 focus-visible:ring-offset-surface ${
                        filters.period === option.value ? 'bg-primary text-on-primary' : 'bg-page-alt text-fg hover:bg-primary-soft'
                      }`}
                    >
                      {option.label}
                    </button>
                  ))}
                </div>
                {filters.period === 'custom' && (
                  <div className="mt-2 flex flex-wrap items-center gap-2">
                    <label className="flex items-center gap-1.5 text-small text-fg-secondary">
                      с
                      <input type="date" value={filters.from} max={filters.to || undefined}
                        onChange={(event) => change({ from: event.target.value })} className={`${controlClass} h-9 w-auto`} />
                    </label>
                    <label className="flex items-center gap-1.5 text-small text-fg-secondary">
                      по
                      <input type="date" value={filters.to} min={filters.from || undefined}
                        onChange={(event) => change({ to: event.target.value })} className={`${controlClass} h-9 w-auto`} />
                    </label>
                    {rangeInvalid && <p className="w-full text-small text-danger-fg" role="alert">Начало периода позже его конца</p>}
                  </div>
                )}
              </fieldset>

              <label className="min-w-0 text-small font-medium text-fg-secondary">
                Пользователь
                <input
                  type="search"
                  value={actorInput}
                  onChange={(event) => {
                    setActorInput(event.target.value)
                    setLoading(true)
                  }}
                  placeholder="Часть email, от 2 символов"
                  className={`${controlClass} mt-1.5`}
                />
              </label>

              <label className="min-w-0 text-small font-medium text-fg-secondary">
                Действие
                <select value={filters.action} onChange={(event) => change({ action: event.target.value })}
                  className={`${controlClass} mt-1.5`}>
                  <option value="">Все действия</option>
                  {actions.map((item) => <option key={item.code} value={item.code}>{item.label}</option>)}
                </select>
              </label>

              <div className="min-w-0">
                <span className="text-small font-medium text-fg-secondary" id="audit-course-label">Курс</span>
                <SearchSelect
                  className="mt-1.5"
                  value={filters.course}
                  onChange={(option) => change({ course: option })}
                  fetchOptions={fetchCourses}
                  placeholder="Все курсы"
                  searchPlaceholder="Название или код курса"
                  emptyText="Курсы не найдены"
                  ariaLabel="Курс"
                />
              </div>
            </section>

            <section className="mt-6 overflow-hidden rounded-card border border-line bg-surface shadow-card" aria-busy={loading || undefined}>
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-line px-5 py-3 text-small text-fg-muted">
                <span aria-live="polite">
                  {result && !loading ? `Найдено записей: ${result.totalElements}` : 'Загрузка журнала…'}
                </span>
                <Button variant="ghost" size="sm" onClick={reset}>Сбросить фильтры</Button>
              </div>

              {error && !forbidden ? (
                <div className="p-4">
                  <ErrorState compact message={getErrorMessage(error)} onRetry={() => {
                    setLoading(true)
                    setAttempt((value) => value + 1)
                  }} />
                </div>
              ) : loading && !result ? (
                <div className="space-y-3 p-5" role="status" aria-label="Загрузка журнала">
                  {Array.from({ length: 6 }, (_, index) => <Skeleton key={index} className="h-6 w-full" />)}
                </div>
              ) : rows.length === 0 ? (
                <div className="p-5">
                  <EmptyState
                    icon={FileSearch}
                    title="Записей не найдено"
                    description="За выбранный период с такими фильтрами в журнале ничего нет. Расширьте период или сбросьте фильтры."
                    action={<Button variant="outline" size="sm" onClick={reset}>Сбросить фильтры</Button>}
                  />
                </div>
              ) : (
                <>
                {/* Below 640 px: one card per entry instead of a 960 px table scrolled sideways. */}
                <ul className={`divide-y divide-line-subtle transition-opacity sm:hidden ${loading ? 'opacity-60' : ''}`}>
                  {rows.map((entry) => (
                    <li key={entry.id} className="px-4 py-3">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <span className={`inline-block rounded-full px-2 py-0.5 text-xs font-semibold ${actionTone(entry.action)}`}>
                          {entry.actionLabel}
                        </span>
                        <span className="text-small tabular-nums text-fg-muted" title={`Запись #${entry.id}`}>
                          {formatDateTimeNumeric(entry.createdAt)}
                        </span>
                      </div>
                      <p className="mt-1.5 break-all text-sm text-fg">
                        {entry.actorEmail ?? 'Система'}
                        {entry.ip && <span className="ml-1.5 text-xs tabular-nums text-fg-muted">IP {entry.ip}</span>}
                      </p>
                      <dl className="mt-1 grid grid-cols-[auto_1fr] gap-x-2 gap-y-0.5 text-small">
                        <dt className="text-fg-muted">Объект</dt>
                        <dd className="min-w-0 text-fg-secondary">{entry.target ?? '—'}</dd>
                        <dt className="text-fg-muted">Курс</dt>
                        <dd className="min-w-0 break-words text-fg-secondary">
                          {entry.courseTitle ?? (entry.courseId ? `Курс #${entry.courseId}` : '—')}
                        </dd>
                      </dl>
                      {entry.details && <p className="mt-1.5 break-words text-small text-fg-secondary">{entry.details}</p>}
                    </li>
                  ))}
                </ul>
                <div className={`hidden overflow-x-auto transition-opacity sm:block ${loading ? 'opacity-60' : ''}`}>
                  <table className="w-full min-w-[960px] text-left text-sm">
                    <thead className={tableHeadClass}>
                      <tr>
                        <th scope="col" className="px-4 py-3 font-medium">Время</th>
                        <th scope="col" className="px-4 py-3 font-medium">Пользователь</th>
                        <th scope="col" className="px-4 py-3 font-medium">Действие</th>
                        <th scope="col" className="px-4 py-3 font-medium">Объект</th>
                        <th scope="col" className="px-4 py-3 font-medium">Курс</th>
                        <th scope="col" className="px-4 py-3 font-medium">Подробности</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-line-subtle">
                      {rows.map((entry) => (
                        <tr key={entry.id} className={tableRowClass}>
                          <td className="whitespace-nowrap px-4 py-2.5 tabular-nums text-fg-muted" title={`Запись #${entry.id}`}>
                            {formatDateTimeNumeric(entry.createdAt)}
                          </td>
                          <td className="max-w-[220px] px-4 py-2.5 text-fg">
                            <span className="block truncate" title={entry.actorEmail ?? 'Система'}>{entry.actorEmail ?? 'Система'}</span>
                            {entry.ip && <span className="block text-xs tabular-nums text-fg-muted">IP {entry.ip}</span>}
                          </td>
                          <td className="px-4 py-2.5">
                            <span className={`inline-block rounded-full px-2 py-0.5 text-xs font-semibold ${actionTone(entry.action)}`}>
                              {entry.actionLabel}
                            </span>
                          </td>
                          <td className="whitespace-nowrap px-4 py-2.5 text-fg-secondary">{entry.target ?? '—'}</td>
                          <td className="max-w-[200px] px-4 py-2.5 text-fg-secondary">
                            <span className="block truncate" title={entry.courseTitle ?? undefined}>
                              {entry.courseTitle ?? (entry.courseId ? `Курс #${entry.courseId}` : '—')}
                            </span>
                          </td>
                          <td className="max-w-[360px] px-4 py-2.5 break-words text-fg-secondary">{entry.details ?? '—'}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                </>
              )}

              {result && result.totalPages > 1 && (
                <nav aria-label="Страницы журнала" className="flex items-center justify-between gap-3 border-t border-line-subtle px-5 py-3 text-small text-fg-muted">
                  <Button variant="outline" size="sm" icon={ChevronLeft} disabled={page === 0 || loading} onClick={() => goTo(page - 1)}>
                    Назад
                  </Button>
                  <span className="tabular-nums">Страница {result.page + 1} из {result.totalPages}</span>
                  <Button variant="outline" size="sm" icon={ChevronRight} disabled={result.last || loading} onClick={() => goTo(page + 1)}>
                    Дальше
                  </Button>
                </nav>
              )}
            </section>
          </>
        )}
      </PageContainer>
    </div>
  )
}

/** Refusals and failed logins stand out; everything else is neutral. */
function actionTone(action) {
  if (action === 'ACCESS_DENIED' || action === 'LOGIN_FAILED' || action === 'LOGIN_LOCKED') return 'bg-danger-soft text-danger-fg'
  if (action === 'AUDIT_EXPORTED') return 'bg-primary-soft text-primary-fg'
  return 'bg-page-alt text-fg'
}
