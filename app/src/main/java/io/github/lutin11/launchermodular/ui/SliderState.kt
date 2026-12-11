package io.github.lutin11.launchermodular.ui

import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlin.ranges.ClosedFloatingPointRange

/// Crée un [SliderState] dont la valeur suit [value] tant que l'utilisateur
/// ne fait pas glisser le curseur.
///
/// `rememberSliderState` ne lit sa valeur initiale qu'une seule fois : quand
/// la valeur vient du ViewModel (progression de lecture, volume Kodi) ou
/// d'un réglage modifié ailleurs, le curseur resterait figé. Le state est
/// recréé quand [valueRange] ou [steps] change, car ces deux propriétés sont
/// immuables dans [SliderState].
///
/// @param value valeur à afficher, ramenée dans [valueRange]
/// @param steps nombre de paliers intermédiaires, 0 pour un curseur continu
/// @param valueRange plage du curseur, non vide
/// @param isDragging vrai pendant un glissement : la valeur externe n'écrase
///     alors pas la position choisie par l'utilisateur
/// @return le state à passer à `Slider(state = ...)`
@Composable
internal fun rememberSyncedSliderState(
    value: Float,
    steps: Int = 0,
    valueRange: ClosedFloatingPointRange<Float>,
    isDragging: Boolean = false
): SliderState {
    val state = remember(valueRange, steps) {
        SliderState(value, steps, valueRange)
    }
    LaunchedEffect(value, isDragging) {
        if (!isDragging)
            state.value = value.coerceIn(valueRange.start, valueRange.endInclusive)
    }
    return state
}
