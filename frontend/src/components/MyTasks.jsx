import { useCallback, useEffect, useId, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { AlertTriangle, ArrowRight, Award, ListTodo, RotateCcw, Search, SearchX, Send } from 'lucide-react'
import api, { describeError } from '../api/axios'
import { useToast } from '../context/ToastContext'
import { TASK_FILTERS } from '../constants/taskFilters'
import ErrorState from './ErrorState'
import TaskItem from './TaskItem'
import useTaskSubmissions from '../hooks/useTaskSubmissions'
import Button from './ui/Button'
import EmptyState from './ui/EmptyState'
import Skeleton from './ui/Skeleton'
import { buttonClass, controlClass } from './ui/styles'

const PREVIEW_SIZE = 5
const FETCH_SIZE = 100
const MAX_PAGES = 10 // the full list loads at most 1 000 tasks, which the search then filters in the browser
const SHOWN_STEP = 20

// The numbers above the list; each one applies its filter (on the dashboard: opens "Мои задачи" with it).
const SUMMARY = [
  { key: 'toDo', filter: 'TO_DO', label: 'К сдаче', icon: Send, tone: 'text-status-upcoming-fg' },
  { key: 'overdue', filter: 'OVERDUE', label: 'Просрочено', icon: AlertTriangle, tone: 'text-status-overdue-fg' },
  { key: 'graded', filter: 'GRADED', label: 'Оценено', icon: Award, tone: 'text-status-graded-fg' },
]

const matches = (task, term) => !term || [task.title, task.description, task.courseTitle, task.courseCode, task.documentName]
  .some((value) => value?.toLowerCase().includes(term))

/**
 * "Мои задачи" (GET /tasks/my), nearest deadline first, with status changes and submissions.
 *
 * {@code preview} (the dashboard): the 5 nearest tasks still to hand in and "Все задачи (N)", which opens /tasks.
 * Otherwise (the /tasks page): the filters "Все", "К сдаче", "Просрочено", "Сдано", "Оценено", the course and a search
 * over title, description and course; {@code filter} / {@code onFilterChange} keep the filter in the page's address.
 * {@code onStatusChanged(task)} tells the page about a change.
 */
export default function MyTasks({ preview = false, filter: filterProp, onFilterChange, onStatusChanged }) {
  const { notifyError } = useToast()
  const courseSelectId = useId()
  const searchId = useId()
  const [ownFilter, setOwnFilter] = useState('ALL')
  const filter = preview ? 'TO_DO' : (filterProp ?? ownFilter)
  const [courseId, setCourseId] = useState('')
  const [search, setSearch] = useState('')
  const [courses, setCourses] = useState([])
  const [tasks, setTasks] = useState(null) // every task loaded for the filter and course; null while loading
  const [total, setTotal] = useState(null) // all of the user's tasks, for "Все задачи (N)"
  const [summary, setSummary] = useState(null)
  const [shown, setShown] = useState(SHOWN_STEP)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [attempt, setAttempt] = useState(0) // Bumped by "Повторить" and after a change under a filter.
  const [summaryVersion, setSummaryVersion] = useState(0) // Bumped after every change.
  const [updatingId, setUpdatingId] = useState(null)
  const term = search.trim().toLowerCase()
  const filtered = filter !== 'ALL' || courseId !== '' || term !== ''

  const fetchTasks = useCallback(async () => {
    const params = { ...(filter !== 'ALL' ? { state: filter } : {}), ...(courseId ? { courseId } : {}) }
    if (preview) {
      const { data } = await api.get('/tasks/my', { params: { ...params, page: 0, size: PREVIEW_SIZE } })
      return data.content
    }
    const all = []
    for (let page = 0; page < MAX_PAGES; page += 1) {
      const { data } = await api.get('/tasks/my', { params: { ...params, page, size: FETCH_SIZE } })
      all.push(...data.content)
      if (data.last) break
    }
    return all
  }, [preview, filter, courseId])

  // Loading is switched on by the handlers (and initially), not here: no synchronous setState in the effect.
  useEffect(() => {
    let cancelled = false
    fetchTasks()
      .then((data) => {
        if (cancelled) return
        setTasks(data)
        setError(null)
      })
      .catch((err) => !cancelled && setError(describeError(err)))
      .finally(() => !cancelled && setLoading(false))
    return () => {
      cancelled = true
    }
  }, [fetchTasks, attempt])

  // The numbers follow every change; a failure only hides them. The dashboard also counts all tasks for its button.
  useEffect(() => {
    let cancelled = false
    api.get('/tasks/my/summary')
      .then(({ data }) => !cancelled && setSummary(data))
      .catch(() => !cancelled && setSummary(null))
    if (preview) {
      api.get('/tasks/my', { params: { page: 0, size: 1 } })
        .then(({ data }) => !cancelled && setTotal(data.totalElements))
        .catch(() => !cancelled && setTotal(null))
    }
    return () => {
      cancelled = true
    }
  }, [preview, attempt, summaryVersion])

  // The student's courses for the course filter; without them the filter is simply not shown.
  useEffect(() => {
    if (preview) return undefined
    let cancelled = false
    api.get('/courses', { params: { size: 100, sort: 'title' } })
      .then(({ data }) => !cancelled && setCourses(data.content))
      .catch(() => {})
    return () => {
      cancelled = true
    }
  }, [preview])

  const visible = useMemo(() => (tasks ?? []).filter((task) => matches(task, term)), [tasks, term])

  const selectFilter = (value) => {
    if (value === filter) return
    setLoading(true)
    setShown(SHOWN_STEP)
    if (onFilterChange) onFilterChange(value)
    else setOwnFilter(value)
  }

  const selectCourse = (value) => {
    setLoading(true)
    setShown(SHOWN_STEP)
    setCourseId(value)
  }

  const resetFilters = () => {
    setSearch('')
    if (filter !== 'ALL' || courseId !== '') setLoading(true)
    if (onFilterChange) onFilterChange('ALL')
    else setOwnFilter('ALL')
    setCourseId('')
  }

  const retry = () => {
    setLoading(true)
    setError(null)
    setAttempt((value) => value + 1)
  }

  // Puts the task's new state in the list. Under a filter the task may no longer match, so the list loads again;
  // the summary loads again either way.
  const replaceTask = (data) => {
    onStatusChanged?.(data)
    if (filter !== 'ALL') {
      setLoading(true)
      setAttempt((value) => value + 1)
    } else {
      setTasks((current) => current.map((item) => (item.id === data.id ? data : item)))
    }
    setSummaryVersion((value) => value + 1)
  }

  const changeStatus = async (task, status) => {
    setUpdatingId(task.id)
    try {
      const { data } = await api.put(`/tasks/${task.id}/status`, { status })
      replaceTask(data)
    } catch (err) {
      notifyError(err)
    } finally {
      setUpdatingId(null)
    }
  }

  const summaryItem = (item) => {
    const content = (
      <>
        <item.icon className={`h-3.5 w-3.5 ${item.tone}`} aria-hidden="true" />
        {item.label}: <span className={`tabular-nums ${item.key === 'overdue' && summary.overdue > 0 ? 'font-semibold text-status-overdue-fg' : 'text-fg'}`}>{summary[item.key]}</span>
      </>
    )
    const className = `inline-flex items-center gap-1 rounded-md px-1.5 py-0.5 font-medium transition hover:bg-page-alt focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
      !preview && filter === item.filter ? 'bg-page-alt' : ''
    }`
    return preview ? (
      <Link to={`/tasks?state=${item.filter}`} className={className} aria-label={`${item.label}: ${summary[item.key]} — открыть`}>
        {content}
      </Link>
    ) : (
      <button
        type="button"
        onClick={() => selectFilter(item.filter)}
        aria-pressed={filter === item.filter}
        aria-label={`${item.label}: ${summary[item.key]} — показать`}
        className={className}
      >
        {content}
      </button>
    )
  }

  const list = (items) => (
    <ul className={`mt-4 space-y-2 transition-opacity ${loading ? 'opacity-60' : ''}`}>
      {items.map((task) => (task.assignmentId ? (
        <OwnTaskItem
          key={task.id}
          task={task}
          onStatusChange={changeStatus}
          updating={updatingId === task.id}
          onSubmitted={(changes) => replaceTask({ ...task, ...changes })}
        />
      ) : (
        <TaskItem key={task.id} task={task} showDocument onStatusChange={changeStatus} updating={updatingId === task.id} />
      )))}
    </ul>
  )

  return (
    <section id="my-tasks" className="scroll-mt-20 rounded-card border border-line bg-surface p-5 shadow-card sm:p-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="flex items-center gap-2 text-base font-semibold text-fg">
          <ListTodo className="h-5 w-5 text-primary" aria-hidden="true" />
          {preview ? 'Ближайшие задачи' : 'Задачи'}
          {!preview && tasks && (
            <span className="rounded-full bg-page-alt px-2 py-0.5 text-xs font-semibold tabular-nums text-fg-secondary">{visible.length}</span>
          )}
        </h2>
        {summary && (
          <p className="flex flex-wrap items-center gap-x-1 gap-y-1 text-sm text-fg-secondary">
            {SUMMARY.map((item, index) => (
              <span key={item.key} className="inline-flex items-center gap-1">
                {index > 0 && <span aria-hidden="true" className="text-fg-muted">·</span>}
                {summaryItem(item)}
              </span>
            ))}
          </p>
        )}
      </div>

      {!preview && (
        <div className="mt-4 space-y-2">
          <div className="flex flex-wrap gap-1 rounded-control bg-page-alt p-1" role="group" aria-label="Фильтр по состоянию">
            {TASK_FILTERS.map((item) => (
              <button
                key={item.value}
                type="button"
                aria-pressed={filter === item.value}
                onClick={() => selectFilter(item.value)}
                className={`min-h-8 rounded-md px-3 py-1 text-xs font-medium transition focus:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                  filter === item.value
                    ? 'bg-surface text-primary-fg shadow-soft ring-1 ring-line'
                    : 'text-fg-secondary hover:text-fg'
                }`}
              >
                {item.label}
              </button>
            ))}
          </div>
          <div className="flex flex-col gap-2 sm:flex-row">
            <div className="relative flex-1">
              <label htmlFor={searchId} className="sr-only">Поиск по задачам</label>
              <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-fg-muted" aria-hidden="true" />
              <input
                id={searchId}
                type="search"
                value={search}
                onChange={(event) => {
                  setSearch(event.target.value)
                  setShown(SHOWN_STEP)
                }}
                placeholder="Название задания или курса"
                className={`${controlClass} pl-9`}
              />
            </div>
            {courses.length > 1 && (
              <div className="sm:w-56 sm:shrink-0">
                <label htmlFor={courseSelectId} className="sr-only">Курс</label>
                <select
                  id={courseSelectId}
                  value={courseId}
                  onChange={(event) => selectCourse(event.target.value)}
                  className={controlClass}
                >
                  <option value="">Все курсы</option>
                  {courses.map((course) => (
                    <option key={course.id} value={course.id}>{course.code ? `${course.code} · ${course.title}` : course.title}</option>
                  ))}
                </select>
              </div>
            )}
          </div>
        </div>
      )}

      {error && !tasks ? (
        <ErrorState className="mt-4" title="Не удалось загрузить задачи" message={error.message} onRetry={retry} />
      ) : !tasks ? (
        <div role="status" className="mt-4 space-y-2">
          <span className="sr-only">Загрузка задач…</span>
          {[0, 1, 2].map((index) => <Skeleton key={index} className="h-20 w-full" rounded="rounded-card" />)}
        </div>
      ) : (
        <>
          {error && <ErrorState compact className="mt-4" message={error.message} onRetry={retry} />}
          {visible.length === 0 ? (
            preview ? (
              <EmptyState
                compact
                icon={ListTodo}
                title="Сдавать пока нечего"
                description="Здесь появятся ближайшие задания курсов. Просроченные и сданные — на странице «Все задачи»."
                className="mt-4"
              />
            ) : filtered ? (
              <EmptyState
                compact
                icon={SearchX}
                title="По фильтру ничего не найдено"
                action={<Button variant="outline" size="sm" icon={RotateCcw} onClick={resetFilters}>Сбросить фильтры</Button>}
                className="mt-4"
              />
            ) : (
              <EmptyState
                compact
                icon={ListTodo}
                title="Задач нет"
                description="Они появятся, когда преподаватель выдаст задания или ИИ найдёт их в силлабусах ваших курсов."
                className="mt-4"
              />
            )
          ) : (
            <>
              {list(preview ? visible : visible.slice(0, shown))}
              {!preview && visible.length > shown && (
                <Button variant="outline" onClick={() => setShown((value) => value + SHOWN_STEP)} className="mt-3 w-full">
                  Показать ещё ({visible.length - shown})
                </Button>
              )}
            </>
          )}
          {preview && (
            <Link to="/tasks" className={`${buttonClass({ variant: 'outline' })} mt-3 w-full`}>
              Все задачи{total != null && ` (${total})`} <ArrowRight className="h-4 w-4" aria-hidden="true" />
            </Link>
          )}
        </>
      )}
    </section>
  )
}

/** A task of a course assignment: "Сдать" next to the status, "Мои сдачи (N)" under the tags. */
function OwnTaskItem({ task, onStatusChange, updating, onSubmitted }) {
  const { action, toggle, panel, dialog } = useTaskSubmissions({ task, onSubmitted })
  return (
    <TaskItem
      task={task}
      showDocument
      onStatusChange={onStatusChange}
      updating={updating}
      headerAction={action}
      extra={(toggle || panel || dialog) && (
        <div className="mt-2">
          {toggle}
          {panel}
          {dialog}
        </div>
      )}
    />
  )
}
