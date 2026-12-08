package io.github.lutin11.launchermodular.ui

import io.github.lutin11.launchermodular.data.TodoStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What: the Todo page state after the P1-2 migration — the ViewModel owns the
 * list and persists every change through the store.
 *
 * How: a real [TodoStore] on the Robolectric application context; actions
 * called directly (they are synchronous, no coroutine is involved).
 *
 * Expected: add trims and truncates the draft, prepends it and returns true;
 * a blank draft adds nothing and returns false; toggle and remove update the
 * exposed list and the persisted one stays in step.
 *
 * Why: these are the rules the composable held before the extraction; the
 * test pins them so the migration cannot change behaviour silently.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TodoViewModelTest {

    private lateinit var store: TodoStore
    private lateinit var viewModel: TodoViewModel

    @Before
    fun setUp() {
        store = TodoStore(RuntimeEnvironment.getApplication())
        viewModel = TodoViewModel(store)
    }

    @Test
    fun `add trims, prepends and persists`() {
        assertTrue(viewModel.add("  write the changelog  "))
        assertTrue(viewModel.add("ship the release"))
        val names = viewModel.todos.value.map { it.name }
        assertEquals(listOf("ship the release", "write the changelog"), names)
        // The store's display order is createdAt descending with the random
        // id as tie-breaker: two adds in the same millisecond can come back
        // in either order, so the persisted copy is compared by content.
        assertEquals(names.toSet(), store.load().map { it.name }.toSet())
    }

    @Test
    fun `add truncates a too long draft`() {
        viewModel.add("x".repeat(TodoViewModel.MAX_TITLE_LENGTH + 40))
        assertEquals(
            TodoViewModel.MAX_TITLE_LENGTH,
            viewModel.todos.value.single().name.length
        )
    }

    @Test
    fun `blank draft adds nothing`() {
        assertFalse(viewModel.add("   "))
        assertFalse(viewModel.add(""))
        assertTrue(viewModel.todos.value.isEmpty())
    }

    @Test
    fun `toggle flips done and persists`() {
        viewModel.add("water the plants")
        val todo = viewModel.todos.value.single()
        viewModel.toggle(todo)
        assertTrue(viewModel.todos.value.single().done)
        assertTrue(store.load().single().done)
        viewModel.toggle(viewModel.todos.value.single())
        assertFalse(viewModel.todos.value.single().done)
    }

    @Test
    fun `remove deletes and persists`() {
        viewModel.add("keep")
        viewModel.add("drop")
        val doomed = viewModel.todos.value.first { it.name == "drop" }
        viewModel.remove(doomed)
        assertEquals(listOf("keep"), viewModel.todos.value.map { it.name })
        assertEquals(listOf("keep"), store.load().map { it.name })
    }
}
