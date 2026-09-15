package uz.mindprotocol

interface TaskRepository {
    fun getTask(id: Int): Task?
    fun getAll(): List<Task>
}

class LocalTaskRepository : TaskRepository {
    private val tasks = TaskBank.all()
    override fun getTask(id: Int): Task? = tasks.firstOrNull { it.id == id }
    override fun getAll(): List<Task> = tasks
}
