package io.github.lutin11.launchermodular.data

import android.content.Context
import androidx.core.content.edit

class OnboardingStore(context: Context) {

    private val preferences =
        context.getSharedPreferences("launcher_onboarding", Context.MODE_PRIVATE)

    fun isCompleted(): Boolean = preferences.getBoolean("completed", false)

    fun complete() {
        preferences.edit { putBoolean("completed", true) }
    }
}
