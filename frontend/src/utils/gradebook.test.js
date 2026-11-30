import test from 'node:test'
import assert from 'node:assert/strict'
import { fileNameFromDisposition, filterStudents, gradingLink, percentText, scoreText } from './gradebook.js'

test('scores and percents are written without trailing zeros', () => {
  assert.equal(scoreText(8.5), '8.5')
  assert.equal(scoreText('10.00'), '10')
  assert.equal(scoreText(null), null)
  assert.equal(percentText(28.3), '28.3%')
  assert.equal(percentText(null), '—')
})

test('students are found by any part of the name or e-mail, ё as е', () => {
  const students = [
    { fullName: 'Анна Абаева', email: 'anna@demo.kz' },
    { fullName: 'Пётр Борисов', email: 'petr@demo.kz' },
  ]
  assert.deepEqual(filterStudents(students, '').map((s) => s.email), ['anna@demo.kz', 'petr@demo.kz'])
  assert.deepEqual(filterStudents(students, 'абаев').map((s) => s.email), ['anna@demo.kz'])
  assert.deepEqual(filterStudents(students, 'петр').map((s) => s.email), ['petr@demo.kz'])
  assert.deepEqual(filterStudents(students, 'PETR@').map((s) => s.email), ['petr@demo.kz'])
  assert.deepEqual(filterStudents(students, 'анна борисов'), [])
})

test('the download keeps the name the server gave it', () => {
  const header = 'attachment; filename="=?UTF-8?Q?CSS305_=D0=BE=D1=86?="; '
    + "filename*=UTF-8''CSS305_%D0%BE%D1%86%D0%B5%D0%BD%D0%BA%D0%B8_30.11.2026.xlsx"
  assert.equal(fileNameFromDisposition(header, 'x.xlsx'), 'CSS305_оценки_30.11.2026.xlsx')
  assert.equal(fileNameFromDisposition('attachment; filename="plain.xlsx"', 'x.xlsx'), 'plain.xlsx')
  assert.equal(fileNameFromDisposition('attachment; filename="=?UTF-8?Q?abc?="', 'x.xlsx'), 'x.xlsx')
  assert.equal(fileNameFromDisposition(undefined, 'x.xlsx'), 'x.xlsx')
})

test('a waiting hand-in opens on its grading page', () => {
  assert.equal(gradingLink(3, 12, 77), '/courses/3/assignments/12?task=77&from=gradebook')
})
