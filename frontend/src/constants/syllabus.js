import { AlertTriangle, CheckCircle2, HelpCircle, XCircle } from 'lucide-react'

// US-17: the status of a syllabus check (backend SyllabusCheckStatus); UNCHECKED stands for "never checked" (null).
// Every status has its own icon, so color is never the only signal.
export const SYLLABUS_STATUS = {
  COMPLETE: { label: 'Полный', tone: 'success', icon: CheckCircle2 },
  INCOMPLETE: { label: 'Неполный', tone: 'danger', icon: XCircle },
  FAILED: { label: 'Проверка не завершена', tone: 'warning', icon: AlertTriangle },
  UNCHECKED: { label: 'Не проверен', tone: 'neutral', icon: HelpCircle },
}

// The dean's office summary page (App.jsx); a document opened from it links back there.
export const SYLLABI_PATH = '/admin/syllabi'
