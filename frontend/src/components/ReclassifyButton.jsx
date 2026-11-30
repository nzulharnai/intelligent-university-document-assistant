import { useState } from 'react'
import { Loader2, RefreshCw } from 'lucide-react'
import api from '../api/axios'
import { useToast } from '../context/ToastContext'
import { isClassifying } from '../utils/documentStatus'
import Button from './ui/Button'

// size="small" matches the action buttons of the vault table; size="large" (the document page header) is a Button.
const SMALL = 'flex items-center gap-1.5 rounded-control border px-2.5 py-1.5 text-xs font-medium'

/**
 * "Переклассифицировать" for the course teacher or ADMIN (render it only when doc.canDelete): POST /reclassify, then
 * reports {@code onUpdated({ aiStatus: 'PENDING', pendingSince })}. The page that shows the row polls PENDING rows
 * (useDocumentStatus) and passes the live row back as {@code doc}, so the button spins until the AI is done.
 * With {@code compact} the text is hidden below sm (icon only, named by aria-label), so narrow rows keep room for the name.
 */
export default function ReclassifyButton({ doc, onUpdated, size = 'small', compact = false }) {
  const { notifyError } = useToast()
  const [sending, setSending] = useState(false)
  const running = sending || isClassifying(doc)

  const reclassify = async () => {
    setSending(true)
    try {
      await api.post(`/documents/${doc.id}/reclassify`)
      onUpdated?.({ aiStatus: 'PENDING', pendingSince: Date.now() })
    } catch (err) {
      notifyError(err)
    } finally {
      setSending(false)
    }
  }

  const icon = 'h-3.5 w-3.5'
  const label = running ? 'ИИ определяет…' : 'Переклассифицировать'
  const title = 'ИИ заново определит тип документа; найденные задания сохранятся'
  // The document page header: a regular Button next to «Удалить» and «Скачать».
  if (size === 'large') {
    return (
      <Button variant="secondary" icon={RefreshCw} loading={running} onClick={reclassify} title={title}>
        {label}
      </Button>
    )
  }
  return (
    <button
      type="button"
      onClick={reclassify}
      disabled={running}
      aria-label={compact ? label : undefined}
      title={title}
      className={`${SMALL} ${compact ? 'shrink-0' : ''} border-primary/25 text-primary-fg transition hover:bg-primary-soft disabled:opacity-60`}
    >
      {running ? <Loader2 className={`${icon} animate-spin`} /> : <RefreshCw className={icon} />}
      {compact ? <span className="hidden sm:inline">{label}</span> : label}
    </button>
  )
}
