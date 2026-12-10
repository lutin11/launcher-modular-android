package io.github.lutin11.launchermodular.ui

import io.github.lutin11.launchermodular.data.CalendarSettings
import io.github.lutin11.launchermodular.data.CalendarSettingsStore
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What: the device calendar page settings after the P2-6 migration — the
 * ViewModel owns the settings, reads them once from the store and persists
 * updates.
 *
 * How: a real [CalendarSettingsStore] on the Robolectric application
 * context; one test pre-seeds the store before building the ViewModel,
 * another calls update directly (the action is synchronous, no coroutine is
 * involved).
 *
 * Expected: a fresh ViewModel exposes the persisted settings, including the
 * calendar id set that round-trips through the preferences as strings; with
 * nothing saved it exposes the defaults; update replaces the exposed
 * settings and the persisted copy stays in step.
 *
 * Why: these are the rules the composable held with
 * `remember { mutableStateOf(store.load()) }` plus a direct `store.save`;
 * the test pins them so moving the state into a ViewModel cannot change
 * behaviour silently.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CalendarViewModelTest {

    private lateinit var store: CalendarSettingsStore

    @Before
    fun setUp() {
        store = CalendarSettingsStore(RuntimeEnvironment.getApplication())
    }

    @Test
    fun `settings start from the persisted store`() {
        val persisted = CalendarSettings(
            limitDays = 14,
            allCalendars = false,
            selectedIds = setOf(3L, 5L)
        )
        store.save(persisted)
        val viewModel = CalendarViewModel(store)
        assertEquals(persisted, viewModel.settings.value)
    }

    @Test
    fun `settings start at the defaults when nothing was saved`() {
        val viewModel = CalendarViewModel(store)
        assertEquals(CalendarSettings(), viewModel.settings.value)
    }

    @Test
    fun `update replaces the settings and persists them`() {
        val viewModel = CalendarViewModel(store)
        val updated = CalendarSettings(limitDays = 7, allCalendars = false, selectedIds = setOf(9L))
        viewModel.update(updated)
        assertEquals(updated, viewModel.settings.value)
        assertEquals(updated, store.load())
    }
}
