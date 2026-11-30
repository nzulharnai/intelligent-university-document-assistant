import { useEffect, useId, useState } from 'react'
import { AlertTriangle, CheckCircle2, ChevronDown, ChevronUp, ClipboardCheck, HelpCircle, RefreshCw, XCircle } from 'lucide-react'
import api, { getErrorMessage } from '../api/axios'
import { useToast } from '../context/ToastContext'
import Card from './ui/Card'
import Badge from './ui/Badge'
import Button from './ui/Button'
import Skeleton from './ui/Skeleton'
import { formatDateTimeNumeric } from '../utils/dates'
import { SYLLABUS_STATUS } from '../constants/syllabus'

/**
 * US-17 «Проверка силлабуса» on the page of a SYLLABUS document, for its course teacher and ADMIN (the API answers 403
 * to anyone else, and the card then stays hidden). A badge for the whole check, then the four required sections: ✓ with
 * «Показать, где найдено» (the quote, from the text with personal data hidden), or ✗ with what to add. «Проверить
 * заново» checks again; an unchanged document gives the stored result without asking the AI again.
 * {@code processingKey} changes when the background processing of the document moves on, so the result is re-read.
 */
export default function SyllabusCheckCard({ documentId, processingKey }) {
  const { notifyError, showSuccess } = useToast()
  const [check, setCheck] = useState(null)
  const [error, setError] = useState(null)
  const [hidden, setHidden] = useState(false)
  const [rechecking, setRechecking] = useState(false)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let cancelled = false
    api.get(`/documents/${documentId}/syllabus-check`)
      .then(({ data }) => {
        if (!cancelled) {
          setCheck(data)
          setError(null)
        }
      })
      .catch((err) => {
        if (cancelled) return
        // 403: not this user's course; 409: no longer a syllabus. Nothing to show then.
        if (err.response?.status === 403 || err.response?.status === 409) setHidden(true)
        else setError(err)
      })
    return () => {
      cancelled = true
    }
  }, [documentId, processingKey, attempt])

  const recheck = async () => {
    setRechecking(true)
    try {
      // One AI call at most, which may wait for the provider's rate limit: no client timeout.
      const { data } = await api.post(`/documents/${documentId}/syllabus-check`, null, { timeout: 0 })
      setCheck(data)
      setError(null)
      showSuccess(data.reused ? 'Документ не менялся с прошлой проверки — результат прежний' : 'Силлабус проверен')
    } catch (err) {
      notifyError(err)
    } finally {
      setRechecking(false)
    }
  }

  if (hidden) return null

  const status = SYLLABUS_STATUS[check?.status ?? 'UNCHECKED']
  return (
    <Card
      className="mt-6"
      icon={ClipboardCheck}
      title="Проверка силлабуса"
      description={check?.checkedAt
        ? `Проверено ${formatDateTimeNumeric(check.checkedAt)}. Обязательные разделы: контакты, оценивание, план по неделям, литература.`
        : 'Обязательные разделы: контакты, оценивание, план по неделям, литература.'}
      actions={(
        <>
          {check && <Badge tone={status.tone} size="md" icon={status.icon}>{status.label}</Badge>}
          <Button variant="outline" size="sm" icon={RefreshCw} loading={rechecking} onClick={recheck} disabled={!check}>
            Проверить заново
          </Button>
        </>
      )}
    >
      {error ? (
        <p className="text-small text-danger-fg" role="alert">
          {getErrorMessage(error)}{' '}
          <button type="button" className="font-medium underline" onClick={() => setAttempt((value) => value + 1)}>Повторить</button>
        </p>
      ) : !check ? (
        <div className="space-y-2" role="status" aria-label="Загрузка проверки силлабуса">
          {Array.from({ length: 4 }, (_, index) => <Skeleton key={index} className="h-8 w-full" />)}
        </div>
      ) : (
        <>
          {!check.status && (
            <p className="mb-3 text-small text-fg-muted">
              Силлабус ещё не проверялся: проверка запускается сама после обработки документа, или нажмите «Проверить заново».
            </p>
          )}
          {check.message && (
            <p className="mb-3 flex items-start gap-2 rounded-control border border-warning/30 bg-warning-soft px-3 py-2 text-small text-warning-fg" role="status">
              <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" /> {check.message}
            </p>
          )}
          <ul className="divide-y divide-line-subtle">
            {check.sections.map((section) => (
              <SectionRow key={section.section} section={section} unchecked={!check.status || check.status === 'FAILED'} />
            ))}
          </ul>
        </>
      )}
    </Card>
  )
}

function SectionRow({ section, unchecked }) {
  const [open, setOpen] = useState(false)
  const quoteId = useId()
  // Not found by a check that could not finish (or never ran) is "not known", not "missing".
  const state = section.found ? 'found' : unchecked ? 'unknown' : 'missing'
  const Icon = { found: CheckCircle2, missing: XCircle, unknown: HelpCircle }[state]
  const iconClass = { found: 'text-success', missing: 'text-danger', unknown: 'text-warning' }[state]
  const iconLabel = { found: 'Найден', missing: 'Не найден', unknown: 'Не проверен' }[state]
  return (
    <li className="py-3 first:pt-0 last:pb-0">
      <div className="flex flex-wrap items-start gap-x-3 gap-y-1">
        <Icon className={`mt-0.5 h-5 w-5 shrink-0 ${iconClass}`} role="img" aria-label={iconLabel} />
        <div className="min-w-0 flex-1">
          <p className="text-sm font-medium text-fg">
            {section.title}
            {section.found && (
              <span className="ml-2 text-xs font-normal text-fg-muted">
                {section.method === 'AI' ? 'найден ИИ, цитата сверена с текстом' : 'найден по ключевым словам'}
              </span>
            )}
          </p>
          {!section.found && <p className="mt-0.5 text-small text-fg-secondary">{section.hint}</p>}
        </div>
        {section.found && section.quote && (
          <Button
            variant="ghost"
            size="sm"
            icon={open ? ChevronUp : ChevronDown}
            aria-expanded={open}
            aria-controls={quoteId}
            onClick={() => setOpen((value) => !value)}
          >
            {open ? 'Скрыть' : 'Показать, где найдено'}
          </Button>
        )}
      </div>
      {section.found && section.quote && open && (
        <blockquote id={quoteId} className="mt-2 ml-8 rounded-control border-l-4 border-success/50 bg-page-alt px-3 py-2 text-small text-fg-secondary">
          «{section.quote}»
          {(section.page != null || section.chunkIndex != null) && (
            <span className="mt-1 block text-xs text-fg-muted">
              {section.page != null ? `Страница ${section.page}` : `Фрагмент текста № ${section.chunkIndex + 1}`}
            </span>
          )}
        </blockquote>
      )}
    </li>
  )
}
