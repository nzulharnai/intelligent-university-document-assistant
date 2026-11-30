import { useSearchParams } from 'react-router-dom'
import { ListTodo } from 'lucide-react'
import MyTasks from '../components/MyTasks'
import { TASK_FILTERS } from '../constants/taskFilters'
import Navbar from '../components/Navbar'
import PageContainer from '../components/ui/PageContainer'
import PageHeader from '../components/ui/PageHeader'

/**
 * All of the student's tasks: "Все", "К сдаче", "Просрочено", "Сдано", "Оценено", the course and a search. The filter
 * is in the address (/tasks?state=OVERDUE), so the dashboard's cards and the AI chat open it directly.
 */
export default function TasksPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const requested = searchParams.get('state')
  const filter = TASK_FILTERS.some((item) => item.value === requested) ? requested : 'ALL'

  return (
    <div className="min-h-screen bg-page">
      <Navbar />
      <PageContainer width="medium">
        <PageHeader
          icon={ListTodo}
          title="Мои задачи"
          subtitle="Задания всех ваших курсов: сроки, сдача работ и оценки"
        />
        <div className="mt-6">
          <MyTasks
            filter={filter}
            onFilterChange={(value) => setSearchParams(value === 'ALL' ? {} : { state: value }, { replace: true })}
          />
        </div>
      </PageContainer>
    </div>
  )
}
