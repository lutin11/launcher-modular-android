package io.github.lutin11.launchermodular.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.lutin11.launchermodular.data.AppContainer
import io.github.lutin11.launchermodular.data.Todo
import io.github.lutin11.launchermodular.data.TodoStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * State and actions of the Todo page (audit P1-2 migration, local pattern).
 *
 * The list itself is the UI state; every change goes through [TodoStore] so
 * the screen survives a swipe to another pager page without re-reading the
 * preferences, which the per-composition `remember` used to do.
 */
class TodoViewModel(private val store: TodoStore) : ViewModel() {

    private val _todos = MutableStateFlow(store.load())
    val todos: StateFlow<List<Todo>> = _todos.asStateFlow()

    /**
     * Adds the trimmed [draft] at the top, truncated to [MAX_TITLE_LENGTH].
     * Returns whether a todo was added, so the screen only clears the field
     * when there was something to add.
     */
    fun add(draft: String): Boolean {
        val name = draft.trim()
        if (name.isEmpty())
            return false
        _todos.value = listOf(store.create(name.take(MAX_TITLE_LENGTH))) + _todos.value
        store.save(_todos.value)
        return true
    }

    fun toggle(todo: Todo) {
        _todos.value =
            _todos.value.map { if (it.id == todo.id) it.copy(done = !it.done) else it }
        store.save(_todos.value)
    }

    fun remove(todo: Todo) {
        _todos.value = _todos.value.filterNot { it.id == todo.id }
        store.save(_todos.value)
    }

    companion object {
        /** Long enough for a full sentence, while keeping the list readable. */
        const val MAX_TITLE_LENGTH = 120

        fun factory(container: AppContainer) = viewModelFactory {
            initializer { TodoViewModel(container.todoStore) }
        }
    }
}
