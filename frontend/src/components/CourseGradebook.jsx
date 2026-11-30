import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { AlarmClock, ClipboardList, Download, Lock, Search, Table2, Users } from 'lucide-react'
import api, { describeError } from '../api/axios'
import { useToast } from '../context/ToastContext'
import ErrorState from './ErrorState'
import Button from './ui/Button'
import EmptyState from './ui/EmptyState'
import Skeleton from './ui/Skeleton'
import StatusBadge from './ui/StatusBadge'
import { focusRing } from './ui/styles'
import { formatDateTimeNumeric } from '../utils/dates'
import { fileNameFromDisposition, filterStudents, gradingLink, percentText, scoreText } from '../utils/gradebook'

const pad = (number) => String(number).padStart(2, '0')
const today = () => {
  const now = new Date()
  return `${pad(now.getDate())}.${pad(now.getMonth() + 1)}.${now.getFullYear()}`
}

/**
 * US-18: «Журнал оценок» of the course for its teacher and ADMIN (GET /courses/{id}/gradebook): students by
 * assignments, scrolling both ways with the header and the ФИО column pinned; each cell is the grade, «Ждёт оценки»
 * (opens that hand-in on the grading page), «—» or «Просрочено»; the total and % per student, the averages at the
 * bottom. Loaded whenever the tab is shown and when the window gets the focus back, so a grade given meanwhile
 * (here or in another browser tab) is there without reloading the page. «Скачать Excel» downloads the same data.
 */
export default function CourseGradebook({ courseId, courseCode, active }) {
  const { notifyError } = useToast()
  const [data, setData] = useState(null)
  const [error, setError] = useState(null)
  const [attempt, setAttempt] = useState(0) // Bumped by «Повторить» and on window focus, to load again.
  const [query, setQuery] = useState('')
  const [exporting, setExporting] = useState(false)

  useEffect(() => {
    if (!active) return undefined
    let cancelled = false
    api.get(`/courses/${courseId}/gradebook`)
      .then(({ data: result }) => {
        if (cancelled) return
        setData(result)
        setError(null)
      })
      .catch((err) => !cancelled && setError(describeError(err)))
    return () => {
      cancelled = true
    }
  }, [courseId, active, attempt])

  useEffect(() => {
    if (!active) return undefined
    const reload = () => setAttempt((value) => value + 1)
    window.addEventListener('focus', reload)
    return () => window.removeEventListener('focus', reload)
  }, [active])

  const students = useMemo(() => filterStudents(data?.students ?? [], query), [data, query])

  const download = async () => {
    setExporting(true)
    try {
      const response = await api.get(`/courses/${courseId}/gradebook.xlsx`, { responseType: 'blob', timeout: 0 })
      const fallback = `${courseCode || `курс_${courseId}`}_оценки_${today()}.xlsx`
      const url = URL.createObjectURL(response.data)
      const link = document.createElement('a')
      link.href = url
      link.download = fileNameFromDisposition(response.headers['content-disposition'], fallback)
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

  if (error && !data) {
    return (
      <ErrorState
        title={error.status === 403 ? 'Нет доступа к журналу оценок' : 'Не удалось загрузить журнал оценок'}
        message={error.message}
        onRetry={error.status === 403 || error.status === 404 ? undefined : () => {
          setError(null)
          setAttempt((value) => value + 1)
        }}
      />
    )
  }
  if (!data) {
    return (
      <div role="status" aria-label="Загрузка журнала оценок" className="space-y-3">
        <Skeleton className="h-10 w-full" />
        <Skeleton className="h-64 w-full" rounded="rounded-card" />
      </div>
    )
  }

  const { assignments } = data
  const noAssignments = assignments.length === 0
  const noStudents = data.students.length === 0

  return (
    <section className="rounded-card border border-line bg-surface p-5 shadow-card sm:p-6" aria-labelledby="gradebook-title">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="min-w-0">
          <h2 id="gradebook-title" className="flex items-center gap-2 text-base font-semibold text-fg">
            <Table2 className="h-5 w-5 text-primary" aria-hidden="true" /> Журнал оценок
          </h2>
          <p className="mt-1 text-sm tabular-nums text-fg-secondary">
            Студентов: {data.students.length} · заданий: {assignments.length}
            {Number(data.maxTotal) > 0 && <> · максимум {scoreText(data.maxTotal)} баллов</>}
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {!noAssignments && !noStudents && (
            <label className="relative block">
              <span className="sr-only">Поиск студента</span>
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-fg-muted" aria-hidden="true" />
              <input
                type="search"
                value={query}
                onChange={(event) => setQuery(event.target.value)}
                placeholder="Поиск по ФИО или email"
                className="w-64 max-w-full rounded-control border border-line-strong bg-surface py-2 pl-9 pr-3 text-sm text-fg outline-none transition placeholder:text-fg-muted focus:border-primary focus:ring-4 focus:ring-ring"
              />
            </label>
          )}
          <Button icon={Download} variant="secondary" loading={exporting} onClick={download}>
            Скачать Excel
          </Button>
        </div>
      </div>

      {error && <ErrorState compact className="mt-4" message={error.message} onRetry={() => setAttempt((value) => value + 1)} />}

      {noAssignments ? (
        <EmptyState
          compact
          className="mt-4"
          icon={ClipboardList}
          title="В курсе пока нет заданий"
          description="Добавьте задание на вкладке «Задания» — оно появится здесь столбцом."
        />
      ) : noStudents ? (
        <EmptyState
          compact
          className="mt-4"
          icon={Users}
          title="На курсе пока нет студентов"
          description="Отправьте студентам ссылку-приглашение — они появятся здесь строками."
        />
      ) : (
        <div className="mt-4 max-h-[70vh] overflow-auto rounded-control border border-line">
          <table className="min-w-full border-separate border-spacing-0 text-sm">
            <caption className="sr-only">Оценки студентов по заданиям курса</caption>
            <thead>
              <tr>
                <th scope="col" className="sticky left-0 top-0 z-30 w-36 min-w-36 max-w-36 border-b border-r border-line bg-page-alt px-3 py-2 text-left align-bottom font-semibold text-fg sm:w-auto sm:min-w-[14rem] sm:max-w-none">
                  Студент
                </th>
                {assignments.map((assignment) => (
                  <th key={assignment.id} scope="col" className="sticky top-0 z-20 min-w-[8.5rem] max-w-[12rem] border-b border-line bg-page-alt px-3 py-2 text-left align-bottom font-semibold text-fg">
                    <span className="line-clamp-2 break-words" title={assignment.title}>
                      {assignment.status === 'CLOSED' && <Lock className="mr-1 inline h-3.5 w-3.5 text-fg-muted" aria-label="Закрыто" />}
                      {assignment.title}
                    </span>
                    <span className="mt-0.5 block text-xs font-normal tabular-nums text-fg-muted">
                      {assignment.deadline ? `до ${formatDateTimeNumeric(assignment.deadline)}` : 'без срока'}
                      {assignment.maxScore != null && ` · из ${assignment.maxScore}`}
                    </span>
                  </th>
                ))}
                <th scope="col" className="sticky top-0 z-20 border-b border-l border-line bg-page-alt px-3 py-2 text-right align-bottom font-semibold text-fg">Итого</th>
                <th scope="col" className="sticky top-0 z-20 border-b border-line bg-page-alt px-3 py-2 text-right align-bottom font-semibold text-fg">%</th>
              </tr>
            </thead>
            <tbody>
              {students.length === 0 ? (
                <tr>
                  <td colSpan={assignments.length + 3} className="px-3 py-6 text-center text-fg-muted">
                    Нет студентов по запросу «{query.trim()}»
                  </td>
                </tr>
              ) : students.map((student) => (
                <tr key={student.id} className="group">
                  <th scope="row" title={student.fullName ? `${student.fullName}, ${student.email}` : student.email} className="sticky left-0 z-10 max-w-36 border-b border-r border-line-subtle bg-surface px-3 py-2 text-left font-normal group-hover:bg-page-alt sm:max-w-none">
                    <span className="block truncate font-medium text-fg">{student.fullName || student.email}</span>
                    {student.fullName && <span className="block truncate text-xs text-fg-muted">{student.email}</span>}
                  </th>
                  {student.cells.map((cell) => (
                    <td key={cell.assignmentId} className="border-b border-line-subtle bg-surface px-3 py-2 tabular-nums group-hover:bg-page-alt">
                      <GradeCell cell={cell} courseId={courseId} />
                    </td>
                  ))}
                  <td className="border-b border-l border-line-subtle bg-surface px-3 py-2 text-right font-semibold tabular-nums text-fg group-hover:bg-page-alt">
                    {scoreText(student.total)}
                  </td>
                  <td className="border-b border-line-subtle bg-surface px-3 py-2 text-right tabular-nums text-fg-secondary group-hover:bg-page-alt">
                    {percentText(student.percent)}
                  </td>
                </tr>
              ))}
            </tbody>
            <tfoot>
              <tr>
                <th scope="row" className="sticky bottom-0 left-0 z-30 max-w-36 border-r border-t border-line bg-page-alt px-3 py-2 text-left font-semibold text-fg sm:max-w-none">
                  Средний балл
                </th>
                {assignments.map((assignment) => (
                  <td key={assignment.id} className="sticky bottom-0 z-20 border-t border-line bg-page-alt px-3 py-2 font-semibold tabular-nums text-fg">
                    {assignment.average == null ? <span className="font-normal text-fg-muted">—</span> : scoreText(assignment.average)}
                    {assignment.graded > 0 && <span className="block text-xs font-normal text-fg-muted">оценено {assignment.graded}</span>}
                  </td>
                ))}
                <td className="sticky bottom-0 z-20 border-l border-t border-line bg-page-alt px-3 py-2 text-right font-semibold tabular-nums text-fg">
                  {scoreText(data.averageTotal) ?? '—'}
                </td>
                <td className="sticky bottom-0 z-20 border-t border-line bg-page-alt px-3 py-2 text-right font-semibold tabular-nums text-fg">
                  {percentText(data.averagePercent)}
                </td>
              </tr>
            </tfoot>
          </table>
        </div>
      )}
    </section>
  )
}

/**
 * One student's work on one assignment, in the shared status colours: the grade as a plain number (the alarm clock
 * marks a late hand-in, never a colour), «Ждёт оценки» (blue, a link to grading it), «Просрочено» (red) or «—».
 */
function GradeCell({ cell, courseId }) {
  switch (cell.status) {
    case 'GRADED':
      return (
        <span className="inline-flex items-center gap-1 font-semibold text-fg">
          {scoreText(cell.score)}
          {cell.late && (
            <AlarmClock className="h-3.5 w-3.5 text-fg-muted" role="img" aria-label="сдано с опозданием">
              <title>Сдано с опозданием</title>
            </AlarmClock>
          )}
        </span>
      )
    case 'SUBMITTED':
      return (
        <Link
          to={gradingLink(courseId, cell.assignmentId, cell.taskId)}
          className={`inline-flex rounded-full hover:underline ${focusRing}`}
        >
          <StatusBadge
            status="submitted"
            audience="teacher"
            late={cell.late}
            title={cell.submittedAt ? `Сдано ${formatDateTimeNumeric(cell.submittedAt)}${cell.late ? ', с опозданием' : ''}` : undefined}
          />
        </Link>
      )
    case 'LATE':
      return <StatusBadge status="overdue" />
    default:
      return <span className="text-fg-muted" aria-label="не сдано">—</span>
  }
}
