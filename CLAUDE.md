# Правила для Claude Code в этом проекте

## Коммиты и pull request

- Не добавлять в сообщения коммитов строки `Co-Authored-By` и `Claude-Session` и любые другие упоминания Claude
  (в том числе «Generated with Claude Code»). То же для описаний pull request.
- Автор коммитов — только владелец репозитория (настройки git как есть).
- В `.claude/settings.json` для этого выставлено `"includeCoAuthoredBy": false`.
