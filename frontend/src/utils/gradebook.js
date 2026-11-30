// US-18: helpers of the course gradebook (CourseGradebook), kept free of React so they run in plain Node tests.

/** A score or average as the grading page writes it: 8.5, 10 (no trailing zeros); null stays null. */
export const scoreText = (value) => (value === null || value === undefined ? null : String(Number(value)))

/** "28.3%"; "—" without a value (no assignment has a max score). */
export const percentText = (value) => (value === null || value === undefined ? '—' : `${Number(value)}%`)

const normalize = (text) => (text ?? '').toLocaleLowerCase('ru-RU').replaceAll('ё', 'е').trim()

/** The students whose name or e-mail contains every word of {@code query} (case and ё/е do not matter). */
export function filterStudents(students, query) {
  const words = normalize(query).split(/\s+/).filter(Boolean)
  if (words.length === 0) return students
  return students.filter((student) => {
    const haystack = normalize(`${student.fullName ?? ''} ${student.email ?? ''}`)
    return words.every((word) => haystack.includes(word))
  })
}

/**
 * The file name of a download from its Content-Disposition: filename*=UTF-8''… (RFC 5987) first, then filename="…";
 * {@code fallback} when the header is missing or unreadable.
 */
export function fileNameFromDisposition(header, fallback) {
  if (!header) return fallback
  const extended = /filename\*\s*=\s*([^']*)'[^']*'([^;]+)/i.exec(header)
  if (extended) {
    try {
      return decodeURIComponent(extended[2].trim().replace(/^"|"$/g, ''))
    } catch {
      // A broken encoding: try the plain name.
    }
  }
  const plain = /filename\s*=\s*"((?:\\.|[^"\\])*)"|filename\s*=\s*([^;]+)/i.exec(header)
  const name = plain?.[1]?.replace(/\\(.)/g, '$1') ?? plain?.[2]?.trim()
  // Spring writes a non-ASCII plain name as RFC 2047 (=?UTF-8?Q?…?=): not a usable file name.
  return name && !name.startsWith('=?') ? name : fallback
}

/** Where a «Ждёт оценки» cell leads: the assignment's grading page with this hand-in open; back to the gradebook. */
export const gradingLink = (courseId, assignmentId, taskId) =>
  `/courses/${courseId}/assignments/${assignmentId}?task=${taskId}&from=gradebook`
