package io.github.lutin11.launchermodular.ui

import io.github.lutin11.launchermodular.data.ClockFontStyle
import io.github.lutin11.launchermodular.data.ClockSettings
import io.github.lutin11.launchermodular.data.ClockSettingsStore
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What: the clock page settings after the P2-6 migration — the ViewModel
 * owns the settings, reads them once from the store and persists updates.
 *
 * How: a real [ClockSettingsStore] on the Robolectric application context;
 * one test pre-seeds the store before building the ViewModel, another calls
 * update directly (the action is synchronous, no coroutine is involved).
 *
 * Expected: a fresh ViewModel exposes the persisted settings, not the
 * defaults; with nothing saved it exposes the defaults; update replaces the
 * exposed settings and the persisted copy stays in step.
 *
 * Why: these are the rules the composable held with
 * `remember { mutableStateOf(store.load()) }` plus a direct `store.save`;
 * the test pins them so moving the state into a ViewModel cannot change
 * behaviour silently.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ClockViewModelTest {

    private lateinit var store: ClockSettingsStore

    @Before
    fun setUp() {
        store = ClockSettingsStore(RuntimeEnvironment.getApplication())
    }

    @Test
    fun `settings start from the persisted store`() {
        val persisted = ClockSettings(
            fontKey = "dseg7_bold",
            fontStyle = ClockFontStyle.BOLD,
            sizePercent = 85,
            fontColor = 0xFF00FF00.toInt(),
            showDate = false
        )
        store.save(persisted)
        val viewModel = ClockViewModel(store)
        assertEquals(persisted, viewModel.settings.value)
    }

    @Test
    fun `settings start at the defaults when nothing was saved`() {
        val viewModel = ClockViewModel(store)
        assertEquals(ClockSettings(), viewModel.settings.value)
    }

    @Test
    fun `update replaces the settings and persists them`() {
        val viewModel = ClockViewModel(store)
        val updated = ClockSettings(sizePercent = 60)
        viewModel.update(updated)
        assertEquals(updated, viewModel.settings.value)
        assertEquals(updated, store.load())
    }
}
