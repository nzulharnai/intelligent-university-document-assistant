import useTaskSubmissions from '../hooks/useTaskSubmissions'

/**
 * Submissions of a task in one block: with {@code task} the student's own (the list and "Сдать"), with
 * {@code assignmentId} the course teacher's read-only view of every student's work. A student's task card places the
 * parts itself (MyTasks): "Сдать" next to the status, "Мои сдачи (N)" under the tags.
 */
export default function TaskSubmissions({ task, assignmentId, onSubmitted }) {
  const { action, toggle, panel, dialog } = useTaskSubmissions({ task, assignmentId, onSubmitted })
  return (
    <div className="mt-2">
      <div className="flex flex-wrap items-center gap-2">
        {toggle}
        {action}
      </div>
      {panel}
      {dialog}
    </div>
  )
}
