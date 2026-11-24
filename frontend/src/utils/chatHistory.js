// The AI chat on screen, kept in sessionStorage so it survives "Показать в документе" and the way back. One entry per
// chat: the endpoint, the course or document it asks about, and the user. Storage may be missing or full (a private
// window, blocked site data): every access is wrapped, and the chat then simply starts empty.

const PREFIX = 'unidocs.chat:'
export const MAX_STORED_MESSAGES = 30
// What the backend keeps of each history message (DocumentQnaService.HISTORY_TEXT_CHARS).
const HISTORY_TEXT_CHARS = 2000

function storage() {
  try {
    return globalThis.sessionStorage ?? null
  } catch {
    return null
  }
}

/** The key of one chat: "/ai/ask" + course (or "all") + user; a document chat's endpoint names its document. */
export function chatStorageKey({ endpoint, courseId, userId }) {
  return `${PREFIX}${endpoint}|${courseId ?? 'all'}|${userId ?? 'anonymous'}`
}

/** { messages, conversationId } saved under {@code key}, or null when there is none or it cannot be read. */
export function loadChat(key, store = storage()) {
  try {
    const raw = store?.getItem(key)
    if (!raw) return null
    const value = JSON.parse(raw)
    if (!value || !Array.isArray(value.messages)) return null
    return { messages: value.messages, conversationId: value.conversationId ?? null }
  } catch {
    return null
  }
}

/** Saves the last {@link MAX_STORED_MESSAGES} messages; an empty chat removes the entry. */
export function saveChat(key, { messages, conversationId }, store = storage()) {
  try {
    if (!store) return
    if (!messages?.length) {
      store.removeItem(key)
      return
    }
    let recent = messages.slice(-MAX_STORED_MESSAGES)
    // Do not start with an answer whose question was cut off.
    if (recent[0]?.role !== 'user' && recent.length < messages.length) recent = recent.slice(1)
    store.setItem(key, JSON.stringify({ messages: recent, conversationId: conversationId ?? null }))
  } catch {
    // Full or blocked storage: the chat still works, it just is not kept.
  }
}

export function clearChat(key, store = storage()) {
  try {
    store?.removeItem(key)
  } catch {
    // Nothing to clear.
  }
}

/** On logout: every saved chat of this browser tab, whoever's it was. */
export function clearAllChats(store = storage()) {
  try {
    if (!store) return
    const keys = []
    for (let i = 0; i < store.length; i += 1) {
      const key = store.key(i)
      if (key?.startsWith(PREFIX)) keys.push(key)
    }
    keys.forEach((key) => store.removeItem(key))
  } catch {
    // Nothing to clear.
  }
}

const scopeKey = (userId) => `${PREFIX}assistant-scope|${userId ?? 'anonymous'}`

/** The course picked in "Где искать ответ" on the AI assistant page ({ value, label }), or null. */
export function loadAssistantScope(userId, store = storage()) {
  try {
    const value = JSON.parse(store?.getItem(scopeKey(userId)) ?? 'null')
    return value && typeof value.value === 'string' && typeof value.label === 'string' ? value : null
  } catch {
    return null
  }
}

export function saveAssistantScope(userId, scope, store = storage()) {
  try {
    store?.setItem(scopeKey(userId), JSON.stringify({ value: scope.value, label: scope.label }))
  } catch {
    // Not kept: the page starts with "Все мои курсы".
  }
}

/**
 * The earlier messages of the conversation for the next question (POST … { history }): questions and answers only,
 * without sources, errors or the error's question, at most {@code limit}, oldest first.
 */
export function historyForRequest(messages, limit = 6) {
  const result = []
  for (let i = 0; i < (messages?.length ?? 0); i += 1) {
    const message = messages[i]
    const next = messages[i + 1]
    if (message.role === 'user' && next?.role === 'assistant' && message.text && next.answer) {
      result.push({ role: 'user', text: message.text.slice(0, HISTORY_TEXT_CHARS) },
        { role: 'assistant', text: next.answer.slice(0, HISTORY_TEXT_CHARS) })
      i += 1
    }
  }
  return result.slice(-limit)
}
