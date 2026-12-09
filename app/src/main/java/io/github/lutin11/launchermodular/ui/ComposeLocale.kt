package io.github.lutin11.launchermodular.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import java.util.Locale

/**
 * Locale of the configuration the composition currently renders with.
 *
 * Compose 1.13 deprecates `Locale.getDefault()` and `Locale.current` inside a
 * composable: neither is backed by snapshot state, so a locale change would
 * not recompose the screen. The replacement announced by the toolchain,
 * `LocalLocale.current.platformLocale`, is not shipped in Compose 1.13.1;
 * `LocalResources` is, and it is updated together with the Configuration.
 */
internal val currentLocale: Locale
    @Composable get() = LocalResources.current.configuration.locales[0]
