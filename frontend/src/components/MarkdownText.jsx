import { Fragment } from 'react'
import { parseInline, parseMarkdown } from '../utils/markdown'

// Markdown of an AI answer as React elements: no HTML strings, so markup in the answer is shown as text.
// renderText(text, key) turns plain text into nodes (e.g. citations into buttons); by default it is the text itself.

const HEADING_CLASSES = {
  1: 'text-base font-semibold',
  2: 'text-base font-semibold',
  3: 'text-sm font-semibold',
}

function plain(text) {
  return text
}

function Inline({ nodes, renderText, path }) {
  return nodes.map((node, index) => {
    const key = `${path}.${index}`
    if (node.type === 'text') return <Fragment key={key}>{renderText(node.text, key)}</Fragment>
    if (node.type === 'code') {
      return (
        <code key={key} className="rounded bg-surface px-1 py-0.5 font-mono text-[0.85em] text-fg ring-1 ring-line">
          {node.text}
        </code>
      )
    }
    const Tag = node.type === 'strong' ? 'strong' : 'em'
    return (
      <Tag key={key} className={node.type === 'strong' ? 'font-semibold' : 'italic'}>
        <Inline nodes={node.children} renderText={renderText} path={key} />
      </Tag>
    )
  })
}

function InlineText({ text, renderText, path }) {
  return <Inline nodes={parseInline(text)} renderText={renderText} path={path} />
}

function List({ block, renderText, path }) {
  const Tag = block.ordered ? 'ol' : 'ul'
  return (
    <Tag
      start={block.ordered && block.start !== 1 ? block.start : undefined}
      className={`space-y-1 pl-5 ${block.ordered ? 'list-decimal' : 'list-disc'} marker:text-fg-muted`}
    >
      {block.items.map((item, index) => {
        const key = `${path}.${index}`
        return (
          <li key={key} className="whitespace-pre-wrap pl-0.5">
            <InlineText text={item.text} renderText={renderText} path={key} />
            {item.children && (
              <div className="mt-1 whitespace-normal">
                <List block={item.children} renderText={renderText} path={`${key}.c`} />
              </div>
            )}
          </li>
        )
      })}
    </Tag>
  )
}

export default function MarkdownText({ text, renderText = plain, className = '' }) {
  const blocks = parseMarkdown(text)
  return (
    <div className={`space-y-2 break-words ${className}`}>
      {blocks.map((block, index) => {
        const key = `b${index}`
        switch (block.type) {
          case 'heading': {
            const Tag = `h${Math.min(block.level + 2, 6)}`
            return (
              <Tag key={key} className={`${HEADING_CLASSES[block.level] ?? 'text-sm font-semibold'} text-fg`}>
                <InlineText text={block.text} renderText={renderText} path={key} />
              </Tag>
            )
          }
          case 'list':
            return <List key={key} block={block} renderText={renderText} path={key} />
          case 'code':
            return (
              <pre key={key} className="overflow-x-auto rounded-control bg-surface p-3 font-mono text-xs leading-5 text-fg ring-1 ring-line">
                <code>{block.text}</code>
              </pre>
            )
          case 'rule':
            return <hr key={key} className="border-line" />
          default:
            return (
              <p key={key} className="whitespace-pre-wrap">
                <InlineText text={block.text} renderText={renderText} path={key} />
              </p>
            )
        }
      })}
    </div>
  )
}
