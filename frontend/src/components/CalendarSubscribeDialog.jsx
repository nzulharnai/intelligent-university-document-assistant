import { useEffect, useState } from 'react'
import { AlertTriangle, Check, Copy, Link2, Loader2, RefreshCw } from 'lucide-react'
import api, { describeError } from '../api/axios'
import { useToast } from '../context/ToastContext'
import useConfirm from '../hooks/useConfirm'
import Button from './ui/Button'
import Dialog from './ui/Dialog'
import { controlClass } from './ui/styles'

/**
 * US-21 «Подписка»: the user's secret calendar link (GET /calendar/subscribe-link creates it on the first call),
 * «Копировать», how to add it to Google Calendar, and «Сбросить ссылку» (the old link stops working at once).
 */
export default function CalendarSubscribeDialog({ onClose }) {
  const { notifyError, showSuccess } = useToast()
  const [confirm, confirmDialog] = useConfirm()
  const [link, setLink] = useState(null)
  const [error, setError] = useState('')
  const [copied, setCopied] = useState(false)
  const [resetting, setResetting] = useState(false)

  useEffect(() => {
    let cancelled = false
    api.get('/calendar/subscribe-link')
      .then(({ data }) => !cancelled && setLink(data))
      .catch((err) => !cancelled && setError(describeError(err).message))
    return () => {
      cancelled = true
    }
  }, [])

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(link.url)
    } catch {
      // No clipboard (http on another host, old browser): select the text so Ctrl+C works.
      document.getElementById('calendar-subscribe-url')?.select()
      return
    }
    setCopied(true)
    setTimeout(() => setCopied(false), 2000)
  }

  const reset = async () => {
    const confirmed = await confirm({
      title: 'Сбросить ссылку?',
      message: 'Старая ссылка сразу перестанет работать: календари, подписанные на неё, больше не обновятся. '
        + 'Новую ссылку нужно будет добавить заново.',
      confirmLabel: 'Сбросить',
    })
    if (!confirmed) return
    setResetting(true)
    try {
      const { data } = await api.post('/calendar/subscribe-link/reset')
      setLink(data)
      setCopied(false)
      showSuccess('Ссылка обновлена, старая больше не работает')
    } catch (err) {
      notifyError(err)
    } finally {
      setResetting(false)
    }
  }

  return (
    <Dialog title="Подписка на календарь" icon={Link2} size="lg" onClose={onClose} busy={resetting}
      subtitle="Сроки сдачи появятся в вашем календаре и будут обновляться сами">
      <div className="mt-5 space-y-4">
        {error ? (
          <p role="alert" className="rounded-control bg-danger-soft px-3 py-2 text-sm text-danger-fg">{error}</p>
        ) : !link ? (
          <p role="status" className="flex items-center gap-2 text-sm text-fg-muted">
            <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" /> Готовим ссылку…
          </p>
        ) : (
          <div>
            <label htmlFor="calendar-subscribe-url" className="mb-1.5 block text-sm font-medium text-fg">Ваша личная ссылка</label>
            <div className="flex gap-2">
              <input
                id="calendar-subscribe-url"
                readOnly
                value={link.url}
                onFocus={(event) => event.target.select()}
                className={`${controlClass} font-mono text-xs`}
              />
              <Button icon={copied ? Check : Copy} onClick={copy} className="shrink-0">
                {copied ? 'Скопировано' : 'Копировать'}
              </Button>
            </div>
            <p className="mt-1 text-small text-fg-muted">
              Не пересылайте её: по ссылке видны ваши сроки сдачи без входа в систему.
            </p>
          </div>
        )}

        <div className="rounded-control border border-line-subtle bg-page-alt px-4 py-3 text-sm text-fg-secondary">
          <p className="font-semibold text-fg">Google Calendar</p>
          <ol className="mt-1.5 list-decimal space-y-1 pl-5">
            <li>Откройте <span className="font-medium text-fg">calendar.google.com</span> на компьютере.</li>
            <li>Слева: <span className="font-medium text-fg">Другие календари → + → По URL</span>.</li>
            <li>Вставьте ссылку и нажмите «Добавить календарь».</li>
          </ol>
          <p className="mt-2 text-small text-fg-muted">
            Google обновляет подписки сам, обычно раз в несколько часов. Apple Calendar и Outlook тоже принимают эту ссылку.
          </p>
        </div>

        <p className="flex gap-2 rounded-control border border-warning/30 bg-warning-soft px-3 py-2.5 text-small text-warning-fg">
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
          <span>
            Подписка работает, только когда сайт доступен из интернета: Google забирает календарь со своих серверов,
            адрес вида localhost им недоступен. Для локального запуска используйте «Скачать .ics».
          </span>
        </p>

        <div className="flex flex-col-reverse gap-2 pt-1 sm:flex-row sm:justify-between">
          <Button variant="danger-ghost" icon={RefreshCw} loading={resetting} disabled={!link} onClick={reset}>
            Сбросить ссылку
          </Button>
          <Button variant="secondary" onClick={onClose} disabled={resetting}>Готово</Button>
        </div>
      </div>
      {confirmDialog}
    </Dialog>
  )
}
