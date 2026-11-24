import { test } from 'node:test'
import assert from 'node:assert/strict'
import { chatStorageKey, clearAllChats, clearChat, loadChat, MAX_STORED_MESSAGES, saveChat } from './chatHistory.js'

function memoryStorage() {
  const data = new Map()
  return {
    get length() { return data.size },
    key: (index) => [...data.keys()][index] ?? null,
    getItem: (key) => (data.has(key) ? data.get(key) : null),
    setItem: (key, value) => data.set(key, String(value)),
    removeItem: (key) => data.delete(key),
  }
}

const throwing = {
  get length() { throw new Error('blocked') },
  key() { throw new Error('blocked') },
  getItem() { throw new Error('blocked') },
  setItem() { throw new Error('QuotaExceededError') },
  removeItem() { throw new Error('blocked') },
}

const turn = (n) => [
  { id: `q${n}`, role: 'user', text: `вопрос ${n}` },
  { id: `a${n}`, role: 'assistant', answer: `ответ ${n}` },
]

test('the key names the endpoint, the course or document and the user', () => {
  assert.equal(chatStorageKey({ endpoint: '/ai/ask', courseId: 7, userId: 3 }), 'unidocs.chat:/ai/ask|7|3')
  assert.equal(chatStorageKey({ endpoint: '/ai/ask', userId: 3 }), 'unidocs.chat:/ai/ask|all|3')
  assert.notEqual(
    chatStorageKey({ endpoint: '/ai/ask', courseId: 7, userId: 3 }),
    chatStorageKey({ endpoint: '/ai/ask', courseId: 7, userId: 4 }),
  )
})

test('saved and loaded back with the conversation id', () => {
  const store = memoryStorage()
  saveChat('k', { messages: turn(1), conversationId: 12 }, store)
  assert.deepEqual(loadChat('k', store), { messages: turn(1), conversationId: 12 })
})

test('at most 30 messages, starting with a question', () => {
  const store = memoryStorage()
  const messages = Array.from({ length: 20 }, (_, i) => turn(i)).flat() // 40 messages
  saveChat('k', { messages: [...messages, { id: 'q-last', role: 'user', text: 'последний' }] }, store)
  const { messages: kept } = loadChat('k', store)
  assert.ok(kept.length <= MAX_STORED_MESSAGES)
  assert.equal(kept[0].role, 'user')
  assert.equal(kept.at(-1).text, 'последний')
})

test('an empty chat removes the entry', () => {
  const store = memoryStorage()
  saveChat('k', { messages: turn(1) }, store)
  saveChat('k', { messages: [] }, store)
  assert.equal(loadChat('k', store), null)
})

test('broken JSON or a missing store gives an empty chat', () => {
  const store = memoryStorage()
  store.setItem('k', '{not json')
  assert.equal(loadChat('k', store), null)
  assert.equal(loadChat('k', null), null)
})

test('a blocked or full storage never throws', () => {
  assert.doesNotThrow(() => saveChat('k', { messages: turn(1) }, throwing))
  assert.equal(loadChat('k', throwing), null)
  assert.doesNotThrow(() => clearChat('k', throwing))
  assert.doesNotThrow(() => clearAllChats(throwing))
})

test('logout clears every chat and nothing else', () => {
  const store = memoryStorage()
  saveChat(chatStorageKey({ endpoint: '/ai/ask', userId: 1 }), { messages: turn(1) }, store)
  saveChat(chatStorageKey({ endpoint: '/documents/5/ask', userId: 1 }), { messages: turn(2) }, store)
  store.setItem('other', 'x')
  clearAllChats(store)
  assert.equal(store.length, 1)
  assert.equal(store.getItem('other'), 'x')
})

test('the assistant page scope is kept per user and cleared on logout', async () => {
  const { loadAssistantScope, saveAssistantScope } = await import('./chatHistory.js')
  const store = memoryStorage()
  saveAssistantScope(1, { value: '7', label: 'INF210 · Базы данных' }, store)
  assert.deepEqual(loadAssistantScope(1, store), { value: '7', label: 'INF210 · Базы данных' })
  assert.equal(loadAssistantScope(2, store), null)
  store.setItem('unidocs.chat:assistant-scope|3', '{"value": 5}')
  assert.equal(loadAssistantScope(3, store), null)
  clearAllChats(store)
  assert.equal(loadAssistantScope(1, store), null)
})

test('the history of a question: answered questions only, no sources or errors, at most 6 messages', async () => {
  const { historyForRequest } = await import('./chatHistory.js')
  const messages = [
    ...turn(1),
    { id: 'q2', role: 'user', text: 'вопрос 2' },
    { id: 'e2', role: 'error', text: 'Сервер не ответил', question: 'вопрос 2' },
    ...turn(3),
    ...turn(4),
    { ...turn(5)[0] },
    { ...turn(5)[1], sources: [{ fragment: 1, text: 'фрагмент' }] },
    { id: 'q6', role: 'user', text: 'вопрос без ответа' },
  ]
  assert.deepEqual(historyForRequest(messages), [
    { role: 'user', text: 'вопрос 3' }, { role: 'assistant', text: 'ответ 3' },
    { role: 'user', text: 'вопрос 4' }, { role: 'assistant', text: 'ответ 4' },
    { role: 'user', text: 'вопрос 5' }, { role: 'assistant', text: 'ответ 5' },
  ])
  assert.deepEqual(historyForRequest([]), [])
  assert.equal(historyForRequest([{ role: 'user', text: 'x' }, { role: 'assistant', answer: 'я'.repeat(2500) }])[1].text.length, 2000)
})
