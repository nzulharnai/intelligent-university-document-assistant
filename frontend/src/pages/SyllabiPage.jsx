import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ClipboardCheck, FileSearch } from 'lucide-react'
import api, { getErrorMessage } from '../api/axios'
import Navbar from '../components/Navbar'
import PageContainer from '../components/ui/PageContainer'
import ErrorState from '../components/ErrorState'
import SearchSelect from '../components/SearchSelect'
import PageHeader from '../components/ui/PageHeader'
import Badge from '../components/ui/Badge'
import Button from '../components/ui/Button'
import EmptyState from '../components/ui/EmptyState'
import Skeleton from '../components/ui/Skeleton'
import { linkClass, tableHeadClass, tableRowClass } from '../components/ui/styles'
import { SYLLABI_PATH, SYLLABUS_STATUS } from '../constants/syllabus'
import { formatDateTimeNumeric } from '../utils/dates'

const ALL_COURSES = { value: '', label: 'Все курсы' }

/**
 * US-17 «Силлабусы» for the dean's office (ADMIN; App.jsx guards the route, the API checks again): every syllabus with
 * its latest completeness check: course, teacher, document, status, which sections are missing, when it was checked.
 * «Только неполные» hides the complete ones (a check that failed or never ran stays: it is not known to be complete);
 * a click on a row opens the document.
 */
export default function SyllabiPage() {
  const navigate = useNavigate()
  const [onlyIncomplete, setOnlyIncomplete] = useState(true)
  const [course, setCourse] = useState(ALL_COURSES)
  const [rows, setRows] = useState(null)
  const [error, setError] = useState(null)
  const [loading, setLoading] = useState(true)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let cancelled = false
    const params = { onlyIncomplete, ...(course.value ? { courseId: course.value } : {}) }
    api.get('/admin/syllabi', { params })
      .then(({ data }) => {
        if (!cancelled) {
          setRows(data)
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
  }, [onlyIncomplete, course, attempt])

  const fetchCourses = useCallback((term) => api.get('/courses', { params: { size: 20, ...(term ? { q: term } : {}) } })
    .then(({ data }) => {
      const courses = data.content.map((item) => ({
        value: String(item.id),
        label: item.code ? `${item.code} · ${item.title}` : item.title,
      }))
      return term ? courses : [ALL_COURSES, ...courses]
    }), [])

  const change = (apply) => {
    setLoading(true)
    apply()
  }
  const reset = () => change(() => {
    setOnlyIncomplete(false)
    setCourse(ALL_COURSES)
  })
  const open = (row) => navigate(`/documents/${row.documentId}`, { state: { from: SYLLABI_PATH } })

  const forbidden = error?.response?.status === 403
  return (
    <div className="min-h-screen bg-page">
      <Navbar />
      <PageContainer width="wide">
        <PageHeader
          icon={ClipboardCheck}
          title="Силлабусы"
          subtitle="Полнота силлабусов по курсам: контакты преподавателя, политика оценивания, календарный план по неделям, список литературы."
        />

        {forbidden ? (
          <ErrorState className="mt-8" title="Нет доступа" message="Сводка силлабусов доступна только деканату." />
        ) : (
          <>
            <section aria-label="Фильтры" className="mt-8 flex flex-wrap items-end gap-4 rounded-card border border-line bg-surface p-4 shadow-card">
              <button
                type="button"
                role="switch"
                aria-checked={onlyIncomplete}
                onClick={() => change(() => setOnlyIncomplete((value) => !value))}
                className="inline-flex h-10 items-center gap-2 rounded-control text-sm font-medium text-fg focus:outline-none focus-visible:ring-2 focus-visible:ring-primary focus-visible:ring-offset-2 focus-visible:ring-offset-surface"
              >
                <span aria-hidden="true" className={`relative inline-flex h-5 w-9 shrink-0 items-center rounded-full transition ${onlyIncomplete ? 'bg-primary' : 'bg-line'}`}>
                  <span className={`inline-block h-4 w-4 rounded-full bg-surface shadow transition ${onlyIncomplete ? 'translate-x-4' : 'translate-x-0.5'}`} />
                </span>
                Только неполные
              </button>
              <div className="w-full min-w-0 sm:w-80">
                <span className="text-small font-medium text-fg-secondary">Курс</span>
                <SearchSelect
                  className="mt-1.5"
                  value={course}
                  onChange={(option) => change(() => setCourse(option))}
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
                <span aria-live="polite">{rows && !loading ? `Силлабусов: ${rows.length}` : 'Загрузка…'}</span>
                <Button variant="ghost" size="sm" onClick={reset}>Сбросить фильтры</Button>
              </div>

              {error ? (
                <div className="p-4">
                  <ErrorState compact message={getErrorMessage(error)} onRetry={() => change(() => setAttempt((value) => value + 1))} />
                </div>
              ) : loading && !rows ? (
                <div className="space-y-3 p-5" role="status" aria-label="Загрузка силлабусов">
                  {Array.from({ length: 5 }, (_, index) => <Skeleton key={index} className="h-6 w-full" />)}
                </div>
              ) : rows.length === 0 ? (
                <div className="p-5">
                  <EmptyState
                    icon={FileSearch}
                    title={onlyIncomplete ? 'Неполных силлабусов нет' : 'Силлабусов нет'}
                    description={onlyIncomplete
                      ? 'Все проверенные силлабусы содержат обязательные разделы. Выключите «Только неполные», чтобы увидеть все.'
                      : 'В выбранных курсах ещё не загружено ни одного документа с типом «Силлабус».'}
                    action={<Button variant="outline" size="sm" onClick={reset}>Сбросить фильтры</Button>}
                  />
                </div>
              ) : (
                <>
                {/* Below 640 px: one card per syllabus (the whole card opens the document) instead of a 960 px table. */}
                <ul className={`divide-y divide-line-subtle transition-opacity sm:hidden ${loading ? 'opacity-60' : ''}`}>
                  {rows.map((row) => {
                    const status = SYLLABUS_STATUS[row.status ?? 'UNCHECKED']
                    return (
                      <li key={row.documentId}>
                        <Link
                          to={`/documents/${row.documentId}`}
                          state={{ from: SYLLABI_PATH }}
                          className="block px-4 py-3 transition-colors hover:bg-page focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-primary"
                        >
                          <span className="flex flex-wrap items-start justify-between gap-2">
                            <span className="min-w-0 flex-1 break-words text-sm font-medium text-fg">
                              {row.courseCode ? `${row.courseCode} · ` : ''}{row.courseTitle}
                            </span>
                            <Badge tone={status.tone} size="md" icon={status.icon}>{status.label}</Badge>
                          </span>
                          <span className="mt-0.5 block break-all text-small text-primary-fg">{row.documentName}</span>
                          <span className="mt-1 block text-small text-fg-secondary">{row.teacherName || row.teacherEmail || '—'}</span>
                          {(row.missing.length > 0 || row.status === 'FAILED') && (
                            <span className="mt-1 block text-small text-fg-secondary">
                              {row.missing.length > 0 ? `Нет разделов: ${row.missing.join(', ')}` : 'Не удалось проверить'}
                            </span>
                          )}
                          {row.checkedAt && (
                            <span className="mt-1 block text-small tabular-nums text-fg-muted">
                              Проверено {formatDateTimeNumeric(row.checkedAt)}
                            </span>
                          )}
                        </Link>
                      </li>
                    )
                  })}
                </ul>
                <div className={`hidden overflow-x-auto transition-opacity sm:block ${loading ? 'opacity-60' : ''}`}>
                  <table className="w-full min-w-[960px] text-left text-sm">
                    <thead className={tableHeadClass}>
                      <tr>
                        <th scope="col">Курс</th>
                        <th scope="col">Преподаватель</th>
                        <th scope="col">Документ</th>
                        <th scope="col">Статус</th>
                        <th scope="col">Каких разделов нет</th>
                        <th scope="col">Проверено</th>
                      </tr>
                    </thead>
                    <tbody>
                      {rows.map((row) => {
                        const status = SYLLABUS_STATUS[row.status ?? 'UNCHECKED']
                        return (
                          <tr key={row.documentId} className={`${tableRowClass} cursor-pointer`} onClick={() => open(row)}>
                            <td className="max-w-[220px]">
                              <span className="block truncate text-fg" title={row.courseTitle}>
                                {row.courseCode ? `${row.courseCode} · ` : ''}{row.courseTitle}
                              </span>
                            </td>
                            <td className="max-w-[200px] text-fg-secondary">
                              <span className="block truncate" title={row.teacherEmail ?? undefined}>
                                {row.teacherName || row.teacherEmail || '—'}
                              </span>
                            </td>
                            <td className="max-w-[260px]">
                              {/* The link makes the row reachable by keyboard; the click on the row does the same. */}
                              <Link
                                to={`/documents/${row.documentId}`}
                                state={{ from: SYLLABI_PATH }}
                                onClick={(event) => event.stopPropagation()}
                                className={`${linkClass} block truncate`}
                                title={row.documentName}
                              >
                                {row.documentName}
                              </Link>
                            </td>
                            <td><Badge tone={status.tone} size="md" icon={status.icon}>{status.label}</Badge></td>
                            <td className="max-w-[300px] text-fg-secondary">
                              {row.missing.length > 0 ? row.missing.join(', ')
                                : row.status === 'FAILED' ? <span title={row.message ?? undefined}>Не удалось проверить</span>
                                  : '—'}
                            </td>
                            <td className="whitespace-nowrap tabular-nums text-fg-muted">
                              {row.checkedAt ? formatDateTimeNumeric(row.checkedAt) : '—'}
                            </td>
                          </tr>
                        )
                      })}
                    </tbody>
                  </table>
                </div>
                </>
              )}
            </section>
          </>
        )}
      </PageContainer>
    </div>
  )
}
