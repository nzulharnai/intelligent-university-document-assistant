#!/usr/bin/env node
// Fills a local UniDocs with demo data for the Sprint 5-6 demonstration, through the real API only.
// Run after scripts/demo-users.sql, with the backend on http://localhost:8080:
//
//   node scripts/seed-demo.mjs            (API_URL=http://host:port to use another backend)
//
// Safe to run again: existing courses, documents, enrollments, submissions and grades are found and kept, nothing is
// created twice. No dependencies: Node 18+ (fetch, FormData, Blob).

import { readdir, readFile } from 'node:fs/promises'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const API = `${(process.env.API_URL ?? 'http://localhost:8080').replace(/\/$/, '')}/api/v1`
const PASSWORD = 'Demo12345'
const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const DATA = path.join(ROOT, 'demo-data')
const DOCX = 'application/vnd.openxmlformats-officedocument.wordprocessingml.document'

const POLL_MS = 5_000
const PROCESSING_LIMIT_MS = 10 * 60_000
const UPLOAD_PAUSE_MS = 7_000 // between uploads, so the AI classification stays under Groq's rate limit
// The hand-in file of every demo submission.
const SUBMISSION_FILE = path.join(DATA, 'INF210 Базы данных', 'Лабораторная работа 2 - Нормализация.docx')

const COURSES = [
  {
    code: 'INF210', title: 'Базы данных', teacher: 'teacher@demo.kz', folders: ['INF210 Базы данных', 'Общее'],
    description: 'Реляционная модель, SQL, нормализация и проектирование баз данных.',
  },
  {
    code: 'CSS305', title: 'Веб-разработка', teacher: 'teacher@demo.kz', folders: ['CSS305 Веб-разработка'],
    description: 'HTML, CSS, JavaScript и React: от вёрстки до одностраничных приложений.',
  },
  {
    code: 'MAT101', title: 'Математический анализ', teacher: 'teacher2@demo.kz', folders: ['MAT101 Математический анализ'],
    description: 'Пределы, производные и интегралы функций одной переменной.',
  },
]

const ENROLLMENTS = {
  'student@demo.kz': ['INF210', 'CSS305', 'MAT101'],
  'student1@demo.kz': ['INF210', 'CSS305', 'MAT101'],
  'student2@demo.kz': ['INF210', 'CSS305', 'MAT101'],
  'student3@demo.kz': ['INF210', 'CSS305', 'MAT101'],
  'student4@demo.kz': ['INF210', 'CSS305'],
  'student5@demo.kz': ['MAT101'],
}

// Who hands in what: student@demo.kz one INF210 assignment on time, student1 and student2 one in each course.
const SUBMISSIONS = {
  'student@demo.kz': ['INF210'],
  'student1@demo.kz': ['INF210', 'CSS305', 'MAT101'],
  'student2@demo.kz': ['INF210', 'CSS305', 'MAT101'],
}
// Graded: all of student1's work and student2's INF210 one; the rest stays "Сдано".
const GRADED = { 'student1@demo.kz': ['INF210', 'CSS305', 'MAT101'], 'student2@demo.kz': ['INF210'] }
const FEEDBACK = [
  'Хорошая работа: нормальные формы определены верно. Добавьте пример аномалии обновления.',
  'Всё по заданию, оформление аккуратное. В следующий раз приложите скриншоты результата.',
  'Решение верное, но не хватает выводов в конце. Остальное отлично.',
]

const CATEGORY_LABELS = {
  SYLLABUS: 'Силлабус', ASSIGNMENT: 'Задание', LECTURE: 'Лекция', EXAM_ANSWERS: 'Ответы к экзамену',
  REGULATION: 'Положение', TRANSCRIPT: 'Ведомость', THESIS: 'Диплом', OTHER: 'Другое',
}

const warnings = []
const warn = (text) => {
  warnings.push(text)
  console.log(`  ! ${text}`)
}
const step = (text) => console.log(`\n== ${text}`)
const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms))

// --- HTTP ---------------------------------------------------------------------------------------------------------

class ApiError extends Error {
  constructor(method, url, status, body) {
    super(`${method} ${url} -> ${status} ${body?.code ?? ''} ${body?.message ?? ''}`.trim())
    this.status = status
    this.body = body
  }
}

async function call(token, method, url, body) {
  const headers = token ? { Authorization: `Bearer ${token}` } : {}
  let payload
  if (body instanceof FormData) payload = body
  else if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
    payload = JSON.stringify(body)
  }
  const response = await fetch(`${API}${url}`, { method, headers, body: payload })
  const text = await response.text()
  let data = null
  try {
    data = text ? JSON.parse(text) : null
  } catch {
    data = { message: text.slice(0, 200) }
  }
  if (!response.ok) throw new ApiError(method, url, response.status, data)
  return data
}

const tokens = new Map()
async function login(email) {
  if (!tokens.has(email)) {
    const { token } = await call(null, 'POST', '/auth/login', { email, password: PASSWORD })
    tokens.set(email, token)
  }
  const token = tokens.get(email)
  return {
    email,
    get: (url) => call(token, 'GET', url),
    post: (url, body) => call(token, 'POST', url, body),
    put: (url, body) => call(token, 'PUT', url, body),
    patch: (url, body) => call(token, 'PATCH', url, body),
  }
}

/** Every page of a paged endpoint. */
async function all(client, url, size = 100) {
  const items = []
  for (let page = 0; ; page += 1) {
    const separator = url.includes('?') ? '&' : '?'
    const data = await client.get(`${url}${separator}page=${page}&size=${size}`)
    items.push(...data.content)
    if (data.last || data.content.length === 0) return items
  }
}

const localDateTime = (date) => {
  const pad = (n) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:00`
}
const formatDate = (value) => (value ? new Date(value).toLocaleString('ru-RU', { dateStyle: 'short', timeStyle: 'short' }) : 'без срока')

// --- Steps --------------------------------------------------------------------------------------------------------

async function ensureCourses() {
  step('Курсы')
  const courses = {}
  for (const spec of COURSES) {
    const teacher = await login(spec.teacher)
    const found = (await all(teacher, `/courses?q=${encodeURIComponent(spec.code)}`))
      .find((course) => course.code === spec.code)
    if (found) {
      console.log(`  ${spec.code} «${found.title}» уже есть (id ${found.id})`)
      courses[spec.code] = { ...spec, id: found.id, teacherClient: teacher }
      continue
    }
    const created = await teacher.post('/courses', { title: spec.title, code: spec.code, description: spec.description })
    console.log(`  ${spec.code} «${created.title}» создан (id ${created.id}), ведёт ${spec.teacher}`)
    courses[spec.code] = { ...spec, id: created.id, teacherClient: teacher }
  }
  return courses
}

async function uploadDocuments(courses) {
  step('Документы')
  const uploaded = []
  for (const course of Object.values(courses)) {
    const teacher = course.teacherClient
    const existing = new Set((await all(teacher, `/documents?courseId=${course.id}`)).map((doc) => doc.originalFileName))
    for (const folder of course.folders) {
      const files = (await readdir(path.join(DATA, folder))).filter((name) => !name.startsWith('~$')).sort()
      for (const name of files) {
        if (existing.has(name)) {
          console.log(`  ${course.code}: «${name}» уже загружен`)
          continue
        }
        if (uploaded.length > 0) await sleep(UPLOAD_PAUSE_MS)
        const form = new FormData()
        form.append('file', new Blob([await readFile(path.join(DATA, folder, name))], { type: DOCX }), name)
        form.append('visibility', 'COURSE_STUDENTS') // no category: the AI decides ("определить автоматически")
        form.append('courseId', String(course.id))
        try {
          const doc = await teacher.post('/documents/upload', form)
          uploaded.push({ course, id: doc.id })
          console.log(`  ${course.code}: «${doc.originalFileName}» загружен (id ${doc.id})`)
        } catch (error) {
          warn(`${course.code}: «${name}» не загружен: ${error.message}`)
        }
      }
    }
  }
  return uploaded
}

const isFinished = (item) => ['DONE', 'FAILED'].includes(item.aiStatus)
  && !['PENDING', 'PROCESSING'].includes(item.ocrStatus ?? '')

async function waitForProcessing(courses) {
  step('Обработка документов ИИ')
  const started = Date.now()
  for (;;) {
    let pending = 0
    for (const course of Object.values(courses)) {
      const docs = await all(course.teacherClient, `/documents?courseId=${course.id}`)
      for (let i = 0; i < docs.length; i += 50) {
        const ids = docs.slice(i, i + 50).map((doc) => doc.id).join(',')
        if (!ids) continue
        const statuses = await course.teacherClient.get(`/documents/status?ids=${ids}`)
        pending += statuses.filter((item) => !isFinished(item)).length
      }
    }
    if (pending === 0) {
      console.log(`  все документы обработаны (${Math.round((Date.now() - started) / 1000)} с)`)
      // The week hints are computed right after the analysis, in the same background job; give them a moment.
      await sleep(POLL_MS)
      return
    }
    if (Date.now() - started > PROCESSING_LIMIT_MS) {
      warn(`через 10 минут ещё обрабатываются документы: ${pending}; иду дальше`)
      return
    }
    console.log(`  в обработке: ${pending}…`)
    await sleep(POLL_MS)
  }
}

async function checkDocuments(courses) {
  step('Проверка результатов ИИ')
  for (const course of Object.values(courses)) {
    const teacher = course.teacherClient
    const review = await all(teacher, `/documents?courseId=${course.id}&needsReview=true`)
    for (const doc of review) warn(`${course.code}: «${doc.originalFileName}» — «Нужна проверка» (ИИ: ${doc.aiStatus}, OCR: ${doc.ocrStatus ?? '—'})`)
    const reviewIds = new Set(review.map((doc) => doc.id))
    for (const doc of await all(teacher, `/documents?courseId=${course.id}`)) {
      if (reviewIds.has(doc.id)) continue
      if (doc.aiStatus === 'FAILED') warn(`${course.code}: «${doc.originalFileName}» — ИИ не обработал документ`)
      else if (!doc.category || (doc.category === 'OTHER' && doc.aiCategory == null)) {
        warn(`${course.code}: «${doc.originalFileName}» — тип не определён`)
      }
    }
  }
}

async function acceptWeeks(courses) {
  step('Недели курсов')
  for (const course of Object.values(courses)) {
    const teacher = course.teacherClient
    const overview = await teacher.get(`/courses/${course.id}/weeks`)
    const planned = overview.weeks.filter((week) => week.topic).length
    if (planned === 0) warn(`${course.code}: плана недель нет (ИИ не составил его по силлабусу)`)
    else console.log(`  ${course.code}: в плане ${planned} недель с темами из ${overview.weeksCount}`)
    if ((overview.pendingSuggestions ?? 0) === 0) {
      console.log(`  ${course.code}: подсказок недель для принятия нет`)
      continue
    }
    const { accepted } = await teacher.post(`/courses/${course.id}/weeks/accept-all`)
    console.log(`  ${course.code}: принято подсказок недель: ${accepted}`)
  }
}

async function enrollStudents(courses) {
  step('Коды-приглашения и запись студентов')
  for (const course of Object.values(courses)) {
    course.invite = (await course.teacherClient.get(`/courses/${course.id}/invite`)).inviteCode
    console.log(`  ${course.code}: код ${course.invite}`)
  }
  for (const [email, codes] of Object.entries(ENROLLMENTS)) {
    const student = await login(email)
    const mine = new Set((await all(student, '/courses')).map((course) => course.code))
    for (const code of codes) {
      if (mine.has(code)) continue
      await student.post('/courses/join', { code: courses[code].invite })
      console.log(`  ${email} записан на ${code}`)
    }
  }
}

const now = () => new Date()
const isActive = (task) => task.assignmentId != null && task.assignmentStatus !== 'CLOSED'
const isOpen = (task) => task.submittedAt == null && ['PENDING', 'IN_PROGRESS'].includes(task.status)
const isOverdue = (task) => isOpen(task) && isActive(task) && task.deadline != null
  && new Date(task.deadline) < now() && !task.deadlineBeforeEnrollment
// A task that can be handed in on time now: open, of an active assignment, no deadline or one at least an hour away.
const canSubmitOnTime = (task) => isOpen(task) && isActive(task)
  && (task.deadline == null || new Date(task.deadline) > new Date(Date.now() + 3_600_000))

async function myTasks(client) {
  return all(client, '/tasks/my')
}

/** student@demo.kz needs an overdue INF210 task: when none is overdue, one assignment's deadline moves to the past. */
async function ensureOverdue(courses) {
  step('Просроченная задача у student@demo.kz')
  const course = courses.INF210
  const student = await login('student@demo.kz')
  let tasks = (await myTasks(student)).filter((task) => task.courseId === course.id)
  if (tasks.some(isOverdue)) {
    console.log('  уже есть просроченная задача')
    return
  }
  // Two open assignments are needed: one to hand in on time, one to leave overdue.
  let candidates = tasks.filter(canSubmitOnTime)
  if (candidates.length < 2) {
    for (let i = candidates.length; i < 2; i += 1) {
      const deadline = new Date(Date.now() + (14 + i * 7) * 86_400_000)
      const title = `Домашнее задание ${i + 1}: SQL-запросы (демо)`
      await course.teacherClient.post(`/courses/${course.id}/assignments`, {
        title, description: 'Создано скриптом демо-данных: ИИ нашёл в документах мало заданий.', deadline: localDateTime(deadline),
      })
      warn(`INF210: ИИ нашёл мало заданий с будущим сроком, создано вручную: «${title}»`)
    }
    tasks = (await myTasks(student)).filter((task) => task.courseId === course.id)
    candidates = tasks.filter(canSubmitOnTime)
  }
  // The task to hand in is the one with the nearest deadline; the next one becomes overdue.
  const sorted = [...candidates].sort((a, b) => (a.deadline ? new Date(a.deadline) : Infinity) - (b.deadline ? new Date(b.deadline) : Infinity))
  const target = sorted[1] ?? sorted[0]
  const assignment = (await all(course.teacherClient, `/courses/${course.id}/assignments`)).find((a) => a.id === target.assignmentId)
  const past = new Date(Date.now() - 3 * 86_400_000)
  past.setHours(23, 59, 0, 0)
  await course.teacherClient.patch(`/assignments/${assignment.id}`, {
    title: assignment.title, description: assignment.description, deadline: localDateTime(past),
    allowLate: assignment.allowLate, maxScore: assignment.maxScore,
  })
  console.log(`  срок задания «${assignment.title}» перенесён на ${formatDate(past)}: у тех, кто не сдал, оно просрочено`)
}

/** Every course students hand in to needs an assignment that is still open; one is created when the AI found none. */
async function ensureSubmittable(courses) {
  step('Задания, которые можно сдать вовремя')
  const codes = new Set(Object.values(SUBMISSIONS).flat())
  for (const code of codes) {
    const course = courses[code]
    const assignments = await all(course.teacherClient, `/courses/${course.id}/assignments`)
    const open = assignments.filter((a) => a.status === 'ACTIVE'
      && (a.deadline == null || new Date(a.deadline) > new Date(Date.now() + 3_600_000)))
    if (open.length > 0) {
      console.log(`  ${code}: открытых заданий ${open.length}`)
      continue
    }
    const title = `Домашнее задание: ${course.title} (демо)`
    await course.teacherClient.post(`/courses/${course.id}/assignments`, {
      title, description: 'Создано скриптом демо-данных: в документах курса не нашлось задания с будущим сроком.',
      deadline: localDateTime(new Date(Date.now() + 14 * 86_400_000)),
    })
    warn(`${code}: нет задания с будущим сроком, создано вручную: «${title}»`)
  }
}

async function submitWork(courses) {
  step('Сдача работ')
  const file = await readFile(SUBMISSION_FILE)
  for (const [email, codes] of Object.entries(SUBMISSIONS)) {
    const student = await login(email)
    const tasks = await myTasks(student)
    for (const code of codes) {
      const inCourse = tasks.filter((task) => task.courseId === courses[code].id)
      if (inCourse.some((task) => task.submittedAt != null)) {
        console.log(`  ${email}, ${code}: работа уже сдана`)
        continue
      }
      const task = inCourse.filter(canSubmitOnTime)
        .sort((a, b) => (a.deadline ? new Date(a.deadline) : Infinity) - (b.deadline ? new Date(b.deadline) : Infinity))[0]
      if (!task) {
        warn(`${email}, ${code}: нет задания, которое можно сдать вовремя`)
        continue
      }
      const form = new FormData()
      form.append('files', new Blob([file], { type: DOCX }), `${email.split('@')[0]} - ${path.basename(SUBMISSION_FILE)}`)
      await student.post(`/tasks/${task.id}/submissions`, form)
      console.log(`  ${email}, ${code}: сдано «${task.title}» (срок ${formatDate(task.deadline)})`)
    }
  }
}

async function gradeWork(courses) {
  step('Оценки')
  let index = 0
  for (const [email, codes] of Object.entries(GRADED)) {
    const tasks = await myTasks(await login(email))
    for (const code of codes) {
      const task = tasks.find((item) => item.courseId === courses[code].id && item.submittedAt != null)
      if (!task) {
        warn(`${email}, ${code}: нечего оценивать`)
        continue
      }
      if (task.status === 'GRADED') {
        console.log(`  ${email}, ${code}: уже оценено (${task.score})`)
        continue
      }
      const score = task.maxScore ? Math.max(1, Math.round(task.maxScore * (index % 2 === 0 ? 0.9 : 0.75))) : 90
      await courses[code].teacherClient.put(`/tasks/${task.id}/grade`, { score, feedback: FEEDBACK[index % FEEDBACK.length] })
      console.log(`  ${email}, ${code}: «${task.title}» — ${score}${task.maxScore ? ` из ${task.maxScore}` : ''}`)
      index += 1
    }
  }
}

function taskState(task) {
  if (task.status === 'GRADED') return 'Оценено'
  if (task.submittedAt != null) return task.late ? 'Сдано с опозданием' : 'Сдано'
  if (task.assignmentStatus === 'CLOSED') return 'Задание закрыто'
  if (task.deadlineBeforeEnrollment) return 'Срок прошёл до записи'
  if (isOverdue(task)) return 'Просрочено'
  return task.status === 'IN_PROGRESS' ? 'В работе' : 'Не начато'
}

async function summary(courses) {
  step('Сводка')
  for (const course of Object.values(courses)) {
    const teacher = course.teacherClient
    const students = await all(teacher, `/courses/${course.id}/students`)
    console.log(`\n${course.code} «${course.title}» — ведёт ${course.teacher}, код приглашения ${course.invite}`)
    console.log(`  студенты (${students.length}): ${students.map((s) => s.email).sort().join(', ')}`)
    const docs = (await all(teacher, `/documents?courseId=${course.id}`))
      .sort((a, b) => (a.weekNumber ?? 99) - (b.weekNumber ?? 99) || a.originalFileName.localeCompare(b.originalFileName))
    console.log('  документы:')
    for (const doc of docs) {
      const type = CATEGORY_LABELS[doc.category] ?? 'не определён'
      const week = doc.weekNumber ? `неделя ${doc.weekNumber}` : doc.suggestedWeek ? `подсказка: неделя ${doc.suggestedWeek}` : 'без недели'
      console.log(`    - ${doc.originalFileName} — ${type}, ${week}${doc.aiStatus === 'DONE' ? '' : ` (ИИ: ${doc.aiStatus})`}`)
    }
    const assignments = await all(teacher, `/courses/${course.id}/assignments`)
    console.log(`  задания (${assignments.length}):`)
    for (const a of assignments) console.log(`    - ${a.title} — ${formatDate(a.deadline)}${a.status === 'CLOSED' ? ', закрыто' : ''}`)
  }

  console.log('\nЗадачи студентов по состояниям:')
  const totals = {}
  for (const email of Object.keys(ENROLLMENTS)) {
    const counts = {}
    for (const task of await myTasks(await login(email))) {
      const state = taskState(task)
      counts[state] = (counts[state] ?? 0) + 1
      totals[state] = (totals[state] ?? 0) + 1
    }
    console.log(`  ${email}: ${Object.entries(counts).map(([state, n]) => `${state} ${n}`).join(', ') || 'задач нет'}`)
  }
  console.log(`  всего: ${Object.entries(totals).map(([state, n]) => `${state} ${n}`).join(', ')}`)

  if (warnings.length) {
    console.log(`\nЗамечания (${warnings.length}):`)
    for (const text of warnings) console.log(`  - ${text}`)
  } else {
    console.log('\nЗамечаний нет.')
  }
}

async function main() {
  console.log(`UniDocs demo data → ${API}`)
  try {
    await fetch(`${API}/auth/providers`)
  } catch {
    console.error(`Бэкенд не отвечает на ${API}. Запустите его и повторите.`)
    process.exit(1)
  }
  const ai = await (await login('teacher@demo.kz')).get('/ai/status')
  if (!ai.available) warn('ИИ не подключён (AI_API_KEY): документы не получат тип, задания и недели')

  const courses = await ensureCourses()
  const uploaded = await uploadDocuments(courses)
  if (uploaded.length > 0) console.log(`
  загружено документов: ${uploaded.length}`)
  await waitForProcessing(courses)
  await checkDocuments(courses)
  await acceptWeeks(courses)
  await enrollStudents(courses)
  await ensureOverdue(courses)
  await ensureSubmittable(courses)
  await submitWork(courses)
  await gradeWork(courses)
  await summary(courses)
}

main().catch((error) => {
  console.error(`\nОшибка: ${error.message}`)
  if (error.body) console.error(JSON.stringify(error.body, null, 2))
  process.exit(1)
})
